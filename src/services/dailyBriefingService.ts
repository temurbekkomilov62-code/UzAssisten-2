import { ApiConfigPolicy } from '../domain/apiConfigPolicy';
import { AiClient } from './aiClient';
import {
  getGoogleWorkspaceState,
  listCalendarEvents,
  listGmailMessages,
} from './googleWorkspace';
import { cancelAppReminder, scheduleAppReminder } from './nativeBridge';
import { SearchClient } from './searchClient';
import { nextId, StorageService } from './storage';
import type { BriefingConfig, ChatMessage, PromptLang } from '../types/models';

const BRIEFING_NOTIF_ID = 908001;

export function getTodayDateString(): string {
  const d = new Date();
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function shouldAutoRunMorningBriefing(cfg: BriefingConfig): boolean {
  if (!cfg.enabled) return false;
  const today = getTodayDateString();
  if (cfg.lastGeneratedDate === today && cfg.lastSummary.trim()) return false;
  const now = new Date();
  const nowMin = now.getHours() * 60 + now.getMinutes();
  const targetMin = cfg.hour * 60 + cfg.minute;
  return nowMin >= targetMin;
}

export async function syncMorningBriefingNotification(cfg: BriefingConfig): Promise<void> {
  if (!cfg.enabled) {
    await cancelAppReminder(BRIEFING_NOTIF_ID);
    return;
  }
  const now = new Date();
  const next = new Date();
  next.setHours(cfg.hour, cfg.minute, 0, 0);
  if (next.getTime() <= now.getTime()) {
    next.setDate(next.getDate() + 1);
  }
  await scheduleAppReminder({
    id: BRIEFING_NOTIF_ID,
    title: 'UzAssistent — Ertalabki brifing',
    body: 'Bugungi taqvim, muhim xatlar va rejalaringiz tayyor.',
    triggerAtMs: next.getTime(),
    repeatDailyHour: cfg.hour,
    repeatDailyMinute: cfg.minute,
  });
}

async function fetchQuickWeatherText(city: string): Promise<string> {
  try {
    const resp = await fetch(
      `https://wttr.in/${encodeURIComponent(city || 'Tashkent')}?format=j1`,
    );
    if (!resp.ok) return '';
    const json = (await resp.json()) as {
      current_condition?: Array<{
        temp_C?: string;
        FeelsLikeC?: string;
        weatherDesc?: Array<{ value?: string }>;
      }>;
      weather?: Array<{ maxtempC?: string; mintempC?: string }>;
    };
    const cur = json.current_condition?.[0];
    const day = json.weather?.[0];
    if (!cur?.temp_C) return '';
    const desc = cur.weatherDesc?.[0]?.value || '';
    const range = day ? ` (min ${day.mintempC}°C / max ${day.maxtempC}°C)` : '';
    return `${city}: ${cur.temp_C}°C${range}${desc ? `, ${desc}` : ''}`;
  } catch {
    return '';
  }
}

export async function generateDailyBriefing(lang: PromptLang): Promise<BriefingConfig> {
  const cfg = StorageService.getBriefingConfig();
  const today = getTodayDateString();
  const gw = getGoogleWorkspaceState();
  const routines = StorageService.getRoutines();
  const facts = StorageService.getMemoryFacts().slice(0, 5);

  const sections: string[] = [];
  let calendarLines: string[] = [];
  let gmailLines: string[] = [];
  let newsLines: string[] = [];

  if (gw.hasToken) {
    try {
      const events = await listCalendarEvents(6);
      calendarLines = events.map((e) => `• ${e.summary} (${e.start || 'vaqti belgilanmagan'})`);
      if (calendarLines.length > 0) {
        sections.push(`Google Calendar:\n${calendarLines.join('\n')}`);
      } else {
        sections.push('Google Calendar: Bugun va yaqin kunlarda tadbirlar yo‘q.');
      }
    } catch {
      sections.push('Google Calendar: Ma’lumot olishda xatolik.');
    }

    try {
      const mails = await listGmailMessages('is:unread', 5);
      const finalMails = mails.length > 0 ? mails : await listGmailMessages('', 4);
      gmailLines = finalMails.map(
        (m) => `• ${m.subject || '(Mavzusiz)'} — ${m.from}${m.snippet ? `: ${m.snippet.slice(0, 80)}` : ''}`,
      );
      if (gmailLines.length > 0) {
        sections.push(`Gmail:\n${gmailLines.join('\n')}`);
      } else {
        sections.push('Gmail: Yangi o‘qilmagan xatlar yo‘q.');
      }
    } catch {
      sections.push('Gmail: Xatlarni tekshirish imkonsiz bo‘ldi.');
    }
  } else {
    sections.push('Google Workspace: Ulanmagan (Ulagichlar bo‘limida ulash mumkin).');
  }

  if (routines.length > 0) {
    sections.push(
      `Rejali vazifalar:\n${routines.slice(0, 5).map((r) => `• ${r.title}`).join('\n')}`,
    );
  }

  const weatherText = await fetchQuickWeatherText(cfg.city || 'Tashkent');
  if (weatherText) {
    sections.push(`Ob-havo: ${weatherText}`);
  }

  if (cfg.includeNews) {
    try {
      const news = await SearchClient.search(`${cfg.city || 'Uzbekistan'} today news`, 3);
      newsLines = news.map((n) => `• ${n.title}${n.snippet ? ` — ${n.snippet.slice(0, 90)}` : ''}`);
      if (newsLines.length > 0) {
        sections.push(`Yangiliklar:\n${newsLines.join('\n')}`);
      }
    } catch {
      // ignore search errors
    }
  }

  const rawContext = sections.join('\n\n');
  let finalSummary = '';

  const aiConfig = StorageService.getAiConfig();
  if (ApiConfigPolicy.isConfigUsable(aiConfig)) {
    try {
      const langPrompt =
        lang === 'RU'
          ? 'Ответь кратко, дружелюбно и структурированно на русском языке.'
          : lang === 'EN'
            ? 'Reply concisely, warmly, and structured in English.'
            : 'Qisqa, tushunarli va tetik ohangda O‘zbek tilida javob ber.';
      const msgs: ChatMessage[] = [
        {
          id: nextId(),
          conversationId: 0,
          role: 'SYSTEM',
          content: `Sen foydalanuvchining shaxsiy ertalabki yordamchisisiz. ${langPrompt} Faqat berilgan real ma’lumotlarga tayan, yo‘q narsani to‘qima. Qisqa bo‘limlar (Taqvim, Xatlar, Vazifalar, Ob-havo/Yangiliklar) ko‘rinishida 8-12 qatorda xulosa yoz.`,
          createdAt: Date.now(),
          sources: [],
          related: [],
          attachments: [],
          toolSteps: [],
        },
        {
          id: nextId(),
          conversationId: 0,
          role: 'USER',
          content: `Bugungi sana: ${today}\nShahar: ${cfg.city}\nXotira eslatmalari: ${facts.map((f) => f.content).join('; ') || 'yo‘q'}\n\nMa’lumotlar:\n${rawContext}`,
          createdAt: Date.now(),
          sources: [],
          related: [],
          attachments: [],
          toolSteps: [],
        },
      ];
      finalSummary = (await AiClient.completeWithFallback(msgs, { temperature: 0.3 })).trim();
    } catch {
      finalSummary = '';
    }
  }

  if (!finalSummary) {
    finalSummary = [
      `📅 Bugungi kun (${today})`,
      weatherText ? `🌤 ${weatherText}` : '',
      calendarLines.length ? `🗓 Taqvim:\n${calendarLines.join('\n')}` : '🗓 Taqvim: rejalashtirilgan tadbir topilmadi',
      gmailLines.length ? `✉️ Gmail:\n${gmailLines.slice(0, 3).join('\n')}` : '',
      routines.length ? `⏰ Vazifalar: ${routines.map((r) => r.title).join(', ')}` : '',
      newsLines.length ? `📰 Yangiliklar:\n${newsLines.slice(0, 2).join('\n')}` : '',
    ]
      .filter(Boolean)
      .join('\n\n');
  }

  const nextCfg: BriefingConfig = {
    ...cfg,
    lastGeneratedDate: today,
    lastSummary: finalSummary,
    lastGeneratedAt: Date.now(),
  };
  StorageService.saveBriefingConfig(nextCfg);
  return nextCfg;
}
