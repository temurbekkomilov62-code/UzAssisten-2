import path from 'node:path';
import express, { type Request, type Response } from 'express';
import cookieParser from 'cookie-parser';
import { createServer as createViteServer } from 'vite';
import {
  assertSafeExternalUrl,
  consumeOAuthState,
  createOAuthState,
  getProviderToken,
  getRedirectUri,
  getSessionProviders,
  isAllowedRequestOrigin,
  removeProviderToken,
  renderOAuthCallbackHtml,
  saveProviderToken,
  SESSION_COOKIE_NAME,
  STATE_COOKIE_NAME,
  type OAuthProviderId,
} from './server/oauthHelpers.ts';

interface ProviderOAuthSpec {
  id: OAuthProviderId;
  label: string;
  authorizeUrl: string;
  tokenUrl: string;
  scope: string;
  clientIdEnv: string;
  clientSecretEnv: string;
  useBasicAuth?: boolean;
  extraAuthorizeParams?: Record<string, string>;
}

const PROVIDER_SPECS: Record<OAuthProviderId, ProviderOAuthSpec> = {
  github: {
    id: 'github',
    label: 'GitHub',
    authorizeUrl: 'https://github.com/login/oauth/authorize',
    tokenUrl: 'https://github.com/login/oauth/access_token',
    scope: 'read:user repo',
    clientIdEnv: 'GITHUB_CLIENT_ID',
    clientSecretEnv: 'GITHUB_CLIENT_SECRET',
  },
  notion: {
    id: 'notion',
    label: 'Notion',
    authorizeUrl: 'https://api.notion.com/v1/oauth/authorize',
    tokenUrl: 'https://api.notion.com/v1/oauth/token',
    scope: '',
    clientIdEnv: 'NOTION_CLIENT_ID',
    clientSecretEnv: 'NOTION_CLIENT_SECRET',
    useBasicAuth: true,
    extraAuthorizeParams: { owner: 'user' },
  },
  slack: {
    id: 'slack',
    label: 'Slack',
    authorizeUrl: 'https://slack.com/oauth/v2/authorize',
    tokenUrl: 'https://slack.com/api/oauth.v2.access',
    scope: 'channels:read,groups:read,chat:write,users:read',
    clientIdEnv: 'SLACK_CLIENT_ID',
    clientSecretEnv: 'SLACK_CLIENT_SECRET',
  },
  spotify: {
    id: 'spotify',
    label: 'Spotify',
    authorizeUrl: 'https://accounts.spotify.com/authorize',
    tokenUrl: 'https://accounts.spotify.com/api/token',
    scope: 'user-read-currently-playing user-read-playback-state playlist-read-private',
    clientIdEnv: 'SPOTIFY_CLIENT_ID',
    clientSecretEnv: 'SPOTIFY_CLIENT_SECRET',
    useBasicAuth: true,
  },
};

function isValidProvider(val: string): val is OAuthProviderId {
  return val === 'github' || val === 'notion' || val === 'slack' || val === 'spotify';
}

function isValidOAuthCredential(raw: string | undefined): boolean {
  if (!raw) return false;
  const trimmed = raw.trim();
  if (trimmed.length < 6) return false;
  const lower = trimmed.toLowerCase();
  if (
    lower === 'yes' ||
    lower === 'true' ||
    lower === 'false' ||
    lower === 'none' ||
    lower === 'null' ||
    lower === 'undefined' ||
    lower === 'placeholder' ||
    lower.startsWith('my_')
  ) {
    return false;
  }
  return true;
}

const app = express();
app.set('trust proxy', 1);
app.use(express.json({ limit: '1mb' }));
app.use(cookieParser());

const CAPACITOR_ORIGINS = new Set(['https://localhost', 'capacitor://localhost', 'http://localhost']);

app.use((req: Request, res: Response, next) => {
  const origin = req.headers.origin;
  if (origin && CAPACITOR_ORIGINS.has(origin)) {
    res.setHeader('Access-Control-Allow-Origin', origin);
    res.setHeader('Vary', 'Origin');
    res.setHeader('Access-Control-Allow-Methods', 'GET,POST,OPTIONS');
    res.setHeader('Access-Control-Allow-Headers', 'Content-Type, x-connector-token');
    if (req.method === 'OPTIONS') {
      res.status(204).end();
      return;
    }
  }
  next();
});

const BASE_COOKIE_OPTIONS = {
  httpOnly: true,
  secure: true,
  sameSite: 'none' as const,
  path: '/',
};

const STATE_COOKIE_OPTIONS = {
  httpOnly: true,
  secure: true,
  sameSite: 'none' as const,
  path: '/auth/callback',
};

function resolveBearer(req: Request, provider: OAuthProviderId): string | null {
  const sid = req.cookies?.[SESSION_COOKIE_NAME] as string | undefined;
  const sessionToken = getProviderToken(sid, provider)?.accessToken;
  if (sessionToken) return sessionToken;
  const manualHeader = req.headers['x-connector-token'];
  if (typeof manualHeader === 'string' && manualHeader.trim()) {
    return manualHeader.trim();
  }
  return null;
}

// 1. Third-party OAuth URL generator
app.get('/api/oauth/:provider/url', (req: Request, res: Response) => {
  const providerParam = String(req.params['provider'] || '').toLowerCase();
  if (!isValidProvider(providerParam)) {
    res.status(400).json({ error: 'Noma’lum ulagich provayderi.' });
    return;
  }
  const spec = PROVIDER_SPECS[providerParam];
  const clientId = (process.env[spec.clientIdEnv] || '').trim();
  const clientSecret = (process.env[spec.clientSecretEnv] || '').trim();
  const redirectUri = getRedirectUri('/auth/callback');

  if (!isValidOAuthCredential(clientId) || !isValidOAuthCredential(clientSecret)) {
    const looksPlaceholder = Boolean(clientId || clientSecret);
    res.status(400).json({
      error: looksPlaceholder
        ? `${spec.label} uchun AI Studio Secrets maydoniga haqiqiy Client ID va Client Secret o‘rniga "${clientId || clientSecret}" kiritilgan. OAuth ulash uchun haqiqiy kalitlarni kiriting yoki yonidagi "Token" tugmasi orqali shaxsiy token ishlating.`
        : `${spec.label} OAuth sozlanmagan. AI Studio Secrets bo‘limida ${spec.clientIdEnv} va ${spec.clientSecretEnv} kiriting yoki shaxsiy token ishlating.`,
      needsSecrets: true,
      redirectUri,
      requiredEnv: [spec.clientIdEnv, spec.clientSecretEnv],
    });
    return;
  }

  const { state, nonce } = createOAuthState(spec.id);
  res.cookie(STATE_COOKIE_NAME, nonce, {
    ...STATE_COOKIE_OPTIONS,
    maxAge: 10 * 60 * 1000,
  });

  const params = new URLSearchParams({
    client_id: clientId,
    redirect_uri: redirectUri,
    response_type: 'code',
    state,
    ...(spec.scope ? { scope: spec.scope } : {}),
    ...(spec.extraAuthorizeParams || {}),
  });

  res.json({ url: `${spec.authorizeUrl}?${params.toString()}`, redirectUri });
});

// 2. Unified OAuth callback (both /auth/callback and /auth/callback/)
app.get(['/auth/callback', '/auth/callback/'], async (req: Request, res: Response) => {
  const error = typeof req.query['error'] === 'string' ? req.query['error'] : undefined;
  const code = typeof req.query['code'] === 'string' ? req.query['code'] : undefined;
  const state = typeof req.query['state'] === 'string' ? req.query['state'] : undefined;
  const stateNonce = req.cookies?.[STATE_COOKIE_NAME] as string | undefined;

  res.clearCookie(STATE_COOKIE_NAME, STATE_COOKIE_OPTIONS);

  const check = consumeOAuthState(state, stateNonce);
  if (error || !code || !check.valid || !check.provider) {
    res
      .status(400)
      .type('html')
      .send(renderOAuthCallbackHtml(false, check.provider, error || 'OAuth state tekshiruvi muvaffaqiyatsiz'));
    return;
  }

  const spec = PROVIDER_SPECS[check.provider];
  const clientId = process.env[spec.clientIdEnv] || '';
  const clientSecret = process.env[spec.clientSecretEnv] || '';
  const redirectUri = getRedirectUri('/auth/callback');

  try {
    let tokenResp: globalThis.Response;
    if (spec.id === 'notion') {
      const basic = Buffer.from(`${clientId}:${clientSecret}`).toString('base64');
      tokenResp = await fetch(spec.tokenUrl, {
        method: 'POST',
        headers: {
          Accept: 'application/json',
          'Content-Type': 'application/json',
          Authorization: `Basic ${basic}`,
        },
        body: JSON.stringify({
          grant_type: 'authorization_code',
          code,
          redirect_uri: redirectUri,
        }),
      });
    } else if (spec.useBasicAuth) {
      const basic = Buffer.from(`${clientId}:${clientSecret}`).toString('base64');
      tokenResp = await fetch(spec.tokenUrl, {
        method: 'POST',
        headers: {
          Accept: 'application/json',
          'Content-Type': 'application/x-www-form-urlencoded',
          Authorization: `Basic ${basic}`,
        },
        body: new URLSearchParams({
          grant_type: 'authorization_code',
          code,
          redirect_uri: redirectUri,
        }),
      });
    } else {
      tokenResp = await fetch(spec.tokenUrl, {
        method: 'POST',
        headers: {
          Accept: 'application/json',
          'Content-Type': 'application/x-www-form-urlencoded',
        },
        body: new URLSearchParams({
          grant_type: 'authorization_code',
          client_id: clientId,
          client_secret: clientSecret,
          code,
          redirect_uri: redirectUri,
        }),
      });
    }

    const tokenJson = (await tokenResp.json()) as Record<string, unknown>;
    const accessToken =
      typeof tokenJson['access_token'] === 'string'
        ? tokenJson['access_token']
        : typeof (tokenJson['authed_user'] as Record<string, unknown> | undefined)?.['access_token'] === 'string'
          ? String((tokenJson['authed_user'] as Record<string, unknown>)['access_token'])
          : '';

    if (!tokenResp.ok || !accessToken || tokenJson['ok'] === false) {
      throw new Error(String(tokenJson['error'] || tokenJson['error_description'] || 'Token olinmadi'));
    }

    const meta: Record<string, string> = {};
    if (typeof tokenJson['workspace_name'] === 'string') {
      meta['workspace'] = tokenJson['workspace_name'];
    }
    if (typeof (tokenJson['team'] as Record<string, unknown> | undefined)?.['name'] === 'string') {
      meta['workspace'] = String((tokenJson['team'] as Record<string, unknown>)['name']);
    }

    const existingSid = req.cookies?.[SESSION_COOKIE_NAME] as string | undefined;
    const sid = saveProviderToken(existingSid, spec.id, { accessToken, meta });
    res.cookie(SESSION_COOKIE_NAME, sid, {
      ...BASE_COOKIE_OPTIONS,
      maxAge: 7 * 24 * 60 * 60 * 1000,
    });
    res.type('html').send(renderOAuthCallbackHtml(true, spec.id));
  } catch (err) {
    console.error(`OAuth callback error (${spec.id}):`, err);
    res
      .status(500)
      .type('html')
      .send(renderOAuthCallbackHtml(false, spec.id, err instanceof Error ? err.message : 'Token exchange failed'));
  }
});

// 3. Status & secrets availability
app.get('/api/oauth/status', (req: Request, res: Response) => {
  const sid = req.cookies?.[SESSION_COOKIE_NAME] as string | undefined;
  const sessionProviders = getSessionProviders(sid);
  const providers: Record<OAuthProviderId, { connected: boolean; workspace?: string }> = {
    github: {
      connected: Boolean(sessionProviders.github),
      workspace: sessionProviders.github?.meta?.['workspace'],
    },
    notion: {
      connected: Boolean(sessionProviders.notion),
      workspace: sessionProviders.notion?.meta?.['workspace'],
    },
    slack: {
      connected: Boolean(sessionProviders.slack),
      workspace: sessionProviders.slack?.meta?.['workspace'],
    },
    spotify: {
      connected: Boolean(sessionProviders.spotify),
      workspace: sessionProviders.spotify?.meta?.['workspace'],
    },
  };
  const secretConfigured: Record<OAuthProviderId, boolean> = {
    github:
      isValidOAuthCredential(process.env['GITHUB_CLIENT_ID']) &&
      isValidOAuthCredential(process.env['GITHUB_CLIENT_SECRET']),
    notion:
      isValidOAuthCredential(process.env['NOTION_CLIENT_ID']) &&
      isValidOAuthCredential(process.env['NOTION_CLIENT_SECRET']),
    slack:
      isValidOAuthCredential(process.env['SLACK_CLIENT_ID']) &&
      isValidOAuthCredential(process.env['SLACK_CLIENT_SECRET']),
    spotify:
      isValidOAuthCredential(process.env['SPOTIFY_CLIENT_ID']) &&
      isValidOAuthCredential(process.env['SPOTIFY_CLIENT_SECRET']),
  };
  res.json({
    providers,
    secretConfigured,
    redirectUri: getRedirectUri('/auth/callback'),
  });
});

// 4. Logout a specific 3P OAuth provider (CSRF Origin validated)
app.post('/api/oauth/:provider/logout', (req: Request, res: Response) => {
  if (!isAllowedRequestOrigin(req.headers.origin)) {
    res.status(403).json({ error: 'Forbidden origin' });
    return;
  }
  const providerParam = String(req.params['provider'] || '').toLowerCase();
  if (!isValidProvider(providerParam)) {
    res.status(400).json({ error: 'Invalid provider' });
    return;
  }
  const sid = req.cookies?.[SESSION_COOKIE_NAME] as string | undefined;
  removeProviderToken(sid, providerParam);
  res.json({ ok: true });
});

// 5. GitHub Connector API proxy
app.get('/api/connectors/github/repos', async (req: Request, res: Response) => {
  const token = resolveBearer(req, 'github');
  const username = typeof req.query['username'] === 'string' ? req.query['username'].trim() : '';
  const url = token && !username
    ? 'https://api.github.com/user/repos?sort=updated&per_page=15'
    : username
      ? `https://api.github.com/users/${encodeURIComponent(username)}/repos?sort=updated&per_page=15`
      : '';
  if (!url) {
    res.status(401).json({ error: 'GitHub ulanmagan yoki username kiritilmagan.' });
    return;
  }
  const headers: Record<string, string> = {
    Accept: 'application/vnd.github+json',
    'User-Agent': 'UzAssistent-Connectors',
  };
  if (token) headers['Authorization'] = `Bearer ${token}`;
  try {
    const resp = await fetch(url, { headers });
    const data = await resp.json();
    res.status(resp.status).json(data);
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : 'GitHub error' });
  }
});

app.get('/api/connectors/github/file', async (req: Request, res: Response) => {
  const repo = typeof req.query['repo'] === 'string' ? req.query['repo'].trim() : '';
  const filePath = typeof req.query['path'] === 'string' ? req.query['path'].trim().replace(/^\/+/, '') : '';
  if (!repo || !filePath || !/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(repo)) {
    res.status(400).json({ error: 'To‘g‘ri repo (owner/name) va path kerak.' });
    return;
  }
  const token = resolveBearer(req, 'github');
  const headers: Record<string, string> = {
    Accept: 'application/vnd.github+json',
    'User-Agent': 'UzAssistent-Connectors',
  };
  if (token) headers['Authorization'] = `Bearer ${token}`;
  try {
    const resp = await fetch(`https://api.github.com/repos/${repo}/contents/${filePath}`, { headers });
    const data = await resp.json();
    res.status(resp.status).json(data);
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : 'GitHub error' });
  }
});

app.get('/api/connectors/github/tree', async (req: Request, res: Response) => {
  const repo = typeof req.query['repo'] === 'string' ? req.query['repo'].trim() : '';
  if (!repo || !/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(repo)) {
    res.status(400).json({ error: 'To‘g‘ri repo (owner/name) kerak.' });
    return;
  }
  const token = resolveBearer(req, 'github');
  const headers: Record<string, string> = {
    Accept: 'application/vnd.github+json',
    'User-Agent': 'UzAssistent-Connectors',
  };
  if (token) headers['Authorization'] = `Bearer ${token}`;
  try {
    const resp = await fetch(`https://api.github.com/repos/${repo}/git/trees/HEAD?recursive=1`, { headers });
    const data = (await resp.json()) as { tree?: Array<{ path?: string; type?: string; size?: number }>; message?: string };
    if (!resp.ok) {
      res.status(resp.status).json({ error: data.message || `GitHub HTTP ${resp.status}` });
      return;
    }
    const items = Array.isArray(data.tree)
      ? data.tree
          .filter((item) => item.type === 'blob' && typeof item.path === 'string')
          .slice(0, 400)
          .map((item) => ({ path: String(item.path), size: Number(item.size || 0) }))
      : [];
    res.json({ repo, files: items });
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : 'GitHub tree error' });
  }
});

// 6. Notion Connector API proxy
app.post('/api/connectors/notion/search', async (req: Request, res: Response) => {
  if (!isAllowedRequestOrigin(req.headers.origin)) {
    res.status(403).json({ error: 'Forbidden origin' });
    return;
  }
  const token = resolveBearer(req, 'notion');
  if (!token) {
    res.status(401).json({ error: 'Notion ulanmagan.' });
    return;
  }
  const query = typeof req.body?.['query'] === 'string' ? req.body['query'] : '';
  try {
    const resp = await fetch('https://api.notion.com/v1/search', {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${token}`,
        'Notion-Version': '2022-06-28',
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ query, page_size: 12 }),
    });
    const data = await resp.json();
    res.status(resp.status).json(data);
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : 'Notion error' });
  }
});

// 7. Slack Connector API proxy
app.get('/api/connectors/slack/channels', async (req: Request, res: Response) => {
  const token = resolveBearer(req, 'slack');
  if (!token) {
    res.status(401).json({ error: 'Slack ulanmagan.' });
    return;
  }
  try {
    const resp = await fetch(
      'https://slack.com/api/conversations.list?types=public_channel,private_channel&limit=25',
      { headers: { Authorization: `Bearer ${token}` } },
    );
    const data = await resp.json();
    res.status(resp.status).json(data);
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : 'Slack error' });
  }
});

app.post('/api/connectors/slack/message', async (req: Request, res: Response) => {
  if (!isAllowedRequestOrigin(req.headers.origin)) {
    res.status(403).json({ error: 'Forbidden origin' });
    return;
  }
  const token = resolveBearer(req, 'slack');
  if (!token) {
    res.status(401).json({ error: 'Slack ulanmagan.' });
    return;
  }
  const channel = typeof req.body?.['channel'] === 'string' ? req.body['channel'].trim() : '';
  const text = typeof req.body?.['text'] === 'string' ? req.body['text'].trim() : '';
  if (!channel || !text) {
    res.status(400).json({ error: 'channel va text kerak.' });
    return;
  }
  try {
    const resp = await fetch('https://slack.com/api/chat.postMessage', {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${token}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ channel, text }),
    });
    const data = await resp.json();
    res.status(resp.status).json(data);
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : 'Slack error' });
  }
});

// 8. Spotify Connector API proxy
app.get('/api/connectors/spotify/player', async (req: Request, res: Response) => {
  const token = resolveBearer(req, 'spotify');
  if (!token) {
    res.status(401).json({ error: 'Spotify ulanmagan.' });
    return;
  }
  try {
    const [nowResp, listResp] = await Promise.all([
      fetch('https://api.spotify.com/v1/me/player/currently-playing', {
        headers: { Authorization: `Bearer ${token}` },
      }),
      fetch('https://api.spotify.com/v1/me/playlists?limit=8', {
        headers: { Authorization: `Bearer ${token}` },
      }),
    ]);
    const nowPlaying = nowResp.status === 200 ? await nowResp.json() : null;
    const playlists = listResp.ok ? await listResp.json() : null;
    res.json({ nowPlaying, playlists });
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : 'Spotify error' });
  }
});

// 9. Custom Webhook / REST Connector proxy (SSRF-guarded)
app.post('/api/connectors/webhook', async (req: Request, res: Response) => {
  if (!isAllowedRequestOrigin(req.headers.origin)) {
    res.status(403).json({ error: 'Forbidden origin' });
    return;
  }
  const url = typeof req.body?.['url'] === 'string' ? req.body['url'].trim() : '';
  const method = req.body?.['method'] === 'GET' ? 'GET' : 'POST';
  const authHeader = typeof req.body?.['authHeader'] === 'string' ? req.body['authHeader'].trim() : '';
  const payload = req.body?.['payload'];

  if (!url) {
    res.status(400).json({ error: 'Webhook URL kerak.' });
    return;
  }
  try {
    const safeUrl = await assertSafeExternalUrl(url);
    const headers: Record<string, string> = {
      Accept: 'application/json, text/plain;q=0.9, */*;q=0.8',
    };
    if (authHeader) headers['Authorization'] = authHeader;
    if (method === 'POST') headers['Content-Type'] = 'application/json';

    const resp = await fetch(safeUrl.toString(), {
      method,
      headers,
      body: method === 'POST' ? JSON.stringify(payload ?? { source: 'UzAssistent' }) : undefined,
      signal: AbortSignal.timeout(12_000),
    });
    const text = await resp.text();
    res.json({
      ok: resp.ok,
      status: resp.status,
      body: text.slice(0, 4000),
    });
  } catch (err) {
    res.status(400).json({ error: err instanceof Error ? err.message : 'Webhook xatosi' });
  }
});

// 10. Telegram Bot API proxy
const TELEGRAM_TOKEN_RE = /^\d{5,}:[A-Za-z0-9_-]{20,}$/;

app.get('/api/connectors/telegram/updates', async (req: Request, res: Response) => {
  const tokenHeader = req.headers['x-connector-token'];
  const token = typeof tokenHeader === 'string' ? tokenHeader.trim() : '';
  if (!TELEGRAM_TOKEN_RE.test(token)) {
    res.status(401).json({ error: 'Telegram Bot token noto‘g‘ri yoki kiritilmagan (@BotFather tokeni kerak).' });
    return;
  }
  try {
    const [meResp, updatesResp] = await Promise.all([
      fetch(`https://api.telegram.org/bot${token}/getMe`),
      fetch(`https://api.telegram.org/bot${token}/getUpdates?limit=12&allowed_updates=${encodeURIComponent('["message","channel_post"]')}`),
    ]);
    const me = (await meResp.json()) as Record<string, unknown>;
    const updates = (await updatesResp.json()) as Record<string, unknown>;
    if (!meResp.ok || me['ok'] === false) {
      res.status(400).json({ error: String(me['description'] || 'Telegram Bot xatosi') });
      return;
    }
    res.json({ bot: me['result'], updates: updates['result'] || [] });
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : 'Telegram error' });
  }
});

app.post('/api/connectors/telegram/send', async (req: Request, res: Response) => {
  const tokenHeader = req.headers['x-connector-token'];
  const token = typeof tokenHeader === 'string' ? tokenHeader.trim() : '';
  if (!TELEGRAM_TOKEN_RE.test(token)) {
    res.status(401).json({ error: 'Telegram Bot token noto‘g‘ri yoki kiritilmagan.' });
    return;
  }
  const chatId = typeof req.body?.['chatId'] === 'string' || typeof req.body?.['chatId'] === 'number'
    ? String(req.body['chatId']).trim()
    : '';
  const text = typeof req.body?.['text'] === 'string' ? req.body['text'].trim() : '';
  if (!chatId || !text) {
    res.status(400).json({ error: 'chatId va xabar matni kerak.' });
    return;
  }
  try {
    const resp = await fetch(`https://api.telegram.org/bot${token}/sendMessage`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ chat_id: chatId, text }),
    });
    const data = (await resp.json()) as Record<string, unknown>;
    if (!resp.ok || data['ok'] === false) {
      res.status(400).json({ error: String(data['description'] || 'Telegram xabar yuborilmadi') });
      return;
    }
    res.json(data);
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : 'Telegram send error' });
  }
});

// 11. Instagram Graph API proxy
app.get('/api/connectors/instagram/profile', async (req: Request, res: Response) => {
  const tokenHeader = req.headers['x-connector-token'];
  const token = typeof tokenHeader === 'string' ? tokenHeader.trim() : '';
  if (!token || token.length < 16) {
    res.status(401).json({ error: 'Instagram Access Token kiritilmagan.' });
    return;
  }
  try {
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
    const profile = (await meResp.json()) as Record<string, unknown>;
    const media = mediaResp.ok ? ((await mediaResp.json()) as Record<string, unknown>) : { data: [] };
    if (!meResp.ok || profile['error']) {
      const errObj = profile['error'] as { message?: string } | undefined;
      res.status(400).json({ error: errObj?.message || 'Instagram API xatosi' });
      return;
    }
    res.json({ profile, media: media['data'] || [] });
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : 'Instagram error' });
  }
});

async function startServer() {
  const port = Number(process.env['PORT'] || 3000);
  if (process.env['NODE_ENV'] !== 'production') {
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distPath = path.resolve('dist');
    app.use(express.static(distPath));
    app.get(/.*/, (_req: Request, res: Response) => {
      res.sendFile(path.join(distPath, 'index.html'));
    });
  }
  app.listen(port, '0.0.0.0', () => {
    console.log(`UzAssistent server listening on http://0.0.0.0:${port}`);
  });
}

startServer();
