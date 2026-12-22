import React, { useMemo, useState } from 'react';
import {
  Check,
  MessageSquare,
  Pencil,
  Pin,
  PinOff,
  Search,
  Trash2,
  X,
} from 'lucide-react';
import { useApp } from '../services/AppContext';
import { formatTimeAgo } from '../i18n/strings';
import { ObsidianCard } from '../components/UzBrandComponents';

export const LibraryScreen: React.FC = () => {
  const {
    state,
    strings,
    openConversation,
    togglePinConversation,
    renameConversation,
    deleteConversation,
  } = useApp();

  const [query, setQuery] = useState('');
  const [renamingId, setRenamingId] = useState<string | null>(null);
  const [renameVal, setRenameVal] = useState('');

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    const list = [...state.conversations].sort((a, b) => b.updatedAt - a.updatedAt);
    if (!q) return list;
    return list.filter((c) => c.title.toLowerCase().includes(q));
  }, [state.conversations, query]);

  const pinned = filtered.filter((c) => c.pinned);
  const recent = filtered.filter((c) => !c.pinned);

  const renderCard = (conv: (typeof filtered)[number]) => {
    const isRenaming = renamingId === conv.id;
    const msgCount = (state.messages[conv.id] ?? []).length;

    return (
      <ObsidianCard key={conv.id} className="p-3.5 flex items-center justify-between gap-3">
        {isRenaming ? (
          <div className="flex-1 flex items-center gap-2">
            <input
              value={renameVal}
              onChange={(e) => setRenameVal(e.target.value)}
              className="flex-1 rounded-xl bg-[var(--bg-surface)] border border-[#8B7CFF] px-3 py-1.5 text-sm focus:outline-none"
              autoFocus
            />
            <button
              type="button"
              onClick={() => {
                if (renameVal.trim()) renameConversation(conv.id, renameVal.trim());
                setRenamingId(null);
              }}
              className="p-2 rounded-lg bg-[#8B7CFF] text-white cursor-pointer"
            >
              <Check className="w-4 h-4" />
            </button>
            <button
              type="button"
              onClick={() => setRenamingId(null)}
              className="p-2 rounded-lg bg-[var(--bg-surface-mid)] cursor-pointer"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        ) : (
          <>
            <button
              type="button"
              onClick={() => openConversation(conv.id)}
              className="flex-1 min-w-0 flex items-center gap-3 text-left cursor-pointer"
            >
              <div className="p-2.5 rounded-xl bg-[var(--bg-surface-mid)] border border-[var(--outline-variant)] shrink-0">
                <MessageSquare className="w-4 h-4 text-[#8B7CFF]" />
              </div>
              <div className="min-w-0">
                <div className="font-medium text-sm text-[var(--text-primary)] truncate">
                  {conv.title}
                </div>
                <div className="text-[11px] font-mono-code text-[var(--text-secondary)]">
                  {formatTimeAgo(conv.updatedAt, state.settings.language)} • {msgCount} xabar • {conv.mode}
                </div>
              </div>
            </button>

            <div className="flex items-center gap-1 shrink-0">
              <button
                type="button"
                onClick={() => togglePinConversation(conv.id)}
                className="p-2 rounded-lg hover:bg-[var(--bg-surface-mid)] text-[var(--text-secondary)] hover:text-[#E09153] cursor-pointer"
                title={conv.pinned ? strings.unpin : strings.pin}
              >
                {conv.pinned ? <PinOff className="w-4 h-4 text-[#E09153]" /> : <Pin className="w-4 h-4" />}
              </button>
              <button
                type="button"
                onClick={() => {
                  setRenamingId(conv.id);
                  setRenameVal(conv.title);
                }}
                className="p-2 rounded-lg hover:bg-[var(--bg-surface-mid)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
                title={strings.rename}
              >
                <Pencil className="w-4 h-4" />
              </button>
              <button
                type="button"
                onClick={() => deleteConversation(conv.id)}
                className="p-2 rounded-lg hover:bg-[var(--bg-surface-mid)] text-[var(--text-secondary)] hover:text-[#FF5A67] cursor-pointer"
                title={strings.delete}
              >
                <Trash2 className="w-4 h-4" />
              </button>
            </div>
          </>
        )}
      </ObsidianCard>
    );
  };

  return (
    <div className="max-w-4xl mx-auto px-4 py-6 space-y-5">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <h1 className="font-display text-2xl font-bold">{strings.navLibrary}</h1>
        <div className="relative w-full sm:w-72">
          <Search className="w-4 h-4 text-[var(--text-secondary)] absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder={strings.searchPlaceholder}
            className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] pl-9 pr-3 py-2 text-sm focus:outline-none focus:border-[#8B7CFF]"
          />
        </div>
      </div>

      {filtered.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-[var(--outline)] p-10 text-center text-sm text-[var(--text-secondary)]">
          {strings.emptyLibrary}
        </div>
      ) : (
        <div className="space-y-6">
          {pinned.length > 0 && (
            <div className="space-y-2.5">
              <div className="text-xs font-mono-code uppercase tracking-wider text-[#E09153]">
                {strings.pinnedSection}
              </div>
              <div className="space-y-2">{pinned.map(renderCard)}</div>
            </div>
          )}

          {recent.length > 0 && (
            <div className="space-y-2.5">
              <div className="text-xs font-mono-code uppercase tracking-wider text-[var(--text-secondary)]">
                {strings.recentSection}
              </div>
              <div className="space-y-2">{recent.map(renderCard)}</div>
            </div>
          )}
        </div>
      )}
    </div>
  );
};
