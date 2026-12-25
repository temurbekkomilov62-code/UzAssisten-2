import { isCapacitorNativeApp } from './nativeBridge';

interface TelegramUser {
  id: number;
  first_name?: string;
  last_name?: string;
  username?: string;
  language_code?: string;
}

interface TelegramBackButton {
  isVisible?: boolean;
  show: () => void;
  hide: () => void;
  onClick: (cb: () => void) => void;
  offClick: (cb: () => void) => void;
}

interface TelegramHapticFeedback {
  impactOccurred?: (style: 'light' | 'medium' | 'heavy' | 'rigid' | 'soft') => void;
  notificationOccurred?: (type: 'error' | 'success' | 'warning') => void;
}

interface TelegramWebAppInstance {
  initData?: string;
  initDataUnsafe?: {
    user?: TelegramUser;
  };
  colorScheme?: 'light' | 'dark';
  ready: () => void;
  expand: () => void;
  setHeaderColor?: (color: string) => void;
  setBackgroundColor?: (color: string) => void;
  enableClosingConfirmation?: () => void;
  BackButton?: TelegramBackButton;
  HapticFeedback?: TelegramHapticFeedback;
}

function getTelegramGlobal(): TelegramWebAppInstance | undefined {
  if (typeof window === 'undefined') return undefined;
  return (window as unknown as { Telegram?: { WebApp?: TelegramWebAppInstance } }).Telegram?.WebApp;
}

export function isTelegramMiniApp(): boolean {
  const tg = getTelegramGlobal();
  if (!tg) return false;
  if (tg.initData && tg.initData.length > 0) return true;
  if (typeof window !== 'undefined') {
    const hash = window.location.hash || '';
    const search = window.location.search || '';
    return hash.includes('tgWebAppData') || search.includes('tgWebAppPlatform');
  }
  return false;
}

export function isStaticHosting(): boolean {
  if (typeof window === 'undefined') return false;
  const host = window.location.hostname.toLowerCase();
  return (
    host.endsWith('.github.io') ||
    host.endsWith('.pages.dev') ||
    host.endsWith('.netlify.app') ||
    window.location.protocol === 'file:'
  );
}

/**
 * Returns true when running in a serverless frontend runtime (Android APK,
 * Telegram Mini App, or static GitHub Pages) with no Express proxy backend.
 */
export function isDirectServerlessRuntime(): boolean {
  return isCapacitorNativeApp() || isTelegramMiniApp() || isStaticHosting();
}

export function getTelegramUser(): TelegramUser | undefined {
  return getTelegramGlobal()?.initDataUnsafe?.user;
}

export function initTelegramMiniApp(): void {
  const tg = getTelegramGlobal();
  if (!tg || !isTelegramMiniApp()) return;
  try {
    tg.ready();
    tg.expand();
    tg.setHeaderColor?.('#0B0E14');
    tg.setBackgroundColor?.('#0B0E14');
    tg.enableClosingConfirmation?.();
  } catch {
    // ignore older Telegram client WebApp API mismatches
  }
}

let activeBackHandler: (() => void) | null = null;

export function syncTelegramBackButton(visible: boolean, onBack: () => void): () => void {
  const tg = getTelegramGlobal();
  const btn = tg?.BackButton;
  if (!tg || !btn || !isTelegramMiniApp()) {
    return () => undefined;
  }

  try {
    if (activeBackHandler) {
      btn.offClick(activeBackHandler);
      activeBackHandler = null;
    }
    if (visible) {
      activeBackHandler = onBack;
      btn.onClick(onBack);
      btn.show();
    } else {
      btn.hide();
    }
  } catch {
    // ignore
  }

  return () => {
    try {
      if (activeBackHandler === onBack) {
        btn.offClick(onBack);
        activeBackHandler = null;
      }
    } catch {
      // ignore
    }
  };
}

export function triggerTelegramHaptic(style: 'light' | 'medium' | 'success' | 'error' = 'light'): void {
  const hf = getTelegramGlobal()?.HapticFeedback;
  if (!hf || !isTelegramMiniApp()) return;
  try {
    if (style === 'success' || style === 'error') {
      hf.notificationOccurred?.(style);
    } else {
      hf.impactOccurred?.(style);
    }
  } catch {
    // ignore
  }
}

export function openExternalUrl(url: string): void {
  if (typeof window === 'undefined' || !url) return;
  const tg = getTelegramGlobal() as (TelegramWebAppInstance & { openLink?: (u: string) => void }) | undefined;
  if (isTelegramMiniApp() && tg?.openLink) {
    try {
      tg.openLink(url);
      return;
    } catch {
      // fall through
    }
  }
  const a = document.createElement('a');
  a.href = url;
  a.target = '_blank';
  a.rel = 'noopener noreferrer';
  a.click();
}

