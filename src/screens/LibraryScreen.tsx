import React, { useState } from 'react';
import {
  Bookmark,
  Edit3,
  Menu,
  MessageSquare,
  Pin,
  PinOff,
  Search,
  Trash2,
  X,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { StorageService } from '../services/storage';
import type { Conversation } from '../types/models';

export const LibraryScreen: React.FC<{ onOpenMenu: () => void }> = ({ onOpenMenu }) => {
  const { t, navigate, conversations } = useApp();
  const [search, setSearch] = useState('');
  const [renaming, setRenaming] = useState<Conversation | null>(null);
  const [renameText, setRenameText] = useState('');

  const filtered = conversations.filter((c) =>
    c.title.toLowerCase().includes(search.trim().toLowerCase()),
  );
  const pinned = filtered.filter((c) => c.pinned);
  const recent = filtered.filter((c) => !c.pinned);

  return (
    <div className="flex flex-col h-full w-full bg-[var(--bg)]">
      <div className="max-w-2xl w-full mx-auto flex flex-col h-full px-4">
        {/* Header */}
        <div className="flex items-center gap-2 pt-3 pb-2 shrink-0">
          <button
            type="button"
            onClick={onOpenMenu}
            className="p-2 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer"
          >
            <Menu className="w-5 h-5" />
          </button>
          <h1 className="font-display font-semibold text-2xl">{t('nav_library')}</h1>
        </div>

        {/* Search Input */}
        <div className="relative mb-3 shrink-0">
          <Search className="w-4 h-4 text-[var(--text-secondary)] absolute left-3.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder={t('search_conversations')}
            className="w-full h-11 pl-10 pr-9 rounded-2xl bg-[var(--surface)] border border-[var(--outline-variant)] focus:border-[var(--accent)] text-sm focus:outline-none"
          />
          {search && (
            <button
              type="button"
              onClick={() => setSearch('')}
              className="absolute right-3 top-1/2 -translate-y-1/2 text-[var(--text-secondary)] cursor-pointer"
            >
              <X className="w-4 h-4" />
            </button>
          )}
        </div>

        {/* List */}
        <div className="flex-1 overflow-y-auto space-y-4 pb-6">
          {filtered.length === 0 ? (
            <div className="py-20 text-center space-y-2 text-[var(--text-secondary)]">
              <Bookmark className="w-9 h-9 mx-auto opacity-50" />
              <p className="text-sm">{t('no_conversations')}</p>
            </div>
          ) : (
            <>
              {pinned.length > 0 && (
                <section className="space-y-2">
                  <h2 className="text-xs font-semibold uppercase tracking-wider text-[var(--text-secondary)] px-1">
                    {t('pinned')}
                  </h2>
                  {pinned.map((c) => (
                    <ConversationCard
                      key={c.id}
                      conv={c}
                      onOpen={() => navigate('chat', { id: c.id })}
                      onTogglePin={() => StorageService.updateConversation(c.id, { pinned: !c.pinned })}
                      onRename={() => {
                        setRenaming(c);
                        setRenameText(c.title);
                      }}
                      onDelete={() => StorageService.deleteConversation(c.id)}
                    />
                  ))}
                </section>
              )}

              {recent.length > 0 && (
                <section className="space-y-2">
                  <h2 className="text-xs font-semibold uppercase tracking-wider text-[var(--text-secondary)] px-1">
                    {t('recent')}
                  </h2>
                  {recent.map((c) => (
                    <ConversationCard
                      key={c.id}
                      conv={c}
                      onOpen={() => navigate('chat', { id: c.id })}
                      onTogglePin={() => StorageService.updateConversation(c.id, { pinned: !c.pinned })}
                      onRename={() => {
                        setRenaming(c);
                        setRenameText(c.title);
                      }}
                      onDelete={() => StorageService.deleteConversation(c.id)}
                    />
                  ))}
                </section>
              )}
            </>
          )}
        </div>
      </div>

      {/* Rename Modal */}
      {renaming && (
        <div
          className="fixed inset-0 z-50 bg-black/60 flex items-center justify-center p-4"
          onClick={() => setRenaming(null)}
        >
          <div
            className="w-full max-w-sm rounded-3xl bg-[var(--surface)] border border-[var(--outline)] p-5 space-y-3"
            onClick={(e) => e.stopPropagation()}
          >
            <h3 className="font-display font-semibold text-base">{t('rename')}</h3>
            <input
              type="text"
              value={renameText}
              onChange={(e) => setRenameText(e.target.value)}
              className="w-full h-11 px-3.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] text-sm focus:outline-none"
            />
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setRenaming(null)}
                className="px-4 py-2 rounded-full text-sm cursor-pointer"
              >
                {t('cancel')}
              </button>
              <button
                type="button"
                disabled={!renameText.trim()}
                onClick={() => {
                  StorageService.updateConversation(renaming.id, { title: renameText.trim() });
                  setRenaming(null);
                }}
                className="px-4 py-2 rounded-full uz-primary-cta text-sm font-semibold cursor-pointer"
              >
                {t('save')}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

const ConversationCard: React.FC<{
  conv: Conversation;
  onOpen: () => void;
  onTogglePin: () => void;
  onRename: () => void;
  onDelete: () => void;
}> = ({ conv, onOpen, onTogglePin, onRename, onDelete }) => (
  <div className="rounded-2xl bg-[var(--surface)] border border-[var(--outline-variant)] hover:border-[var(--outline)] p-3 flex items-center gap-3 transition">
    <button
      type="button"
      onClick={onOpen}
      className="flex-1 min-w-0 flex items-center gap-3 text-left cursor-pointer"
    >
      <div className="w-10 h-10 rounded-xl bg-[var(--surface-low)] flex items-center justify-center shrink-0">
        <MessageSquare className="w-4 h-4 text-[#8B7CFF]" />
      </div>
      <div className="min-w-0">
        <div className="font-medium text-sm text-[var(--text-primary)] truncate">{conv.title}</div>
        <div className="text-[11px] text-[var(--text-secondary)]">
          {new Date(conv.updatedAt).toLocaleString()}
        </div>
      </div>
    </button>

    <div className="flex items-center gap-1 shrink-0">
      <button
        type="button"
        onClick={onTogglePin}
        className="p-2 rounded-xl hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] cursor-pointer"
      >
        {conv.pinned ? <PinOff className="w-4 h-4 text-[#E09153]" /> : <Pin className="w-4 h-4" />}
      </button>
      <button
        type="button"
        onClick={onRename}
        className="p-2 rounded-xl hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] cursor-pointer"
      >
        <Edit3 className="w-4 h-4" />
      </button>
      <button
        type="button"
        onClick={onDelete}
        className="p-2 rounded-xl hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] hover:text-[#FF5A67] cursor-pointer"
      >
        <Trash2 className="w-4 h-4" />
      </button>
    </div>
  </div>
);
