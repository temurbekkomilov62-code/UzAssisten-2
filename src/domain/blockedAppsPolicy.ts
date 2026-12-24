export interface AppBlockDecision {
  blocked: boolean;
  reason?: string;
}

const DEFAULT_BLOCKED_PACKAGES: string[] = [
  'uz.uzum.bank',
  'uz.uzumbank.app',
  'air.com.ssdsoftwaresolutions.clickuz',
  'uz.dida.payme',
  'com.payme.uz',
  'uz.kapitalbank.android',
  'uz.sqb.mobile',
  'com.fido.nbu.milliy',
  'uz.agrobank.mobile',
  'uz.ipak.app',
  'uz.hamkorbank.mobile',
  'uz.asakabank.mobile',
  'uz.alif.mobi',
  'uz.tbc.bank',
  'uz.anorbank.app',
  'uz.xalq.bank',
  'uz.mikrokreditbank.app',
  'uz.trastbank.app',
  'uz.turonbank.mobile',
  'uz.tengebank.app',
  'uz.qqb.mobile',
  'uz.garantbank.app',
  'uz.avobank.app',
  'uz.paynet.app',
  'uz.oson.app',
];

const PAYMENT_DOMAIN_KEYWORDS: string[] = [
  'click.uz',
  'payme.uz',
  'uzumbank.uz',
  'my.gov.uz/pay',
  'kapitalbank.uz',
  'paynet.uz',
  'oson.uz',
  'alif.uz',
];

const BANKING_APP_LABELS: string[] = [
  'click',
  'payme',
  'uzum bank',
  'uzumbank',
  'kapitalbank',
  'milliy',
  'sqb',
  'agrobank',
  'ipak yoli',
  'hamkor',
  'asaka',
  'alif',
  'tbc bank',
  'anorbank',
  'xalq banki',
  'paynet',
  'oson',
];

const BLOCKED_MESSAGE_UZ =
  "Xavfsizlik sababli moliyaviy va bank ilovalari UzAssistent'dan bloklangan.";

export const BlockedAppsPolicy = {
  DEFAULT_BLOCKED_PACKAGES,
  PAYMENT_DOMAIN_KEYWORDS,
  BANKING_APP_LABELS,
  BLOCKED_MESSAGE_UZ,

  checkAction(
    packageName: string,
    appLabel: string,
    target: string,
    blockedPackages: string[] = DEFAULT_BLOCKED_PACKAGES,
  ): AppBlockDecision {
    const pkg = packageName.trim().toLowerCase();
    const label = appLabel.trim().toLowerCase();
    const tgt = target.trim().toLowerCase();

    if (pkg && blockedPackages.some((b) => b.toLowerCase() === pkg)) {
      return { blocked: true, reason: BLOCKED_MESSAGE_UZ };
    }
    if (label && BANKING_APP_LABELS.some((k) => label.includes(k))) {
      return { blocked: true, reason: BLOCKED_MESSAGE_UZ };
    }
    if (tgt && PAYMENT_DOMAIN_KEYWORDS.some((k) => tgt.includes(k))) {
      return { blocked: true, reason: BLOCKED_MESSAGE_UZ };
    }
    return { blocked: false };
  },
};
