import type { CloudSyncMeta, OAuthConnectorId } from '../types/models';
import {
  createDriveFile,
  getGoogleWorkspaceState,
  listDriveFiles,
  readDriveFileText,
} from './googleWorkspace';
import { isDirectServerlessRuntime } from './telegramMiniApp';
import { StorageService } from './storage';

export function getBackendBaseUrl(): string {
  const configured = (StorageService.getSettings().backendUrl || '').trim().replace(/\/+$/, '');
  if (configured) {
    try {
      const parsed = new URL(configured);
      if (parsed.protocol === 'https:' || (parsed.protocol === 'http:' && parsed.hostname === 'localhost')) {
        return parsed.origin;
      }
    } catch {
      // ignore invalid URL
    }
  }
  return '';
}

function apiUrl(path: string): string {
  const base = getBackendBaseUrl();
  if (base) return `${base}${path}`;
  return path;
}

export interface OAuthStatusResponse {
  providers: Record<OAuthConnectorId, { connected: boolean; workspace?: string }>;
  secretConfigured: Record<OAuthConnectorId, boolean>;
  redirectUri: string;
}

const DEFAULT_STATUS: OAuthStatusResponse = {
  providers: {
    github: { connected: false },
    notion: { connected: false },
    slack: { connected: false },
    spotify: { connected: false },
  },
  secretConfigured: {
    github: false,
    notion: false,
    slack: false,
    spotify: false,
  },
  redirectUri: typeof window !== 'undefined' ? `${window.location.origin}/auth/callback` : '',
};

let cachedOAuthStatus: OAuthStatusResponse = DEFAULT_STATUS;
const statusListeners = new Set<() => void>();

export function subscribeConnectorsStatus(fn: () => void): () => void {
  statusListeners.add(fn);
  return () => statusListeners.delete(fn);
}

function notifyStatus() {
  statusListeners.forEach((fn) => fn());
}

export function getCachedOAuthStatus(): OAuthStatusResponse {
  return cachedOAuthStatus;
}

export async function refreshOAuthStatus(): Promise<OAuthStatusResponse> {
  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    return cachedOAuthStatus;
  }
  try {
    const res = await fetch(apiUrl('/api/oauth/status'), { credentials: 'include' });
    if (res.ok) {
      cachedOAuthStatus = (await res.json()) as OAuthStatusResponse;
      notifyStatus();
    }
  } catch {
    // ignore offline status errors
  }
  return cachedOAuthStatus;
}

export function startOAuthPopup(
  provider: OAuthConnectorId,
  onSuccess: () => void,
  onError: (msg: string, meta?: { needsSecrets?: boolean; redirectUri?: string; requiredEnv?: string[] }) => void,
): () => void {
  let popup: Window | null = null;
  let pollTimer: number | null = null;
  let closed = false;

  const cleanup = () => {
    if (pollTimer !== null) {
      window.clearInterval(pollTimer);
      pollTimer = null;
    }
    window.removeEventListener('message', handleMessage);
  };

  const expectedPopupOrigin = getBackendBaseUrl() || window.location.origin;

  const handleMessage = (event: MessageEvent) => {
    if (event.origin !== expectedPopupOrigin && event.origin !== window.location.origin) return;
    if (!popup || event.source !== popup) return;
    if (event.data?.type === 'OAUTH_AUTH_SUCCESS') {
      cleanup();
      popup = null;
      void refreshOAuthStatus().then(onSuccess);
    } else if (event.data?.type === 'OAUTH_AUTH_ERROR') {
      cleanup();
      popup = null;
      onError(String(event.data.error || 'Ulanish bekor qilindi'));
    }
  };

  window.addEventListener('message', handleMessage);

  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    cleanup();
    onError(
      'Serversiz rejimda (APK / Telegram Mini App) "Token" orqali ulaning — alohida server shart emas.',
    );
    return () => {
      closed = true;
    };
  }

  // Open blank popup immediately inside click gesture if possible, or fetch then open
  fetch(apiUrl(`/api/oauth/${provider}/url`), { credentials: 'include' })
    .then(async (resp) => {
      const data = (await resp.json()) as {
        url?: string;
        error?: string;
        needsSecrets?: boolean;
        redirectUri?: string;
        requiredEnv?: string[];
      };
      if (!resp.ok || !data.url) {
        cleanup();
        onError(data.error || 'OAuth URL olinmadi', {
          needsSecrets: data.needsSecrets,
          redirectUri: data.redirectUri,
          requiredEnv: data.requiredEnv,
        });
        return;
      }
      if (closed) return;
      const opened = window.open(data.url, `oauth_${provider}`, 'width=600,height=720');
      if (!opened) {
        cleanup();
        onError('Brauzerda qalqib chiquvchi oynalarga (Pop-up) ruxsat bering.');
        return;
      }
      popup = opened;
      pollTimer = window.setInterval(async () => {
        if (!popup || !popup.closed) return;
        cleanup();
        popup = null;
        const latest = await refreshOAuthStatus();
        if (latest.providers[provider]?.connected) {
          onSuccess();
        }
      }, 500);
    })
    .catch((err) => {
      cleanup();
      onError(err instanceof Error ? err.message : 'Tarmoq xatosi');
    });

  return () => {
    closed = true;
    cleanup();
  };
}

export async function disconnectOAuthProvider(provider: OAuthConnectorId): Promise<void> {
  await fetch(apiUrl(`/api/oauth/${provider}/logout`), {
    method: 'POST',
    credentials: 'include',
  });
  await refreshOAuthStatus();
}

export async function fetchGitHubRepos(username = ''): Promise<Array<Record<string, unknown>>> {
  const gh = StorageService.getGitHubConfig();
  const q = username.trim() || gh.defaultUsername.trim();

  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    const headers: Record<string, string> = { Accept: 'application/vnd.github+json' };
    if (gh.token.trim()) headers['Authorization'] = `Bearer ${gh.token.trim()}`;
    const directUrl = q
      ? `https://api.github.com/users/${encodeURIComponent(q)}/repos?per_page=15&sort=updated`
      : gh.token.trim()
        ? 'https://api.github.com/user/repos?per_page=15&sort=updated'
        : '';
    if (!directUrl) throw new Error('GitHub token yoki username kiriting.');
    const resp = await fetch(directUrl, { headers });
    const data = await resp.json();
    if (!resp.ok) throw new Error(data.message || `GitHub HTTP ${resp.status}`);
    return Array.isArray(data) ? data : [];
  }

  const headers: Record<string, string> = {};
  if (gh.token.trim()) headers['x-connector-token'] = gh.token.trim();
  const url = q ? `/api/connectors/github/repos?username=${encodeURIComponent(q)}` : '/api/connectors/github/repos';
  const resp = await fetch(apiUrl(url), { credentials: 'include', headers });
  const data = await resp.json();
  if (!resp.ok) throw new Error(data.error || `GitHub HTTP ${resp.status}`);
  return Array.isArray(data) ? data : [];
}

export async function fetchGitHubFile(repo: string, filePath: string): Promise<string> {
  const gh = StorageService.getGitHubConfig();

  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    const headers: Record<string, string> = { Accept: 'application/vnd.github+json' };
    if (gh.token.trim()) headers['Authorization'] = `Bearer ${gh.token.trim()}`;
    const cleanPath = filePath.replace(/^\/+/, '');
    const resp = await fetch(`https://api.github.com/repos/${repo}/contents/${cleanPath}`, { headers });
    const data = await resp.json();
    if (!resp.ok) throw new Error(data.message || `GitHub HTTP ${resp.status}`);
    return data.content ? atob(String(data.content).replace(/\n/g, '')).slice(0, 6000) : '';
  }

  const headers: Record<string, string> = {};
  if (gh.token.trim()) headers['x-connector-token'] = gh.token.trim();
  const resp = await fetch(
    apiUrl(`/api/connectors/github/file?repo=${encodeURIComponent(repo)}&path=${encodeURIComponent(filePath)}`),
    { credentials: 'include', headers },
  );
  const data = await resp.json();
  if (!resp.ok) throw new Error(data.error || `GitHub HTTP ${resp.status}`);
  return data.content ? atob(String(data.content).replace(/\n/g, '')).slice(0, 6000) : '';
}

export async function fetchGitHubRepoTree(repo: string): Promise<Array<{ path: string; size: number }>> {
  const cleanRepo = repo.trim();
  if (!/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(cleanRepo)) {
    throw new Error('Repo formati owner/name ko‘rinishida bo‘lishi kerak.');
  }
  const gh = StorageService.getGitHubConfig();

  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    const headers: Record<string, string> = { Accept: 'application/vnd.github+json' };
    if (gh.token.trim()) headers['Authorization'] = `Bearer ${gh.token.trim()}`;
    const resp = await fetch(`https://api.github.com/repos/${cleanRepo}/git/trees/HEAD?recursive=1`, { headers });
    const data = (await resp.json()) as {
      tree?: Array<{ path?: string; type?: string; size?: number }>;
      message?: string;
    };
    if (!resp.ok) throw new Error(data.message || `GitHub HTTP ${resp.status}`);
    return Array.isArray(data.tree)
      ? data.tree
          .filter((item) => item.type === 'blob' && typeof item.path === 'string')
          .slice(0, 400)
          .map((item) => ({ path: String(item.path), size: Number(item.size || 0) }))
      : [];
  }

  const headers: Record<string, string> = {};
  if (gh.token.trim()) headers['x-connector-token'] = gh.token.trim();
  const resp = await fetch(
    apiUrl(`/api/connectors/github/tree?repo=${encodeURIComponent(cleanRepo)}`),
    { credentials: 'include', headers },
  );
  const data = (await resp.json()) as {
    files?: Array<{ path: string; size: number }>;
    error?: string;
  };
  if (!resp.ok) throw new Error(data.error || `GitHub HTTP ${resp.status}`);
  return Array.isArray(data.files) ? data.files : [];
}

export async function searchNotionPages(query: string): Promise<Array<{ id: string; title: string; url: string; object: string }>> {
  const manual = StorageService.getManualConnectorTokens();
  let results: Array<Record<string, unknown>> = [];

  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    if (!manual.notionToken.trim()) {
      throw new Error('Notion Integration Token kiriting.');
    }
    try {
      const resp = await fetch('https://api.notion.com/v1/search', {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${manual.notionToken.trim()}`,
          'Notion-Version': '2022-06-28',
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({ query: query || undefined, page_size: 12 }),
      });
      const data = (await resp.json()) as { results?: Array<Record<string, unknown>>; message?: string };
      if (!resp.ok) throw new Error(data.message || `Notion HTTP ${resp.status}`);
      results = Array.isArray(data.results) ? data.results : [];
    } catch (err) {
      const msg = err instanceof Error ? err.message : '';
      if (/failed to fetch|cors|networkerror/i.test(msg)) {
        throw new Error('Brauzer CORS cheklovi Notion API’ni blokladi. Notion’ni Telegram/brauzerda ochish yoki APK orqali ishlatib ko‘ring.');
      }
      throw err;
    }
  } else {
    const headers: Record<string, string> = { 'Content-Type': 'application/json' };
    if (manual.notionToken.trim()) headers['x-connector-token'] = manual.notionToken.trim();
    const resp = await fetch(apiUrl('/api/connectors/notion/search'), {
      method: 'POST',
      credentials: 'include',
      headers,
      body: JSON.stringify({ query }),
    });
    const data = await resp.json();
    if (!resp.ok) throw new Error(data.error || `Notion HTTP ${resp.status}`);
    results = Array.isArray(data.results) ? data.results : [];
  }

  return results.map((item: Record<string, unknown>) => {
    const props = (item['properties'] as Record<string, unknown> | undefined) || {};
    let title = 'Notion sahifasi';
    for (const v of Object.values(props)) {
      const prop = v as { title?: Array<{ plain_text?: string }> };
      if (Array.isArray(prop?.title) && prop.title[0]?.plain_text) {
        title = prop.title.map((t) => t.plain_text || '').join('');
        break;
      }
    }
    const titleArr = item['title'] as Array<{ plain_text?: string }> | undefined;
    if (Array.isArray(titleArr) && titleArr[0]?.plain_text) {
      title = titleArr.map((t) => t.plain_text || '').join('');
    }
    return {
      id: String(item['id'] || ''),
      title,
      url: String(item['url'] || ''),
      object: String(item['object'] || 'page'),
    };
  });
}

export async function listSlackChannels(): Promise<Array<{ id: string; name: string; is_private?: boolean }>> {
  const manual = StorageService.getManualConnectorTokens();
  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    if (!manual.slackToken.trim()) {
      throw new Error('Slack Bot/User Token (xoxb-…) kiriting.');
    }
    try {
      const resp = await fetch(
        'https://slack.com/api/conversations.list?types=public_channel,private_channel&limit=25',
        { headers: { Authorization: `Bearer ${manual.slackToken.trim()}` } },
      );
      const data = (await resp.json()) as {
        ok?: boolean;
        error?: string;
        channels?: Array<{ id: string; name: string; is_private?: boolean }>;
      };
      if (!resp.ok || data.ok === false) throw new Error(data.error || `Slack HTTP ${resp.status}`);
      return Array.isArray(data.channels) ? data.channels : [];
    } catch (err) {
      const msg = err instanceof Error ? err.message : '';
      if (/failed to fetch|cors|networkerror/i.test(msg)) {
        throw new Error('Slack Web API brauzer CORS chekloviga uchradi. APK yoki Webhook orqali xabar yuborishingiz mumkin.');
      }
      throw err;
    }
  }

  const headers: Record<string, string> = {};
  if (manual.slackToken.trim()) headers['x-connector-token'] = manual.slackToken.trim();
  const resp = await fetch(apiUrl('/api/connectors/slack/channels'), { credentials: 'include', headers });
  const data = await resp.json();
  if (!resp.ok || data.ok === false) throw new Error(data.error || `Slack HTTP ${resp.status}`);
  return Array.isArray(data.channels) ? data.channels : [];
}

export async function sendSlackMessage(channel: string, text: string): Promise<void> {
  const manual = StorageService.getManualConnectorTokens();
  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    if (!manual.slackToken.trim()) {
      throw new Error('Slack Bot/User Token (xoxb-…) kiriting.');
    }
    try {
      const resp = await fetch('https://slack.com/api/chat.postMessage', {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${manual.slackToken.trim()}`,
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({ channel, text }),
      });
      const data = (await resp.json()) as { ok?: boolean; error?: string };
      if (!resp.ok || data.ok === false) throw new Error(data.error || `Slack HTTP ${resp.status}`);
      return;
    } catch (err) {
      const msg = err instanceof Error ? err.message : '';
      if (/failed to fetch|cors|networkerror/i.test(msg)) {
        throw new Error('Slack CORS chekloviga uchradi. Slack Incoming Webhook URL’ni Custom Webhook bo‘limiga qo‘shing — serversiz ham ishlaydi.');
      }
      throw err;
    }
  }

  const headers: Record<string, string> = { 'Content-Type': 'application/json' };
  if (manual.slackToken.trim()) headers['x-connector-token'] = manual.slackToken.trim();
  const resp = await fetch(apiUrl('/api/connectors/slack/message'), {
    method: 'POST',
    credentials: 'include',
    headers,
    body: JSON.stringify({ channel, text }),
  });
  const data = await resp.json();
  if (!resp.ok || data.ok === false) throw new Error(data.error || `Slack HTTP ${resp.status}`);
}

export async function fetchSpotifyPlayer(): Promise<{
  trackName?: string;
  artists?: string;
  isPlaying?: boolean;
  playlists: Array<{ id: string; name: string; tracksTotal: number }>;
}> {
  const manual = StorageService.getManualConnectorTokens();
  let data: {
    nowPlaying?: { item?: { name?: string; artists?: Array<{ name?: string }> }; is_playing?: boolean };
    playlists?: { items?: Array<Record<string, unknown>> };
    error?: string;
  };

  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    const token = manual.spotifyToken.trim();
    if (!token) throw new Error('Spotify Access Token kiriting.');
    const headers = { Authorization: `Bearer ${token}` };
    const [nowResp, plResp] = await Promise.all([
      fetch('https://api.spotify.com/v1/me/player/currently-playing', { headers }),
      fetch('https://api.spotify.com/v1/me/playlists?limit=10', { headers }),
    ]);
    if (nowResp.status === 401 || plResp.status === 401) {
      throw new Error('Spotify token yaroqsiz yoki muddati tugagan (401).');
    }
    const nowPlaying = nowResp.status === 200 ? await nowResp.json() : undefined;
    const playlists = plResp.ok ? await plResp.json() : { items: [] };
    data = { nowPlaying, playlists };
  } else {
    const headers: Record<string, string> = {};
    if (manual.spotifyToken.trim()) headers['x-connector-token'] = manual.spotifyToken.trim();
    const resp = await fetch(apiUrl('/api/connectors/spotify/player'), { credentials: 'include', headers });
    data = await resp.json();
    if (!resp.ok) throw new Error(data.error || `Spotify HTTP ${resp.status}`);
  }

  const item = data.nowPlaying?.item;
  const playlists = Array.isArray(data.playlists?.items)
    ? data.playlists.items.map((p: Record<string, unknown>) => ({
        id: String(p['id'] || ''),
        name: String(p['name'] || 'Playlist'),
        tracksTotal: Number((p['tracks'] as Record<string, unknown> | undefined)?.['total'] || 0),
      }))
    : [];
  return {
    trackName: item?.name,
    artists: Array.isArray(item?.artists)
      ? item.artists.map((a: { name?: string }) => a.name).filter(Boolean).join(', ')
      : undefined,
    isPlaying: Boolean(data.nowPlaying?.is_playing),
    playlists,
  };
}

export async function runCustomWebhookConnector(
  connectorIdOrName: string,
  payload?: unknown,
): Promise<{ ok: boolean; status: number; body: string; name: string }> {
  const list = StorageService.getCustomConnectors();
  const conn = list.find(
    (c) =>
      c.id === connectorIdOrName ||
      c.name.toLowerCase() === connectorIdOrName.toLowerCase() ||
      c.name.toLowerCase().includes(connectorIdOrName.toLowerCase()),
  );
  if (!conn) {
    throw new Error(`"${connectorIdOrName}" nomli maxsus ulagich topilmadi.`);
  }

  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    const headers: Record<string, string> = {};
    if (conn.method === 'POST') headers['Content-Type'] = 'application/json';
    if (conn.authHeader?.trim()) headers['Authorization'] = conn.authHeader.trim();
    const resp = await fetch(conn.url, {
      method: conn.method,
      headers,
      body: conn.method === 'POST' ? JSON.stringify(payload ?? { source: 'UzAssistent', connector: conn.name }) : undefined,
    });
    const body = (await resp.text().catch(() => '')).slice(0, 1200);
    StorageService.saveCustomConnector({
      ...conn,
      lastTestedAt: Date.now(),
      lastStatus: `HTTP ${resp.status}`,
    });
    return { ok: resp.ok, status: resp.status, body, name: conn.name };
  }

  const resp = await fetch(apiUrl('/api/connectors/webhook'), {
    method: 'POST',
    credentials: 'include',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      url: conn.url,
      method: conn.method,
      authHeader: conn.authHeader,
      payload: payload ?? { source: 'UzAssistent', connector: conn.name },
    }),
  });
  const data = await resp.json();
  if (!resp.ok) throw new Error(data.error || `Webhook HTTP ${resp.status}`);
  StorageService.saveCustomConnector({
    ...conn,
    lastTestedAt: Date.now(),
    lastStatus: `HTTP ${data.status}`,
  });
  return { ...data, name: conn.name };
}

export interface TelegramUpdateItem {
  updateId: number;
  chatId: string;
  sender: string;
  text: string;
  date: number;
}

export async function fetchTelegramUpdates(): Promise<{
  botUsername: string;
  botName: string;
  updates: TelegramUpdateItem[];
}> {
  const token = StorageService.getManualConnectorTokens().telegramBotToken.trim();
  if (!token) throw new Error('Telegram Bot token kiritilmagan (@BotFather orqali oling).');

  let rawBot: Record<string, unknown> = {};
  let rawUpdates: Array<Record<string, unknown>> = [];

  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    const [meResp, updResp] = await Promise.all([
      fetch(`https://api.telegram.org/bot${token}/getMe`),
      fetch(`https://api.telegram.org/bot${token}/getUpdates?limit=12`),
    ]);
    const meJson = (await meResp.json()) as Record<string, unknown>;
    const updJson = (await updResp.json()) as Record<string, unknown>;
    if (!meResp.ok || meJson['ok'] === false) {
      throw new Error(String(meJson['description'] || 'Telegram Bot xatosi'));
    }
    rawBot = (meJson['result'] as Record<string, unknown>) || {};
    rawUpdates = Array.isArray(updJson['result']) ? (updJson['result'] as Array<Record<string, unknown>>) : [];
  } else {
    const resp = await fetch(apiUrl('/api/connectors/telegram/updates'), {
      headers: { 'x-connector-token': token },
    });
    const data = (await resp.json()) as {
      error?: string;
      bot?: Record<string, unknown>;
      updates?: Array<Record<string, unknown>>;
    };
    if (!resp.ok) throw new Error(data.error || `Telegram HTTP ${resp.status}`);
    rawBot = data.bot || {};
    rawUpdates = Array.isArray(data.updates) ? data.updates : [];
  }

  const updates: TelegramUpdateItem[] = rawUpdates.map((u) => {
    const msg = ((u['message'] || u['channel_post']) as Record<string, unknown> | undefined) || {};
    const chat = (msg['chat'] as Record<string, unknown> | undefined) || {};
    const from = (msg['from'] as Record<string, unknown> | undefined) || {};
    const senderName =
      [from['first_name'], from['last_name']].filter(Boolean).join(' ') ||
      String(from['username'] || chat['title'] || chat['username'] || 'Foydalanuvchi');
    return {
      updateId: Number(u['update_id'] || 0),
      chatId: String(chat['id'] || ''),
      sender: senderName,
      text: String(msg['text'] || msg['caption'] || '[Media xabar]'),
      date: Number(msg['date'] || 0) * 1000,
    };
  });

  return {
    botUsername: String(rawBot['username'] || ''),
    botName: String(rawBot['first_name'] || 'Telegram Bot'),
    updates: updates.reverse(),
  };
}

export async function sendTelegramMessage(chatId: string, text: string): Promise<void> {
  const manual = StorageService.getManualConnectorTokens();
  const token = manual.telegramBotToken.trim();
  const targetChat = (chatId || manual.telegramDefaultChatId).trim();
  if (!token) throw new Error('Telegram Bot token kiritilmagan.');
  if (!targetChat) throw new Error('Telegram Chat ID yoki @kanal nomi kerak.');

  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    const resp = await fetch(`https://api.telegram.org/bot${token}/sendMessage`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ chat_id: targetChat, text }),
    });
    const data = (await resp.json()) as Record<string, unknown>;
    if (!resp.ok || data['ok'] === false) {
      throw new Error(String(data['description'] || 'Telegram xabar yuborilmadi'));
    }
    return;
  }

  const resp = await fetch(apiUrl('/api/connectors/telegram/send'), {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'x-connector-token': token,
    },
    body: JSON.stringify({ chatId: targetChat, text }),
  });
  const data = (await resp.json()) as { error?: string };
  if (!resp.ok) throw new Error(data.error || `Telegram HTTP ${resp.status}`);
}

export interface InstagramProfileData {
  id: string;
  username: string;
  accountType: string;
  mediaCount: number;
  posts: Array<{
    id: string;
    caption: string;
    mediaType: string;
    permalink: string;
    timestamp: string;
  }>;
}

export async function fetchInstagramProfile(): Promise<InstagramProfileData> {
  const token = StorageService.getManualConnectorTokens().instagramToken.trim();
  if (!token) throw new Error('Instagram Graph Access Token kiritilmagan.');

  let profileObj: Record<string, unknown> = {};
  let mediaArr: Array<Record<string, unknown>> = [];

  if (isDirectServerlessRuntime() && !getBackendBaseUrl()) {
    const meParams = new URLSearchParams({
      fields: 'id,username,account_type,media_count',
      access_token: token,
    });
    const mediaParams = new URLSearchParams({
      fields: 'id,caption,media_type,permalink,timestamp',
      limit: '8',
      access_token: token,
    });
    const [meResp, mediaResp] = await Promise.all([
      fetch(`https://graph.instagram.com/me?${meParams.toString()}`),
      fetch(`https://graph.instagram.com/me/media?${mediaParams.toString()}`),
    ]);
    profileObj = (await meResp.json()) as Record<string, unknown>;
    const mJson = mediaResp.ok ? ((await mediaResp.json()) as Record<string, unknown>) : { data: [] };
    if (!meResp.ok || profileObj['error']) {
      const errObj = profileObj['error'] as { message?: string } | undefined;
      throw new Error(errObj?.message || 'Instagram API xatosi');
    }
    mediaArr = Array.isArray(mJson['data']) ? (mJson['data'] as Array<Record<string, unknown>>) : [];
  } else {
    const resp = await fetch(apiUrl('/api/connectors/instagram/profile'), {
      headers: { 'x-connector-token': token },
    });
    const data = (await resp.json()) as {
      error?: string;
      profile?: Record<string, unknown>;
      media?: Array<Record<string, unknown>>;
    };
    if (!resp.ok) throw new Error(data.error || `Instagram HTTP ${resp.status}`);
    profileObj = data.profile || {};
    mediaArr = Array.isArray(data.media) ? data.media : [];
  }

  return {
    id: String(profileObj['id'] || ''),
    username: String(profileObj['username'] || ''),
    accountType: String(profileObj['account_type'] || 'BUSINESS'),
    mediaCount: Number(profileObj['media_count'] || 0),
    posts: mediaArr.map((p) => ({
      id: String(p['id'] || ''),
      caption: String(p['caption'] || '(Izohsiz post)'),
      mediaType: String(p['media_type'] || 'IMAGE'),
      permalink: String(p['permalink'] || ''),
      timestamp: String(p['timestamp'] || ''),
    })),
  };
}

export function buildConnectorsSummary(): string {
  const gw = getGoogleWorkspaceState();
  const gh = StorageService.getGitHubConfig();
  const manual = StorageService.getManualConnectorTokens();
  const custom = StorageService.getCustomConnectors().filter((c) => c.enabled);
  const search = StorageService.getSearchConfig();
  const lines: string[] = [];

  if (gw.hasToken) {
    lines.push(
      `Google Workspace ULANGAN (${gw.email}): Drive (google_drive_list/read/create/delete/rename), Gmail (gmail_list/read/send/reply), Calendar (calendar_list_events/create_event/update_event/delete_event), Docs (google_docs_read/create/append), Sheets (google_sheets_read/append/update), Tasks (google_tasks_list/create), YouTube (youtube_search).`,
    );
  } else {
    lines.push('Google Workspace: hali ulanmagan (foydalanuvchi Connectors bo‘limida Google bilan kirishi mumkin).');
  }

  const ghReady = cachedOAuthStatus.providers.github.connected || Boolean(gh.token || gh.defaultUsername);
  lines.push(
    ghReady
      ? `GitHub ULANGAN (${gh.defaultUsername || 'OAuth sessiya'}): github_repos, github_read_file.`
      : 'GitHub: hali ulanmagan.',
  );

  if (manual.telegramBotToken.trim()) {
    lines.push(
      `Telegram Bot ULANGAN${manual.telegramDefaultChatId ? ` (Chat ID: ${manual.telegramDefaultChatId})` : ''}: telegram_updates, telegram_send asboblari mavjud.`,
    );
  }
  if (manual.instagramToken.trim()) {
    lines.push('Instagram Graph API ULANGAN: instagram_profile, instagram_comments_list, instagram_comment_add, instagram_post_insights, instagram_send_dm asboblari mavjud.');
  }
  if (cachedOAuthStatus.providers.notion.connected || manual.notionToken) {
    lines.push('Notion ULANGAN: notion_search asbobi mavjud.');
  }
  if (cachedOAuthStatus.providers.slack.connected || manual.slackToken) {
    lines.push('Slack ULANGAN: slack_channels, slack_send_message asboblari mavjud.');
  }
  if (cachedOAuthStatus.providers.spotify.connected || manual.spotifyToken) {
    lines.push('Spotify ULANGAN: spotify_status, spotify_search, spotify_play, spotify_control asboblari mavjud.');
  }
  if (manual.todoistToken.trim()) {
    lines.push('Todoist ULANGAN: todoist_tasks_list, todoist_task_create, todoist_task_complete asboblari mavjud.');
  }
  if (manual.trelloKey.trim() && manual.trelloToken.trim()) {
    lines.push('Trello ULANGAN: trello_boards_list, trello_cards_list, trello_card_create asboblari mavjud.');
  }
  if (manual.dropboxToken.trim()) {
    lines.push('Dropbox ULANGAN: dropbox_list, dropbox_upload asboblari mavjud.');
  }
  if (manual.onedriveToken.trim()) {
    lines.push('OneDrive ULANGAN: onedrive_list, onedrive_upload asboblari mavjud.');
  }
  if (manual.whatsappToken.trim() && manual.whatsappPhoneId.trim()) {
    lines.push('WhatsApp Business ULANGAN: whatsapp_send_message asbobi mavjud.');
  }
  if (search.tavilyApiKey.trim()) {
    lines.push('Tavily Web Search ULANGAN.');
  }
  if (custom.length > 0) {
    lines.push(
      `Maxsus Webhook/REST ulagichlar (${custom.length} ta): ${custom.map((c) => `${c.name} [${c.method}]`).join(', ')} (custom_connector_call).`,
    );
  }
  return lines.join('\n');
}

const CLOUD_SYNC_FILENAME = 'UzAssistent-CloudSync.json';

export async function syncWorkspaceToDrive(): Promise<CloudSyncMeta> {
  const { json, meta } = StorageService.exportWorkspaceSnapshotJson();
  const existingMeta = StorageService.getCloudSyncMeta();
  let driveFileId = existingMeta?.driveFileId;
  if (!driveFileId) {
    const found = await listDriveFiles(CLOUD_SYNC_FILENAME, 5);
    driveFileId = found.find((f) => f.name === CLOUD_SYNC_FILENAME)?.id;
  }
  const saved = await createDriveFile(
    CLOUD_SYNC_FILENAME,
    json,
    'application/json',
    driveFileId,
  );
  const nextMeta: CloudSyncMeta = {
    ...meta,
    driveFileId: saved.id,
    lastSyncedAt: Date.now(),
  };
  StorageService.saveCloudSyncMeta(nextMeta);
  return nextMeta;
}

export async function restoreWorkspaceFromDrive(): Promise<CloudSyncMeta> {
  const found = await listDriveFiles(CLOUD_SYNC_FILENAME, 5);
  const target = found.find((f) => f.name === CLOUD_SYNC_FILENAME);
  if (!target) {
    throw new Error('Google Drive’da saqlangan UzAssistent zaxira fayli topilmadi.');
  }
  const rawJson = await readDriveFileText(target.id, target.mimeType);
  const counts = StorageService.importWorkspaceSnapshotJson(rawJson);
  const nextMeta: CloudSyncMeta = {
    ...counts,
    driveFileId: target.id,
    lastSyncedAt: Date.now(),
  };
  StorageService.saveCloudSyncMeta(nextMeta);
  return nextMeta;
}

