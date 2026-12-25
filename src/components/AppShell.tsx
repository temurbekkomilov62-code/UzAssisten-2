import React, { useEffect, useMemo, useState } from 'react';
import {
  AudioLines,
  Database,
  Edit3,
  KeyRound,
  Layers,
  MessageSquare,
  MoreHorizontal,
  Pin,
  PinOff,
  Plug,
  Plus,
  Search,
  Settings,
  Sparkles,
  Trash2,
  X,
} from 'lucide-react';
import { RouteName, useApp } from '../context/AppContext';
import {
  getGoogleWorkspaceState,
  subscribeGoogleWorkspace,
} from '../services/googleWorkspace';
import { StorageService } from '../services/storage';
import type { Conversation } from '../types/models';
import { formatCompactTokens, UserInitialsAvatar, UzStarLogo } from './BrandWidgets';

interface AppShellProps {
  drawerOpen: boolean;
  onCloseDrawer: () => void;
  children: React.ReactNode;
}

const TOP_ROUTES: RouteName[] = ['home', 'library', 'agents'];

function formatRelativeTime(ts: number, t: (k: string, ...a: Array<string | number>) => string): string {
  const diff = Math.max(0, Date.now() - ts);
  const mins = Math.floor(diff / 60_000);
  const hours = Math.floor(diff / 3_600_000);
  const days = Math.floor(diff / 86_400_000);
  if (mins < 1) return t('time_just_now');
  if (mins < 60) return t('time_minutes_ago', mins);
  if (hours < 24) return t('time_hours_ago', hours);
  if (days < 2) return t('time_yesterday');
  if (days < 7) return t('time_days_ago', days);
  return new Date(ts).toLocaleDateString(undefined, { day: '2-digit', month: '2-digit' });
}

export const AppShell: React.FC<AppShellProps> = ({
  drawerOpen,
  onCloseDrawer,
  children,
}) => {
  const { route, navigate, t, currentUser, conversations, tokenUsage, refreshStore } = useApp();
  const [gwState, setGwState] = useState(getGoogleWorkspaceState);
  const [searchQuery, setSearchQuery] = useState('');
  const [menuFor, setMenuFor] = useState<number | null>(null);
  const [renaming, setRenaming] = useState<Conversation | null>(null);
  const [renameText, setRenameText] = useState('');
  const [deleting, setDeleting] = useState<Conversation | null>(null);
  const showBottomBar = TOP_ROUTES.includes(route);

  useEffect(() => subscribeGoogleWorkspace(() => setGwState(getGoogleWorkspaceState())), []);

  const displayProfileName = gwState.displayName || currentUser.name;
  const displayAvatar = gwState.photoUrl || currentUser.avatarPath;

  const filteredChats = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    const sorted = [...conversations].sort(
      (a, b) => Number(Boolean(b.pinned)) - Number(Boolean(a.pinned)) || b.updatedAt - a.updatedAt,
    );
    const list = q ? sorted.filter((c) => c.title.toLowerCase().includes(q)) : sorted;
    return list.slice(0, 30);
  }, [conversations, searchQuery]);

  const go = (target: RouteName) => {
    onCloseDrawer();
    navigate(target);
  };

  const closeChatMenu = () => setMenuFor(null);

  return (
    <div className="flex h-full w-full bg-[var(--bg)] text-[var(--text-primary)] overflow-hidden relative">
      {/* Backdrop for mobile/overlay drawer */}
      {drawerOpen && (
        <div
          className="fixed inset-0 z-40 bg-black/50 lg:hidden"
          onClick={onCloseDrawer}
        />
      )}

      {/* Navigation Drawer */}
      <aside
        className={`fixed inset-y-0 left-0 z-50 w-[320px] max-w-[86vw] bg-[var(--bg)] border-r border-[var(--outline-variant)] flex flex-col px-3 py-2.5 transition-transform duration-200 ${
          drawerOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        {/* Brand header: logo + name only */}
        <div className="flex items-center justify-between px-1.5 py-1.5">
          <div className="flex items-center gap-2.5 min-w-0">
            <UzStarLogo size={34} />
            <div className="font-display font-bold text-base leading-tight truncate">
              {t('app_name')}
            </div>
          </div>
          <button
            type="button"
            onClick={onCloseDrawer}
            className="p-2 rounded-xl hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] cursor-pointer"
            aria-label="Close menu"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* New chat: single rounded button */}
        <div className="mt-2.5">
          <button
            type="button"
            onClick={() => go('home')}
            className="w-full h-12 rounded-2xl bg-[var(--surface-mid)] hover:brightness-110 flex items-center justify-center gap-2 font-medium text-sm text-[var(--text-primary)] transition cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            <span>{t('drawer_new_chat')}</span>
          </button>
        </div>

        <nav className="mt-2.5">
          <DrawerGroupLabel label={t('drawer_group_main')} />
          <DrawerNavItem
            icon={<Sparkles className="w-5 h-5" />}
            label={t('drawer_room_agents')}
            selected={route === 'agents'}
            onClick={() => go('agents')}
          />
          <DrawerNavItem
            icon={<MessageSquare className="w-5 h-5" />}
            label={t('drawer_chats')}
            selected={route === 'library'}
            onClick={() => go('library')}
          />

          <DrawerGroupLabel label={t('drawer_group_voice')} />
          <DrawerNavItem
            icon={<AudioLines className="w-5 h-5" />}
            label={t('drawer_live_voice')}
            selected={route === 'voice_call'}
            onClick={() => go('voice_call')}
          />

          <DrawerGroupLabel label={t('drawer_group_other')} />
          <DrawerNavItem
            icon={<Layers className="w-5 h-5" />}
            label={t('nav_spaces')}
            selected={route === 'spaces'}
            onClick={() => go('spaces')}
          />
          <DrawerNavItem
            icon={<Plug className="w-5 h-5" />}
            label="Connectors"
            selected={route === 'connectors'}
            onClick={() => go('connectors')}
          />
          <DrawerNavItem
            icon={<KeyRound className="w-5 h-5" />}
            label={t('drawer_settings')}
            selected={route === 'settings'}
            onClick={() => go('settings')}
          />
        </nav>

        <div className="my-2.5 border-t border-[var(--outline-variant)]" />

        {/* Recent chats header */}
        <div className="flex items-center justify-between px-2 mb-1.5">
          <span className="text-xs font-medium text-[var(--text-secondary)]">
            {t('drawer_recent_chats')}
          </span>
          <button
            type="button"
            onClick={() => go('library')}
            className="text-xs font-medium text-[var(--accent)] hover:underline cursor-pointer"
          >
            {t('drawer_view_all')}
          </button>
        </div>

        {/* Chat search */}
        <div className="relative mb-1.5">
          <Search className="w-4 h-4 text-[var(--text-secondary)] absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder={t('drawer_search_hint')}
            className="w-full h-10 pl-9 pr-8 rounded-xl bg-[var(--surface)] border border-[var(--outline-variant)] focus:border-[var(--accent)] text-sm focus:outline-none"
          />
          {searchQuery && (
            <button
              type="button"
              onClick={() => setSearchQuery('')}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 text-[var(--text-secondary)] cursor-pointer"
              aria-label={t('cancel')}
            >
              <X className="w-4 h-4" />
            </button>
          )}
        </div>

        {/* Chat list */}
        <div className="flex-1 overflow-y-auto space-y-0.5 pr-0.5">
          {filteredChats.length === 0 ? (
            <p className="text-xs text-[var(--text-secondary)] px-2.5 py-2">
              {searchQuery.trim() ? t('drawer_no_search_results') : t('drawer_no_chats')}
            </p>
          ) : (
            filteredChats.map((conv) => (
              <div
                key={conv.id}
                className="relative flex items-center rounded-xl hover:bg-[var(--surface-mid)] transition"
                onMouseLeave={() => {
                  if (menuFor === conv.id) closeChatMenu();
                }}
              >
                <button
                  type="button"
                  onClick={() => {
                    onCloseDrawer();
                    navigate('chat', { id: conv.id });
                  }}
                  className="flex-1 min-w-0 text-left px-2.5 py-2 cursor-pointer"
                >
                  <div className="text-sm font-medium text-[var(--text-primary)] truncate">
                    {conv.title}
                  </div>
                  <div className="text-[11px] text-[var(--text-secondary)]">
                    {formatRelativeTime(conv.updatedAt, t)}
                  </div>
                </button>
                <button
                  type="button"
                  onClick={(e) => {
                    e.stopPropagation();
                    setMenuFor(menuFor === conv.id ? null : conv.id);
                  }}
                  className="p-1.5 mr-1 rounded-lg text-[var(--text-secondary)] hover:bg-[var(--surface-high,var(--surface-mid))] cursor-pointer"
                  aria-label={t('drawer_chat_actions')}
                >
                  <MoreHorizontal className="w-4 h-4" />
                </button>
                {menuFor === conv.id && (
                  <div className="absolute right-1 top-full -mt-1 z-20 w-48 rounded-xl bg-[var(--surface)] border border-[var(--outline-variant)] shadow-lg p-1">
                    <button
                      type="button"
                      onClick={() => {
                        closeChatMenu();
                        StorageService.updateConversation(conv.id, { pinned: !conv.pinned });
                        refreshStore();
                      }}
                      className="w-full flex items-center gap-2 px-2.5 py-2 rounded-lg text-sm text-left text-[var(--text-primary)] hover:bg-[var(--surface-mid)] cursor-pointer"
                    >
                      {conv.pinned ? (
                        <PinOff className="w-4 h-4 text-[var(--text-secondary)]" />
                      ) : (
                        <Pin className="w-4 h-4 text-[var(--text-secondary)]" />
                      )}
                      <span>{conv.pinned ? t('unpin') : t('pin')}</span>
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        closeChatMenu();
                        setRenameText(conv.title);
                        setRenaming(conv);
                      }}
                      className="w-full flex items-center gap-2 px-2.5 py-2 rounded-lg text-sm text-left text-[var(--text-primary)] hover:bg-[var(--surface-mid)] cursor-pointer"
                    >
                      <Edit3 className="w-4 h-4 text-[var(--text-secondary)]" />
                      <span>{t('rename')}</span>
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        closeChatMenu();
                        setDeleting(conv);
                      }}
                      className="w-full flex items-center gap-2 px-2.5 py-2 rounded-lg text-sm text-left text-[var(--danger,#EF4444)] hover:bg-[var(--surface-mid)] cursor-pointer"
                    >
                      <Trash2 className="w-4 h-4" />
                      <span>{t('delete')}</span>
                    </button>
                  </div>
                )}
              </div>
            ))
          )}
          <div className="pt-2 pb-1">
            <DrawerGroupLabel label={t('drawer_quick_prompts')} />
            {[
              t('quick_prompt_news'),
              t('quick_prompt_translate'),
              t('quick_prompt_image'),
              t('quick_prompt_file'),
            ].map((prompt) => (
              <button
                key={prompt}
                type="button"
                onClick={() => {
                  onCloseDrawer();
                  navigate('chat', { query: prompt });
                }}
                className="w-full text-left px-3 py-2 rounded-xl text-xs text-[var(--text-secondary)] hover:bg-[var(--surface-mid)] hover:text-[var(--text-primary)] transition cursor-pointer truncate"
              >
                {prompt}
              </button>
            ))}
          </div>
        </div>

        <div className="my-2 border-t border-[var(--outline-variant)]" />

        {/* Compact profile card */}
        <div className="rounded-2xl border border-[var(--outline-variant)] bg-[var(--surface)] p-2 flex items-center gap-2.5">
          <UserInitialsAvatar
            name={displayProfileName}
            avatarPath={displayAvatar}
            size={38}
            onClick={() => go(gwState.email ? 'connectors' : 'settings')}
          />
          <button
            type="button"
            onClick={() => go('settings')}
            className="flex-1 min-w-0 text-left cursor-pointer"
          >
            <div className="text-sm font-semibold text-[var(--text-primary)] truncate">
              {displayProfileName}
            </div>
            <div className="mt-0.5 flex items-center gap-1.5 min-w-0">
              <span className="inline-flex items-center gap-1 font-mono-code text-[11px] text-[var(--text-secondary)] shrink-0">
                <Database className="w-3 h-3" />
                {t('token_pill_label', formatCompactTokens(tokenUsage.totalTokens))}
              </span>
              {gwState.email && (
                <span className="text-[11px] text-[var(--text-secondary)] truncate">
                  {gwState.email}
                </span>
              )}
            </div>
          </button>
          <button
            type="button"
            onClick={() => go('settings')}
            className="p-2 rounded-xl hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] cursor-pointer"
            aria-label={t('settings')}
          >
            <Settings className="w-4 h-4" />
          </button>
        </div>
      </aside>

      {/* Rename modal */}
      {renaming && (
        <div
          className="fixed inset-0 z-[60] bg-black/60 flex items-center justify-center p-4"
          onClick={() => setRenaming(null)}
        >
          <div
            className="w-full max-w-sm rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-5 space-y-3"
            onClick={(e) => e.stopPropagation()}
          >
            <h3 className="font-display font-semibold text-base">{t('rename')}</h3>
            <input
              type="text"
              value={renameText}
              onChange={(e) => setRenameText(e.target.value)}
              autoFocus
              className="w-full h-11 px-3.5 rounded-xl bg-[var(--surface)] border border-[var(--outline-variant)] text-sm focus:outline-none"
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
                  refreshStore();
                  setRenaming(null);
                }}
                className="px-4 py-2 rounded-full uz-primary-cta text-sm font-semibold cursor-pointer disabled:opacity-50"
              >
                {t('save')}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Delete confirm modal */}
      {deleting && (
        <div
          className="fixed inset-0 z-[60] bg-black/60 flex items-center justify-center p-4"
          onClick={() => setDeleting(null)}
        >
          <div
            className="w-full max-w-sm rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-5 space-y-3"
            onClick={(e) => e.stopPropagation()}
          >
            <h3 className="font-display font-semibold text-base">{t('drawer_delete_chat_title')}</h3>
            <p className="text-sm text-[var(--text-secondary)]">{t('drawer_delete_chat_message')}</p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setDeleting(null)}
                className="px-4 py-2 rounded-full text-sm cursor-pointer"
              >
                {t('cancel')}
              </button>
              <button
                type="button"
                onClick={() => {
                  StorageService.deleteConversation(deleting.id);
                  refreshStore();
                  setDeleting(null);
                }}
                className="px-4 py-2 rounded-full text-sm font-semibold text-white bg-red-500 hover:bg-red-600 cursor-pointer"
              >
                {t('delete')}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Main Content */}
      <div className="flex-1 flex flex-col min-w-0 h-full">
        <main className="flex-1 min-h-0 overflow-hidden flex flex-col">{children}</main>

        {/* Bottom Tab Bar (clean 2-tab layout: Xona & Suhbatlar) */}
        {showBottomBar && (
          <div className="w-full bg-[var(--surface)] border-t border-[var(--outline-variant)] rounded-t-3xl px-3 py-1.5 shrink-0">
            <div className="max-w-md mx-auto grid grid-cols-2 gap-2">
              <BottomTabButton
                icon={<Sparkles className="w-5 h-5" />}
                label={t('tab_room')}
                selected={route === 'home'}
                onClick={() => navigate('home')}
              />
              <BottomTabButton
                icon={<MessageSquare className="w-5 h-5" />}
                label={t('tab_chats')}
                selected={route === 'library'}
                onClick={() => navigate('library')}
              />
            </div>
          </div>
        )}
      </div>
    </div>
  );
};

const DrawerGroupLabel: React.FC<{ label: string }> = ({ label }) => (
  <div className="px-3 pt-2.5 pb-1 text-[11px] font-medium uppercase tracking-wider text-[var(--text-secondary)]">
    {label}
  </div>
);

const DrawerNavItem: React.FC<{
  icon: React.ReactNode;
  label: string;
  selected: boolean;
  onClick: () => void;
}> = ({ icon, label, selected, onClick }) => (
  <button
    type="button"
    onClick={onClick}
    className={`w-full min-h-[44px] px-3 py-2 rounded-xl flex items-center gap-3 text-left transition cursor-pointer ${
      selected
        ? 'bg-[var(--surface-mid)] font-semibold text-[var(--text-primary)]'
        : 'text-[var(--text-secondary)] hover:bg-[var(--surface-mid)] hover:text-[var(--text-primary)]'
    }`}
  >
    <span className="shrink-0">{icon}</span>
    <span className="flex-1 text-sm truncate">{label}</span>
  </button>
);

const BottomTabButton: React.FC<{
  icon: React.ReactNode;
  label: string;
  selected: boolean;
  onClick: () => void;
}> = ({ icon, label, selected, onClick }) => (
  <button
    type="button"
    onClick={onClick}
    className="flex flex-col items-center justify-center py-1 rounded-2xl hover:bg-[var(--surface-mid)]/50 transition cursor-pointer"
  >
    <div
      className={`w-12 h-7 rounded-full flex items-center justify-center transition ${
        selected ? 'bg-[#8B7CFF]/20 text-[var(--text-primary)]' : 'text-[var(--text-secondary)]'
      }`}
    >
      {icon}
    </div>
    <span
      className={`text-[11px] mt-0.5 ${
        selected ? 'text-[var(--text-primary)] font-semibold' : 'text-[var(--text-secondary)]'
      }`}
    >
      {label}
    </span>
  </button>
);
