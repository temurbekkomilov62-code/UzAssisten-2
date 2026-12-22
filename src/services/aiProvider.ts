import {
  AiConfig,
  ChatMessage,
  ModelProfile,
  ProviderCapabilities,
  SttConfig,
  VoiceConfig,
} from '../types/models';
import {
  detectProviderType,
  friendlyHttpError,
  inferCapabilitiesFromBase,
  isLikelyTextChatModel,
} from '../domain/apiConfigPolicy';

export interface UsageCallback {
  (promptTokens: number, completionTokens: number): void;
}

export interface StreamOptions {
  signal?: AbortSignal;
  onToken: (delta: string) => void;
  onUsage?: UsageCallback;
  onActiveProvider?: (modelName: string, isFallback: boolean) => void;
}

function normalizeGeminiBase(baseUrl: string): string {
  return baseUrl.trim().replace(/\/+$/, '').replace(/\/openai$/i, '');
}

function normalizeGeminiModel(model: string): string {
  return model.trim().replace(/^models\//, '');
}

function estimateTokens(chars: number): number {
  return Math.max(1, Math.ceil(chars / 4));
}

function serializeMessagesForOpenAi(messages: ChatMessage[]) {
  return messages.map((m) => {
    const images = (m.attachments ?? []).filter((a) => a.kind === 'IMAGE' && a.base64Data);
    const role = m.role.toLowerCase();
    if (images.length === 0) {
      return { role, content: m.content };
    }
    return {
      role,
      content: [
        { type: 'text', text: m.content },
        ...images.map((img) => ({
          type: 'image_url',
          image_url: { url: `data:${img.mimeType};base64,${img.base64Data}` },
        })),
      ],
    };
  });
}

function serializeBodyForGemini(messages: ChatMessage[]) {
  const systemText = messages
    .filter((m) => m.role === 'SYSTEM' && m.content.trim())
    .map((m) => m.content.trim())
    .join('\n\n');

  const contents = messages
    .filter((m) => m.role !== 'SYSTEM')
    .map((m) => {
      const parts: Array<Record<string, unknown>> = [];
      if (m.content.trim()) parts.push({ text: m.content });
      for (const att of m.attachments ?? []) {
        if (att.kind === 'IMAGE' && att.base64Data) {
          parts.push({
            inlineData: {
              mimeType: att.mimeType,
              data: att.base64Data,
            },
          });
        }
      }
      return {
        role: m.role === 'ASSISTANT' ? 'model' : 'user',
        parts,
      };
    })
    .filter((c) => c.parts.length > 0);

  const body: Record<string, unknown> = { contents };
  if (systemText) {
    body.systemInstruction = { parts: [{ text: systemText }] };
  }
  return body;
}

async function streamOpenAiCompat(
  config: AiConfig,
  messages: ChatMessage[],
  opts: StreamOptions,
): Promise<string> {
  const base = config.baseUrl.trim().replace(/\/+$/, '');
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    Accept: 'text/event-stream',
  };
  if (config.apiKey.trim()) {
    headers['Authorization'] = `Bearer ${config.apiKey.trim()}`;
  }
  if (base.includes('openrouter.ai')) {
    headers['HTTP-Referer'] = typeof window !== 'undefined' ? window.location.origin : 'https://uzassistent.uz';
    headers['X-Title'] = 'UzAssistent';
  }

  const resp = await fetch(`${base}/chat/completions`, {
    method: 'POST',
    headers,
    signal: opts.signal,
    body: JSON.stringify({
      model: config.model,
      stream: true,
      messages: serializeMessagesForOpenAi(messages),
    }),
  });

  if (!resp.ok) {
    const errText = await resp.text().catch(() => '');
    throw new Error(friendlyHttpError(resp.status, errText));
  }

  const reader = resp.body?.getReader();
  if (!reader) throw new Error('Bo‘sh stream javobi');

  const decoder = new TextDecoder();
  let buffer = '';
  let fullText = '';
  let promptTok = 0;
  let compTok = 0;

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    const lines = buffer.split(/\r?\n/);
    buffer = lines.pop() ?? '';
    for (const line of lines) {
      if (!line.startsWith('data:')) continue;
      const payload = line.slice(5).trim();
      if (!payload || payload === '[DONE]') continue;
      try {
        const json = JSON.parse(payload);
        const delta = json.choices?.[0]?.delta?.content;
        if (typeof delta === 'string' && delta.length > 0) {
          fullText += delta;
          opts.onToken(delta);
        }
        if (json.usage) {
          promptTok = json.usage.prompt_tokens ?? json.usage.input_tokens ?? promptTok;
          compTok = json.usage.completion_tokens ?? json.usage.output_tokens ?? compTok;
        }
      } catch {
        // ignore partial json
      }
    }
  }

  if (opts.onUsage) {
    const p = promptTok || estimateTokens(messages.reduce((acc, m) => acc + m.content.length, 0));
    const c = compTok || estimateTokens(fullText.length);
    opts.onUsage(p, c);
  }
  return fullText;
}

async function completeOpenAiCompat(
  config: AiConfig,
  messages: ChatMessage[],
  signal?: AbortSignal,
  onUsage?: UsageCallback,
): Promise<string> {
  const base = config.baseUrl.trim().replace(/\/+$/, '');
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  };
  if (config.apiKey.trim()) {
    headers['Authorization'] = `Bearer ${config.apiKey.trim()}`;
  }
  if (base.includes('openrouter.ai')) {
    headers['HTTP-Referer'] = typeof window !== 'undefined' ? window.location.origin : 'https://uzassistent.uz';
    headers['X-Title'] = 'UzAssistent';
  }

  const resp = await fetch(`${base}/chat/completions`, {
    method: 'POST',
    headers,
    signal,
    body: JSON.stringify({
      model: config.model,
      stream: false,
      messages: serializeMessagesForOpenAi(messages),
    }),
  });

  const text = await resp.text().catch(() => '');
  if (!resp.ok) {
    throw new Error(friendlyHttpError(resp.status, text));
  }
  const json = JSON.parse(text);
  const answer = String(json.choices?.[0]?.message?.content ?? '');
  if (onUsage) {
    const p = json.usage?.prompt_tokens ?? estimateTokens(messages.reduce((a, m) => a + m.content.length, 0));
    const c = json.usage?.completion_tokens ?? estimateTokens(answer.length);
    onUsage(p, c);
  }
  return answer;
}

async function streamGemini(
  config: AiConfig,
  messages: ChatMessage[],
  opts: StreamOptions,
): Promise<string> {
  const base = normalizeGeminiBase(config.baseUrl || 'https://generativelanguage.googleapis.com/v1beta');
  const model = normalizeGeminiModel(config.model || 'gemini-2.5-flash');
  const url = `${base}/models/${model}:streamGenerateContent?alt=sse`;

  const resp = await fetch(url, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      'x-goog-api-key': config.apiKey.trim(),
    },
    signal: opts.signal,
    body: JSON.stringify(serializeBodyForGemini(messages)),
  });

  if (!resp.ok) {
    const errText = await resp.text().catch(() => '');
    throw new Error(friendlyHttpError(resp.status, errText));
  }

  const reader = resp.body?.getReader();
  if (!reader) throw new Error('Bo‘sh Gemini stream');

  const decoder = new TextDecoder();
  let buffer = '';
  let fullText = '';
  let promptTok = 0;
  let compTok = 0;

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    const lines = buffer.split(/\r?\n/);
    buffer = lines.pop() ?? '';
    for (const line of lines) {
      if (!line.startsWith('data:')) continue;
      const payload = line.slice(5).trim();
      if (!payload || payload === '[DONE]') continue;
      try {
        const json = JSON.parse(payload);
        const parts = json.candidates?.[0]?.content?.parts;
        if (Array.isArray(parts)) {
          for (const part of parts) {
            if (!part.thought && typeof part.text === 'string' && part.text.length > 0) {
              fullText += part.text;
              opts.onToken(part.text);
            }
          }
        }
        if (json.usageMetadata) {
          promptTok = json.usageMetadata.promptTokenCount ?? promptTok;
          compTok = json.usageMetadata.candidatesTokenCount ?? compTok;
        }
      } catch {
        // ignore partial chunk
      }
    }
  }

  if (opts.onUsage) {
    const p = promptTok || estimateTokens(messages.reduce((a, m) => a + m.content.length, 0));
    const c = compTok || estimateTokens(fullText.length);
    opts.onUsage(p, c);
  }
  return fullText;
}

async function completeGemini(
  config: AiConfig,
  messages: ChatMessage[],
  signal?: AbortSignal,
  onUsage?: UsageCallback,
): Promise<string> {
  const base = normalizeGeminiBase(config.baseUrl || 'https://generativelanguage.googleapis.com/v1beta');
  const model = normalizeGeminiModel(config.model || 'gemini-2.5-flash');
  const url = `${base}/models/${model}:generateContent`;

  const resp = await fetch(url, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'x-goog-api-key': config.apiKey.trim(),
    },
    signal,
    body: JSON.stringify(serializeBodyForGemini(messages)),
  });

  const text = await resp.text().catch(() => '');
  if (!resp.ok) {
    throw new Error(friendlyHttpError(resp.status, text));
  }
  const json = JSON.parse(text);
  const parts = json.candidates?.[0]?.content?.parts ?? [];
  const answer = Array.isArray(parts)
    ? parts.filter((p: { thought?: boolean; text?: string }) => !p.thought && p.text).map((p: { text: string }) => p.text).join('')
    : '';
  if (onUsage) {
    const p = json.usageMetadata?.promptTokenCount ?? estimateTokens(messages.reduce((a, m) => a + m.content.length, 0));
    const c = json.usageMetadata?.candidatesTokenCount ?? estimateTokens(answer.length);
    onUsage(p, c);
  }
  return answer;
}

function buildChain(primary: AiConfig, fallbacks: ModelProfile[]): AiConfig[] {
  const list: AiConfig[] = [primary];
  for (const prof of fallbacks) {
    if (!prof.enabled || !prof.model.trim() || !prof.baseUrl.trim()) continue;
    list.push({
      baseUrl: prof.baseUrl,
      model: prof.model,
      apiKey: prof.apiKey || primary.apiKey,
      providerType: prof.providerType,
    });
  }
  return list;
}

export async function streamAiWithFallback(
  primary: AiConfig,
  fallbacks: ModelProfile[],
  messages: ChatMessage[],
  opts: StreamOptions,
): Promise<string> {
  const chain = buildChain(primary, fallbacks);
  let lastError: Error | null = null;

  for (let i = 0; i < chain.length; i++) {
    const cfg = chain[i];
    if (!cfg.apiKey.trim() && !cfg.baseUrl.includes('localhost') && !cfg.baseUrl.includes('127.0.0.1')) {
      lastError = new Error('API kalit kiritilmagan. Sozlamalarda API kalitni kiriting.');
      continue;
    }
    let started = false;
    const providerType = cfg.providerType ?? detectProviderType(cfg.baseUrl, cfg.apiKey);
    try {
      const wrappedOpts: StreamOptions = {
        ...opts,
        onToken: (t) => {
          if (!started) {
            started = true;
            opts.onActiveProvider?.(cfg.model, i > 0);
          }
          opts.onToken(t);
        },
      };
      if (providerType === 'GEMINI') {
        return await streamGemini(cfg, messages, wrappedOpts);
      } else {
        return await streamOpenAiCompat(cfg, messages, wrappedOpts);
      }
    } catch (err) {
      if (opts.signal?.aborted) throw err;
      if (started) throw err;
      lastError = err instanceof Error ? err : new Error(String(err));
    }
  }
  throw lastError ?? new Error("Hech qanday AI provayder mavjud emas");
}

export async function completeAiWithFallback(
  primary: AiConfig,
  fallbacks: ModelProfile[],
  messages: ChatMessage[],
  signal?: AbortSignal,
  onUsage?: UsageCallback,
): Promise<string> {
  const chain = buildChain(primary, fallbacks);
  let lastError: Error | null = null;

  for (const cfg of chain) {
    if (!cfg.apiKey.trim() && !cfg.baseUrl.includes('localhost') && !cfg.baseUrl.includes('127.0.0.1')) {
      lastError = new Error('API kalit kiritilmagan');
      continue;
    }
    const providerType = cfg.providerType ?? detectProviderType(cfg.baseUrl, cfg.apiKey);
    try {
      if (providerType === 'GEMINI') {
        return await completeGemini(cfg, messages, signal, onUsage);
      } else {
        return await completeOpenAiCompat(cfg, messages, signal, onUsage);
      }
    } catch (err) {
      if (signal?.aborted) throw err;
      lastError = err instanceof Error ? err : new Error(String(err));
    }
  }
  throw lastError ?? new Error('AI so‘rov bajarilmadi');
}

export async function inspectProviderCapabilities(config: AiConfig): Promise<ProviderCapabilities> {
  const base = config.baseUrl.trim().replace(/\/+$/, '');
  const pType = config.providerType ?? detectProviderType(base, config.apiKey);
  try {
    if (pType === 'GEMINI') {
      const gBase = normalizeGeminiBase(base || 'https://generativelanguage.googleapis.com/v1beta');
      const resp = await fetch(`${gBase}/models`, {
        headers: { 'x-goog-api-key': config.apiKey.trim() },
      });
      if (!resp.ok) {
        const body = await resp.text().catch(() => '');
        return {
          ...inferCapabilitiesFromBase(base, []),
          error: friendlyHttpError(resp.status, body),
        };
      }
      const data = await resp.json();
      const models: string[] = (data.models ?? [])
        .map((m: { name?: string }) => normalizeGeminiModel(m.name ?? ''))
        .filter((id: string) => id && isLikelyTextChatModel(id))
        .slice(0, 60);
      return inferCapabilitiesFromBase(base, models);
    }

    const headers: Record<string, string> = { Accept: 'application/json' };
    if (config.apiKey.trim()) headers['Authorization'] = `Bearer ${config.apiKey.trim()}`;
    const resp = await fetch(`${base}/models`, { headers });
    if (!resp.ok) {
      const body = await resp.text().catch(() => '');
      return {
        ...inferCapabilitiesFromBase(base, []),
        error: friendlyHttpError(resp.status, body),
      };
    }
    const data = await resp.json();
    const rawList: Array<{ id?: string }> = data.data ?? data.models ?? [];
    const models = rawList
      .map((m) => m.id ?? '')
      .filter((id) => id && isLikelyTextChatModel(id))
      .slice(0, 120);
    return inferCapabilitiesFromBase(base, models);
  } catch (err) {
    return {
      ...inferCapabilitiesFromBase(base, []),
      error: err instanceof Error ? err.message : 'Tarmoq xatosi',
    };
  }
}

export async function generateAiImage(
  prompt: string,
  size: string,
  primary: AiConfig,
  imageConfig: { baseUrl: string; apiKey: string; model: string },
): Promise<string> {
  const apiKey = imageConfig.apiKey.trim() || primary.apiKey.trim();
  const base = (imageConfig.baseUrl.trim() || 'https://api.openai.com/v1').replace(/\/+$/, '');
  const model = imageConfig.model.trim() || 'dall-e-3';

  if (!apiKey) {
    throw new Error("Rasm yaratish uchun API kalit kiritilmagan (Sozlamalar -> AI Provayder).");
  }

  // If Gemini API key is configured without OpenAI image config, try Imagen 3 or Gemini image generation
  if (apiKey.startsWith('AIza') || base.includes('generativelanguage.googleapis.com')) {
    const resp = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/imagen-3.0-generate-002:predict`,
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'x-goog-api-key': apiKey,
        },
        body: JSON.stringify({
          instances: [{ prompt }],
          parameters: { sampleCount: 1 },
        }),
      },
    );
    if (!resp.ok) {
      const err = await resp.text().catch(() => '');
      throw new Error(friendlyHttpError(resp.status, err));
    }
    const data = await resp.json();
    const b64 = data.predictions?.[0]?.bytesBase64Encoded;
    if (!b64) throw new Error('Gemini Imagen rasm qaytarmadi');
    return `data:image/png;base64,${b64}`;
  }

  const resp = await fetch(`${base}/images/generations`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${apiKey}`,
    },
    body: JSON.stringify({
      model,
      prompt,
      n: 1,
      size: size || '1024x1024',
      response_format: 'b64_json',
    }),
  });

  if (!resp.ok) {
    const err = await resp.text().catch(() => '');
    throw new Error(friendlyHttpError(resp.status, err));
  }
  const data = await resp.json();
  const item = data.data?.[0];
  if (item?.b64_json) return `data:image/png;base64,${item.b64_json}`;
  if (item?.url) return item.url;
  throw new Error('Provayder rasm qaytarmadi');
}

export async function transcribeWithWhisper(
  audioBlob: Blob,
  sttConfig: SttConfig,
  fallbackApiKey: string,
): Promise<string> {
  const apiKey = sttConfig.apiKey.trim() || fallbackApiKey.trim();
  const base = (sttConfig.baseUrl.trim() || 'https://api.openai.com/v1').replace(/\/+$/, '');
  if (!apiKey) throw new Error('STT uchun API kalit kerak');

  const form = new FormData();
  form.append('file', audioBlob, 'recording.webm');
  form.append('model', sttConfig.model || 'whisper-1');
  if (sttConfig.language) {
    form.append('language', sttConfig.language.split('-')[0]);
  }

  const resp = await fetch(`${base}/audio/transcriptions`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${apiKey}` },
    body: form,
  });

  if (!resp.ok) {
    const err = await resp.text().catch(() => '');
    throw new Error(friendlyHttpError(resp.status, err));
  }
  const data = await resp.json();
  return String(data.text ?? '').trim();
}

export async function speakWithCloudTts(
  text: string,
  voiceConfig: VoiceConfig,
  fallbackApiKey: string,
): Promise<HTMLAudioElement | null> {
  const clean = text.replace(/[#*`_\[\]()]/g, ' ').replace(/\s+/g, ' ').trim().slice(0, 3500);
  if (!clean) return null;

  if (voiceConfig.provider === 'ELEVENLABS' && voiceConfig.ttsApiKey.trim()) {
    const voiceId = voiceConfig.ttsVoice.trim() || '21m00Tcm4TlvDq8ikWAM';
    const resp = await fetch(`https://api.elevenlabs.io/v1/text-to-speech/${voiceId}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'xi-api-key': voiceConfig.ttsApiKey.trim(),
      },
      body: JSON.stringify({
        text: clean,
        model_id: voiceConfig.ttsModel || 'eleven_multilingual_v2',
      }),
    });
    if (!resp.ok) return null;
    const blob = await resp.blob();
    const url = URL.createObjectURL(blob);
    return new Audio(url);
  }

  if (voiceConfig.provider === 'OPENAI_COMPAT') {
    const apiKey = voiceConfig.ttsApiKey.trim() || fallbackApiKey.trim();
    const base = (voiceConfig.ttsBaseUrl.trim() || 'https://api.openai.com/v1').replace(/\/+$/, '');
    if (!apiKey) return null;
    const resp = await fetch(`${base}/audio/speech`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${apiKey}`,
      },
      body: JSON.stringify({
        model: voiceConfig.ttsModel || 'tts-1',
        voice: voiceConfig.ttsVoice || 'alloy',
        input: clean,
      }),
    });
    if (!resp.ok) return null;
    const blob = await resp.blob();
    const url = URL.createObjectURL(blob);
    return new Audio(url);
  }

  return null;
}
