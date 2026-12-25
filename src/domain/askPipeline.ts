import { DangerousActionPolicy } from '../domain/dangerousActionPolicy';
import { JsonReplies } from '../domain/jsonReplies';
import { SystemPrompts } from '../domain/systemPrompts';
import { AiClient } from '../services/aiClient';
import { getAgentTools } from '../services/agentTools';
import { SearchClient } from '../services/searchClient';
import { StorageService } from '../services/storage';
import { selectRelevantTools } from './smartToolFilter';
import type {
  Attachment,
  ChatMessage,
  PromptContext,
  SearchMode,
  Source,
  ToolStep,
} from '../types/models';

export type PipelineStepStatus = 'USING_TOOLS' | 'REFORMULATING' | 'SEARCHING' | 'ANSWERING';

export interface AskPipelineCallbacks {
  onStatus: (step: PipelineStepStatus) => void;
  onToolStep: (step: ToolStep) => void;
  onSources: (sources: Source[]) => void;
  onToken: (chunk: string) => void;
  onRelated: (questions: string[]) => void;
}

export async function runFreeModePipeline(params: {
  history: ChatMessage[];
  question: string;
  mode: SearchMode;
  ctx: PromptContext;
  attachments: Attachment[];
  signal: AbortSignal;
  callbacks: AskPipelineCallbacks;
}): Promise<{ answer: string; sources: Source[]; toolSteps: ToolStep[]; related: string[] }> {
  const { history, question, mode, ctx, attachments, signal, callbacks } = params;
  callbacks.onStatus('ANSWERING');
  const messages: ChatMessage[] = [
    {
      id: 0,
      conversationId: 0,
      role: 'SYSTEM',
      content: SystemPrompts.main(ctx, mode, [], []),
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
      attachments,
      toolSteps: [],
    },
  ];
  const answer = await AiClient.streamWithFallback(messages, callbacks.onToken, { signal });
  return { answer, sources: [], toolSteps: [], related: [] };
}

export async function runAskPipeline(params: {
  history: ChatMessage[];
  question: string;
  mode: SearchMode;
  ctx: PromptContext;
  attachments: Attachment[];
  useTools: boolean;
  useWebSearch: boolean;
  signal: AbortSignal;
  callbacks: AskPipelineCallbacks;
}): Promise<{ answer: string; sources: Source[]; toolSteps: ToolStep[]; related: string[] }> {
  const { history, question, mode, ctx, attachments, useTools, useWebSearch, signal, callbacks } = params;
  const toolSteps: ToolStep[] = [];
  const trimmedQ = question.trim();

  const isConversational =
    trimmedQ.length < 28 &&
    /^(salom|assalomu?\s+alaykum|hello|hi|hey|привет|rahmat|ok|xo'?p|ha|yo'?q|qalesan|qalaysiz)[!?. \s]*$/i.test(
      trimmedQ,
    );

  const allTools = useTools ? getAgentTools() : [];
  const lastUserHint = [...history]
    .reverse()
    .find((m) => m.role === 'USER')
    ?.content.slice(0, 180) || '';
  const filterText = trimmedQ.length < 28 && lastUserHint ? `${trimmedQ} ${lastUserHint}` : trimmedQ;
  const tools = allTools.length > 0 ? selectRelevantTools(allTools, filterText, 8) : [];
  const toolImages: Attachment[] = [];
  const hasImages = attachments.some((a) => a.mimeType.startsWith('image/') && a.base64Data);

  if (tools.length > 0 && !hasImages && !isConversational) {
    callbacks.onStatus('USING_TOOLS');
    const toolMap = new Map(tools.map((t) => [t.name, t]));
    const scratch: string[] = [];
    const recentHistory = history.slice(-2).map((m) => ({
      ...m,
      content: m.content.slice(0, 300),
      attachments: [],
      sources: [],
      related: [],
      toolSteps: [],
    }));

    for (let stepIndex = 0; stepIndex < 6; stepIndex++) {
      if (signal.aborted) break;
      const plannerPrompt: ChatMessage[] = [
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
        ...recentHistory,
        {
          id: 1,
          conversationId: 0,
          role: 'USER',
          content:
            scratch.length === 0 ? question : `${question}\n\nOldingi natijalar:\n${scratch.join('\n')}`,
          createdAt: Date.now(),
          sources: [],
          related: [],
          attachments: [],
          toolSteps: [],
        },
      ];

      let rawDecision = '';
      try {
        rawDecision = await AiClient.completeWithFallback(plannerPrompt, { signal, temperature: 0.1 });
      } catch (err) {
        if ((err as Error).name === 'AbortError') throw err;
        break;
      }

      const decision = JsonReplies.agentDecision(rawDecision);
      if (decision.type === 'final') break;

      const tool = toolMap.get(decision.call.name);
      if (!tool) break;

      const res = await tool.execute(decision.call.arguments);
      const stepNum = stepIndex + 1;
      const step: ToolStep = {
        id: crypto.randomUUID(),
        toolName: tool.name,
        inputSummary: `#${stepNum} ${res.displayInput || Object.values(decision.call.arguments).join(', ')}`,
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
      scratch.push(`[Qadam ${stepNum}] ${tool.name}: ${res.output.slice(0, 900)}`);

      if (step.isDangerous || step.isBlocked) break;
    }
  }

  const handledLocally =
    toolSteps.length > 0 && mode === 'QUICK' && toolSteps.every((s) => s.toolName !== 'fetch_url');

  let sources: Source[] = [];
  if (useWebSearch && !handledLocally && !isConversational) {
    callbacks.onStatus('REFORMULATING');
    let queries = [question];
    let needsSearch = mode !== 'QUICK';
    try {
      const refRaw = await AiClient.completeWithFallback(
        [
          {
            id: 0,
            conversationId: 0,
            role: 'SYSTEM',
            content:
              mode === 'DEEP'
                ? SystemPrompts.plan(ctx.language)
                : SystemPrompts.reformulate(ctx.language),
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
            content: question,
            createdAt: Date.now(),
            sources: [],
            related: [],
            attachments: [],
            toolSteps: [],
          },
        ],
        { signal, temperature: 0.1 },
      );
      const parsed = JsonReplies.reformulation(refRaw, question, mode === 'DEEP' ? 6 : 3);
      queries = parsed.queries;
      needsSearch = mode === 'DEEP' ? true : parsed.needsSearch;
    } catch (err) {
      if ((err as Error).name === 'AbortError') throw err;
    }

    if (needsSearch && queries.length > 0) {
      callbacks.onStatus('SEARCHING');
      const allSources: Source[] = [];
      for (const q of queries.slice(0, 3)) {
        if (signal.aborted) break;
        const found = await SearchClient.search(q, 5);
        allSources.push(...found);
      }
      const deduped = new Map<string, Source>();
      allSources.forEach((s) => {
        if (!deduped.has(s.url)) deduped.set(s.url, s);
      });
      sources = Array.from(deduped.values())
        .slice(0, 6)
        .map((s, idx) => ({ ...s, index: idx + 1 }));
      if (sources.length > 0) callbacks.onSources(sources);
    }
  }

  callbacks.onStatus('ANSWERING');
  const finalMessages: ChatMessage[] = [
    {
      id: 0,
      conversationId: 0,
      role: 'SYSTEM',
      content: SystemPrompts.main(ctx, mode, sources, toolSteps),
      createdAt: Date.now(),
      sources: [],
      related: [],
      attachments: [],
      toolSteps: [],
    },
    ...history.slice(-12).map((m) => ({
      ...m,
      attachments: [],
      sources: [],
      related: [],
      toolSteps: [],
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
  ];

  const answer = await AiClient.streamWithFallback(finalMessages, callbacks.onToken, { signal });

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

  return { answer, sources, toolSteps, related };
}
