import type { Focus, SearchMode } from '../types/models';

export type DiscoverCategory =
  | 'ALL'
  | 'AGENT'
  | 'CREATIVE'
  | 'CODE'
  | 'RESEARCH'
  | 'TEXT'
  | 'FINANCE'
  | 'EDU';

export interface DiscoverTemplateDef {
  id: string;
  category: DiscoverCategory;
  titleKey: string;
  descKey: string;
  promptKey: string;
  mode: SearchMode;
  focus: Focus;
  capabilityUz: string;
  capabilityEn: string;
  capabilityRu: string;
}

export const DISCOVER_CATEGORIES: Array<{ id: DiscoverCategory; labelKey: string }> = [
  { id: 'ALL', labelKey: 'cat_all' },
  { id: 'AGENT', labelKey: 'cat_agent' },
  { id: 'CREATIVE', labelKey: 'cat_creative' },
  { id: 'CODE', labelKey: 'cat_code' },
  { id: 'RESEARCH', labelKey: 'cat_research' },
  { id: 'TEXT', labelKey: 'cat_text' },
  { id: 'FINANCE', labelKey: 'cat_finance' },
  { id: 'EDU', labelKey: 'cat_edu' },
];

export const DISCOVER_TEMPLATES: DiscoverTemplateDef[] = [
  {
    id: 'file_creator',
    category: 'AGENT',
    titleKey: 'tpl_file_title',
    descKey: 'tpl_file_desc',
    promptKey: 'tpl_file_prompt',
    mode: 'QUICK',
    focus: 'ALL',
    capabilityUz: 'Fayl yaratish (.pdf, .csv, .md, .txt, .html, .json) — create_file orqali chat kartasi va brauzer Downloads jildiga saqlash',
    capabilityEn: 'File creation (.pdf, .csv, .md, .txt, .html, .json) via create_file into a chat download card and browser Downloads folder',
    capabilityRu: 'Создание файлов (.pdf, .csv, .md, .txt, .html, .json) через create_file в карточку чата и папку Downloads браузера',
  },
  {
    id: 'image_gen',
    category: 'CREATIVE',
    titleKey: 'tpl_img_title',
    descKey: 'tpl_img_desc',
    promptKey: 'tpl_img_prompt',
    mode: 'QUICK',
    focus: 'ALL',
    capabilityUz: 'AI Rasm yaratish — generate_image orqali chat ichida ko‘rsatish va PNG sifatida Downloads jildiga yuklash',
    capabilityEn: 'AI Image generation via generate_image shown inline in chat and downloadable as PNG to browser Downloads',
    capabilityRu: 'Генерация AI-изображений через generate_image с показом в чате и скачиванием PNG в папку Downloads',
  },
  {
    id: 'reminder_planner',
    category: 'AGENT',
    titleKey: 'tpl_rem_title',
    descKey: 'tpl_rem_desc',
    promptKey: 'tpl_rem_prompt',
    mode: 'QUICK',
    focus: 'ALL',
    capabilityUz: 'Aqlli eslatmalar va rejali fon vazifalar (schedule_reminder, schedule_routine)',
    capabilityEn: 'Smart reminders and scheduled routines (schedule_reminder, schedule_routine)',
    capabilityRu: 'Умные напоминания и регулярные задачи (schedule_reminder, schedule_routine)',
  },
  {
    id: 'code_arch',
    category: 'CODE',
    titleKey: 'tpl_code_title',
    descKey: 'tpl_code_desc',
    promptKey: 'tpl_code_prompt',
    mode: 'PRO',
    focus: 'ALL',
    capabilityUz: 'Kod arxitekturasi, debugging, refactoring va Canvas rejimida kod tahlili',
    capabilityEn: 'Code architecture, debugging, refactoring and Canvas code view',
    capabilityRu: 'Архитектура кода, отладка, рефакторинг и просмотр в Canvas',
  },
  {
    id: 'deep_research',
    category: 'RESEARCH',
    titleKey: 'tpl_deep_title',
    descKey: 'tpl_deep_desc',
    promptKey: 'tpl_deep_prompt',
    mode: 'DEEP',
    focus: 'ACADEMIC',
    capabilityUz: 'Chuqur veb-qidiruv va manbali hisobot (DEEP Research)',
    capabilityEn: 'Deep web research and cited report synthesis (DEEP Research)',
    capabilityRu: 'Глубокий веб-поиск и структурированный отчёт с источниками (DEEP Research)',
  },
  {
    id: 'web_reader',
    category: 'RESEARCH',
    titleKey: 'tpl_url_title',
    descKey: 'tpl_url_desc',
    promptKey: 'tpl_url_prompt',
    mode: 'QUICK',
    focus: 'ALL',
    capabilityUz: 'Veb-sahifa mazmunini o‘qish va qisqa xulosa chiqarish (fetch_url, open_url)',
    capabilityEn: 'Reading web page contents and summarizing URLs (fetch_url, open_url)',
    capabilityRu: 'Чтение веб-страниц и краткое резюме ссылок (fetch_url, open_url)',
  },
  {
    id: 'phone_agent',
    category: 'AGENT',
    titleKey: 'tpl_phone_title',
    descKey: 'tpl_phone_desc',
    promptKey: 'tpl_phone_prompt',
    mode: 'QUICK',
    focus: 'ALL',
    capabilityUz: 'Ilovalar va tezkor amallar (Telegram, YouTube, Gmail, Maps, xavfli amalga tasdiq)',
    capabilityEn: 'App & web actions (Telegram, YouTube, Gmail, Maps with confirmation safety)',
    capabilityRu: 'Действия в приложениях и веб-сервисах (Telegram, YouTube, Gmail, Maps с подтверждением)',
  },
  {
    id: 'translator',
    category: 'TEXT',
    titleKey: 'tpl_trans_title',
    descKey: 'tpl_trans_desc',
    promptKey: 'tpl_trans_prompt',
    mode: 'QUICK',
    focus: 'ALL',
    capabilityUz: "O'zbek, rus va ingliz tillari orasida kontekstga mos professional tarjima",
    capabilityEn: 'Natural contextual translation across Uzbek, Russian and English',
    capabilityRu: 'Естественный контекстный перевод между узбекским, русским и английским',
  },
  {
    id: 'finance',
    category: 'FINANCE',
    titleKey: 'tpl_fin_title',
    descKey: 'tpl_fin_desc',
    promptKey: 'tpl_fin_prompt',
    mode: 'PRO',
    focus: 'FINANCE',
    capabilityUz: 'Moliyaviy tahlil, hisob-kitob va biznes strategiya',
    capabilityEn: 'Financial analysis, calculations and business strategy',
    capabilityRu: 'Финансовый анализ, расчёты и бизнес-стратегия',
  },
  {
    id: 'study',
    category: 'EDU',
    titleKey: 'tpl_study_title',
    descKey: 'tpl_study_desc',
    promptKey: 'tpl_study_prompt',
    mode: 'PRO',
    focus: 'ACADEMIC',
    capabilityUz: "O'quv materiallarini sodda tushuntirish va bosqichma-bosqich mashqlar",
    capabilityEn: 'Step-by-step tutoring, clear examples and study exercises',
    capabilityRu: 'Пошаговое обучение, понятные примеры и учебные задания',
  },
];
