import { STRINGS_EN, STRINGS_RU, STRINGS_UZ, StringsMap } from './translations';
import type { AppLanguage, PromptLang } from '../types/models';

export function resolveLanguageTag(lang: AppLanguage): PromptLang {
  if (lang === 'UZ') return 'UZ';
  if (lang === 'RU') return 'RU';
  if (lang === 'EN') return 'EN';
  const nav = (typeof navigator !== 'undefined' ? navigator.language : 'uz').toLowerCase();
  if (nav.startsWith('ru')) return 'RU';
  if (nav.startsWith('en')) return 'EN';
  return 'UZ';
}

export function getStrings(lang: AppLanguage): StringsMap {
  const resolved = resolveLanguageTag(lang);
  if (resolved === 'RU') return STRINGS_RU;
  if (resolved === 'EN') return STRINGS_EN;
  return STRINGS_UZ;
}

export function formatString(template: string, ...args: Array<string | number>): string {
  if (!args.length) return template;
  let out = template;
  args.forEach((arg, idx) => {
    const pos = idx + 1;
    out = out
      .replace(new RegExp(`%${pos}\\$[sd]`, 'g'), String(arg))
      .replace(new RegExp(`%${pos}\\$\\.\\d+f`, 'g'), String(arg));
  });
  let cursor = 0;
  out = out.replace(/%[sd]/g, () => {
    const v = args[cursor++];
    return v !== undefined ? String(v) : '';
  });
  return out;
}

export function createTranslator(lang: AppLanguage) {
  const dict = getStrings(lang);
  const fallback = STRINGS_UZ;
  return (key: string, ...args: Array<string | number>): string => {
    const raw = dict[key] ?? fallback[key] ?? key;
    return formatString(raw, ...args);
  };
}
