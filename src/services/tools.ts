import {
  AgentRoutine,
  AiConfig,
  ConnectedWebApp,
  GeneratedFileItem,
  GeneratedImageItem,
  GitHubConfig,
  ImageGenConfig,
  MemoryFact,
  ReminderItem,
  ToolLogEntry,
  ToolStep,
} from '../types/models';
import { evaluateMath, formatMathResult } from '../domain/mathEvaluator';
import {
  BLOCKED_MESSAGE_UZ,
  isBlockedAppQuery,
  isBlockedPaymentUrl,
} from '../domain/blockedAppsPolicy';
import { isDangerousStep } from '../domain/dangerousActionPolicy';
import { generateAiImage } from './aiProvider';
import { uid } from './storage';

export interface ToolContext {
  aiConfig: AiConfig;
  imageGenConfig: ImageGenConfig;
  githubConfig: GitHubConfig;
  blockedPackages: string[];
  connectedApps: ConnectedWebApp[];
  memoryFacts: MemoryFact[];
  toolLogs: ToolLogEntry[];
  routines: AgentRoutine[];
  onAddMemory: (fact: string) => void;
  onSaveFile: (file: GeneratedFileItem) => void;
  onSaveImage: (img: GeneratedImageItem) => void;
  onAddReminder: (reminder: ReminderItem) => void;
  onSaveRoutine: (routine: AgentRoutine) => void;
  onCancelRoutine: (query: string, all: boolean) => number;
  onLogTool: (entry: ToolLogEntry) => void;
}

export interface AgentToolDef {
  name: string;
  description: string;
  parametersHint: string;
  execute: (args: Record<string, string>, ctx: ToolContext) => Promise<ToolStep>;
}

function getMimeType(filename: string): string {
  const ext = filename.split('.').pop()?.toLowerCase() ?? 'txt';
  switch (ext) {
    case 'md': return 'text/markdown';
    case 'csv': return 'text/csv';
    case 'html': return 'text/html';
    case 'json': return 'application/json';
    case 'py': return 'text/x-python';
    case 'js':
    case 'ts': return 'text/javascript';
    case 'sql': return 'application/sql';
    case 'doc':
    case 'rtf': return 'application/rtf';
    default: return 'text/plain';
  }
}

export const AGENT_TOOLS: AgentToolDef[] = [
  {
    name: 'calculate',
    description: 'Matematik ifodani aniq hisoblash (+, -, *, /, %, ^, sqrt, sin, cos, log, pi, e)',
    parametersHint: '{"expression": "245 * 18 / 3"}',
    async execute(args) {
      const expr = (args.expression ?? Object.values(args)[0] ?? '').trim();
      try {
        const res = formatMathResult(evaluateMath(expr));
        return {
          id: uid('step'),
          toolName: 'calculate',
          inputSummary: expr,
          outputSummary: res,
        };
      } catch (err) {
        return {
          id: uid('step'),
          toolName: 'calculate',
          inputSummary: expr,
          outputSummary: `Xato: ${err instanceof Error ? err.message : String(err)}`,
        };
      }
    },
  },
  {
    name: 'get_time',
    description: 'Joriy sana, soat, hafta kuni va vaqt mintaqasini olish',
    parametersHint: '{}',
    async execute() {
      const now = new Date();
      const formatted = now.toLocaleString();
      const tz = Intl.DateTimeFormat().resolvedOptions().timeZone;
      return {
        id: uid('step'),
        toolName: 'get_time',
        inputSummary: 'Joriy vaqt',
        outputSummary: `${formatted} (${tz})`,
      };
    },
  },
  {
    name: 'fetch_url',
    description: "Berilgan veb-sahifa (URL) matnini o'qish",
    parametersHint: '{"url": "https://example.com"}',
    async execute(args, ctx) {
      const raw = (args.url ?? Object.values(args)[0] ?? '').trim();
      const url = /^https?:\/\//i.test(raw) ? raw : `https://${raw}`;
      if (isBlockedPaymentUrl(url)) {
        return {
          id: uid('step'),
          toolName: 'fetch_url',
          inputSummary: url,
          outputSummary: BLOCKED_MESSAGE_UZ,
          actionType: 'BLOCKED_APP',
          actionPayload: url,
        };
      }
      try {
        let text = '';
        try {
          const resp = await fetch(`https://r.jina.ai/${url}`);
          if (resp.ok) text = (await resp.text()).slice(0, 4000);
        } catch {
          const resp = await fetch(url);
          if (resp.ok) {
            const html = await resp.text();
            text = html.replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim().slice(0, 4000);
          }
        }
        return {
          id: uid('step'),
          toolName: 'fetch_url',
          inputSummary: url,
          outputSummary: text ? text.slice(0, 260) : 'Sahifa matni topilmadi',
          actionType: 'FETCHED_TEXT',
          actionPayload: text || 'Sahifani brauzer CORS sababli o‘qib bo‘lmadi.',
        };
      } catch (err) {
        return {
          id: uid('step'),
          toolName: 'fetch_url',
          inputSummary: url,
          outputSummary: `URL ochilmadi: ${err instanceof Error ? err.message : 'CORS/Tarmoq'}`,
        };
      }
    },
  },
  {
    name: 'remember_fact',
    description: 'Foydalanuvchi haqidagi muhim faktni doimiy xotiraga saqlash',
    parametersHint: '{"fact": "Foydalanuvchi TypeScript dasturchi"}',
    async execute(args, ctx) {
      const fact = (args.fact ?? Object.values(args)[0] ?? '').trim();
      if (!fact) {
        return { id: uid('step'), toolName: 'remember_fact', inputSummary: '', outputSummary: "Bo'sh fakt" };
      }
      ctx.onAddMemory(fact);
      return {
        id: uid('step'),
        toolName: 'remember_fact',
        inputSummary: fact,
        outputSummary: 'Xotiraga saqlandi',
      };
    },
  },
  {
    name: 'create_file',
    description: 'Yuklab olish mumkin bo‘lgan haqiqiy fayl yaratish (.md, .csv, .txt, .html, .json, .py, .ts, .sql)',
    parametersHint: '{"filename": "hisobot.md", "title": "Sarlavha", "content": "Fayl matni"}',
    async execute(args, ctx) {
      const filename = (args.filename ?? args.name ?? 'hujjat.md').trim();
      const content = (args.content ?? args.body ?? args.text ?? '').trim();
      if (!content) {
        return { id: uid('step'), toolName: 'create_file', inputSummary: filename, outputSummary: "Fayl matni bo'sh" };
      }
      const mimeType = getMimeType(filename);
      const sizeBytes = new Blob([content]).size;
      const item: GeneratedFileItem = {
        id: uid('file'),
        filename,
        mimeType,
        content,
        sizeBytes,
        createdAt: Date.now(),
      };
      ctx.onSaveFile(item);
      return {
        id: uid('step'),
        toolName: 'create_file',
        inputSummary: filename,
        outputSummary: `${Math.max(1, Math.round(sizeBytes / 1024))} KB • ${filename.split('.').pop()?.toUpperCase()}`,
        actionType: 'OPEN_FILE',
        actionPayload: item.id,
      };
    },
  },
  {
    name: 'generate_image',
    description: 'Matn tavsifi asosida AI rasm yaratish',
    parametersHint: '{"prompt": "Detailed English image prompt", "size": "1024x1024"}',
    async execute(args, ctx) {
      const prompt = (args.prompt ?? Object.values(args)[0] ?? '').trim();
      const size = (args.size ?? '1024x1024').trim();
      if (!prompt) {
        return { id: uid('step'), toolName: 'generate_image', inputSummary: '', outputSummary: "Prompt bo'sh" };
      }
      try {
        const dataUrl = await generateAiImage(prompt, size, ctx.aiConfig, ctx.imageGenConfig);
        const imgItem: GeneratedImageItem = {
          id: uid('img'),
          prompt,
          dataUrl,
          createdAt: Date.now(),
        };
        ctx.onSaveImage(imgItem);
        return {
          id: uid('step'),
          toolName: 'generate_image',
          inputSummary: prompt.slice(0, 60),
          outputSummary: 'Rasm tayyor',
          actionType: 'GENERATED_IMAGE',
          actionPayload: `${imgItem.id}|${prompt}`,
        };
      } catch (err) {
        return {
          id: uid('step'),
          toolName: 'generate_image',
          inputSummary: prompt.slice(0, 60),
          outputSummary: err instanceof Error ? err.message : 'Rasm yaratilmadi',
        };
      }
    },
  },
  {
    name: 'schedule_reminder',
    description: 'Belgilangan daqiqa yoki soatda brauzer eslatmasi (reminder) o‘rnatish',
    parametersHint: '{"title": "Suv ichish", "message": "Tanaffus", "delay_minutes": "15", "time": "18:30"}',
    async execute(args, ctx) {
      const title = (args.title ?? 'UzAssistent Eslatma').trim();
      const message = (args.message ?? args.text ?? title).trim();
      const delayMin = Number(args.delay_minutes ?? args.minutes);
      const now = Date.now();
      let triggerAt = now + 10 * 60_000;
      if (!Number.isNaN(delayMin) && delayMin > 0) {
        triggerAt = now + delayMin * 60_000;
      } else if (args.time?.includes(':')) {
        const [h, m] = args.time.split(':').map((n) => Number(n));
        const d = new Date();
        d.setHours(Number.isNaN(h) ? 9 : h, Number.isNaN(m) ? 0 : m, 0, 0);
        if (d.getTime() <= now) d.setDate(d.getDate() + 1);
        triggerAt = d.getTime();
      }
      const item: ReminderItem = { id: uid('rem'), title, message, triggerAt, fired: false };
      ctx.onAddReminder(item);
      const formatted = new Date(triggerAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
      return {
        id: uid('step'),
        toolName: 'schedule_reminder',
        inputSummary: `${title} • ${formatted}`,
        outputSummary: formatted,
        actionType: 'SET_REMINDER',
        actionPayload: `${triggerAt}|${title}|${message}`,
      };
    },
  },
  {
    name: 'schedule_routine',
    description: "Rejali AI vazifa qo'shish (masalan: har kuni 08:00 da ob-havo)",
    parametersHint: '{"prompt": "Bugungi yangiliklar", "title": "Yangiliklar", "interval_minutes": "1440"}',
    async execute(args, ctx) {
      const prompt = (args.prompt ?? args.task ?? Object.values(args)[0] ?? '').trim();
      const title = (args.title ?? prompt.slice(0, 40)).trim();
      const interval = Math.max(0, Number(args.interval_minutes) || 1440);
      const routine: AgentRoutine = {
        id: uid('rtn'),
        title,
        prompt,
        intervalMinutes: interval,
        nextRunAt: Date.now() + Math.max(1, interval) * 60_000,
        enabled: true,
      };
      ctx.onSaveRoutine(routine);
      return {
        id: uid('step'),
        toolName: 'schedule_routine',
        inputSummary: title,
        outputSummary: interval > 0 ? `Har ${interval} daq` : 'Bir martalik',
      };
    },
  },
  {
    name: 'list_routines',
    description: 'Rejali AI vazifalar ro‘yxatini ko‘rish',
    parametersHint: '{}',
    async execute(_, ctx) {
      if (ctx.routines.length === 0) {
        return { id: uid('step'), toolName: 'list_routines', inputSummary: 'Vazifalar', outputSummary: "Bo'sh" };
      }
      const summary = ctx.routines.map((r) => `- ${r.title} (${r.intervalMinutes} min)`).join('\n');
      return {
        id: uid('step'),
        toolName: 'list_routines',
        inputSummary: `${ctx.routines.length} ta vazifa`,
        outputSummary: summary,
      };
    },
  },
  {
    name: 'cancel_routine',
    description: 'Rejali vazifani bekor qilish',
    parametersHint: '{"query": "nomi", "all": "false"}',
    async execute(args, ctx) {
      const all = args.all === 'true';
      const query = (args.query ?? args.title ?? '').trim();
      const removed = ctx.onCancelRoutine(query, all);
      return {
        id: uid('step'),
        toolName: 'cancel_routine',
        inputSummary: all ? 'Hammasi' : query,
        outputSummary: `${removed} ta bekor qilindi`,
      };
    },
  },
  {
    name: 'github_repos',
    description: 'GitHub repozitoriyalari ro‘yxatini olish',
    parametersHint: '{"username": "octocat"}',
    async execute(args, ctx) {
      const user = (args.username || ctx.githubConfig.defaultUsername || '').trim();
      const token = ctx.githubConfig.token.trim();
      const url =
        token && !user
          ? 'https://api.github.com/user/repos?sort=updated&per_page=10'
          : user
            ? `https://api.github.com/users/${encodeURIComponent(user)}/repos?sort=updated&per_page=10`
            : '';
      if (!url) {
        return {
          id: uid('step'),
          toolName: 'github_repos',
          inputSummary: 'GitHub',
          outputSummary: 'Sozlamalarda GitHub username yoki token kiriting',
        };
      }
      const headers: Record<string, string> = { Accept: 'application/vnd.github+json' };
      if (token) headers.Authorization = `Bearer ${token}`;
      const resp = await fetch(url, { headers });
      if (!resp.ok) {
        return { id: uid('step'), toolName: 'github_repos', inputSummary: user, outputSummary: `HTTP ${resp.status}` };
      }
      const arr = await resp.json();
      const list = Array.isArray(arr)
        ? arr.slice(0, 10).map((r: { full_name: string; language?: string }) => `- ${r.full_name} (${r.language ?? 'text'})`).join('\n')
        : '';
      return {
        id: uid('step'),
        toolName: 'github_repos',
        inputSummary: user || 'My repos',
        outputSummary: `${Array.isArray(arr) ? arr.length : 0} ta repo`,
        actionType: 'GITHUB_DATA',
        actionPayload: list || 'Repo topilmadi',
      };
    },
  },
  {
    name: 'github_read_file',
    description: "GitHub repozitoriysidan fayl matnini o'qish",
    parametersHint: '{"repo": "owner/repo", "path": "README.md"}',
    async execute(args, ctx) {
      const repo = (args.repo ?? '').trim();
      const path = (args.path ?? '').trim().replace(/^\/+/, '');
      if (!repo || !path) {
        return { id: uid('step'), toolName: 'github_read_file', inputSummary: '', outputSummary: 'repo va path kerak' };
      }
      const headers: Record<string, string> = { Accept: 'application/vnd.github+json' };
      if (ctx.githubConfig.token.trim()) headers.Authorization = `Bearer ${ctx.githubConfig.token.trim()}`;
      const resp = await fetch(`https://api.github.com/repos/${repo}/contents/${path}`, { headers });
      if (!resp.ok) {
        return { id: uid('step'), toolName: 'github_read_file', inputSummary: `${repo}/${path}`, outputSummary: `HTTP ${resp.status}` };
      }
      const obj = await resp.json();
      const contentB64 = String(obj.content ?? '').replace(/\n/g, '');
      const decoded = contentB64 ? atob(contentB64).slice(0, 4500) : '';
      return {
        id: uid('step'),
        toolName: 'github_read_file',
        inputSummary: `${repo}/${path}`,
        outputSummary: `${decoded.length} belgi o'qildi`,
        actionType: 'GITHUB_DATA',
        actionPayload: decoded,
      };
    },
  },
  {
    name: 'connected_apps',
    description: 'Ulangan veb va telefon ilovalari ro‘yxatini ko‘rish',
    parametersHint: '{"filter": "connected|all"}',
    async execute(_, ctx) {
      const connected = ctx.connectedApps.filter((a) => a.isConnected);
      return {
        id: uid('step'),
        toolName: 'connected_apps',
        inputSummary: 'Ilovalar',
        outputSummary: `${connected.length} ulangan / ${ctx.connectedApps.length} jami: ${connected.map((c) => c.label).join(', ')}`,
      };
    },
  },
  {
    name: 'open_app',
    description: 'Ulangan ilova yoki veb-xizmatni ochish',
    parametersHint: '{"app": "Telegram"}',
    async execute(args, ctx) {
      const query = (args.app ?? Object.values(args)[0] ?? '').trim();
      if (isBlockedAppQuery(query, ctx.blockedPackages)) {
        return {
          id: uid('step'),
          toolName: 'open_app',
          inputSummary: query,
          outputSummary: BLOCKED_MESSAGE_UZ,
          actionType: 'BLOCKED_APP',
          actionPayload: query,
        };
      }
      const hit = ctx.connectedApps.find(
        (a) =>
          a.label.toLowerCase().includes(query.toLowerCase()) ||
          a.packageName.toLowerCase().includes(query.toLowerCase()),
      );
      if (hit) {
        return {
          id: uid('step'),
          toolName: 'open_app',
          inputSummary: hit.label,
          outputSummary: hit.webUrl,
          actionType: 'OPEN_URL',
          actionPayload: hit.webUrl,
        };
      }
      return {
        id: uid('step'),
        toolName: 'open_app',
        inputSummary: query,
        outputSummary: 'Ilova topilmadi',
      };
    },
  },
  {
    name: 'compose_email',
    description: 'Elektron pochta xabarini tayyorlash (foydalanuvchi tasdig‘i bilan)',
    parametersHint: '{"to": "mail@example.com", "subject": "Mavzu", "body": "Matn"}',
    async execute(args) {
      const to = (args.to ?? '').trim();
      const subject = (args.subject ?? '').trim();
      const body = (args.body ?? '').trim();
      return {
        id: uid('step'),
        toolName: 'compose_email',
        inputSummary: to || subject || 'Email',
        outputSummary: 'Tasdiq kutilmoqda',
        actionType: 'COMPOSE_EMAIL',
        actionPayload: `${to}|${subject}|${body}`,
      };
    },
  },
  {
    name: 'share_to_app',
    description: 'Matnni ulashish (foydalanuvchi tasdig‘i bilan)',
    parametersHint: '{"text": "Post matni"}',
    async execute(args) {
      const text = (args.text ?? Object.values(args)[0] ?? '').trim();
      return {
        id: uid('step'),
        toolName: 'share_to_app',
        inputSummary: text.slice(0, 40),
        outputSummary: 'Tasdiq kutilmoqda',
        actionType: 'SHARE_TEXT',
        actionPayload: text,
      };
    },
  },
  {
    name: 'get_location',
    description: 'Brauzer orqali joriy GPS joylashuvni olish',
    parametersHint: '{}',
    async execute() {
      if (typeof navigator === 'undefined' || !navigator.geolocation) {
        return { id: uid('step'), toolName: 'get_location', inputSummary: 'GPS', outputSummary: 'Mavjud emas' };
      }
      return new Promise<ToolStep>((resolve) => {
        navigator.geolocation.getCurrentPosition(
          (pos) =>
            resolve({
              id: uid('step'),
              toolName: 'get_location',
              inputSummary: 'Joylashuv',
              outputSummary: `${pos.coords.latitude.toFixed(5)}, ${pos.coords.longitude.toFixed(5)} (±${Math.round(pos.coords.accuracy)}m)`,
            }),
          () =>
            resolve({
              id: uid('step'),
              toolName: 'get_location',
              inputSummary: 'Joylashuv',
              outputSummary: 'Joylashuv ruxsati berilmadi',
            }),
          { timeout: 6000 },
        );
      });
    },
  },
  {
    name: 'clipboard',
    description: 'Brauzer buferidan (clipboard) o‘qish yoki nusxalash',
    parametersHint: '{"mode": "set|get", "text": "matn"}',
    async execute(args) {
      const mode = (args.mode ?? (args.text ? 'set' : 'get')).toLowerCase();
      try {
        if (mode === 'set' && args.text) {
          await navigator.clipboard.writeText(args.text);
          return { id: uid('step'), toolName: 'clipboard', inputSummary: args.text.slice(0, 40), outputSummary: 'Nusxalandi' };
        }
        const clip = await navigator.clipboard.readText();
        return { id: uid('step'), toolName: 'clipboard', inputSummary: 'Clipboard', outputSummary: clip.slice(0, 200) || "Bo'sh" };
      } catch {
        return { id: uid('step'), toolName: 'clipboard', inputSummary: 'Clipboard', outputSummary: 'Brauzer ruxsati kerak' };
      }
    },
  },
];

export function describeToolsForPrompt(): string {
  return AGENT_TOOLS.map((t) => `- ${t.name}: ${t.description} | args: ${t.parametersHint}`).join('\n');
}

export async function executeAgentTool(
  name: string,
  args: Record<string, string>,
  ctx: ToolContext,
): Promise<{ step: ToolStep; observation: string; requiresConfirmation: boolean }> {
  const tool = AGENT_TOOLS.find((t) => t.name === name);
  if (!tool) {
    const step: ToolStep = {
      id: uid('step'),
      toolName: name,
      inputSummary: JSON.stringify(args).slice(0, 60),
      outputSummary: `Noma'lum tool: ${name}`,
    };
    return { step, observation: step.outputSummary, requiresConfirmation: false };
  }

  const step = await tool.execute(args, ctx);
  const dangerous = isDangerousStep(step);
  const blocked = step.actionType === 'BLOCKED_APP';

  ctx.onLogTool({
    id: uid('log'),
    toolName: step.toolName,
    status: blocked ? 'BLOCKED' : 'SUCCESS',
    summary: `${step.inputSummary} -> ${step.outputSummary}`.slice(0, 100),
    timestamp: Date.now(),
  });

  const observation =
    step.actionPayload && (step.actionType === 'FETCHED_TEXT' || step.actionType === 'GITHUB_DATA')
      ? step.actionPayload
      : `${step.toolName} natijasi: ${step.outputSummary}`;

  return { step, observation, requiresConfirmation: dangerous };
}
