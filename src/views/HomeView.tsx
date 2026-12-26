import React, { useState } from 'react';
import {
  ArrowUp,
  Code2,
  Eye,
  FileText,
  Mic,
  Paperclip,
  Radio,
  Sparkles,
  X,
} from 'lucide-react';
import { JarvisOrb } from '../components/JarvisOrb';
import { FocusArea, SearchMode } from '../core/responses';

interface HomeViewProps {
  activeModel: string;
  screenAgentEnabled: boolean;
  onSubmitPrompt: (prompt: string, mode: SearchMode, focus: FocusArea, attachments: string[]) => void;
  onOpenVoiceCall: () => void;
  onOpenAgents: () => void;
  onOpenConnectors: () => void;
}

const STARTER_CARDS = [
  {
    id: 'code',
    icon: Code2,
    title: 'Kod va Diff',
    subtitle: 'FreeBuff jamoasi bilan tahlil va patch',
    prompt: 'Kotlin Compose ekran uchun diff patch yozib ber',
    mode: 'PRO' as SearchMode,
  },
  {
    id: 'canvas',
    icon: Sparkles,
    title: 'HTML / Canvas',
    subtitle: 'Claude va Gemini uslubida interaktiv ko‘rinish',
    prompt: 'Menga zamonaviy HTML va SVG ob-havo kartasi yaratib ber',
    mode: 'QUICK' as SearchMode,
  },
  {
    id: 'screen',
    icon: Eye,
    title: 'Skydive Yo‘riqnoma',
    subtitle: 'Xavfsiz kuzatish va qadam-baqadam ko‘rsatma',
    prompt: 'Telegram kanal sozlamalarini ochish uchun ekran yo‘riqnomasi ko‘rsat',
    mode: 'QUICK' as SearchMode,
  },
  {
    id: 'research',
    icon: FileText,
    title: 'Chuqur Tahlil',
    subtitle: 'Perplexity uslubida manbali tadqiqot',
    prompt: 'OpenJarvis routing, Ultron xavfsizlik va FreeBuff oqimini chuqur tahlil qil',
    mode: 'DEEP' as SearchMode,
  },
];

export const HomeView: React.FC<HomeViewProps> = ({
  activeModel,
  screenAgentEnabled,
  onSubmitPrompt,
  onOpenVoiceCall,
  onOpenAgents,
  onOpenConnectors,
}) => {
  const [query, setQuery] = useState('');
  const [mode, setMode] = useState<SearchMode>('QUICK');
  const [focus, setFocus] = useState<FocusArea>('ALL');
  const [attachments, setAttachments] = useState<string[]>([]);

  const handleSubmit = (e?: React.FormEvent) => {
    e?.preventDefault();
    const clean = query.trim();
    if (!clean && attachments.length === 0) return;
    onSubmitPrompt(clean || 'Biriktirilgan faylni tahlil qil', mode, focus, attachments);
    setQuery('');
    setAttachments([]);
  };

  const handleAttachDemo = () => {
    const sample = `hujjat_${attachments.length + 1}.kt`;
    setAttachments((prev) => [...prev, sample]);
  };

  return (
    <div className="mx-auto flex h-full w-full max-w-4xl flex-col justify-between px-4 py-3 sm:px-8 sm:py-8">
      <div className="flex min-h-0 flex-1 flex-col items-center justify-center overflow-y-auto py-2 text-center">
        <div className="mb-2 flex flex-wrap items-center justify-center gap-2 text-xs text-[var(--muted)]">
          <span>Tayyor</span>
          <span aria-hidden="true">·</span>
          <span>Ekran agenti {screenAgentEnabled ? 'faol' : 'o‘chiq'}</span>
          <span aria-hidden="true">·</span>
          <span>{activeModel}</span>
        </div>

        <div className="scale-90 sm:scale-100">
          <JarvisOrb
            state="idle"
            size={124}
            label="Jonli ovozli suhbatni boshlash"
            onClick={onOpenVoiceCall}
          />
        </div>

        <h1 className="font-display mt-3 max-w-xl text-2xl font-bold tracking-tight text-[var(--text)] sm:mt-4 sm:text-4xl">
          Nimani bilmoqchisiz?
        </h1>
        <p className="mt-1.5 max-w-lg text-xs leading-relaxed text-[var(--muted)] sm:mt-2 sm:text-base">
          Qidiruv, kodlash, ekran yo‘riqnomasi, ulagichlar va jonli ovoz — barchasi bitta yagona tizimda.
        </p>

        <div className="mt-4 flex flex-wrap items-center justify-center gap-2">
          <button
            type="button"
            onClick={onOpenVoiceCall}
            className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl border border-[var(--border)] bg-[var(--surface)] px-3.5 py-2 text-xs font-semibold text-[var(--text)] transition-colors hover:border-[var(--accent)]"
          >
            <Radio className="h-4 w-4 text-[var(--amber)]" />
            <span>Jonli ovoz</span>
          </button>
          <button
            type="button"
            onClick={onOpenAgents}
            className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl border border-[var(--border)] bg-[var(--surface)] px-3.5 py-2 text-xs font-semibold text-[var(--text)] transition-colors hover:border-[var(--accent)]"
          >
            <Sparkles className="h-4 w-4 text-[var(--accent)]" />
            <span>Yagona Agentlar</span>
          </button>
          <button
            type="button"
            onClick={onOpenConnectors}
            className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl border border-[var(--border)] bg-[var(--surface)] px-3.5 py-2 text-xs font-semibold text-[var(--text)] transition-colors hover:border-[var(--accent)]"
          >
            <Code2 className="h-4 w-4 text-[var(--violet)]" />
            <span>Ulagichlar &amp; MCP</span>
          </button>
        </div>

        <div className="mt-5 grid w-full grid-cols-2 gap-2.5 text-left">
          {STARTER_CARDS.map((card) => {
            const Icon = card.icon;
            return (
              <button
                key={card.id}
                type="button"
                onClick={() => onSubmitPrompt(card.prompt, card.mode, focus, [])}
                className="group flex min-h-[56px] items-start gap-2.5 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-3 text-left transition-colors hover:border-[var(--accent)] sm:p-4"
              >
                <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-[var(--surface-low)] text-[var(--accent)] sm:h-10 sm:w-10">
                  <Icon className="h-4 w-4 sm:h-5 sm:w-5" />
                </div>
                <div className="min-w-0 flex-1">
                  <div className="truncate text-xs font-semibold text-[var(--text)] group-hover:text-[var(--accent)] sm:text-sm">
                    {card.title}
                  </div>
                  <div className="mt-0.5 hidden text-xs leading-relaxed text-[var(--muted)] sm:block">
                    {card.subtitle}
                  </div>
                </div>
              </button>
            );
          })}
        </div>
      </div>

      <form onSubmit={handleSubmit} className="mt-3 w-full shrink-0 sm:mt-5">
        {attachments.length > 0 && (
          <div className="mb-2 flex flex-wrap gap-2">
            {attachments.map((file, i) => (
              <button
                key={`${file}_${i}`}
                type="button"
                onClick={() => setAttachments((prev) => prev.filter((_, idx) => idx !== i))}
                className="inline-flex min-h-[34px] items-center gap-1.5 rounded-lg border border-[var(--border)] bg-[var(--surface)] px-2.5 py-1 text-xs text-[var(--text)]"
              >
                <span className="font-mono-code">{file}</span>
                <X className="h-3.5 w-3.5 text-[var(--muted)]" />
              </button>
            ))}
          </div>
        )}

        <div className="tri-border rounded-3xl p-3.5 shadow-lg">
          <label htmlFor="home-prompt-input" className="sr-only">
            Savol yoki vazifa yozing
          </label>
          <textarea
            id="home-prompt-input"
            rows={2}
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.shiftKey) {
                e.preventDefault();
                handleSubmit();
              }
            }}
            placeholder="Savol bering, fayl ulang yoki vazifa bering…"
            className="w-full resize-none bg-transparent text-sm text-[var(--text)] placeholder:text-[var(--muted)] focus:outline-none sm:text-base"
          />

          <div className="mt-2 flex flex-wrap items-center justify-between gap-2 pt-1">
            <div className="flex flex-wrap items-center gap-1.5">
              {(['QUICK', 'PRO', 'DEEP'] as SearchMode[]).map((m) => {
                const label = m === 'QUICK' ? 'Tezkor' : m === 'PRO' ? 'Pro' : 'Deep';
                const active = mode === m;
                return (
                  <button
                    key={m}
                    type="button"
                    onClick={() => setMode(m)}
                    aria-pressed={active}
                    className={`min-h-[36px] shrink-0 whitespace-nowrap rounded-xl px-3 py-1.5 text-xs font-semibold transition-colors ${
                      active
                        ? 'bg-[var(--accent-soft)] text-[var(--accent)]'
                        : 'text-[var(--muted)] hover:bg-[var(--surface-mid)] hover:text-[var(--text)]'
                    }`}
                  >
                    {label}
                  </button>
                );
              })}

              <select
                aria-label="Qidiruv fokusi"
                value={focus}
                onChange={(e) => setFocus(e.target.value as FocusArea)}
                className="min-h-[36px] rounded-xl border border-[var(--border-subtle)] bg-[var(--surface)] px-2.5 py-1 text-xs font-medium text-[var(--muted)] focus:border-[var(--accent)] focus:outline-none"
              >
                <option value="ALL">Barchasi</option>
                <option value="CODE">Kod</option>
                <option value="ACADEMIC">Ilmiy</option>
                <option value="FINANCE">Moliya</option>
                <option value="NEWS">Yangiliklar</option>
              </select>
            </div>

            <div className="flex items-center gap-1.5">
              <button
                type="button"
                onClick={handleAttachDemo}
                aria-label="Fayl biriktirish"
                className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--muted)] hover:bg-[var(--surface-mid)] hover:text-[var(--text)]"
              >
                <Paperclip className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={onOpenVoiceCall}
                aria-label="Ovozli kiritish"
                className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--muted)] hover:bg-[var(--surface-mid)] hover:text-[var(--text)]"
              >
                <Mic className="h-4 w-4" />
              </button>
              <button
                type="submit"
                aria-label="Yuborish"
                disabled={!query.trim() && attachments.length === 0}
                className="flex h-10 w-10 items-center justify-center rounded-xl bg-[var(--accent)] text-[var(--accent-fg)] transition-opacity disabled:opacity-40"
              >
                <ArrowUp className="h-4 w-4" />
              </button>
            </div>
          </div>
        </div>
      </form>
    </div>
  );
};
