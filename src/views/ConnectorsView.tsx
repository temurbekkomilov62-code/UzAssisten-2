import React, { useState } from 'react';
import { ArrowLeft, Check, Plus, Search, Server, Trash2, Webhook, X } from 'lucide-react';
import {
  CONNECTOR_CATALOG,
  CONNECTOR_CATEGORIES,
  ConnectorCategory,
  CustomWebhookConfig,
  filterConnectors,
  McpServerConfig,
  validateMcpServerInput,
} from '../core/connectors';
import { ConnectorTokensMap } from '../core/responses';

interface ConnectorsViewProps {
  enabledMap: Record<string, boolean>;
  mcpServers: McpServerConfig[];
  webhooks: CustomWebhookConfig[];
  tokens: ConnectorTokensMap;
  onToggleConnector: (id: string, next: boolean) => void;
  onAddMcpServer: (server: McpServerConfig) => void;
  onRemoveMcpServer: (id: string) => void;
  onAddWebhook: (webhook: CustomWebhookConfig) => void;
  onRemoveWebhook: (id: string) => void;
  onSaveTokens: (tokens: ConnectorTokensMap) => void;
  onBack: () => void;
}

const TOKEN_FIELDS: Array<{ key: string; label: string; secret?: boolean }> = [
  { key: 'telegramBotToken', label: 'Telegram Bot Token', secret: true },
  { key: 'telegramDefaultChatId', label: 'Telegram Chat ID' },
  { key: 'githubToken', label: 'GitHub Personal Access Token', secret: true },
  { key: 'notionToken', label: 'Notion Integration Token', secret: true },
  { key: 'googleToken', label: 'Google Workspace OAuth Token', secret: true },
  { key: 'slackToken', label: 'Slack Bot OAuth Token', secret: true },
  { key: 'spotifyToken', label: 'Spotify OAuth Token', secret: true },
];

export const ConnectorsView: React.FC<ConnectorsViewProps> = ({
  enabledMap,
  mcpServers,
  webhooks,
  tokens,
  onToggleConnector,
  onAddMcpServer,
  onRemoveMcpServer,
  onAddWebhook,
  onRemoveWebhook,
  onSaveTokens,
  onBack,
}) => {
  const [tab, setTab] = useState<'catalog' | 'tokens'>('catalog');
  const [category, setCategory] = useState<ConnectorCategory>('ALL');
  const [query, setQuery] = useState('');
  const [showMcpModal, setShowMcpModal] = useState(false);

  const [mcpName, setMcpName] = useState('');
  const [mcpUrl, setMcpUrl] = useState('');
  const [mcpToken, setMcpToken] = useState('');
  const [mcpError, setMcpError] = useState<string | null>(null);

  const [draftTokens, setDraftTokens] = useState<ConnectorTokensMap>(tokens);
  const [savedToast, setSavedToast] = useState(false);

  const [hookName, setHookName] = useState('');
  const [hookUrl, setHookUrl] = useState('');
  const [hookDesc, setHookDesc] = useState('');
  const [hookError, setHookError] = useState<string | null>(null);

  const filtered = filterConnectors(category, query, CONNECTOR_CATALOG);
  const activeCount = CONNECTOR_CATALOG.filter((c) => enabledMap[c.id]).length + mcpServers.length;

  const handleAddMcp = (e: React.FormEvent) => {
    e.preventDefault();
    const res = validateMcpServerInput(mcpName, mcpUrl, mcpServers.length, mcpToken);
    if (!res.ok) {
      setMcpError(res.error);
      return;
    }
    onAddMcpServer(res.server);
    setMcpName('');
    setMcpUrl('');
    setMcpToken('');
    setMcpError(null);
    setShowMcpModal(false);
  };

  const handleAddWebhook = (e: React.FormEvent) => {
    e.preventDefault();
    if (!hookName.trim() || !/^https?:\/\//i.test(hookUrl.trim())) {
      setHookError('Nom va to‘g‘ri http(s):// manzilini kiriting.');
      return;
    }
    onAddWebhook({
      id: `hook_${Date.now()}`,
      name: hookName.trim(),
      url: hookUrl.trim(),
      method: 'POST',
      description: hookDesc.trim() || 'Tashqi avtomatlashtirish webhooki',
    });
    setHookName('');
    setHookUrl('');
    setHookDesc('');
    setHookError(null);
  };

  const handleSaveTokens = (e: React.FormEvent) => {
    e.preventDefault();
    onSaveTokens(draftTokens);
    setSavedToast(true);
    setTimeout(() => setSavedToast(false), 1800);
  };

  return (
    <div className="mx-auto w-full max-w-4xl px-4 py-4 sm:px-8 sm:py-6">
      <div className="flex items-center justify-between gap-3 border-b border-[var(--border-subtle)] pb-4">
        <div className="flex items-center gap-2.5">
          <button
            type="button"
            onClick={onBack}
            aria-label="Orqaga"
            className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--text)] hover:bg-[var(--surface-low)]"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>
          <div>
            <h1 className="font-display text-xl font-bold text-[var(--text)]">Ulagichlar (Connectors)</h1>
            <p className="text-xs text-[var(--muted)] tabular-nums">
              {activeCount} ta faol integratsiya · MCP va Webhook markazi
            </p>
          </div>
        </div>
      </div>

      <div className="mt-4 grid grid-cols-2 gap-2 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-1.5">
        <button
          type="button"
          onClick={() => setTab('catalog')}
          className={`min-h-[42px] rounded-xl px-3 py-2 text-xs font-semibold transition-colors ${
            tab === 'catalog'
              ? 'bg-[var(--accent-soft)] text-[var(--accent)]'
              : 'text-[var(--muted)] hover:text-[var(--text)]'
          }`}
        >
          Katalog &amp; MCP
        </button>
        <button
          type="button"
          onClick={() => setTab('tokens')}
          className={`min-h-[42px] rounded-xl px-3 py-2 text-xs font-semibold transition-colors ${
            tab === 'tokens'
              ? 'bg-[var(--accent-soft)] text-[var(--accent)]'
              : 'text-[var(--muted)] hover:text-[var(--text)]'
          }`}
        >
          Tokenlar &amp; Webhook
        </button>
      </div>

      {tab === 'catalog' ? (
        <div className="mt-4 space-y-4">
          <div className="flex flex-wrap items-center gap-2">
            <div className="relative min-w-[200px] flex-1">
              <Search className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-[var(--muted)]" />
              <input
                type="search"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Ulagich qidirish…"
                aria-label="Ulagich qidirish"
                className="min-h-[44px] w-full rounded-xl border border-[var(--border)] bg-[var(--surface)] pr-3 pl-10 text-sm text-[var(--text)] placeholder:text-[var(--muted)] focus:border-[var(--accent)] focus:outline-none"
              />
            </div>
            <button
              type="button"
              onClick={() => setShowMcpModal(true)}
              className="inline-flex min-h-[44px] shrink-0 items-center gap-1.5 whitespace-nowrap rounded-xl border border-[var(--accent)]/50 bg-[var(--accent-soft)] px-4 py-2 text-xs font-semibold text-[var(--accent)]"
            >
              <Plus className="h-4 w-4" />
              <span>MCP Qo‘shish</span>
            </button>
          </div>

          <div className="flex items-center gap-1.5 overflow-x-auto pb-1">
            {CONNECTOR_CATEGORIES.map((cat) => {
              const active = category === cat.id;
              return (
                <button
                  key={cat.id}
                  type="button"
                  onClick={() => setCategory(cat.id)}
                  className={`min-h-[38px] shrink-0 whitespace-nowrap rounded-xl border px-3 py-1.5 text-xs font-semibold transition-colors ${
                    active
                      ? 'border-[var(--accent)]/50 bg-[var(--accent-soft)] text-[var(--accent)]'
                      : 'border-[var(--border-subtle)] bg-[var(--surface)] text-[var(--muted)] hover:text-[var(--text)]'
                  }`}
                >
                  {cat.labelUz}
                </button>
              );
            })}
          </div>

          {(category === 'ALL' || category === 'MCP') && mcpServers.length > 0 && (
            <div className="space-y-2.5">
              <h2 className="text-xs font-semibold text-[var(--muted)]">Maxsus MCP serverlar</h2>
              {mcpServers.map((srv) => (
                <div
                  key={srv.id}
                  className="flex items-center justify-between gap-3 rounded-2xl border border-[var(--violet)]/40 bg-[var(--surface)] p-4"
                >
                  <div className="flex min-w-0 items-center gap-3">
                    <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-[var(--violet)]/15 text-[var(--violet)]">
                      <Server className="h-5 w-5" />
                    </div>
                    <div className="min-w-0">
                      <div className="truncate text-sm font-semibold text-[var(--text)]">{srv.name}</div>
                      <div className="font-mono-code truncate text-xs text-[var(--muted)]">{srv.endpointUrl}</div>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => onRemoveMcpServer(srv.id)}
                    aria-label={`${srv.name} serverini o'chirish`}
                    className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl text-[var(--danger)] hover:bg-[var(--danger)]/10"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              ))}
            </div>
          )}

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            {filtered.map((item) => {
              const enabled = Boolean(enabledMap[item.id]);
              return (
                <div
                  key={item.id}
                  className="flex flex-col justify-between gap-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4"
                >
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <h3 className="text-sm font-semibold text-[var(--text)]">{item.name}</h3>
                      <p className="mt-1 text-xs leading-relaxed text-[var(--muted)]">{item.subtitleUz}</p>
                    </div>
                    <button
                      type="button"
                      role="switch"
                      aria-checked={enabled}
                      aria-label={`${item.name} ulagichini ${enabled ? "o'chirish" : 'yoqish'}`}
                      onClick={() => onToggleConnector(item.id, !enabled)}
                      className={`relative inline-flex h-7 w-12 shrink-0 items-center rounded-full border transition-colors ${
                        enabled
                          ? 'border-[var(--accent)] bg-[var(--accent)]'
                          : 'border-[var(--border)] bg-[var(--surface-mid)]'
                      }`}
                    >
                      <span
                        className={`inline-block h-5 w-5 rounded-full bg-white shadow transition-transform ${
                          enabled ? 'translate-x-6' : 'translate-x-1'
                        }`}
                      />
                    </button>
                  </div>
                  <div className="flex flex-wrap items-center gap-2 text-xs text-[var(--muted)]">
                    <span>{item.authType}</span>
                    <span aria-hidden="true">·</span>
                    <span>{item.capabilities.join(' · ')}</span>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      ) : (
        <div className="mt-4 space-y-6">
          <form
            onSubmit={handleSaveTokens}
            className="space-y-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-5"
          >
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-bold text-[var(--text)]">API Tokenlar (Lokal xotirada)</h2>
              {savedToast && (
                <span className="inline-flex items-center gap-1 text-xs font-semibold text-[var(--success)]">
                  <Check className="h-3.5 w-3.5" /> Saqlandi
                </span>
              )}
            </div>
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              {TOKEN_FIELDS.map((field) => (
                <label key={field.key} className="block space-y-1">
                  <span className="text-xs font-medium text-[var(--muted)]">{field.label}</span>
                  <input
                    type={field.secret ? 'password' : 'text'}
                    value={draftTokens[field.key] || ''}
                    onChange={(e) => setDraftTokens((prev) => ({ ...prev, [field.key]: e.target.value }))}
                    placeholder="Kiritilmagan"
                    className="min-h-[42px] w-full rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)] placeholder:text-[var(--muted)] focus:border-[var(--accent)] focus:outline-none"
                  />
                </label>
              ))}
            </div>
            <button
              type="submit"
              className="min-h-[44px] rounded-xl bg-[var(--accent)] px-5 py-2.5 text-xs font-semibold text-[var(--accent-fg)]"
            >
              Tokenlarni saqlash
            </button>
          </form>

          <form
            onSubmit={handleAddWebhook}
            className="space-y-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-5"
          >
            <h2 className="text-sm font-bold text-[var(--text)]">Custom Webhook / REST Qo‘shish</h2>
            {hookError && <p className="text-xs text-[var(--danger)]">{hookError}</p>}
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <input
                type="text"
                value={hookName}
                onChange={(e) => setHookName(e.target.value)}
                placeholder="Nomi (masalan: CRM Buyurtma)"
                className="min-h-[42px] rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
              />
              <input
                type="url"
                value={hookUrl}
                onChange={(e) => setHookUrl(e.target.value)}
                placeholder="https://api.example.com/hook"
                className="min-h-[42px] rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
              />
            </div>
            <input
              type="text"
              value={hookDesc}
              onChange={(e) => setHookDesc(e.target.value)}
              placeholder="Qisqa vazifa tavsifi"
              className="min-h-[42px] w-full rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
            />
            <button
              type="submit"
              className="inline-flex min-h-[44px] items-center gap-1.5 rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-4 py-2 text-xs font-semibold text-[var(--text)] hover:border-[var(--accent)]"
            >
              <Webhook className="h-4 w-4 text-[var(--accent)]" />
              <span>Webhook qo‘shish</span>
            </button>

            {webhooks.length > 0 && (
              <div className="space-y-2 pt-2">
                {webhooks.map((hk) => (
                  <div
                    key={hk.id}
                    className="flex items-center justify-between gap-2 rounded-xl border border-[var(--border-subtle)] bg-[var(--surface-low)] px-3.5 py-2.5"
                  >
                    <div className="min-w-0">
                      <div className="text-xs font-semibold text-[var(--text)]">{hk.name}</div>
                      <div className="font-mono-code truncate text-xs text-[var(--muted)]">{hk.url}</div>
                    </div>
                    <button
                      type="button"
                      onClick={() => onRemoveWebhook(hk.id)}
                      aria-label={`${hk.name} webhookini o'chirish`}
                      className="flex h-9 w-9 items-center justify-center rounded-lg text-[var(--danger)]"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                ))}
              </div>
            )}
          </form>
        </div>
      )}

      {showMcpModal && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label="Yangi MCP server qo'shish"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/65 p-4 backdrop-blur-sm"
        >
          <form
            onSubmit={handleAddMcp}
            className="w-full max-w-md space-y-4 rounded-3xl border border-[var(--border)] bg-[var(--surface)] p-5 shadow-2xl"
          >
            <div className="flex items-center justify-between">
              <h3 className="font-display text-lg font-bold text-[var(--text)]">MCP Server Ulash</h3>
              <button
                type="button"
                onClick={() => {
                  setShowMcpModal(false);
                  setMcpError(null);
                }}
                aria-label="Yopish"
                className="flex h-9 w-9 items-center justify-center rounded-xl text-[var(--muted)]"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            {mcpError && <p className="text-xs font-medium text-[var(--danger)]">{mcpError}</p>}
            <label className="block space-y-1">
              <span className="text-xs font-medium text-[var(--muted)]">Server nomi</span>
              <input
                type="text"
                value={mcpName}
                onChange={(e) => setMcpName(e.target.value)}
                placeholder="Masalan: GitHub MCP"
                className="min-h-[44px] w-full rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
              />
            </label>
            <label className="block space-y-1">
              <span className="text-xs font-medium text-[var(--muted)]">Endpoint URL (https://)</span>
              <input
                type="url"
                value={mcpUrl}
                onChange={(e) => setMcpUrl(e.target.value)}
                placeholder="https://mcp.example.com/sse"
                className="min-h-[44px] w-full rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
              />
            </label>
            <label className="block space-y-1">
              <span className="text-xs font-medium text-[var(--muted)]">Bearer Token (ixtiyoriy)</span>
              <input
                type="password"
                value={mcpToken}
                onChange={(e) => setMcpToken(e.target.value)}
                placeholder="sk-..."
                className="min-h-[44px] w-full rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
              />
            </label>
            <div className="flex justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => {
                  setShowMcpModal(false);
                  setMcpError(null);
                }}
                className="min-h-[42px] rounded-xl border border-[var(--border)] px-4 py-2 text-xs font-semibold text-[var(--muted)]"
              >
                Bekor qilish
              </button>
              <button
                type="submit"
                className="min-h-[42px] rounded-xl bg-[var(--accent)] px-5 py-2 text-xs font-semibold text-[var(--accent-fg)]"
              >
                Ulash
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
