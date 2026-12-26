import { BlockedAppsPolicy } from '../domain/blockedAppsPolicy';
import { computeLineDiff, countDiffStats, type FileDiffPayload } from '../domain/diffUtils';
import { evaluateMathExpression } from '../domain/mathEvaluator';
import {
  fetchGitHubFile,
  fetchGitHubRepos,
  fetchInstagramProfile,
  fetchSpotifyPlayer,
  fetchTelegramUpdates,
  listSlackChannels,
  searchNotionPages,
} from './connectorsService';
import { DeviceWorkspaceService } from './deviceWorkspace';
import {
  appendGoogleDoc,
  createGoogleTask,
  deleteCalendarEvent,
  deleteDriveFile,
  listCalendarEvents,
  listDriveFiles,
  listGmailMessages,
  listGoogleTasks,
  readDriveFileText,
  readGmailMessage,
  readGoogleDoc,
  readGoogleSheet,
  renameDriveFile,
  replyGmailMessage,
  searchYouTube,
  updateCalendarEvent,
  updateGoogleSheet,
} from './googleWorkspace';
import {
  addInstagramComment,
  completeTodoistTask,
  createTodoistTask,
  createTrelloCard,
  fetchCurrencyRates,
  fetchInstagramComments,
  fetchInstagramInsights,
  fetchWeather,
  listDropbox,
  listOneDrive,
  listTodoistTasks,
  listTrelloBoards,
  listTrelloCards,
  readDocumentText,
  searchSpotify,
  sendInstagramDm,
  sendWhatsappMessage,
  spotifyControl,
  spotifyPlay,
  translateText,
  uploadDropbox,
  uploadOneDrive,
} from './extraConnectorsService';
import { scheduleAppReminder } from './nativeBridge';
import { getAllPhoneApps, resolveCatalogApp } from './phoneAppsCatalog';
import {
  formatPickedFilesForPrompt,
  pickRelevantGitHubFiles,
  pickRelevantWorkspaceFiles,
} from './smartFilePicker';
import { StorageService } from './storage';
import type { AgentToolMetadata } from '../domain/systemPrompts';
import type { Attachment } from '../types/models';

export interface ToolExecutionResult {
  output: string;
  displayInput: string;
  displayOutput: string;
  actionType?: string;
  actionPayload?: string;
  isBlocked?: boolean;
  attachedImage?: Attachment;
}

export interface WebAgentTool extends AgentToolMetadata {
  execute: (args: Record<string, string>) => Promise<ToolExecutionResult>;
}

/** Multi-page PDF writer (Helvetica / WinAnsi) with correct byte offsets and simple layout */
function buildPdfBlob(title: string, body: string): Blob {
  const winAnsiMap: Record<string, number> = {
    '\u2018': 0x91, '\u2019': 0x92, '\u201c': 0x93, '\u201d': 0x94,
    '\u2013': 0x96, '\u2014': 0x97, '\u2026': 0x85, '\u2022': 0x95, '\u20ac': 0x80,
  };
  const toBytes = (str: string): number[] => {
    const out: number[] = [];
    for (const ch of str) {
      const code = ch.codePointAt(0) ?? 0;
      if (code === 10) { out.push(10); continue; }
      if (code < 0x20) continue;
      if (code <= 0x7e) { out.push(code); continue; }
      const mapped = winAnsiMap[ch];
      if (mapped !== undefined) { out.push(mapped); continue; }
      if (code >= 0xa0 && code <= 0xff) { out.push(code); continue; }
      out.push(0x3f);
    }
    return out;
  };
  const esc = (str: string): string => {
    let out = '';
    for (const b of toBytes(str)) {
      if (b === 0x5c || b === 0x28 || b === 0x29) out += '\\' + String.fromCharCode(b);
      else if (b < 0x20 || b > 0x7e) out += '\\' + b.toString(8).padStart(3, '0');
      else out += String.fromCharCode(b);
    }
    return out;
  };

  const maxChars = 86;
  const sourceLines: string[] = [];
  if (title) sourceLines.push(title, '');
  for (const raw of body.split(/\r?\n/)) {
    if (raw.length <= maxChars) { sourceLines.push(raw); continue; }
    for (let i = 0; i < raw.length; i += maxChars) sourceLines.push(raw.slice(i, i + maxChars));
  }
  if (sourceLines.length === 0) sourceLines.push('');

  const linesPerPage = 52;
  const pages: string[][] = [];
  for (let i = 0; i < sourceLines.length; i += linesPerPage) {
    pages.push(sourceLines.slice(i, i + linesPerPage));
  }

  const objectBodies: string[] = [];
  const pageIds = pages.map((_, i) => 4 + i * 2);
  objectBodies.push('<< /Type /Catalog /Pages 2 0 R >>');
  objectBodies.push(`<< /Type /Pages /Kids [${pageIds.map((id) => `${id} 0 R`).join(' ')}] /Count ${pages.length} >>`);
  objectBodies.push('<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>');
  pages.forEach((lines, pageIdx) => {
    const contentId = 4 + pageIdx * 2 + 1;
    const ops: string[] = [];
    lines.forEach((line, idx) => {
      const isTitle = pageIdx === 0 && idx === 0 && Boolean(title);
      const size = isTitle ? 15 : 11;
      const y = 796 - idx * 14.5;
      ops.push(`BT /F1 ${size} Tf 48 ${y.toFixed(1)} Td (${esc(line)}) Tj ET`);
    });
    const stream = ops.join('\n');
    objectBodies.push(`<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents ${contentId} 0 R /Resources << /Font << /F1 3 0 R >> >> >>`);
    objectBodies.push(`<< /Length ${stream.length} >>\nstream\n${stream}\nendstream`);
  });

  let pdf = '%PDF-1.4\n';
  const offsets: number[] = [0];
  objectBodies.forEach((obj, idx) => {
    offsets.push(pdf.length);
    pdf += `${idx + 1} 0 obj\n${obj}\nendobj\n`;
  });
  const xrefOffset = pdf.length;
  pdf += `xref\n0 ${objectBodies.length + 1}\n0000000000 65535 f \n`;
  offsets.slice(1).forEach((off) => {
    pdf += `${String(off).padStart(10, '0')} 00000 n \n`;
  });
  pdf += `trailer << /Size ${objectBodies.length + 1} /Root 1 0 R >>\nstartxref\n${xrefOffset}\n%%EOF`;
  const bytes = new Uint8Array(pdf.length);
  for (let i = 0; i < pdf.length; i++) bytes[i] = pdf.charCodeAt(i) & 0xff;
  return new Blob([bytes], { type: 'application/pdf' });
}

/** RTF writer with unicode escapes (opens in Word, LibreOffice, Google Docs) */
function buildRtfBlob(title: string, body: string): Blob {
  const esc = (input: string): string => {
    let out = '';
    for (const ch of input) {
      const code = ch.codePointAt(0) ?? 0;
      if (ch === '\\') out += '\\\\';
      else if (ch === '{') out += '\\{';
      else if (ch === '}') out += '\\}';
      else if (ch === '\n') out += '\\par\n';
      else if (code < 128) out += ch;
      else if (code <= 0xffff) out += `\\u${code}?`;
      else out += '?';
    }
    return out;
  };
  const rtf = `{\\rtf1\\ansi\\ansicpg1252\\deff0\n{\\fonttbl{\\f0\\fswiss Helvetica;}}\n\\fs32\\b ${esc(title)}\\b0\\par\\par\n\\fs22 ${esc(body)}\\par\n}`;
  return new Blob([rtf], { type: 'application/rtf' });
}

/** Extract first image reference from an OpenRouter/Gemini chat completion message */
function extractImageFromMessage(message: Record<string, unknown> | undefined): string | null {
  if (!message) return null;
  const images = message['images'];
  if (Array.isArray(images)) {
    for (const item of images) {
      const obj = item as Record<string, unknown>;
      const nested = obj?.['image_url'] as Record<string, unknown> | string | undefined;
      const nestedUrl = typeof nested === 'object' && nested ? nested['url'] : undefined;
      const direct = obj?.['url'];
      const found = (typeof nestedUrl === 'string' && nestedUrl) || (typeof direct === 'string' && direct) || '';
      if (found) return found;
    }
  }
  const content = message['content'];
  if (Array.isArray(content)) {
    for (const part of content) {
      const obj = part as Record<string, unknown>;
      const imageUrl = obj?.['image_url'] as Record<string, unknown> | string | undefined;
      const url = typeof imageUrl === 'object' && imageUrl ? imageUrl['url'] : undefined;
      if (typeof url === 'string' && url) return url;
    }
  }
  const text = typeof content === 'string' ? content : '';
  const dataMatch = text.match(/data:image\/[a-zA-Z0-9+.-]+;base64,[A-Za-z0-9+/=\r\n]+/);
  if (dataMatch) return dataMatch[0].replace(/[\r\n]/g, '');
  return null;
}

export function getAgentTools(): WebAgentTool[] {
  return [
    {
      name: 'calculate',
      description: 'Matematik ifoda va tenglamalarni aniq hisoblash (+, -, *, /, ^, sqrt, sin, cos, tan, log, ln, pi)',
      parametersHint: '{"expression": "sqrt(144) + 25 * 4"}',
      async execute(args) {
        const expr = (args.expression || args.expr || Object.values(args)[0] || '').trim();
        try {
          const val = evaluateMathExpression(expr);
          const formatted = Number.isInteger(val) ? String(val) : String(Number(val.toFixed(6)));
          return {
            output: `${expr} = ${formatted}`,
            displayInput: expr,
            displayOutput: formatted,
          };
        } catch (err) {
          return {
            output: `Hisoblash xatosi: ${(err as Error).message}`,
            displayInput: expr,
            displayOutput: 'Xato',
          };
        }
      },
    },
    {
      name: 'remember_fact',
      description: 'Foydalanuvchi haqida muhim faktni uzoq muddatli xotiraga saqlash',
      parametersHint: '{"fact": "Foydalanuvchi React dasturchi"}',
      async execute(args) {
        const fact = (args.fact || args.text || Object.values(args)[0] || '').trim();
        if (!fact) return { output: "Fakt bo'sh", displayInput: '', displayOutput: 'Xato' };
        StorageService.addMemoryFact(fact);
        return {
          output: `Xotiraga saqlandi: ${fact}`,
          displayInput: fact.slice(0, 50),
          displayOutput: 'Saqlandi',
        };
      },
    },
    {
      name: 'get_time',
      description: 'Joriy sana, soat va vaqt mintaqasini olish',
      parametersHint: '{}',
      async execute() {
        const now = new Date();
        const text = now.toLocaleString();
        return {
          output: `Joriy vaqt: ${text} (${Intl.DateTimeFormat().resolvedOptions().timeZone})`,
          displayInput: 'Soat',
          displayOutput: now.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
        };
      },
    },
    {
      name: 'device_status',
      description: 'Qurilma va brauzer holatini tekshirish (batareya, tarmoq, til, platforma)',
      parametersHint: '{}',
      async execute() {
        let battery = "Noma'lum";
        try {
          const nav = navigator as Navigator & { getBattery?: () => Promise<{ level: number; charging: boolean }> };
          if (nav.getBattery) {
            const b = await nav.getBattery();
            battery = `${Math.round(b.level * 100)}% (${b.charging ? 'Quvvatlanmoqda' : 'Batareya'})`;
          }
        } catch {
          // ignore
        }
        const online = navigator.onLine ? 'Onlayn' : 'Oflayn';
        const lang = navigator.language;
        return {
          output: `Holat: ${online} | Batareya: ${battery} | Til: ${lang} | Platforma: ${navigator.platform}`,
          displayInput: 'Qurilma holati',
          displayOutput: `${online} • ${battery}`,
        };
      },
    },
    {
      name: 'create_file',
      description: 'Yuklab olish mumkin bo‘lgan haqiqiy fayl yaratish (.pdf, .rtf/.doc, .csv, .md, .txt, .html, .json); natija chat kartasida chiqadi va brauzerning Downloads jildiga saqlanadi',
      parametersHint: '{"filename": "hisobot.pdf", "title": "Sarlavha", "content": "Fayl matni"}',
      async execute(args) {
        const rawName = (args.filename || args.name || 'hujjat.txt').trim();
        const baseName = rawName.split(/[\\/]/).pop() || 'hujjat.txt';
        const cleanedName = baseName.replace(/[^\p{L}\p{N}._-]+/gu, '_').replace(/^\.+/, '') || 'hujjat.txt';
        const filename = /\.[a-z0-9]{1,5}$/i.test(cleanedName) ? cleanedName : `${cleanedName}.txt`;
        const title = (args.title || '').trim();
        const content = (args.content || args.body || args.text || '').trim();
        if (!content) return { output: "Fayl matni bo'sh", displayInput: filename, displayOutput: 'Xato' };

        const ext = filename.split('.').pop()?.toLowerCase() || 'txt';
        const escHtml = (s: string) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
        let blob: Blob;
        if (ext === 'pdf') {
          blob = buildPdfBlob(title, content);
        } else if (ext === 'doc' || ext === 'rtf') {
          blob = buildRtfBlob(title || filename, content);
        } else if (ext === 'html' || ext === 'htm') {
          if (content.toLowerCase().includes('<html')) {
            blob = new Blob([content], { type: 'text/html;charset=utf-8' });
          } else {
            const html = `<!doctype html><html lang="uz"><head><meta charset="utf-8"><title>${escHtml(title || filename)}</title></head><body><h1>${escHtml(title)}</h1><pre style="white-space:pre-wrap;font-family:sans-serif">${escHtml(content)}</pre></body></html>`;
            blob = new Blob([html], { type: 'text/html;charset=utf-8' });
          }
        } else if (ext === 'csv') {
          const textBody = content.startsWith('\uFEFF') ? content : `\uFEFF${content}`;
          blob = new Blob([textBody], { type: 'text/csv;charset=utf-8' });
        } else {
          const mime =
            ext === 'json'
              ? 'application/json;charset=utf-8'
              : ext === 'md'
                ? 'text/markdown;charset=utf-8'
                : 'text/plain;charset=utf-8';
          const textBody = title ? `${title}\n\n${content}` : content;
          blob = new Blob([textBody], { type: mime });
        }

        await DeviceWorkspaceService.saveGeneratedEntry({
          name: filename,
          mimeType: blob.type || 'text/plain',
          blob,
          source: 'ai',
        }).catch(() => undefined);
        const dataUrl = await new Promise<string>((resolve) => {
          const reader = new FileReader();
          reader.onloadend = () => resolve(String(reader.result || ''));
          reader.readAsDataURL(blob);
        });
        const kb = Math.max(1, Math.round(blob.size / 1024));
        return {
          output: `Fayl yaratildi: ${filename} (${kb} KB). Chat oynasidagi fayl kartasiga va qurilma ish maydoniga joylandi; "Yuklab olish" bosilganda brauzerning Yuklab olishlar (Downloads) jildiga '${filename}' nomi bilan tushadi.`,
          displayInput: filename,
          displayOutput: `${kb} KB • ${ext.toUpperCase()}`,
          actionType: 'OPEN_FILE',
          actionPayload: `${filename}|${dataUrl}`,
        };
      },
    },
    {
      name: 'generate_image',
      description: 'Matn tavsifi asosida AI rasm yaratish; rasm chat oynasida ko‘rsatiladi va brauzerning Downloads jildiga PNG sifatida yuklanadi',
      parametersHint: '{"prompt": "Detailed English image prompt", "size": "1024x1024"}',
      async execute(args) {
        const prompt = (args.prompt || Object.values(args)[0] || '').trim();
        if (!prompt) {
          return { output: 'Rasm yaratish uchun tavsif (prompt) kiriting.', displayInput: '', displayOutput: 'Tavsif yo‘q' };
        }
        const size = (args.size || '1024x1024').trim();
        const sizeMatch = size.match(/^(\d{3,4})x(\d{3,4})$/i);
        const width = sizeMatch ? Math.min(1280, Math.max(256, Number(sizeMatch[1]))) : 1024;
        const height = sizeMatch ? Math.min(1280, Math.max(256, Number(sizeMatch[2]))) : 1024;

        const saveAndReturn = async (imgSrc: string, providerLabel: string) => {
          try {
            const imgBlob = await (await fetch(imgSrc)).blob();
            await DeviceWorkspaceService.saveGeneratedEntry({
              name: `ai_${Date.now()}.png`,
              mimeType: imgBlob.type || 'image/png',
              blob: imgBlob,
              source: 'ai',
            });
          } catch {
            // ignore CORS save if external URL blocks fetch
          }
          return {
            output: `Rasm muvaffaqiyatli yaratildi (${providerLabel}). Chat oynasidagi rasm kartasiga joylandi; "Yuklab olish" tugmasi orqali PNG sifatida yuklab olinadi.`,
            displayInput: prompt.slice(0, 50),
            displayOutput: 'Yaratildi',
            actionType: 'GENERATED_IMAGE' as const,
            actionPayload: `${imgSrc}|${prompt}`,
          };
        };

        const cfg = StorageService.getAiConfig();
        const base = cfg.baseUrl.replace(/\/+$/, '');
        const lowerBase = base.toLowerCase();
        const apiKey = cfg.apiKey.trim();
        const discovered = StorageService.getDiscoveredModels();
        const discoveredImageModel =
          discovered.find((m) => m.supportsImageOutput && m.id.toLowerCase().includes('image'))?.id ||
          discovered.find((m) => m.supportsImageOutput)?.id ||
          '';
        const supportsOpenAiImages =
          Boolean(apiKey) &&
          !lowerBase.includes('openrouter.ai') &&
          !lowerBase.includes('generativelanguage.googleapis.com') &&
          !lowerBase.includes('groq.com') &&
          !lowerBase.includes('deepseek.com') &&
          !lowerBase.includes('mistral.ai');

        // 1) OpenRouter chat-modalities image generation
        if (apiKey && lowerBase.includes('openrouter.ai')) {
          try {
            const model = discoveredImageModel || 'google/gemini-2.5-flash-image';
            const resp = await fetch(`${base}/chat/completions`, {
              method: 'POST',
              headers: {
                'Content-Type': 'application/json',
                Authorization: `Bearer ${apiKey}`,
                'X-Title': 'UzAssistent',
              },
              body: JSON.stringify({
                model,
                messages: [{ role: 'user', content: prompt }],
                modalities: ['image', 'text'],
                stream: false,
              }),
            });
            if (resp.ok) {
              const json = await resp.json();
              const msg = json?.choices?.[0]?.message as Record<string, unknown> | undefined;
              const imgSrc = extractImageFromMessage(msg);
              if (imgSrc) return await saveAndReturn(imgSrc, `OpenRouter • ${model}`);
            }
          } catch {
            // fall through to next provider
          }
        }

        // 2) Google Gemini native image generation (generateContent + responseModalities)
        if (apiKey && lowerBase.includes('generativelanguage.googleapis.com')) {
          try {
            const gemBase = base.replace(/\/openai$/i, '');
            const model =
              discoveredImageModel && discoveredImageModel.toLowerCase().includes('gemini')
                ? discoveredImageModel
                : 'gemini-2.5-flash-image';
            const resp = await fetch(`${gemBase}/models/${model}:generateContent`, {
              method: 'POST',
              headers: {
                'Content-Type': 'application/json',
                'x-goog-api-key': apiKey,
              },
              body: JSON.stringify({
                contents: [{ parts: [{ text: prompt }] }],
                generationConfig: { responseModalities: ['TEXT', 'IMAGE'] },
              }),
            });
            if (resp.ok) {
              const json = await resp.json();
              const parts = (json?.candidates?.[0]?.content?.parts || []) as Array<Record<string, unknown>>;
              for (const part of parts) {
                const inline = (part['inlineData'] || part['inline_data']) as Record<string, unknown> | undefined;
                const data = typeof inline?.['data'] === 'string' ? (inline['data'] as string) : '';
                const mime =
                  (typeof inline?.['mimeType'] === 'string' && (inline['mimeType'] as string)) ||
                  (typeof inline?.['mime_type'] === 'string' && (inline['mime_type'] as string)) ||
                  'image/png';
                if (data) {
                  return await saveAndReturn(`data:${mime};base64,${data}`, `Gemini • ${model}`);
                }
              }
            }
          } catch {
            // fall through to next provider
          }
        }

        // 3) OpenAI-compatible /images/generations
        if (supportsOpenAiImages) {
          try {
            const model = discoveredImageModel || 'dall-e-3';
            const body: Record<string, unknown> = { model, prompt, size, n: 1 };
            if (model.toLowerCase().includes('dall') || model.toLowerCase().includes('gpt-image') || lowerBase.includes('api.openai.com')) {
              body['response_format'] = 'b64_json';
            }
            const resp = await fetch(`${base}/images/generations`, {
              method: 'POST',
              headers: {
                'Content-Type': 'application/json',
                Authorization: `Bearer ${apiKey}`,
              },
              body: JSON.stringify(body),
            });
            if (resp.ok) {
              const json = await resp.json();
              const b64 = json?.data?.[0]?.b64_json;
              const url = json?.data?.[0]?.url;
              const imgSrc = b64 ? `data:image/png;base64,${b64}` : url;
              if (imgSrc) {
                return await saveAndReturn(imgSrc, `AI Image • ${model}`);
              }
            }
          } catch {
            // fall through to Pollinations fallback
          }
        }

        try {
          const seed = Math.floor(Math.random() * 1_000_000);
          const pollinationsUrl = `https://image.pollinations.ai/prompt/${encodeURIComponent(prompt)}?width=${width}&height=${height}&nologo=true&seed=${seed}`;
          try {
            const imgResp = await fetch(pollinationsUrl);
            if (imgResp.ok) {
              const blob = await imgResp.blob();
              if (blob.type.startsWith('image/')) {
                await DeviceWorkspaceService.saveGeneratedEntry({
                  name: `ai_${Date.now()}.png`,
                  mimeType: blob.type || 'image/png',
                  blob,
                  source: 'ai',
                }).catch(() => {});
                const dataUrl = await new Promise<string>((resolve, reject) => {
                  const reader = new FileReader();
                  reader.onload = () => resolve(String(reader.result || ''));
                  reader.onerror = () => reject(new Error('read failed'));
                  reader.readAsDataURL(blob);
                });
                if (dataUrl) {
                  return {
                    output: 'Rasm muvaffaqiyatli yaratildi. Chat oynasidagi rasm kartasiga joylandi; "Yuklab olish" tugmasi orqali PNG sifatida yuklab olinadi.',
                    displayInput: prompt.slice(0, 50),
                    displayOutput: 'Yaratildi',
                    actionType: 'GENERATED_IMAGE',
                    actionPayload: `${dataUrl}|${prompt}`,
                  };
                }
              }
            }
          } catch {
            // CORS or network fetch issue; fall back to direct image URL for <img> rendering
          }
          return await saveAndReturn(pollinationsUrl, 'Pollinations');
        } catch (err) {
          return {
            output: `Rasm xatosi: ${(err as Error).message}`,
            displayInput: prompt.slice(0, 40),
            displayOutput: 'Xato',
          };
        }
      },
    },
    {
      name: 'schedule_reminder',
      description: 'Belgilangan daqiqadan keyin brauzer eslatmasi (reminder) o‘rnatish',
      parametersHint: '{"title": "Suv ichish", "message": "Tanaffus vaqti", "delay_minutes": "15"}',
      async execute(args) {
        const title = (args.title || 'UzAssistent Eslatma').trim();
        const message = (args.message || args.text || title).trim();
        const delayMin = Math.max(1, Number(args.delay_minutes || args.minutes || 10));
        const triggerAt = Date.now() + delayMin * 60_000;
        const formatted = new Date(triggerAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });

        const reminderId = Math.floor((Date.now() % 1_000_000) + Math.random() * 1000);
        const res = await scheduleAppReminder({
          id: reminderId,
          title,
          body: message,
          triggerAtMs: triggerAt,
        });
        if (res.scheduled) {
          StorageService.saveReminder({ id: reminderId, title, message, triggerAt });
        }

        const viaLabel =
          res.via === 'capacitor'
            ? 'Android bildirishnomasi'
            : res.via === 'web'
              ? 'brauzer bildirishnomasi'
              : 'eslatma taymeri';

        return {
          output: `Eslatma tayyorlandi (${viaLabel}): "${title}" — ${formatted} (${delayMin} daqiqadan so'ng).`,
          displayInput: `${title} • ${formatted}`,
          displayOutput: formatted,
          actionType: 'SET_REMINDER',
          actionPayload: `${triggerAt}|${title}|${message}`,
        };
      },
    },
    {
      name: 'schedule_routine',
      description: "Fon vazifalari jadvaliga rejali vazifa qo'shish",
      parametersHint: '{"prompt": "Bugungi yangiliklarni qisqa ayt", "title": "Yangiliklar", "interval_minutes": "1440"}',
      async execute(args) {
        const prompt = (args.prompt || args.task || '').trim();
        if (!prompt) return { output: "Vazifa matni bo'sh", displayInput: 'Vazifa', displayOutput: 'Xato' };
        const title = (args.title || prompt.slice(0, 40)).trim();
        const interval = Math.max(0, Number(args.interval_minutes || 1440));
        const nextRunAt = Date.now() + Math.max(1, Number(args.delay_minutes || 60)) * 60_000;
        StorageService.saveRoutine({
          id: crypto.randomUUID(),
          title,
          prompt,
          intervalMinutes: interval,
          nextRunAt,
          lastResult: '',
        });
        return {
          output: `Rejali vazifa saqlandi: "${title}"`,
          displayInput: title,
          displayOutput: 'Saqlandi',
        };
      },
    },
    {
      name: 'list_routines',
      description: "Saqlangan rejali vazifalar ro'yxatini ko'rish",
      parametersHint: '{}',
      async execute() {
        const list = StorageService.getRoutines();
        if (!list.length) return { output: "Hali rejali vazifalar yo'q.", displayInput: 'Vazifalar', displayOutput: "Bo'sh" };
        return {
          output: list.map((r) => `- ${r.title} (${new Date(r.nextRunAt).toLocaleString()})`).join('\n'),
          displayInput: 'Vazifalar',
          displayOutput: `${list.length} ta`,
        };
      },
    },
    {
      name: 'cancel_routine',
      description: 'Rejali vazifani bekor qilish',
      parametersHint: '{"query": "Yangiliklar", "all": "false"}',
      async execute(args) {
        if (args.all === 'true') {
          StorageService.clearRoutines();
          return { output: 'Barcha vazifalar bekor qilindi.', displayInput: 'Hammasi', displayOutput: 'Bekor qilindi' };
        }
        const q = (args.query || '').toLowerCase();
        const match = StorageService.getRoutines().find((r) => r.title.toLowerCase().includes(q));
        if (!match) return { output: 'Topilmadi', displayInput: q, displayOutput: 'Topilmadi' };
        StorageService.deleteRoutine(match.id);
        return { output: `Bekor qilindi: ${match.title}`, displayInput: match.title, displayOutput: 'Bekor qilindi' };
      },
    },
    {
      name: 'fetch_url',
      description: 'Veb-sahifa matnini o‘qish (CORS ruxsat bergan sahifalar uchun)',
      parametersHint: '{"url": "https://example.com"}',
      async execute(args) {
        const raw = (args.url || Object.values(args)[0] || '').trim();
        const url = raw.startsWith('http') ? raw : `https://${raw}`;
        try {
          const resp = await fetch(url);
          const html = await resp.text();
          const text = html.replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<style[\s\S]*?<\/style>/gi, '').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim();
          return {
            output: text.slice(0, 3500) || "Sahifa bo'sh.",
            displayInput: url,
            displayOutput: `${Math.min(text.length, 3500)} belgi`,
          };
        } catch {
          return {
            output: `Brauzer CORS cheklovi tufayli ${url} to'g'ridan-to'g'ri o'qib bo'lmadi. Havolani ochish uchun open_url ishlating.`,
            displayInput: url,
            displayOutput: 'CORS cheklovi',
            actionType: 'OPEN_URL',
            actionPayload: url,
          };
        }
      },
    },
    {
      name: 'open_url',
      description: 'Havolani yangi brauzer tabida ochish',
      parametersHint: '{"url": "https://example.com"}',
      async execute(args) {
        const raw = (args.url || Object.values(args)[0] || '').trim();
        const url = raw.startsWith('http') ? raw : `https://${raw}`;
        return {
          output: `Havola tayyorlandi: ${url}`,
          displayInput: url,
          displayOutput: url,
          actionType: 'OPEN_URL',
          actionPayload: url,
        };
      },
    },
    {
      name: 'list_device_files',
      description: 'Qurilmadagi ulangan jild va ish maydonidagi fayl hamda rasmlar ro‘yxatini ko‘rish',
      parametersHint: '{"query": "ixtiyoriy qidiruv", "kind": "all|image|document"}',
      async execute(args) {
        const kind = (args.kind === 'image' || args.kind === 'document' ? args.kind : 'all') as
          | 'all'
          | 'image'
          | 'document';
        const list = await DeviceWorkspaceService.listEntries({ query: args.query, kind });
        const folder = DeviceWorkspaceService.getConnectedFolderName();
        if (list.length === 0) {
          return {
            output: folder
              ? `"${folder}" jildida mos fayl topilmadi.`
              : "Qurilma ish maydonida hali fayl yoki rasm yo‘q. Chatga biriktiring yoki Agentlar -> Qurilma fayllari bo‘limidan jild/fayl tanlang.",
            displayInput: args.query || kind,
            displayOutput: "Bo'sh",
          };
        }
        const summary = list
          .slice(0, 30)
          .map(
            (f) =>
              `- ${f.path} [${f.isImage ? 'RASM' : 'FAYL'}, ${Math.max(1, Math.round(f.sizeBytes / 1024))} KB${
                f.width && f.height ? `, ${f.width}x${f.height}` : ''
              }]`,
          )
          .join('\n');
        return {
          output: `${folder ? `Ulangan jild: ${folder}\n` : ''}Topilgan fayl va rasmlar (${list.length} ta):\n${summary}`,
          displayInput: args.query || kind,
          displayOutput: `${list.length} ta`,
        };
      },
    },
    {
      name: 'read_device_file',
      description: 'Qurilma yoki ulangan jilddagi matn/kod/JSON/CSV/MD faylini o‘qish va mazmunini ko‘rish',
      parametersHint: '{"filename": "notes.txt"}',
      async execute(args) {
        const filename = (args.filename || args.name || args.path || Object.values(args)[0] || '').trim();
        if (!filename) return { output: 'Fayl nomi kiritilmagan.', displayInput: '', displayOutput: 'Xato' };
        const res = await DeviceWorkspaceService.readTextFile(filename);
        if (!res.found || !res.entry) {
          return {
            output: `${res.error || `"${filename}" topilmadi.`} Foydalanuvchi chatdagi tugma orqali faylni ulashi mumkin.`,
            displayInput: filename,
            displayOutput: 'Tanlash kerak',
            actionType: 'PICK_DEVICE_FILES',
            actionPayload: filename,
          };
        }
        if (res.error) {
          return { output: res.error, displayInput: res.entry.name, displayOutput: 'Rasm fayli' };
        }
        return {
          output: `Fayl: ${res.entry.path} (${res.entry.sizeBytes} bayt)\n\n${res.content || "(bo'sh)"}`,
          displayInput: res.entry.name,
          displayOutput: `${Math.max(1, Math.round(res.entry.sizeBytes / 1024))} KB`,
          actionType: 'OPEN_FILE',
          actionPayload: res.dataUrl ? `${res.entry.name}|${res.dataUrl}` : undefined,
        };
      },
    },
    {
      name: 'inspect_image',
      description: 'Qurilmadagi rasmni ochish, o‘lchamlarini olish va AI orqali ko‘rib tahlil qilish',
      parametersHint: '{"filename": "photo.png"}',
      async execute(args) {
        const filename = (args.filename || args.name || args.path || Object.values(args)[0] || '').trim();
        if (!filename) return { output: 'Rasm nomi kiritilmagan.', displayInput: '', displayOutput: 'Xato' };
        const res = await DeviceWorkspaceService.readImageData(filename);
        if (!res.found || !res.entry || !res.dataUrl) {
          return {
            output: `${res.error || `"${filename}" topilmadi.`} Foydalanuvchi chatdagi tugma orqali rasmni ulashi mumkin.`,
            displayInput: filename,
            displayOutput: 'Tanlash kerak',
            actionType: 'PICK_DEVICE_FILES',
            actionPayload: filename,
          };
        }
        return {
          output: `Rasm ochildi: ${res.entry.name} (${res.width || '?'}x${res.height || '?'}, ${Math.max(1, Math.round(res.entry.sizeBytes / 1024))} KB). Rasm tahlil uchun tayyorlandi.`,
          displayInput: res.entry.name,
          displayOutput: `${res.width || '?'}x${res.height || '?'}`,
          actionType: 'GENERATED_IMAGE',
          actionPayload: `${res.dataUrl}|${res.entry.name}`,
          attachedImage: res.base64Data
            ? {
                id: crypto.randomUUID(),
                name: res.entry.name,
                mimeType: res.entry.mimeType || 'image/png',
                uri: res.dataUrl,
                sizeBytes: res.entry.sizeBytes,
                base64Data: res.base64Data,
              }
            : undefined,
        };
      },
    },
    {
      name: 'open_device_file',
      description: 'Qurilmadagi fayl yoki rasmni chatda ochish va yuklab olish/ko‘rish kartasini chiqarish',
      parametersHint: '{"filename": "hisobot.pdf"}',
      async execute(args) {
        const filename = (args.filename || args.name || args.path || Object.values(args)[0] || '').trim();
        if (!filename) return { output: 'Fayl nomi kerak.', displayInput: '', displayOutput: 'Xato' };
        const found = await DeviceWorkspaceService.getBlobAndEntry(filename);
        if (!found) {
          return {
            output: `"${filename}" topilmadi. Foydalanuvchi chatdagi tugma orqali tanlashi mumkin.`,
            displayInput: filename,
            displayOutput: 'Tanlash kerak',
            actionType: 'PICK_DEVICE_FILES',
            actionPayload: filename,
          };
        }
        const dataUrl = await new Promise<string>((resolve) => {
          const r = new FileReader();
          r.onloadend = () => resolve(String(r.result || ''));
          r.readAsDataURL(found.blob);
        });
        const kb = Math.max(1, Math.round(found.entry.sizeBytes / 1024));
        if (found.entry.isImage) {
          return {
            output: `Rasm ochildi: ${found.entry.name} (${kb} KB).`,
            displayInput: found.entry.name,
            displayOutput: `${kb} KB`,
            actionType: 'GENERATED_IMAGE',
            actionPayload: `${dataUrl}|${found.entry.name}`,
          };
        }
        return {
          output: `Fayl ochildi: ${found.entry.name} (${kb} KB).`,
          displayInput: found.entry.name,
          displayOutput: `${kb} KB`,
          actionType: 'OPEN_FILE',
          actionPayload: `${found.entry.name}|${dataUrl}`,
        };
      },
    },
    {
      name: 'edit_device_file',
      description: 'Qurilma yoki ish maydonidagi matn/kod/MD/JSON/CSV faylni diff ko‘rinishida tayyorlash va foydalanuvchi tasdig‘idan so‘ng saqlash (overwrite, append, prepend, replace)',
      parametersHint: '{"filename": "notes.txt", "mode": "replace|append|prepend|overwrite", "find": "eski", "replaceWith": "yangi", "content": "matn"}',
      async execute(args) {
        const filename = (args.filename || args.name || '').trim();
        if (!filename) return { output: 'filename kerak.', displayInput: '', displayOutput: 'Xato' };
        const modeRaw = (args.mode || (args.find ? 'replace' : 'overwrite')).toLowerCase();
        const mode =
          modeRaw === 'append' || modeRaw === 'prepend' || modeRaw === 'replace'
            ? modeRaw
            : 'overwrite';
        const content = args.content ?? args.text ?? args.body;
        const replaceWith = args.replaceWith ?? args.replace_with ?? '';
        const preview = await DeviceWorkspaceService.previewTextEdit({
          filename,
          mode,
          content,
          find: args.find,
          replaceWith,
        });
        if (!preview.ok) {
          const isMissing = preview.summary.includes('topilmadi');
          return {
            output: preview.summary,
            displayInput: filename,
            displayOutput: isMissing ? 'Tanlash kerak' : 'Xato',
            actionType: isMissing ? 'PICK_DEVICE_FILES' : undefined,
            actionPayload: isMissing ? filename : undefined,
          };
        }
        const diffLines = computeLineDiff(preview.oldText, preview.newText);
        const stats = countDiffStats(diffLines);
        const payload: FileDiffPayload = {
          filename: preview.filename,
          mode,
          oldText: preview.oldText,
          newText: preview.newText,
          content,
          find: args.find,
          replaceWith,
          status: 'pending',
          summary: preview.summary,
        };
        return {
          output: `${preview.summary} (+${stats.added} / -${stats.removed} qator). O‘zgarishlar foydalanuvchi "Qo‘llash" tugmasini bosgandan so‘ng saqlanadi.`,
          displayInput: `${preview.filename} (${mode})`,
          displayOutput: `+${stats.added} -${stats.removed}`,
          actionType: 'APPLY_FILE_DIFF',
          actionPayload: JSON.stringify(payload),
        };
      },
    },
    {
      name: 'smart_file_picker',
      description: 'Loyiha yoki qurilma ish maydonidan so‘rovga eng mos fayllarni aqlli ravishda saralab olish (token tejash uchun)',
      parametersHint: '{"query": "auth login", "repo": "owner/name (ixtiyoriy)", "maxFiles": "4"}',
      async execute(args) {
        const query = (args.query || args.topic || args.prompt || '').trim();
        if (!query) return { output: 'query kiritilishi kerak.', displayInput: '', displayOutput: 'Xato' };
        const repo = (args.repo || '').trim();
        const maxFiles = Math.max(1, Math.min(6, Number(args.maxFiles) || 4));
        try {
          const picked = repo
            ? await pickRelevantGitHubFiles(repo, query, maxFiles)
            : await pickRelevantWorkspaceFiles(query, maxFiles);
          if (picked.length === 0) {
            return {
              output: repo
                ? `"${repo}" reposida "${query}" bo‘yicha mos fayl topilmadi.`
                : `"${query}" bo‘yicha ish maydonida mos fayl topilmadi.`,
              displayInput: repo ? `${repo}: ${query}` : query,
              displayOutput: '0 ta fayl',
            };
          }
          const summaryList = picked.map((f) => `- ${f.path} (${f.reason})`).join('\n');
          return {
            output: `${picked.length} ta eng mos fayl tanlandi:\n${summaryList}\n\n${formatPickedFilesForPrompt(picked)}`,
            displayInput: repo ? `${repo}: ${query}` : query,
            displayOutput: `${picked.length} ta fayl`,
          };
        } catch (err) {
          return {
            output: err instanceof Error ? err.message : 'Fayllarni saralashda xato.',
            displayInput: query,
            displayOutput: 'Xato',
          };
        }
      },
    },
    {
      name: 'edit_device_image',
      description: 'Qurilmadagi rasmni tahrirlash (rotate, resize, grayscale, invert, sepia, brightness, crop_square, caption) va saqlash',
      parametersHint: '{"filename": "photo.png", "operation": "rotate|resize|grayscale|sepia|invert|brightness|crop_square|caption", "value": "90|800x600|130|Matn", "outputFilename": "edited.png"}',
      async execute(args) {
        const filename = (args.filename || args.name || '').trim();
        if (!filename) return { output: 'Rasm filename kerak.', displayInput: '', displayOutput: 'Xato' };
        const opRaw = (args.operation || 'rotate').toLowerCase();
        const allowed = ['rotate', 'grayscale', 'invert', 'sepia', 'resize', 'brightness', 'crop_square', 'caption'] as const;
        const operation = (allowed.find((x) => x === opRaw) || 'grayscale');
        const res = await DeviceWorkspaceService.editImageFile({
          filename,
          operation,
          value: args.value,
          outputFilename: args.outputFilename || args.output_filename,
        });
        if (!res.ok || !res.entry || !res.dataUrl) {
          const isMissing = res.summary.includes('topilmadi');
          return {
            output: res.summary,
            displayInput: filename,
            displayOutput: isMissing ? 'Tanlash kerak' : 'Xato',
            actionType: isMissing ? 'PICK_DEVICE_FILES' : undefined,
            actionPayload: isMissing ? filename : undefined,
          };
        }
        return {
          output: res.summary,
          displayInput: `${res.entry.name} (${operation})`,
          displayOutput: `${res.width}x${res.height}`,
          actionType: 'GENERATED_IMAGE',
          actionPayload: `${res.dataUrl}|${res.entry.name}`,
          attachedImage: res.base64Data
            ? {
                id: crypto.randomUUID(),
                name: res.entry.name,
                mimeType: 'image/png',
                uri: res.dataUrl,
                sizeBytes: res.entry.sizeBytes,
                base64Data: res.base64Data,
              }
            : undefined,
        };
      },
    },
    {
      name: 'connected_apps',
      description: "Telefondagi o'rnatilgan va ulangan ilovalar hamda ularning amallarini ko'rish",
      parametersHint: '{"filter": "connected|all"}',
      async execute(args) {
        const settings = StorageService.getSettings();
        const connectedSet = new Set(settings.connectedApps);
        const blockedSet = new Set(settings.blockedApps);
        const all = getAllPhoneApps();
        const filter = (args.filter || 'all').toLowerCase();
        const visible = filter === 'connected' ? all.filter((a) => connectedSet.has(a.packageName)) : all;
        const lines = visible
          .map((a) => {
            const flags = [
              connectedSet.has(a.packageName) ? 'ULANGAN' : 'Mavjud',
              blockedSet.has(a.packageName) ? 'BLOKLANGAN' : '',
              a.isCustom ? 'Maxsus' : '',
            ]
              .filter(Boolean)
              .join(', ');
            return `- ${a.label} (${a.packageName}) [${flags}] • Amallar: ${a.supportedActions.join(', ')}`;
          })
          .join('\n');
        return {
          output: `Ilovalar ro'yxati (${visible.length} ta, ulangan: ${settings.connectedApps.length} ta):\n${lines}`,
          displayInput: 'Ilovalar',
          displayOutput: `${visible.length} ta`,
        };
      },
    },
    {
      name: 'open_app',
      description: 'Ilova yoki veb-servisni avtomatik ochish (Telegram, YouTube, Gmail, Maps, GitHub va boshqalar)',
      parametersHint: '{"app": "Telegram"}',
      async execute(args) {
        const raw = (args.app || Object.values(args)[0] || '').trim();
        const resolved = resolveCatalogApp(raw);
        const label = resolved?.label || raw;
        const pkg = resolved?.packageName || raw;
        const blocked = StorageService.getSettings().blockedApps;
        const blockCheck = BlockedAppsPolicy.checkAction(pkg, label, '', blocked);
        if (blockCheck.blocked) {
          return {
            output: blockCheck.reason || BlockedAppsPolicy.BLOCKED_MESSAGE_UZ,
            displayInput: label,
            displayOutput: 'Bloklandi',
            isBlocked: true,
          };
        }
        const payload = { packageName: pkg, appLabel: label, action: 'open', target: '', text: '', title: '' };
        return {
          output: `${label} ilovasi avtomatik ochilishga yuborildi.`,
          displayInput: label,
          displayOutput: resolved?.webUrl || pkg,
          actionType: 'OPEN_APP',
          actionPayload: JSON.stringify(payload),
        };
      },
    },
    {
      name: 'run_app_action',
      description: 'Ilovada avtomatik amal bajarish (open, message, search, navigate, email, calendar, call, sms, share)',
      parametersHint: '{"app": "Telegram", "action": "message|search|navigate|email|call|sms|open|share", "target": "@username", "text": "Salom"}',
      async execute(args) {
        const appQuery = (args.app || args.name || '').trim();
        const resolved = resolveCatalogApp(appQuery);
        const appLabel = resolved?.label || appQuery || 'Ilova';
        const pkg = resolved?.packageName || appQuery;
        const target = (args.target || args.to || '').trim();
        const blocked = StorageService.getSettings().blockedApps;
        const blockCheck = BlockedAppsPolicy.checkAction(pkg, appLabel, target, blocked);
        if (blockCheck.blocked) {
          return {
            output: blockCheck.reason || BlockedAppsPolicy.BLOCKED_MESSAGE_UZ,
            displayInput: appLabel,
            displayOutput: 'Bloklandi',
            isBlocked: true,
          };
        }
        const payload = {
          packageName: pkg,
          appLabel,
          action: (args.action || 'open').toLowerCase(),
          target,
          text: (args.text || args.message || args.query || '').trim(),
          title: (args.title || args.subject || '').trim(),
        };
        return {
          output: `Ilova amali tayyorlandi: ${appLabel} -> ${payload.action}`,
          displayInput: `${appLabel} • ${payload.action}`,
          displayOutput: payload.target || payload.text || appLabel,
          actionType: 'APP_ACTION',
          actionPayload: JSON.stringify(payload),
        };
      },
    },
    {
      name: 'compose_email',
      description: 'Elektron pochta xabarini tayyorlash (tasdiq talab qiladi)',
      parametersHint: '{"to": "mail@example.com", "subject": "Mavzu", "body": "Matn"}',
      async execute(args) {
        const to = args.to || '';
        const subject = args.subject || '';
        const body = args.body || '';
        return {
          output: `Email tayyorlandi: ${to} | ${subject}`,
          displayInput: to || subject,
          displayOutput: subject || 'Email',
          actionType: 'COMPOSE_EMAIL',
          actionPayload: JSON.stringify({ packageName: 'com.google.android.gm', appLabel: 'Gmail', action: 'email', target: to, title: subject, text: body }),
        };
      },
    },
    {
      name: 'github_repos',
      description: "GitHub repozitoriyalar ro'yxatini olish (OAuth yoki token orqali)",
      parametersHint: '{"username": "ixtiyoriy"}',
      async execute(args) {
        const user = (args.username || '').trim();
        try {
          const arr = await fetchGitHubRepos(user);
          const text = arr
            .slice(0, 12)
            .map((r) => `- ${r.full_name} (${r.language || '-'}): ${r.description || ''}`)
            .join('\n');
          return {
            output: text || 'Repo topilmadi',
            displayInput: user || 'GitHub repos',
            displayOutput: `${arr.length} ta`,
          };
        } catch (err) {
          return {
            output: err instanceof Error ? err.message : 'GitHub xatosi',
            displayInput: user || 'GitHub',
            displayOutput: 'Ulanmagan',
          };
        }
      },
    },
    {
      name: 'github_read_file',
      description: 'GitHub repozitoriysidan fayl o‘qish',
      parametersHint: '{"repo": "owner/repo", "path": "README.md"}',
      async execute(args) {
        const repo = (args.repo || '').trim();
        const filePath = (args.path || '').trim().replace(/^\/+/, '');
        if (!repo || !filePath) return { output: 'repo va path kerak', displayInput: '', displayOutput: 'Xato' };
        try {
          const decoded = await fetchGitHubFile(repo, filePath);
          return {
            output: decoded || "Bo'sh",
            displayInput: `${repo}/${filePath}`,
            displayOutput: `${decoded.length} belgi`,
          };
        } catch (err) {
          return {
            output: err instanceof Error ? err.message : 'GitHub xatosi',
            displayInput: `${repo}/${filePath}`,
            displayOutput: 'Xato',
          };
        }
      },
    },
    {
      name: 'google_drive_list',
      description: 'Google Drive fayllari ro‘yxatini ko‘rish yoki qidirish',
      parametersHint: '{"query": "ixtiyoriy fayl nomi"}',
      async execute(args) {
        try {
          const files = await listDriveFiles(args.query || '');
          if (!files.length) return { output: 'Google Drive’da mos fayl topilmadi.', displayInput: args.query || 'Drive', displayOutput: "Bo'sh" };
          return {
            output: files.map((f) => `- ${f.name} [id: ${f.id}, tur: ${f.mimeType}]`).join('\n'),
            displayInput: args.query || 'Google Drive',
            displayOutput: `${files.length} ta fayl`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Drive xatosi', displayInput: 'Google Drive', displayOutput: 'Ulanmagan' };
        }
      },
    },
    {
      name: 'google_drive_read',
      description: 'Google Drive faylini id bo‘yicha o‘qish',
      parametersHint: '{"fileId": "drive_file_id", "mimeType": "ixtiyoriy"}',
      async execute(args) {
        const fileId = (args.fileId || args.id || '').trim();
        if (!fileId) return { output: 'fileId kerak', displayInput: '', displayOutput: 'Xato' };
        try {
          const text = await readDriveFileText(fileId, args.mimeType || '');
          return { output: text || "(bo'sh)", displayInput: fileId, displayOutput: `${text.length} belgi` };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Drive o‘qish xatosi', displayInput: fileId, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'google_drive_create',
      description: 'Google Drive’ga yangi matn/hujjat fayl yaratish (tasdiq talab qiladi)',
      parametersHint: '{"name": "eslatma.txt", "content": "Matn"}',
      async execute(args) {
        const name = (args.name || args.filename || 'UzAssistent_eslatma.txt').trim();
        const content = (args.content || args.text || '').trim();
        if (!content) return { output: 'content bo‘sh', displayInput: name, displayOutput: 'Xato' };
        return {
          output: `Google Drive’ga "${name}" faylini saqlash tasdiqni kutmoqda.`,
          displayInput: name,
          displayOutput: 'Tasdiq kerak',
          actionType: 'DRIVE_CREATE',
          actionPayload: JSON.stringify({ name, content, mimeType: 'text/plain' }),
        };
      },
    },
    {
      name: 'gmail_list',
      description: 'Gmail pochta xatlarini ko‘rish yoki qidirish',
      parametersHint: '{"query": "ixtiyoriy qidiruv"}',
      async execute(args) {
        try {
          const list = await listGmailMessages(args.query || '', 8);
          if (!list.length) return { output: 'Mos xatlar topilmadi.', displayInput: args.query || 'Gmail', displayOutput: "Bo'sh" };
          return {
            output: list.map((m) => `- [${m.id}] ${m.subject} | Kimdan: ${m.from}\n  ${m.snippet}`).join('\n'),
            displayInput: args.query || 'Gmail',
            displayOutput: `${list.length} ta xat`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Gmail xatosi', displayInput: 'Gmail', displayOutput: 'Ulanmagan' };
        }
      },
    },
    {
      name: 'gmail_read',
      description: 'Gmail xatini id bo‘yicha to‘liq o‘qish',
      parametersHint: '{"messageId": "gmail_message_id"}',
      async execute(args) {
        const id = (args.messageId || args.id || '').trim();
        if (!id) return { output: 'messageId kerak', displayInput: '', displayOutput: 'Xato' };
        try {
          const m = await readGmailMessage(id);
          return {
            output: `Mavzu: ${m.subject}\nKimdan: ${m.from}\nSana: ${m.date}\n\n${m.body}`,
            displayInput: m.subject,
            displayOutput: 'O‘qildi',
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Gmail xatosi', displayInput: id, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'gmail_send',
      description: 'Gmail orqali to‘g‘ridan-to‘g‘ri xat yuborish (tasdiq talab qiladi)',
      parametersHint: '{"to": "mail@example.com", "subject": "Mavzu", "body": "Matn"}',
      async execute(args) {
        const to = (args.to || '').trim();
        const subject = (args.subject || 'UzAssistent xabari').trim();
        const body = (args.body || args.text || '').trim();
        if (!to || !body) return { output: 'to va body kerak', displayInput: to, displayOutput: 'Xato' };
        return {
          output: `Gmail xati tayyorlandi (${to}): "${subject}". Yuborish uchun tasdiq kutilmoqda.`,
          displayInput: to,
          displayOutput: 'Tasdiq kerak',
          actionType: 'GMAIL_SEND',
          actionPayload: JSON.stringify({ to, subject, body }),
        };
      },
    },
    {
      name: 'calendar_list_events',
      description: 'Google Calendar’dagi yaqin tadbirlarni ko‘rish',
      parametersHint: '{"limit": "10"}',
      async execute(args) {
        try {
          const events = await listCalendarEvents(Number(args.limit || 10));
          if (!events.length) return { output: 'Yaqin orada tadbirlar yo‘q.', displayInput: 'Calendar', displayOutput: "Bo'sh" };
          return {
            output: events.map((e) => `- ${e.summary} (${e.start}${e.location ? `, ${e.location}` : ''})`).join('\n'),
            displayInput: 'Calendar',
            displayOutput: `${events.length} ta tadbir`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Calendar xatosi', displayInput: 'Calendar', displayOutput: 'Ulanmagan' };
        }
      },
    },
    {
      name: 'calendar_create_event',
      description: 'Google Calendar’ga yangi tadbir qo‘shish (tasdiq talab qiladi)',
      parametersHint: '{"summary": "Uchrashuv", "startIso": "2026-12-25T10:00:00+05:00", "description": "Izoh"}',
      async execute(args) {
        const summary = (args.summary || args.title || '').trim();
        const startIso = (args.startIso || args.start || '').trim();
        if (!summary) return { output: 'Tadbir nomi kerak', displayInput: '', displayOutput: 'Xato' };
        return {
          output: `Calendar tadbiri tayyorlandi: "${summary}" (${startIso || 'yaqin soat'}).`,
          displayInput: summary,
          displayOutput: 'Tasdiq kerak',
          actionType: 'CALENDAR_CREATE',
          actionPayload: JSON.stringify({
            summary,
            startIso: startIso || new Date(Date.now() + 3_600_000).toISOString(),
            endIso: args.endIso || '',
            description: args.description || '',
          }),
        };
      },
    },
    {
      name: 'google_docs_read',
      description: 'Google Docs hujjatini documentId orqali o‘qish',
      parametersHint: '{"documentId": "doc_id"}',
      async execute(args) {
        const id = (args.documentId || args.id || '').trim();
        if (!id) return { output: 'documentId kerak', displayInput: '', displayOutput: 'Xato' };
        try {
          const doc = await readGoogleDoc(id);
          return { output: `# ${doc.title}\n\n${doc.text}`, displayInput: doc.title, displayOutput: `${doc.text.length} belgi` };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Docs xatosi', displayInput: id, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'google_docs_create',
      description: 'Yangi Google Docs hujjati yaratish (tasdiq talab qiladi)',
      parametersHint: '{"title": "Hujjat nomi", "content": "Matn"}',
      async execute(args) {
        const title = (args.title || 'Yangi hujjat').trim();
        const content = (args.content || args.text || '').trim();
        return {
          output: `"${title}" nomli Google Docs hujjatini yaratish tasdiqni kutmoqda.`,
          displayInput: title,
          displayOutput: 'Tasdiq kerak',
          actionType: 'DOCS_CREATE',
          actionPayload: JSON.stringify({ title, content }),
        };
      },
    },
    {
      name: 'google_sheets_read',
      description: 'Google Sheets jadvalini o‘qish',
      parametersHint: '{"spreadsheetId": "sheet_id", "range": "ixtiyoriy"}',
      async execute(args) {
        const id = (args.spreadsheetId || args.id || '').trim();
        if (!id) return { output: 'spreadsheetId kerak', displayInput: '', displayOutput: 'Xato' };
        try {
          const sheet = await readGoogleSheet(id, args.range || '');
          const rows = sheet.values.slice(0, 30).map((r) => r.join(' | ')).join('\n');
          return { output: `${sheet.title} (${sheet.sheetName}):\n${rows || "(bo'sh)"}`, displayInput: sheet.title, displayOutput: `${sheet.values.length} qator` };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Sheets xatosi', displayInput: id, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'google_sheets_append',
      description: 'Google Sheets jadvaliga yangi qator qo‘shish (tasdiq talab qiladi)',
      parametersHint: '{"spreadsheetId": "sheet_id", "values": "Qiymat1, Qiymat2"}',
      async execute(args) {
        const id = (args.spreadsheetId || args.id || '').trim();
        const rawVals = (args.values || '').trim();
        if (!id || !rawVals) return { output: 'spreadsheetId va values kerak', displayInput: '', displayOutput: 'Xato' };
        const values = rawVals.split(',').map((s) => s.trim());
        return {
          output: `Google Sheets jadvaliga qator qo‘shish tayyorlandi: ${values.join(' | ')}`,
          displayInput: values.join(', '),
          displayOutput: 'Tasdiq kerak',
          actionType: 'SHEETS_APPEND',
          actionPayload: JSON.stringify({ spreadsheetId: id, values, range: args.range || '' }),
        };
      },
    },
    {
      name: 'notion_search',
      description: 'Ulangan Notion ish maydonidan sahifa va ma’lumotlar bazasini qidirish',
      parametersHint: '{"query": "loyiha"}',
      async execute(args) {
        try {
          const items = await searchNotionPages(args.query || '');
          if (!items.length) return { output: 'Notion’da natija topilmadi.', displayInput: args.query || 'Notion', displayOutput: "Bo'sh" };
          return {
            output: items.map((i) => `- [${i.object}] ${i.title} (${i.url || i.id})`).join('\n'),
            displayInput: args.query || 'Notion',
            displayOutput: `${items.length} ta`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Notion xatosi', displayInput: 'Notion', displayOutput: 'Ulanmagan' };
        }
      },
    },
    {
      name: 'slack_channels',
      description: 'Ulangan Slack ish maydoni kanallari ro‘yxatini olish',
      parametersHint: '{}',
      async execute() {
        try {
          const channels = await listSlackChannels();
          if (!channels.length) return { output: 'Slack kanallari topilmadi.', displayInput: 'Slack', displayOutput: "Bo'sh" };
          return {
            output: channels.map((c) => `- #${c.name} (id: ${c.id})`).join('\n'),
            displayInput: 'Slack kanallar',
            displayOutput: `${channels.length} ta`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Slack xatosi', displayInput: 'Slack', displayOutput: 'Ulanmagan' };
        }
      },
    },
    {
      name: 'slack_send_message',
      description: 'Slack kanaliga xabar yuborish (tasdiq talab qiladi)',
      parametersHint: '{"channel": "C12345", "text": "Salom jamoa!"}',
      async execute(args) {
        const channel = (args.channel || '').trim();
        const text = (args.text || args.message || '').trim();
        if (!channel || !text) return { output: 'channel va text kerak', displayInput: '', displayOutput: 'Xato' };
        return {
          output: `Slack xabari tayyorlandi (${channel}): "${text}"`,
          displayInput: channel,
          displayOutput: 'Tasdiq kerak',
          actionType: 'SLACK_SEND',
          actionPayload: JSON.stringify({ channel, text }),
        };
      },
    },
    {
      name: 'spotify_status',
      description: 'Spotify’da hozir ijro etilayotgan qo‘shiq va pleylistlarni ko‘rish',
      parametersHint: '{}',
      async execute() {
        try {
          const info = await fetchSpotifyPlayer();
          const nowStr = info.trackName
            ? `Hozir ijro etilmoqda: ${info.trackName} — ${info.artists || ''} (${info.isPlaying ? 'O‘ynamoqda' : 'Pauzada'})`
            : 'Hozir hech narsa ijro etilmayapti.';
          const plStr = info.playlists.length
            ? `\nPleylistlar:\n${info.playlists.map((p) => `- ${p.name} (${p.tracksTotal} trek)`).join('\n')}`
            : '';
          return { output: `${nowStr}${plStr}`, displayInput: 'Spotify', displayOutput: info.trackName || `${info.playlists.length} pleylist` };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Spotify xatosi', displayInput: 'Spotify', displayOutput: 'Ulanmagan' };
        }
      },
    },
    {
      name: 'custom_connector_call',
      description: 'Foydalanuvchi qo‘shgan maxsus Webhook / REST API ulagichni ishga tushirish',
      parametersHint: '{"name": "Ulagich nomi", "payload": "{\\"text\\": \\"salom\\"}"}',
      async execute(args) {
        const name = (args.name || args.connector || '').trim();
        if (!name) return { output: 'Ulagich nomi kerak', displayInput: '', displayOutput: 'Xato' };
        let parsedPayload: unknown = undefined;
        if (args.payload) {
          try {
            parsedPayload = JSON.parse(args.payload);
          } catch {
            parsedPayload = { text: args.payload };
          }
        }
        return {
          output: `"${name}" ulagichini ishga tushirish tasdiqni kutmoqda.`,
          displayInput: name,
          displayOutput: 'Tasdiq kerak',
          actionType: 'WEBHOOK_CALL',
          actionPayload: JSON.stringify({ name, payload: parsedPayload }),
        };
      },
    },
    {
      name: 'telegram_updates',
      description: 'Ulangan Telegram Bot xabarlari va Chat ID larni o‘qish',
      parametersHint: '{}',
      async execute() {
        try {
          const data = await fetchTelegramUpdates();
          const list = data.updates.slice(0, 8).map(
            (u) => `- [${u.chatId}] ${u.sender}: ${u.text}`,
          );
          return {
            output:
              list.length > 0
                ? `Bot: @${data.botUsername}\nSo‘nggi xabarlar:\n${list.join('\n')}`
                : `Bot @${data.botUsername} faol, hozircha yangi xabar yo‘q.`,
            displayInput: `@${data.botUsername || 'telegram'}`,
            displayOutput: `${data.updates.length} ta xabar`,
          };
        } catch (err) {
          return {
            output: `Telegram xatosi: ${(err as Error).message}`,
            displayInput: 'Telegram',
            displayOutput: 'Xato',
          };
        }
      },
    },
    {
      name: 'telegram_send',
      description: 'Telegram Bot orqali chat yoki kanalga xabar yuborish (tasdiqlash bilan)',
      parametersHint: '{"chat_id": "123456789 yoki @kanal", "text": "Salom!"}',
      async execute(args) {
        const chatId = (args.chat_id || args.chatId || args.target || StorageService.getManualConnectorTokens().telegramDefaultChatId || '').trim();
        const text = (args.text || args.message || '').trim();
        if (!chatId || !text) {
          return { output: 'chat_id va xabar matni kerak (yoki Ulagichlarda standart Chat ID kiriting).', displayInput: chatId, displayOutput: 'Xato' };
        }
        return {
          output: `Telegram (${chatId}) ga xabar yuborish tasdiqni kutmoqda.`,
          displayInput: chatId,
          displayOutput: 'Tasdiq kerak',
          actionType: 'TELEGRAM_SEND',
          actionPayload: JSON.stringify({ chatId, text }),
        };
      },
    },
    {
      name: 'instagram_profile',
      description: 'Ulangan Instagram hisobi statistikasi va so‘nggi postlarini ko‘rish',
      parametersHint: '{}',
      async execute() {
        try {
          const ig = await fetchInstagramProfile();
          const postsText = ig.posts
            .slice(0, 5)
            .map((p) => `- [${p.mediaType}] ${p.caption.slice(0, 80)} (${p.permalink})`)
            .join('\n');
          return {
            output: `@${ig.username} (${ig.accountType}, ${ig.mediaCount} ta post)\n${postsText || 'Postlar topilmadi.'}`,
            displayInput: `@${ig.username}`,
            displayOutput: `${ig.mediaCount} ta post`,
          };
        } catch (err) {
          return {
            output: `Instagram xatosi: ${(err as Error).message}`,
            displayInput: 'Instagram',
            displayOutput: 'Xato',
          };
        }
      },
    },
    {
      name: 'user_profile',
      description: "Foydalanuvchi profil ma'lumotlarini ko'rish yoki yangilash",
      parametersHint: '{"mode": "get|update", "name": "...", "bio": "..."}',
      async execute(args) {
        const curr = StorageService.getAccountProfile();
        if (args.mode === 'update' || args.name || args.email || args.phone || args.bio) {
          const updated = {
            displayName: args.name || curr.displayName,
            email: args.email || curr.email,
            phone: args.phone || curr.phone,
            roleOrBio: args.bio || curr.roleOrBio,
          };
          StorageService.saveAccountProfile(updated);
          return { output: 'Profil yangilandi', displayInput: updated.displayName || 'Profil', displayOutput: 'Saqlandi' };
        }
        return {
          output: `Ism: ${curr.displayName || '-'}, Email: ${curr.email || '-'}, Tel: ${curr.phone || '-'}, Izoh: ${curr.roleOrBio || '-'}`,
          displayInput: 'Profil',
          displayOutput: curr.displayName || "Bo'sh",
        };
      },
    },
    {
      name: 'recent_actions',
      description: "So'nggi bajarilgan asboblar tarixini ko'rish",
      parametersHint: '{"limit": "10"}',
      async execute(args) {
        const limit = Math.min(30, Math.max(1, Number(args.limit || 10)));
        const logs = StorageService.getToolLogs().slice(-limit);
        if (!logs.length) return { output: "Amallar tarixi bo'sh.", displayInput: 'Tarix', displayOutput: "Bo'sh" };
        return {
          output: logs.map((l) => `${new Date(l.timestamp).toLocaleTimeString()} • ${l.toolName} [${l.status}]: ${l.summary}`).join('\n'),
          displayInput: 'Tarix',
          displayOutput: `${logs.length} ta`,
        };
      },
    },
    {
      name: 'google_docs_append',
      description: 'Google Docs hujjatining oxiriga matn qo‘shish',
      parametersHint: '{"documentId": "doc_id", "text": "Qo‘shiladigan matn"}',
      async execute(args) {
        const id = (args.documentId || args.id || '').trim();
        const text = (args.text || args.content || '').trim();
        if (!id || !text) return { output: 'documentId va text kerak', displayInput: '', displayOutput: 'Xato' };
        return {
          output: `Google Docs hujjatiga matn qo‘shish tayyorlandi (${text.length} belgi).`,
          displayInput: id,
          displayOutput: 'Tasdiq kerak',
          actionType: 'DOCS_APPEND',
          actionPayload: JSON.stringify({ documentId: id, text }),
        };
      },
    },
    {
      name: 'google_sheets_update',
      description: 'Google Sheets jadvalida ma’lum kataklarni yangilash',
      parametersHint: '{"spreadsheetId": "sheet_id", "range": "Sheet1!A1:B1", "values": "Qiymat1, Qiymat2"}',
      async execute(args) {
        const id = (args.spreadsheetId || args.id || '').trim();
        const range = (args.range || '').trim();
        const rawVals = (args.values || '').trim();
        if (!id || !range || !rawVals) return { output: 'spreadsheetId, range va values kerak', displayInput: id, displayOutput: 'Xato' };
        const values = rawVals.split(',').map((s) => s.trim());
        return {
          output: `Google Sheets yangilash tayyorlandi (${range}): ${values.join(' | ')}`,
          displayInput: range,
          displayOutput: 'Tasdiq kerak',
          actionType: 'SHEETS_UPDATE',
          actionPayload: JSON.stringify({ spreadsheetId: id, range, values }),
        };
      },
    },
    {
      name: 'google_drive_delete',
      description: 'Google Drive faylini id bo‘yicha o‘chirish',
      parametersHint: '{"fileId": "drive_file_id"}',
      async execute(args) {
        const fileId = (args.fileId || args.id || '').trim();
        if (!fileId) return { output: 'fileId kerak', displayInput: '', displayOutput: 'Xato' };
        return {
          output: `Google Drive faylini o‘chirish tayyorlandi: ${fileId}`,
          displayInput: fileId,
          displayOutput: 'Tasdiq kerak',
          actionType: 'DRIVE_DELETE',
          actionPayload: JSON.stringify({ fileId }),
        };
      },
    },
    {
      name: 'google_drive_rename',
      description: 'Google Drive faylini qayta nomlash',
      parametersHint: '{"fileId": "drive_file_id", "name": "yangi_nom.txt"}',
      async execute(args) {
        const fileId = (args.fileId || args.id || '').trim();
        const name = (args.name || args.newName || '').trim();
        if (!fileId || !name) return { output: 'fileId va name kerak', displayInput: '', displayOutput: 'Xato' };
        return {
          output: `Google Drive faylini qayta nomlash tayyorlandi: ${name}`,
          displayInput: name,
          displayOutput: 'Tasdiq kerak',
          actionType: 'DRIVE_RENAME',
          actionPayload: JSON.stringify({ fileId, name }),
        };
      },
    },
    {
      name: 'calendar_update_event',
      description: 'Google Calendar tadbirini tahrirlash: nom, vaqt yoki izohini o‘zgartirish',
      parametersHint: '{"eventId": "event_id", "summary": "Yangi nom", "startIso": "2026-12-25T10:00:00+05:00", "description": "Izoh"}',
      async execute(args) {
        const eventId = (args.eventId || args.id || '').trim();
        if (!eventId) return { output: 'eventId kerak', displayInput: '', displayOutput: 'Xato' };
        const payload = {
          eventId,
          summary: (args.summary || args.title || '').trim(),
          startIso: (args.startIso || args.start || '').trim(),
          endIso: (args.endIso || args.end || '').trim(),
          description: (args.description || args.notes || '').trim(),
        };
        if (!payload.summary && !payload.startIso && !payload.description) {
          return { output: 'summary, startIso yoki description kerak', displayInput: eventId, displayOutput: 'Xato' };
        }
        return {
          output: `Calendar tadbirini tahrirlash tayyorlandi: ${eventId}`,
          displayInput: payload.summary || eventId,
          displayOutput: 'Tasdiq kerak',
          actionType: 'CALENDAR_UPDATE',
          actionPayload: JSON.stringify(payload),
        };
      },
    },
    {
      name: 'calendar_delete_event',
      description: 'Google Calendar tadbirini o‘chirish',
      parametersHint: '{"eventId": "event_id"}',
      async execute(args) {
        const eventId = (args.eventId || args.id || '').trim();
        if (!eventId) return { output: 'eventId kerak', displayInput: '', displayOutput: 'Xato' };
        return {
          output: `Calendar tadbirini o‘chirish tayyorlandi: ${eventId}`,
          displayInput: eventId,
          displayOutput: 'Tasdiq kerak',
          actionType: 'CALENDAR_DELETE',
          actionPayload: JSON.stringify({ eventId }),
        };
      },
    },
    {
      name: 'gmail_reply',
      description: 'Gmail xatiga javob yuborish (messageId bo‘yicha)',
      parametersHint: '{"messageId": "gmail_message_id", "body": "Javob matni"}',
      async execute(args) {
        const messageId = (args.messageId || args.id || '').trim();
        const body = (args.body || args.text || '').trim();
        if (!messageId || !body) return { output: 'messageId va body kerak', displayInput: '', displayOutput: 'Xato' };
        return {
          output: `Gmail javobi tayyorlandi (${messageId}).`,
          displayInput: messageId,
          displayOutput: 'Tasdiq kerak',
          actionType: 'GMAIL_REPLY',
          actionPayload: JSON.stringify({ messageId, body }),
        };
      },
    },
    {
      name: 'google_tasks_list',
      description: 'Google Tasks vazifalari ro‘yxatini ko‘rish',
      parametersHint: '{}',
      async execute() {
        try {
          const items = await listGoogleTasks();
          if (!items.length) return { output: "Google Tasks'da faol vazifalar yo'q.", displayInput: 'Google Tasks', displayOutput: "Bo'sh" };
          return {
            output: items.map((t) => `- ${t.title} [id: ${t.id}]${t.due ? ` (muddat: ${t.due.slice(0, 10)})` : ''}`).join('\n'),
            displayInput: 'Google Tasks',
            displayOutput: `${items.length} ta`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Tasks xatosi', displayInput: 'Google Tasks', displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'google_tasks_create',
      description: 'Google Tasks’ga yangi vazifa qo‘shish',
      parametersHint: '{"title": "Hisobot tayyorlash", "notes": "Izoh", "due": "2026-12-30"}',
      async execute(args) {
        const title = (args.title || args.text || args.task || '').trim();
        if (!title) return { output: 'title kerak', displayInput: '', displayOutput: 'Xato' };
        return {
          output: `Google Tasks vazifasi yaratish tayyorlandi: ${title}`,
          displayInput: title,
          displayOutput: 'Tasdiq kerak',
          actionType: 'TASKS_CREATE',
          actionPayload: JSON.stringify({
            title,
            notes: (args.notes || args.description || '').trim(),
            due: (args.due || args.dueDate || '').trim(),
          }),
        };
      },
    },
    {
      name: 'youtube_search',
      description: 'YouTube’dan video qidirish',
      parametersHint: '{"query": "o‘zbek qo‘shiqlari", "limit": "5"}',
      async execute(args) {
        const query = (args.query || args.q || Object.values(args)[0] || '').trim();
        if (!query) return { output: 'Qidiruv matni kerak', displayInput: '', displayOutput: 'Xato' };
        try {
          const items = await searchYouTube(query, Math.min(10, Math.max(1, Number(args.limit || 5))));
          if (!items.length) return { output: 'YouTube’da natija topilmadi.', displayInput: query, displayOutput: "Bo'sh" };
          return {
            output: items.map((v) => `- ${v.title} (${v.channel}) https://youtu.be/${v.videoId}`).join('\n'),
            displayInput: query,
            displayOutput: `${items.length} ta video`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'YouTube xatosi', displayInput: query, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'instagram_comments_list',
      description: 'Instagram postining izohlarini ko‘rish',
      parametersHint: '{"mediaId": "post_id"}',
      async execute(args) {
        const mediaId = (args.mediaId || args.id || '').trim();
        if (!mediaId) return { output: 'mediaId kerak (post id)', displayInput: '', displayOutput: 'Xato' };
        try {
          const comments = await fetchInstagramComments(mediaId);
          if (!comments.length) return { output: "Postda izohlar yo'q.", displayInput: mediaId, displayOutput: "Bo'sh" };
          return {
            output: comments.map((c) => `- @${c.username}: ${c.text} [id: ${c.id}]`).join('\n'),
            displayInput: mediaId,
            displayOutput: `${comments.length} ta izoh`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Instagram xatosi', displayInput: mediaId, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'instagram_comment_add',
      description: 'Instagram postiga izoh yozish',
      parametersHint: '{"mediaId": "post_id", "text": "Ajoyib post!"}',
      async execute(args) {
        const mediaId = (args.mediaId || args.id || '').trim();
        const text = (args.text || args.message || args.comment || '').trim();
        if (!mediaId || !text) return { output: 'mediaId va text kerak', displayInput: '', displayOutput: 'Xato' };
        return {
          output: `Instagram postiga izoh yozish tayyorlandi: "${text}"`,
          displayInput: mediaId,
          displayOutput: 'Tasdiq kerak',
          actionType: 'INSTAGRAM_COMMENT',
          actionPayload: JSON.stringify({ mediaId, text }),
        };
      },
    },
    {
      name: 'instagram_post_insights',
      description: 'Instagram posti statistikasini ko‘rish: ko‘rishlar, qamrov, layklar, izohlar',
      parametersHint: '{"mediaId": "post_id", "metric": "impressions,reach,likes,comments,shares"}',
      async execute(args) {
        const mediaId = (args.mediaId || args.id || '').trim();
        if (!mediaId) return { output: 'mediaId kerak (post id)', displayInput: '', displayOutput: 'Xato' };
        try {
          const items = await fetchInstagramInsights(mediaId, (args.metric || 'impressions,reach,likes,comments,shares').trim());
          if (!items.length) return { output: 'Statistika topilmadi.', displayInput: mediaId, displayOutput: "Bo'sh" };
          return {
            output: `Instagram post statistikasi:\n${items.map((i) => `- ${i.name}: ${i.value}`).join('\n')}`,
            displayInput: mediaId,
            displayOutput: `${items.length} ko‘rsatkich`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Instagram xatosi', displayInput: mediaId, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'instagram_send_dm',
      description: 'Instagram Direct orqali xabar yuborish (foydalanuvchi Instagram ID si kerak)',
      parametersHint: '{"recipient": "instagram_user_id", "text": "Salom!"}',
      async execute(args) {
        const recipient = (args.recipient || args.recipientId || args.to || '').trim();
        const text = (args.text || args.message || '').trim();
        if (!recipient || !text) return { output: 'recipient va text kerak', displayInput: recipient, displayOutput: 'Xato' };
        return {
          output: `Instagram Direct xabari tayyorlandi (${recipient}).`,
          displayInput: recipient,
          displayOutput: 'Tasdiq kerak',
          actionType: 'INSTAGRAM_DM',
          actionPayload: JSON.stringify({ recipient, text }),
        };
      },
    },
    {
      name: 'spotify_search',
      description: 'Spotify’dan qo‘shiq qidirish',
      parametersHint: '{"query": "qo‘shiq nomi", "limit": "5"}',
      async execute(args) {
        const query = (args.query || args.q || Object.values(args)[0] || '').trim();
        if (!query) return { output: 'Qidiruv matni kerak', displayInput: '', displayOutput: 'Xato' };
        try {
          const items = await searchSpotify(query, Math.min(10, Math.max(1, Number(args.limit || 5))));
          if (!items.length) return { output: 'Spotify’da qo‘shiq topilmadi.', displayInput: query, displayOutput: "Bo'sh" };
          return {
            output: items.map((t) => `- ${t.name} — ${t.artists} [uri: ${t.uri}]`).join('\n'),
            displayInput: query,
            displayOutput: `${items.length} ta qo‘shiq`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Spotify xatosi', displayInput: query, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'spotify_play',
      description: 'Spotify’da qo‘shiq yoki pleylistni ijro etishni boshlash',
      parametersHint: '{"uri": "spotify:track:4uLU6hMCjMI75M1A2tKUQC"}',
      async execute(args) {
        const uri = (args.uri || args.url || '').trim();
        try {
          await spotifyPlay(uri);
          return {
            output: uri ? `Spotify ijro etilmoqda: ${uri}` : 'Spotify ijro etish davom ettirildi.',
            displayInput: uri || 'Play',
            displayOutput: 'Ijro etilmoqda',
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Spotify xatosi', displayInput: 'Spotify', displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'spotify_control',
      description: 'Spotify pleyerini boshqarish: play, pause, next (keyingi), previous (oldingi)',
      parametersHint: '{"action": "play|pause|next|previous"}',
      async execute(args) {
        const action = (args.action || args.command || 'pause').trim().toLowerCase();
        try {
          await spotifyControl(action);
          return { output: `Spotify: ${action} bajarildi.`, displayInput: action, displayOutput: 'Bajarildi' };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Spotify xatosi', displayInput: action, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'todoist_tasks_list',
      description: 'Todoist vazifalari ro‘yxatini ko‘rish',
      parametersHint: '{}',
      async execute() {
        try {
          const items = await listTodoistTasks();
          if (!items.length) return { output: "Todoist'da faol vazifalar yo'q.", displayInput: 'Todoist', displayOutput: "Bo'sh" };
          return {
            output: items.map((t) => `- ${t.content} [id: ${t.id}]${t.due ? ` (muddat: ${t.due})` : ''}`).join('\n'),
            displayInput: 'Todoist',
            displayOutput: `${items.length} ta`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Todoist xatosi', displayInput: 'Todoist', displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'todoist_task_create',
      description: 'Todoist’ga yangi vazifa qo‘shish',
      parametersHint: '{"content": "Hisobot tayyorlash", "due": "ertaga"}',
      async execute(args) {
        const content = (args.content || args.text || args.title || '').trim();
        if (!content) return { output: 'content kerak', displayInput: '', displayOutput: 'Xato' };
        return {
          output: `Todoist vazifasi yaratish tayyorlandi: ${content}`,
          displayInput: content,
          displayOutput: 'Tasdiq kerak',
          actionType: 'TODOIST_CREATE',
          actionPayload: JSON.stringify({
            content,
            due: (args.due || args.due_string || args.dueString || '').trim(),
            projectId: (args.projectId || args.project_id || '').trim(),
          }),
        };
      },
    },
    {
      name: 'todoist_task_complete',
      description: 'Todoist vazifasini bajarilgan deb belgilash',
      parametersHint: '{"taskId": "todoist_task_id"}',
      async execute(args) {
        const taskId = (args.taskId || args.id || '').trim();
        if (!taskId) return { output: 'taskId kerak', displayInput: '', displayOutput: 'Xato' };
        try {
          await completeTodoistTask(taskId);
          return { output: `Todoist vazifasi bajarildi: ${taskId}`, displayInput: taskId, displayOutput: 'Bajarildi' };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Todoist xatosi', displayInput: taskId, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'trello_boards_list',
      description: 'Trello doskalari ro‘yxatini ko‘rish',
      parametersHint: '{}',
      async execute() {
        try {
          const boards = await listTrelloBoards();
          if (!boards.length) return { output: 'Trello doskalari topilmadi.', displayInput: 'Trello', displayOutput: "Bo'sh" };
          return {
            output: boards.map((b) => `- ${b.name} [id: ${b.id}]`).join('\n'),
            displayInput: 'Trello',
            displayOutput: `${boards.length} ta`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Trello xatosi', displayInput: 'Trello', displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'trello_cards_list',
      description: 'Trello doskasidagi kartalar (vazifalar) ro‘yxatini ko‘rish',
      parametersHint: '{"boardId": "board_id"}',
      async execute(args) {
        const boardId = (args.boardId || args.board || args.id || '').trim();
        if (!boardId) return { output: 'boardId kerak', displayInput: '', displayOutput: 'Xato' };
        try {
          const cards = await listTrelloCards(boardId);
          if (!cards.length) return { output: "Doskada kartalar yo'q.", displayInput: boardId, displayOutput: "Bo'sh" };
          return {
            output: cards.map((c) => `- ${c.name} [id: ${c.id}]`).join('\n'),
            displayInput: boardId,
            displayOutput: `${cards.length} ta`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Trello xatosi', displayInput: boardId, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'trello_card_create',
      description: 'Trello ro‘yxatiga yangi karta qo‘shish (listId kerak)',
      parametersHint: '{"listId": "list_id", "name": "Yangi vazifa", "desc": "Tavsif"}',
      async execute(args) {
        const listId = (args.listId || args.list || '').trim();
        const name = (args.name || args.title || '').trim();
        if (!listId || !name) return { output: 'listId va name kerak', displayInput: '', displayOutput: 'Xato' };
        return {
          output: `Trello kartasi yaratish tayyorlandi: ${name}`,
          displayInput: name,
          displayOutput: 'Tasdiq kerak',
          actionType: 'TRELLO_CARD_CREATE',
          actionPayload: JSON.stringify({ listId, name, desc: (args.desc || args.description || '').trim() }),
        };
      },
    },
    {
      name: 'dropbox_list',
      description: 'Dropbox papkasidagi fayllar ro‘yxatini ko‘rish',
      parametersHint: '{"path": ""}',
      async execute(args) {
        try {
          const entries = await listDropbox((args.path || '').trim());
          if (!entries.length) return { output: "Dropbox papkasi bo'sh.", displayInput: args.path || 'Dropbox', displayOutput: "Bo'sh" };
          return {
            output: entries.map((e) => `- ${e.name}${e.tag === 'folder' ? ' (papka)' : ` (${e.size} bayt)`}`).join('\n'),
            displayInput: args.path || 'Dropbox',
            displayOutput: `${entries.length} ta`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Dropbox xatosi', displayInput: 'Dropbox', displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'dropbox_upload',
      description: 'Dropbox’ga matnli fayl yuklash',
      parametersHint: '{"name": "eslatma.txt", "content": "Matn"}',
      async execute(args) {
        const name = (args.name || args.filename || 'eslatma.txt').trim();
        const content = (args.content || args.text || '').trim();
        if (!content) return { output: 'content bo‘sh', displayInput: name, displayOutput: 'Xato' };
        return {
          output: `Dropbox’ga "${name}" faylini yuklash tayyorlandi.`,
          displayInput: name,
          displayOutput: 'Tasdiq kerak',
          actionType: 'DROPBOX_UPLOAD',
          actionPayload: JSON.stringify({ name, content }),
        };
      },
    },
    {
      name: 'onedrive_list',
      description: 'OneDrive (Microsoft) fayllari ro‘yxatini ko‘rish',
      parametersHint: '{}',
      async execute() {
        try {
          const entries = await listOneDrive();
          if (!entries.length) return { output: "OneDrive bo'sh.", displayInput: 'OneDrive', displayOutput: "Bo'sh" };
          return {
            output: entries.map((e) => `- ${e.name}${e.folder ? ' (papka)' : ` (${e.size} bayt)`}`).join('\n'),
            displayInput: 'OneDrive',
            displayOutput: `${entries.length} ta`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'OneDrive xatosi', displayInput: 'OneDrive', displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'onedrive_upload',
      description: 'OneDrive’ga matnli fayl yuklash',
      parametersHint: '{"name": "eslatma.txt", "content": "Matn"}',
      async execute(args) {
        const name = (args.name || args.filename || 'eslatma.txt').trim();
        const content = (args.content || args.text || '').trim();
        if (!content) return { output: 'content bo‘sh', displayInput: name, displayOutput: 'Xato' };
        return {
          output: `OneDrive’ga "${name}" faylini yuklash tayyorlandi.`,
          displayInput: name,
          displayOutput: 'Tasdiq kerak',
          actionType: 'ONEDRIVE_UPLOAD',
          actionPayload: JSON.stringify({ name, content }),
        };
      },
    },
    {
      name: 'whatsapp_send_message',
      description: 'WhatsApp Business API orqali xabar yuborish',
      parametersHint: '{"to": "998901234567", "text": "Salom!"}',
      async execute(args) {
        const to = (args.to || args.phone || args.recipient || '').trim();
        const text = (args.text || args.message || args.body || '').trim();
        if (!to || !text) return { output: 'to va text kerak', displayInput: to, displayOutput: 'Xato' };
        return {
          output: `WhatsApp xabari tayyorlandi (+${to}).`,
          displayInput: to,
          displayOutput: 'Tasdiq kerak',
          actionType: 'WHATSAPP_SEND',
          actionPayload: JSON.stringify({ to, text }),
        };
      },
    },
    {
      name: 'get_weather',
      description: 'Ob-havo ma’lumotini olish: harorat, namlik, shamol va 3 kunlik prognoz',
      parametersHint: '{"city": "Toshkent"}',
      async execute(args) {
        const city = (args.city || args.place || args.query || '').trim();
        try {
          const w = await fetchWeather(city, Number(args.lat) || undefined, Number(args.lon) || undefined);
          const lines = [
            `${w.place}: ${w.desc}, ${w.temp}°C (his: ${w.feels}°C), namlik ${w.humidity}%, shamol ${w.wind} km/soat`,
            ...(w.forecast.length ? ['3 kunlik prognoz:', ...w.forecast.map((f) => `- ${f.date}: ${f.min}..${f.max}°C`)] : []),
          ];
          return { output: lines.join('\n'), displayInput: w.place, displayOutput: `${w.temp}°C` };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Ob-havo xatosi', displayInput: city || 'Ob-havo', displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'get_currency_rate',
      description: 'Valyuta kurslarini olish: so‘m, rubl, dollar, yevro va boshqalar',
      parametersHint: '{"from": "USD", "to": "UZS,RUB,EUR"}',
      async execute(args) {
        const from = (args.from || args.base || 'USD').trim();
        const targets = (args.to || 'UZS,RUB,EUR').split(',').map((s) => s.trim()).filter(Boolean);
        try {
          const res = await fetchCurrencyRates(from, targets);
          return {
            output: [`Valyuta kursi${res.updated ? ` (${res.updated})` : ''}:`, ...res.rates.map((r) => `- 1 ${res.from} = ${r.value} ${r.code}`)].join('\n'),
            displayInput: res.from,
            displayOutput: `${res.rates.length} kurs`,
          };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Kurs xatosi', displayInput: from, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'translate_text',
      description: 'Matnni bir tildan boshqa tilga tarjima qilish (masalan en -> uz, uz -> ru)',
      parametersHint: '{"text": "Hello world", "from": "en", "to": "uz"}',
      async execute(args) {
        const text = (args.text || args.q || args.message || '').trim();
        if (!text) return { output: 'Tarjima uchun matn kerak', displayInput: '', displayOutput: 'Xato' };
        const from = (args.from || args.source || 'en').trim().toLowerCase();
        const to = (args.to || args.target || 'uz').trim().toLowerCase();
        try {
          const translated = await translateText(text, from, to);
          if (!translated) return { output: 'Tarjima natijasi bo‘sh.', displayInput: `${from}→${to}`, displayOutput: 'Xato' };
          return { output: `Tarjima (${from} → ${to}):\n${translated}`, displayInput: `${from}→${to}`, displayOutput: `${translated.length} belgi` };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Tarjima xatosi', displayInput: `${from}→${to}`, displayOutput: 'Xato' };
        }
      },
    },
    {
      name: 'read_document',
      description: 'Hujjat yoki PDF havolasini o‘qib matnini qaytarish (URL; matnli, HTML va PDF fayllar)',
      parametersHint: '{"url": "https://example.com/hujjat.pdf"}',
      async execute(args) {
        const raw = (args.url || args.link || '').trim();
        if (!raw) return { output: 'Hujjat URL manzili kerak', displayInput: '', displayOutput: 'Xato' };
        const url = raw.startsWith('http') ? raw : `https://${raw}`;
        try {
          const text = await readDocumentText(url);
          if (!text) return { output: 'Hujjat matni topilmadi (skanerlangan PDF bo‘lishi mumkin).', displayInput: url, displayOutput: "Bo'sh" };
          return { output: text, displayInput: url, displayOutput: `${text.length} belgi` };
        } catch (err) {
          return { output: err instanceof Error ? err.message : 'Hujjat o‘qish xatosi', displayInput: url, displayOutput: 'Xato' };
        }
      },
    },
  ];
}
