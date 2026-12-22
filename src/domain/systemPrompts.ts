import { SearchFocus, SearchMode } from '../types/models';

export function buildReformulationPrompt(
  question: string,
  mode: SearchMode,
  focus: SearchFocus,
  todayStr: string,
): string {
  const targetCount = mode === 'DEEP' ? '4-6' : mode === 'PRO' ? '2-3' : '1-2';
  return `You are a search query planner. Current date: ${todayStr}. Search focus: ${focus}.
Decide whether the user's question needs live web search (current events, facts, documentation, prices, people, weather, recent stats) or can be answered purely offline (creative writing, pure coding/math, greeting, translation).
Return STRICT JSON only:
{"needs_search": true|false, "queries": ["query 1", ...], "language": "uz|ru|en"}
Generate up to ${targetCount} concise web search queries if needs_search is true.

Question: ${question}`;
}

export function buildRelatedQuestionsPrompt(
  question: string,
  answer: string,
  languageCode: string,
): string {
  return `Based on the user's question and assistant answer below, generate exactly 3 concise, insightful follow-up questions in the user's language (${languageCode || 'match user question'}).
Return STRICT JSON only: {"related": ["question 1", "question 2", "question 3"]}

Question: ${question}
Answer summary: ${answer.slice(0, 1200)}`;
}

export function buildAnswerSystemPrompt(params: {
  todayStr: string;
  mode: SearchMode;
  focus: SearchFocus;
  spaceInstructions?: string;
  memoryFacts?: string[];
  hasSources: boolean;
  userName?: string;
  languageHint?: string;
}): string {
  const parts: string[] = [
    `You are UzAssistent (also responds respectfully to "Jarvis"), a helpful, accurate Multi-AI Agent assistant.`,
    `Current date/time: ${params.todayStr}.`,
    `Always respond in the same language as the user's message (Uzbek, Russian, or English) unless requested otherwise.`,
  ];

  if (params.userName) {
    parts.push(`User name: ${params.userName}.`);
  }

  if (params.mode === 'DEEP') {
    parts.push(
      `Mode: DEEP RESEARCH. Provide a well-structured, thorough, analytical report with clear Markdown headings, bullet comparisons, and nuanced conclusions.`,
    );
  } else if (params.mode === 'PRO') {
    parts.push(`Mode: PRO AGENT. Be structured, technical, and comprehensive.`);
  } else {
    parts.push(`Mode: QUICK. Be crisp, direct, and easy to scan.`);
  }

  if (params.focus !== 'ALL') {
    parts.push(`Search Focus: ${params.focus}. Prioritize authoritative ${params.focus.toLowerCase()} context.`);
  }

  if (params.spaceInstructions?.trim()) {
    parts.push(`Space Instructions:\n${params.spaceInstructions.trim()}`);
  }

  if (params.memoryFacts && params.memoryFacts.length > 0) {
    parts.push(
      `Long-term user memory facts:\n${params.memoryFacts.map((f) => `- ${f}`).join('\n')}`,
    );
  }

  if (params.hasSources) {
    parts.push(
      `Web Search Sources are provided in the context. Cite factual claims inline using bracketed numbers like [1], [2] matching the provided source indices. Never fabricate source indices or URLs.`,
    );
  }

  return parts.join('\n\n');
}

export function buildAgentPlannerPrompt(
  toolsDescription: string,
  todayStr: string,
  memoryFacts: string[],
): string {
  const memBlock =
    memoryFacts.length > 0
      ? `\nKnown user memory:\n${memoryFacts.map((m) => `- ${m}`).join('\n')}`
      : '';

  return `You are UzAssistent Agent Planner. Today: ${todayStr}.${memBlock}
Available tools:
${toolsDescription}

If a tool is clearly needed to fulfill the user request (calculations, live URL reading, creating downloadable files, generating images, scheduling reminders, remembering user facts, GitHub inspection, opening connected web apps), respond with STRICT JSON:
{"action": "tool", "tool": "tool_name", "args": {"key": "value"}}

If enough information is already gathered or no tool is needed, respond with STRICT JSON:
{"action": "final"}`;
}
