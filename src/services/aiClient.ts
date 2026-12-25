import { ApiConfigPolicy } from '../domain/apiConfigPolicy';
import { StorageService } from './storage';
import type { AiConfig, ChatMessage, DiscoveredModel } from '../types/models';

export interface CompletionOptions {
  signal?: AbortSignal;
  temperature?: number;
}

function normalizeBaseUrl(url: string): string {
  return url.trim().replace(/\/+$/, '');
}

function isGeminiNativeUrl(baseUrl: string): boolean {
  return baseUrl.toLowerCase().includes('generativelanguage.googleapis.com');
}

function toOpenAiMessages(messages: ChatMessage[]) {
  return messages.map((m) => {
    const role = m.role.toLowerCase() === 'tool' ? 'user' : m.role.toLowerCase();
    const images = (m.attachments || []).filter((a) => a.mimeType.startsWith('image/') && a.base64Data);
    if (role === 'user' && images.length > 0) {
      const contentParts: Array<Record<string, unknown>> = [];
      if (m.content) contentParts.push({ type: 'text', text: m.content });
      images.forEach((img) => {
        contentParts.push({
          type: 'image_url',
          image_url: { url: `data:${img.mimeType};base64,${img.base64Data}` },
        });
      });
      return { role: 'user', content: contentParts };
    }
    return { role, content: m.content };
  });
}

function estimateTokens(text: string): number {
  return Math.max(1, Math.ceil(text.length / 4));
}

function buildFreePrompt(messages: ChatMessage[]): string {
  const system = messages
    .filter((m) => m.role === 'SYSTEM')
    .map((m) => m.content.trim())
    .filter(Boolean)
    .join('\n\n');
  const dialog = messages
    .filter((m) => m.role !== 'SYSTEM')
    .slice(-10)
    .map((m) => {
      const who = m.role === 'USER' ? 'Foydalanuvchi' : m.role === 'ASSISTANT' ? 'Assistent' : 'Xizmat';
      return `${who}: ${m.content.trim()}`;
    })
    .filter((line) => line.length > 6)
    .join('\n\n');
  const full = [system, dialog, 'Assistent:'].filter(Boolean).join('\n\n');
  return full.length > 2000 ? `${full.slice(0, 500)}\n\n${full.slice(-1400)}` : full;
}

async function callFreeMode(
  cfg: AiConfig,
  messages: ChatMessage[],
  onToken: (chunk: string) => void,
  options?: CompletionOptions,
): Promise<string> {
  const base = normalizeBaseUrl(cfg.baseUrl);
  const prompt = buildFreePrompt(messages);
  const promptTextEst = messages.map((m) => m.content).join('\n');
  const resp = await fetch(`${base}/${encodeURIComponent(prompt)}`, {
    method: 'GET',
    headers: { Accept: 'text/plain' },
    signal: options?.signal,
  });
  if (!resp.ok) {
    const detail = await resp.text().catch(() => '');
    if (resp.status === 402 || resp.status === 429) {
      throw new Error(ApiConfigPolicy.ERROR_FREE_LIMIT);
    }
    throw new Error(ApiConfigPolicy.friendlyHttpError(resp.status, detail));
  }
  const raw = (await resp.text()).trim();
  if (!raw) throw new Error(ApiConfigPolicy.ERROR_PROVIDER_SERVER);
  onToken(raw);
  StorageService.recordTokens(estimateTokens(promptTextEst), estimateTokens(raw));
  return raw;
}

async function callSingleProviderStream(
  cfg: AiConfig,
  messages: ChatMessage[],
  onToken: (chunk: string) => void,
  options?: CompletionOptions,
): Promise<string> {
  const base = normalizeBaseUrl(cfg.baseUrl);
  if (ApiConfigPolicy.isFreeModeUrl(base)) {
    return callFreeMode(cfg, messages, onToken, options);
  }
  const promptTextEst = messages.map((m) => m.content).join('\n');

  if (isGeminiNativeUrl(base)) {
    const systemMsg = messages.find((m) => m.role === 'SYSTEM')?.content;
    const contents = messages
      .filter((m) => m.role !== 'SYSTEM')
      .map((m) => {
        const parts: Array<Record<string, unknown>> = [];
        if (m.content) parts.push({ text: m.content });
        (m.attachments || [])
          .filter((a) => a.mimeType.startsWith('image/') && a.base64Data)
          .forEach((img) => {
            parts.push({ inline_data: { mime_type: img.mimeType, data: img.base64Data } });
          });
        return {
          role: m.role === 'ASSISTANT' ? 'model' : 'user',
          parts,
        };
      });

    const endpoint = `${base}/models/${encodeURIComponent(cfg.model)}:streamGenerateContent?alt=sse&key=${encodeURIComponent(cfg.apiKey)}`;
    const body: Record<string, unknown> = { contents };
    if (systemMsg) body.system_instruction = { parts: [{ text: systemMsg }] };

    const resp = await fetch(endpoint, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
      signal: options?.signal,
    });
    if (!resp.ok) {
      const detail = await resp.text().catch(() => '');
      throw new Error(ApiConfigPolicy.friendlyHttpError(resp.status, detail));
    }

    const reader = resp.body?.getReader();
    if (!reader) throw new Error('Stream reader unavailable');
    const decoder = new TextDecoder();
    let buffer = '';
    let fullText = '';

    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      const lines = buffer.split('\n');
      buffer = lines.pop() ?? '';
      for (const line of lines) {
        const trimmed = line.trim();
        if (!trimmed.startsWith('data:')) continue;
        const jsonStr = trimmed.slice(5).trim();
        if (!jsonStr || jsonStr === '[DONE]') continue;
        try {
          const parsed = JSON.parse(jsonStr);
          const text = parsed?.candidates?.[0]?.content?.parts?.[0]?.text;
          if (typeof text === 'string' && text.length > 0) {
            fullText += text;
            onToken(text);
          }
          if (parsed?.usageMetadata) {
            // final chunk usage captured below if present
          }
        } catch {
          // ignore malformed SSE fragment
        }
      }
    }
    StorageService.recordTokens(estimateTokens(promptTextEst), estimateTokens(fullText));
    return fullText;
  }

  // OpenAI-compatible SSE streaming
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
  };
  if (cfg.apiKey.trim()) {
    headers.Authorization = `Bearer ${cfg.apiKey.trim()}`;
  }
  if (base.includes('openrouter.ai')) {
    headers['HTTP-Referer'] = window.location.origin;
    headers['X-Title'] = 'UzAssistent';
  }

  const resp = await fetch(`${base}/chat/completions`, {
    method: 'POST',
    headers,
    body: JSON.stringify({
      model: cfg.model,
      messages: toOpenAiMessages(messages),
      stream: true,
      temperature: options?.temperature ?? 0.5,
      stream_options: { include_usage: true },
    }),
    signal: options?.signal,
  });

  if (!resp.ok) {
    const detail = await resp.text().catch(() => '');
    throw new Error(ApiConfigPolicy.friendlyHttpError(resp.status, detail));
  }

  const reader = resp.body?.getReader();
  if (!reader) throw new Error('Stream reader unavailable');
  const decoder = new TextDecoder();
  let buffer = '';
  let fullText = '';
  let usagePrompt = 0;
  let usageCompletion = 0;

  while (true) {
    const { value, done } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    const lines = buffer.split('\n');
    buffer = lines.pop() ?? '';
    for (const line of lines) {
      const trimmed = line.trim();
      if (!trimmed.startsWith('data:')) continue;
      const jsonStr = trimmed.slice(5).trim();
      if (!jsonStr || jsonStr === '[DONE]') continue;
      try {
        const parsed = JSON.parse(jsonStr);
        const delta = parsed?.choices?.[0]?.delta?.content;
        if (typeof delta === 'string' && delta.length > 0) {
          fullText += delta;
          onToken(delta);
        }
        if (parsed?.usage) {
          usagePrompt = Number(parsed.usage.prompt_tokens || 0);
          usageCompletion = Number(parsed.usage.completion_tokens || 0);
        }
      } catch {
        // ignore partial SSE line
      }
    }
  }

  StorageService.recordTokens(
    usagePrompt || estimateTokens(promptTextEst),
    usageCompletion || estimateTokens(fullText),
  );
  return fullText;
}

async function callSingleProviderComplete(
  cfg: AiConfig,
  messages: ChatMessage[],
  options?: CompletionOptions,
): Promise<string> {
  const base = normalizeBaseUrl(cfg.baseUrl);
  if (ApiConfigPolicy.isFreeModeUrl(base)) {
    return callFreeMode(cfg, messages, () => {}, options);
  }
  const promptTextEst = messages.map((m) => m.content).join('\n');

  if (isGeminiNativeUrl(base)) {
    const systemMsg = messages.find((m) => m.role === 'SYSTEM')?.content;
    const contents = messages
      .filter((m) => m.role !== 'SYSTEM')
      .map((m) => ({
        role: m.role === 'ASSISTANT' ? 'model' : 'user',
        parts: [{ text: m.content }],
      }));

    const endpoint = `${base}/models/${encodeURIComponent(cfg.model)}:generateContent?key=${encodeURIComponent(cfg.apiKey)}`;
    const body: Record<string, unknown> = { contents };
    if (systemMsg) body.system_instruction = { parts: [{ text: systemMsg }] };

    const resp = await fetch(endpoint, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
      signal: options?.signal,
    });
    if (!resp.ok) {
      const detail = await resp.text().catch(() => '');
      throw new Error(ApiConfigPolicy.friendlyHttpError(resp.status, detail));
    }
    const json = await resp.json();
    const out = String(json?.candidates?.[0]?.content?.parts?.[0]?.text || '');
    StorageService.recordTokens(estimateTokens(promptTextEst), estimateTokens(out));
    return out;
  }

  const headers: Record<string, string> = { 'Content-Type': 'application/json' };
  if (cfg.apiKey.trim()) headers.Authorization = `Bearer ${cfg.apiKey.trim()}`;

  const resp = await fetch(`${base}/chat/completions`, {
    method: 'POST',
    headers,
    body: JSON.stringify({
      model: cfg.model,
      messages: toOpenAiMessages(messages),
      stream: false,
      temperature: options?.temperature ?? 0.2,
    }),
    signal: options?.signal,
  });

  if (!resp.ok) {
    const detail = await resp.text().catch(() => '');
    throw new Error(ApiConfigPolicy.friendlyHttpError(resp.status, detail));
  }
  const json = await resp.json();
  const out = String(json?.choices?.[0]?.message?.content || '');
  const uPrompt = Number(json?.usage?.prompt_tokens || estimateTokens(promptTextEst));
  const uComp = Number(json?.usage?.completion_tokens || estimateTokens(out));
  StorageService.recordTokens(uPrompt, uComp);
  return out;
}

function buildProviderChain(): AiConfig[] {
  const primary = StorageService.getAiConfig();
  const extras = StorageService.getExtraModels().map((p) => ({
    baseUrl: p.baseUrl,
    apiKey: p.apiKey || primary.apiKey,
    model: p.model,
  }));
  const usable = [primary, ...extras].filter((c) => ApiConfigPolicy.isConfigUsable(c));
  return usable.length > 0 ? usable : [ApiConfigPolicy.freeModeConfig()];
}

export const AiClient = {
  async streamWithFallback(
    messages: ChatMessage[],
    onToken: (chunk: string) => void,
    options?: CompletionOptions,
  ): Promise<string> {
    const chain = buildProviderChain();
    if (!chain.length) {
      throw new Error(ApiConfigPolicy.ERROR_EMPTY_KEY);
    }
    let lastError: unknown;
    for (const cfg of chain) {
      try {
        return await callSingleProviderStream(cfg, messages, onToken, options);
      } catch (err) {
        if ((err as Error)?.name === 'AbortError') throw err;
        lastError = err;
      }
    }
    throw lastError instanceof Error ? lastError : new Error('AI xatosi');
  },

  async completeWithFallback(
    messages: ChatMessage[],
    options?: CompletionOptions,
  ): Promise<string> {
    const chain = buildProviderChain();
    if (!chain.length) {
      throw new Error(ApiConfigPolicy.ERROR_EMPTY_KEY);
    }
    let lastError: unknown;
    for (const cfg of chain) {
      try {
        return await callSingleProviderComplete(cfg, messages, options);
      } catch (err) {
        if ((err as Error)?.name === 'AbortError') throw err;
        lastError = err;
      }
    }
    throw lastError instanceof Error ? lastError : new Error('AI xatosi');
  },

  async testAndDiscoverModels(cfg: AiConfig): Promise<{ ok: boolean; message: string; models: DiscoveredModel[] }> {
    const base = normalizeBaseUrl(cfg.baseUrl);
    if (!base) return { ok: false, message: 'Base URL kiritilmagan.', models: [] };

    try {
      if (isGeminiNativeUrl(base)) {
        const resp = await fetch(`${base}/models?key=${encodeURIComponent(cfg.apiKey.trim())}`);
        if (!resp.ok) {
          const detail = await resp.text().catch(() => '');
          return { ok: false, message: ApiConfigPolicy.friendlyHttpError(resp.status, detail), models: [] };
        }
        const json = await resp.json();
        const models: DiscoveredModel[] = (json.models || [])
          .map((m: Record<string, unknown>) => {
            const rawName = String(m.name || '').replace(/^models\//, '');
            return {
              id: rawName,
              name: String(m.displayName || rawName),
              supportsTools: true,
              supportsVision: rawName.includes('gemini'),
            };
          })
          .filter((m: DiscoveredModel) => Boolean(m.id));
        StorageService.saveDiscoveredModels(models);
        return { ok: true, message: `${models.length} ta Gemini modeli topildi`, models };
      }

      const headers: Record<string, string> = {};
      if (cfg.apiKey.trim()) headers.Authorization = `Bearer ${cfg.apiKey.trim()}`;
      const resp = await fetch(`${base}/models`, { headers });
      if (!resp.ok) {
        const detail = await resp.text().catch(() => '');
        return { ok: false, message: ApiConfigPolicy.friendlyHttpError(resp.status, detail), models: [] };
      }
      const json = await resp.json();
      const rawList = Array.isArray(json.data) ? json.data : Array.isArray(json.models) ? json.models : [];
      const models: DiscoveredModel[] = rawList
        .map((m: Record<string, unknown>) => {
          const id = String(m.id || m.name || '');
          const lower = id.toLowerCase();
          return {
            id,
            name: String(m.name || id),
            supportsTools: ApiConfigPolicy.supportsToolCalling(id, base),
            supportsVision: lower.includes('4o') || lower.includes('vision') || lower.includes('gemini') || lower.includes('claude-3'),
            isAudioStt: lower.includes('whisper'),
            isAudioTts: lower.includes('tts'),
            supportsImageOutput: lower.includes('dall-e') || lower.includes('imagen') || lower.includes('flux'),
          };
        })
        .filter((m: DiscoveredModel) => Boolean(m.id));
      StorageService.saveDiscoveredModels(models);
      return { ok: true, message: `${models.length} ta model aniqlandi`, models };
    } catch (err) {
      return {
        ok: false,
        message: ApiConfigPolicy.sanitizeErrorMessage((err as Error)?.message || "Ulanib bo'lmadi"),
        models: [],
      };
    }
  },
};
