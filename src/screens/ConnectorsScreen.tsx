import React, { useEffect, useState } from 'react';
import {
  ArrowLeft,
  Calendar,
  Check,
  Cloud,
  Copy,
  Cpu,
  ExternalLink,
  FileSpreadsheet,
  FileText,
  FolderOpen,
  GitBranch,
  Globe,
  HardDrive,
  Instagram,
  Link2,
  LogOut,
  Mail,
  MessageSquare,
  Music,
  Plug,
  Plus,
  RefreshCw,
  Send,
  Settings,
  ShieldAlert,
  Sparkles,
  Trash2,
  Webhook,
  X,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { ApiConfigPolicy } from '../domain/apiConfigPolicy';
import {
  disconnectOAuthProvider,
  fetchGitHubRepos,
  fetchInstagramProfile,
  fetchSpotifyPlayer,
  fetchTelegramUpdates,
  getBackendBaseUrl,
  getCachedOAuthStatus,
  listSlackChannels,
  refreshOAuthStatus,
  restoreWorkspaceFromDrive,
  runCustomWebhookConnector,
  searchNotionPages,
  sendSlackMessage,
  sendTelegramMessage,
  startOAuthPopup,
  subscribeConnectorsStatus,
  syncWorkspaceToDrive,
  type InstagramProfileData,
  type OAuthStatusResponse,
  type TelegramUpdateItem,
} from '../services/connectorsService';
import { DeviceWorkspaceService } from '../services/deviceWorkspace';
import {
  connectWithManualGoogleToken,
  createCalendarEvent,
  createDriveFile,
  createGoogleDoc,
  getGoogleWorkspaceState,
  isEmbeddedGoogleWebView,
  listCalendarEvents,
  listDriveFiles,
  listGmailMessages,
  readDriveFileText,
  readGmailMessage,
  readGoogleDoc,
  readGoogleSheet,
  sendGmailMessage,
  signInWithGoogleWorkspace,
  signOutGoogleWorkspace,
  subscribeGoogleWorkspace,
  type CalendarEventItem,
  type DriveFileItem,
  type GmailMessageSummary,
} from '../services/googleWorkspace';
import { isCapacitorNativeApp } from '../services/nativeBridge';
import { executeWebAppAction } from '../services/phoneAppsCatalog';
import { StorageService } from '../services/storage';
import {
  isDirectServerlessRuntime,
  isTelegramMiniApp,
  openExternalUrl,
} from '../services/telegramMiniApp';
import type { CustomConnector, OAuthConnectorId } from '../types/models';

type ConnectorCategory = 'ALL' | 'GOOGLE' | 'WORK' | 'AI' | 'CUSTOM';

interface ConfirmActionState {
  title: string;
  description: string;
  confirmLabel: string;
  onConfirm: () => Promise<void>;
}

export const ConnectorsScreen: React.FC = () => {
  const { goBack, navigate, aiConfig, extraModels, settings } = useApp();

  const [category, setCategory] = useState<ConnectorCategory>('ALL');
  const [banner, setBanner] = useState<{ ok: boolean; text: string } | null>(null);
  const [confirmState, setConfirmState] = useState<ConfirmActionState | null>(null);
  const [confirmBusy, setConfirmBusy] = useState(false);

  // Google Workspace Auth & Live Data
  const [gwState, setGwState] = useState(getGoogleWorkspaceState);
  const [googleSigningIn, setGoogleSigningIn] = useState(false);
  const [showGoogleTokenBox, setShowGoogleTokenBox] = useState(false);
  const [manualGoogleToken, setManualGoogleToken] = useState('');
  const [syncMeta, setSyncMeta] = useState(() => StorageService.getCloudSyncMeta());
  const [syncBusy, setSyncBusy] = useState(false);

  const [driveFiles, setDriveFiles] = useState<DriveFileItem[]>([]);
  const [driveLoading, setDriveLoading] = useState(false);
  const [driveQuery, setDriveQuery] = useState('');
  const [previewDoc, setPreviewDoc] = useState<{ title: string; body: string } | null>(null);
  const [showDriveCreate, setShowDriveCreate] = useState(false);
  const [newDriveName, setNewDriveName] = useState('');
  const [newDriveContent, setNewDriveContent] = useState('');

  const [gmailList, setGmailList] = useState<GmailMessageSummary[]>([]);
  const [gmailLoading, setGmailLoading] = useState(false);
  const [showGmailCompose, setShowGmailCompose] = useState(false);
  const [mailTo, setMailTo] = useState('');
  const [mailSubject, setMailSubject] = useState('');
  const [mailBody, setMailBody] = useState('');

  const [calEvents, setCalEvents] = useState<CalendarEventItem[]>([]);
  const [calLoading, setCalLoading] = useState(false);
  const [showCalCreate, setShowCalCreate] = useState(false);
  const [calSummary, setCalSummary] = useState('');
  const [calStart, setCalStart] = useState('');

  const [docOrSheetId, setDocOrSheetId] = useState('');
  const [showDocsCreate, setShowDocsCreate] = useState(false);
  const [newDocTitle, setNewDocTitle] = useState('');
  const [newDocBody, setNewDocBody] = useState('');

  // 3P OAuth Status & Token fallbacks
  const [oauthStatus, setOauthStatus] = useState<OAuthStatusResponse>(getCachedOAuthStatus);
  const [oauthBusy, setOauthBusy] = useState<OAuthConnectorId | null>(null);
  const [oauthSetupHint, setOauthSetupHint] = useState<{
    provider: string;
    message: string;
    redirectUri?: string;
    requiredEnv?: string[];
  } | null>(null);

  const ghCfg = StorageService.getGitHubConfig();
  const [ghUser, setGhUser] = useState(ghCfg.defaultUsername);
  const [ghToken, setGhToken] = useState(ghCfg.token);
  const [ghRepos, setGhRepos] = useState<Array<Record<string, unknown>>>([]);
  const [ghLoading, setGhLoading] = useState(false);

  const manualTokens = StorageService.getManualConnectorTokens();
  const [notionToken, setNotionToken] = useState(manualTokens.notionToken);
  const [notionQuery, setNotionQuery] = useState('');
  const [notionItems, setNotionItems] = useState<Array<{ id: string; title: string; url: string; object: string }>>([]);
  const [notionLoading, setNotionLoading] = useState(false);

  const [slackToken, setSlackToken] = useState(manualTokens.slackToken);
  const [slackChannels, setSlackChannels] = useState<Array<{ id: string; name: string }>>([]);
  const [slackChannelId, setSlackChannelId] = useState('');
  const [slackText, setSlackText] = useState('');
  const [slackLoading, setSlackLoading] = useState(false);

  const [spotifyToken, setSpotifyToken] = useState(manualTokens.spotifyToken);
  const [spotifyInfo, setSpotifyInfo] = useState<{
    trackName?: string;
    artists?: string;
    isPlaying?: boolean;
    playlists: Array<{ id: string; name: string; tracksTotal: number }>;
  } | null>(null);
  const [spotifyLoading, setSpotifyLoading] = useState(false);

  const [tgBotToken, setTgBotToken] = useState(manualTokens.telegramBotToken);
  const [tgChatId, setTgChatId] = useState(manualTokens.telegramDefaultChatId);
  const [tgMsgText, setTgMsgText] = useState('');
  const [tgBotName, setTgBotName] = useState('');
  const [tgUpdates, setTgUpdates] = useState<TelegramUpdateItem[]>([]);
  const [tgLoading, setTgLoading] = useState(false);

  const [igToken, setIgToken] = useState(manualTokens.instagramToken);
  const [todoistToken, setTodoistToken] = useState(manualTokens.todoistToken);
  const [trelloKey, setTrelloKey] = useState(manualTokens.trelloKey);
  const [trelloToken, setTrelloToken] = useState(manualTokens.trelloToken);
  const [dropboxToken, setDropboxToken] = useState(manualTokens.dropboxToken);
  const [onedriveToken, setOnedriveToken] = useState(manualTokens.onedriveToken);
  const [whatsappToken, setWhatsappToken] = useState(manualTokens.whatsappToken);
  const [whatsappPhoneId, setWhatsappPhoneId] = useState(manualTokens.whatsappPhoneId);
  const [igHandle, setIgHandle] = useState('');
  const [igProfile, setIgProfile] = useState<InstagramProfileData | null>(null);
  const [igLoading, setIgLoading] = useState(false);

  const [showTokenPanels, setShowTokenPanels] = useState<Record<string, boolean>>({});
  const [copiedUri, setCopiedUri] = useState(false);

  // Custom Webhooks / REST Connectors
  const [customConnectors, setCustomConnectors] = useState<CustomConnector[]>(() =>
    StorageService.getCustomConnectors(),
  );
  const [showAddCustom, setShowAddCustom] = useState(false);
  const [customName, setCustomName] = useState('');
  const [customUrl, setCustomUrl] = useState('');
  const [customMethod, setCustomMethod] = useState<'GET' | 'POST'>('POST');
  const [customAuth, setCustomAuth] = useState('');
  const [customDesc, setCustomDesc] = useState('');

  // Local state summaries
  const voiceCfg = StorageService.getVoiceConfig();
  const sttCfg = StorageService.getSttConfig();
  const searchCfg = StorageService.getSearchConfig();
  const folderName = DeviceWorkspaceService.getConnectedFolderName();

  useEffect(() => {
    const unsubGw = subscribeGoogleWorkspace(() => setGwState(getGoogleWorkspaceState()));
    const unsubOAuth = subscribeConnectorsStatus(() => setOauthStatus(getCachedOAuthStatus()));
    void refreshOAuthStatus();
    return () => {
      unsubGw();
      unsubOAuth();
    };
  }, []);

  const flash = (ok: boolean, text: string) => {
    setBanner({ ok, text });
    if (ok) {
      window.setTimeout(() => {
        setBanner((curr) => (curr?.ok && curr.text === text ? null : curr));
      }, 4500);
    }
  };

  const handleGoogleLogin = async () => {
    setGoogleSigningIn(true);
    try {
      const res = await signInWithGoogleWorkspace();
      flash(true, `Google hisobi ulandi: ${res.user.email || res.user.displayName}`);
      void Promise.all([loadDrive(), loadGmail(), loadCalendar()]);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Google kirish bekor qilindi.';
      flash(false, msg);
      if (isEmbeddedGoogleWebView()) {
        setShowGoogleTokenBox(true);
      }
    } finally {
      setGoogleSigningIn(false);
    }
  };

  const handleGoogleTokenConnect = async () => {
    setGoogleSigningIn(true);
    try {
      const info = await connectWithManualGoogleToken(manualGoogleToken);
      setManualGoogleToken('');
      setShowGoogleTokenBox(false);
      flash(true, `Google hisobi ulandi: ${info.email || info.displayName}`);
      void Promise.all([loadDrive(), loadGmail(), loadCalendar()]);
    } catch (err) {
      flash(false, err instanceof Error ? err.message : 'Google Token yaroqsiz.');
    } finally {
      setGoogleSigningIn(false);
    }
  };

  const handleGoogleLogout = async () => {
    await signOutGoogleWorkspace();
    setDriveFiles([]);
    setGmailList([]);
    setCalEvents([]);
    flash(true, 'Google hisobidan chiqildi.');
  };

  const loadDrive = async (q = driveQuery) => {
    setDriveLoading(true);
    try {
      const files = await listDriveFiles(q, 10);
      setDriveFiles(files);
    } catch (err) {
      flash(false, err instanceof Error ? err.message : 'Drive yuklanmadi');
    } finally {
      setDriveLoading(false);
    }
  };

  const loadGmail = async () => {
    setGmailLoading(true);
    try {
      const list = await listGmailMessages('', 6);
      setGmailList(list);
    } catch (err) {
      flash(false, err instanceof Error ? err.message : 'Gmail yuklanmadi');
    } finally {
      setGmailLoading(false);
    }
  };

  const loadCalendar = async () => {
    setCalLoading(true);
    try {
      const events = await listCalendarEvents(8);
      setCalEvents(events);
    } catch (err) {
      flash(false, err instanceof Error ? err.message : 'Calendar yuklanmadi');
    } finally {
      setCalLoading(false);
    }
  };

  const handleDriveSync = async () => {
    setSyncBusy(true);
    try {
      const meta = await syncWorkspaceToDrive();
      setSyncMeta(meta);
      flash(true, `Bulutga saqlandi (${meta.conversationsCount} suhbat, ${meta.memoryCount} xotira).`);
    } catch (err) {
      flash(false, err instanceof Error ? err.message : 'Sinxronlash xatosi');
    } finally {
      setSyncBusy(false);
    }
  };

  const handleDriveRestore = () => {
    setConfirmState({
      title: 'Google Drive’dan tiklash',
      description:
        'Google Drive’dagi saqlangan zaxira nusxasi joriy suhbatlar, xotira va bo‘shliqlar bilan birlashtiriladi/yangilanadi. Davom etasizmi?',
      confirmLabel: 'Tiklash',
      onConfirm: async () => {
        const meta = await restoreWorkspaceFromDrive();
        setSyncMeta(meta);
        flash(true, `Bulutdan tiklandi: ${meta.conversationsCount} suhbat, ${meta.spacesCount} bo‘shliq.`);
      },
    });
  };

  const handleStartOAuth = (provider: OAuthConnectorId, label: string) => {
    setOauthBusy(provider);
    setOauthSetupHint(null);
    startOAuthPopup(
      provider,
      () => {
        setOauthBusy(null);
        flash(true, `${label} OAuth orqali muvaffaqiyatli ulandi.`);
      },
      (msg, meta) => {
        setOauthBusy(null);
        if (meta?.needsSecrets) {
          setOauthSetupHint({
            provider: label,
            message: msg,
            redirectUri: meta.redirectUri,
            requiredEnv: meta.requiredEnv,
          });
        } else {
          flash(false, msg);
        }
      },
    );
  };

  const saveManualTokens = () => {
    StorageService.saveManualConnectorTokens({
      notionToken: notionToken.trim(),
      slackToken: slackToken.trim(),
      spotifyToken: spotifyToken.trim(),
      telegramBotToken: tgBotToken.trim(),
      telegramDefaultChatId: tgChatId.trim(),
      instagramToken: igToken.trim(),
      todoistToken: todoistToken.trim(),
      trelloKey: trelloKey.trim(),
      trelloToken: trelloToken.trim(),
      dropboxToken: dropboxToken.trim(),
      onedriveToken: onedriveToken.trim(),
      whatsappToken: whatsappToken.trim(),
      whatsappPhoneId: whatsappPhoneId.trim(),
    });
    StorageService.saveGitHubConfig({
      token: ghToken.trim(),
      defaultUsername: ghUser.trim(),
    });
    flash(true, 'Ulagich tokenlari xavfsiz saqlandi.');
  };

  const runConfirmed = async () => {
    if (!confirmState) return;
    setConfirmBusy(true);
    try {
      await confirmState.onConfirm();
      setConfirmState(null);
    } catch (err) {
      flash(false, err instanceof Error ? err.message : 'Amal bajarilmadi');
      setConfirmState(null);
    } finally {
      setConfirmBusy(false);
    }
  };

  const callbackUrl =
    oauthStatus.redirectUri ||
    (typeof window !== 'undefined' ? `${window.location.origin}/auth/callback` : '/auth/callback');

  const connectedCount =
    (gwState.hasToken ? 5 : 0) +
    (oauthStatus.providers.github.connected || ghToken || ghUser ? 1 : 0) +
    (oauthStatus.providers.notion.connected || notionToken ? 1 : 0) +
    (oauthStatus.providers.slack.connected || slackToken ? 1 : 0) +
    (oauthStatus.providers.spotify.connected || spotifyToken ? 1 : 0) +
    (tgBotToken ? 1 : 0) +
    (igToken ? 1 : 0) +
    (todoistToken || trelloKey || dropboxToken || onedriveToken || whatsappToken ? 1 : 0) +
    (ApiConfigPolicy.isConfigUsable(aiConfig) ? 1 : 0) +
    (searchCfg.tavilyApiKey.trim() ? 1 : 0) +
    customConnectors.filter((c) => c.enabled).length;

  return (
    <div className="flex flex-col h-full w-full bg-[var(--bg)]">
      {/* Header */}
      <header className="flex items-center justify-between gap-4 px-4 py-3 border-b border-[var(--outline-variant)] bg-[var(--surface)]/80 backdrop-blur-md shrink-0">
        <div className="flex items-center gap-3 max-w-5xl mx-auto w-full justify-between">
          <div className="flex items-center gap-2 min-w-0">
            <button
              type="button"
              onClick={goBack}
              className="min-w-[44px] min-h-[44px] rounded-xl hover:bg-[var(--surface-mid)] flex items-center justify-center cursor-pointer"
              aria-label="Orqaga"
            >
              <ArrowLeft className="w-5 h-5" />
            </button>
            <div className="min-w-0">
              <h1 className="font-display font-semibold text-lg truncate">Connectors</h1>
              <div className="flex items-center gap-2 text-xs text-[var(--text-secondary)]">
                <span>Bulut, Git, AI va Tashqi Xizmatlar</span>
                <span aria-hidden="true">·</span>
                <span className="tabular-nums">{connectedCount} faol</span>
              </div>
            </div>
          </div>

          <button
            type="button"
            onClick={() => setShowAddCustom(true)}
            className="h-10 px-4 rounded-xl uz-primary-cta text-xs font-semibold inline-flex items-center gap-1.5 whitespace-nowrap shrink-0 cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            <span>Webhook qo‘shish</span>
          </button>
        </div>
      </header>

      <div className="flex-1 overflow-y-auto px-4 py-4">
        <div className="max-w-5xl mx-auto space-y-6 pb-12">
          {/* Segmented Category Filter */}
          <div className="flex items-center gap-1 p-1 bg-[var(--surface-low)] border border-[var(--outline-variant)] rounded-2xl overflow-x-auto">
            {(
              [
                ['ALL', 'Hammasi'],
                ['GOOGLE', 'Google & Bulut'],
                ['WORK', 'Git · Telegram · Instagram · Ish'],
                ['AI', 'AI, Ovoz & Qidiruv'],
                ['CUSTOM', 'Webhook / REST'],
              ] as Array<[ConnectorCategory, string]>
            ).map(([id, label]) => (
              <button
                key={id}
                type="button"
                onClick={() => setCategory(id)}
                className={`px-3.5 py-2 rounded-xl text-xs font-medium whitespace-nowrap shrink-0 transition cursor-pointer ${
                  category === id
                    ? 'bg-[var(--surface-high)] text-[var(--text-primary)] border border-[var(--outline)]'
                    : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
                }`}
              >
                {label}
              </button>
            ))}
          </div>

          {isDirectServerlessRuntime() && !getBackendBaseUrl() && (
            <div className="rounded-2xl bg-[var(--surface)] border border-[#2DD4BF]/35 px-4 py-3 text-xs flex flex-wrap items-center justify-between gap-2">
              <div className="space-y-0.5">
                <div className="font-semibold text-[#2DD4BF]">
                  {isTelegramMiniApp()
                    ? 'Telegram Mini App · Serversiz rejim'
                    : isCapacitorNativeApp()
                      ? 'Android APK · Serversiz rejim'
                      : 'Veb / GitHub Pages · Serversiz rejim'}
                </div>
                <span className="text-[var(--text-secondary)]">
                  Bitta tizim — alohida server shart emas. Google, GitHub, Telegram, Instagram, Spotify va Webhooklar to‘g‘ridan-to‘g‘ri ishlaydi.
                </span>
              </div>
              {isEmbeddedGoogleWebView() && typeof window !== 'undefined' && (
                <button
                  type="button"
                  onClick={() => openExternalUrl(window.location.href)}
                  className="h-8 px-3 rounded-xl bg-[#38D3D8]/15 border border-[#38D3D8]/40 text-[#38D3D8] font-semibold inline-flex items-center gap-1.5 cursor-pointer shrink-0"
                >
                  <ExternalLink className="w-3.5 h-3.5" />
                  <span>Brauzerda ochish</span>
                </button>
              )}
            </div>
          )}

          {banner && (
            <div
              className={`rounded-2xl border px-4 py-3 text-xs font-medium flex items-center justify-between gap-3 ${
                banner.ok
                  ? 'bg-[#2DD4BF]/10 border-[#2DD4BF]/40 text-[#2DD4BF]'
                  : 'bg-[#281318] border-[#7A2D36] text-[#FF7A85]'
              }`}
            >
              <span>{banner.text}</span>
              <button type="button" onClick={() => setBanner(null)} className="cursor-pointer">
                <X className="w-4 h-4" />
              </button>
            </div>
          )}

          {oauthSetupHint && (
            <div className="rounded-2xl bg-[var(--surface)] border border-[#E09153]/50 p-4 space-y-2.5">
              <div className="flex items-start justify-between gap-3">
                <div>
                  <h3 className="font-display font-semibold text-sm text-[#E09153]">
                    {oauthSetupHint.provider} OAuth sozlash kerak
                  </h3>
                  <p className="text-xs text-[var(--text-secondary)] mt-0.5">{oauthSetupHint.message}</p>
                </div>
                <button
                  type="button"
                  onClick={() => setOauthSetupHint(null)}
                  className="p-1 rounded-lg hover:bg-[var(--surface-mid)] cursor-pointer"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>
              {oauthSetupHint.requiredEnv && (
                <div className="text-xs font-mono-code text-[var(--text-primary)] bg-[var(--surface-low)] border border-[var(--outline-variant)] rounded-xl px-3 py-2">
                  Secrets: {oauthSetupHint.requiredEnv.join(' · ')}
                </div>
              )}
              <div className="flex flex-wrap items-center gap-2 text-xs">
                <span className="text-[var(--text-secondary)]">Callback URL:</span>
                <code className="font-mono-code bg-[var(--surface-low)] px-2 py-1 rounded-lg border border-[var(--outline-variant)] truncate max-w-full">
                  {oauthSetupHint.redirectUri || callbackUrl}
                </code>
                <button
                  type="button"
                  onClick={() => {
                    navigator.clipboard?.writeText(oauthSetupHint.redirectUri || callbackUrl);
                    setCopiedUri(true);
                    window.setTimeout(() => setCopiedUri(false), 1800);
                  }}
                  className="px-2.5 py-1 rounded-lg bg-[var(--surface-mid)] hover:brightness-110 inline-flex items-center gap-1 cursor-pointer"
                >
                  {copiedUri ? <Check className="w-3.5 h-3.5 text-[#2DD4BF]" /> : <Copy className="w-3.5 h-3.5" />}
                  <span>Nusxalash</span>
                </button>
              </div>
            </div>
          )}

          {/* ==================== 1. GOOGLE WORKSPACE & CLOUD SYNC ==================== */}
          {(category === 'ALL' || category === 'GOOGLE') && (
            <section className="space-y-4">
              <div className="flex items-center justify-between gap-3">
                <div>
                  <h2 className="font-display font-semibold text-base">Google Workspace va Bulutli Sinxronizatsiya</h2>
                  <p className="text-xs text-[var(--text-secondary)]">
                    Google Drive, Gmail, Calendar, Docs, Sheets hamda suhbatlarning bulutli zaxira nusxasi
                  </p>
                </div>
              </div>

              {/* Google Sign-In / Connected Account Card */}
              <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-5 space-y-4">
                {!gwState.hasToken ? (
                  <div className="space-y-3">
                    <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                      <div className="space-y-1">
                        <div className="font-display font-semibold text-base">
                          {gwState.email ? `Google sessiyasini yangilang (${gwState.email})` : 'Google hisobingizni ulang'}
                        </div>
                        <p className="text-xs text-[var(--text-secondary)] max-w-xl leading-relaxed">
                          {gwState.email
                            ? 'Xavfsizlik sababli sahifa yangilanganda Google ruxsat kaliti tozalanadi. Drive, Gmail va Calendar uchun bir marta qayta kiring.'
                            : 'Google Drive, Gmail, Calendar, Docs/Sheets bilan ishlash hamda suhbatlarni APK va Telegram o‘rtasida bulutda saqlash uchun bir marta ulang.'}
                        </p>
                      </div>

                      <div className="flex flex-wrap items-center gap-2 shrink-0">
                        {/* Official-style Sign in with Google button */}
                        <button
                          type="button"
                          disabled={googleSigningIn}
                          onClick={handleGoogleLogin}
                          className="h-11 px-4 rounded-full bg-white text-[#1f1f1f] border border-[#747775] hover:bg-[#f8f9fa] active:scale-[0.99] transition inline-flex items-center justify-center gap-3 font-medium text-sm shadow-sm cursor-pointer disabled:opacity-60"
                        >
                          <svg width="18" height="18" viewBox="0 0 48 48" aria-hidden="true">
                            <path
                              fill="#EA4335"
                              d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z"
                            />
                            <path
                              fill="#4285F4"
                              d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z"
                            />
                            <path
                              fill="#FBBC05"
                              d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z"
                            />
                            <path
                              fill="#34A853"
                              d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z"
                            />
                          </svg>
                          <span>{googleSigningIn ? 'Ulanmoqda...' : 'Sign in with Google'}</span>
                        </button>
                      </div>
                    </div>

                    {isEmbeddedGoogleWebView() && (
                      <div className="rounded-2xl bg-[var(--surface-low)] border border-[#E09153]/35 p-3 text-xs space-y-2">
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <span className="text-[var(--text-secondary)]">
                            Telegram/APK ichki oynasi Google pop-up’ni cheklashi mumkin. Eng oson yo‘l — ilovani brauzerda ochib kirish.
                          </span>
                          <div className="flex flex-wrap items-center gap-2">
                            {typeof window !== 'undefined' && (
                              <button
                                type="button"
                                onClick={() => openExternalUrl(window.location.href)}
                                className="h-8 px-3 rounded-xl bg-[#38D3D8]/15 border border-[#38D3D8]/40 text-[#38D3D8] font-semibold inline-flex items-center gap-1 cursor-pointer"
                              >
                                <ExternalLink className="w-3.5 h-3.5" />
                                <span>Chrome’da ochish</span>
                              </button>
                            )}
                            <button
                              type="button"
                              onClick={() => setShowGoogleTokenBox((v) => !v)}
                              className="h-8 px-3 rounded-xl bg-[var(--surface-mid)] border border-[var(--outline)] text-[var(--text-primary)] font-medium cursor-pointer"
                            >
                              Token bilan ulash
                            </button>
                          </div>
                        </div>
                      </div>
                    )}

                    {showGoogleTokenBox && (
                      <div className="rounded-2xl bg-[var(--surface-low)] border border-[var(--outline-variant)] p-3 space-y-2 text-xs">
                        <p className="text-[var(--text-secondary)]">
                          Ixtiyoriy: Google OAuth Access Token’ni vaqtincha xotiraga kiritib ulaning (qurilmada saqlanmaydi).
                        </p>
                        <div className="flex flex-col sm:flex-row gap-2">
                          <input
                            type="password"
                            value={manualGoogleToken}
                            onChange={(e) => setManualGoogleToken(e.target.value)}
                            placeholder="ya29.a0..."
                            className="flex-1 h-9 px-3 rounded-xl bg-[var(--bg)] border border-[var(--outline-variant)] text-xs focus:outline-none focus:border-[#38D3D8]"
                          />
                          <button
                            type="button"
                            disabled={googleSigningIn || !manualGoogleToken.trim()}
                            onClick={handleGoogleTokenConnect}
                            className="h-9 px-4 rounded-xl bg-[#38D3D8]/20 border border-[#38D3D8]/50 text-[#38D3D8] font-semibold cursor-pointer disabled:opacity-50"
                          >
                            Ulash
                          </button>
                        </div>
                      </div>
                    )}
                  </div>
                ) : (
                  <div className="space-y-4">
                    <div className="flex flex-wrap items-center justify-between gap-3">
                      <div className="flex items-center gap-3 min-w-0">
                        {gwState.photoUrl ? (
                          <img
                            src={gwState.photoUrl}
                            alt={gwState.displayName}
                            referrerPolicy="no-referrer"
                            className="w-11 h-11 rounded-full border border-[var(--outline)] object-cover"
                          />
                        ) : (
                          <div className="w-11 h-11 rounded-full bg-[#38D3D8]/20 border border-[#38D3D8]/40 flex items-center justify-center font-semibold text-sm text-[#38D3D8]">
                            {(gwState.displayName || gwState.email || 'G')[0]?.toUpperCase()}
                          </div>
                        )}
                        <div className="min-w-0">
                          <div className="font-semibold text-sm truncate">
                            {gwState.displayName || 'Google Foydalanuvchi'}
                          </div>
                          <div className="text-xs text-[var(--text-secondary)] truncate">
                            {gwState.email} · Ulangan
                          </div>
                        </div>
                      </div>

                      <div className="flex flex-wrap items-center gap-2">
                        <button
                          type="button"
                          disabled={syncBusy}
                          onClick={handleDriveSync}
                          className="h-9 px-3.5 rounded-xl bg-[#38D3D8]/15 border border-[#38D3D8]/40 text-[#38D3D8] text-xs font-semibold inline-flex items-center gap-1.5 hover:brightness-110 cursor-pointer disabled:opacity-50"
                        >
                          <Cloud className="w-3.5 h-3.5" />
                          <span>{syncBusy ? 'Sinxronlanmoqda...' : 'Drive’ga zaxiralash'}</span>
                        </button>
                        <button
                          type="button"
                          onClick={handleDriveRestore}
                          className="h-9 px-3.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium inline-flex items-center gap-1.5 hover:border-[var(--accent)] cursor-pointer"
                        >
                          <RefreshCw className="w-3.5 h-3.5" />
                          <span>Drive’dan tiklash</span>
                        </button>
                        <button
                          type="button"
                          onClick={handleGoogleLogout}
                          className="h-9 px-3 rounded-xl border border-[#7A2D36] text-[#FF7A85] text-xs font-medium inline-flex items-center gap-1.5 hover:bg-[#281318] cursor-pointer"
                        >
                          <LogOut className="w-3.5 h-3.5" />
                          <span>Chiqish</span>
                        </button>
                      </div>
                    </div>

                    {syncMeta && (
                      <div className="text-xs text-[var(--text-secondary)] pt-2 border-t border-[var(--outline-variant)] tabular-nums">
                        Oxirgi bulut zaxirasi: {new Date(syncMeta.lastSyncedAt).toLocaleString()} ·{' '}
                        {syncMeta.conversationsCount} suhbat · {syncMeta.spacesCount} bo‘shliq · {syncMeta.memoryCount} xotira
                      </div>
                    )}
                  </div>
                )}
              </div>

              {/* Google Workspace Services Grid (only fetches live data when signed in) */}
              {gwState.hasToken && (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                  {/* Google Drive */}
                  <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-2.5">
                        <HardDrive className="w-5 h-5 text-[#38D3D8]" />
                        <div>
                          <div className="font-semibold text-sm">Google Drive</div>
                          <div className="text-xs text-[var(--text-secondary)]">Fayllarni ko‘rish va yaratish</div>
                        </div>
                      </div>
                      <div className="flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() => setShowDriveCreate(true)}
                          className="h-8 px-2.5 rounded-lg bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                        >
                          + Fayl
                        </button>
                        <button
                          type="button"
                          onClick={() => void loadDrive()}
                          className="h-8 px-2.5 rounded-lg bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                        >
                          {driveLoading ? '...' : 'Yuklash'}
                        </button>
                      </div>
                    </div>

                    <div className="flex gap-2">
                      <input
                        value={driveQuery}
                        onChange={(e) => setDriveQuery(e.target.value)}
                        placeholder="Drive fayl nomi..."
                        className="flex-1 h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs focus:outline-none focus:border-[var(--accent)]"
                      />
                      <button
                        type="button"
                        onClick={() => void loadDrive(driveQuery)}
                        className="h-9 px-3 rounded-xl bg-[var(--surface-mid)] text-xs font-medium cursor-pointer"
                      >
                        Qidirish
                      </button>
                    </div>

                    <div className="space-y-1.5 max-h-48 overflow-y-auto">
                      {driveFiles.length === 0 ? (
                        <p className="text-xs text-[var(--text-secondary)] py-2">
                          {driveLoading ? 'Yuklanmoqda...' : 'Fayllarni ko‘rish uchun "Yuklash" tugmasini bosing.'}
                        </p>
                      ) : (
                        driveFiles.map((f) => (
                          <button
                            key={f.id}
                            type="button"
                            onClick={async () => {
                              try {
                                const text = await readDriveFileText(f.id, f.mimeType);
                                setPreviewDoc({ title: f.name, body: text || '(Matn ko‘rinishida bo‘sh)' });
                              } catch (err) {
                                flash(false, err instanceof Error ? err.message : 'Fayl ochilmadi');
                              }
                            }}
                            className="w-full text-left px-3 py-2 rounded-xl bg-[var(--surface-low)] hover:bg-[var(--surface-mid)] text-xs flex items-center justify-between gap-2 cursor-pointer"
                          >
                            <span className="truncate font-medium">{f.name}</span>
                            <ExternalLink className="w-3.5 h-3.5 shrink-0 text-[var(--text-secondary)]" />
                          </button>
                        ))
                      )}
                    </div>
                  </div>

                  {/* Gmail */}
                  <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-2.5">
                        <Mail className="w-5 h-5 text-[#E09153]" />
                        <div>
                          <div className="font-semibold text-sm">Gmail</div>
                          <div className="text-xs text-[var(--text-secondary)]">Xatlarni o‘qish va yuborish</div>
                        </div>
                      </div>
                      <div className="flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() => setShowGmailCompose(true)}
                          className="h-8 px-2.5 rounded-lg bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                        >
                          Yozish
                        </button>
                        <button
                          type="button"
                          onClick={() => void loadGmail()}
                          className="h-8 px-2.5 rounded-lg bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                        >
                          {gmailLoading ? '...' : 'Kiruvchi'}
                        </button>
                      </div>
                    </div>

                    <div className="space-y-1.5 max-h-56 overflow-y-auto">
                      {gmailList.length === 0 ? (
                        <p className="text-xs text-[var(--text-secondary)] py-2">
                          {gmailLoading ? 'Xatlar yuklanmoqda...' : 'Oxirgi xatlarni ko‘rish uchun "Kiruvchi" ni bosing.'}
                        </p>
                      ) : (
                        gmailList.map((m) => (
                          <button
                            key={m.id}
                            type="button"
                            onClick={async () => {
                              try {
                                const full = await readGmailMessage(m.id);
                                setPreviewDoc({
                                  title: full.subject,
                                  body: `Kimdan: ${full.from}\nSana: ${full.date}\n\n${full.body}`,
                                });
                              } catch (err) {
                                flash(false, err instanceof Error ? err.message : 'Xat ochilmadi');
                              }
                            }}
                            className="w-full text-left px-3 py-2 rounded-xl bg-[var(--surface-low)] hover:bg-[var(--surface-mid)] text-xs space-y-0.5 cursor-pointer"
                          >
                            <div className="font-medium truncate">{m.subject}</div>
                            <div className="text-[11px] text-[var(--text-secondary)] truncate">{m.from}</div>
                          </button>
                        ))
                      )}
                    </div>
                  </div>

                  {/* Google Calendar */}
                  <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-2.5">
                        <Calendar className="w-5 h-5 text-[#2DD4BF]" />
                        <div>
                          <div className="font-semibold text-sm">Google Calendar</div>
                          <div className="text-xs text-[var(--text-secondary)]">Yaqin tadbirlar va rejalash</div>
                        </div>
                      </div>
                      <div className="flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() => setShowCalCreate(true)}
                          className="h-8 px-2.5 rounded-lg bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                        >
                          + Tadbir
                        </button>
                        <button
                          type="button"
                          onClick={() => void loadCalendar()}
                          className="h-8 px-2.5 rounded-lg bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                        >
                          {calLoading ? '...' : 'Yuklash'}
                        </button>
                      </div>
                    </div>

                    <div className="space-y-1.5 max-h-48 overflow-y-auto">
                      {calEvents.length === 0 ? (
                        <p className="text-xs text-[var(--text-secondary)] py-2">
                          {calLoading ? 'Yuklanmoqda...' : 'Tadbirlarni ko‘rish uchun "Yuklash" tugmasini bosing.'}
                        </p>
                      ) : (
                        calEvents.map((ev) => (
                          <div
                            key={ev.id}
                            className="px-3 py-2 rounded-xl bg-[var(--surface-low)] text-xs space-y-0.5"
                          >
                            <div className="font-medium truncate">{ev.summary}</div>
                            <div className="text-[11px] font-mono-code text-[var(--text-secondary)] tabular-nums">
                              {new Date(ev.start).toLocaleString()}
                            </div>
                          </div>
                        ))
                      )}
                    </div>
                  </div>

                  {/* Google Docs & Sheets */}
                  <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-2.5">
                        <FileSpreadsheet className="w-5 h-5 text-[#8B7CFF]" />
                        <div>
                          <div className="font-semibold text-sm">Google Docs & Sheets</div>
                          <div className="text-xs text-[var(--text-secondary)]">Hujjat va jadvallarni o‘qish/yaratish</div>
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => setShowDocsCreate(true)}
                        className="h-8 px-2.5 rounded-lg bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                      >
                        + Yangi Doc
                      </button>
                    </div>

                    <input
                      value={docOrSheetId}
                      onChange={(e) => setDocOrSheetId(e.target.value)}
                      placeholder="Google Doc yoki Sheet ID kiriting..."
                      className="w-full h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code focus:outline-none focus:border-[var(--accent)]"
                    />
                    <div className="flex gap-2">
                      <button
                        type="button"
                        disabled={!docOrSheetId.trim()}
                        onClick={async () => {
                          try {
                            const doc = await readGoogleDoc(docOrSheetId.trim());
                            setPreviewDoc({ title: doc.title, body: doc.text });
                          } catch (err) {
                            flash(false, err instanceof Error ? err.message : 'Doc o‘qilmadi');
                          }
                        }}
                        className="flex-1 h-9 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium inline-flex items-center justify-center gap-1.5 disabled:opacity-50 cursor-pointer"
                      >
                        <FileText className="w-3.5 h-3.5" />
                        <span>Doc o‘qish</span>
                      </button>
                      <button
                        type="button"
                        disabled={!docOrSheetId.trim()}
                        onClick={async () => {
                          try {
                            const sheet = await readGoogleSheet(docOrSheetId.trim());
                            setPreviewDoc({
                              title: `${sheet.title} (${sheet.sheetName})`,
                              body: sheet.values.map((r) => r.join(' | ')).join('\n') || "(bo'sh)",
                            });
                          } catch (err) {
                            flash(false, err instanceof Error ? err.message : 'Sheet o‘qilmadi');
                          }
                        }}
                        className="flex-1 h-9 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium inline-flex items-center justify-center gap-1.5 disabled:opacity-50 cursor-pointer"
                      >
                        <FileSpreadsheet className="w-3.5 h-3.5" />
                        <span>Sheet o‘qish</span>
                      </button>
                    </div>
                  </div>
                </div>
              )}
            </section>
          )}

          {/* ==================== 2. GIT & WORK SERVICES (GITHUB, NOTION, SLACK, SPOTIFY) ==================== */}
          {(category === 'ALL' || category === 'WORK') && (
            <section className="space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h2 className="font-display font-semibold text-base">Git va Tashqi Ish Ulagichlari</h2>
                  <p className="text-xs text-[var(--text-secondary)]">
                    OAuth 2.0 bilan 1 bosishda ulash yoki shaxsiy API token orqali boshqarish
                  </p>
                </div>
                <div className="flex items-center gap-2 text-xs text-[var(--text-secondary)]">
                  <span className="hidden sm:inline font-mono-code truncate max-w-[260px]">{callbackUrl}</span>
                  <button
                    type="button"
                    onClick={() => {
                      navigator.clipboard?.writeText(callbackUrl);
                      setCopiedUri(true);
                      window.setTimeout(() => setCopiedUri(false), 1800);
                    }}
                    className="h-8 px-2.5 rounded-lg bg-[var(--surface)] border border-[var(--outline-variant)] inline-flex items-center gap-1 cursor-pointer"
                  >
                    {copiedUri ? <Check className="w-3.5 h-3.5 text-[#2DD4BF]" /> : <Copy className="w-3.5 h-3.5" />}
                    <span>Callback URL</span>
                  </button>
                </div>
              </div>

              <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                {/* GitHub */}
                <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2.5">
                      <GitBranch className="w-5 h-5 text-[var(--text-primary)]" />
                      <div>
                        <div className="font-semibold text-sm">GitHub</div>
                        <div className="text-xs text-[var(--text-secondary)]">
                          {oauthStatus.providers.github.connected
                            ? 'OAuth bilan ulangan'
                            : ghToken || ghUser
                              ? `Token/User (${ghUser || 'faol'})`
                              : 'Ulanmagan'}
                        </div>
                      </div>
                    </div>

                    <div className="flex items-center gap-1.5">
                      {oauthStatus.providers.github.connected ? (
                        <button
                          type="button"
                          onClick={() => void disconnectOAuthProvider('github')}
                          className="h-8 px-3 rounded-xl border border-[#7A2D36] text-[#FF7A85] text-xs cursor-pointer"
                        >
                          Uzish
                        </button>
                      ) : (
                        <button
                          type="button"
                          disabled={oauthBusy === 'github'}
                          onClick={() => handleStartOAuth('github', 'GitHub')}
                          className="h-8 px-3 rounded-xl uz-primary-cta text-xs font-semibold cursor-pointer"
                        >
                          {oauthBusy === 'github' ? '...' : 'OAuth ulash'}
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => setShowTokenPanels((p) => ({ ...p, github: !p.github }))}
                        className="h-8 px-2.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs cursor-pointer"
                      >
                        Token
                      </button>
                    </div>
                  </div>

                  {showTokenPanels.github && (
                    <div className="space-y-2 pt-2 border-t border-[var(--outline-variant)]">
                      <input
                        value={ghUser}
                        onChange={(e) => setGhUser(e.target.value)}
                        placeholder="GitHub username"
                        className="w-full h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
                      />
                      <input
                        type="password"
                        value={ghToken}
                        onChange={(e) => setGhToken(e.target.value)}
                        placeholder="Personal Access Token (ixtiyoriy)"
                        className="w-full h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                      />
                      <button
                        type="button"
                        onClick={saveManualTokens}
                        className="h-8 px-3 rounded-lg bg-[var(--surface-mid)] text-xs font-medium cursor-pointer"
                      >
                        Saqlash
                      </button>
                    </div>
                  )}

                  <div className="flex items-center justify-between gap-2 pt-1">
                    <button
                      type="button"
                      onClick={async () => {
                        setGhLoading(true);
                        try {
                          const list = await fetchGitHubRepos(ghUser);
                          setGhRepos(list);
                        } catch (err) {
                          flash(false, err instanceof Error ? err.message : 'GitHub yuklanmadi');
                        } finally {
                          setGhLoading(false);
                        }
                      }}
                      className="h-8 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                    >
                      {ghLoading ? 'Yuklanmoqda...' : 'Repolarni ko‘rish'}
                    </button>
                    {ghRepos.length > 0 && (
                      <span className="text-xs text-[var(--text-secondary)] tabular-nums">{ghRepos.length} ta repo</span>
                    )}
                  </div>

                  {ghRepos.length > 0 && (
                    <div className="space-y-1 max-h-36 overflow-y-auto">
                      {ghRepos.slice(0, 6).map((r) => (
                        <div
                          key={String(r['id'])}
                          className="px-2.5 py-1.5 rounded-lg bg-[var(--surface-low)] text-xs flex items-center justify-between gap-2"
                        >
                          <span className="truncate font-mono-code">{String(r['full_name'] || '')}</span>
                          <span className="text-[11px] text-[var(--text-secondary)]">{String(r['language'] || '')}</span>
                        </div>
                      ))}
                    </div>
                  )}
                </div>

                {/* Notion */}
                <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2.5">
                      <FileText className="w-5 h-5 text-[var(--text-primary)]" />
                      <div>
                        <div className="font-semibold text-sm">Notion</div>
                        <div className="text-xs text-[var(--text-secondary)]">
                          {oauthStatus.providers.notion.connected
                            ? `Ulangan${oauthStatus.providers.notion.workspace ? ` · ${oauthStatus.providers.notion.workspace}` : ''}`
                            : notionToken
                              ? 'Integration token faol'
                              : 'Ulanmagan'}
                        </div>
                      </div>
                    </div>
                    <div className="flex items-center gap-1.5">
                      {oauthStatus.providers.notion.connected ? (
                        <button
                          type="button"
                          onClick={() => void disconnectOAuthProvider('notion')}
                          className="h-8 px-3 rounded-xl border border-[#7A2D36] text-[#FF7A85] text-xs cursor-pointer"
                        >
                          Uzish
                        </button>
                      ) : (
                        <button
                          type="button"
                          disabled={oauthBusy === 'notion'}
                          onClick={() => handleStartOAuth('notion', 'Notion')}
                          className="h-8 px-3 rounded-xl uz-primary-cta text-xs font-semibold cursor-pointer"
                        >
                          {oauthBusy === 'notion' ? '...' : 'OAuth ulash'}
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => setShowTokenPanels((p) => ({ ...p, notion: !p.notion }))}
                        className="h-8 px-2.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs cursor-pointer"
                      >
                        Token
                      </button>
                    </div>
                  </div>

                  {showTokenPanels.notion && (
                    <div className="flex gap-2 pt-2 border-t border-[var(--outline-variant)]">
                      <input
                        type="password"
                        value={notionToken}
                        onChange={(e) => setNotionToken(e.target.value)}
                        placeholder="Notion secret_... token"
                        className="flex-1 h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                      />
                      <button
                        type="button"
                        onClick={saveManualTokens}
                        className="h-9 px-3 rounded-xl bg-[var(--surface-mid)] text-xs font-medium cursor-pointer"
                      >
                        Saqlash
                      </button>
                    </div>
                  )}

                  <div className="flex gap-2">
                    <input
                      value={notionQuery}
                      onChange={(e) => setNotionQuery(e.target.value)}
                      placeholder="Notion sahifasini qidirish..."
                      className="flex-1 h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
                    />
                    <button
                      type="button"
                      onClick={async () => {
                        setNotionLoading(true);
                        try {
                          const list = await searchNotionPages(notionQuery);
                          setNotionItems(list);
                        } catch (err) {
                          flash(false, err instanceof Error ? err.message : 'Notion xatosi');
                        } finally {
                          setNotionLoading(false);
                        }
                      }}
                      className="h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                    >
                      {notionLoading ? '...' : 'Qidirish'}
                    </button>
                  </div>

                  {notionItems.length > 0 && (
                    <div className="space-y-1 max-h-36 overflow-y-auto">
                      {notionItems.slice(0, 6).map((n) => (
                        <a
                          key={n.id}
                          href={n.url || '#'}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="px-2.5 py-1.5 rounded-lg bg-[var(--surface-low)] text-xs flex items-center justify-between gap-2 hover:bg-[var(--surface-mid)]"
                        >
                          <span className="truncate">{n.title}</span>
                          <ExternalLink className="w-3 h-3 shrink-0 text-[var(--text-secondary)]" />
                        </a>
                      ))}
                    </div>
                  )}
                </div>

                {/* Slack */}
                <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2.5">
                      <MessageSquare className="w-5 h-5 text-[#8B7CFF]" />
                      <div>
                        <div className="font-semibold text-sm">Slack</div>
                        <div className="text-xs text-[var(--text-secondary)]">
                          {oauthStatus.providers.slack.connected
                            ? `Ulangan${oauthStatus.providers.slack.workspace ? ` · ${oauthStatus.providers.slack.workspace}` : ''}`
                            : slackToken
                              ? 'Bot/User token faol'
                              : 'Ulanmagan'}
                        </div>
                      </div>
                    </div>
                    <div className="flex items-center gap-1.5">
                      {oauthStatus.providers.slack.connected ? (
                        <button
                          type="button"
                          onClick={() => void disconnectOAuthProvider('slack')}
                          className="h-8 px-3 rounded-xl border border-[#7A2D36] text-[#FF7A85] text-xs cursor-pointer"
                        >
                          Uzish
                        </button>
                      ) : (
                        <button
                          type="button"
                          disabled={oauthBusy === 'slack'}
                          onClick={() => handleStartOAuth('slack', 'Slack')}
                          className="h-8 px-3 rounded-xl uz-primary-cta text-xs font-semibold cursor-pointer"
                        >
                          {oauthBusy === 'slack' ? '...' : 'OAuth ulash'}
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => setShowTokenPanels((p) => ({ ...p, slack: !p.slack }))}
                        className="h-8 px-2.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs cursor-pointer"
                      >
                        Token
                      </button>
                    </div>
                  </div>

                  {showTokenPanels.slack && (
                    <div className="flex gap-2 pt-2 border-t border-[var(--outline-variant)]">
                      <input
                        type="password"
                        value={slackToken}
                        onChange={(e) => setSlackToken(e.target.value)}
                        placeholder="xoxb-... yoki xoxp-... token"
                        className="flex-1 h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                      />
                      <button
                        type="button"
                        onClick={saveManualTokens}
                        className="h-9 px-3 rounded-xl bg-[var(--surface-mid)] text-xs font-medium cursor-pointer"
                      >
                        Saqlash
                      </button>
                    </div>
                  )}

                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      onClick={async () => {
                        setSlackLoading(true);
                        try {
                          const list = await listSlackChannels();
                          setSlackChannels(list);
                          if (list[0] && !slackChannelId) setSlackChannelId(list[0].id);
                        } catch (err) {
                          flash(false, err instanceof Error ? err.message : 'Slack xatosi');
                        } finally {
                          setSlackLoading(false);
                        }
                      }}
                      className="h-8 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                    >
                      {slackLoading ? '...' : 'Kanallar'}
                    </button>
                    {slackChannels.length > 0 && (
                      <select
                        value={slackChannelId}
                        onChange={(e) => setSlackChannelId(e.target.value)}
                        className="flex-1 h-8 px-2 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
                      >
                        {slackChannels.map((c) => (
                          <option key={c.id} value={c.id}>
                            #{c.name}
                          </option>
                        ))}
                      </select>
                    )}
                  </div>

                  {slackChannels.length > 0 && (
                    <div className="flex gap-2">
                      <input
                        value={slackText}
                        onChange={(e) => setSlackText(e.target.value)}
                        placeholder="Kanalga xabar..."
                        className="flex-1 h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
                      />
                      <button
                        type="button"
                        disabled={!slackChannelId || !slackText.trim()}
                        onClick={() => {
                          setConfirmState({
                            title: 'Slack xabarini yuborish',
                            description: `Tanlangan Slack kanaliga "${slackText}" xabari yuboriladi. Tasdiqlaysizmi?`,
                            confirmLabel: 'Yuborish',
                            onConfirm: async () => {
                              await sendSlackMessage(slackChannelId, slackText.trim());
                              setSlackText('');
                              flash(true, 'Slack kanaliga xabar yuborildi.');
                            },
                          });
                        }}
                        className="h-9 px-3 rounded-xl uz-primary-cta text-xs font-semibold inline-flex items-center gap-1 disabled:opacity-50 cursor-pointer"
                      >
                        <Send className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  )}
                </div>

                {/* Spotify */}
                <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2.5">
                      <Music className="w-5 h-5 text-[#2DD4BF]" />
                      <div>
                        <div className="font-semibold text-sm">Spotify</div>
                        <div className="text-xs text-[var(--text-secondary)]">
                          {oauthStatus.providers.spotify.connected
                            ? 'OAuth bilan ulangan'
                            : spotifyToken
                              ? 'Token faol'
                              : 'Ulanmagan'}
                        </div>
                      </div>
                    </div>
                    <div className="flex items-center gap-1.5">
                      {oauthStatus.providers.spotify.connected ? (
                        <button
                          type="button"
                          onClick={() => void disconnectOAuthProvider('spotify')}
                          className="h-8 px-3 rounded-xl border border-[#7A2D36] text-[#FF7A85] text-xs cursor-pointer"
                        >
                          Uzish
                        </button>
                      ) : (
                        <button
                          type="button"
                          disabled={oauthBusy === 'spotify'}
                          onClick={() => handleStartOAuth('spotify', 'Spotify')}
                          className="h-8 px-3 rounded-xl uz-primary-cta text-xs font-semibold cursor-pointer"
                        >
                          {oauthBusy === 'spotify' ? '...' : 'OAuth ulash'}
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => setShowTokenPanels((p) => ({ ...p, spotify: !p.spotify }))}
                        className="h-8 px-2.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs cursor-pointer"
                      >
                        Token
                      </button>
                    </div>
                  </div>

                  {showTokenPanels.spotify && (
                    <div className="flex gap-2 pt-2 border-t border-[var(--outline-variant)]">
                      <input
                        type="password"
                        value={spotifyToken}
                        onChange={(e) => setSpotifyToken(e.target.value)}
                        placeholder="Spotify OAuth token"
                        className="flex-1 h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                      />
                      <button
                        type="button"
                        onClick={saveManualTokens}
                        className="h-9 px-3 rounded-xl bg-[var(--surface-mid)] text-xs font-medium cursor-pointer"
                      >
                        Saqlash
                      </button>
                    </div>
                  )}

                  <button
                    type="button"
                    onClick={async () => {
                      setSpotifyLoading(true);
                      try {
                        const info = await fetchSpotifyPlayer();
                        setSpotifyInfo(info);
                      } catch (err) {
                        flash(false, err instanceof Error ? err.message : 'Spotify xatosi');
                      } finally {
                        setSpotifyLoading(false);
                      }
                    }}
                    className="h-8 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                  >
                    {spotifyLoading ? '...' : 'Hozirgi trek & pleylistlar'}
                  </button>

                  {spotifyInfo && (
                    <div className="text-xs space-y-1 bg-[var(--surface-low)] rounded-xl p-2.5">
                      <div className="font-medium">
                        {spotifyInfo.trackName
                          ? `${spotifyInfo.trackName} — ${spotifyInfo.artists}`
                          : 'Hozir trek ijro etilmayapti'}
                      </div>
                      {spotifyInfo.playlists.slice(0, 4).map((p) => (
                        <div key={p.id} className="text-[11px] text-[var(--text-secondary)]">
                          {p.name} ({p.tracksTotal} trek)
                        </div>
                      ))}
                    </div>
                  )}
                </div>

                {/* Telegram Bot Connector */}
                <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2.5">
                      <Send className="w-5 h-5 text-[#38D3D8]" />
                      <div>
                        <div className="font-semibold text-sm">Telegram (Bot API)</div>
                        <div className="text-xs text-[var(--text-secondary)]">
                          {tgBotToken
                            ? tgBotName
                              ? `@${tgBotName} faol`
                              : 'Bot token saqlangan'
                            : '@BotFather tokeni bilan ulang'}
                        </div>
                      </div>
                    </div>
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() =>
                          executeWebAppAction(
                            {
                              packageName: 'org.telegram.messenger',
                              appLabel: 'Telegram',
                              action: 'open',
                              target: tgChatId,
                              text: '',
                              title: '',
                            },
                            settings.blockedApps,
                          )
                        }
                        className="h-8 px-2.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs cursor-pointer"
                      >
                        Ilova
                      </button>
                      <button
                        type="button"
                        onClick={() => setShowTokenPanels((p) => ({ ...p, telegram: !p.telegram }))}
                        className="h-8 px-2.5 rounded-xl uz-primary-cta text-xs font-semibold cursor-pointer"
                      >
                        Sozlash
                      </button>
                    </div>
                  </div>

                  {showTokenPanels.telegram && (
                    <div className="space-y-2 pt-2 border-t border-[var(--outline-variant)]">
                      <input
                        type="password"
                        value={tgBotToken}
                        onChange={(e) => setTgBotToken(e.target.value)}
                        placeholder="@BotFather Bot Token (123456:ABC...)"
                        className="w-full h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                      />
                      <div className="flex gap-2">
                        <input
                          value={tgChatId}
                          onChange={(e) => setTgChatId(e.target.value)}
                          placeholder="Chat ID yoki @kanal_nomi"
                          className="flex-1 h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                        />
                        <button
                          type="button"
                          onClick={saveManualTokens}
                          className="h-9 px-3 rounded-xl bg-[var(--surface-mid)] text-xs font-medium cursor-pointer"
                        >
                          Saqlash
                        </button>
                      </div>
                    </div>
                  )}

                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      onClick={async () => {
                        saveManualTokens();
                        setTgLoading(true);
                        try {
                          const res = await fetchTelegramUpdates();
                          setTgBotName(res.botUsername);
                          setTgUpdates(res.updates);
                          flash(true, `@${res.botUsername} ulandi (${res.updates.length} ta xabar).`);
                        } catch (err) {
                          flash(false, err instanceof Error ? err.message : 'Telegram xatosi');
                        } finally {
                          setTgLoading(false);
                        }
                      }}
                      className="h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                    >
                      {tgLoading ? '...' : 'Xabarlarni o‘qish'}
                    </button>
                  </div>

                  {tgUpdates.length > 0 && (
                    <div className="space-y-1 max-h-36 overflow-y-auto">
                      {tgUpdates.slice(0, 5).map((u) => (
                        <button
                          key={u.updateId}
                          type="button"
                          onClick={() => setTgChatId(u.chatId)}
                          className="w-full text-left px-2.5 py-1.5 rounded-lg bg-[var(--surface-low)] hover:bg-[var(--surface-mid)] text-xs space-y-0.5 cursor-pointer"
                        >
                          <div className="flex items-center justify-between gap-2">
                            <span className="font-semibold truncate">{u.sender}</span>
                            <span className="font-mono-code text-[10px] text-[#38D3D8]">{u.chatId}</span>
                          </div>
                          <div className="text-[11px] text-[var(--text-secondary)] truncate">{u.text}</div>
                        </button>
                      ))}
                    </div>
                  )}

                  {tgBotToken && (
                    <div className="flex gap-2">
                      <input
                        value={tgMsgText}
                        onChange={(e) => setTgMsgText(e.target.value)}
                        placeholder="Telegram xabar matni..."
                        className="flex-1 h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
                      />
                      <button
                        type="button"
                        disabled={!tgMsgText.trim() || !tgChatId.trim()}
                        onClick={() => {
                          setConfirmState({
                            title: 'Telegram orqali yuborish',
                            description: `Chat (${tgChatId}) ga "${tgMsgText.slice(0, 60)}" xabari yuborilsinmi?`,
                            confirmLabel: 'Yuborish',
                            onConfirm: async () => {
                              saveManualTokens();
                              await sendTelegramMessage(tgChatId, tgMsgText);
                              setTgMsgText('');
                              flash(true, 'Telegram xabari yuborildi.');
                            },
                          });
                        }}
                        className="h-9 px-3 rounded-xl uz-primary-cta text-xs font-semibold inline-flex items-center gap-1 disabled:opacity-50 cursor-pointer"
                      >
                        <Send className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  )}
                </div>

                {/* Instagram Connector */}
                <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2.5">
                      <Instagram className="w-5 h-5 text-[#E09153]" />
                      <div>
                        <div className="font-semibold text-sm">Instagram (Graph API)</div>
                        <div className="text-xs text-[var(--text-secondary)]">
                          {igProfile?.username
                            ? `@${igProfile.username} · ${igProfile.mediaCount} post`
                            : igToken
                              ? 'Access token saqlangan'
                              : 'Business / Creator token yoki profil'}
                        </div>
                      </div>
                    </div>
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() =>
                          executeWebAppAction(
                            {
                              packageName: 'com.instagram.android',
                              appLabel: 'Instagram',
                              action: 'open',
                              target: igHandle,
                              text: '',
                              title: '',
                            },
                            settings.blockedApps,
                          )
                        }
                        className="h-8 px-2.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs cursor-pointer"
                      >
                        Ilova
                      </button>
                      <button
                        type="button"
                        onClick={() => setShowTokenPanels((p) => ({ ...p, instagram: !p.instagram }))}
                        className="h-8 px-2.5 rounded-xl uz-primary-cta text-xs font-semibold cursor-pointer"
                      >
                        Token
                      </button>
                    </div>
                  </div>

                  {showTokenPanels.instagram && (
                    <div className="space-y-2 pt-2 border-t border-[var(--outline-variant)]">
                      <input
                        type="password"
                        value={igToken}
                        onChange={(e) => setIgToken(e.target.value)}
                        placeholder="Instagram Graph Access Token"
                        className="w-full h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                      />
                      <div className="flex gap-2">
                        <input
                          value={igHandle}
                          onChange={(e) => setIgHandle(e.target.value)}
                          placeholder="Tez ochish uchun @username (ixtiyoriy)"
                          className="flex-1 h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
                        />
                        <button
                          type="button"
                          onClick={saveManualTokens}
                          className="h-9 px-3 rounded-xl bg-[var(--surface-mid)] text-xs font-medium cursor-pointer"
                        >
                          Saqlash
                        </button>
                      </div>
                    </div>
                  )}

                  <button
                    type="button"
                    onClick={async () => {
                      saveManualTokens();
                      setIgLoading(true);
                      try {
                        const data = await fetchInstagramProfile();
                        setIgProfile(data);
                        flash(true, `@${data.username} ma’lumotlari yuklandi.`);
                      } catch (err) {
                        flash(false, err instanceof Error ? err.message : 'Instagram xatosi');
                      } finally {
                        setIgLoading(false);
                      }
                    }}
                    className="h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
                  >
                    {igLoading ? '...' : 'Profil va postlarni yuklash'}
                  </button>

                  {igProfile && (
                    <div className="space-y-1 max-h-36 overflow-y-auto">
                      {igProfile.posts.slice(0, 4).map((p) => (
                        <a
                          key={p.id}
                          href={p.permalink || '#'}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="px-2.5 py-1.5 rounded-lg bg-[var(--surface-low)] hover:bg-[var(--surface-mid)] text-xs flex items-center justify-between gap-2"
                        >
                          <span className="truncate">{p.caption}</span>
                          <ExternalLink className="w-3 h-3 shrink-0 text-[var(--text-secondary)]" />
                        </a>
                      ))}
                    </div>
                  )}
                </div>

                {/* Extra connectors: Todoist, Trello, Dropbox, OneDrive, WhatsApp */}
                <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
                  <div className="flex items-center gap-2.5">
                    <HardDrive className="w-5 h-5 text-[#38D3D8]" />
                    <div>
                      <div className="font-semibold text-sm">Todoist, Trello, Dropbox, OneDrive, WhatsApp</div>
                      <div className="text-xs text-[var(--text-secondary)]">
                        Qo‘shimcha ulagichlar tokenlari — vazifalar, doskalar, bulut va xabarlar
                      </div>
                    </div>
                  </div>
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-2 pt-2 border-t border-[var(--outline-variant)]">
                    <input
                      type="password"
                      value={todoistToken}
                      onChange={(e) => setTodoistToken(e.target.value)}
                      placeholder="Todoist API token"
                      className="h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                    />
                    <input
                      type="password"
                      value={dropboxToken}
                      onChange={(e) => setDropboxToken(e.target.value)}
                      placeholder="Dropbox access token"
                      className="h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                    />
                    <input
                      type="password"
                      value={trelloKey}
                      onChange={(e) => setTrelloKey(e.target.value)}
                      placeholder="Trello API key"
                      className="h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                    />
                    <input
                      type="password"
                      value={trelloToken}
                      onChange={(e) => setTrelloToken(e.target.value)}
                      placeholder="Trello token"
                      className="h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                    />
                    <input
                      type="password"
                      value={onedriveToken}
                      onChange={(e) => setOnedriveToken(e.target.value)}
                      placeholder="OneDrive (Microsoft Graph) access token"
                      className="h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                    />
                    <input
                      type="password"
                      value={whatsappToken}
                      onChange={(e) => setWhatsappToken(e.target.value)}
                      placeholder="WhatsApp Business access token"
                      className="h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                    />
                    <input
                      value={whatsappPhoneId}
                      onChange={(e) => setWhatsappPhoneId(e.target.value)}
                      placeholder="WhatsApp Phone Number ID"
                      className="h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                    />
                    <button
                      type="button"
                      onClick={saveManualTokens}
                      className="h-9 px-3 rounded-xl uz-primary-cta text-xs font-semibold cursor-pointer"
                    >
                      Saqlash
                    </button>
                  </div>
                </div>
              </div>
            </section>
          )}

          {/* ==================== 3. AI PROVIDERS, SEARCH, VOICE & DEVICE ==================== */}
          {(category === 'ALL' || category === 'AI') && (
            <section className="space-y-4">
              <div>
                <h2 className="font-display font-semibold text-base">AI Modellari, Qidiruv, Ovoz va Qurilma</h2>
                <p className="text-xs text-[var(--text-secondary)]">
                  Barcha ulangan AI dvigatellari va qurilma ko‘priklarining yagona boshqaruvi
                </p>
              </div>

              <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                <ConnectorShortcutCard
                  icon={<Cpu className="w-5 h-5 text-[#8B7CFF]" />}
                  title="Asosiy va Zaxira AI Modellari"
                  status={
                    ApiConfigPolicy.isConfigUsable(aiConfig)
                      ? `${aiConfig.model} · ${extraModels.length} zaxira`
                      : 'API kalit kiritilmagan'
                  }
                  detail={aiConfig.baseUrl}
                  actionLabel="Sozlash"
                  onAction={() => navigate('settings')}
                />
                <ConnectorShortcutCard
                  icon={<Globe className="w-5 h-5 text-[#38D3D8]" />}
                  title="Tavily Web Qidiruv & Ovoz (TTS / STT)"
                  status={`${searchCfg.tavilyApiKey ? 'Tavily faol' : 'Tavily o‘chiq'} · Ovoz: ${voiceCfg.mode} · STT: ${sttCfg.mode}`}
                  detail="Real-vaqt veb qidiruv va ovozli sintez ulagichlari"
                  actionLabel="Sozlash"
                  onAction={() => navigate('settings')}
                />
                <ConnectorShortcutCard
                  icon={<Plug className="w-5 h-5 text-[#2DD4BF]" />}
                  title="Telefondagi Ilovalar"
                  status={`${settings.connectedApps.length} ta ilova faol · Avto-ishga tushirish ${settings.autoRunAppActions ? 'yoqilgan' : 'o‘chiq'}`}
                  detail="Telegram, WhatsApp, Maps, Gmail, YouTube va maxsus veb-ilovalar"
                  actionLabel="Boshqarish"
                  onAction={() => navigate('connected_apps')}
                />
                <ConnectorShortcutCard
                  icon={<FolderOpen className="w-5 h-5 text-[#E09153]" />}
                  title="Qurilma Fayllari va Rasmlar"
                  status={folderName ? `Ulangan jild: ${folderName}` : 'Fayllar va rasmlar ish maydoni'}
                  detail="Lokal papka, fayl o‘qish, tahrirlash va rasm tahlili"
                  actionLabel="Ochish"
                  onAction={() => navigate('device_files')}
                />
              </div>
            </section>
          )}

          {/* ==================== 4. CUSTOM WEBHOOK / REST / MCP CONNECTORS ==================== */}
          {(category === 'ALL' || category === 'CUSTOM') && (
            <section className="space-y-4">
              <div className="flex items-center justify-between gap-2">
                <div>
                  <h2 className="font-display font-semibold text-base">Maxsus Webhook va REST API Ulagichlar</h2>
                  <p className="text-xs text-[var(--text-secondary)]">
                    Shaxsiy server, n8n, Make, Zapier yoki istalgan tashqi API endpointni ulang
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setShowAddCustom(true)}
                  className="h-9 px-3.5 rounded-xl bg-[var(--surface)] border border-[var(--outline-variant)] text-xs font-medium inline-flex items-center gap-1.5 hover:border-[var(--accent)] cursor-pointer"
                >
                  <Plus className="w-3.5 h-3.5" />
                  <span>Qo‘shish</span>
                </button>
              </div>

              {customConnectors.length === 0 ? (
                <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-6 text-center space-y-2">
                  <Webhook className="w-7 h-7 mx-auto text-[#8B7CFF]" />
                  <div className="text-sm font-medium">Hali maxsus webhook ulagich qo‘shilmagan</div>
                  <p className="text-xs text-[var(--text-secondary)] max-w-md mx-auto">
                    n8n, Zapier, Telegram Bot API yoki shaxsiy REST endpointingizni qo‘shing — AI ularni chatdan
                    tasdiq bilan ishga tushira oladi.
                  </p>
                </div>
              ) : (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                  {customConnectors.map((conn) => (
                    <div
                      key={conn.id}
                      className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-2.5"
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <div className="font-semibold text-sm truncate">{conn.name}</div>
                          <div className="text-xs font-mono-code text-[var(--text-secondary)] truncate">
                            {conn.method} · {conn.url}
                          </div>
                        </div>
                        <button
                          type="button"
                          onClick={() => {
                            StorageService.deleteCustomConnector(conn.id);
                            setCustomConnectors(StorageService.getCustomConnectors());
                          }}
                          className="p-1.5 rounded-lg text-[var(--text-secondary)] hover:text-[#FF7A85] cursor-pointer"
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      </div>
                      {conn.description && (
                        <p className="text-xs text-[var(--text-secondary)]">{conn.description}</p>
                      )}
                      <div className="flex items-center justify-between gap-2 pt-1">
                        <span className="text-[11px] font-mono-code text-[var(--text-secondary)]">
                          {conn.lastStatus ? `Oxirgi holat: ${conn.lastStatus}` : 'Tayyor'}
                        </span>
                        <button
                          type="button"
                          onClick={() => {
                            const runTest = async () => {
                              const res = await runCustomWebhookConnector(conn.id);
                              setCustomConnectors(StorageService.getCustomConnectors());
                              flash(res.ok, `${conn.name}: HTTP ${res.status} — ${res.body.slice(0, 120)}`);
                            };
                            if (conn.method === 'POST') {
                              setConfirmState({
                                title: `${conn.name} webhookini ishga tushirish`,
                                description: `${conn.url} manziliga POST sinov so‘rovi yuborilsinmi?`,
                                confirmLabel: 'Yuborish',
                                onConfirm: runTest,
                              });
                            } else {
                              void runTest().catch((e) =>
                                flash(false, e instanceof Error ? e.message : 'Webhook xatosi'),
                              );
                            }
                          }}
                          className="h-8 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium hover:border-[var(--accent)] cursor-pointer"
                        >
                          Sinab ko‘rish
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </section>
          )}
        </div>
      </div>

      {/* Preview Modal */}
      {previewDoc && (
        <Modal title={previewDoc.title} onClose={() => setPreviewDoc(null)}>
          <pre className="max-h-96 overflow-y-auto whitespace-pre-wrap text-xs bg-[var(--surface-low)] border border-[var(--outline-variant)] rounded-2xl p-3 font-sans leading-relaxed">
            {previewDoc.body}
          </pre>
        </Modal>
      )}

      {/* Create Drive File Modal */}
      {showDriveCreate && (
        <Modal title="Google Drive’ga fayl yaratish" onClose={() => setShowDriveCreate(false)}>
          <div className="space-y-3">
            <input
              value={newDriveName}
              onChange={(e) => setNewDriveName(e.target.value)}
              placeholder="Fayl nomi (masalan: eslatma.txt)"
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
            />
            <textarea
              value={newDriveContent}
              onChange={(e) => setNewDriveContent(e.target.value)}
              rows={5}
              placeholder="Fayl mazmuni..."
              className="w-full p-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
            />
            <button
              type="button"
              disabled={!newDriveName.trim() || !newDriveContent.trim()}
              onClick={() => {
                setShowDriveCreate(false);
                setConfirmState({
                  title: 'Google Drive’ga fayl saqlash',
                  description: `"${newDriveName.trim()}" fayli Google Drive’ingizga yaratilsinmi?`,
                  confirmLabel: 'Saqlash',
                  onConfirm: async () => {
                    await createDriveFile(newDriveName.trim(), newDriveContent.trim());
                    setNewDriveName('');
                    setNewDriveContent('');
                    await loadDrive();
                    flash(true, 'Fayl Google Drive’ga saqlandi.');
                  },
                });
              }}
              className="w-full h-10 rounded-xl uz-primary-cta text-xs font-semibold disabled:opacity-50 cursor-pointer"
            >
              Saqlash
            </button>
          </div>
        </Modal>
      )}

      {/* Compose Gmail Modal */}
      {showGmailCompose && (
        <Modal title="Gmail orqali xat yuborish" onClose={() => setShowGmailCompose(false)}>
          <div className="space-y-3">
            <input
              value={mailTo}
              onChange={(e) => setMailTo(e.target.value)}
              placeholder="Kimga (email)"
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
            />
            <input
              value={mailSubject}
              onChange={(e) => setMailSubject(e.target.value)}
              placeholder="Mavzu"
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
            />
            <textarea
              value={mailBody}
              onChange={(e) => setMailBody(e.target.value)}
              rows={4}
              placeholder="Xat matni..."
              className="w-full p-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
            />
            <button
              type="button"
              disabled={!mailTo.trim() || !mailBody.trim()}
              onClick={() => {
                setShowGmailCompose(false);
                setConfirmState({
                  title: 'Gmail xatini yuborish',
                  description: `${mailTo.trim()} manziliga "${mailSubject.trim() || 'Mavzusiz'}" xati yuborilsinmi?`,
                  confirmLabel: 'Yuborish',
                  onConfirm: async () => {
                    await sendGmailMessage(mailTo.trim(), mailSubject.trim() || 'UzAssistent xabari', mailBody.trim());
                    setMailTo('');
                    setMailSubject('');
                    setMailBody('');
                    flash(true, 'Gmail xati yuborildi.');
                  },
                });
              }}
              className="w-full h-10 rounded-xl uz-primary-cta text-xs font-semibold disabled:opacity-50 cursor-pointer"
            >
              Yuborishga tayyorlash
            </button>
          </div>
        </Modal>
      )}

      {/* Create Calendar Event Modal */}
      {showCalCreate && (
        <Modal title="Google Calendar tadbiri" onClose={() => setShowCalCreate(false)}>
          <div className="space-y-3">
            <input
              value={calSummary}
              onChange={(e) => setCalSummary(e.target.value)}
              placeholder="Tadbir nomi"
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
            />
            <input
              type="datetime-local"
              value={calStart}
              onChange={(e) => setCalStart(e.target.value)}
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
            />
            <button
              type="button"
              disabled={!calSummary.trim()}
              onClick={() => {
                setShowCalCreate(false);
                setConfirmState({
                  title: 'Calendar tadbirini qo‘shish',
                  description: `"${calSummary.trim()}" tadbiri Google Calendar’ga qo‘shilsinmi?`,
                  confirmLabel: 'Qo‘shish',
                  onConfirm: async () => {
                    await createCalendarEvent({
                      summary: calSummary.trim(),
                      startIso: calStart ? new Date(calStart).toISOString() : new Date(Date.now() + 3_600_000).toISOString(),
                    });
                    setCalSummary('');
                    setCalStart('');
                    await loadCalendar();
                    flash(true, 'Tadbir Google Calendar’ga qo‘shildi.');
                  },
                });
              }}
              className="w-full h-10 rounded-xl uz-primary-cta text-xs font-semibold disabled:opacity-50 cursor-pointer"
            >
              Qo‘shish
            </button>
          </div>
        </Modal>
      )}

      {/* Create Google Doc Modal */}
      {showDocsCreate && (
        <Modal title="Yangi Google Docs hujjati" onClose={() => setShowDocsCreate(false)}>
          <div className="space-y-3">
            <input
              value={newDocTitle}
              onChange={(e) => setNewDocTitle(e.target.value)}
              placeholder="Hujjat sarlavhasi"
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
            />
            <textarea
              value={newDocBody}
              onChange={(e) => setNewDocBody(e.target.value)}
              rows={5}
              placeholder="Hujjat matni..."
              className="w-full p-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
            />
            <button
              type="button"
              disabled={!newDocTitle.trim()}
              onClick={() => {
                setShowDocsCreate(false);
                setConfirmState({
                  title: 'Google Docs yaratish',
                  description: `"${newDocTitle.trim()}" nomli Google Docs hujjati yaratilsinmi?`,
                  confirmLabel: 'Yaratish',
                  onConfirm: async () => {
                    const doc = await createGoogleDoc(newDocTitle.trim(), newDocBody.trim());
                    setDocOrSheetId(doc.documentId);
                    setNewDocTitle('');
                    setNewDocBody('');
                    flash(true, `Google Doc yaratildi (ID: ${doc.documentId}).`);
                  },
                });
              }}
              className="w-full h-10 rounded-xl uz-primary-cta text-xs font-semibold disabled:opacity-50 cursor-pointer"
            >
              Yaratish
            </button>
          </div>
        </Modal>
      )}

      {/* Add Custom Webhook Modal */}
      {showAddCustom && (
        <Modal title="Maxsus Webhook / REST Ulagich" onClose={() => setShowAddCustom(false)}>
          <div className="space-y-3">
            <input
              value={customName}
              onChange={(e) => setCustomName(e.target.value)}
              placeholder="Nomi (masalan: n8n Hisobot)"
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
            />
            <div className="flex gap-2">
              <select
                value={customMethod}
                onChange={(e) => setCustomMethod(e.target.value === 'GET' ? 'GET' : 'POST')}
                className="h-10 px-2.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
              >
                <option value="POST">POST</option>
                <option value="GET">GET</option>
              </select>
              <input
                value={customUrl}
                onChange={(e) => setCustomUrl(e.target.value)}
                placeholder="https://example.com/webhook"
                className="flex-1 h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
              />
            </div>
            <input
              type="password"
              value={customAuth}
              onChange={(e) => setCustomAuth(e.target.value)}
              placeholder="Authorization header (ixtiyoriy: Bearer ...)"
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
            />
            <input
              value={customDesc}
              onChange={(e) => setCustomDesc(e.target.value)}
              placeholder="Qisqa izoh (AI qachon ishlatishini bilishi uchun)"
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
            />
            <button
              type="button"
              disabled={!customName.trim() || !customUrl.trim()}
              onClick={() => {
                StorageService.saveCustomConnector({
                  id: crypto.randomUUID(),
                  name: customName.trim(),
                  description: customDesc.trim(),
                  url: customUrl.trim(),
                  method: customMethod,
                  authHeader: customAuth.trim(),
                  enabled: true,
                });
                setCustomConnectors(StorageService.getCustomConnectors());
                setCustomName('');
                setCustomUrl('');
                setCustomAuth('');
                setCustomDesc('');
                setShowAddCustom(false);
                flash(true, 'Maxsus ulagich saqlandi.');
              }}
              className="w-full h-10 rounded-xl uz-primary-cta text-xs font-semibold disabled:opacity-50 cursor-pointer"
            >
              Saqlash
            </button>
          </div>
        </Modal>
      )}

      {/* Mandatory User Confirmation Dialog for Mutating Connector Operations */}
      {confirmState && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="w-full max-w-md rounded-3xl bg-[var(--surface)] border border-[#E09153]/60 p-5 space-y-4">
            <div className="flex items-start gap-3">
              <div className="w-10 h-10 rounded-2xl bg-[#E09153]/15 text-[#E09153] flex items-center justify-center shrink-0">
                <ShieldAlert className="w-5 h-5" />
              </div>
              <div className="space-y-1">
                <h3 className="font-display font-semibold text-base">{confirmState.title}</h3>
                <p className="text-xs text-[var(--text-secondary)] leading-relaxed">
                  {confirmState.description}
                </p>
              </div>
            </div>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                disabled={confirmBusy}
                onClick={() => setConfirmState(null)}
                className="h-10 px-4 rounded-xl border border-[var(--outline-variant)] text-xs font-medium cursor-pointer"
              >
                Bekor qilish
              </button>
              <button
                type="button"
                disabled={confirmBusy}
                onClick={runConfirmed}
                className="h-10 px-4 rounded-xl uz-primary-cta text-xs font-semibold cursor-pointer disabled:opacity-60"
              >
                {confirmBusy ? 'Bajarilmoqda...' : confirmState.confirmLabel}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

const ConnectorShortcutCard: React.FC<{
  icon: React.ReactNode;
  title: string;
  status: string;
  detail: string;
  actionLabel: string;
  onAction: () => void;
}> = ({ icon, title, status, detail, actionLabel, onAction }) => (
  <div className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 flex items-center justify-between gap-3">
    <div className="flex items-start gap-3 min-w-0">
      <div className="w-10 h-10 rounded-2xl bg-[var(--surface-low)] border border-[var(--outline-variant)] flex items-center justify-center shrink-0">
        {icon}
      </div>
      <div className="min-w-0 space-y-0.5">
        <div className="font-semibold text-sm truncate">{title}</div>
        <div className="text-xs text-[var(--text-primary)] truncate">{status}</div>
        <div className="text-[11px] text-[var(--text-secondary)] truncate">{detail}</div>
      </div>
    </div>
    <button
      type="button"
      onClick={onAction}
      className="h-9 px-3.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium hover:border-[var(--accent)] whitespace-nowrap shrink-0 cursor-pointer"
    >
      {actionLabel}
    </button>
  </div>
);

const Modal: React.FC<{ title: string; onClose: () => void; children: React.ReactNode }> = ({
  title,
  onClose,
  children,
}) => (
  <div className="fixed inset-0 z-50 bg-black/65 flex items-end sm:items-center justify-center p-4" onClick={onClose}>
    <div
      className="w-full max-w-lg rounded-3xl bg-[var(--surface)] border border-[var(--outline)] p-5 space-y-3"
      onClick={(e) => e.stopPropagation()}
    >
      <div className="flex items-center justify-between gap-2">
        <h3 className="font-display font-semibold text-base truncate">{title}</h3>
        <button type="button" onClick={onClose} className="p-1.5 rounded-lg hover:bg-[var(--surface-mid)] cursor-pointer">
          <X className="w-4 h-4" />
        </button>
      </div>
      {children}
    </div>
  </div>
);
