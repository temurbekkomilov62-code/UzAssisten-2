export interface BlockedAppEntry {
  packageName: string;
  label: string;
  keywords: string[];
}

export const BLOCKED_MESSAGE_UZ = 'Bu ilova xavfsizlik uchun bloklangan.';

export const BLOCKED_PAYMENT_DOMAINS = [
  'click.uz',
  'payme.uz',
  'paycom.uz',
  'uzumbank.uz',
  'apelsin.uz',
  'paynet.uz',
  'uzcard.uz',
  'humocard.uz',
  'anorbank.uz',
  'kapitalbank.uz',
  'tbcbank.uz',
  'hamkorbank.uz',
  'ipotekabank.uz',
  'agrobank.uz',
  'xazna.uz',
  'sqb.uz',
  'asakabank.uz',
  'zoomrad.uz',
  'nbu.uz',
  'ipakyulibank.uz',
  'tengebank.uz',
];

export const DEFAULT_BLOCKED_APPS: BlockedAppEntry[] = [
  { packageName: 'air.com.ssdsoftwaresolutions.clickuz', label: 'Click Up', keywords: ['click', 'clickup', 'click uz'] },
  { packageName: 'uz.dida.payme', label: 'Payme', keywords: ['payme'] },
  { packageName: 'uz.uzum.app', label: 'Uzum', keywords: ['uzum'] },
  { packageName: 'uz.uzum.bank', label: 'Uzum Bank', keywords: ['uzum bank', 'uzumbank', 'apelsin'] },
  { packageName: 'uz.paynet.android', label: 'Paynet', keywords: ['paynet'] },
  { packageName: 'uz.uzcard.mobile', label: 'Uzcard', keywords: ['uzcard'] },
  { packageName: 'uz.humo.app', label: 'Humo', keywords: ['humo', 'humocard'] },
  { packageName: 'uz.kapitalbank.app', label: 'Kapitalbank', keywords: ['kapitalbank', 'kapital bank'] },
  { packageName: 'uz.anorbank.app', label: 'Anorbank', keywords: ['anorbank', 'anor bank'] },
  { packageName: 'uz.tbc.mobile', label: 'TBC UZ', keywords: ['tbc', 'tbc uz'] },
  { packageName: 'uz.hamkorbank.mobile', label: 'Hamkorbank', keywords: ['hamkorbank', 'hamkor bank'] },
  { packageName: 'uz.ipotekabank.mobile', label: 'Ipotekabank', keywords: ['ipotekabank', 'ipoteka bank'] },
  { packageName: 'uz.agrobank.mobile', label: 'Agrobank', keywords: ['agrobank', 'agro bank'] },
  { packageName: 'uz.xb.mobile', label: 'Xalq banki', keywords: ['xalq bank', 'xazna'] },
  { packageName: 'uz.sqb.mobile', label: 'SQB Mobile (Joyda)', keywords: ['sqb', 'joyda'] },
  { packageName: 'uz.asakabank.mobile', label: 'Asakabank', keywords: ['asakabank', 'asaka bank'] },
  { packageName: 'uz.aloqabank.zoomrad', label: 'Zoomrad (Aloqabank)', keywords: ['zoomrad', 'aloqabank'] },
  { packageName: 'uz.nbu.milliy', label: 'Milliy (NBU)', keywords: ['milliy', 'nbu'] },
  { packageName: 'uz.ipakyulibank.mobile', label: "Ipak Yo'li Bank", keywords: ['ipak yuli', "ipak yo'li", 'ipakyuli'] },
  { packageName: 'uz.tengebank.app', label: 'Tenge Bank', keywords: ['tengebank', 'tenge bank'] },
  { packageName: 'com.paypal.android.p2pmobile', label: 'PayPal', keywords: ['paypal'] },
];

export const DEFAULT_BLOCKED_PACKAGES = DEFAULT_BLOCKED_APPS.map((a) => a.packageName);

export function displayBlockedLabel(pkg: string): string {
  const hit = DEFAULT_BLOCKED_APPS.find((a) => a.packageName.toLowerCase() === pkg.trim().toLowerCase());
  return hit ? hit.label : pkg;
}

export function isBlockedPaymentUrl(rawUrl: string): boolean {
  const clean = rawUrl
    .trim()
    .toLowerCase()
    .replace(/^https?:\/\//, '')
    .split('/')[0]
    .split('?')[0]
    .split('#')[0]
    .split(':')[0]
    .replace(/^www\./, '');
  if (!clean) return false;
  return BLOCKED_PAYMENT_DOMAINS.some((domain) => clean === domain || clean.endsWith(`.${domain}`));
}

export function isBlockedAppQuery(query: string, blockedPackages: string[]): boolean {
  if (!query.trim() || blockedPackages.length === 0) return false;
  const q = query.trim().toLowerCase();
  return blockedPackages.some((pkg) => {
    const cleanPkg = pkg.trim().toLowerCase();
    if (!cleanPkg) return false;
    if (q === cleanPkg) return true;
    const entry = DEFAULT_BLOCKED_APPS.find((a) => a.packageName.toLowerCase() === cleanPkg);
    if (entry) {
      return q.includes(entry.label.toLowerCase()) || entry.keywords.some((k) => q.includes(k));
    }
    return q.includes(cleanPkg);
  });
}
