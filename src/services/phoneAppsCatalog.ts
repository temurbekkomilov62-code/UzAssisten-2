import { BlockedAppsPolicy } from '../domain/blockedAppsPolicy';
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
    supportedActions: ['open', 'message', 'call'],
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

export function resolveCatalogApp(query: string): PhoneAppEntry | undefined {
  const q = query.trim().toLowerCase();
  if (!q) return undefined;
  return PHONE_APPS_CATALOG.find(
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

  if (action === 'email' || payload.appLabel.toLowerCase().includes('gmail')) {
    url = `mailto:${encodeURIComponent(payload.target)}?subject=${encodeURIComponent(payload.title)}&body=${encodeURIComponent(payload.text)}`;
  } else if (action === 'call' && payload.target) {
    url = `tel:${payload.target.replace(/\s+/g, '')}`;
  } else if (action === 'sms' && payload.target) {
    url = `sms:${payload.target.replace(/\s+/g, '')}?body=${encodeURIComponent(payload.text)}`;
  } else if (action === 'navigate' && (payload.target || payload.text)) {
    url = `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(payload.target || payload.text)}`;
  } else if (action === 'search') {
    if (payload.packageName.includes('youtube')) {
      url = `https://www.youtube.com/results?search_query=${q}`;
    } else if (payload.packageName.includes('maps')) {
      url = `https://www.google.com/maps/search/?api=1&query=${q}`;
    } else if (payload.packageName.includes('github')) {
      url = `https://github.com/search?q=${q}`;
    } else {
      url = `https://www.google.com/search?q=${q}`;
    }
  } else if (action === 'message' && payload.packageName.includes('telegram') && payload.target) {
    const clean = payload.target.replace(/^@/, '');
    url = `https://t.me/${encodeURIComponent(clean)}`;
  } else if (action === 'message' && payload.packageName.includes('whatsapp') && payload.target) {
    const digits = payload.target.replace(/[^\d]/g, '');
    url = `https://wa.me/${digits}?text=${encodeURIComponent(payload.text)}`;
  } else if (action === 'calendar') {
    url = `https://calendar.google.com/calendar/render?action=TEMPLATE&text=${encodeURIComponent(payload.title || payload.text)}&details=${encodeURIComponent(payload.text)}`;
  }

  try {
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.target = '_blank';
    anchor.rel = 'noopener noreferrer';
    anchor.click();
  } catch {
    // ignore headless block
  }

  return {
    ok: true,
    message: `${payload.appLabel || 'Ilova'} (${action}) ishga tushirildi`,
    openedUrl: url,
  };
}
