import { useEffect, useState } from 'react';
import {
  Bell,
  Bookmark,
  Compass,
  FolderOpen,
  Layers,
  Link2,
  Menu,
  MessageSquarePlus,
  Radio,
  Settings,
  Sparkles,
  X,
} from 'lucide-react';
import {
  AppSettingsState,
  ConnectorTokensMap,
  Conversation,
  DEFAULT_MCP_SERVERS,
  DEFAULT_SETTINGS,
  DEFAULT_WEBHOOKS,
  DeviceFileItem,
  FocusArea,
  generateAssistantReply,
  INITIAL_CONVERSATIONS,
  INITIAL_DEVICE_FILES,
  INITIAL_REMINDERS,
  INITIAL_SPACES,
  loadStoredJson,
  ReminderItem,
  saveStoredJson,
  SearchMode,
  SpaceItem,
  STORAGE_KEYS,
} from './core/responses';
import { CONNECTOR_CATALOG, CustomWebhookConfig, McpServerConfig } from './core/connectors';
import { SkydiveMode } from './core/unifiedHub';
import { HomeView } from './views/HomeView';
import { ChatView } from './views/ChatView';
import { ConnectorsView } from './views/ConnectorsView';
import { AgentsView } from './views/AgentsView';
import { VoiceCallView } from './views/VoiceCallView';
import {
  DeviceFilesView,
  DiscoverView,
  LibraryView,
  RemindersView,
  SettingsView,
  SpacesView,
} from './views/SecondaryViews';

type RouteId =
  | 'home'
  | 'chat'
  | 'discover'
  | 'library'
  | 'spaces'
  | 'agents'
  | 'connectors'
  | 'device_files'
  | 'reminders'
  | 'voice_call'
  | 'settings';

export function App() {
  const [route, setRoute] = useState<RouteId>('home');
  const [drawerOpen, setDrawerOpen] = useState(false);

  const [settings, setSettings] = useState<AppSettingsState>(() =>
    loadStoredJson(STORAGE_KEYS.settings, DEFAULT_SETTINGS),
  );
  const [conversations, setConversations] = useState<Conversation[]>(() =>
    loadStoredJson(STORAGE_KEYS.conversations, INITIAL_CONVERSATIONS),
  );
  const [activeConvId, setActiveConvId] = useState<string>(
    () => INITIAL_CONVERSATIONS[0]?.id ?? '',
  );
  const [skydiveMode, setSkydiveMode] = useState<SkydiveMode>('OBSERVE_ONLY');
  const [takeoverActive, setTakeoverActive] = useState(false);

  const [enabledConnectors, setEnabledConnectors] = useState<Record<string, boolean>>(() => {
    const defaults = Object.fromEntries(
      CONNECTOR_CATALOG.map((c) => [c.id, Boolean(c.defaultEnabled)]),
    );
    return loadStoredJson(STORAGE_KEYS.connectorsEnabled, defaults);
  });
  const [mcpServers, setMcpServers] = useState<McpServerConfig[]>(() =>
    loadStoredJson(STORAGE_KEYS.mcpServers, DEFAULT_MCP_SERVERS),
  );
  const [webhooks, setWebhooks] = useState<CustomWebhookConfig[]>(() =>
    loadStoredJson(STORAGE_KEYS.webhooks, DEFAULT_WEBHOOKS),
  );
  const [connectorTokens, setConnectorTokens] = useState<ConnectorTokensMap>(() =>
    loadStoredJson(STORAGE_KEYS.connectorTokens, {}),
  );
  const [reminders, setReminders] = useState<ReminderItem[]>(() =>
    loadStoredJson(STORAGE_KEYS.reminders, INITIAL_REMINDERS),
  );
  const [deviceFiles, setDeviceFiles] = useState<DeviceFileItem[]>(() =>
    loadStoredJson(STORAGE_KEYS.deviceFiles, INITIAL_DEVICE_FILES),
  );
  const [spaces, setSpaces] = useState<SpaceItem[]>(() =>
    loadStoredJson(STORAGE_KEYS.spaces, INITIAL_SPACES),
  );

  useEffect(() => {
    const html = document.documentElement;
    if (settings.darkMode === 'DARK') html.classList.add('dark');
    else html.classList.remove('dark');
    if (settings.themeStyle === 'TEAL') html.classList.add('theme-teal');
    else html.classList.remove('theme-teal');
    saveStoredJson(STORAGE_KEYS.settings, settings);
  }, [settings]);

  useEffect(() => saveStoredJson(STORAGE_KEYS.conversations, conversations), [conversations]);
  useEffect(() => saveStoredJson(STORAGE_KEYS.connectorsEnabled, enabledConnectors), [enabledConnectors]);
  useEffect(() => saveStoredJson(STORAGE_KEYS.mcpServers, mcpServers), [mcpServers]);
  useEffect(() => saveStoredJson(STORAGE_KEYS.webhooks, webhooks), [webhooks]);
  useEffect(() => saveStoredJson(STORAGE_KEYS.connectorTokens, connectorTokens), [connectorTokens]);
  useEffect(() => saveStoredJson(STORAGE_KEYS.reminders, reminders), [reminders]);
  useEffect(() => saveStoredJson(STORAGE_KEYS.deviceFiles, deviceFiles), [deviceFiles]);
  useEffect(() => saveStoredJson(STORAGE_KEYS.spaces, spaces), [spaces]);

  const navigate = (next: RouteId) => {
    setRoute(next);
    setDrawerOpen(false);
  };

  const startConversationWithPrompt = (
    prompt: string,
    mode: SearchMode,
    _focus: FocusArea = 'ALL',
    attachments: string[] = [],
  ) => {
    const now = Date.now();
    const userMsg = {
      id: `u_${now}`,
      role: 'user' as const,
      content: prompt,
      createdAt: now,
      attachments,
    };
    const reply = generateAssistantReply({
      prompt,
      mode,
      skydiveMode,
      takeoverActive,
      activeModel: settings.activeModel,
    });
    const assistantMsg = {
      id: `a_${now + 1}`,
      role: 'assistant' as const,
      createdAt: now + 1,
      ...reply,
    };
    const newConv: Conversation = {
      id: `conv_${now}`,
      title: prompt.slice(0, 42) + (prompt.length > 42 ? '…' : ''),
      updatedAt: now,
      messages: [userMsg, assistantMsg],
    };
    setConversations((prev) => [newConv, ...prev]);
    setActiveConvId(newConv.id);
    navigate('chat');
  };

  const appendToActiveConversation = (prompt: string, mode: SearchMode) => {
    const now = Date.now();
    const reply = generateAssistantReply({
      prompt,
      mode,
      skydiveMode,
      takeoverActive,
      activeModel: settings.activeModel,
    });
    setConversations((prev) =>
      prev.map((c) => {
        if (c.id !== activeConvId) return c;
        return {
          ...c,
          updatedAt: now,
          messages: [
            ...c.messages,
            { id: `u_${now}`, role: 'user', content: prompt, createdAt: now },
            { id: `a_${now + 1}`, role: 'assistant', createdAt: now + 1, ...reply },
          ],
        };
      }),
    );
  };

  const activeConversation =
    conversations.find((c) => c.id === activeConvId) || conversations[0] || INITIAL_CONVERSATIONS[0];

  const connectedConnectorsCount =
    Object.values(enabledConnectors).filter(Boolean).length + mcpServers.length;

  const isTopTab =
    route === 'home' || route === 'discover' || route === 'library' || route === 'spaces';

  const SidebarContent = (
    <div className="flex h-full flex-col bg-[var(--bg)] px-3 py-4">
      <div className="flex items-center justify-between px-2 pb-3">
        <div className="flex items-center gap-2.5">
          <div className="flex h-8 w-8 items-center justify-center rounded-xl bg-[var(--accent-soft)] text-[var(--accent)]">
            <Sparkles className="h-4 w-4" />
          </div>
          <span className="font-display text-base font-bold text-[var(--text)]">UzAssistent</span>
        </div>
        <button
          type="button"
          onClick={() => setDrawerOpen(false)}
          aria-label="Menyuni yopish"
          className="flex h-9 w-9 items-center justify-center rounded-xl text-[var(--muted)] lg:hidden"
        >
          <X className="h-4 w-4" />
        </button>
      </div>

      <button
        type="button"
        onClick={() => navigate('home')}
        className="mb-4 flex min-h-[44px] w-full items-center justify-center gap-2 rounded-2xl bg-[var(--surface-high)] px-4 text-xs font-semibold text-[var(--text)] hover:bg-[var(--surface-mid)]"
      >
        <MessageSquarePlus className="h-4 w-4" />
        <span>Yangi suhbat</span>
      </button>

      <nav aria-label="Asosiy menyu" className="flex-1 space-y-1 overflow-y-auto">
        {(
          [
            ['agents', 'Yagona Agentlar', Sparkles],
            ['library', 'Suhbatlar', Bookmark],
            ['voice_call', 'Jonli Ovoz', Radio],
            ['spaces', 'Spaces', Layers],
            ['connectors', 'Ulagichlar & MCP', Link2],
            ['device_files', 'Qurilma fayllari', FolderOpen],
            ['reminders', 'Eslatmalar', Bell],
            ['settings', 'Sozlamalar', Settings],
          ] as const
        ).map(([id, label, Icon]) => {
          const active = route === id;
          return (
            <button
              key={id}
              type="button"
              onClick={() => navigate(id)}
              className={`flex min-h-[42px] w-full items-center gap-3 rounded-xl px-3 text-left text-xs font-semibold transition-colors ${
                active
                  ? 'bg-[var(--accent-soft)] text-[var(--accent)]'
                  : 'text-[var(--muted)] hover:bg-[var(--surface)] hover:text-[var(--text)]'
              }`}
            >
              <Icon className="h-4 w-4 shrink-0" />
              <span className="truncate">{label}</span>
            </button>
          );
        })}

        <div className="pt-4">
          <div className="px-3 pb-1.5 text-[11px] font-semibold text-[var(--muted)]">
            So‘nggi suhbatlar
          </div>
          <div className="space-y-1">
            {conversations.slice(0, 5).map((conv) => (
              <button
                key={conv.id}
                type="button"
                onClick={() => {
                  setActiveConvId(conv.id);
                  navigate('chat');
                }}
                className="flex min-h-[38px] w-full items-center rounded-xl px-3 text-left text-xs text-[var(--text)] hover:bg-[var(--surface)]"
              >
                <span className="truncate">{conv.title}</span>
              </button>
            ))}
          </div>
        </div>
      </nav>

      <div className="mt-3 border-t border-[var(--border-subtle)] pt-3">
        <button
          type="button"
          onClick={() => navigate('settings')}
          className="flex w-full items-center gap-2.5 rounded-xl px-2 py-2 text-left hover:bg-[var(--surface)]"
        >
          <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-[var(--violet)]/20 text-xs font-bold text-[var(--violet)]">
            KT
          </div>
          <div className="min-w-0 flex-1">
            <div className="truncate text-xs font-semibold text-[var(--text)]">{settings.userName}</div>
            <div className="truncate text-[11px] text-[var(--muted)]">{settings.activeModel}</div>
          </div>
        </button>
      </div>
    </div>
  );

  return (
    <div className="flex h-dvh w-full overflow-hidden bg-[var(--bg)] text-[var(--text)]">
      {/* Desktop persistent sidebar */}
      <aside className="hidden w-64 shrink-0 border-r border-[var(--border-subtle)] lg:block">
        {SidebarContent}
      </aside>

      {/* Mobile slide-over drawer */}
      {drawerOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div
            onClick={() => setDrawerOpen(false)}
            className="fixed inset-0 bg-black/60 backdrop-blur-xs"
            aria-hidden="true"
          />
          <aside className="relative z-10 w-72 max-w-[82vw] border-r border-[var(--border)] bg-[var(--bg)] shadow-2xl">
            {SidebarContent}
          </aside>
        </div>
      )}

      {/* Main app column */}
      <div className="flex min-w-0 flex-1 flex-col">
        {route === 'home' && (
          <header className="flex h-13 shrink-0 items-center justify-between border-b border-[var(--border-subtle)] bg-[var(--surface)] px-4 lg:hidden">
            <div className="flex items-center gap-2.5">
              <button
                type="button"
                onClick={() => setDrawerOpen(true)}
                aria-label="Menyuni ochish"
                className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--text)]"
              >
                <Menu className="h-5 w-5" />
              </button>
              <span className="font-display text-base font-bold text-[var(--text)]">UzAssistent</span>
            </div>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => navigate('connectors')}
                className="min-h-[38px] whitespace-nowrap rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 py-1.5 text-xs font-semibold text-[var(--accent)]"
              >
                Ulagichlar
              </button>
              <button
                type="button"
                onClick={() => navigate('settings')}
                aria-label="Sozlamalar"
                className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--muted)] hover:bg-[var(--surface-low)]"
              >
                <Settings className="h-5 w-5" />
              </button>
            </div>
          </header>
        )}

        <main className="flex-1 overflow-y-auto">
          {route === 'home' && (
            <HomeView
              activeModel={settings.activeModel}
              screenAgentEnabled={settings.screenAgentEnabled}
              onSubmitPrompt={startConversationWithPrompt}
              onOpenVoiceCall={() => navigate('voice_call')}
              onOpenAgents={() => navigate('agents')}
              onOpenConnectors={() => navigate('connectors')}
            />
          )}

          {route === 'chat' && (
            <ChatView
              conversation={activeConversation}
              skydiveMode={skydiveMode}
              takeoverActive={takeoverActive}
              onSelectSkydiveMode={(m) => {
                setSkydiveMode(m);
                setTakeoverActive(false);
              }}
              onPauseTakeover={() => setTakeoverActive(true)}
              onResumeTakeover={() => setTakeoverActive(false)}
              onSendMessage={appendToActiveConversation}
              onApplyDiff={(msgId) =>
                setConversations((prev) =>
                  prev.map((c) =>
                    c.id !== activeConversation.id
                      ? c
                      : {
                          ...c,
                          messages: c.messages.map((m) =>
                            m.id === msgId && m.diffPayload
                              ? { ...m, diffPayload: { ...m.diffPayload, status: 'applied' } }
                              : m,
                          ),
                        },
                  ),
                )
              }
              onRejectDiff={(msgId) =>
                setConversations((prev) =>
                  prev.map((c) =>
                    c.id !== activeConversation.id
                      ? c
                      : {
                          ...c,
                          messages: c.messages.map((m) =>
                            m.id === msgId && m.diffPayload
                              ? { ...m, diffPayload: { ...m.diffPayload, status: 'rejected' } }
                              : m,
                          ),
                        },
                  ),
                )
              }
              onDeleteMessage={(msgId) =>
                setConversations((prev) =>
                  prev.map((c) =>
                    c.id !== activeConversation.id
                      ? c
                      : { ...c, messages: c.messages.filter((m) => m.id !== msgId) },
                  ),
                )
              }
              onBack={() => navigate('home')}
              onOpenVoiceCall={() => navigate('voice_call')}
            />
          )}

          {route === 'agents' && (
            <AgentsView
              screenAgentEnabled={settings.screenAgentEnabled}
              connectedConnectorsCount={connectedConnectorsCount}
              deviceFilesCount={deviceFiles.length}
              skydiveMode={skydiveMode}
              takeoverActive={takeoverActive}
              onSelectSkydiveMode={(m) => {
                setSkydiveMode(m);
                setTakeoverActive(false);
              }}
              onPauseTakeover={() => setTakeoverActive(true)}
              onResumeTakeover={() => setTakeoverActive(false)}
              onOpenMenu={() => setDrawerOpen(true)}
              onOpenVoiceCall={() => navigate('voice_call')}
              onOpenConnectors={() => navigate('connectors')}
              onOpenDeviceFiles={() => navigate('device_files')}
              onOpenSettings={() => navigate('settings')}
            />
          )}

          {route === 'connectors' && (
            <ConnectorsView
              enabledMap={enabledConnectors}
              mcpServers={mcpServers}
              webhooks={webhooks}
              tokens={connectorTokens}
              onToggleConnector={(id, next) =>
                setEnabledConnectors((prev) => ({ ...prev, [id]: next }))
              }
              onAddMcpServer={(srv) => setMcpServers((prev) => [srv, ...prev])}
              onRemoveMcpServer={(id) =>
                setMcpServers((prev) => prev.filter((s) => s.id !== id))
              }
              onAddWebhook={(hk) => setWebhooks((prev) => [hk, ...prev])}
              onRemoveWebhook={(id) => setWebhooks((prev) => prev.filter((w) => w.id !== id))}
              onSaveTokens={setConnectorTokens}
              onBack={() => navigate('home')}
            />
          )}

          {route === 'voice_call' && (
            <VoiceCallView
              activeModel={settings.activeModel}
              skydiveMode={skydiveMode}
              onBack={() => navigate('home')}
              onOpenSettings={() => navigate('settings')}
            />
          )}

          {route === 'discover' && (
            <DiscoverView
              onOpenMenu={() => setDrawerOpen(true)}
              onRunWorkflow={(p, m) => startConversationWithPrompt(p, m)}
            />
          )}

          {route === 'spaces' && (
            <SpacesView
              spaces={spaces}
              onOpenMenu={() => setDrawerOpen(true)}
              onCreateSpace={(sp) => setSpaces((prev) => [sp, ...prev])}
              onDeleteSpace={(id) => setSpaces((prev) => prev.filter((s) => s.id !== id))}
              onOpenSpace={(sp) =>
                startConversationWithPrompt(`${sp.name} maydoni bo'yicha yordam ber`, 'PRO')
              }
            />
          )}

          {route === 'library' && (
            <LibraryView
              conversations={conversations}
              onOpenMenu={() => setDrawerOpen(true)}
              onOpenChat={(id) => {
                setActiveConvId(id);
                navigate('chat');
              }}
              onTogglePin={(id) =>
                setConversations((prev) =>
                  prev.map((c) => (c.id === id ? { ...c, pinned: !c.pinned } : c)),
                )
              }
              onDeleteChat={(id) =>
                setConversations((prev) => prev.filter((c) => c.id !== id))
              }
            />
          )}

          {route === 'reminders' && (
            <RemindersView
              reminders={reminders}
              onAddReminder={(r) => setReminders((prev) => [r, ...prev])}
              onDeleteReminder={(id) =>
                setReminders((prev) => prev.filter((r) => r.id !== id))
              }
              onBack={() => navigate('home')}
            />
          )}

          {route === 'device_files' && (
            <DeviceFilesView
              files={deviceFiles}
              onAnalyzeFile={(f) =>
                startConversationWithPrompt(
                  `${f.name} faylini tahlil qilib ber:\n\`\`\`\n${f.content}\n\`\`\``,
                  'PRO',
                )
              }
              onDeleteFile={(id) =>
                setDeviceFiles((prev) => prev.filter((f) => f.id !== id))
              }
              onBack={() => navigate('home')}
            />
          )}

          {route === 'settings' && (
            <SettingsView
              settings={settings}
              onUpdate={(patch) => setSettings((prev) => ({ ...prev, ...patch }))}
              onBack={() => navigate('home')}
            />
          )}
        </main>

        {isTopTab && (
          <nav
            aria-label="Pastki navigatsiya"
            className="grid h-14 shrink-0 grid-cols-4 border-t border-[var(--border-subtle)] bg-[var(--surface)] lg:hidden"
          >
            {(
              [
                ['home', 'Bosh', Sparkles],
                ['discover', 'Discover', Compass],
                ['library', 'Tarix', Bookmark],
                ['spaces', 'Spaces', Layers],
              ] as const
            ).map(([id, label, Icon]) => {
              const active = route === id;
              return (
                <button
                  key={id}
                  type="button"
                  onClick={() => navigate(id)}
                  className={`flex flex-col items-center justify-center gap-0.5 text-[11px] font-medium ${
                    active ? 'text-[var(--accent)]' : 'text-[var(--muted)]'
                  }`}
                >
                  <Icon className="h-4 w-4" />
                  <span>{label}</span>
                </button>
              );
            })}
          </nav>
        )}
      </div>
    </div>
  );
}

export default App;
