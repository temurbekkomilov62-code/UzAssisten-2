import { JsonReplies } from './jsonReplies';
import { SystemPrompts } from './systemPrompts';
import type { PipelineStepStatus } from './askPipeline';
import { AiClient } from '../services/aiClient';
import { getAgentTools } from '../services/agentTools';
import { DangerousActionPolicy } from './dangerousActionPolicy';
import { SearchClient } from '../services/searchClient';
import { selectRelevantTools } from './smartToolFilter';
import {
  extractGitHubRepoFromText,
  formatPickedFilesForPrompt,
  pickRelevantGitHubFiles,
  pickRelevantWorkspaceFiles,
  type PickedFileResult,
} from '../services/smartFilePicker';
import { StorageService } from '../services/storage';
import type {
  AgentTaskStep,
  Attachment,
  ChatMessage,
  PromptContext,
  SearchMode,
  Source,
  ToolStep,
} from '../types/models';

export interface MultiAgentCallbacks {
  onStatus: (step: PipelineStepStatus) => void;
  onTaskSteps: (steps: AgentTaskStep[]) => void;
  onToolStep: (step: ToolStep) => void;
  onSources: (sources: Source[]) => void;
  onToken: (chunk: string) => void;
  onRelated: (questions: string[]) => void;
}

function parsePlanBullets(raw: string): string[] {
  const cleaned = raw
    .replace(/```json\s*/gi, '')
    .replace(/```/g, '')
    .trim();

  // Try JSON object first
  const start = cleaned.indexOf('{');
  const end = cleaned.lastIndexOf('}');
  if (start >= 0 && end > start) {
    try {
      const obj = JSON.parse(cleaned.slice(start, end + 1)) as { steps?: unknown; plan?: unknown };
      const arr = Array.isArray(obj.steps) ? obj.steps : Array.isArray(obj.plan) ? obj.plan : [];
      const items = arr.map((x) => String(x).trim()).filter(Boolean).slice(0, 5);
      if (items.length > 0) return items;
    } catch {
      // fallback to lines
    }
  }

  return cleaned
    .split('\n')
    .map((line) => line.replace(/^\s*(?:[-*•]|\d+[.)])\s*/, '').trim())
    .filter((line) => line.length >= 6 && line.length <= 160)
    .slice(0, 5);
}

function isConversationalPrompt(text: string): boolean {
  const cleaned = text.toLowerCase().replace(/[!?.,…:;()"]/g, '').trim();
  if (!cleaned || cleaned.length > 40) return false;
  if (/(https?:\/\/|\/|@|\.ts|\.js|\.py|\.json|github|fayl|file|rasm|image|kod|code|pdf|excel|docs|mail|gmail|calendar|telegram|slack)/i.test(cleaned)) {
    return false;
  }
  const exactOrPrefix =
    /^(salom+|assalomu?\s*alaykum|va\s*alaykum|qalesan|qalaysiz|qandaysiz|yaxshimisiz|ishlar\s*qalay|rahmat|katta\s*rahmat|tashakkur|ok|okay|xo'?p|hop|ha|yo'?q|tushundim|zo'?r|hello|hi|hey|good\s*(morning|afternoon|evening)|thanks|thank\s*you|привет|здравствуй(те)?|как\s*дела|спасибо|пока|xayr|bye)(\s+(do'?stim|aka|uka|opa|singil|bro|bot|uzassistent|assistent|hammaga|jamoa))?$/i;
  return exactOrPrefix.test(cleaned);
}

function makeInitialSteps(): AgentTaskStep[] {
  return [
    {
      id: 'picker',
      role: 'PICKER',
      title: 'Kontekst tayyorlash',
      status: 'in_progress',
    },
    {
      id: 'planner',
      role: 'PLANNER',
      title: 'Reja tuzish',
      status: 'pending',
    },
    {
      id: 'builder',
      role: 'BUILDER',
      title: 'Javob yozish',
      status: 'pending',
    },
    {
      id: 'reviewer',
      role: 'REVIEWER',
      title: 'Tekshirish',
      status: 'pending',
    },
  ];
}

export async function runMultiAgentTeamPipeline(params: {
  history: ChatMessage[];
  question: string;
  mode: SearchMode;
  ctx: PromptContext;
  attachments: Attachment[];
  useTools: boolean;
  useWebSearch: boolean;
  signal: AbortSignal;
  callbacks: MultiAgentCallbacks;
}): Promise<{
  answer: string;
  sources: Source[];
  toolSteps: ToolStep[];
  related: string[];
  taskSteps: AgentTaskStep[];
}> {
  const { history, question, mode, ctx, attachments, useTools, useWebSearch, signal, callbacks } = params;
  const toolSteps: ToolStep[] = [];
  const toolImages: Attachment[] = [];

  // Fast-path for greetings & short casual replies: never expose multi-agent process
  if (attachments.length === 0 && isConversationalPrompt(question)) {
    callbacks.onStatus('ANSWERING');
    const answer = await AiClient.streamWithFallback(
      [
        {
          id: 0,
          conversationId: 0,
          role: 'SYSTEM',
          content: SystemPrompts.main(ctx, 'QUICK', [], []),
          createdAt: Date.now(),
          sources: [],
          related: [],
          attachments: [],
          toolSteps: [],
        },
        ...history.slice(-10).map((m) => ({
          ...m,
          attachments: [],
          sources: [],
          related: [],
          toolSteps: [],
          taskSteps: undefined,
        })),
        {
          id: 1,
          conversationId: 0,
          role: 'USER',
          content: question,
          createdAt: Date.now(),
          sources: [],
          related: [],
          attachments: [],
          toolSteps: [],
        },
      ],
      callbacks.onToken,
      { signal },
    );
    return { answer, sources: [], toolSteps: [], related: [], taskSteps: [] };
  }

  let steps = makeInitialSteps();

  const updateStep = (
    id: string,
    patch: Partial<Pick<AgentTaskStep, 'status' | 'note' | 'title'>>,
  ) => {
    steps = steps.map((s) => (s.id === id ? { ...s, ...patch } : s));
    callbacks.onTaskSteps([...steps]);
  };

  callbacks.onTaskSteps([...steps]);
  callbacks.onStatus('USING_TOOLS');

  // 1. SMART FILE PICKER AGENT
  let pickedFiles: PickedFileResult[] = [];
  try {
    const repoSlug = extractGitHubRepoFromText(question);
    const workspacePicked = await pickRelevantWorkspaceFiles(question, 4);
    let githubPicked: PickedFileResult[] = [];
    if (repoSlug) {
      githubPicked = await pickRelevantGitHubFiles(repoSlug, question, 3).catch(() => []);
    }
    pickedFiles = [...githubPicked, ...workspacePicked].slice(0, 5);
    updateStep('picker', {
      status: 'done',
      note:
        pickedFiles.length > 0
          ? `${pickedFiles.length} ta mos fayl tanlandi`
          : 'Qo‘shimcha fayl talab qilinmadi',
    });
  } catch {
    updateStep('picker', { status: 'done', note: 'Umumiy kontekst bilan davom etiladi' });
  }

  if (signal.aborted) {
    return { answer: '', sources: [], toolSteps, related: [], taskSteps: steps };
  }

  // 2. PLANNER AGENT
  updateStep('planner', { status: 'in_progress' });
  const pickedContextText = formatPickedFilesForPrompt(pickedFiles);
  let planItems: string[] = [];
  try {
    const plannerLangHint =
      ctx.language === 'RU'
        ? 'На русском языке'
        : ctx.language === 'EN'
          ? 'In English'
          : 'O‘zbek tilida (lotin yozuvida)';
    const rawPlan = await AiClient.completeWithFallback(
      [
        {
          id: 0,
          conversationId: 0,
          role: 'SYSTEM',
          content: `Sen UzAssistent Jamoasining Rejalovchi (PLANNER) subagentisan.
Foydalanuvchi vazifasini bajarish uchun 3-4 ta qisqa, aniq harakat qadamini tuz.
Faqat JSON qaytar: {"steps": ["qadam 1", "qadam 2", "qadam 3"]}.
Til: ${plannerLangHint}.`,
          createdAt: Date.now(),
          sources: [],
          related: [],
          attachments: [],
          toolSteps: [],
        },
        {
          id: 1,
          conversationId: 0,
          role: 'USER',
          content: pickedContextText
            ? `Vazifa: ${question}\n\nSaralangan fayllar:\n${pickedContextText.slice(0, 2600)}`
            : `Vazifa: ${question}`,
          createdAt: Date.now(),
          sources: [],
          related: [],
          attachments: [],
          toolSteps: [],
        },
      ],
      { signal, temperature: 0.15 },
    );
    planItems = parsePlanBullets(rawPlan);
    updateStep('planner', {
      status: 'done',
      note: planItems.length > 0 ? `${planItems.length} bosqichli reja tuzildi` : 'Reja tayyor',
    });
  } catch (err) {
    if ((err as Error).name === 'AbortError') throw err;
    updateStep('planner', { status: 'done', note: 'To‘g‘ridan-to‘g‘ri ijroga o‘tildi' });
  }

  // Optional targeted tool execution before Builder
  const allTools = useTools ? getAgentTools() : [];
  const toolFilterText = planItems.length > 0 ? `${question} ${planItems.join(' ')}` : question;
  const tools = allTools.length > 0 ? selectRelevantTools(allTools, toolFilterText, 8) : [];
  const hasImages = attachments.some((a) => a.mimeType.startsWith('image/') && a.base64Data);
  if (tools.length > 0 && !hasImages && !signal.aborted) {
    const toolMap = new Map(tools.map((t) => [t.name, t]));
    const scratch: string[] = [];
    for (let stepIndex = 0; stepIndex < 3; stepIndex++) {
      if (signal.aborted) break;
      let rawDecision = '';
      try {
        rawDecision = await AiClient.completeWithFallback(
          [
            {
              id: 0,
              conversationId: 0,
              role: 'SYSTEM',
              content: SystemPrompts.toolPlanner(ctx.language, tools, ctx.date, ctx),
              createdAt: Date.now(),
              sources: [],
              related: [],
              attachments: [],
              toolSteps: [],
            },
            {
              id: 1,
              conversationId: 0,
              role: 'USER',
              content:
                scratch.length === 0
                  ? `${question}${planItems.length ? `\nReja: ${planItems.join('; ')}` : ''}`
                  : `${question}\n\nOldingi tool natijalari:\n${scratch.join('\n')}`,
              createdAt: Date.now(),
              sources: [],
              related: [],
              attachments: [],
              toolSteps: [],
            },
          ],
          { signal, temperature: 0.1 },
        );
      } catch (err) {
        if ((err as Error).name === 'AbortError') throw err;
        break;
      }
      const decision = JsonReplies.agentDecision(rawDecision);
      if (decision.type === 'final') break;
      const tool = toolMap.get(decision.call.name);
      if (!tool) break;
      const res = await tool.execute(decision.call.arguments);
      const step: ToolStep = {
        id: crypto.randomUUID(),
        toolName: tool.name,
        inputSummary: `#${stepIndex + 1} ${res.displayInput || Object.values(decision.call.arguments).join(', ')}`,
        outputSummary: res.displayOutput || res.output.slice(0, 180),
        actionType: res.actionType,
        actionPayload: res.actionPayload,
        isBlocked: res.isBlocked,
      };
      step.isDangerous = DangerousActionPolicy.isDangerous(step);
      StorageService.appendToolLog({
        toolName: tool.name,
        status: res.isBlocked ? 'BLOCKED' : 'SUCCESS',
        summary: `${step.inputSummary} -> ${step.outputSummary}`,
      });
      toolSteps.push(step);
      if (res.attachedImage) toolImages.push(res.attachedImage);
      callbacks.onToolStep(step);
      scratch.push(`[Tool #${stepIndex + 1}] ${tool.name}: ${res.output.slice(0, 900)}`);
      if (step.isDangerous || step.isBlocked || step.actionType === 'APPLY_FILE_DIFF') break;
    }
  }

  // Optional Web Search
  let sources: Source[] = [];
  if (useWebSearch && mode !== 'QUICK' && !signal.aborted) {
    callbacks.onStatus('SEARCHING');
    const found = await SearchClient.search(question, 5);
    sources = found.slice(0, 5).map((s, idx) => ({ ...s, index: idx + 1 }));
    if (sources.length > 0) callbacks.onSources(sources);
  }

  // 3. BUILDER AGENT (Streams primary response)
  updateStep('builder', {
    status: 'in_progress',
    note: toolSteps.length > 0 ? `${toolSteps.length} ta asbob ishlatildi` : 'Javob yozilmoqda...',
  });
  callbacks.onStatus('ANSWERING');

  const mergedFileContext = [ctx.fileContext, pickedContextText].filter(Boolean).join('\n\n');
  const planNote =
    planItems.length > 0
      ? `\n\nJamoa rejasi (Rejalovchi subagent):\n${planItems.map((p, i) => `${i + 1}. ${p}`).join('\n')}`
      : '';
  const builderCtx: PromptContext = {
    ...ctx,
    fileContext: mergedFileContext,
    spaceInstructions: `${ctx.spaceInstructions}${planNote}`.trim(),
  };

  let answer = '';
  try {
    answer = await AiClient.streamWithFallback(
      [
        {
          id: 0,
          conversationId: 0,
          role: 'SYSTEM',
          content: SystemPrompts.main(builderCtx, mode, sources, toolSteps),
          createdAt: Date.now(),
          sources: [],
          related: [],
          attachments: [],
          toolSteps: [],
        },
        ...history.slice(-10).map((m) => ({
          ...m,
          attachments: [],
          sources: [],
          related: [],
          toolSteps: [],
          taskSteps: undefined,
        })),
        {
          id: 1,
          conversationId: 0,
          role: 'USER',
          content: question,
          createdAt: Date.now(),
          sources: [],
          related: [],
          attachments: [...attachments, ...toolImages],
          toolSteps: [],
        },
      ],
      callbacks.onToken,
      { signal },
    );
    updateStep('builder', { status: 'done', note: 'Asosiy javob tayyor' });
  } catch (err) {
    updateStep('builder', { status: 'failed', note: 'Xato yuz berdi' });
    throw err;
  }

  // 4. REVIEWER AGENT
  if (answer.trim().length > 80 && !signal.aborted) {
    updateStep('reviewer', { status: 'in_progress', note: 'Sifat va xavfsizlik tekshirilmoqda...' });
    try {
      const reviewLang =
        ctx.language === 'RU'
          ? 'Отвечай кратко на русском.'
          : ctx.language === 'EN'
            ? 'Reply concisely in English.'
            : 'Qisqa qilib o‘zbek tilida (lotin) yoz.';
      const reviewRaw = await AiClient.completeWithFallback(
        [
          {
            id: 0,
            conversationId: 0,
            role: 'SYSTEM',
            content: `Sen UzAssistent Jamoasining Tekshiruvchi (REVIEWER) subagentisan.
Javobni mantiq, texnik xato, chekka holatlar va xavfsizlik bo‘yicha tekshir.
Faqat 2-3 ta qisqa punkt yoz (maksimal 60 so‘z). Agar jiddiy muammo bo‘lmasa, tasdiqlab 1 ta foydali maslahat ber. ${reviewLang}`,
            createdAt: Date.now(),
            sources: [],
            related: [],
            attachments: [],
            toolSteps: [],
          },
          {
            id: 1,
            conversationId: 0,
            role: 'USER',
            content: `Savol: ${question}\n\nTekshiriladigan javob:\n${answer.slice(0, 2600)}`,
            createdAt: Date.now(),
            sources: [],
            related: [],
            attachments: [],
            toolSteps: [],
          },
        ],
        { signal, temperature: 0.2 },
      );
      const cleanReview = reviewRaw.trim();
      if (cleanReview) {
        const heading =
          ctx.language === 'RU'
            ? 'Проверка ревьюера'
            : ctx.language === 'EN'
              ? 'Reviewer Check'
              : 'Tekshiruv xulosasi';
        const appended = `\n\n---\n### ${heading}\n${cleanReview}`;
        answer += appended;
        callbacks.onToken(appended);
      }
      updateStep('reviewer', { status: 'done', note: 'Tekshiruv yakunlandi' });
    } catch {
      updateStep('reviewer', { status: 'done', note: 'Tekshiruv o‘tkazib yuborildi' });
    }
  } else {
    updateStep('reviewer', { status: 'done', note: 'Qisqa javob — tekshiruv shart emas' });
  }

  let related: string[] = [];
  if (answer.trim() && !signal.aborted) {
    try {
      const relRaw = await AiClient.completeWithFallback(
        [
          {
            id: 0,
            conversationId: 0,
            role: 'SYSTEM',
            content: SystemPrompts.related(ctx.language),
            createdAt: Date.now(),
            sources: [],
            related: [],
            attachments: [],
            toolSteps: [],
          },
          {
            id: 1,
            conversationId: 0,
            role: 'USER',
            content: `Savol: ${question}\nJavob: ${answer.slice(0, 1400)}`,
            createdAt: Date.now(),
            sources: [],
            related: [],
            attachments: [],
            toolSteps: [],
          },
        ],
        { signal, temperature: 0.3 },
      );
      related = JsonReplies.related(relRaw);
      if (related.length > 0) callbacks.onRelated(related);
    } catch {
      // ignore related errors
    }
  }

  return { answer, sources, toolSteps, related, taskSteps: steps };
}
