import { AiProviderType, ProviderCapabilities } from '../types/models';

export interface ProviderPreset {
  name: string;
  baseUrl: string;
  defaultModel: string;
  providerType: AiProviderType;
}

export const API_PRESETS: ProviderPreset[] = [
  {
    name: 'OpenRouter',
    baseUrl: 'https://openrouter.ai/api/v1',
    defaultModel: 'openai/gpt-4o-mini',
    providerType: 'OPENAI_COMPAT',
  },
  {
    name: 'Google Gemini',
    baseUrl: 'https://generativelanguage.googleapis.com/v1beta',
    defaultModel: 'gemini-2.5-flash',
    providerType: 'GEMINI',
  },
  {
    name: 'OpenAI',
    baseUrl: 'https://api.openai.com/v1',
    defaultModel: 'gpt-4o-mini',
    providerType: 'OPENAI_COMPAT',
  },
  {
    name: 'Groq',
    baseUrl: 'https://api.groq.com/openai/v1',
    defaultModel: 'llama-3.3-70b-versatile',
    providerType: 'OPENAI_COMPAT',
  },
  {
    name: 'Perplexity',
    baseUrl: 'https://api.perplexity.ai',
    defaultModel: 'sonar',
    providerType: 'OPENAI_COMPAT',
  },
  {
    name: 'Ollama (Local)',
    baseUrl: 'http://localhost:11434/v1',
    defaultModel: 'llama3.2',
    providerType: 'OPENAI_COMPAT',
  },
];

export const IMAGE_GEN_PRESETS = [
  { name: 'OpenAI DALL-E', baseUrl: 'https://api.openai.com/v1', model: 'dall-e-3' },
  { name: 'Together Flux', baseUrl: 'https://api.together.xyz/v1', model: 'black-forest-labs/FLUX.1-schnell' },
  { name: 'Fireworks SDXL', baseUrl: 'https://api.fireworks.ai/inference/v1', model: 'accounts/fireworks/models/stable-diffusion-xl-1024-v1-0' },
];

export function detectByKey(apiKey: string): ProviderPreset | null {
  const k = apiKey.trim();
  if (!k) return null;
  if (k.startsWith('sk-or-')) return API_PRESETS[0];
  if (k.startsWith('AIza')) return API_PRESETS[1];
  if (k.startsWith('gsk_')) return API_PRESETS[3];
  if (k.startsWith('pplx-')) return API_PRESETS[4];
  if (k.startsWith('xai-')) {
    return { name: 'xAI (Grok)', baseUrl: 'https://api.x.ai/v1', defaultModel: 'grok-2-latest', providerType: 'OPENAI_COMPAT' };
  }
  if (k.startsWith('tgp_v1_')) {
    return { name: 'Together AI', baseUrl: 'https://api.together.xyz/v1', defaultModel: 'meta-llama/Llama-3.3-70B-Instruct-Turbo', providerType: 'OPENAI_COMPAT' };
  }
  if (k.startsWith('fw_')) {
    return { name: 'Fireworks AI', baseUrl: 'https://api.fireworks.ai/inference/v1', defaultModel: 'accounts/fireworks/models/llama-v3p3-70b-instruct', providerType: 'OPENAI_COMPAT' };
  }
  if (k.startsWith('sk-')) return API_PRESETS[2];
  return null;
}

export function looksLikeKey(raw: string): boolean {
  const k = raw.trim();
  return (
    k.startsWith('sk-') ||
    k.startsWith('AIza') ||
    k.startsWith('gsk_') ||
    k.startsWith('pplx-') ||
    k.startsWith('xai-') ||
    k.startsWith('tgp_v1_') ||
    k.startsWith('fw_') ||
    k.startsWith('tvly-') ||
    k.startsWith('ghp_') ||
    k.startsWith('github_pat_')
  );
}

export function maskApiKey(key: string): string {
  const trimmed = key.trim();
  if (!trimmed) return '';
  if (trimmed.length <= 8) return '••••••••';
  return `${trimmed.slice(0, 4)}••••••••${trimmed.slice(-4)}`;
}

export function detectProviderType(baseUrl: string, apiKey = ''): AiProviderType {
  const lower = baseUrl.trim().toLowerCase();
  if (lower.includes('generativelanguage.googleapis.com') || apiKey.trim().startsWith('AIza')) {
    return 'GEMINI';
  }
  return 'OPENAI_COMPAT';
}

export function isLocalUrl(url: string): boolean {
  const lower = url.toLowerCase();
  return lower.includes('localhost') || lower.includes('127.0.0.1') || lower.includes('10.0.2.2');
}

export function friendlyHttpError(status: number, body = ''): string {
  const lower = body.toLowerCase();
  if (status === 401 || status === 403) {
    return "API kalit noto'g'ri, muddati tugagan yoki ruxsati yetarli emas. Sozlamalarda kalitni tekshiring.";
  }
  if (status === 402 || lower.includes('insufficient_quota') || lower.includes('billing') || lower.includes('credit')) {
    return "API hisobida balans yoki bepul limit tugagan (Quota/Billing). Boshqa model yoki kalit kiriting.";
  }
  if (status === 404) {
    return "Tanlangan model yoki API manzili topilmadi (404). Model nomini tekshiring.";
  }
  if (status === 429) {
    return "So'rovlar limiti oshib ketdi (429). Biroz kuting yoki zaxira modelga o'ting.";
  }
  if (status >= 500) {
    return "AI provayder serverida vaqtincha nosozlik (5xx). Qayta urinib ko'ring.";
  }
  return body ? `HTTP ${status}: ${body.slice(0, 220)}` : `HTTP ${status} xatosi`;
}

export function isLikelyVisionModel(model: string): boolean {
  const m = model.toLowerCase();
  return (
    m.includes('gemini') ||
    m.includes('gpt-4o') ||
    m.includes('gpt-4.1') ||
    m.includes('gpt-4-turbo') ||
    m.includes('claude-3') ||
    m.includes('claude-4') ||
    m.includes('vision') ||
    m.includes('vl') ||
    m.includes('pixtral') ||
    m.includes('qwen2.5-vl') ||
    m.includes('llama-3.2-11b-vision') ||
    m.includes('llama-3.2-90b-vision')
  );
}

export function isLikelyTextChatModel(modelId: string): boolean {
  const m = modelId.toLowerCase();
  return (
    !m.includes('embedding') &&
    !m.includes('whisper') &&
    !m.includes('tts') &&
    !m.includes('dall-e') &&
    !m.includes('moderation') &&
    !m.includes('imagen')
  );
}

export function inferCapabilitiesFromBase(baseUrl: string, discoveredModels: string[] = []): ProviderCapabilities {
  const lower = baseUrl.toLowerCase();
  const isOpenAi = lower.includes('api.openai.com');
  const isGemini = lower.includes('generativelanguage.googleapis.com');
  const isOpenRouter = lower.includes('openrouter.ai');
  const isGroq = lower.includes('api.groq.com');
  const isTogether = lower.includes('api.together.xyz');
  return {
    baseUrl,
    supportsVision: isOpenAi || isGemini || isOpenRouter || discoveredModels.some(isLikelyVisionModel),
    supportsToolCalling: isOpenAi || isGemini || isOpenRouter || isGroq || isTogether,
    supportsImageGeneration: isOpenAi || isTogether || lower.includes('fireworks'),
    supportsSpeechToText: isOpenAi || isGroq,
    supportsTextToSpeech: isOpenAi,
    discoveredModels,
    checkedAt: Date.now(),
  };
}
