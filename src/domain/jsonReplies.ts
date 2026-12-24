export interface ToolCallSpec {
  name: string;
  arguments: Record<string, string>;
}

export type AgentPlanDecision =
  | { type: 'final' }
  | { type: 'tool'; call: ToolCallSpec };

export interface Reformulation {
  queries: string[];
  needsSearch: boolean;
}

function extractJsonObject(raw: string): Record<string, unknown> | null {
  const cleaned = raw
    .replace(/```json/gi, '')
    .replace(/```/g, '')
    .trim();
  const start = cleaned.indexOf('{');
  const end = cleaned.lastIndexOf('}');
  if (start === -1 || end === -1 || end <= start) return null;
  try {
    return JSON.parse(cleaned.slice(start, end + 1));
  } catch {
    return null;
  }
}

export const JsonReplies = {
  agentDecision(raw: string): AgentPlanDecision {
    const obj = extractJsonObject(raw);
    if (!obj) return { type: 'final' };
    const action = String(obj.action || '').toLowerCase().trim();
    if (action === 'tool' && typeof obj.tool === 'string' && obj.tool.trim()) {
      const argsObj =
        obj.args && typeof obj.args === 'object' && !Array.isArray(obj.args)
          ? (obj.args as Record<string, unknown>)
          : {};
      const args: Record<string, string> = {};
      Object.entries(argsObj).forEach(([k, v]) => {
        if (v !== undefined && v !== null) args[k] = String(v);
      });
      return {
        type: 'tool',
        call: { name: obj.tool.trim(), arguments: args },
      };
    }
    return { type: 'final' };
  },

  reformulation(raw: string, fallbackQuery: string, maxQueries = 3): Reformulation {
    const obj = extractJsonObject(raw);
    if (!obj) {
      return { queries: [fallbackQuery], needsSearch: false };
    }
    const needsSearch = obj.needs_search === true || obj.needsSearch === true;
    const queriesRaw = Array.isArray(obj.queries) ? obj.queries : [];
    const queries = queriesRaw
      .map((q) => String(q).trim())
      .filter(Boolean)
      .slice(0, maxQueries);
    return {
      queries: queries.length > 0 ? queries : [fallbackQuery],
      needsSearch,
    };
  },

  related(raw: string): string[] {
    const obj = extractJsonObject(raw);
    if (!obj || !Array.isArray(obj.related)) return [];
    return obj.related
      .map((q) => String(q).trim())
      .filter(Boolean)
      .slice(0, 3);
  },
};
