import {
  AiConfig,
  Attachment,
  ChatMessage,
  ModelProfile,
  PipelineProgress,
  SearchConfig,
  SearchFocus,
  SearchMode,
  Source,
  Space,
  ToolStep,
} from '../types/models';
import { selectRelevantDocumentChunks } from '../domain/documentRag';
import { parseAgentDecision, parseReformulation, parseRelatedQuestions } from '../domain/jsonReplies';
import {
  buildAgentPlannerPrompt,
  buildAnswerSystemPrompt,
  buildReformulationPrompt,
  buildRelatedQuestionsPrompt,
} from '../domain/systemPrompts';
import { formatConfirmationPrompt } from '../domain/dangerousActionPolicy';
import { completeAiWithFallback, streamAiWithFallback, UsageCallback } from './aiProvider';
import { runWebSearch } from './searchProvider';
import { describeToolsForPrompt, executeAgentTool, ToolContext } from './tools';

export interface AskPipelineParams {
  conversationId: string;
  question: string;
  history: ChatMessage[];
  attachments: Attachment[];
  mode: SearchMode;
  focus: SearchFocus;
  space?: Space | null;
  aiConfig: AiConfig;
  fallbacks: ModelProfile[];
  searchConfig: SearchConfig;
  webSearchFallbackEnabled: boolean;
  agentToolsEnabled: boolean;
  memoryFacts: string[];
  userName?: string;
  toolContext: ToolContext;
  signal: AbortSignal;
  onProgress: (p: PipelineProgress) => void;
  onToolStep: (step: ToolStep) => void;
  onSources: (sources: Source[]) => void;
  onToken: (delta: string) => void;
  onRelated: (questions: string[]) => void;
  onUsage: UsageCallback;
}

export interface AskPipelineResult {
  content: string;
  sources: Source[];
  toolSteps: ToolStep[];
  relatedQuestions: string[];
  thinkingSummary: string;
}

export async function runAskPipeline(params: AskPipelineParams): Promise<AskPipelineResult> {
  const {
    question,
    history,
    attachments,
    mode,
    focus,
    space,
    aiConfig,
    fallbacks,
    searchConfig,
    webSearchFallbackEnabled,
    agentToolsEnabled,
    memoryFacts,
    userName,
    toolContext,
    signal,
    onProgress,
    onToolStep,
    onSources,
    onToken,
    onRelated,
    onUsage,
  } = params;

  const todayStr = new Date().toLocaleString();
  const collectedSteps: ToolStep[] = [];
  const toolObservations: string[] = [];
  let pendingDangerPrompt: string | null = null;

  // 1. Agent Tool Loop (up to 4 iterations in PRO/DEEP or 2 in QUICK when enabled)
  if (agentToolsEnabled) {
    const maxSteps = mode === 'QUICK' ? 2 : 5;
    const seenCalls = new Set<string>();
    const toolsDesc = describeToolsForPrompt();

    for (let i = 0; i < maxSteps; i++) {
      if (signal.aborted) throw new DOMException('Aborted', 'AbortError');
      onProgress({ phase: 'AGENT_TOOL', label: `Agent tahlil qilmoqda (${i + 1}/${maxSteps})...` });

      const plannerMessages: ChatMessage[] = [
        {
          id: 'sys_plan',
          conversationId: params.conversationId,
          role: 'SYSTEM',
          content: buildAgentPlannerPrompt(toolsDesc, todayStr, memoryFacts),
          createdAt: Date.now(),
        },
        {
          id: 'usr_plan',
          conversationId: params.conversationId,
          role: 'USER',
          content:
            toolObservations.length === 0
              ? question
              : `${question}\n\nPrevious tool observations:\n${toolObservations.join('\n')}`,
          createdAt: Date.now(),
        },
      ];

      let rawDecision = '';
      try {
        rawDecision = await completeAiWithFallback(aiConfig, fallbacks, plannerMessages, signal, onUsage);
      } catch {
        break;
      }

      const decision = parseAgentDecision(rawDecision);
      if (decision.type === 'final') break;

      const sig = `${decision.name}:${JSON.stringify(decision.args)}`;
      if (seenCalls.has(sig)) break;
      seenCalls.add(sig);

      onProgress({ phase: 'AGENT_TOOL', label: `${decision.name} bajarilmoqda...` });
      const { step, observation, requiresConfirmation } = await executeAgentTool(
        decision.name,
        decision.args,
        toolContext,
      );
      collectedSteps.push(step);
      onToolStep(step);
      toolObservations.push(observation);

      if (requiresConfirmation) {
        pendingDangerPrompt = formatConfirmationPrompt(step);
        break;
      }
    }
  }

  // If dangerous confirmation is required, return concise prompt immediately
  if (pendingDangerPrompt) {
    onToken(pendingDangerPrompt);
    return {
      content: pendingDangerPrompt,
      sources: [],
      toolSteps: collectedSteps,
      relatedQuestions: [],
      thinkingSummary: 'Xavfli amal uchun tasdiq so‘raldi.',
    };
  }

  // 2. Query Reformulation & Web Search
  let sources: Source[] = [];
  let languageHint = '';
  const hasSearch = searchConfig.provider === 'TAVILY' && searchConfig.tavilyApiKey.trim() || webSearchFallbackEnabled;

  if (hasSearch && (mode !== 'QUICK' || question.length > 18)) {
    onProgress({ phase: 'PLANNING', label: 'Qidiruv rejasi tuzilmoqda...' });
    let queries = [question];
    let needsSearch = mode !== 'QUICK';

    try {
      const refRaw = await completeAiWithFallback(
        aiConfig,
        fallbacks,
        [
          {
            id: 'ref_sys',
            conversationId: params.conversationId,
            role: 'USER',
            content: buildReformulationPrompt(question, mode, focus, todayStr),
            createdAt: Date.now(),
          },
        ],
        signal,
        onUsage,
      );
      const parsed = parseReformulation(refRaw, question, mode === 'DEEP' ? 6 : 3);
      needsSearch = parsed.needsSearch;
      queries = parsed.queries;
      languageHint = parsed.language;
    } catch {
      // keep fallback
    }

    if (needsSearch && queries.length > 0) {
      onProgress({ phase: 'SEARCHING', label: `${queries.length} ta so‘rov bo‘yicha veb-qidiruv...` });
      sources = await runWebSearch(queries, searchConfig, webSearchFallbackEnabled, mode === 'DEEP' ? 8 : 5, signal);
      if (sources.length > 0) onSources(sources);
    }
  }

  // 3. Build context with Document RAG & Sources
  const docContextBlocks = attachments
    .filter((a) => a.kind === 'DOCUMENT' && a.textContent)
    .map((a) => `### Attached Document: ${a.name}\n${selectRelevantDocumentChunks(a.textContent!, question, 6000)}`);

  const sourceContext =
    sources.length > 0
      ? `### Web Search Sources\n` +
        sources.map((s) => `[${s.index}] ${s.title} (${s.domain})\nURL: ${s.url}\nSnippet: ${s.snippet}`).join('\n\n')
      : '';

  const toolContextBlock =
    toolObservations.length > 0
      ? `### Agent Tool Results\n${toolObservations.join('\n\n')}`
      : '';

  const systemPrompt = buildAnswerSystemPrompt({
    todayStr,
    mode,
    focus,
    spaceInstructions: space?.instructions,
    memoryFacts,
    hasSources: sources.length > 0,
    userName,
    languageHint,
  });

  const recentHistory = history.slice(-10).map((m) => ({
    ...m,
    attachments: m.id === history[history.length - 1]?.id ? m.attachments : [],
  }));

  const augmentedUserContent = [question, ...docContextBlocks, toolContextBlock, sourceContext]
    .filter((b) => b.trim().length > 0)
    .join('\n\n');

  const promptMessages: ChatMessage[] = [
    {
      id: 'ans_sys',
      conversationId: params.conversationId,
      role: 'SYSTEM',
      content: systemPrompt,
      createdAt: Date.now(),
    },
    ...recentHistory.filter((m) => m.role !== 'SYSTEM'),
    {
      id: 'ans_usr',
      conversationId: params.conversationId,
      role: 'USER',
      content: augmentedUserContent,
      attachments,
      createdAt: Date.now(),
    },
  ];

  // 4. Stream Final Answer
  onProgress({ phase: 'THINKING', label: 'Javob shakllantirilmoqda...' });
  const answer = await streamAiWithFallback(aiConfig, fallbacks, promptMessages, {
    signal,
    onUsage,
    onActiveProvider: (modelName, isFallback) => {
      onProgress({
        phase: 'STREAMING',
        label: isFallback ? `Zaxira model: ${modelName}` : modelName,
        activeProvider: modelName,
        isFallback,
      });
    },
    onToken,
  });

  // 5. Generate Related Questions (best-effort)
  let relatedQuestions: string[] = [];
  if (!signal.aborted && answer.trim().length > 40) {
    try {
      const relRaw = await completeAiWithFallback(
        aiConfig,
        fallbacks,
        [
          {
            id: 'rel_usr',
            conversationId: params.conversationId,
            role: 'USER',
            content: buildRelatedQuestionsPrompt(question, answer, languageHint),
            createdAt: Date.now(),
          },
        ],
        signal,
        onUsage,
      );
      relatedQuestions = parseRelatedQuestions(relRaw);
      if (relatedQuestions.length > 0) onRelated(relatedQuestions);
    } catch {
      // ignore
    }
  }

  return {
    content: answer,
    sources,
    toolSteps: collectedSteps,
    relatedQuestions,
    thinkingSummary:
      collectedSteps.length > 0 || sources.length > 0
        ? `${collectedSteps.length} asbob • ${sources.length} manba`
        : '',
  };
}
