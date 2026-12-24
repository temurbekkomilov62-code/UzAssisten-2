interface CapacitorLocalNotificationsPlugin {
  requestPermissions?: () => Promise<{ display?: string }>;
  checkPermissions?: () => Promise<{ display?: string }>;
  schedule?: (options: {
    notifications: Array<{
      id: number;
      title: string;
      body: string;
      schedule?: {
        at?: Date;
        repeats?: boolean;
        every?: 'day' | 'hour' | 'minute';
        on?: { hour?: number; minute?: number };
        allowWhileIdle?: boolean;
      };
      smallIcon?: string;
    }>;
  }) => Promise<unknown>;
  cancel?: (options: { notifications: Array<{ id: number }> }) => Promise<unknown>;
}

interface CapacitorGlobal {
  isNativePlatform?: () => boolean;
  getPlatform?: () => string;
  Plugins?: {
    LocalNotifications?: CapacitorLocalNotificationsPlugin;
  };
}

function getCapacitor(): CapacitorGlobal | undefined {
  if (typeof window === 'undefined') return undefined;
  return (window as unknown as { Capacitor?: CapacitorGlobal }).Capacitor;
}

export function isCapacitorNativeApp(): boolean {
  const cap = getCapacitor();
  if (cap?.isNativePlatform) {
    try {
      return Boolean(cap.isNativePlatform());
    } catch {
      return false;
    }
  }
  if (typeof window !== 'undefined') {
    return window.location.protocol === 'capacitor:' || window.location.protocol === 'file:';
  }
  return false;
}

export function isAndroidEnvironment(): boolean {
  const cap = getCapacitor();
  if (cap?.getPlatform) {
    try {
      if (cap.getPlatform() === 'android') return true;
    } catch {
      // ignore
    }
  }
  if (typeof navigator !== 'undefined') {
    return /android/i.test(navigator.userAgent);
  }
  return false;
}

export async function requestAppNotificationPermission(): Promise<boolean> {
  const capPlugin = getCapacitor()?.Plugins?.LocalNotifications;
  if (capPlugin?.requestPermissions) {
    try {
      const res = await capPlugin.requestPermissions();
      return res?.display === 'granted';
    } catch {
      // fall through
    }
  }
  if (typeof Notification !== 'undefined') {
    if (Notification.permission === 'granted') return true;
    if (Notification.permission !== 'denied') {
      try {
        const perm = await Notification.requestPermission();
        return perm === 'granted';
      } catch {
        return false;
      }
    }
  }
  return false;
}

export async function scheduleAppReminder(params: {
  id?: number;
  title: string;
  body: string;
  triggerAtMs: number;
  repeatDailyHour?: number;
  repeatDailyMinute?: number;
}): Promise<{ scheduled: boolean; via: 'capacitor' | 'web' | 'timer' }> {
  const notifId = params.id ?? Math.floor((Date.now() % 1_000_000) + Math.random() * 1000);
  const capPlugin = getCapacitor()?.Plugins?.LocalNotifications;

  if (capPlugin?.schedule) {
    try {
      await requestAppNotificationPermission();
      const schedule =
        typeof params.repeatDailyHour === 'number'
          ? {
              on: {
                hour: params.repeatDailyHour,
                minute: params.repeatDailyMinute ?? 0,
              },
              repeats: true,
              allowWhileIdle: true,
            }
          : {
              at: new Date(Math.max(Date.now() + 2000, params.triggerAtMs)),
              allowWhileIdle: true,
            };

      await capPlugin.schedule({
        notifications: [
          {
            id: notifId,
            title: params.title,
            body: params.body,
            schedule,
          },
        ],
      });
      return { scheduled: true, via: 'capacitor' };
    } catch {
      // fall back to web Notification API
    }
  }

  const delayMs = Math.max(1000, Math.min(params.triggerAtMs - Date.now(), 2_147_483_647));
  if (typeof Notification !== 'undefined') {
    const granted = await requestAppNotificationPermission();
    if (granted && typeof window !== 'undefined') {
      window.setTimeout(() => {
        try {
          new Notification(params.title, { body: params.body });
        } catch {
          // ignore
        }
      }, delayMs);
      return { scheduled: true, via: 'web' };
    }
  }

  return { scheduled: false, via: 'timer' };
}

export async function cancelAppReminder(id: number): Promise<void> {
  const capPlugin = getCapacitor()?.Plugins?.LocalNotifications;
  if (capPlugin?.cancel) {
    try {
      await capPlugin.cancel({ notifications: [{ id }] });
    } catch {
      // ignore
    }
  }
}

export function openNativeOrWebUrl(webUrl: string, nativeSchemeUrl?: string): void {
  if (typeof window === 'undefined') return;
  const isCustomScheme = Boolean(
    nativeSchemeUrl &&
      !nativeSchemeUrl.startsWith('http://') &&
      !nativeSchemeUrl.startsWith('https://'),
  );

  if (nativeSchemeUrl && (isCapacitorNativeApp() || isAndroidEnvironment()) && isCustomScheme) {
    try {
      const hiddenFrameOrLink = document.createElement('a');
      hiddenFrameOrLink.href = nativeSchemeUrl;
      hiddenFrameOrLink.click();
      if (webUrl && webUrl !== nativeSchemeUrl && webUrl.startsWith('http')) {
        window.setTimeout(() => {
          if (document.visibilityState === 'visible') {
            window.open(webUrl, '_blank', 'noopener,noreferrer');
          }
        }, 900);
      }
      return;
    } catch {
      // fallback below
    }
  }

  try {
    if (webUrl.startsWith('tel:') || webUrl.startsWith('sms:') || webUrl.startsWith('mailto:')) {
      window.location.href = webUrl;
      return;
    }
    const anchor = document.createElement('a');
    anchor.href = webUrl;
    anchor.target = '_blank';
    anchor.rel = 'noopener noreferrer';
    anchor.click();
  } catch {
    // ignore
  }
}
