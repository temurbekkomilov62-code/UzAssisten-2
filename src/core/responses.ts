import { dispatchUnifiedPlan, ThinkingTraceStep, SkydiveMode } from './unifiedHub';
import { CustomWebhookConfig, McpServerConfig } from './connectors';

export type SearchMode = 'QUICK' | 'PRO' | 'DEEP';
export type FocusArea = 'ALL' | 'ACADEMIC' | 'NEWS' | 'FINANCE' | 'CODE';
export type ThemeStyle = 'MONO' | 'TEAL';
export type DarkMode = 'DARK' | 'LIGHT';

export interface DiffPayload {
  id: string;
  filename: string;
  diffText: string;
  status: 'pending' | 'applied' | 'rejected';
}

export interface ChatMessage {
  id: string;
  role: 'user' | 'assistant';
  content: string;
  createdAt: number;
  thinkingSteps?: ThinkingTraceStep[];
  sources?: Array<{ title: string; url: string }>;
  toolSteps?: string[];
  related?: string[];
  diffPayload?: DiffPayload;
  attachments?: string[];
}

export interface Conversation {
  id: string;
  title: string;
  pinned?: boolean;
  spaceId?: string;
  updatedAt: number;
  messages: ChatMessage[];
}

export interface SpaceItem {
  id: string;
  name: string;
  desc: string;
  prompt: string;
  iconKey: 'code' | 'translate' | 'science' | 'business' | 'school' | 'psychology';
}

export interface ReminderItem {
  id: string;
  title: string;
  message: string;
  triggerAt: string;
}

export interface DeviceFileItem {
  id: string;
  name: string;
  kind: 'code' | 'doc' | 'image';
  sizeLabel: string;
  content: string;
  updatedAt: string;
}

export interface DiscoverTemplate {
  id: string;
  category: 'ALL' | 'AGENT' | 'CREATIVE' | 'CODE' | 'RESEARCH';
  title: string;
  desc: string;
  prompt: string;
  mode: SearchMode;
}

export interface AppSettingsState {
  darkMode: DarkMode;
  themeStyle: ThemeStyle;
  activeModel: string;
  language: 'uz' | 'ru' | 'en';
  autoSpeak: boolean;
  multiAgent: boolean;
  screenAgentEnabled: boolean;
  memories: string[];
  userName: string;
}

export const INITIAL_SPACES: SpaceItem[] = [
  {
    id: 'sp_kotlin',
    name: 'Kotlin & Android Studio',
    desc: 'FreeBuff jamoasi bilan arxitektura, Compose va unit testlar',
    prompt: 'Senior Android Kotlin muhandisi sifatida aniq diff va Compose yechimlar ber.',
    iconKey: 'code',
  },
  {
    id: 'sp_research',
    name: 'Chuqur Tadqiqot',
    desc: 'Perplexity uslubida manbalar bilan tahlil va xulosalar',
    prompt: 'Har bir da\'voni tuzilmali dalillar va asosiy manbalar bilan tushuntir.',
    iconKey: 'science',
  },
  {
    id: 'sp_uz_tarjimon',
    name: 'Oʻzbekcha Muharrir',
    desc: 'Sof oʻzbekcha matnlar, xatlar va taqdimotlar tayyorlash',
    prompt: 'Tabiiy, ravon va imlo xatolarisiz oʻzbekcha matn yoz.',
    iconKey: 'translate',
  },
  {
    id: 'sp_automation',
    name: 'Skydive & Telefon',
    desc: 'Ekran yoʻriqnomalari, Shizuku va kundalik avtomatika',
    prompt: 'Xavfsiz ekran amallari va eslatma rejalarini qadam-baqadam tuz.',
    iconKey: 'psychology',
  },
];

export const DISCOVER_TEMPLATES: DiscoverTemplate[] = [
  {
    id: 'tpl_diff',
    category: 'CODE',
    title: 'Kod Refactor va Diff',
    desc: 'FreeBuff jamoasi faylni tahlil qilib strict unified diff yaratadi',
    prompt: 'Kotlin Compose ekran uchun UI optimizatsiya qilib diff patch ko\'rsat',
    mode: 'PRO',
  },
  {
    id: 'tpl_web_card',
    category: 'CREATIVE',
    title: 'Interaktiv HTML / SVG Canvas',
    desc: 'Claude Artifacts uslubida tayyor vizual interfeys yoki grafik chizish',
    prompt: 'Menga zamonaviy HTML va SVG ob-havo kartasi yaratib ber',
    mode: 'QUICK',
  },
  {
    id: 'tpl_screen_guide',
    category: 'AGENT',
    title: 'Skydive Ekran Yoʻriqnomasi',
    desc: 'Ilovalar ichida xavfsiz kuzatish, qadam va strelka yoʻl-yoʻriqlari',
    prompt: 'Telegram kanal sozlamalarini ochish uchun ekran yo\'riqnomasi ko\'rsat',
    mode: 'QUICK',
  },
  {
    id: 'tpl_deep_research',
    category: 'RESEARCH',
    title: 'Chuqur AI Arxitektura Tahlili',
    desc: 'OpenJarvis, mahalliy modellar va xavfsizlik qatlamlari solishtiruvi',
    prompt: 'OpenJarvis routing, Ultron xavfsizlik va FreeBuff oqimini chuqur tahlil qil',
    mode: 'DEEP',
  },
  {
    id: 'tpl_morning_brief',
    category: 'AGENT',
    title: 'Kunlik Brifing va Reja',
    desc: 'Taqvim, eslatmalar va muhim xabarlarning qisqa tonggi xulosasi',
    prompt: 'Bugungi kun tartibim va eslatmalar bo\'yicha qisqa brifing tayyorla',
    mode: 'QUICK',
  },
];

export const INITIAL_CONVERSATIONS: Conversation[] = [
  {
    id: 'conv_welcome',
    title: 'Yagona UzAssistent Hub va Diff',
    pinned: true,
    updatedAt: Date.now() - 1000 * 60 * 12,
    messages: [
      {
        id: 'm_u1',
        role: 'user',
        content: 'ChatScreen uchun skydive mode ribbon qo\'shish bo\'yicha unified diff tayyorla',
        createdAt: Date.now() - 1000 * 60 * 14,
      },
      {
        id: 'm_a1',
        role: 'assistant',
        createdAt: Date.now() - 1000 * 60 * 12,
        thinkingSteps: dispatchUnifiedPlan({
          prompt: 'ChatScreen uchun skydive mode ribbon qo\'shish bo\'yicha unified diff tayyorla',
          mode: 'PRO',
          skydiveMode: 'ANNOTATE_GUIDE',
        }).thinkingSteps,
        toolSteps: ['FreeBuff · file-picker: ChatScreen.kt tanlandi', 'FreeBuff · reviewer: xavfsiz patch tasdiqlandi'],
        sources: [
          { title: 'UnifiedAssistentHub.kt', url: '#hub' },
          { title: 'ThinkingAndArtifactsUi.kt', url: '#ui' },
        ],
        related: [
          'Menga HTML va SVG ko\'rinishidagi tizim xaritasi chizib ber',
          'Telegram Bot ulagichini qanday ulayman?',
          'Xavfsizlik qalqoni OTP kodni qanday himoyalaydi?',
        ],
        diffPayload: {
          id: 'diff_demo_1',
          filename: 'ChatScreen.kt',
          status: 'pending',
          diffText: [
            '--- a/feature-chat/ChatScreen.kt',
            '+++ b/feature-chat/ChatScreen.kt',
            '@@ -622,4 +622,11 @@',
            '         UzTopBar(title = chatTitle, onBack = onBack)',
            '+        UnifiedModeRibbon(',
            '+            mode = skydiveMode,',
            '+            takeoverActive = takeoverActive,',
            '+            onSelectMode = { SkydiveRuntime.coordinator.setMode(it) },',
            '+            onResume = { SkydiveRuntime.coordinator.takeoverGuard.resumeControl() },',
            '+        )',
            '         LazyColumn(modifier = Modifier.weight(1f)) {',
          ].join('\n'),
        },
        content: [
          'FreeBuff jamoasi `ChatScreen.kt` faylini tahlil qilib, **UnifiedModeRibbon** ulanishini tayyorladi. Yuqoridagi fikrlash blokida barcha 4 tizim (`OpenJarvis`, `Skydive`, `Ultron`, `FreeBuff`) birgalikda qanday qaror qilganini koʻrishingiz mumkin.',
          '',
          '```diff',
          '--- a/feature-chat/ChatScreen.kt',
          '+++ b/feature-chat/ChatScreen.kt',
          '@@ -622,4 +622,11 @@',
          '         UzTopBar(title = chatTitle, onBack = onBack)',
          '+        UnifiedModeRibbon(',
          '+            mode = skydiveMode,',
          '+            takeoverActive = takeoverActive,',
          '+            onSelectMode = { SkydiveRuntime.coordinator.setMode(it) },',
          '+            onResume = { SkydiveRuntime.coordinator.takeoverGuard.resumeControl() },',
          '+        )',
          '         LazyColumn(modifier = Modifier.weight(1f)) {',
          '```',
          '',
          'Oʻzgarishni tasdiqlash uchun pastdagi **Diff** kartasidan foydalaning yoki **Ochish** tugmasi orqali Canvas oynasida toʻliq koʻring.',
        ].join('\n'),
      },
    ],
  },
  {
    id: 'conv_connectors',
    title: 'Ulagichlar va MCP server sozlash',
    updatedAt: Date.now() - 1000 * 60 * 95,
    messages: [
      {
        id: 'm_u2',
        role: 'user',
        content: 'GitHub va Google Drive ulagichlarini qanday birga ishlataman?',
        createdAt: Date.now() - 1000 * 60 * 96,
      },
      {
        id: 'm_a2',
        role: 'assistant',
        content:
          'Yon menyudan **Ulagichlar** boʻlimini ochib **Google Drive** va **GitHub** kalitlarini yoqing. Shundan soʻng chatda bir soʻrov bilan Drive hujjatidan talablarni oʻqib, GitHub repozitoriyga FreeBuff diff tayyorlash mumkin.',
        createdAt: Date.now() - 1000 * 60 * 95,
        thinkingSteps: dispatchUnifiedPlan({ prompt: 'GitHub va Google Drive ulagichlari' }).thinkingSteps,
        related: ['Yangi MCP server qoʻshish tartibi', 'Webhook orqali avtomatika'],
      },
    ],
  },
];

export const INITIAL_REMINDERS: ReminderItem[] = [
  {
    id: 'rem_1',
    title: 'GitHub Actions APK tekshiruvi',
    message: 'Release build va unit test natijalarini koʻrish',
    triggerAt: 'Bugun · 18:30',
  },
  {
    id: 'rem_2',
    title: 'Kunlik brifing sinxronlash',
    message: 'Google Calendar va ob-havo xulosasini yangilash',
    triggerAt: 'Ertaga · 08:00',
  },
];

export const INITIAL_DEVICE_FILES: DeviceFileItem[] = [
  {
    id: 'df_1',
    name: 'UnifiedAssistentHub.kt',
    kind: 'code',
    sizeLabel: '13.1 KB',
    updatedAt: 'Bugun',
    content:
      'object UnifiedAssistentHub {\n  val instance: UnifiedAssistentCoordinator = UnifiedAssistentCoordinator()\n}\n// OpenJarvis + Ultron + Skydive + FreeBuff yagona kirish nuqtasi',
  },
  {
    id: 'df_2',
    name: 'kunlik_reja_2026.md',
    kind: 'doc',
    sizeLabel: '2.4 KB',
    updatedAt: 'Kecha',
    content:
      '# Kunlik reja\n- OpenJarvis router sinovi\n- Ultron OTP himoya testi\n- FreeBuff diff ko\'ruvchi UI yakuni',
  },
  {
    id: 'df_3',
    name: 'skydive_overlay_spec.json',
    kind: 'code',
    sizeLabel: '4.8 KB',
    updatedAt: '2 kun oldin',
    content: '{\n  "defaultMode": "OBSERVE_ONLY",\n  "takeoverBargeIn": true,\n  "reflexLanguages": ["uz", "ru", "en"]\n}',
  },
];

export const DEFAULT_SETTINGS: AppSettingsState = {
  darkMode: 'DARK',
  themeStyle: 'MONO',
  activeModel: 'Gemini 2.5 Pro · Yagona Hub',
  language: 'uz',
  autoSpeak: false,
  multiAgent: true,
  screenAgentEnabled: true,
  memories: [
    'Men Android Kotlin va Jetpack Compose loyihalar ustida ishlayman',
    'Javoblarni qisqa, aniq va oʻzbek tilida afzal koʻraman',
  ],
  userName: 'Komilov Temurbek',
};

export function generateAssistantReply(params: {
  prompt: string;
  mode: SearchMode;
  skydiveMode: SkydiveMode;
  takeoverActive: boolean;
  activeModel: string;
}): Omit<ChatMessage, 'id' | 'role' | 'createdAt'> {
  const plan = dispatchUnifiedPlan({
    prompt: params.prompt,
    mode: params.mode,
    skydiveMode: params.skydiveMode,
    takeoverActive: params.takeoverActive,
    preferredModel: params.activeModel,
  });

  if (plan.guardRisk === 'BLOCKED') {
    return {
      thinkingSteps: plan.thinkingSteps,
      toolSteps: ['UltronSafetyShield: xavfli yoki maxfiy amal toʻxtatildi'],
      content:
        'Kechirasiz, **Ultron Xavfsizlik Qalqoni** ushbu soʻrovni blokladi. Bank ilovalari, OTP tasdiqlash kodlari, parollar yoki zararli buyruqlarga ruxsat berilmaydi.',
      related: ['Qanday amallar xavfsiz hisoblanadi?', 'Kuzatish rejimiga oʻtish'],
    };
  }

  if (plan.reflexMatch) {
    return {
      thinkingSteps: plan.thinkingSteps,
      toolSteps: [`SkydiveRefleks: ${plan.reflexMatch.action}`],
      content: `**Skydive tezkor refleksi bajarildi:** ${plan.reflexMatch.replyUz}`,
      related: ['Kuzatish rejimini yoqish', 'Yana buyruq berish'],
    };
  }

  const lower = params.prompt.toLowerCase();

  if (lower.includes('html') || lower.includes('svg') || lower.includes('ob-havo') || lower.includes('karta')) {
    const htmlCode = [
      '<div style="font-family:system-ui;background:#0b0e14;color:#f1f5ff;padding:20px;border-radius:16px;border:1px solid #2c364a">',
      '  <div style="display:flex;justify-content:space-between;align-items:center">',
      '    <div><div style="font-size:12px;color:#8e9bb5">Toshkent · Jonli</div><div style="font-size:28px;font-weight:700">+19°C</div></div>',
      '    <div style="color:#38d3d8;font-size:14px;font-weight:600">Ochiq osmon</div>',
      '  </div>',
      '  <div style="margin-top:12px;font-size:12px;color:#8e9bb5">Shamol: 8 km/soat · Namlik: 42%</div>',
      '</div>',
    ].join('\n');
    return {
      thinkingSteps: plan.thinkingSteps,
      toolSteps: ['OpenJarvis · Artifact yaratuvchi ishga tushdi'],
      related: ['Ranglarini Teal mavzuga mosla', 'Ushbu kodni Kotlin Compose ga oʻgir'],
      content: [
        'Mana **Canvas / Artifact** uchun tayyor HTML koʻrinishi. Pastdagi karta orqali **Ochish** tugmasini bossangiz, jonli koʻrinish va kodini alohida oynada koʻrasiz.',
        '',
        '```html',
        htmlCode,
        '```',
      ].join('\n'),
    };
  }

  if (plan.domain === 'CODE') {
    const diffText = [
      '--- a/domain/RoutingConfig.kt',
      '+++ b/domain/RoutingConfig.kt',
      '@@ -14,5 +14,7 @@',
      ' data class RoutingConfig(',
      '-    val maxRetries: Int = 1,',
      '+    val maxRetries: Int = 3,',
      '+    val preferLocalFirst: Boolean = true,',
      '     val timeoutMs: Long = 12_000L,',
      ' )',
    ].join('\n');
    return {
      thinkingSteps: plan.thinkingSteps,
      toolSteps: [
        'FreeBuff · file-picker → planner → editor → reviewer',
        'OpenJarvis · SecurityGuardrails: maxfiy kalit yoʻq',
      ],
      sources: [
        { title: 'FreeBuffEngine.kt', url: '#freebuff' },
        { title: 'UnifiedAssistentHub.kt', url: '#hub' },
      ],
      related: [
        'Ushbu oʻzgarish uchun unit test yoz',
        'HTML koʻrinishida natija yarat',
      ],
      diffPayload: {
        id: `diff_${Date.now()}`,
        filename: 'RoutingConfig.kt',
        status: 'pending',
        diffText,
      },
      content: [
        `Soʻrovingiz **${plan.tier}** darajada baholanib, **FreeBuff** koʻp agentli jamoasiga yoʻnaltirildi:`,
        '',
        '1. **file-picker**: tegishli konfiguratsiya faylini aniqladi.',
        '2. **editor**: qayta urinishlar soni va mahalliy ustuvorlikni qoʻshdi.',
        '3. **reviewer**: maxfiy tokenlar va xatoliklar yoʻqligini tasdiqladi.',
        '',
        '```diff',
        diffText,
        '```',
      ].join('\n'),
    };
  }

  if (plan.domain === 'DEVICE') {
    const modeLabel =
      params.skydiveMode === 'OBSERVE_ONLY'
        ? 'Kuzatish (faqat oʻqish)'
        : params.skydiveMode === 'ANNOTATE_GUIDE'
          ? 'Yoʻriqnoma (strelka va qadamlar)'
          : 'Avtopilot (tasdiq bilan)';
    return {
      thinkingSteps: plan.thinkingSteps,
      toolSteps: [
        `Skydive · rejim: ${modeLabel}`,
        'Ultron · ekran elementlari va chegaralar tekshirildi',
      ],
      related: ['Avtopilot rejimiga oʻtish', 'Eslatmalarni ochish'],
      content: [
        `**Skydive (${modeLabel})** va **Ultron** birgalikda vazifani tahlil qildi:`,
        '',
        '- Joriy ekran xavfsiz hududda (bank yoki OTP maydoni aniqlanmadi).',
        '- Kerakli tugmalar ajratilib, qadam-baqadam yoʻriqnoma tayyorlandi.',
        '- Istalgan soniyada **"Toʻxtatish"** orqali boshqaruvni darhol oʻzingizga olishingiz mumkin.',
      ].join('\n'),
    };
  }

  if (params.mode === 'DEEP' || plan.domain === 'RESEARCH') {
    return {
      thinkingSteps: plan.thinkingSteps,
      toolSteps: ['OpenJarvis · Koʻp manbali Deep Research', 'SecurityGuardrails · Tekshiruv toza'],
      sources: [
        { title: 'OpenJarvis Arxitektura Hujjati', url: '#openjarvis' },
        { title: 'Ultron & Skydive Texnik Spetsifikatsiyasi', url: '#skydive' },
        { title: 'FreeBuff Multi-Agent Workflow', url: '#freebuff' },
      ],
      related: [
        'Kod darajasida misol diff koʻrsat',
        'Ulagichlarni avtomatlashtirish',
      ],
      content: [
        `### Chuqur Tahlil (${params.prompt.slice(0, 48)}${params.prompt.length > 48 ? '…' : ''})`,
        '',
        '**1. Yagona Tizim Uygʻunligi:** OpenJarvis har bir soʻrovning murakkabligini baholab, oddiy savollarni tezkor oqimga, kodlashni FreeBuff jamoasiga, telefon amallarini esa Ultron va Skydivega yoʻnaltiradi.',
        '',
        '**2. Xavfsizlik va Nazorat:** Har qanday tashqi MCP vositasi yoki ekran bosish amali avval `SecurityGuardrails` va `UltronSafetyShield` filtridan oʻtadi.',
        '',
        '**3. Xulosa:** Bitta interfeys orqali qidiruv, kod tahrirlash, jonli ovoz va qurilma boshqaruvini uzluksiz bajarish mumkin.',
      ].join('\n'),
    };
  }

  return {
    thinkingSteps: plan.thinkingSteps,
    toolSteps: [`OpenJarvis · ${plan.selectedModel}`],
    related: [
      'Buni Kotlin kodi va diff shaklida koʻrsat',
      'HTML Canvas kartasi yaratib ber',
      'Ekran yoʻriqnomasi rejimida tekshir',
    ],
    content: [
      `Savolingiz qabul qilindi: **${params.prompt}**`,
      '',
      `Yagona hub soʻrovni **${plan.domain}** yoʻnalishida tahlil qildi va \`${plan.selectedModel}\` orqali javob tayyorladi. Agar kod tahriri kerak boʻlsa "diff yoz" deb yozing, vizual interfeys uchun esa "HTML karta yarat" deng.`,
    ].join('\n'),
  };
}

export function loadStoredJson<T>(key: string, fallback: T): T {
  if (typeof window === 'undefined') return fallback;
  try {
    const raw = window.localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

export function saveStoredJson<T>(key: string, value: T): void {
  if (typeof window === 'undefined') return;
  try {
    window.localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // ignore storage quota errors
  }
}

export const STORAGE_KEYS = {
  conversations: 'uzassistent_conversations_v1',
  settings: 'uzassistent_settings_v1',
  connectorsEnabled: 'uzassistent_connectors_enabled_v1',
  mcpServers: 'uzassistent_mcp_servers_v1',
  webhooks: 'uzassistent_webhooks_v1',
  connectorTokens: 'uzassistent_connector_tokens_v1',
  reminders: 'uzassistent_reminders_v1',
  deviceFiles: 'uzassistent_device_files_v1',
  spaces: 'uzassistent_spaces_v1',
};

export type ConnectorTokensMap = Record<string, string>;

export const DEFAULT_MCP_SERVERS: McpServerConfig[] = [];
export const DEFAULT_WEBHOOKS: CustomWebhookConfig[] = [];
