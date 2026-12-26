import React, { useState } from 'react';
import {
  ArrowLeft,
  Bell,
  Code2,
  FileText,
  FolderOpen,
  Menu,
  Pin,
  Plus,
  Search,
  Sparkles,
  Trash2,
} from 'lucide-react';
import {
  AppSettingsState,
  Conversation,
  DarkMode,
  DeviceFileItem,
  DISCOVER_TEMPLATES,
  ReminderItem,
  SearchMode,
  SpaceItem,
  ThemeStyle,
} from '../core/responses';

export const DiscoverView: React.FC<{
  onOpenMenu: () => void;
  onRunWorkflow: (prompt: string, mode: SearchMode) => void;
}> = ({ onOpenMenu, onRunWorkflow }) => {
  const [cat, setCat] = useState<'ALL' | 'AGENT' | 'CREATIVE' | 'CODE' | 'RESEARCH'>('ALL');
  const filtered = DISCOVER_TEMPLATES.filter((t) => cat === 'ALL' || t.category === cat);

  return (
    <div className="mx-auto w-full max-w-4xl px-4 py-4 sm:px-8 sm:py-6">
      <div className="flex items-center gap-2.5 border-b border-[var(--border-subtle)] pb-4">
        <button
          type="button"
          onClick={onOpenMenu}
          aria-label="Menyuni ochish"
          className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--text)] lg:hidden"
        >
          <Menu className="h-5 w-5" />
        </button>
        <div>
          <h1 className="font-display text-xl font-bold text-[var(--text)]">Discover</h1>
          <p className="text-xs text-[var(--muted)]">Tayyor AI ish jarayonlari va shablonlar</p>
        </div>
      </div>

      <div className="mt-4 flex items-center gap-1.5 overflow-x-auto pb-1">
        {(
          [
            ['ALL', 'Barchasi'],
            ['AGENT', 'Agent'],
            ['CODE', 'Kod'],
            ['CREATIVE', 'Ijod'],
            ['RESEARCH', 'Tadqiqot'],
          ] as const
        ).map(([id, label]) => (
          <button
            key={id}
            type="button"
            onClick={() => setCat(id)}
            className={`min-h-[38px] shrink-0 whitespace-nowrap rounded-xl border px-3 py-1.5 text-xs font-semibold ${
              cat === id
                ? 'border-[var(--accent)]/50 bg-[var(--accent-soft)] text-[var(--accent)]'
                : 'border-[var(--border-subtle)] bg-[var(--surface)] text-[var(--muted)]'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      <div className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-2">
        {filtered.map((tpl) => (
          <button
            key={tpl.id}
            type="button"
            onClick={() => onRunWorkflow(tpl.prompt, tpl.mode)}
            className="flex flex-col justify-between gap-2 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4 text-left transition-colors hover:border-[var(--accent)]"
          >
            <div className="flex items-center justify-between gap-2">
              <span className="text-sm font-bold text-[var(--text)]">{tpl.title}</span>
              <Sparkles className="h-4 w-4 shrink-0 text-[var(--accent)]" />
            </div>
            <p className="text-xs leading-relaxed text-[var(--muted)]">{tpl.desc}</p>
            <div className="pt-1 text-xs font-semibold text-[var(--accent)]">Ishga tushirish →</div>
          </button>
        ))}
      </div>
    </div>
  );
};

export const SpacesView: React.FC<{
  spaces: SpaceItem[];
  onOpenMenu: () => void;
  onCreateSpace: (space: SpaceItem) => void;
  onDeleteSpace: (id: string) => void;
  onOpenSpace: (space: SpaceItem) => void;
}> = ({ spaces, onOpenMenu, onCreateSpace, onDeleteSpace, onOpenSpace }) => {
  const [showAdd, setShowAdd] = useState(false);
  const [name, setName] = useState('');
  const [desc, setDesc] = useState('');
  const [prompt, setPrompt] = useState('');

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    onCreateSpace({
      id: `sp_${Date.now()}`,
      name: name.trim(),
      desc: desc.trim() || 'Maxsus ish maydoni',
      prompt: prompt.trim() || 'Aniq va foydali javob ber.',
      iconKey: 'code',
    });
    setName('');
    setDesc('');
    setPrompt('');
    setShowAdd(false);
  };

  return (
    <div className="mx-auto w-full max-w-4xl px-4 py-4 sm:px-8 sm:py-6">
      <div className="flex items-center justify-between gap-3 border-b border-[var(--border-subtle)] pb-4">
        <div className="flex items-center gap-2.5">
          <button
            type="button"
            onClick={onOpenMenu}
            aria-label="Menyuni ochish"
            className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--text)] lg:hidden"
          >
            <Menu className="h-5 w-5" />
          </button>
          <div>
            <h1 className="font-display text-xl font-bold text-[var(--text)]">Spaces</h1>
            <p className="text-xs text-[var(--muted)]">Har bir vazifa uchun maxsus AI mutaxassislar</p>
          </div>
        </div>
        <button
          type="button"
          onClick={() => setShowAdd((v) => !v)}
          className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl bg-[var(--accent)] px-3.5 py-2 text-xs font-semibold text-[var(--accent-fg)]"
        >
          <Plus className="h-4 w-4" />
          <span>Yangi Space</span>
        </button>
      </div>

      {showAdd && (
        <form
          onSubmit={handleCreate}
          className="mt-4 space-y-3 rounded-2xl border border-[var(--border)] bg-[var(--surface)] p-4"
        >
          <input
            type="text"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="Nomi (masalan: Backend Rust)"
            className="min-h-[42px] w-full rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
          />
          <input
            type="text"
            value={desc}
            onChange={(e) => setDesc(e.target.value)}
            placeholder="Qisqa tavsif"
            className="min-h-[42px] w-full rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
          />
          <textarea
            rows={2}
            value={prompt}
            onChange={(e) => setPrompt(e.target.value)}
            placeholder="AI ko'rsatmasi (System prompt)"
            className="w-full rounded-xl border border-[var(--border)] bg-[var(--surface-low)] p-3 text-sm text-[var(--text)]"
          />
          <button
            type="submit"
            className="min-h-[40px] rounded-xl bg-[var(--accent)] px-4 py-2 text-xs font-semibold text-[var(--accent-fg)]"
          >
            Saqlash
          </button>
        </form>
      )}

      <div className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-2">
        {spaces.map((sp) => (
          <div
            key={sp.id}
            className="flex flex-col justify-between gap-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4"
          >
            <div>
              <div className="flex items-start justify-between gap-2">
                <h3 className="text-sm font-bold text-[var(--text)]">{sp.name}</h3>
                <button
                  type="button"
                  onClick={() => onDeleteSpace(sp.id)}
                  aria-label={`${sp.name} maydonini o'chirish`}
                  className="text-[var(--muted)] hover:text-[var(--danger)]"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
              <p className="mt-1 text-xs leading-relaxed text-[var(--muted)]">{sp.desc}</p>
            </div>
            <button
              type="button"
              onClick={() => onOpenSpace(sp)}
              className="min-h-[40px] self-start rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3.5 py-1.5 text-xs font-semibold text-[var(--accent)] hover:border-[var(--accent)]"
            >
              Suhbatni boshlash
            </button>
          </div>
        ))}
      </div>
    </div>
  );
};

export const LibraryView: React.FC<{
  conversations: Conversation[];
  onOpenMenu: () => void;
  onOpenChat: (id: string) => void;
  onTogglePin: (id: string) => void;
  onDeleteChat: (id: string) => void;
}> = ({ conversations, onOpenMenu, onOpenChat, onTogglePin, onDeleteChat }) => {
  const [search, setSearch] = useState('');
  const filtered = conversations
    .filter((c) => c.title.toLowerCase().includes(search.trim().toLowerCase()))
    .sort((a, b) => Number(Boolean(b.pinned)) - Number(Boolean(a.pinned)) || b.updatedAt - a.updatedAt);

  return (
    <div className="mx-auto w-full max-w-4xl px-4 py-4 sm:px-8 sm:py-6">
      <div className="flex items-center gap-2.5 border-b border-[var(--border-subtle)] pb-4">
        <button
          type="button"
          onClick={onOpenMenu}
          aria-label="Menyuni ochish"
          className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--text)] lg:hidden"
        >
          <Menu className="h-5 w-5" />
        </button>
        <div>
          <h1 className="font-display text-xl font-bold text-[var(--text)]">Suhbatlar Tarixi</h1>
          <p className="text-xs text-[var(--muted)] tabular-nums">{conversations.length} ta saqlangan suhbat</p>
        </div>
      </div>

      <div className="relative mt-4">
        <Search className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-[var(--muted)]" />
        <input
          type="search"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          placeholder="Suhbatlardan qidirish…"
          aria-label="Suhbatlardan qidirish"
          className="min-h-[44px] w-full rounded-xl border border-[var(--border)] bg-[var(--surface)] pr-3 pl-10 text-sm text-[var(--text)]"
        />
      </div>

      <div className="mt-4 space-y-2.5">
        {filtered.length === 0 ? (
          <p className="py-8 text-center text-sm text-[var(--muted)]">Suhbat topilmadi.</p>
        ) : (
          filtered.map((conv) => (
            <div
              key={conv.id}
              className="flex items-center justify-between gap-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4"
            >
              <button
                type="button"
                onClick={() => onOpenChat(conv.id)}
                className="min-w-0 flex-1 text-left"
              >
                <div className="truncate text-sm font-semibold text-[var(--text)]">{conv.title}</div>
                <div className="mt-0.5 text-xs text-[var(--muted)] tabular-nums">
                  {conv.messages.length} xabar
                  {conv.pinned ? ' · Mahkamlangan' : ''}
                </div>
              </button>
              <div className="flex items-center gap-1">
                <button
                  type="button"
                  onClick={() => onTogglePin(conv.id)}
                  aria-label={`${conv.title} mahkamlash`}
                  className={`flex h-9 w-9 items-center justify-center rounded-xl ${
                    conv.pinned ? 'text-[var(--accent)]' : 'text-[var(--muted)]'
                  }`}
                >
                  <Pin className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  onClick={() => onDeleteChat(conv.id)}
                  aria-label={`${conv.title} o'chirish`}
                  className="flex h-9 w-9 items-center justify-center rounded-xl text-[var(--muted)] hover:text-[var(--danger)]"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            </div>
          ))
        )}
      </div>
    </div>
  );
};

export const RemindersView: React.FC<{
  reminders: ReminderItem[];
  onAddReminder: (item: ReminderItem) => void;
  onDeleteReminder: (id: string) => void;
  onBack: () => void;
}> = ({ reminders, onAddReminder, onDeleteReminder, onBack }) => {
  const [title, setTitle] = useState('');
  const [message, setMessage] = useState('');
  const [when, setWhen] = useState('Bugun · 20:00');

  const handleAdd = (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim()) return;
    onAddReminder({
      id: `rem_${Date.now()}`,
      title: title.trim(),
      message: message.trim() || title.trim(),
      triggerAt: when.trim() || 'Bugun',
    });
    setTitle('');
    setMessage('');
  };

  return (
    <div className="mx-auto w-full max-w-4xl px-4 py-4 sm:px-8 sm:py-6">
      <div className="flex items-center gap-2.5 border-b border-[var(--border-subtle)] pb-4">
        <button
          type="button"
          onClick={onBack}
          aria-label="Orqaga"
          className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--text)]"
        >
          <ArrowLeft className="h-5 w-5" />
        </button>
        <div>
          <h1 className="font-display text-xl font-bold text-[var(--text)]">Eslatmalar</h1>
          <p className="text-xs text-[var(--muted)]">Aqlli bildirishnoma va kunlik rejalar</p>
        </div>
      </div>

      <form
        onSubmit={handleAdd}
        className="mt-4 space-y-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4"
      >
        <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
          <input
            type="text"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            placeholder="Eslatma sarlavhasi"
            className="min-h-[42px] rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
          />
          <input
            type="text"
            value={when}
            onChange={(e) => setWhen(e.target.value)}
            placeholder="Vaqt (masalan: Ertaga · 09:00)"
            className="min-h-[42px] rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
          />
        </div>
        <div className="flex gap-2">
          <input
            type="text"
            value={message}
            onChange={(e) => setMessage(e.target.value)}
            placeholder="Qo'shimcha izoh (ixtiyoriy)"
            className="min-h-[42px] flex-1 rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
          />
          <button
            type="submit"
            className="inline-flex min-h-[42px] items-center gap-1.5 rounded-xl bg-[var(--accent)] px-4 py-2 text-xs font-semibold text-[var(--accent-fg)]"
          >
            <Plus className="h-4 w-4" />
            <span>Qo‘shish</span>
          </button>
        </div>
      </form>

      <div className="mt-4 space-y-2.5">
        {reminders.length === 0 ? (
          <p className="py-6 text-center text-sm text-[var(--muted)]">Hali eslatmalar yo‘q.</p>
        ) : (
          reminders.map((rem) => (
            <div
              key={rem.id}
              className="flex items-center justify-between gap-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4"
            >
              <div className="flex min-w-0 items-center gap-3">
                <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-[var(--accent-soft)] text-[var(--accent)]">
                  <Bell className="h-4 w-4" />
                </div>
                <div className="min-w-0">
                  <div className="truncate text-sm font-semibold text-[var(--text)]">{rem.title}</div>
                  {rem.message && rem.message !== rem.title && (
                    <div className="truncate text-xs text-[var(--muted)]">{rem.message}</div>
                  )}
                  <div className="font-mono-code mt-0.5 text-[11px] text-[var(--accent)]">{rem.triggerAt}</div>
                </div>
              </div>
              <button
                type="button"
                onClick={() => onDeleteReminder(rem.id)}
                aria-label={`${rem.title} o'chirish`}
                className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl text-[var(--danger)]"
              >
                <Trash2 className="h-4 w-4" />
              </button>
            </div>
          ))
        )}
      </div>
    </div>
  );
};

export const DeviceFilesView: React.FC<{
  files: DeviceFileItem[];
  onAnalyzeFile: (file: DeviceFileItem) => void;
  onDeleteFile: (id: string) => void;
  onBack: () => void;
}> = ({ files, onAnalyzeFile, onDeleteFile, onBack }) => {
  const [selected, setSelected] = useState<DeviceFileItem | null>(null);

  return (
    <div className="mx-auto w-full max-w-4xl px-4 py-4 sm:px-8 sm:py-6">
      <div className="flex items-center gap-2.5 border-b border-[var(--border-subtle)] pb-4">
        <button
          type="button"
          onClick={onBack}
          aria-label="Orqaga"
          className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--text)]"
        >
          <ArrowLeft className="h-5 w-5" />
        </button>
        <div>
          <h1 className="font-display text-xl font-bold text-[var(--text)]">Qurilma Fayllari</h1>
          <p className="text-xs text-[var(--muted)] tabular-nums">{files.length} ta ish maydoni fayli</p>
        </div>
      </div>

      <div className="mt-4 space-y-2.5">
        {files.map((file) => {
          const Icon = file.kind === 'code' ? Code2 : file.kind === 'doc' ? FileText : FolderOpen;
          return (
            <div
              key={file.id}
              className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4"
            >
              <button
                type="button"
                onClick={() => setSelected(selected?.id === file.id ? null : file)}
                className="flex min-w-0 flex-1 items-center gap-3 text-left"
              >
                <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-[var(--surface-low)] text-[var(--accent)]">
                  <Icon className="h-4 w-4" />
                </div>
                <div className="min-w-0">
                  <div className="font-mono-code truncate text-sm font-semibold text-[var(--text)]">
                    {file.name}
                  </div>
                  <div className="text-xs text-[var(--muted)]">
                    {file.sizeLabel} · {file.updatedAt}
                  </div>
                </div>
              </button>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => onAnalyzeFile(file)}
                  className="min-h-[38px] rounded-xl bg-[var(--accent-soft)] px-3 py-1.5 text-xs font-semibold text-[var(--accent)]"
                >
                  AI bilan tahlil
                </button>
                <button
                  type="button"
                  onClick={() => onDeleteFile(file.id)}
                  aria-label={`${file.name} o'chirish`}
                  className="flex h-9 w-9 items-center justify-center rounded-xl text-[var(--muted)] hover:text-[var(--danger)]"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            </div>
          );
        })}
      </div>

      {selected && (
        <div className="mt-4 rounded-2xl border border-[var(--border)] bg-[var(--surface)] p-4">
          <div className="mb-2 flex items-center justify-between">
            <span className="font-mono-code text-xs font-semibold text-[var(--accent)]">{selected.name}</span>
            <button type="button" onClick={() => setSelected(null)} className="text-xs text-[var(--muted)]">
              Yopish
            </button>
          </div>
          <pre className="overflow-x-auto rounded-xl bg-[var(--code-bg)] p-3 font-mono-code text-xs text-slate-200">
            <code>{selected.content}</code>
          </pre>
        </div>
      )}
    </div>
  );
};

export const SettingsView: React.FC<{
  settings: AppSettingsState;
  onUpdate: (patch: Partial<AppSettingsState>) => void;
  onBack: () => void;
}> = ({ settings, onUpdate, onBack }) => {
  const [memoryInput, setMemoryInput] = useState('');

  const addMemory = (e: React.FormEvent) => {
    e.preventDefault();
    const clean = memoryInput.trim();
    if (!clean) return;
    onUpdate({ memories: [clean, ...settings.memories] });
    setMemoryInput('');
  };

  return (
    <div className="mx-auto w-full max-w-4xl px-4 py-4 sm:px-8 sm:py-6">
      <div className="flex items-center gap-2.5 border-b border-[var(--border-subtle)] pb-4">
        <button
          type="button"
          onClick={onBack}
          aria-label="Orqaga"
          className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--text)]"
        >
          <ArrowLeft className="h-5 w-5" />
        </button>
        <div>
          <h1 className="font-display text-xl font-bold text-[var(--text)]">Sozlamalar</h1>
          <p className="text-xs text-[var(--muted)]">Mavzu, AI model, xavfsizlik va xotira</p>
        </div>
      </div>

      <div className="mt-4 space-y-4">
        <div className="space-y-4 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-5">
          <h2 className="text-sm font-bold text-[var(--text)]">Ko‘rinish va Mavzu</h2>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <div className="mb-2 text-xs font-medium text-[var(--muted)]">Rejim</div>
              <div className="flex gap-2">
                {(['DARK', 'LIGHT'] as DarkMode[]).map((dm) => (
                  <button
                    key={dm}
                    type="button"
                    onClick={() => onUpdate({ darkMode: dm })}
                    className={`min-h-[40px] flex-1 rounded-xl border px-3 text-xs font-semibold ${
                      settings.darkMode === dm
                        ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--accent)]'
                        : 'border-[var(--border)] text-[var(--muted)]'
                    }`}
                  >
                    {dm === 'DARK' ? 'Qorong‘i' : 'Yorug‘'}
                  </button>
                ))}
              </div>
            </div>

            <div>
              <div className="mb-2 text-xs font-medium text-[var(--muted)]">Rang uslubi</div>
              <div className="flex gap-2">
                {(['MONO', 'TEAL'] as ThemeStyle[]).map((st) => (
                  <button
                    key={st}
                    type="button"
                    onClick={() => onUpdate({ themeStyle: st })}
                    className={`min-h-[40px] flex-1 rounded-xl border px-3 text-xs font-semibold ${
                      settings.themeStyle === st
                        ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--accent)]'
                        : 'border-[var(--border)] text-[var(--muted)]'
                    }`}
                  >
                    {st === 'MONO' ? 'Monoxrom Obsidian' : 'Teal'}
                  </button>
                ))}
              </div>
            </div>
          </div>
        </div>

        <div className="space-y-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-5">
          <h2 className="text-sm font-bold text-[var(--text)]">AI Model va Agent Sozlamalari</h2>
          <label className="block space-y-1">
            <span className="text-xs font-medium text-[var(--muted)]">Faol AI Model</span>
            <select
              value={settings.activeModel}
              onChange={(e) => onUpdate({ activeModel: e.target.value })}
              className="min-h-[44px] w-full rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
            >
              <option value="Gemini 2.5 Pro · Yagona Hub">Gemini 2.5 Pro · Yagona Hub</option>
              <option value="Claude Sonnet · FreeBuff Kod">Claude Sonnet · FreeBuff Kod</option>
              <option value="OpenRouter Free · Tezkor">OpenRouter Free · Tezkor</option>
              <option value="Groq Llama 3.3 · Ultra Tez">Groq Llama 3.3 · Ultra Tez</option>
            </select>
          </label>

          <label className="flex cursor-pointer items-center justify-between gap-3 py-1.5">
            <span className="text-xs font-medium text-[var(--text)]">
              Jamoa rejimi (OpenJarvis + Ultron + Skydive + FreeBuff)
            </span>
            <input
              type="checkbox"
              checked={settings.multiAgent}
              onChange={(e) => onUpdate({ multiAgent: e.target.checked })}
              className="h-4 w-4 accent-[var(--accent)]"
            />
          </label>

          <label className="flex cursor-pointer items-center justify-between gap-3 py-1.5">
            <span className="text-xs font-medium text-[var(--text)]">
              Ultron Ekran Agenti va OTP himoyasi
            </span>
            <input
              type="checkbox"
              checked={settings.screenAgentEnabled}
              onChange={(e) => onUpdate({ screenAgentEnabled: e.target.checked })}
              className="h-4 w-4 accent-[var(--accent)]"
            />
          </label>
        </div>

        <div className="space-y-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-5">
          <h2 className="text-sm font-bold text-[var(--text)]">AI Xotirasi</h2>
          <form onSubmit={addMemory} className="flex gap-2">
            <input
              type="text"
              value={memoryInput}
              onChange={(e) => setMemoryInput(e.target.value)}
              placeholder="Yangi fakt qo‘shish…"
              className="min-h-[42px] flex-1 rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
            />
            <button
              type="submit"
              className="min-h-[42px] rounded-xl bg-[var(--accent)] px-4 py-2 text-xs font-semibold text-[var(--accent-fg)]"
            >
              Qo‘shish
            </button>
          </form>
          <div className="space-y-2">
            {settings.memories.map((mem, idx) => (
              <div
                key={`${idx}_${mem}`}
                className="flex items-center justify-between gap-2 rounded-xl border border-[var(--border-subtle)] bg-[var(--surface-low)] px-3 py-2 text-xs text-[var(--text)]"
              >
                <span>{mem}</span>
                <button
                  type="button"
                  onClick={() =>
                    onUpdate({ memories: settings.memories.filter((_, i) => i !== idx) })
                  }
                  aria-label="Faktni o'chirish"
                  className="text-[var(--muted)] hover:text-[var(--danger)]"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
};
