import React, { useState } from 'react';
import {
  Bot,
  Compass,
  FolderKanban,
  Home,
  Menu,
  MessageSquare,
  Mic,
  Plus,
  Settings,
  Smartphone,
  Sparkles,
  X,
} from 'lucide-react';
import { AppRoute } from './types/models';
import { AppProvider, useApp } from './services/AppContext';
import { formatTimeAgo } from './i18n/strings';
import { UserInitialsAvatar, UzStarLogo } from './components/UzBrandComponents';
import { HomeScreen } from './screens/HomeScreen';
import { ChatScreen } from './screens/ChatScreen';
import { VoiceCallScreen } from './screens/VoiceCallScreen';
import { DiscoverScreen } from './screens/DiscoverScreen';
import { LibraryScreen } from './screens/LibraryScreen';
import { SpacesScreen } from './screens/SpacesScreen';
import { AgentsScreen } from './screens/AgentsScreen';
import { ConnectedAppsScreen } from './screens/ConnectedAppsScreen';
import { SettingsScreen } from './screens/SettingsScreen';
import { AuthScreen } from './screens/AuthScreen';

const AppShell: React.FC = () => {
  const {
    state,
    strings,
    route,
    setRoute,
    activeConversationId,
    openConversation,
    startNewChat,
    toasts,
  } = useApp();

  const [drawerOpen, setDrawerOpen] = useState(false);

  if (route === 'AUTH') {
    return <AuthScreen />;
  }

  if (route === 'VOICE') {
    return (
      <>
        <VoiceCallScreen />
        <ToastHost toasts={toasts} />
      </>
    );
  }

  const navItems: Array<{
    route: AppRoute;
    label: string;
    icon: React.ReactNode;
    badge?: string;
  }> = [
    { route: 'AGENTS', label: strings.navHome, icon: <Bot className="w-4 h-4" /> },
    { route: 'LIBRARY', label: strings.navLibrary, icon: <MessageSquare className="w-4 h-4" /> },
    { route: 'VOICE', label: strings.navVoice, icon: <Mic className="w-4 h-4 text-[#2DD4BF]" />, badge: strings.liveBadge },
    { route: 'DISCOVER', label: strings.navDiscover, icon: <Compass className="w-4 h-4" /> },
    { route: 'SPACES', label: strings.navSpaces, icon: <FolderKanban className="w-4 h-4" /> },
    { route: 'CONNECTED_APPS', label: strings.navConnectedApps, icon: <Smartphone className="w-4 h-4" /> },
    { route: 'SETTINGS', label: strings.navSettings, icon: <Settings className="w-4 h-4" /> },
  ];

  const recentChats = [...state.conversations]
    .sort((a, b) => b.updatedAt - a.updatedAt)
    .slice(0, 10);

  const navigate = (r: AppRoute) => {
    setRoute(r);
    setDrawerOpen(false);
  };

  const sidebarContent = (
    <div className="h-full flex flex-col justify-between bg-[var(--bg-surface)] border-r border-[var(--outline-variant)] p-3.5 w-72">
      <div className="space-y-4 overflow-y-auto flex-1 pr-0.5">
        {/* Brand Header */}
        <div className="flex items-center justify-between px-1 pt-1">
          <button
            type="button"
            onClick={() => navigate('HOME')}
            className="flex items-center gap-2.5 text-left cursor-pointer"
          >
            <UzStarLogo size={36} />
            <div>
              <div className="font-display font-bold text-base leading-tight">{strings.appName}</div>
              <div className="text-[11px] text-[var(--text-secondary)]">{strings.appTagline}</div>
            </div>
          </button>
          <button
            type="button"
            onClick={() => setDrawerOpen(false)}
            className="lg:hidden p-1.5 rounded-lg hover:bg-[var(--bg-surface-mid)] cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* New Chat Gradient Button */}
        <button
          type="button"
          onClick={() => {
            startNewChat(null);
            setDrawerOpen(false);
          }}
          className="w-full flex items-center justify-center gap-2 py-2.5 px-4 rounded-xl bg-gradient-to-r from-[#8B7CFF]/15 via-[#38D3D8]/12 to-[#E09153]/15 border border-[#8B7CFF]/45 hover:border-[#8B7CFF] text-sm font-semibold text-[var(--text-primary)] transition-all cursor-pointer"
        >
          <Plus className="w-4 h-4 text-[#8B7CFF]" />
          <span>{strings.newChat}</span>
        </button>

        {/* Primary Nav */}
        <nav className="space-y-1">
          {navItems.map((item) => {
            const active = route === item.route;
            return (
              <button
                key={item.route}
                type="button"
                onClick={() => navigate(item.route)}
                className={`w-full flex items-center justify-between px-3 py-2 rounded-xl text-xs font-medium transition-colors cursor-pointer ${
                  active
                    ? 'bg-[#8B7CFF]/15 text-[var(--text-primary)] border border-[#8B7CFF]/35'
                    : 'text-[var(--text-secondary)] hover:bg-[var(--bg-surface-mid)] hover:text-[var(--text-primary)] border border-transparent'
                }`}
              >
                <span className="flex items-center gap-2.5">
                  {item.icon}
                  <span>{item.label}</span>
                </span>
                {item.badge && (
                  <span className="font-mono-code text-[10px] px-1.5 py-0.5 rounded-full bg-[#2DD4BF]/15 text-[#2DD4BF]">
                    {item.badge}
                  </span>
                )}
              </button>
            );
          })}
        </nav>

        {/* Recent Chats */}
        <div className="pt-2 border-t border-[var(--outline-variant)] space-y-1.5">
          <div className="px-2 text-[11px] font-mono-code uppercase tracking-wider text-[var(--text-tertiary)]">
            {strings.recentChats}
          </div>
          {recentChats.length === 0 ? (
            <div className="px-2 py-2 text-xs text-[var(--text-tertiary)]">{strings.noChatsYet}</div>
          ) : (
            <div className="space-y-1">
              {recentChats.map((c) => (
                <button
                  key={c.id}
                  type="button"
                  onClick={() => {
                    openConversation(c.id);
                    setDrawerOpen(false);
                  }}
                  className={`w-full text-left px-2.5 py-2 rounded-xl text-xs transition-colors cursor-pointer ${
                    activeConversationId === c.id && route === 'CHAT'
                      ? 'bg-[var(--bg-surface-mid)] text-[var(--text-primary)] font-medium'
                      : 'text-[var(--text-secondary)] hover:bg-[var(--bg-surface-low)] hover:text-[var(--text-primary)]'
                  }`}
                >
                  <div className="truncate">{c.title}</div>
                  <div className="text-[10px] font-mono-code text-[var(--text-tertiary)]">
                    {formatTimeAgo(c.updatedAt, state.settings.language)}
                  </div>
                </button>
              ))}
            </div>
          )}
        </div>
      </div>

      {/* Bottom Profile Card */}
      <button
        type="button"
        onClick={() => navigate('SETTINGS')}
        className="mt-3 pt-3 border-t border-[var(--outline-variant)] flex items-center justify-between gap-2.5 px-2 py-1.5 rounded-xl hover:bg-[var(--bg-surface-mid)] text-left cursor-pointer"
      >
        <div className="flex items-center gap-2.5 min-w-0">
          <UserInitialsAvatar
            name={state.activeUser?.displayName ?? 'U'}
            avatarDataUrl={state.activeUser?.avatarDataUrl}
            size={34}
          />
          <div className="min-w-0">
            <div className="text-xs font-semibold truncate">
              {state.activeUser?.displayName ?? 'UzAssistent'}
            </div>
            <div className="text-[10px] font-mono-code text-[#38D3D8] tabular-nums">
              {state.tokenUsage.totalTokens.toLocaleString()} tok
            </div>
          </div>
        </div>
        <Settings className="w-4 h-4 text-[var(--text-secondary)] shrink-0" />
      </button>
    </div>
  );

  const showMobileTabs = route === 'HOME' || route === 'LIBRARY' || route === 'DISCOVER' || route === 'SPACES';

  return (
    <div className="h-screen flex overflow-hidden bg-[var(--bg-primary)] text-[var(--text-primary)]">
      {/* Desktop Persistent Sidebar */}
      <aside className="no-print hidden lg:block h-full shrink-0">{sidebarContent}</aside>

      {/* Mobile Drawer Overlay */}
      {drawerOpen && (
        <div className="no-print fixed inset-0 z-40 lg:hidden flex">
          <div className="relative z-10 h-full">{sidebarContent}</div>
          <div
            className="flex-1 bg-black/60 backdrop-blur-xs"
            onClick={() => setDrawerOpen(false)}
          />
        </div>
      )}

      {/* Main Content Shell */}
      <div className="flex-1 flex flex-col min-w-0 h-full">
        {/* Top Bar on primary/non-chat views */}
        {route !== 'CHAT' && (
          <header className="no-print shrink-0 flex items-center justify-between px-4 py-2.5 border-b border-[var(--outline-variant)] bg-[var(--bg-surface)]/75 backdrop-blur-md">
            <div className="flex items-center gap-2.5">
              <button
                type="button"
                onClick={() => setDrawerOpen(true)}
                className="lg:hidden p-2 rounded-xl hover:bg-[var(--bg-surface-mid)] cursor-pointer"
              >
                <Menu className="w-5 h-5" />
              </button>
              <button
                type="button"
                onClick={() => setRoute('HOME')}
                className="flex items-center gap-2 lg:hidden cursor-pointer"
              >
                <UzStarLogo size={30} />
                <span className="font-display font-bold text-sm">{strings.appName}</span>
              </button>
            </div>

            <div className="flex items-center gap-2 ml-auto">
              <button
                type="button"
                onClick={() => setRoute('SETTINGS')}
                className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-xl bg-[var(--bg-surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code tabular-nums text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
              >
                <Sparkles className="w-3.5 h-3.5 text-[#8B7CFF]" />
                <span>{state.tokenUsage.totalTokens.toLocaleString()}</span>
              </button>

              <button
                type="button"
                onClick={() => setRoute('VOICE')}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[#38D3D8]/15 border border-[#38D3D8]/35 text-[#38D3D8] text-xs font-semibold hover:bg-[#38D3D8]/25 cursor-pointer"
              >
                <Mic className="w-3.5 h-3.5" />
                <span>{strings.liveBadge}</span>
              </button>
            </div>
          </header>
        )}

        {/* Screen Body */}
        <main className="flex-1 overflow-y-auto">
          {route === 'HOME' && <HomeScreen />}
          {route === 'CHAT' && <ChatScreen />}
          {route === 'DISCOVER' && <DiscoverScreen />}
          {route === 'LIBRARY' && <LibraryScreen />}
          {route === 'SPACES' && <SpacesScreen />}
          {route === 'AGENTS' && <AgentsScreen />}
          {route === 'CONNECTED_APPS' && <ConnectedAppsScreen />}
          {route === 'SETTINGS' && <SettingsScreen />}
        </main>

        {/* Mobile Bottom Tab Bar */}
        {showMobileTabs && (
          <nav className="no-print lg:hidden shrink-0 flex items-center justify-around border-t border-[var(--outline-variant)] bg-[var(--bg-surface)] py-2 px-2">
            {[
              { r: 'HOME' as AppRoute, label: strings.tabHome, icon: <Home className="w-4 h-4" /> },
              { r: 'LIBRARY' as AppRoute, label: strings.tabLibrary, icon: <MessageSquare className="w-4 h-4" /> },
              { r: 'DISCOVER' as AppRoute, label: strings.tabDiscover, icon: <Compass className="w-4 h-4" /> },
              { r: 'SPACES' as AppRoute, label: strings.tabSpaces, icon: <FolderKanban className="w-4 h-4" /> },
            ].map((tab) => {
              const active = route === tab.r;
              return (
                <button
                  key={tab.r}
                  type="button"
                  onClick={() => setRoute(tab.r)}
                  className={`flex flex-col items-center gap-0.5 px-3 py-1 rounded-xl text-[11px] font-medium cursor-pointer ${
                    active ? 'text-[#8B7CFF]' : 'text-[var(--text-secondary)]'
                  }`}
                >
                  {tab.icon}
                  <span>{tab.label}</span>
                </button>
              );
            })}
          </nav>
        )}
      </div>

      <ToastHost toasts={toasts} />
    </div>
  );
};

const ToastHost: React.FC<{ toasts: Array<{ id: string; message: string; tone?: 'info' | 'success' | 'error' }> }> = ({
  toasts,
}) => {
  if (toasts.length === 0) return null;
  return (
    <div className="no-print fixed top-4 right-4 z-50 flex flex-col gap-2 max-w-sm">
      {toasts.map((t) => (
        <div
          key={t.id}
          className={`px-4 py-2.5 rounded-xl border text-xs font-medium shadow-xl backdrop-blur-md ${
            t.tone === 'error'
              ? 'bg-[#281318]/95 border-[#7A2D36] text-[#FF7A85]'
              : t.tone === 'success'
                ? 'bg-[#121722]/95 border-[#2DD4BF]/50 text-[#2DD4BF]'
                : 'bg-[#121722]/95 border-[#8B7CFF]/45 text-[#F1F5FF]'
          }`}
        >
          {t.message}
        </div>
      ))}
    </div>
  );
};

export function App() {
  return (
    <AppProvider>
      <AppShell />
    </AppProvider>
  );
}

export default App;
