export interface Reformulation {
  queries: string[];
  needsSearch: boolean;
  language: string;
}

export type AgentPlanDecision =
  | { type: 'final' }
  | { type: 'tool'; name: string; args: Record<string, string> };

function extractJsonObject(raw: string): string | null {
  const start = raw.indexOf('{');
  const end = raw.lastIndexOf('}');
  if (start >= 0 && end > start) {
    return raw.slice(start, end + 1);
  }
  return null;
}

export function parseReformulation(
  raw: string,
  fallbackQuestion: string,
  maxQueries = 4,
): Reformulation {
  const fallback: Reformulation = {
    queries: [fallbackQuestion],
    needsSearch: true,
    language: '',
  };
  const body = extractJsonObject(raw);
  if (!body) return fallback;
  try {
    const parsed = JSON.parse(body);
    const needsSearch = parsed.needs_search !== false;
    const queries = Array.isArray(parsed.queries)
      ? parsed.queries
          .map((q: unknown) => String(q ?? '').trim())
          .filter(Boolean)
          .slice(0, maxQueries)
      : [];
    return {
      needsSearch,
      queries: !needsSearch ? [] : queries.length > 0 ? queries : [fallbackQuestion],
      language: typeof parsed.language === 'string' ? parsed.language : '',
    };
  } catch {
    return fallback;
  }
}

export function parseRelatedQuestions(raw: string): string[] {
  const body = extractJsonObject(raw);
  if (!body) return [];
  try {
    const parsed = JSON.parse(body);
    if (!Array.isArray(parsed.related)) return [];
    return parsed.related
      .map((item: unknown) => String(item ?? '').trim())
      .filter(Boolean)
      .slice(0, 3);
  } catch {
    return [];
  }
}

export function parseAgentDecision(raw: string): AgentPlanDecision {
  const body = extractJsonObject(raw);
  if (!body) return { type: 'final' };
  try {
    const parsed = JSON.parse(body);
    const action = String(parsed.action ?? '').toLowerCase();
    const tool = String(parsed.tool ?? '').trim();
    if (action === 'tool' && tool) {
      const rawArgs = parsed.args && typeof parsed.args === 'object' ? parsed.args : {};
      const args: Record<string, string> = {};
      for (const [k, v] of Object.entries(rawArgs)) {
        args[k] = typeof v === 'string' ? v : JSON.stringify(v);
      }
      return { type: 'tool', name: tool, args };
    }
    return { type: 'final' };
  } catch {
    return { type: 'final' };
  }
}
