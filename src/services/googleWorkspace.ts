import {
  getRedirectResult,
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithPopup,
  signInWithRedirect,
  signOut,
  type User,
} from 'firebase/auth';
import { firebaseAuth } from './firebaseClient';
import { isCapacitorNativeApp } from './nativeBridge';
import { StorageService } from './storage';
import { isTelegramMiniApp } from './telegramMiniApp';

export const WORKSPACE_SCOPES = [
  'https://www.googleapis.com/auth/drive.readonly',
  'https://www.googleapis.com/auth/drive.file',
  'https://www.googleapis.com/auth/gmail.readonly',
  'https://www.googleapis.com/auth/gmail.send',
  'https://www.googleapis.com/auth/calendar.readonly',
  'https://www.googleapis.com/auth/calendar.events',
  'https://www.googleapis.com/auth/documents',
  'https://www.googleapis.com/auth/spreadsheets',
  'https://www.googleapis.com/auth/tasks',
  'https://www.googleapis.com/auth/youtube.readonly',
] as const;

const provider = new GoogleAuthProvider();
WORKSPACE_SCOPES.forEach((s) => provider.addScope(s));
provider.setCustomParameters({ prompt: 'select_account' });

// Security rule: keep access token strictly in memory (never localStorage/sessionStorage)
let isSigningIn = false;
let cachedAccessToken: string | null = null;
let currentGoogleUser: User | null = null;
let manualProfile: { email: string; displayName: string; photoUrl: string } | null = null;

type Listener = () => void;
const listeners = new Set<Listener>();

function notify() {
  listeners.forEach((fn) => fn());
}

export function isEmbeddedGoogleWebView(): boolean {
  if (isTelegramMiniApp() || isCapacitorNativeApp()) return true;
  if (typeof navigator === 'undefined') return false;
  return /\b(wv|WebView|Telegram|Instagram|FBAN|FBAV)\b/i.test(navigator.userAgent);
}

function mapFirebaseAuthError(err: unknown): string {
  const e = err as { code?: string; message?: string } | null;
  const code = String(e?.code || '');
  const host = typeof window !== 'undefined' ? window.location.hostname : '';
  if (code === 'auth/popup-blocked') {
    return 'Brauzer Google oynasini (Pop-up) blokladi. Qayta urinib ko‘ring yoki "Brauzerda ochish" tugmasidan foydalaning.';
  }
  if (code === 'auth/popup-closed-by-user' || code === 'auth/cancelled-popup-request') {
    return 'Google kirish oynasi yopildi. Qayta urinib ko‘ring.';
  }
  if (code === 'auth/unauthorized-domain') {
    return `Ushbu domen (${host}) Firebase Authorized Domains ro‘yxatida yo‘q. Firebase Console → Authentication → Settings → Authorized domains ga qo‘shing.`;
  }
  if (code === 'auth/operation-not-supported-in-this-environment') {
    return 'Telegram / APK ichki oynasi Google kirishni cheklaydi. "Brauzerda ochish" tugmasi orqali Chrome’da ochib ulaning.';
  }
  if (code === 'auth/network-request-failed') {
    return 'Internet yoki Firebase tarmog‘iga ulanib bo‘lmadi. Ulanishni tekshiring.';
  }
  return e?.message || 'Google hisobiga kirib bo‘lmadi.';
}

function syncUserToLocalProfile(user: User) {
  try {
    if (user.displayName || user.photoURL) {
      const current = StorageService.getActiveUser();
      StorageService.updateActiveUser(
        user.displayName || current.name,
        user.photoURL || current.avatarPath,
      );
    }
  } catch {
    // ignore storage errors
  }
}

export function subscribeGoogleWorkspace(listener: Listener): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

let initialized = false;
export function initGoogleWorkspaceAuth(): void {
  if (initialized) return;
  initialized = true;
  void getRedirectResult(firebaseAuth)
    .then((result) => {
      if (!result) return;
      const credential = GoogleAuthProvider.credentialFromResult(result);
      if (credential?.accessToken) {
        cachedAccessToken = credential.accessToken;
        manualProfile = null;
      }
      currentGoogleUser = result.user;
      syncUserToLocalProfile(result.user);
      notify();
    })
    .catch(() => {
      // ignore missing redirect result
    });

  onAuthStateChanged(firebaseAuth, (user) => {
    currentGoogleUser = user;
    if (user) {
      syncUserToLocalProfile(user);
    } else if (!isSigningIn && !manualProfile) {
      cachedAccessToken = null;
    }
    notify();
  });
}

export async function signInWithGoogleWorkspace(): Promise<{ user: User; accessToken: string }> {
  isSigningIn = true;
  try {
    const result = await signInWithPopup(firebaseAuth, provider);
    const credential = GoogleAuthProvider.credentialFromResult(result);
    if (!credential?.accessToken) {
      throw new Error('Google kirish ruxsat kaliti olinmadi. Qayta urinib ko‘ring.');
    }
    cachedAccessToken = credential.accessToken;
    manualProfile = null;
    currentGoogleUser = result.user;
    syncUserToLocalProfile(result.user);
    notify();
    return { user: result.user, accessToken: cachedAccessToken };
  } catch (err) {
    const code = String((err as { code?: string } | null)?.code || '');
    // Automatic redirect fallback on regular mobile browsers where pop-ups are blocked
    if (code === 'auth/popup-blocked' && !isEmbeddedGoogleWebView()) {
      await signInWithRedirect(firebaseAuth, provider);
      throw new Error('Google sahifasiga yo‘naltirilmoqda…');
    }
    throw new Error(mapFirebaseAuthError(err));
  } finally {
    isSigningIn = false;
  }
}

/**
 * Sets a user-supplied Google OAuth access token strictly in memory (useful inside
 * Telegram Mini App or Android APK WebViews where Google blocks pop-up sign-in).
 */
export async function connectWithManualGoogleToken(rawToken: string): Promise<{ email: string; displayName: string }> {
  const token = rawToken.trim().replace(/^Bearer\s+/i, '');
  if (!token) throw new Error('Google Access Token kiriting.');
  const resp = await fetch('https://www.googleapis.com/oauth2/v3/userinfo', {
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!resp.ok) {
    throw new Error('Google Access Token yaroqsiz yoki muddati tugagan.');
  }
  const info = (await resp.json()) as { email?: string; name?: string; picture?: string };
  cachedAccessToken = token;
  manualProfile = {
    email: String(info.email || ''),
    displayName: String(info.name || info.email || 'Google Foydalanuvchi'),
    photoUrl: String(info.picture || ''),
  };
  try {
    const current = StorageService.getActiveUser();
    StorageService.updateActiveUser(
      manualProfile.displayName || current.name,
      manualProfile.photoUrl || current.avatarPath,
    );
  } catch {
    // ignore storage errors
  }
  notify();
  return { email: manualProfile.email, displayName: manualProfile.displayName };
}

export async function signOutGoogleWorkspace(): Promise<void> {
  cachedAccessToken = null;
  currentGoogleUser = null;
  manualProfile = null;
  await signOut(firebaseAuth).catch(() => {});
  notify();
}

export function getGoogleWorkspaceState(): {
  user: User | null;
  hasToken: boolean;
  email: string;
  displayName: string;
  photoUrl: string;
} {
  return {
    user: currentGoogleUser,
    hasToken: Boolean(cachedAccessToken),
    email: manualProfile?.email || currentGoogleUser?.email || '',
    displayName: manualProfile?.displayName || currentGoogleUser?.displayName || '',
    photoUrl: manualProfile?.photoUrl || currentGoogleUser?.photoURL || '',
  };
}

export function requireGoogleAccessToken(): string {
  if (!cachedAccessToken) {
    throw new Error('Google hisobiga ulanish yoki qayta kirish kerak (Connectors -> Google).');
  }
  return cachedAccessToken;
}

async function googleApiFetch<T>(url: string, init: RequestInit = {}): Promise<T> {
  const token = requireGoogleAccessToken();
  const res = await fetch(url, {
    ...init,
    headers: {
      ...(init.headers || {}),
      Authorization: `Bearer ${token}`,
    },
  });
  if (res.status === 401) {
    cachedAccessToken = null;
    notify();
    throw new Error('Google sessiyasi muddati tugadi (401). Connectors bo‘limidan qayta kiring.');
  }
  if (!res.ok) {
    const txt = await res.text().catch(() => '');
    throw new Error(`Google API xatosi (HTTP ${res.status}): ${txt.slice(0, 180)}`);
  }
  if (res.status === 204) return {} as T;
  return (await res.json()) as T;
}

// ---------- GOOGLE DRIVE ----------
export interface DriveFileItem {
  id: string;
  name: string;
  mimeType: string;
  modifiedTime?: string;
  size?: string;
  webViewLink?: string;
}

export async function listDriveFiles(queryText = '', pageSize = 15): Promise<DriveFileItem[]> {
  const parts = ['trashed = false'];
  if (queryText.trim()) {
    const escaped = queryText.trim().replace(/'/g, "\\'");
    parts.push(`name contains '${escaped}'`);
  }
  const params = new URLSearchParams({
    q: parts.join(' and '),
    pageSize: String(pageSize),
    orderBy: 'modifiedTime desc',
    fields: 'files(id,name,mimeType,modifiedTime,size,webViewLink)',
  });
  const data = await googleApiFetch<{ files?: DriveFileItem[] }>(
    `https://www.googleapis.com/drive/v3/files?${params.toString()}`,
  );
  return data.files || [];
}

export async function readDriveFileText(fileId: string, mimeType = ''): Promise<string> {
  const token = requireGoogleAccessToken();
  const isGoogleDoc = mimeType === 'application/vnd.google-apps.document';
  const isGoogleSheet = mimeType === 'application/vnd.google-apps.spreadsheet';
  const url = isGoogleDoc
    ? `https://www.googleapis.com/drive/v3/files/${encodeURIComponent(fileId)}/export?mimeType=text/plain`
    : isGoogleSheet
      ? `https://www.googleapis.com/drive/v3/files/${encodeURIComponent(fileId)}/export?mimeType=text/csv`
      : `https://www.googleapis.com/drive/v3/files/${encodeURIComponent(fileId)}?alt=media`;

  const res = await fetch(url, { headers: { Authorization: `Bearer ${token}` } });
  if (res.status === 401) {
    cachedAccessToken = null;
    notify();
    throw new Error('Google sessiyasi muddati tugadi (401). Qayta kiring.');
  }
  if (!res.ok) {
    const txt = await res.text().catch(() => '');
    throw new Error(`Drive fayl o‘qilmadi (HTTP ${res.status}): ${txt.slice(0, 140)}`);
  }
  const txt = await res.text();
  return txt.slice(0, 8000);
}

export async function createDriveFile(
  name: string,
  content: string,
  mimeType = 'text/plain',
  existingFileId?: string,
): Promise<DriveFileItem> {
  const token = requireGoogleAccessToken();
  const boundary = `uzassistent_${Date.now()}`;
  const metadata = JSON.stringify({ name, mimeType });
  const body =
    `--${boundary}\r\n` +
    `Content-Type: application/json; charset=UTF-8\r\n\r\n` +
    `${metadata}\r\n` +
    `--${boundary}\r\n` +
    `Content-Type: ${mimeType}; charset=UTF-8\r\n\r\n` +
    `${content}\r\n` +
    `--${boundary}--`;

  const url = existingFileId
    ? `https://www.googleapis.com/upload/drive/v3/files/${encodeURIComponent(existingFileId)}?uploadType=multipart&fields=id,name,mimeType,modifiedTime,webViewLink`
    : 'https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,mimeType,modifiedTime,webViewLink';

  const res = await fetch(url, {
    method: existingFileId ? 'PATCH' : 'POST',
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': `multipart/related; boundary=${boundary}`,
    },
    body,
  });
  if (!res.ok) {
    const txt = await res.text().catch(() => '');
    throw new Error(`Drive fayl saqlanmadi (HTTP ${res.status}): ${txt.slice(0, 160)}`);
  }
  return (await res.json()) as DriveFileItem;
}

// ---------- GMAIL ----------
export interface GmailMessageSummary {
  id: string;
  threadId: string;
  subject: string;
  from: string;
  date: string;
  snippet: string;
}

function decodeBase64Url(str: string): string {
  try {
    const b64 = str.replace(/-/g, '+').replace(/_/g, '/');
    const bin = atob(b64);
    const bytes = Uint8Array.from(bin, (c) => c.charCodeAt(0));
    return new TextDecoder().decode(bytes);
  } catch {
    return '';
  }
}

export async function listGmailMessages(queryText = '', maxResults = 8): Promise<GmailMessageSummary[]> {
  const params = new URLSearchParams({ maxResults: String(maxResults) });
  if (queryText.trim()) params.set('q', queryText.trim());
  const listData = await googleApiFetch<{ messages?: Array<{ id: string; threadId: string }> }>(
    `https://gmail.googleapis.com/gmail/v1/users/me/messages?${params.toString()}`,
  );
  const items = listData.messages || [];
  if (items.length === 0) return [];

  const details = await Promise.all(
    items.slice(0, maxResults).map(async (item) => {
      const msg = await googleApiFetch<{
        id: string;
        threadId: string;
        snippet?: string;
        payload?: { headers?: Array<{ name: string; value: string }> };
      }>(
        `https://gmail.googleapis.com/gmail/v1/users/me/messages/${encodeURIComponent(item.id)}?format=metadata&metadataHeaders=Subject&metadataHeaders=From&metadataHeaders=Date`,
      );
      const headers = msg.payload?.headers || [];
      const h = (name: string) => headers.find((x) => x.name.toLowerCase() === name)?.value || '';
      return {
        id: msg.id,
        threadId: msg.threadId,
        subject: h('subject') || '(Mavzusiz)',
        from: h('from') || 'Noma’lum',
        date: h('date') || '',
        snippet: msg.snippet || '',
      };
    }),
  );
  return details;
}

export async function readGmailMessage(messageId: string): Promise<{
  subject: string;
  from: string;
  date: string;
  body: string;
}> {
  const msg = await googleApiFetch<{
    snippet?: string;
    payload?: {
      headers?: Array<{ name: string; value: string }>;
      body?: { data?: string };
      parts?: Array<{ mimeType?: string; body?: { data?: string } }>;
    };
  }>(`https://gmail.googleapis.com/gmail/v1/users/me/messages/${encodeURIComponent(messageId)}?format=full`);
  const headers = msg.payload?.headers || [];
  const h = (name: string) => headers.find((x) => x.name.toLowerCase() === name)?.value || '';
  const textPart =
    msg.payload?.parts?.find((p) => p.mimeType === 'text/plain')?.body?.data ||
    msg.payload?.body?.data ||
    msg.payload?.parts?.[0]?.body?.data ||
    '';
  const body = (textPart ? decodeBase64Url(textPart) : msg.snippet || '').slice(0, 6000);
  return {
    subject: h('subject') || '(Mavzusiz)',
    from: h('from') || '',
    date: h('date') || '',
    body,
  };
}

export async function sendGmailMessage(to: string, subject: string, body: string): Promise<{ id: string }> {
  const utf8Mime = [
    `To: ${to}`,
    `Subject: =?UTF-8?B?${btoa(unescape(encodeURIComponent(subject)))}?=`,
    'MIME-Version: 1.0',
    'Content-Type: text/plain; charset=UTF-8',
    '',
    body,
  ].join('\r\n');
  const bytes = new TextEncoder().encode(utf8Mime);
  let bin = '';
  bytes.forEach((b) => {
    bin += String.fromCharCode(b);
  });
  const raw = btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return googleApiFetch<{ id: string }>('https://gmail.googleapis.com/gmail/v1/users/me/messages/send', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ raw }),
  });
}

// ---------- GOOGLE CALENDAR ----------
export interface CalendarEventItem {
  id: string;
  summary: string;
  start: string;
  end: string;
  location?: string;
  htmlLink?: string;
}

export async function listCalendarEvents(maxResults = 10): Promise<CalendarEventItem[]> {
  const params = new URLSearchParams({
    timeMin: new Date().toISOString(),
    maxResults: String(maxResults),
    singleEvents: 'true',
    orderBy: 'startTime',
  });
  const data = await googleApiFetch<{
    items?: Array<{
      id: string;
      summary?: string;
      location?: string;
      htmlLink?: string;
      start?: { dateTime?: string; date?: string };
      end?: { dateTime?: string; date?: string };
    }>;
  }>(`https://www.googleapis.com/calendar/v3/calendars/primary/events?${params.toString()}`);

  return (data.items || []).map((ev) => ({
    id: ev.id,
    summary: ev.summary || '(Nomsiz tadbir)',
    start: ev.start?.dateTime || ev.start?.date || '',
    end: ev.end?.dateTime || ev.end?.date || '',
    location: ev.location,
    htmlLink: ev.htmlLink,
  }));
}

export async function createCalendarEvent(input: {
  summary: string;
  startIso: string;
  endIso?: string;
  description?: string;
}): Promise<CalendarEventItem> {
  const startDt = new Date(input.startIso);
  const startIso = Number.isNaN(startDt.getTime()) ? new Date(Date.now() + 3_600_000).toISOString() : startDt.toISOString();
  const endIso =
    input.endIso && !Number.isNaN(new Date(input.endIso).getTime())
      ? new Date(input.endIso).toISOString()
      : new Date(new Date(startIso).getTime() + 3_600_000).toISOString();

  const created = await googleApiFetch<{
    id: string;
    summary?: string;
    htmlLink?: string;
    start?: { dateTime?: string };
    end?: { dateTime?: string };
  }>('https://www.googleapis.com/calendar/v3/calendars/primary/events', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      summary: input.summary,
      description: input.description || '',
      start: { dateTime: startIso },
      end: { dateTime: endIso },
    }),
  });
  return {
    id: created.id,
    summary: created.summary || input.summary,
    start: created.start?.dateTime || startIso,
    end: created.end?.dateTime || endIso,
    htmlLink: created.htmlLink,
  };
}

// ---------- GOOGLE DOCS ----------
export async function readGoogleDoc(documentId: string): Promise<{ title: string; text: string }> {
  const doc = await googleApiFetch<{
    title?: string;
    body?: {
      content?: Array<{
        paragraph?: { elements?: Array<{ textRun?: { content?: string } }> };
      }>;
    };
  }>(`https://docs.googleapis.com/v1/documents/${encodeURIComponent(documentId)}`);
  const text = (doc.body?.content || [])
    .flatMap((c) => c.paragraph?.elements || [])
    .map((e) => e.textRun?.content || '')
    .join('')
    .slice(0, 8000);
  return { title: doc.title || 'Google Doc', text };
}

export async function createGoogleDoc(title: string, bodyText: string): Promise<{ documentId: string; title: string }> {
  const created = await googleApiFetch<{ documentId: string; title?: string }>(
    'https://docs.googleapis.com/v1/documents',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ title }),
    },
  );
  if (bodyText.trim()) {
    await googleApiFetch(
      `https://docs.googleapis.com/v1/documents/${encodeURIComponent(created.documentId)}:batchUpdate`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          requests: [{ insertText: { location: { index: 1 }, text: bodyText } }],
        }),
      },
    );
  }
  return { documentId: created.documentId, title: created.title || title };
}

// ---------- GOOGLE SHEETS ----------
export async function readGoogleSheet(
  spreadsheetId: string,
  range = '',
): Promise<{ title: string; sheetName: string; values: string[][] }> {
  const meta = await googleApiFetch<{
    properties?: { title?: string };
    sheets?: Array<{ properties?: { title?: string } }>;
  }>(`https://sheets.googleapis.com/v4/spreadsheets/${encodeURIComponent(spreadsheetId)}?fields=properties.title,sheets.properties.title`);
  const firstSheet = meta.sheets?.[0]?.properties?.title || 'Sheet1';
  const targetRange = range.trim() || `${firstSheet}!A1:Z50`;
  const data = await googleApiFetch<{ values?: string[][] }>(
    `https://sheets.googleapis.com/v4/spreadsheets/${encodeURIComponent(spreadsheetId)}/values/${encodeURIComponent(targetRange)}`,
  );
  return {
    title: meta.properties?.title || 'Google Sheet',
    sheetName: firstSheet,
    values: data.values || [],
  };
}

export async function appendGoogleSheetRow(
  spreadsheetId: string,
  values: string[],
  range = '',
): Promise<{ updatedRows: number }> {
  const meta = await googleApiFetch<{ sheets?: Array<{ properties?: { title?: string } }> }>(
    `https://sheets.googleapis.com/v4/spreadsheets/${encodeURIComponent(spreadsheetId)}?fields=sheets.properties.title`,
  );
  const firstSheet = meta.sheets?.[0]?.properties?.title || 'Sheet1';
  const targetRange = range.trim() || `${firstSheet}!A1`;
  const resp = await googleApiFetch<{ updates?: { updatedRows?: number } }>(
    `https://sheets.googleapis.com/v4/spreadsheets/${encodeURIComponent(spreadsheetId)}/values/${encodeURIComponent(targetRange)}:append?valueInputOption=USER_ENTERED`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ values: [values] }),
    },
  );
  return { updatedRows: resp.updates?.updatedRows ?? 1 };
}

// ---------- GOOGLE EXTRAS ----------
export async function deleteDriveFile(fileId: string): Promise<void> {
  await googleApiFetch(`https://www.googleapis.com/drive/v3/files/${encodeURIComponent(fileId)}`, {
    method: 'DELETE',
  });
}

export async function renameDriveFile(fileId: string, name: string): Promise<{ id: string; name: string }> {
  const data = await googleApiFetch<{ id?: string; name?: string }>(
    `https://www.googleapis.com/drive/v3/files/${encodeURIComponent(fileId)}?fields=id,name`,
    {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name }),
    },
  );
  return { id: data.id || fileId, name: data.name || name };
}

export async function appendGoogleDoc(documentId: string, text: string): Promise<void> {
  await googleApiFetch(`https://docs.googleapis.com/v1/documents/${encodeURIComponent(documentId)}:batchUpdate`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      requests: [{ insertText: { endOfSegmentLocation: {}, text: `\n${text}` } }],
    }),
  });
}

export async function updateGoogleSheet(
  spreadsheetId: string,
  range: string,
  values: string[],
): Promise<void> {
  await googleApiFetch(
    `https://sheets.googleapis.com/v4/spreadsheets/${encodeURIComponent(spreadsheetId)}/values/${encodeURIComponent(range)}?valueInputOption=USER_ENTERED`,
    {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ values: [values] }),
    },
  );
}

export async function updateCalendarEvent(
  eventId: string,
  patch: { summary?: string; startIso?: string; endIso?: string; description?: string },
): Promise<{ id: string; summary: string }> {
  const body: Record<string, unknown> = {};
  if (patch.summary) body['summary'] = patch.summary;
  if (patch.description) body['description'] = patch.description;
  if (patch.startIso) body['start'] = { dateTime: new Date(patch.startIso).toISOString() };
  if (patch.endIso) body['end'] = { dateTime: new Date(patch.endIso).toISOString() };
  const data = await googleApiFetch<{ id?: string; summary?: string }>(
    `https://www.googleapis.com/calendar/v3/calendars/primary/events/${encodeURIComponent(eventId)}`,
    {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    },
  );
  return { id: data.id || eventId, summary: data.summary || patch.summary || '' };
}

export async function deleteCalendarEvent(eventId: string): Promise<void> {
  await googleApiFetch(
    `https://www.googleapis.com/calendar/v3/calendars/primary/events/${encodeURIComponent(eventId)}`,
    { method: 'DELETE' },
  );
}

export async function replyGmailMessage(messageId: string, body: string): Promise<{ id: string }> {
  const meta = await googleApiFetch<{
    threadId?: string;
    payload?: { headers?: Array<{ name: string; value: string }> };
  }>(
    `https://gmail.googleapis.com/gmail/v1/users/me/messages/${encodeURIComponent(messageId)}?format=metadata&metadataHeaders=From&metadataHeaders=Subject&metadataHeaders=Message-ID`,
  );
  const headers = meta.payload?.headers || [];
  const h = (name: string) => headers.find((x) => x.name.toLowerCase() === name)?.value || '';
  const to = h('from');
  const rawSubject = h('subject') || 'Xabar';
  const subject = /^re:/i.test(rawSubject) ? rawSubject : `Re: ${rawSubject}`;
  const origId = h('message-id');
  const utf8Mime = [
    `To: ${to}`,
    `Subject: =?UTF-8?B?${btoa(unescape(encodeURIComponent(subject)))}?=`,
    ...(origId ? [`In-Reply-To: ${origId}`, `References: ${origId}`] : []),
    'MIME-Version: 1.0',
    'Content-Type: text/plain; charset=UTF-8',
    '',
    body,
  ].join('\r\n');
  const bytes = new TextEncoder().encode(utf8Mime);
  let bin = '';
  bytes.forEach((b) => {
    bin += String.fromCharCode(b);
  });
  const raw = btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return googleApiFetch<{ id: string }>('https://gmail.googleapis.com/gmail/v1/users/me/messages/send', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ raw, ...(meta.threadId ? { threadId: meta.threadId } : {}) }),
  });
}

export interface GoogleTaskItem {
  id: string;
  title: string;
  due?: string;
  notes?: string;
}

export async function listGoogleTasks(maxResults = 20): Promise<GoogleTaskItem[]> {
  const data = await googleApiFetch<{
    items?: Array<{ id?: string; title?: string; due?: string; notes?: string }>;
  }>(
    `https://tasks.googleapis.com/v1/lists/@default/tasks?showCompleted=false&maxResults=${maxResults}`,
  );
  return (data.items || []).map((t) => ({
    id: String(t.id || ''),
    title: String(t.title || '(Nomsiz)'),
    due: t.due,
    notes: t.notes,
  }));
}

export async function createGoogleTask(input: {
  title: string;
  notes?: string;
  due?: string;
}): Promise<GoogleTaskItem> {
  const body: Record<string, unknown> = { title: input.title };
  if (input.notes) body['notes'] = input.notes;
  if (input.due) {
    const due = input.due.trim();
    if (/^\d{4}-\d{2}-\d{2}$/.test(due)) body['due'] = `${due}T00:00:00.000Z`;
    else if (due.endsWith('Z')) body['due'] = due;
    else if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(due)) body['due'] = `${due.slice(0, 16)}:00.000Z`;
    else body['due'] = due;
  }
  const data = await googleApiFetch<{ id?: string; title?: string; due?: string }>(
    'https://tasks.googleapis.com/v1/lists/@default/tasks',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    },
  );
  return {
    id: String(data.id || ''),
    title: data.title || input.title,
    due: data.due,
  };
}

export async function searchYouTube(
  query: string,
  maxResults = 5,
): Promise<Array<{ videoId: string; title: string; channel: string }>> {
  const params = new URLSearchParams({
    part: 'snippet',
    type: 'video',
    maxResults: String(maxResults),
    q: query,
  });
  const data = await googleApiFetch<{
    items?: Array<{
      id?: { videoId?: string };
      snippet?: { title?: string; channelTitle?: string };
    }>;
  }>(`https://www.googleapis.com/youtube/v3/search?${params.toString()}`);
  return (data.items || []).map((it) => ({
    videoId: String(it.id?.videoId || ''),
    title: String(it.snippet?.title || ''),
    channel: String(it.snippet?.channelTitle || ''),
  }));
}
