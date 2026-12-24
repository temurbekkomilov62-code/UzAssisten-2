import { evaluateMathExpression } from '../domain/mathEvaluator';
import { executeWebAppAction, resolveCatalogApp } from './phoneAppsCatalog';
import { StorageService } from './storage';
import type { AgentToolMetadata } from '../domain/systemPrompts';

export interface ToolExecutionResult {
  output: string;
  displayInput: string;
  displayOutput: string;
  actionType?: string;
  actionPayload?: string;
  isBlocked?: boolean;
}

export interface WebAgentTool extends AgentToolMetadata {
  execute: (args: Record<string, string>) => Promise<ToolExecutionResult>;
}

/** Generate a minimal valid single-page PDF blob cleanly in the browser with no external heavy libs */
function buildMinimalPdfBlob(title: string, body: string): Blob {
  const safe = (str: string) =>
    str
      .replace(/[^\x20-\x7E\n]/g, '?')
      .replace(/\\/g, '\\\\')
      .replace(/\(/g, '\\(')
      .replace(/\)/g, '\\)');

  const lines = [
    ...(title ? [title, ''] : []),
    ...body.split(/\r?\n/).flatMap((line) => {
      if (line.length <= 82) return [line];
      const chunks: string[] = [];
      for (let i = 0; i < line.length; i += 82) chunks.push(line.slice(i, i + 82));
      return chunks;
    }),
  ].slice(0, 48);

  const textOps = lines
    .map((l, idx) => `BT /F1 ${idx === 0 && title ? 15 : 11} Tf 48 ${760 - idx * 14} Td (${safe(l)}) Tj ET`)
    .join('\n');

  const objects = [
    '1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj',
    '2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj',
    '3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj',
    `4 0 obj << /Length ${textOps.length} >> stream\n${textOps}\nendstream endobj`,
    '5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj',
  ];

  let pdf = '%PDF-1.4\n';
  const offsets: number[] = [0];
  objects.forEach((obj) => {
    offsets.push(pdf.length);
    pdf += obj + '\n';
  });
  const xrefOffset = pdf.length;
  pdf += `xref\n0 ${objects.length + 1}\n0000000000 65535 f \n`;
  offsets.slice(1).forEach((off) => {
    pdf += `${String(off).padStart(10, '0')} 00000 n \n`;
  });
  pdf += `trailer << /Size ${objects.length + 1} /Root 1 0 R >>\nstartxref\n${xrefOffset}\n%%EOF`;
  return new Blob([pdf], { type: 'application/pdf' });
}

export function getAgentTools(): WebAgentTool[] {
  return [
    {
      name: 'calculate',
      description: 'Matematik ifoda va tenglamalarni aniq hisoblash (+, -, *, /, ^, sqrt, sin, cos, tan, log, ln, pi)',
      parametersHint: '{"expression": "sqrt(144) + 25 * 4"}',
      async execute(args) {
        const expr = (args.expression || args.expr || Object.values(args)[0] || '').trim();
        try {
          const val = evaluateMathExpression(expr);
          const formatted = Number.isInteger(val) ? String(val) : String(Number(val.toFixed(6)));
          return {
            output: `${expr} = ${formatted}`,
            displayInput: expr,
            displayOutput: formatted,
          };
        } catch (err) {
          return {
            output: `Hisoblash xatosi: ${(err as Error).message}`,
            displayInput: expr,
            displayOutput: 'Xato',
          };
        }
      },
    },
    {
      name: 'remember_fact',
      description: 'Foydalanuvchi haqida muhim faktni uzoq muddatli xotiraga saqlash',
      parametersHint: '{"fact": "Foydalanuvchi React dasturchi"}',
      async execute(args) {
        const fact = (args.fact || args.text || Object.values(args)[0] || '').trim();
        if (!fact) return { output: "Fakt bo'sh", displayInput: '', displayOutput: 'Xato' };
        StorageService.addMemoryFact(fact);
        return {
          output: `Xotiraga saqlandi: ${fact}`,
          displayInput: fact.slice(0, 50),
          displayOutput: 'Saqlandi',
        };
      },
    },
    {
      name: 'get_time',
      description: 'Joriy sana, soat va vaqt mintaqasini olish',
      parametersHint: '{}',
      async execute() {
        const now = new Date();
        const text = now.toLocaleString();
        return {
          output: `Joriy vaqt: ${text} (${Intl.DateTimeFormat().resolvedOptions().timeZone})`,
          displayInput: 'Soat',
          displayOutput: now.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
        };
      },
    },
    {
      name: 'device_status',
      description: 'Qurilma va brauzer holatini tekshirish (batareya, tarmoq, til, platforma)',
      parametersHint: '{}',
      async execute() {
        let battery = "Noma'lum";
        try {
          const nav = navigator as Navigator & { getBattery?: () => Promise<{ level: number; charging: boolean }> };
          if (nav.getBattery) {
            const b = await nav.getBattery();
            battery = `${Math.round(b.level * 100)}% (${b.charging ? 'Quvvatlanmoqda' : 'Batareya'})`;
          }
        } catch {
          // ignore
        }
        const online = navigator.onLine ? 'Onlayn' : 'Oflayn';
        const lang = navigator.language;
        return {
          output: `Holat: ${online} | Batareya: ${battery} | Til: ${lang} | Platforma: ${navigator.platform}`,
          displayInput: 'Qurilma holati',
          displayOutput: `${online} • ${battery}`,
        };
      },
    },
    {
      name: 'create_file',
      description: 'Yuklab olish mumkin bo‘lgan haqiqiy fayl yaratish: .pdf, .csv, .md, .txt, .html, .json',
      parametersHint: '{"filename": "hisobot.pdf", "title": "Sarlavha", "content": "Fayl matni"}',
      async execute(args) {
        const filename = (args.filename || args.name || 'hujjat.txt').trim();
        const title = (args.title || '').trim();
        const content = (args.content || args.body || args.text || '').trim();
        if (!content) return { output: "Fayl matni bo'sh", displayInput: filename, displayOutput: 'Xato' };

        const ext = filename.split('.').pop()?.toLowerCase() || 'txt';
        let blob: Blob;
        if (ext === 'pdf') {
          blob = buildMinimalPdfBlob(title, content);
        } else if (ext === 'html') {
          const html = `<!doctype html><html><head><meta charset="utf-8"><title>${title || filename}</title></head><body><h1>${title}</h1><pre style="white-space:pre-wrap;font-family:sans-serif">${content}</pre></body></html>`;
          blob = new Blob([html], { type: 'text/html;charset=utf-8' });
        } else {
          const mime =
            ext === 'csv'
              ? 'text/csv;charset=utf-8'
              : ext === 'json'
                ? 'application/json;charset=utf-8'
                : ext === 'md'
                  ? 'text/markdown;charset=utf-8'
                  : 'text/plain;charset=utf-8';
          const textBody = title ? `${title}\n\n${content}` : content;
          blob = new Blob([textBody], { type: mime });
        }

        const dataUrl = await new Promise<string>((resolve) => {
          const reader = new FileReader();
          reader.onloadend = () => resolve(String(reader.result || ''));
          reader.readAsDataURL(blob);
        });
        const kb = Math.max(1, Math.round(blob.size / 1024));
        return {
          output: `Fayl yaratildi: ${filename} (${kb} KB). Foydalanuvchi chatdan yuklab olishi mumkin.`,
          displayInput: filename,
          displayOutput: `${kb} KB • ${ext.toUpperCase()}`,
          actionType: 'OPEN_FILE',
          actionPayload: `${filename}|${dataUrl}`,
        };
      },
    },
    {
      name: 'generate_image',
      description: 'Matn tavsifi asosida AI rasm yaratish',
      parametersHint: '{"prompt": "Detailed English image prompt", "size": "1024x1024"}',
      async execute(args) {
        const prompt = (args.prompt || Object.values(args)[0] || '').trim();
        const size = args.size || '1024x1024';
        const cfg = StorageService.getAiConfig();
        const base = cfg.baseUrl.replace(/\/+$/, '');
        if (!cfg.apiKey.trim()) {
          return { output: 'Rasm yaratish uchun API kalit kiriting.', displayInput: prompt.slice(0, 50), displayOutput: 'Kalit yo‘q' };
        }
        try {
          const resp = await fetch(`${base}/images/generations`, {
            method: 'POST',
            headers: {
              'Content-Type': 'application/json',
              Authorization: `Bearer ${cfg.apiKey.trim()}`,
            },
            body: JSON.stringify({ model: 'dall-e-3', prompt, size, n: 1, response_format: 'b64_json' }),
          });
          if (!resp.ok) {
            const errTxt = await resp.text().catch(() => '');
            return {
              output: `Rasm yaratilmadi (HTTP ${resp.status}): ${errTxt.slice(0, 140)}`,
              displayInput: prompt.slice(0, 50),
              displayOutput: `HTTP ${resp.status}`,
            };
          }
          const json = await resp.json();
          const b64 = json?.data?.[0]?.b64_json;
          const url = json?.data?.[0]?.url;
          const imgSrc = b64 ? `data:image/png;base64,${b64}` : url;
          if (!imgSrc) return { output: "Rasm URL olinmadi.", displayInput: prompt.slice(0, 40), displayOutput: 'Xato' };
          return {
            output: 'Rasm muvaffaqiyatli yaratildi va chatga joylandi.',
            displayInput: prompt.slice(0, 50),
            displayOutput: 'Yaratildi',
            actionType: 'GENERATED_IMAGE',
            actionPayload: `${imgSrc}|${prompt}`,
          };
        } catch (err) {
          return {
            output: `Rasm xatosi: ${(err as Error).message}`,
            displayInput: prompt.slice(0, 40),
            displayOutput: 'Xato',
          };
        }
      },
    },
    {
      name: 'schedule_reminder',
      description: 'Belgilangan daqiqadan keyin brauzer eslatmasi (reminder) o‘rnatish',
      parametersHint: '{"title": "Suv ichish", "message": "Tanaffus vaqti", "delay_minutes": "15"}',
      async execute(args) {
        const title = (args.title || 'UzAssistent Eslatma').trim();
        const message = (args.message || args.text || title).trim();
        const delayMin = Math.max(1, Number(args.delay_minutes || args.minutes || 10));
        const triggerAt = Date.now() + delayMin * 60_000;
        const formatted = new Date(triggerAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });

        if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
          window.setTimeout(() => {
            new Notification(title, { body: message });
          }, Math.min(delayMin * 60_000, 2_147_483_647));
        }

        return {
          output: `Eslatma tayyorlandi: "${title}" — ${formatted} (${delayMin} daqiqadan so'ng).`,
          displayInput: `${title} • ${formatted}`,
          displayOutput: formatted,
          actionType: 'SET_REMINDER',
          actionPayload: `${triggerAt}|${title}|${message}`,
        };
      },
    },
    {
      name: 'schedule_routine',
      description: "Fon vazifalari jadvaliga rejali vazifa qo'shish",
      parametersHint: '{"prompt": "Bugungi yangiliklarni qisqa ayt", "title": "Yangiliklar", "interval_minutes": "1440"}',
      async execute(args) {
        const prompt = (args.prompt || args.task || '').trim();
        if (!prompt) return { output: "Vazifa matni bo'sh", displayInput: 'Vazifa', displayOutput: 'Xato' };
        const title = (args.title || prompt.slice(0, 40)).trim();
        const interval = Math.max(0, Number(args.interval_minutes || 1440));
        const nextRunAt = Date.now() + Math.max(1, Number(args.delay_minutes || 60)) * 60_000;
        StorageService.saveRoutine({
          id: crypto.randomUUID(),
          title,
          prompt,
          intervalMinutes: interval,
          nextRunAt,
          lastResult: '',
        });
        return {
          output: `Rejali vazifa saqlandi: "${title}"`,
          displayInput: title,
          displayOutput: 'Saqlandi',
        };
      },
    },
    {
      name: 'list_routines',
      description: "Saqlangan rejali vazifalar ro'yxatini ko'rish",
      parametersHint: '{}',
      async execute() {
        const list = StorageService.getRoutines();
        if (!list.length) return { output: "Hali rejali vazifalar yo'q.", displayInput: 'Vazifalar', displayOutput: "Bo'sh" };
        return {
          output: list.map((r) => `- ${r.title} (${new Date(r.nextRunAt).toLocaleString()})`).join('\n'),
          displayInput: 'Vazifalar',
          displayOutput: `${list.length} ta`,
        };
      },
    },
    {
      name: 'cancel_routine',
      description: 'Rejali vazifani bekor qilish',
      parametersHint: '{"query": "Yangiliklar", "all": "false"}',
      async execute(args) {
        if (args.all === 'true') {
          StorageService.clearRoutines();
          return { output: 'Barcha vazifalar bekor qilindi.', displayInput: 'Hammasi', displayOutput: 'Bekor qilindi' };
        }
        const q = (args.query || '').toLowerCase();
        const match = StorageService.getRoutines().find((r) => r.title.toLowerCase().includes(q));
        if (!match) return { output: 'Topilmadi', displayInput: q, displayOutput: 'Topilmadi' };
        StorageService.deleteRoutine(match.id);
        return { output: `Bekor qilindi: ${match.title}`, displayInput: match.title, displayOutput: 'Bekor qilindi' };
      },
    },
    {
      name: 'fetch_url',
      description: 'Veb-sahifa matnini o‘qish (CORS ruxsat bergan sahifalar uchun)',
      parametersHint: '{"url": "https://example.com"}',
      async execute(args) {
        const raw = (args.url || Object.values(args)[0] || '').trim();
        const url = raw.startsWith('http') ? raw : `https://${raw}`;
        try {
          const resp = await fetch(url);
          const html = await resp.text();
          const text = html.replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<style[\s\S]*?<\/style>/gi, '').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim();
          return {
            output: text.slice(0, 3500) || "Sahifa bo'sh.",
            displayInput: url,
            displayOutput: `${Math.min(text.length, 3500)} belgi`,
          };
        } catch {
          return {
            output: `Brauzer CORS cheklovi tufayli ${url} to'g'ridan-to'g'ri o'qib bo'lmadi. Havolani ochish uchun open_url ishlating.`,
            displayInput: url,
            displayOutput: 'CORS cheklovi',
            actionType: 'OPEN_URL',
            actionPayload: url,
          };
        }
      },
    },
    {
      name: 'open_url',
      description: 'Havolani yangi brauzer tabida ochish',
      parametersHint: '{"url": "https://example.com"}',
      async execute(args) {
        const raw = (args.url || Object.values(args)[0] || '').trim();
        const url = raw.startsWith('http') ? raw : `https://${raw}`;
        return {
          output: `Havola tayyorlandi: ${url}`,
          displayInput: url,
          displayOutput: url,
          actionType: 'OPEN_URL',
          actionPayload: url,
        };
      },
    },
    {
      name: 'connected_apps',
      description: "Ulangan ilovalar ro'yxatini ko'rish",
      parametersHint: '{"filter": "connected|all"}',
      async execute() {
        const settings = StorageService.getSettings();
        return {
          output: `Ulangan ilovalar (${settings.connectedApps.length} ta): ${settings.connectedApps.join(', ')}`,
          displayInput: 'Ulangan ilovalar',
          displayOutput: `${settings.connectedApps.length} ta`,
        };
      },
    },
    {
      name: 'open_app',
      description: 'Ilova yoki veb-servisni ochish (Telegram, YouTube, Gmail, Maps, GitHub)',
      parametersHint: '{"app": "Telegram"}',
      async execute(args) {
        const raw = (args.app || Object.values(args)[0] || '').trim();
        const resolved = resolveCatalogApp(raw);
        const label = resolved?.label || raw;
        const pkg = resolved?.packageName || raw;
        const blocked = StorageService.getSettings().blockedApps;
        const payload = { packageName: pkg, appLabel: label, action: 'open', target: '', text: '', title: '' };
        const res = executeWebAppAction(payload, blocked);
        if (!res.ok) {
          return {
            output: res.message,
            displayInput: label,
            displayOutput: 'Bloklandi',
            isBlocked: true,
          };
        }
        return {
          output: res.message,
          displayInput: label,
          displayOutput: res.openedUrl || pkg,
          actionType: 'OPEN_APP',
          actionPayload: JSON.stringify(payload),
        };
      },
    },
    {
      name: 'run_app_action',
      description: 'Ilovada amal bajarish (open, message, search, navigate, email, calendar, call, sms)',
      parametersHint: '{"app": "Telegram", "action": "message|search|navigate|email|call|sms|open", "target": "@username", "text": "Salom"}',
      async execute(args) {
        const appQuery = (args.app || args.name || '').trim();
        const resolved = resolveCatalogApp(appQuery);
        const appLabel = resolved?.label || appQuery || 'Ilova';
        const payload = {
          packageName: resolved?.packageName || '',
          appLabel,
          action: (args.action || 'open').toLowerCase(),
          target: (args.target || args.to || '').trim(),
          text: (args.text || args.message || args.query || '').trim(),
          title: (args.title || args.subject || '').trim(),
        };
        return {
          output: `Ilova amali tayyorlandi: ${appLabel} -> ${payload.action}`,
          displayInput: `${appLabel} • ${payload.action}`,
          displayOutput: payload.target || payload.text || appLabel,
          actionType: 'APP_ACTION',
          actionPayload: JSON.stringify(payload),
        };
      },
    },
    {
      name: 'compose_email',
      description: 'Elektron pochta xabarini tayyorlash (tasdiq talab qiladi)',
      parametersHint: '{"to": "mail@example.com", "subject": "Mavzu", "body": "Matn"}',
      async execute(args) {
        const to = args.to || '';
        const subject = args.subject || '';
        const body = args.body || '';
        return {
          output: `Email tayyorlandi: ${to} | ${subject}`,
          displayInput: to || subject,
          displayOutput: subject || 'Email',
          actionType: 'COMPOSE_EMAIL',
          actionPayload: JSON.stringify({ packageName: 'com.google.android.gm', appLabel: 'Gmail', action: 'email', target: to, title: subject, text: body }),
        };
      },
    },
    {
      name: 'github_repos',
      description: "GitHub repozitoriyalar ro'yxatini olish",
      parametersHint: '{"username": "ixtiyoriy"}',
      async execute(args) {
        const gh = StorageService.getGitHubConfig();
        const user = (args.username || gh.defaultUsername || '').trim();
        const url = gh.token && !user
          ? 'https://api.github.com/user/repos?sort=updated&per_page=10'
          : user
            ? `https://api.github.com/users/${encodeURIComponent(user)}/repos?sort=updated&per_page=10`
            : '';
        if (!url) return { output: 'GitHub username yoki token Sozlamalarda kiritilmagan.', displayInput: 'GitHub', displayOutput: 'Sozlanmagan' };
        const headers: Record<string, string> = { Accept: 'application/vnd.github+json' };
        if (gh.token) headers.Authorization = `Bearer ${gh.token}`;
        const resp = await fetch(url, { headers });
        if (!resp.ok) return { output: `GitHub HTTP ${resp.status}`, displayInput: user, displayOutput: `HTTP ${resp.status}` };
        const arr = (await resp.json()) as Array<Record<string, unknown>>;
        const text = arr.slice(0, 10).map((r) => `- ${r.full_name} (${r.language || '-'}): ${r.description || ''}`).join('\n');
        return { output: text || 'Repo topilmadi', displayInput: user || 'My repos', displayOutput: `${arr.length} ta` };
      },
    },
    {
      name: 'github_read_file',
      description: 'GitHub repozitoriysidan fayl o‘qish',
      parametersHint: '{"repo": "owner/repo", "path": "README.md"}',
      async execute(args) {
        const repo = (args.repo || '').trim();
        const path = (args.path || '').trim().replace(/^\/+/, '');
        if (!repo || !path) return { output: 'repo va path kerak', displayInput: '', displayOutput: 'Xato' };
        const gh = StorageService.getGitHubConfig();
        const headers: Record<string, string> = { Accept: 'application/vnd.github+json' };
        if (gh.token) headers.Authorization = `Bearer ${gh.token}`;
        const resp = await fetch(`https://api.github.com/repos/${repo}/contents/${path}`, { headers });
        if (!resp.ok) return { output: `GitHub HTTP ${resp.status}`, displayInput: `${repo}/${path}`, displayOutput: `HTTP ${resp.status}` };
        const data = await resp.json();
        const decoded = data.content ? atob(String(data.content).replace(/\n/g, '')).slice(0, 4000) : '';
        return { output: decoded || "Bo'sh", displayInput: `${repo}/${path}`, displayOutput: `${decoded.length} belgi` };
      },
    },
    {
      name: 'user_profile',
      description: "Foydalanuvchi profil ma'lumotlarini ko'rish yoki yangilash",
      parametersHint: '{"mode": "get|update", "name": "...", "bio": "..."}',
      async execute(args) {
        const curr = StorageService.getAccountProfile();
        if (args.mode === 'update' || args.name || args.email || args.phone || args.bio) {
          const updated = {
            displayName: args.name || curr.displayName,
            email: args.email || curr.email,
            phone: args.phone || curr.phone,
            roleOrBio: args.bio || curr.roleOrBio,
          };
          StorageService.saveAccountProfile(updated);
          return { output: 'Profil yangilandi', displayInput: updated.displayName || 'Profil', displayOutput: 'Saqlandi' };
        }
        return {
          output: `Ism: ${curr.displayName || '-'}, Email: ${curr.email || '-'}, Tel: ${curr.phone || '-'}, Izoh: ${curr.roleOrBio || '-'}`,
          displayInput: 'Profil',
          displayOutput: curr.displayName || "Bo'sh",
        };
      },
    },
    {
      name: 'recent_actions',
      description: "So'nggi bajarilgan asboblar tarixini ko'rish",
      parametersHint: '{"limit": "10"}',
      async execute(args) {
        const limit = Math.min(30, Math.max(1, Number(args.limit || 10)));
        const logs = StorageService.getToolLogs().slice(-limit);
        if (!logs.length) return { output: "Amallar tarixi bo'sh.", displayInput: 'Tarix', displayOutput: "Bo'sh" };
        return {
          output: logs.map((l) => `${new Date(l.timestamp).toLocaleTimeString()} • ${l.toolName} [${l.status}]: ${l.summary}`).join('\n'),
          displayInput: 'Tarix',
          displayOutput: `${logs.length} ta`,
        };
      },
    },
  ];
}
