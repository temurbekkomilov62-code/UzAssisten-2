import crypto from 'node:crypto';
import dns from 'node:dns/promises';
import net from 'node:net';

export type OAuthProviderId = 'github' | 'notion' | 'slack' | 'spotify';

const STATE_TTL_MS = 10 * 60 * 1000;
const MAX_PENDING_STATES = 1000;
const SESSION_TTL_MS = 7 * 24 * 60 * 60 * 1000;
const MAX_SESSIONS = 5000;

export interface PendingStateEntry {
  provider: OAuthProviderId;
  nonceHash: string;
  expiresAt: number;
}

export interface ProviderTokenEntry {
  accessToken: string;
  meta?: Record<string, string>;
}

export interface SessionEntry {
  providers: Partial<Record<OAuthProviderId, ProviderTokenEntry>>;
  expiresAt: number;
}

const globalStore = globalThis as typeof globalThis & {
  __uzOAuthPendingStates?: Map<string, PendingStateEntry>;
  __uzOAuthSessions?: Map<string, SessionEntry>;
};

const pendingStates = (globalStore.__uzOAuthPendingStates ??= new Map());
const sessions = (globalStore.__uzOAuthSessions ??= new Map());

export const STATE_COOKIE_NAME = 'oauth_state_nonce';
export const SESSION_COOKIE_NAME = 'oauth_session';

export function getAppUrl(): string {
  const raw = process.env['APP_URL'] || 'http://localhost:3000';
  return raw.replace(/\/+$/, '');
}

export function getExpectedOrigin(): string {
  return new URL(getAppUrl()).origin;
}

export function isAllowedRequestOrigin(originHeader: string | undefined): boolean {
  if (!originHeader) return false;
  if (!process.env['APP_URL']) {
    return originHeader === 'http://localhost:3000' || originHeader === 'http://127.0.0.1:3000';
  }
  return originHeader === getExpectedOrigin();
}

export function getRedirectUri(callbackPath = '/auth/callback'): string {
  return `${getAppUrl()}${callbackPath}`;
}

function sha256Hex(value: string): string {
  return crypto.createHash('sha256').update(value, 'utf8').digest('hex');
}

export function createOAuthState(provider: OAuthProviderId): { state: string; nonce: string } {
  const now = Date.now();
  for (const [key, entry] of pendingStates.entries()) {
    if (entry.expiresAt <= now) pendingStates.delete(key);
  }
  while (pendingStates.size >= MAX_PENDING_STATES) {
    const oldestKey = pendingStates.keys().next().value;
    if (!oldestKey) break;
    pendingStates.delete(oldestKey);
  }
  const state = crypto.randomBytes(32).toString('hex');
  const nonce = crypto.randomBytes(32).toString('hex');
  pendingStates.set(state, {
    provider,
    nonceHash: sha256Hex(nonce),
    expiresAt: now + STATE_TTL_MS,
  });
  return { state, nonce };
}

export function consumeOAuthState(
  incomingState: string | undefined,
  cookieNonce: string | undefined,
): { valid: boolean; provider?: OAuthProviderId } {
  if (!incomingState || !cookieNonce) return { valid: false };
  const entry = pendingStates.get(incomingState);
  if (!entry) return { valid: false };
  pendingStates.delete(incomingState);
  if (entry.expiresAt <= Date.now()) return { valid: false };

  const expectedBuf = Buffer.from(entry.nonceHash, 'utf8');
  const actualBuf = Buffer.from(sha256Hex(cookieNonce), 'utf8');
  const ok =
    expectedBuf.length === actualBuf.length &&
    crypto.timingSafeEqual(expectedBuf, actualBuf);
  return ok ? { valid: true, provider: entry.provider } : { valid: false };
}

function pruneSessions() {
  const now = Date.now();
  for (const [key, entry] of sessions.entries()) {
    if (entry.expiresAt <= now) sessions.delete(key);
  }
  while (sessions.size >= MAX_SESSIONS) {
    const oldestKey = sessions.keys().next().value;
    if (!oldestKey) break;
    sessions.delete(oldestKey);
  }
}

export function saveProviderToken(
  existingSessionId: string | undefined,
  provider: OAuthProviderId,
  token: ProviderTokenEntry,
): string {
  pruneSessions();
  const sid = existingSessionId && sessions.has(existingSessionId)
    ? existingSessionId
    : crypto.randomBytes(32).toString('hex');
  const prev = sessions.get(sid);
  sessions.set(sid, {
    providers: { ...(prev?.providers || {}), [provider]: token },
    expiresAt: Date.now() + SESSION_TTL_MS,
  });
  return sid;
}

export function getSessionProviders(
  sessionId: string | undefined,
): Partial<Record<OAuthProviderId, ProviderTokenEntry>> {
  if (!sessionId) return {};
  const entry = sessions.get(sessionId);
  if (!entry) return {};
  if (entry.expiresAt <= Date.now()) {
    sessions.delete(sessionId);
    return {};
  }
  return entry.providers;
}

export function getProviderToken(
  sessionId: string | undefined,
  provider: OAuthProviderId,
): ProviderTokenEntry | null {
  const map = getSessionProviders(sessionId);
  return map[provider] || null;
}

export function removeProviderToken(
  sessionId: string | undefined,
  provider: OAuthProviderId,
): void {
  if (!sessionId) return;
  const entry = sessions.get(sessionId);
  if (!entry) return;
  delete entry.providers[provider];
  if (Object.keys(entry.providers).length === 0) {
    sessions.delete(sessionId);
  }
}

export function renderOAuthCallbackHtml(
  success: boolean,
  provider?: string,
  errorMessage?: string,
): string {
  const payload = success
    ? { type: 'OAUTH_AUTH_SUCCESS', provider: provider || '' }
    : { type: 'OAUTH_AUTH_ERROR', provider: provider || '', error: errorMessage || 'Authentication failed' };
  const safeJson = JSON.stringify(payload).replace(/</g, '\\u003c');
  const statusText = success
    ? 'Authentication successful. This window will close automatically.'
    : 'Authentication failed. You can close this window and try again.';

  return `<!doctype html>
<html>
  <head><meta charset="utf-8" /><title>OAuth Callback</title></head>
  <body style="font-family:sans-serif;background:#0b0e14;color:#e5e7eb;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;">
    <script>
      (function () {
        var msg = ${safeJson};
        if (window.opener) {
          window.opener.postMessage(msg, window.location.origin);
          window.close();
        } else {
          window.location.href = '/';
        }
      })();
    </script>
    <p>${statusText}</p>
  </body>
</html>`;
}

function isPrivateOrBlockedIp(ip: string): boolean {
  const clean = ip.replace(/^::ffff:/i, '');
  if (net.isIPv4(clean)) {
    const parts = clean.split('.').map(Number);
    if (parts[0] === 10) return true;
    if (parts[0] === 127) return true;
    if (parts[0] === 0) return true;
    if (parts[0] === 169 && parts[1] === 254) return true;
    if (parts[0] === 172 && parts[1] >= 16 && parts[1] <= 31) return true;
    if (parts[0] === 192 && parts[1] === 168) return true;
    if (parts[0] === 100 && parts[1] >= 64 && parts[1] <= 127) return true;
    return false;
  }
  const lower = clean.toLowerCase();
  if (lower === '::1' || lower === '::') return true;
  if (lower.startsWith('fc') || lower.startsWith('fd') || lower.startsWith('fe80')) return true;
  return false;
}

export async function assertSafeExternalUrl(rawUrl: string): Promise<URL> {
  const parsed = new URL(rawUrl);
  if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') {
    throw new Error('Faqat http/https manzillarga ruxsat berilgan.');
  }
  const host = parsed.hostname.toLowerCase();
  if (
    host === 'localhost' ||
    host.endsWith('.localhost') ||
    host.endsWith('.local') ||
    host.endsWith('.internal')
  ) {
    throw new Error('Ichki yoki lokal manzillarga so‘rov yuborish taqiqlangan.');
  }
  if (net.isIP(host) && isPrivateOrBlockedIp(host)) {
    throw new Error('Xususiy IP manzillarga ulanish taqiqlangan.');
  }
  try {
    const resolved = await dns.lookup(host, { all: true });
    for (const entry of resolved) {
      if (isPrivateOrBlockedIp(entry.address)) {
        throw new Error('Manzil xususiy tarmoqqa yo‘naltirilgan.');
      }
    }
  } catch (err) {
    if (err instanceof Error && err.message.includes('taqiqlangan')) throw err;
    if (err instanceof Error && err.message.includes('yo‘naltirilgan')) throw err;
  }
  return parsed;
}
