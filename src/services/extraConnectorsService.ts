import { StorageService } from './storage';

function tokens() {
  return StorageService.getManualConnectorTokens();
}

function tokenError(name: string): never {
  throw new Error(`${name} token kiritilmagan. Connectors bo‘limida kiriting.`);
}

async function readJson(resp: Response): Promise<Record<string, unknown>> {
  const text = await resp.text().catch(() => '');
  try {
    return JSON.parse(text) as Record<string, unknown>;
  } catch {
    return { raw: text };
  }
}

function apiError(prefix: string, status: number, data: Record<string, unknown>): Error {
  const errObj = (data['error'] as Record<string, unknown> | undefined) || undefined;
  const msg =
    (errObj && typeof errObj['message'] === 'string' && errObj['message']) ||
    (typeof data['error'] === 'string' && data['error']) ||
    (typeof data['message'] === 'string' && data['message']) ||
    (typeof data['raw'] === 'string' && data['raw'].slice(0, 160)) ||
    '';
  if (status === 401) return new Error(`${prefix}: token yaroqsiz yoki muddati tugagan (401). Connectors bo‘limida yangilang.`);
  return new Error(`${prefix} (HTTP ${status}): ${msg}`);
}

function corsHint(err: unknown, label: string): Error {
  const msg = err instanceof Error ? err.message : String(err);
  if (/failed to fetch|networkerror|cors/i.test(msg)) {
    return new Error(`${label} API’siga brauzerdan ulanib bo‘lmadi (CORS yoki tarmoq). Internetni tekshiring yoki ilovani APK/Telegram orqali ochib ko‘ring.`);
  }
  return err instanceof Error ? err : new Error(msg);
}

// ==================== INSTAGRAM ====================

export interface InstagramCommentItem {
  id: string;
  text: string;
  username: string;
  timestamp: string;
}

export async function fetchInstagramComments(mediaId: string): Promise<InstagramCommentItem[]> {
  const token = tokens().instagramToken.trim();
  if (!token) tokenError('Instagram Graph');
  const params = new URLSearchParams({
    fields: 'id,text,username,timestamp',
    limit: '20',
    access_token: token,
  });
  try {
    const resp = await fetch(`https://graph.instagram.com/${encodeURIComponent(mediaId)}/comments?${params.toString()}`);
    const data = await readJson(resp);
    if (!resp.ok) throw apiError('Instagram', resp.status, data);
    const arr = Array.isArray(data['data']) ? (data['data'] as Array<Record<string, unknown>>) : [];
    return arr.map((c) => ({
      id: String(c['id'] || ''),
      text: String(c['text'] || ''),
      username: String(c['username'] || ''),
      timestamp: String(c['timestamp'] || ''),
    }));
  } catch (err) {
    throw corsHint(err, 'Instagram');
  }
}

export async function addInstagramComment(mediaId: string, text: string): Promise<{ id: string }> {
  const token = tokens().instagramToken.trim();
  if (!token) tokenError('Instagram Graph');
  try {
    const resp = await fetch(
      `https://graph.instagram.com/${encodeURIComponent(mediaId)}/comments?access_token=${encodeURIComponent(token)}`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: `message=${encodeURIComponent(text)}`,
      },
    );
    const data = await readJson(resp);
    if (!resp.ok) throw apiError('Instagram', resp.status, data);
    return { id: String(data['id'] || '') };
  } catch (err) {
    throw corsHint(err, 'Instagram');
  }
}

export async function fetchInstagramInsights(
  mediaId: string,
  metric = 'impressions,reach,likes,comments,shares',
): Promise<Array<{ name: string; value: string }>> {
  const token = tokens().instagramToken.trim();
  if (!token) tokenError('Instagram Graph');
  const params = new URLSearchParams({ metric, access_token: token });
  try {
    const resp = await fetch(`https://graph.instagram.com/${encodeURIComponent(mediaId)}/insights?${params.toString()}`);
    const data = await readJson(resp);
    if (!resp.ok) throw apiError('Instagram', resp.status, data);
    const arr = Array.isArray(data['data']) ? (data['data'] as Array<Record<string, unknown>>) : [];
    return arr.map((item) => {
      const values = Array.isArray(item['values']) ? (item['values'] as Array<Record<string, unknown>>) : [];
      return {
        name: String(item['name'] || ''),
        value: String(values[0]?.['value'] ?? ''),
      };
    });
  } catch (err) {
    throw corsHint(err, 'Instagram');
  }
}

export async function sendInstagramDm(recipient: string, text: string): Promise<void> {
  const token = tokens().instagramToken.trim();
  if (!token) tokenError('Instagram Graph');
  try {
    const resp = await fetch(`https://graph.instagram.com/me/messages?access_token=${encodeURIComponent(token)}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ recipient: { id: recipient }, message: { text } }),
    });
    const data = await readJson(resp);
    if (!resp.ok) throw apiError('Instagram', resp.status, data);
  } catch (err) {
    throw corsHint(err, 'Instagram');
  }
}

// ==================== SPOTIFY ====================

function spotifyToken(): string {
  const token = tokens().spotifyToken.trim();
  if (!token) tokenError('Spotify');
  return token;
}

export async function searchSpotify(query: string, limit = 5): Promise<Array<{ name: string; artists: string; uri: string }>> {
  const token = spotifyToken();
  const params = new URLSearchParams({ q: query, type: 'track', limit: String(limit) });
  try {
    const resp = await fetch(`https://api.spotify.com/v1/search?${params.toString()}`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    const data = await readJson(resp);
    if (!resp.ok) throw apiError('Spotify', resp.status, data);
    const tracks = (data['tracks'] as Record<string, unknown> | undefined)?.['items'];
    const arr = Array.isArray(tracks) ? (tracks as Array<Record<string, unknown>>) : [];
    return arr.map((t) => ({
      name: String(t['name'] || ''),
      artists: Array.isArray(t['artists'])
        ? (t['artists'] as Array<{ name?: string }>).map((a) => a.name || '').filter(Boolean).join(', ')
        : '',
      uri: String(t['uri'] || ''),
    }));
  } catch (err) {
    throw corsHint(err, 'Spotify');
  }
}

export async function spotifyPlay(uri = ''): Promise<void> {
  const token = spotifyToken();
  try {
    const resp = await fetch('https://api.spotify.com/v1/me/player/play', {
      method: 'PUT',
      headers: {
        Authorization: `Bearer ${token}`,
        ...(uri ? { 'Content-Type': 'application/json' } : {}),
      },
      body: uri ? JSON.stringify({ uris: [uri] }) : undefined,
    });
    if (resp.status === 204 || resp.ok) return;
    const data = await readJson(resp);
    throw apiError('Spotify', resp.status, data);
  } catch (err) {
    throw corsHint(err, 'Spotify');
  }
}

export async function spotifyControl(action: string): Promise<void> {
  const token = spotifyToken();
  const act = action.toLowerCase();
  const map: Record<string, { method: string; path: string }> = {
    play: { method: 'PUT', path: 'play' },
    pause: { method: 'PUT', path: 'pause' },
    next: { method: 'POST', path: 'next' },
    previous: { method: 'POST', path: 'previous' },
    prev: { method: 'POST', path: 'previous' },
  };
  const target = map[act];
  if (!target) throw new Error(`Noma'lum amal: ${action}. play, pause, next yoki previous ishlatilsin.`);
  try {
    const resp = await fetch(`https://api.spotify.com/v1/me/player/${target.path}`, {
      method: target.method,
      headers: { Authorization: `Bearer ${token}` },
    });
    if (resp.status === 204 || resp.ok) return;
    const data = await readJson(resp);
    throw apiError('Spotify', resp.status, data);
  } catch (err) {
    throw corsHint(err, 'Spotify');
  }
}

// ==================== TODOIST ====================

export async function listTodoistTasks(): Promise<Array<{ id: string; content: string; due: string }>> {
  const token = tokens().todoistToken.trim();
  if (!token) tokenError('Todoist');
  try {
    const resp = await fetch('https://api.todoist.com/rest/v2/tasks', {
      headers: { Authorization: `Bearer ${token}` },
    });
    const raw = await resp.text().catch(() => '');
    if (!resp.ok) {
      throw apiError('Todoist', resp.status, { raw, error: resp.status === 401 || resp.status === 403 ? 'token yaroqsiz' : undefined });
    }
    const arr = JSON.parse(raw) as Array<Record<string, unknown>>;
    return (Array.isArray(arr) ? arr : []).map((t) => ({
      id: String(t['id'] || ''),
      content: String(t['content'] || ''),
      due: String((t['due'] as Record<string, unknown> | undefined)?.['string'] || ''),
    }));
  } catch (err) {
    throw corsHint(err, 'Todoist');
  }
}

export async function createTodoistTask(input: {
  content: string;
  due?: string;
  projectId?: string;
}): Promise<{ id: string }> {
  const token = tokens().todoistToken.trim();
  if (!token) tokenError('Todoist');
  const body: Record<string, unknown> = { content: input.content };
  if (input.due) body['due_string'] = input.due;
  if (input.projectId) body['project_id'] = input.projectId;
  try {
    const resp = await fetch('https://api.todoist.com/rest/v2/tasks', {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    const data = await readJson(resp);
    if (!resp.ok) throw apiError('Todoist', resp.status, data);
    return { id: String(data['id'] || '') };
  } catch (err) {
    throw corsHint(err, 'Todoist');
  }
}

export async function completeTodoistTask(taskId: string): Promise<void> {
  const token = tokens().todoistToken.trim();
  if (!token) tokenError('Todoist');
  try {
    const resp = await fetch(`https://api.todoist.com/rest/v2/tasks/${encodeURIComponent(taskId)}/close`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}` },
    });
    if (resp.status === 204 || resp.ok) return;
    const data = await readJson(resp);
    throw apiError('Todoist', resp.status, data);
  } catch (err) {
    throw corsHint(err, 'Todoist');
  }
}

// ==================== TRELLO ====================

function trelloAuth(): string {
  const t = tokens();
  if (!t.trelloKey.trim() || !t.trelloToken.trim()) tokenError('Trello (API key va token)');
  return `key=${encodeURIComponent(t.trelloKey.trim())}&token=${encodeURIComponent(t.trelloToken.trim())}`;
}

async function trelloGet(url: string): Promise<unknown> {
  const resp = await fetch(url);
  const data = await readJson(resp);
  if (!resp.ok) throw apiError('Trello', resp.status, data);
  return data;
}

export async function listTrelloBoards(): Promise<Array<{ id: string; name: string }>> {
  try {
    const data = await trelloGet(`https://api.trello.com/1/members/me/boards?fields=name,url&${trelloAuth()}`);
    const arr = Array.isArray(data) ? (data as Array<Record<string, unknown>>) : [];
    return arr.map((b) => ({ id: String(b['id'] || ''), name: String(b['name'] || '') }));
  } catch (err) {
    throw corsHint(err, 'Trello');
  }
}

export async function listTrelloCards(boardId: string): Promise<Array<{ id: string; name: string }>> {
  try {
    const data = await trelloGet(`https://api.trello.com/1/boards/${encodeURIComponent(boardId)}/cards?fields=name,desc,url&${trelloAuth()}`);
    const arr = Array.isArray(data) ? (data as Array<Record<string, unknown>>) : [];
    return arr.map((c) => ({ id: String(c['id'] || ''), name: String(c['name'] || '') }));
  } catch (err) {
    throw corsHint(err, 'Trello');
  }
}

export async function createTrelloCard(input: { listId: string; name: string; desc?: string }): Promise<{ id: string }> {
  try {
    const url = `https://api.trello.com/1/cards?idList=${encodeURIComponent(input.listId)}&name=${encodeURIComponent(input.name)}&desc=${encodeURIComponent(input.desc || '')}&${trelloAuth()}`;
    const resp = await fetch(url, { method: 'POST' });
    const data = await readJson(resp);
    if (!resp.ok) throw apiError('Trello', resp.status, data);
    return { id: String(data['id'] || '') };
  } catch (err) {
    throw corsHint(err, 'Trello');
  }
}

// ==================== DROPBOX ====================

export async function listDropbox(path = ''): Promise<Array<{ name: string; tag: string; size: number }>> {
  const token = tokens().dropboxToken.trim();
  if (!token) tokenError('Dropbox');
  try {
    const resp = await fetch('https://api.dropboxapi.com/2/files/list_folder', {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ path: path === '/' ? '' : path, limit: 20 }),
    });
    const data = await readJson(resp);
    if (!resp.ok) throw apiError('Dropbox', resp.status, data);
    const arr = Array.isArray(data['entries']) ? (data['entries'] as Array<Record<string, unknown>>) : [];
    return arr.map((e) => ({
      name: String(e['name'] || ''),
      tag: String(e['.tag'] || ''),
      size: Number(e['size'] || 0),
    }));
  } catch (err) {
    throw corsHint(err, 'Dropbox');
  }
}

export async function uploadDropbox(name: string, content: string): Promise<void> {
  const token = tokens().dropboxToken.trim();
  if (!token) tokenError('Dropbox');
  const clean = name.trim().replace(/^\/+/, '') || 'eslatma.txt';
  try {
    const resp = await fetch('https://content.dropboxapi.com/2/files/upload', {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${token}`,
        'Dropbox-API-Arg': JSON.stringify({ path: `/${clean}`, mode: 'overwrite', autorename: true, mute: false }),
        'Content-Type': 'application/octet-stream',
      },
      body: content,
    });
    if (resp.ok) return;
    const data = await readJson(resp);
    throw apiError('Dropbox', resp.status, data);
  } catch (err) {
    throw corsHint(err, 'Dropbox');
  }
}

// ==================== ONEDRIVE ====================

export async function listOneDrive(): Promise<Array<{ id: string; name: string; folder: boolean; size: number }>> {
  const token = tokens().onedriveToken.trim();
  if (!token) tokenError('OneDrive');
  try {
    const resp = await fetch('https://graph.microsoft.com/v1.0/me/drive/root/children?$top=20', {
      headers: { Authorization: `Bearer ${token}` },
    });
    const data = await readJson(resp);
    if (!resp.ok) throw apiError('OneDrive', resp.status, data);
    const arr = Array.isArray(data['value']) ? (data['value'] as Array<Record<string, unknown>>) : [];
    return arr.map((e) => ({
      id: String(e['id'] || ''),
      name: String(e['name'] || ''),
      folder: Boolean(e['folder']),
      size: Number(e['size'] || 0),
    }));
  } catch (err) {
    throw corsHint(err, 'OneDrive');
  }
}

export async function uploadOneDrive(name: string, content: string): Promise<void> {
  const token = tokens().onedriveToken.trim();
  if (!token) tokenError('OneDrive');
  const clean = name.trim().replace(/^\/+/, '') || 'eslatma.txt';
  try {
    const resp = await fetch(
      `https://graph.microsoft.com/v1.0/me/drive/root:/${encodeURIComponent(clean)}:/content`,
      {
        method: 'PUT',
        headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'text/plain; charset=utf-8' },
        body: content,
      },
    );
    if (resp.ok) return;
    const data = await readJson(resp);
    throw apiError('OneDrive', resp.status, data);
  } catch (err) {
    throw corsHint(err, 'OneDrive');
  }
}

// ==================== WHATSAPP BUSINESS ====================

export async function sendWhatsappMessage(to: string, text: string): Promise<void> {
  const t = tokens();
  const token = t.whatsappToken.trim();
  const phoneId = t.whatsappPhoneId.trim();
  if (!token || !phoneId) tokenError('WhatsApp Business (token va Phone Number ID)');
  try {
    const resp = await fetch(`https://graph.facebook.com/v21.0/${encodeURIComponent(phoneId)}/messages`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({
        messaging_product: 'whatsapp',
        to: to.replace(/\D/g, ''),
        type: 'text',
        text: { body: text },
      }),
    });
    if (resp.ok) return;
    const data = await readJson(resp);
    throw apiError('WhatsApp', resp.status, data);
  } catch (err) {
    throw corsHint(err, 'WhatsApp');
  }
}

// ==================== UTILITIES ====================

function weatherDesc(code: number): string {
  if (code === 0) return 'ochiq osmon';
  if (code >= 1 && code <= 3) return 'qisman bulutli';
  if (code === 45 || code === 48) return 'tuman';
  if (code >= 51 && code <= 55) return 'mayda yomg‘ir';
  if (code >= 61 && code <= 65) return 'yomg‘ir';
  if (code >= 71 && code <= 77) return 'qor';
  if (code >= 80 && code <= 82) return 'jala';
  if (code >= 95) return 'momaqaldiroq';
  return 'bulutli';
}

export interface WeatherData {
  place: string;
  temp: string;
  feels: string;
  humidity: string;
  wind: string;
  desc: string;
  forecast: Array<{ date: string; min: string; max: string }>;
}

export async function fetchWeather(city = '', lat?: number, lon?: number): Promise<WeatherData> {
  let latitude = lat;
  let longitude = lon;
  let place = city;
  if (latitude === undefined || longitude === undefined) {
    const name = city.trim() || 'Tashkent';
    const geoResp = await fetch(
      `https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(name)}&count=1&language=uz&format=json`,
    );
    const geo = await readJson(geoResp);
    const results = Array.isArray(geo['results']) ? (geo['results'] as Array<Record<string, unknown>>) : [];
    const first = results[0];
    if (!first) throw new Error(`"${name}" shahri topilmadi. Boshqa nom bilan urinib ko‘ring.`);
    latitude = Number(first['latitude']);
    longitude = Number(first['longitude']);
    place = `${String(first['name'] || name)}${first['country'] ? `, ${String(first['country'])}` : ''}`;
  }
  const params = new URLSearchParams({
    latitude: String(latitude),
    longitude: String(longitude),
    current: 'temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m',
    daily: 'temperature_2m_max,temperature_2m_min',
    timezone: 'auto',
    forecast_days: '3',
  });
  const resp = await fetch(`https://api.open-meteo.com/v1/forecast?${params.toString()}`);
  const data = await readJson(resp);
  if (!resp.ok) throw new Error(`Ob-havo API xatosi (HTTP ${resp.status})`);
  const current = (data['current'] as Record<string, unknown> | undefined) || {};
  const daily = (data['daily'] as Record<string, unknown> | undefined) || {};
  const days = Array.isArray(daily['time']) ? (daily['time'] as string[]) : [];
  const maxArr = Array.isArray(daily['temperature_2m_max']) ? (daily['temperature_2m_max'] as unknown[]) : [];
  const minArr = Array.isArray(daily['temperature_2m_min']) ? (daily['temperature_2m_min'] as unknown[]) : [];
  return {
    place,
    temp: String(current['temperature_2m'] ?? ''),
    feels: String(current['apparent_temperature'] ?? ''),
    humidity: String(current['relative_humidity_2m'] ?? ''),
    wind: String(current['wind_speed_10m'] ?? ''),
    desc: weatherDesc(Number(current['weather_code'] || 0)),
    forecast: days.map((d, i) => ({ date: d, min: String(minArr[i] ?? ''), max: String(maxArr[i] ?? '') })),
  };
}

export async function fetchCurrencyRates(
  from = 'USD',
  targets: string[] = ['UZS', 'RUB', 'EUR'],
): Promise<{ from: string; updated: string; rates: Array<{ code: string; value: string }> }> {
  const base = from.trim().toUpperCase() || 'USD';
  const resp = await fetch(`https://open.er-api.com/v6/latest/${encodeURIComponent(base)}`);
  const data = await readJson(resp);
  if (!resp.ok || data['result'] === 'error') {
    throw new Error(`Valyuta kursi xatosi: ${String(data['error-type'] || `HTTP ${resp.status}`)}`);
  }
  const ratesObj = (data['rates'] as Record<string, unknown> | undefined) || {};
  return {
    from: base,
    updated: String(data['time_last_update_utc'] || ''),
    rates: targets.map((t) => {
      const code = t.trim().toUpperCase();
      const v = Number(ratesObj[code]);
      return { code, value: Number.isFinite(v) && v > 0 ? v.toFixed(2) : 'topilmadi' };
    }),
  };
}

export async function translateText(text: string, from = 'en', to = 'uz'): Promise<string> {
  const source = from.trim().toLowerCase() || 'en';
  const target = to.trim().toLowerCase() || 'uz';
  const params = new URLSearchParams({
    q: text.slice(0, 900),
    langpair: `${source === 'auto' ? 'en' : source}|${target}`,
  });
  const resp = await fetch(`https://api.mymemory.translated.net/get?${params.toString()}`);
  const data = await readJson(resp);
  if (!resp.ok) throw new Error(`Tarjima API xatosi (HTTP ${resp.status})`);
  const translated = (data['responseData'] as Record<string, unknown> | undefined)?.['translatedText'];
  return typeof translated === 'string' ? translated : '';
}

export async function readDocumentText(url: string): Promise<string> {
  const resp = await fetch(url);
  if (!resp.ok) throw new Error(`Hujjat ochilmadi (HTTP ${resp.status})`);
  const contentType = resp.headers.get('content-type') || '';
  const isPdf = contentType.includes('pdf') || /\.pdf(\?|$)/i.test(url);
  if (isPdf) {
    const buf = await resp.arrayBuffer();
    const text = await extractPdfText(new Uint8Array(buf));
    return text;
  }
  const raw = await resp.text();
  return raw
    .replace(/<script[\s\S]*?<\/script>/gi, ' ')
    .replace(/<style[\s\S]*?<\/style>/gi, ' ')
    .replace(/<[^>]+>/g, ' ')
    .replace(/&nbsp;/g, ' ')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 6000);
}

async function extractPdfText(bytes: Uint8Array): Promise<string> {
  const latin = Array.from(bytes, (b) => String.fromCharCode(b)).join('');
  const out: string[] = [];
  const streamRegex = /stream\r?\n([\s\S]*?)\r?\nendstream/g;
  let match: RegExpExecArray | null;
  while ((match = streamRegex.exec(latin)) !== null) {
    const chunk = match[1];
    let content = chunk;
    try {
      if (typeof DecompressionStream !== 'undefined') {
        const raw = Uint8Array.from(chunk, (c) => c.charCodeAt(0) & 0xff);
        const ds = new DecompressionStream('deflate');
        const writer = ds.writable.getWriter();
        void writer.write(raw);
        void writer.close();
        const ab = await new Response(ds.readable).arrayBuffer();
        content = Array.from(new Uint8Array(ab), (b) => String.fromCharCode(b)).join('');
      }
    } catch {
      // stream not compressed; use raw
    }
    const tokens = content.match(/\((?:\\.|[^\\)])*\)/g) || [];
    const line = tokens
      .map((t) =>
        t
          .slice(1, -1)
          .replace(/\\([()\\])/g, '$1'),
      )
      .join('')
      .replace(/[^\x20-\x7e\n]/g, '')
      .trim();
    if (line.length > 2) out.push(line);
  }
  return out.join('\n').slice(0, 6000);
}
