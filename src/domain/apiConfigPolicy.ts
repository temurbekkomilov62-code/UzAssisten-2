import type { AiConfig } from '../types/models';

export interface VerifiedApiPreset {
  name: string;
  baseUrl: string;
  recommendedModel: string;
  toolCallingSupported: boolean;
  realtimeSupported: boolean;
  verified: boolean;
}

export type NetworkErrorKind = 'TIMEOUT' | 'NO_INTERNET' | 'UNKNOWN';

export const ApiConfigPolicy = {
  ERROR_INVALID_KEY: "API kalit noto'g'ri.",
  ERROR_QUOTA_OR_LIMIT: 'Balans yoki limit tugagan.',
  ERROR_MODEL_NOT_FOUND: 'Model topilmadi.',
  ERROR_PROVIDER_SERVER: "Provayder serverida xato. Keyinroq urinib ko'ring.",
  ERROR_TIMEOUT: 'Javob kelmadi. Internetni tekshiring.',
  ERROR_NO_INTERNET: "Internet aloqasi yo'q.",
  ERROR_EMPTY_KEY: 'API kalit kiritilmagan.',
  ERROR_FREE_LIMIT: 'Bepul rejimda har 45 soniyada 1 javob beriladi. Biroz kuting yoki Sozlamalarda API kalit kiriting.',
  FREE_MODE_BASE_URL: 'https://text.pollinations.ai',
  FREE_MODE_MODEL: 'openai-fast',
  NO_TOOL_CALLING_WARNING: 'Bu model amallarni bajara olmaydi.',
  UNVERIFIED_BADGE: 'tekshirilmagan',

  Presets: [
    {
      name: 'OpenRouter',
      baseUrl: 'https://openrouter.ai/api/v1',
      recommendedModel: 'openai/gpt-4o-mini',
      toolCallingSupported: true,
      realtimeSupported: false,
      verified: true,
    },
    {
      name: 'OpenAI',
      baseUrl: 'https://api.openai.com/v1',
      recommendedModel: 'gpt-4o-mini',
      toolCallingSupported: true,
      realtimeSupported: false,
      verified: true,
    },
    {
      name: 'Google Gemini',
      baseUrl: 'https://generativelanguage.googleapis.com/v1beta',
      recommendedModel: 'gemini-2.5-flash',
      toolCallingSupported: true,
      realtimeSupported: false,
      verified: true,
    },
    {
      name: 'Groq',
      baseUrl: 'https://api.groq.com/openai/v1',
      recommendedModel: 'llama-3.3-70b-versatile',
      toolCallingSupported: true,
      realtimeSupported: false,
      verified: true,
    },
    {
      name: 'Perplexity',
      baseUrl: 'https://api.perplexity.ai/orchestrator/v1',
      recommendedModel: 'sonar',
      toolCallingSupported: false,
      realtimeSupported: false,
      verified: true,
    },
    {
      name: 'Lokal Ollama',
      baseUrl: 'http://127.0.0.1:11434/v1',
      recommendedModel: 'llama3.2',
      toolCallingSupported: false,
      realtimeSupported: false,
      verified: true,
    },
    {
      name: 'APInex',
      baseUrl: 'https://api.apinex.bond/v1',
      recommendedModel: 'free/deepseek-v4-flash',
      toolCallingSupported: true,
      realtimeSupported: false,
      verified: false,
    },
    {
      name: 'Inception Labs',
      baseUrl: 'https://api.inceptionlabs.ai/v1',
      recommendedModel: 'mercury-2',
      toolCallingSupported: true,
      realtimeSupported: false,
      verified: true,
    },
    {
      name: 'Atria',
      baseUrl: 'https://api.atria.ai/v1',
      recommendedModel: 'deepseek-v3',
      toolCallingSupported: true,
      realtimeSupported: false,
      verified: false,
    },
    {
      name: 'DAL',
      baseUrl: 'https://api.dal.ai/v1',
      recommendedModel: 'deepseek-v3',
      toolCallingSupported: true,
      realtimeSupported: false,
      verified: false,
    },
  ] as VerifiedApiPreset[],

  maskApiKey(raw: string): string {
    const clean = raw.trim();
    if (!clean) return '';
    if (clean.length <= 6) return '••••';
    return `••••••••${clean.slice(-4)}`;
  },

  sanitizeErrorMessage(raw: string): string {
    let result = raw;
    result = result.replace(/Bearer\s+[A-Za-z0-9._\-+/=]+/gi, 'Bearer ••••');
    result = result.replace(/([?&]key=)[A-Za-z0-9._\-]+/gi, '$1••••');
    const patterns = [
      /sk-[A-Za-z0-9_\-]{8,}/g,
      /gsk_[A-Za-z0-9_\-]{8,}/g,
      /AIza[A-Za-z0-9_\-]{12,}/g,
      /pplx-[A-Za-z0-9_\-]{8,}/g,
      /xai-[A-Za-z0-9_\-]{8,}/g,
      /tgp_v1_[A-Za-z0-9_\-]{8,}/g,
      /fw_[A-Za-z0-9_\-]{8,}/g,
    ];
    patterns.forEach((p) => {
      result = result.replace(p, (m) => ApiConfigPolicy.maskApiKey(m));
    });
    return result.trim();
  },

  friendlyHttpError(statusCode: number, serverDetail = ''): string {
    const lower = serverDetail.toLowerCase();
    if (
      statusCode === 401 ||
      statusCode === 403 ||
      lower.includes('api_key_invalid') ||
      lower.includes('api key not valid')
    ) {
      return ApiConfigPolicy.ERROR_INVALID_KEY;
    }
    if (statusCode === 404 || (lower.includes('not found') && lower.includes('model'))) {
      return ApiConfigPolicy.ERROR_MODEL_NOT_FOUND;
    }
    if (
      statusCode === 402 ||
      statusCode === 429 ||
      lower.includes('resource_exhausted') ||
      lower.includes('quota')
    ) {
      return ApiConfigPolicy.ERROR_QUOTA_OR_LIMIT;
    }
    if (statusCode >= 500 && statusCode <= 599) {
      return ApiConfigPolicy.ERROR_PROVIDER_SERVER;
    }
    const clean = ApiConfigPolicy.sanitizeErrorMessage(serverDetail).slice(0, 140);
    return clean
      ? `Ulanish xatosi (HTTP ${statusCode}): ${clean}`
      : `Ulanish xatosi (HTTP ${statusCode}).`;
  },

  isVerifiedUrl(baseUrl: string): boolean {
    const normalized = baseUrl.trim().replace(/\/+$/, '').toLowerCase();
    if (!normalized) return false;
    return ApiConfigPolicy.Presets.some(
      (p) => p.verified && normalized.startsWith(p.baseUrl.replace(/\/+$/, '').toLowerCase()),
    );
  },

  presetForUrl(baseUrl: string): VerifiedApiPreset | null {
    const normalized = baseUrl.trim().replace(/\/+$/, '').toLowerCase();
    if (!normalized) return null;
    return (
      ApiConfigPolicy.Presets.find((p) =>
        normalized.startsWith(p.baseUrl.replace(/\/+$/, '').toLowerCase()),
      ) ?? null
    );
  },

  displayNameForUrl(baseUrl: string): string {
    const preset = ApiConfigPolicy.presetForUrl(baseUrl);
    if (preset) return preset.name;
    try {
      const u = new URL(baseUrl);
      return u.hostname;
    } catch {
      return baseUrl.trim();
    }
  },

  supportsToolCalling(modelId: string, baseUrl: string): boolean {
    const m = modelId.trim().toLowerCase();
    const u = baseUrl.trim().toLowerCase();
    if (!m) return false;
    if (u.includes('api.perplexity.ai')) return false;
    if (
      m.includes('whisper') ||
      m.includes('tts') ||
      m.includes('dall-e') ||
      m.includes('imagen') ||
      m.includes('embedding')
    ) {
      return false;
    }
    if (m.includes('sonar') || m.includes('r1-zero') || m.includes('flux')) return false;
    return (
      m.includes('gpt-4') ||
      m.includes('gpt-5') ||
      m.includes('o1') ||
      m.includes('o3') ||
      m.includes('o4') ||
      m.includes('gemini') ||
      m.includes('claude') ||
      m.includes('llama-3.3') ||
      m.includes('llama-3.1') ||
      m.includes('llama-4') ||
      m.includes('qwen') ||
      m.includes('mistral') ||
      m.includes('deepseek-chat') ||
      m.includes('deepseek-v3') ||
      m.includes('deepseek-v4') ||
      m.includes('mercury') ||
      m.includes('grok-3') ||
      m.includes('grok-4')
    );
  },

  isConfigUsable(cfg: AiConfig): boolean {
    const url = cfg.baseUrl.trim();
    if (!url || !cfg.model.trim()) return false;
    const isLocal = url.includes('127.0.0.1') || url.includes('localhost') || url.includes('ollama');
    return isLocal || cfg.apiKey.trim().length > 0;
  },

  isFreeModeUrl(baseUrl: string): boolean {
    return baseUrl.trim().toLowerCase().includes('text.pollinations.ai');
  },

  freeModeConfig(): AiConfig {
    return {
      baseUrl: ApiConfigPolicy.FREE_MODE_BASE_URL,
      apiKey: '',
      model: ApiConfigPolicy.FREE_MODE_MODEL,
    };
  },
};
