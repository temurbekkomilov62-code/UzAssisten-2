import { BlockedAppsPolicy } from '../domain/blockedAppsPolicy';
import { openNativeOrWebUrl } from './nativeBridge';
import { StorageService } from './storage';
import type { PhoneAppEntry } from '../types/models';

export const PHONE_APPS_CATALOG: PhoneAppEntry[] = [
  {
    packageName: 'org.telegram.messenger',
    label: 'Telegram',
    category: 'Messaging',
    webUrl: 'https://web.telegram.org',
    supportedActions: ['open', 'message', 'search', 'share'],
  },
  {
    packageName: 'com.whatsapp',
    label: 'WhatsApp',
    category: 'Messaging',
    webUrl: 'https://web.whatsapp.com',
    supportedActions: ['open', 'message', 'call', 'share'],
  },
  {
    packageName: 'com.google.android.youtube',
    label: 'YouTube',
    category: 'Media',
    webUrl: 'https://www.youtube.com',
    supportedActions: ['open', 'search'],
  },
  {
    packageName: 'com.google.android.gm',
    label: 'Gmail',
    category: 'Productivity',
    webUrl: 'https://mail.google.com',
    supportedActions: ['open', 'email', 'search'],
  },
  {
    packageName: 'com.google.android.apps.maps',
    label: 'Google Maps',
    category: 'Navigation',
    webUrl: 'https://maps.google.com',
    supportedActions: ['open', 'navigate', 'search'],
  },
  {
    packageName: 'com.instagram.android',
    label: 'Instagram',
    category: 'Social',
    webUrl: 'https://www.instagram.com',
    supportedActions: ['open', 'message', 'share', 'search'],
  },
  {
    packageName: 'com.github.android',
    label: 'GitHub',
    category: 'Developer',
    webUrl: 'https://github.com',
    supportedActions: ['open', 'search'],
  },
  {
    packageName: 'com.google.android.calendar',
    label: 'Google Calendar',
    category: 'Productivity',
    webUrl: 'https://calendar.google.com',
    supportedActions: ['open', 'calendar'],
  },
  {
    packageName: 'com.android.chrome',
    label: 'Chrome / Browser',
    category: 'Browser',
    webUrl: 'https://www.google.com',
    supportedActions: ['open', 'search'],
  },
  {
    packageName: 'com.android.dialer',
    label: 'Telefon (Dialer)',
    category: 'System',
    webUrl: 'tel:',
    supportedActions: ['call', 'open'],
  },
  {
    packageName: 'com.android.mms',
    label: 'SMS / Xabarlar',
    category: 'System',
    webUrl: 'sms:',
    supportedActions: ['sms', 'open'],
  },
  {
    packageName: 'com.spotify.music',
    label: 'Spotify',
    category: 'Media',
    webUrl: 'https://open.spotify.com',
    supportedActions: ['open', 'search'],
  },
  {
    packageName: 'uz.uzum.bank',
    label: 'Uzum Bank',
    category: 'Finance',
    webUrl: 'https://uzumbank.uz',
    supportedActions: ['open'],
  },
  {
    packageName: 'air.com.ssdsoftwaresolutions.clickuz',
    label: 'Click Up',
    category: 'Finance',
    webUrl: 'https://click.uz',
    supportedActions: ['open'],
  },
  {
    packageName: 'uz.dida.payme',
    label: 'Payme',
    category: 'Finance',
    webUrl: 'https://payme.uz',
    supportedActions: ['open'],
  },
];

const APP_ALIASES: Record<string, string> = {
  tg: 'org.telegram.messenger',
  telegram: 'org.telegram.messenger',
  wa: 'com.whatsapp',
  whatsapp: 'com.whatsapp',
  yt: 'com.google.android.youtube',
  youtube: 'com.google.android.youtube',
  pochta: 'com.google.android.gm',
  email: 'com.google.android.gm',
  gmail: 'com.google.android.gm',
  xarita: 'com.google.android.apps.maps',
  maps: 'com.google.android.apps.maps',
  insta: 'com.instagram.android',
  instagram: 'com.instagram.android',
  kalendar: 'com.google.android.calendar',
  taqvim: 'com.google.android.calendar',
  brauzer: 'com.android.chrome',
  chrome: 'com.android.chrome',
  telefon: 'com.android.dialer',
  dialer: 'com.android.dialer',
  sms: 'com.android.mms',
  xabar: 'com.android.mms',
  musiqa: 'com.spotify.music',
  spotify: 'com.spotify.music',
};

export function getAllPhoneApps(): PhoneAppEntry[] {
  const custom = StorageService.getCustomApps();
  const seen = new Set(custom.map((c) => c.packageName));
  return [...custom, ...PHONE_APPS_CATALOG.filter((a) => !seen.has(a.packageName))];
}

export function resolveCatalogApp(query: string): PhoneAppEntry | undefined {
  const q = query.trim().toLowerCase();
  if (!q) return undefined;
  const all = getAllPhoneApps();
  const aliasPkg = APP_ALIASES[q];
  if (aliasPkg) {
    const byAlias = all.find((a) => a.packageName === aliasPkg);
    if (byAlias) return byAlias;
  }
  return all.find(
    (app) => app.label.toLowerCase().includes(q) || app.packageName.toLowerCase().includes(q),
  );
}

export interface AppActionPayload {
  packageName: string;
  appLabel: string;
  action: string;
  target: string;
  text: string;
  title: string;
}

export function executeWebAppAction(
  payload: AppActionPayload,
  blockedApps: string[],
): { ok: boolean; message: string; openedUrl?: string } {
  const blockCheck = BlockedAppsPolicy.checkAction(
    payload.packageName,
    payload.appLabel,
    payload.target,
    blockedApps,
  );
  if (blockCheck.blocked) {
    return { ok: false, message: blockCheck.reason || BlockedAppsPolicy.BLOCKED_MESSAGE_UZ };
  }

  const app = resolveCatalogApp(payload.packageName) || resolveCatalogApp(payload.appLabel);
  const action = (payload.action || 'open').toLowerCase();
  const q = encodeURIComponent(payload.text || payload.target || '');
  let url = app?.webUrl || 'https://www.google.com';
  let nativeSchemeUrl: string | undefined;

  if (action === 'share' && typeof navigator !== 'undefined' && navigator.share) {
    navigator
      .share({
        title: payload.title || payload.appLabel,
        text: payload.text || payload.target,
        url: app?.webUrl && app.webUrl.startsWith('http') ? app.webUrl : undefined,
      })
      .catch(() => {
        // ignore user-cancelled share
      });
    return {
      ok: true,
      message: `${payload.appLabel || 'Ilova'} ulashish oynasi ochildi`,
      openedUrl: app?.webUrl,
    };
  }

  if (action === 'email' || payload.appLabel.toLowerCase().includes('gmail')) {
    url = `mailto:${encodeURIComponent(payload.target)}?subject=${encodeURIComponent(payload.title)}&body=${encodeURIComponent(payload.text)}`;
    nativeSchemeUrl = url;
  } else if (action === 'call' && payload.target) {
    url = `tel:${payload.target.replace(/\s+/g, '')}`;
    nativeSchemeUrl = url;
  } else if (action === 'sms' && payload.target) {
    url = `sms:${payload.target.replace(/\s+/g, '')}?body=${encodeURIComponent(payload.text)}`;
    nativeSchemeUrl = url;
  } else if (action === 'navigate' && (payload.target || payload.text)) {
    const dest = encodeURIComponent(payload.target || payload.text);
    url = `https://www.google.com/maps/search/?api=1&query=${dest}`;
    nativeSchemeUrl = `geo:0,0?q=${dest}`;
  } else if (action === 'search') {
    if (payload.packageName.includes('youtube')) {
      url = `https://www.youtube.com/results?search_query=${q}`;
      nativeSchemeUrl = `vnd.youtube://results?search_query=${q}`;
    } else if (payload.packageName.includes('maps')) {
      url = `https://www.google.com/maps/search/?api=1&query=${q}`;
      nativeSchemeUrl = `geo:0,0?q=${q}`;
    } else if (payload.packageName.includes('github')) {
      url = `https://github.com/search?q=${q}`;
    } else if (payload.packageName.includes('spotify')) {
      url = `https://open.spotify.com/search/${q}`;
      nativeSchemeUrl = `spotify:search:${q}`;
    } else if (app?.webUrl && app.webUrl.includes('{q}')) {
      url = app.webUrl.replace('{q}', q);
    } else {
      url = `https://www.google.com/search?q=${encodeURIComponent(`${payload.appLabel} ${payload.text || payload.target}`.trim())}`;
    }
  } else if (action === 'message' && payload.packageName.includes('telegram')) {
    const clean = payload.target.replace(/^@/, '');
    if (clean) {
      url = `https://t.me/${encodeURIComponent(clean)}`;
      nativeSchemeUrl = `tg://resolve?domain=${encodeURIComponent(clean)}`;
    } else {
      url = 'https://web.telegram.org';
      nativeSchemeUrl = `tg://msg?text=${encodeURIComponent(payload.text || '')}`;
    }
  } else if (action === 'message' && payload.packageName.includes('whatsapp') && payload.target) {
    const digits = payload.target.replace(/[^\d]/g, '');
    url = `https://wa.me/${digits}?text=${encodeURIComponent(payload.text)}`;
    nativeSchemeUrl = `whatsapp://send?phone=${digits}&text=${encodeURIComponent(payload.text)}`;
  } else if (payload.packageName.includes('instagram')) {
    const handle = payload.target.replace(/^@/, '').trim();
    if (handle) {
      url = `https://www.instagram.com/${encodeURIComponent(handle)}/`;
      nativeSchemeUrl = `instagram://user?username=${encodeURIComponent(handle)}`;
    } else {
      nativeSchemeUrl = 'instagram://';
    }
  } else if (action === 'calendar') {
    url = `https://calendar.google.com/calendar/render?action=TEMPLATE&text=${encodeURIComponent(payload.title || payload.text)}&details=${encodeURIComponent(payload.text)}`;
  } else if (payload.packageName.includes('telegram')) {
    nativeSchemeUrl = 'tg://';
  } else if (payload.packageName.includes('whatsapp')) {
    nativeSchemeUrl = 'whatsapp://';
  }

  openNativeOrWebUrl(url, nativeSchemeUrl);

  return {
    ok: true,
    message: `${payload.appLabel || 'Ilova'} (${action}) ishga tushirildi`,
    openedUrl: url,
  };
}
