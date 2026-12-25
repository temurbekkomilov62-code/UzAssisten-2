import React, { useEffect, useState } from 'react';
import {
  AudioLines,
  Database,
  KeyRound,
  Layers,
  MessageSquare,
  Plug,
  Plus,
  Settings,
  Sparkles,
  X,
} from 'lucide-react';
import { RouteName, useApp } from '../context/AppContext';
import {
  getGoogleWorkspaceState,
  subscribeGoogleWorkspace,
} from '../services/googleWorkspace';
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
  const { route, navigate, t, currentUser, conversations, tokenUsage } = useApp();
  const [gwState, setGwState] = useState(getGoogleWorkspaceState);
  const showBottomBar = TOP_ROUTES.includes(route);

  useEffect(() => subscribeGoogleWorkspace(() => setGwState(getGoogleWorkspaceState())), []);

  const displayProfileName = gwState.displayName || currentUser.name;
  const displayAvatar = gwState.photoUrl || currentUser.avatarPath;

  const go = (target: RouteName) => {
    onCloseDrawer();
    navigate(target);
  };

  return (
    <div className="flex h-full w-full bg-[var(--bg)] text-[var(--text-primary)] overflow-hidden relative">
      {/* Backdrop for mobile/overlay drawer */}
      {drawerOpen && (
        <div
          className="fixed inset-0 z-40 bg-black/60 backdrop-blur-xs lg:hidden"
          onClick={onCloseDrawer}
        />
      )}

      {/* Navigation Drawer (persistent on lg for top-level routes or slide-over on click) */}
      <aside
        className={`fixed inset-y-0 left-0 z-50 w-[308px] max-w-[85vw] bg-[var(--bg)] border-r border-[var(--outline-variant)] flex flex-col px-3.5 py-3 transition-transform duration-200 ${
          drawerOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        {/* Brand header */}
        <div className="flex items-center justify-between px-1.5 py-1.5">
          <div className="flex items-center gap-2.5 min-w-0">
            <UzStarLogo size={42} />
            <div className="min-w-0">
              <div className="font-display font-bold text-lg leading-tight truncate">
                {t('app_name')}
              </div>
              <div className="text-[11px] text-[var(--text-secondary)] truncate">
                {t('drawer_brand_subtitle')}
              </div>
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

        <div className="mt-3">
          <button
            type="button"
            onClick={() => go('home')}
            className="w-full h-12 rounded-2xl uz-tri-border flex items-center justify-center gap-2 font-medium text-sm text-[var(--text-primary)] hover:brightness-110 transition cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            <span>{t('drawer_new_chat')}</span>
          </button>
        </div>

        <nav className="mt-3.5 space-y-1">
          <DrawerNavItem
            icon={<Sparkles className="w-5 h-5" />}
            label={t('drawer_room_agents')}
            selected={route === 'agents'}
            badge={t('model_active')}
            badgeColor="#2DD4BF"
            onClick={() => go('agents')}
          />
          <DrawerNavItem
            icon={<MessageSquare className="w-5 h-5" />}
            label={t('drawer_chats')}
            selected={route === 'library'}
            onClick={() => go('library')}
          />
          <DrawerNavItem
            icon={<AudioLines className="w-5 h-5" />}
            label={t('drawer_live_voice')}
            selected={route === 'voice_call'}
            badge={t('voice_live_badge')}
            badgeColor="#E09153"
            onClick={() => go('voice_call')}
          />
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
            label={t('drawer_api_settings')}
            selected={route === 'settings'}
            onClick={() => go('settings')}
          />
        </nav>

        <div className="my-2.5 border-t border-[var(--outline-variant)]" />

        {/* Recent chats */}
        <div className="flex items-center justify-between px-2 mb-1">
          <span className="text-xs font-medium text-[var(--text-secondary)]">
            {t('drawer_recent_chats')}
          </span>
          <button
            type="button"
            onClick={() => go('library')}
            className="text-xs font-medium text-[#38D3D8] hover:underline cursor-pointer"
          >
            {t('drawer_view_all')}
          </button>
        </div>

        <div className="flex-1 overflow-y-auto space-y-1 pr-0.5">
          {conversations.length === 0 ? (
            <p className="text-xs text-[var(--text-secondary)] px-2.5 py-2">
              {t('drawer_no_chats')}
            </p>
          ) : (
            conversations.slice(0, 12).map((conv) => (
              <button
                key={conv.id}
                type="button"
                onClick={() => {
                  onCloseDrawer();
                  navigate('chat', { id: conv.id });
                }}
                className="w-full flex items-center gap-2.5 px-2 py-2 rounded-xl hover:bg-[var(--surface-mid)] text-left transition cursor-pointer"
              >
                <div className="w-9 h-9 rounded-lg bg-[var(--obsidian-card)] border border-[var(--outline-variant)] flex items-center justify-center shrink-0">
                  <MessageSquare className="w-4 h-4 text-[#8B7CFF]" />
                </div>
                <div className="min-w-0 flex-1">
                  <div className="text-sm font-medium text-[var(--text-primary)] truncate">
                    {conv.title}
                  </div>
                  <div className="text-[11px] text-[var(--text-secondary)]">
                    {formatRelativeTime(conv.updatedAt, t)}
                  </div>
                </div>
              </button>
            ))
          )}
        </div>

        <div className="my-2 border-t border-[var(--outline-variant)]" />

        {/* Bottom User Profile Card */}
        <div className="rounded-2xl uz-soft-border p-2.5 flex items-center gap-2.5">
          <UserInitialsAvatar
            name={displayProfileName}
            avatarPath={displayAvatar}
            size={42}
            onClick={() => go(gwState.email ? 'connectors' : 'settings')}
          />
          <button
            type="button"
            onClick={() => go(gwState.hasToken ? 'settings' : 'connectors')}
            className="flex-1 min-w-0 text-left cursor-pointer"
          >
            <div className="text-sm font-semibold text-[var(--text-primary)] truncate">
              {displayProfileName}
            </div>
            <div className="mt-0.5 flex flex-wrap items-center gap-1">
              <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-[#8B7CFF]/15 border border-[#8B7CFF]/40 font-mono-code text-[10px] text-[var(--text-secondary)]">
                <Database className="w-2.5 h-2.5 text-[#8B7CFF]" />
                {t('token_pill_label', formatCompactTokens(tokenUsage.totalTokens))}
              </span>
              {gwState.hasToken ? (
                <span className="text-[10px] font-medium text-[#2DD4BF]">Google ✓</span>
              ) : gwState.email ? (
                <span className="text-[10px] font-medium text-[#E09153]">Qayta ulash</span>
              ) : null}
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

const DrawerNavItem: React.FC<{
  icon: React.ReactNode;
  label: string;
  selected: boolean;
  badge?: string;
  badgeColor?: string;
  onClick: () => void;
}> = ({ icon, label, selected, badge, badgeColor, onClick }) => (
  <button
    type="button"
    onClick={onClick}
    className={`w-full min-h-[44px] px-3 py-2 rounded-2xl flex items-center gap-3 text-left transition cursor-pointer ${
      selected
        ? 'uz-soft-border font-semibold text-[var(--text-primary)]'
        : 'text-[var(--text-secondary)] hover:bg-[var(--surface-mid)] hover:text-[var(--text-primary)]'
    }`}
  >
    <span className="shrink-0">{icon}</span>
    <span className="flex-1 text-sm truncate">{label}</span>
    {badge && (
      <span
        className="text-[10px] font-semibold px-2 py-0.5 rounded-full border shrink-0"
        style={{
          color: badgeColor,
          backgroundColor: `${badgeColor}24`,
          borderColor: `${badgeColor}66`,
        }}
      >
        {badge}
      </span>
    )}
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
