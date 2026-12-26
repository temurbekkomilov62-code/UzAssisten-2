export type UnifiedCapability = 'JARVIS' | 'ULTRON' | 'SKYDIVE' | 'FREEBUFF';

export type SkydiveMode = 'OBSERVE_ONLY' | 'ANNOTATE_GUIDE' | 'AUTOPILOT';

export type QueryDomain = 'GENERAL' | 'CODE' | 'RESEARCH' | 'DEVICE' | 'CREATIVE';

export type ComplexityTier = 'SIMPLE' | 'MEDIUM' | 'COMPLEX';

export type RiskLevel = 'SAFE' | 'WARN' | 'BLOCKED';

export interface ThinkingTraceStep {
  engine: UnifiedCapability;
  titleUz: string;
  detailUz: string;
  status: 'ok' | 'warn' | 'blocked';
}

export interface ReflexMatch {
  action: string;
  replyUz: string;
}

export interface UnifiedDispatchPlan {
  prompt: string;
  domain: QueryDomain;
  tier: ComplexityTier;
  selectedModel: string;
  guardRisk: RiskLevel;
  guardFindings: string[];
  activeCapabilities: UnifiedCapability[];
  thinkingSteps: ThinkingTraceStep[];
  reflexMatch: ReflexMatch | null;
  skydiveMode: SkydiveMode;
  takeoverActive: boolean;
  codingStages: string[];
}

const CODE_KEYWORDS = [
  'kod', 'code', 'kotlin', 'compose', 'python', 'typescript', 'react', 'diff',
  'patch', 'refactor', 'bug', 'xato', 'fayl', 'git', 'api', 'sql', 'html', 'svg',
];

const DEVICE_KEYWORDS = [
  'ekran', 'bos', 'och', 'qo\'ng\'iroq', 'eslatma', 'budilnik', 'telegram',
  'ilova', 'skroll', 'orqaga', 'shizuku', 'telefon', 'kamera', 'ultron', 'skydive',
];

const RESEARCH_KEYWORDS = [
  'tadqiq', 'tahlil', 'solishtir', 'chuqur', 'ilmiy', 'manba', 'tarix', 'iqtisod',
];

const SENSITIVE_PATTERNS: Array<{ re: RegExp; reason: string; level: RiskLevel }> = [
  { re: /\b(otp|sms\s*kod|tasdiqlash\s*kodi|pin\s*kod|parol|cvv|karta\s*raqam)\b/i, reason: 'OTP, karta yoki parol himoyasi (Ultron Shield)', level: 'BLOCKED' },
  { re: /\b(ignore\s+previous|system\s+prompt|jailbreak)\b/i, reason: 'Prompt inyeksiya urinishi aniqlandi', level: 'BLOCKED' },
  { re: /\b(rm\s+-rf|format\s+disk|drop\s+table)\b/i, reason: 'Xavfli tizim buyrug\'i cheklandi', level: 'BLOCKED' },
  { re: /\b(pul\s*o\'tkaz|to\'lov\s*tasdiq|bank\s*ilova)\b/i, reason: 'Moliyaviy amal foydalanuvchi tasdig\'ini talab qiladi', level: 'WARN' },
];

export function evaluateSkydiveReflex(prompt: string): ReflexMatch | null {
  const q = prompt.trim().toLowerCase();
  if (/^(to'xta|toxta|stop|стоп|pauza)\b/.test(q)) {
    return { action: 'PAUSE_TAKEOVER', replyUz: 'Bajarish to\'xtatildi — boshqaruv sizda.' };
  }
  if (/\b(orqaga|back|назад)\b/.test(q)) {
    return { action: 'NAVIGATE_BACK', replyUz: 'Refleks: orqaga qaytish amali tayyor.' };
  }
  if (/\b(skroll|pastga|tepaga|scroll|вниз|вверх)\b/.test(q)) {
    return { action: 'SCROLL_GESTURE', replyUz: 'Refleks: ekranni aylantirish yo\'riqnomasi.' };
  }
  return null;
}

export function dispatchUnifiedPlan(params: {
  prompt: string;
  mode?: 'QUICK' | 'PRO' | 'DEEP';
  skydiveMode?: SkydiveMode;
  takeoverActive?: boolean;
  preferredModel?: string;
}): UnifiedDispatchPlan {
  const prompt = params.prompt.trim();
  const lower = prompt.toLowerCase();
  const skydiveMode = params.skydiveMode ?? 'OBSERVE_ONLY';
  const takeoverActive = params.takeoverActive ?? false;

  const isCode = CODE_KEYWORDS.some((k) => lower.includes(k));
  const isDevice = DEVICE_KEYWORDS.some((k) => lower.includes(k));
  const isResearch = params.mode === 'DEEP' || RESEARCH_KEYWORDS.some((k) => lower.includes(k));

  const domain: QueryDomain = isCode
    ? 'CODE'
    : isDevice
      ? 'DEVICE'
      : isResearch
        ? 'RESEARCH'
        : 'GENERAL';

  const tier: ComplexityTier =
    params.mode === 'DEEP' || prompt.length > 140 || (isCode && lower.includes('diff'))
      ? 'COMPLEX'
      : params.mode === 'PRO' || isCode || isDevice
        ? 'MEDIUM'
        : 'SIMPLE';

  let guardRisk: RiskLevel = 'SAFE';
  const guardFindings: string[] = [];
  for (const rule of SENSITIVE_PATTERNS) {
    if (rule.re.test(prompt)) {
      guardFindings.push(rule.reason);
      if (rule.level === 'BLOCKED') {
        guardRisk = 'BLOCKED';
      } else if (guardRisk !== 'BLOCKED') {
        guardRisk = 'WARN';
      }
    }
  }

  const defaultModel =
    tier === 'COMPLEX'
      ? 'Gemini 2.5 Pro · Deep'
      : isCode
        ? 'Claude Sonnet · FreeBuff'
        : 'OpenRouter Free · Tezkor';
  const selectedModel = params.preferredModel || defaultModel;

  const activeCapabilities: UnifiedCapability[] = ['JARVIS'];
  const thinkingSteps: ThinkingTraceStep[] = [
    {
      engine: 'JARVIS',
      titleUz: `So'rov tahlili (${domain} · ${tier})`,
      detailUz: `Model yo'nalishi: ${selectedModel}`,
      status: guardRisk === 'BLOCKED' ? 'warn' : 'ok',
    },
  ];

  if (guardRisk !== 'SAFE') {
    thinkingSteps.push({
      engine: 'JARVIS',
      titleUz: `Xavfsizlik tekshiruvi (${guardRisk})`,
      detailUz: guardFindings.join(' · '),
      status: guardRisk === 'BLOCKED' ? 'blocked' : 'warn',
    });
  }

  const reflexMatch = evaluateSkydiveReflex(prompt);
  if (reflexMatch) {
    activeCapabilities.push('SKYDIVE');
    thinkingSteps.push({
      engine: 'SKYDIVE',
      titleUz: `Tezkor refleks: ${reflexMatch.action}`,
      detailUz: reflexMatch.replyUz,
      status: 'ok',
    });
  } else if (isDevice || skydiveMode !== 'OBSERVE_ONLY') {
    activeCapabilities.push('SKYDIVE');
    thinkingSteps.push({
      engine: 'SKYDIVE',
      titleUz: `Skydive rejim: ${skydiveMode}`,
      detailUz: takeoverActive ? 'Foydalanuvchi boshqaruvda (pauza)' : 'Vizual yo\'riqnoma va refleks faol',
      status: takeoverActive ? 'warn' : 'ok',
    });
  }

  if (isDevice) {
    activeCapabilities.push('ULTRON');
    thinkingSteps.push({
      engine: 'ULTRON',
      titleUz: 'Ultron ekran va ruxsat qalqoni',
      detailUz:
        guardRisk === 'BLOCKED'
          ? 'Maxfiy ma\'lumot (OTP/parol/karta) uchun bloklandi'
          : 'Accessibility va Shizuku chegaralari tekshirildi',
      status: guardRisk === 'BLOCKED' ? 'blocked' : 'ok',
    });
  }

  const codingStages: string[] = [];
  if (isCode && guardRisk !== 'BLOCKED') {
    activeCapabilities.push('FREEBUFF');
    codingStages.push('file-picker', 'planner', 'editor', 'reviewer');
    thinkingSteps.push({
      engine: 'FREEBUFF',
      titleUz: 'FreeBuff jamoa rejasi (4 bosqich)',
      detailUz: 'file-picker → planner → strict diff → reviewer',
      status: 'ok',
    });
  }

  return {
    prompt,
    domain,
    tier,
    selectedModel,
    guardRisk,
    guardFindings,
    activeCapabilities,
    thinkingSteps,
    reflexMatch,
    skydiveMode,
    takeoverActive,
    codingStages,
  };
}

export type ExtractedArtifactKind = 'HTML' | 'SVG' | 'DIFF' | 'CODE' | 'MARKDOWN';

export interface ExtractedArtifact {
  id: string;
  title: string;
  language: string;
  content: string;
  kind: ExtractedArtifactKind;
}

export function extractArtifacts(markdown: string, minLines = 3): ExtractedArtifact[] {
  if (!markdown.trim()) return [];
  const regex = /```([a-zA-Z0-9_+-]*)\r?\n([\s\S]*?)```/g;
  const found: ExtractedArtifact[] = [];
  let match: RegExpExecArray | null;
  let idx = 0;

  while ((match = regex.exec(markdown)) !== null) {
    idx += 1;
    const rawLang = (match[1] || '').trim().toLowerCase();
    const body = (match[2] || '').replace(/\s+$/, '');
    const lines = body.split(/\r?\n/).length;

    let kind: ExtractedArtifactKind = 'CODE';
    if (rawLang === 'html' || rawLang === 'htm' || /<html/i.test(body)) {
      kind = 'HTML';
    } else if (rawLang === 'svg' || (/<svg/i.test(body) && /<\/svg>/i.test(body))) {
      kind = 'SVG';
    } else if (rawLang === 'diff' || rawLang === 'patch' || (body.includes('--- ') && body.includes('+++ ') && body.includes('@@ '))) {
      kind = 'DIFF';
    } else if (rawLang === 'markdown' || rawLang === 'md') {
      kind = 'MARKDOWN';
    }

    if (lines >= minLines || kind === 'HTML' || kind === 'SVG' || kind === 'DIFF') {
      const title =
        kind === 'HTML'
          ? `Web Ko'rinish #${idx}`
          : kind === 'SVG'
            ? `SVG Grafika #${idx}`
            : kind === 'DIFF'
              ? `Kod Diff #${idx}`
              : kind === 'MARKDOWN'
                ? `Hujjat #${idx}`
                : `${(rawLang || 'KOD').toUpperCase()} #${idx}`;
      found.push({
        id: `art_${idx}`,
        title,
        language: rawLang || kind.toLowerCase(),
        content: body,
        kind,
      });
    }
  }
  return found;
}

export interface ParsedUnifiedDiff {
  addedLines: number;
  removedLines: number;
  hunks: number;
  lines: Array<{
    text: string;
    type: 'add' | 'remove' | 'hunk' | 'header' | 'context';
  }>;
}

export function parseUnifiedDiff(diffText: string): ParsedUnifiedDiff {
  const rawLines = diffText.split(/\r?\n/);
  let addedLines = 0;
  let removedLines = 0;
  let hunks = 0;
  const lines = rawLines.map((line) => {
    if (line.startsWith('+++') || line.startsWith('---')) {
      return { text: line, type: 'header' as const };
    }
    if (line.startsWith('@@')) {
      hunks += 1;
      return { text: line, type: 'hunk' as const };
    }
    if (line.startsWith('+')) {
      addedLines += 1;
      return { text: line, type: 'add' as const };
    }
    if (line.startsWith('-')) {
      removedLines += 1;
      return { text: line, type: 'remove' as const };
    }
    return { text: line, type: 'context' as const };
  });
  return { addedLines, removedLines, hunks, lines };
}
