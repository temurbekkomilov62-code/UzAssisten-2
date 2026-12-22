import {
  AgentRoutine,
  AiConfig,
  AppSettings,
  ChatMessage,
  ConnectedWebApp,
  Conversation,
  GeneratedFileItem,
  GeneratedImageItem,
  GitHubConfig,
  ImageGenConfig,
  MemoryFact,
  ModelProfile,
  ProviderCapabilities,
  ReminderItem,
  SearchConfig,
  Space,
  SttConfig,
  TokenUsageStats,
  ToolLogEntry,
  UserAccount,
  VoiceConfig,
} from '../types/models';
import { DEFAULT_BLOCKED_PACKAGES } from '../domain/blockedAppsPolicy';

const STORAGE_KEY = 'uzassistent_state_v1';

export const BUILTIN_SPACES: Space[] = [
  {
    id: 'space_dev',
    name: 'Dasturchi / Code Architect',
    description: 'TypeScript, React, Kotlin, Python, SQL va tizim arxitekturasi bo‘yicha kuchli muhandis.',
    instructions:
      'Siz tajribali Senior Software Architect va Full-Stack muhandissiz. Har doim toza, ishlaydigan, xavfsiz kod bering, chekka holatlarni tushuntiring va aniq arxitektura tavsiyalari bering.',
    defaultFocus: 'ALL',
    iconName: 'code',
    isBuiltin: true,
    createdAt: 1700000001000,
  },
  {
    id: 'space_translator',
    name: 'Tarjimon (UZ · RU · EN)',
    description: 'O‘zbek, Rus va Ingliz tillari o‘rtasida tabiiy, adabiy va texnik tarjima.',
    instructions:
      'Siz professional tarjimon va tilshunossiz. Matnni ma’no, uslub va kontekstni saqlagan holda O‘zbek, Rus yoki Ingliz tiliga tabiiy ravishda tarjima qiling. Kerak bo‘lsa sinonim va izoh bering.',
    defaultFocus: 'ALL',
    iconName: 'languages',
    isBuiltin: true,
    createdAt: 1700000002000,
  },
  {
    id: 'space_research',
    name: 'Ilmiy tadqiqotchi',
    description: 'Chuqur fakt-cheking, ilmiy maqolalar tahlili va manbalarga asoslangan hisobotlar.',
    instructions:
      'Siz ilmiy tadqiqotchisiz. Har bir da’voni dalillar va manbalar bilan asoslang, farazlarni aniq faktlardan ajrating va tizimli xulosa chiqaring.',
    defaultFocus: 'ACADEMIC',
    iconName: 'microscope',
    isBuiltin: true,
    createdAt: 1700000003000,
  },
  {
    id: 'space_business',
    name: 'Biznes va Strategiya',
    description: 'Startap g‘oyalari, bozor tahlili, KPI, moliya va mahsulot strategiyasi.',
    instructions:
      'Siz tajribali biznes-strateg va mahsulot direktori (CPO) siz. Aniq raqamlar, SWOT tahlil, monetizatsiya va amaliy yo‘l xaritalarini tuzing.',
    defaultFocus: 'FINANCE',
    iconName: 'briefcase',
    isBuiltin: true,
    createdAt: 1700000004000,
  },
  {
    id: 'space_tutor',
    name: "O'qituvchi / Repetitor",
    description: 'Murakkab mavzularni sodda, bosqichma-bosqich va misollar bilan tushuntiradi.',
    instructions:
      'Siz sabrli va mahoratli o‘qituvchisiz. Har qanday murakkab mavzuni sodda misollar, analogiyalar va amaliy mashqlar bilan tushuntiring.',
    defaultFocus: 'ALL',
    iconName: 'graduation',
    isBuiltin: true,
    createdAt: 1700000005000,
  },
];

export const DEFAULT_CONNECTED_APPS: ConnectedWebApp[] = [
  {
    id: 'app_telegram',
    packageName: 'org.telegram.messenger',
    label: 'Telegram',
    category: 'MESSAGING',
    supportedActions: ['open', 'message', 'search', 'share'],
    webUrl: 'https://web.telegram.org',
    isConnected: true,
  },
  {
    id: 'app_whatsapp',
    packageName: 'com.whatsapp',
    label: 'WhatsApp',
    category: 'MESSAGING',
    supportedActions: ['open', 'message', 'call', 'share'],
    webUrl: 'https://web.whatsapp.com',
    isConnected: false,
  },
  {
    id: 'app_youtube',
    packageName: 'com.google.android.youtube',
    label: 'YouTube',
    category: 'MEDIA',
    supportedActions: ['open', 'search', 'share'],
    webUrl: 'https://www.youtube.com',
    isConnected: true,
  },
  {
    id: 'app_maps',
    packageName: 'com.google.android.apps.maps',
    label: 'Google Maps',
    category: 'MAPS_TRAVEL',
    supportedActions: ['open', 'navigate', 'search'],
    webUrl: 'https://maps.google.com',
    isConnected: true,
  },
  {
    id: 'app_gmail',
    packageName: 'com.google.android.gm',
    label: 'Gmail',
    category: 'PRODUCTIVITY',
    supportedActions: ['open', 'email', 'share'],
    webUrl: 'https://mail.google.com',
    isConnected: false,
  },
  {
    id: 'app_calendar',
    packageName: 'com.google.android.calendar',
    label: 'Google Calendar',
    category: 'PRODUCTIVITY',
    supportedActions: ['open', 'calendar'],
    webUrl: 'https://calendar.google.com',
    isConnected: false,
  },
  {
    id: 'app_github',
    packageName: 'com.github.android',
    label: 'GitHub',
    category: 'PRODUCTIVITY',
    supportedActions: ['open', 'search', 'share'],
    webUrl: 'https://github.com',
    isConnected: true,
  },
  {
    id: 'app_spotify',
    packageName: 'com.spotify.music',
    label: 'Spotify',
    category: 'MEDIA',
    supportedActions: ['open', 'search'],
    webUrl: 'https://open.spotify.com',
    isConnected: false,
  },
];

export interface AuthStoredRecord {
  user: UserAccount;
  passwordHash: string;
}

export interface PersistedState {
  conversations: Conversation[];
  messages: Record<string, ChatMessage[]>;
  spaces: Space[];
  memoryFacts: MemoryFact[];
  toolLogs: ToolLogEntry[];
  routines: AgentRoutine[];
  reminders: ReminderItem[];
  generatedFiles: GeneratedFileItem[];
  generatedImages: GeneratedImageItem[];
  connectedApps: ConnectedWebApp[];
  aiConfig: AiConfig;
  modelProfiles: ModelProfile[];
  capabilitiesCache: Record<string, ProviderCapabilities>;
  searchConfig: SearchConfig;
  voiceConfig: VoiceConfig;
  sttConfig: SttConfig;
  imageGenConfig: ImageGenConfig;
  githubConfig: GitHubConfig;
  settings: AppSettings;
  tokenUsage: TokenUsageStats;
  activeUser: UserAccount | null;
  authAccounts: AuthStoredRecord[];
  authGateEnabled: boolean;
}

const DEFAULT_USER: UserAccount = {
  id: 'local_default',
  displayName: 'Komilov Temurbek',
  email: 'user@uzassistent.uz',
  phone: '',
  roleOrBio: 'UzAssistent AI Foydalanuvchi',
  createdAt: Date.now(),
};

export function createInitialState(): PersistedState {
  return {
    conversations: [],
    messages: {},
    spaces: BUILTIN_SPACES,
    memoryFacts: [],
    toolLogs: [],
    routines: [],
    reminders: [],
    generatedFiles: [],
    generatedImages: [],
    connectedApps: DEFAULT_CONNECTED_APPS,
    aiConfig: {
      baseUrl: 'https://generativelanguage.googleapis.com/v1beta',
      model: 'gemini-2.5-flash',
      apiKey: '',
      providerType: 'GEMINI',
    },
    modelProfiles: [],
    capabilitiesCache: {},
    searchConfig: {
      provider: 'FALLBACK',
      tavilyApiKey: '',
    },
    voiceConfig: {
      provider: 'AUTO',
      ttsBaseUrl: 'https://api.openai.com/v1',
      ttsApiKey: '',
      ttsModel: 'tts-1',
      ttsVoice: 'alloy',
    },
    sttConfig: {
      provider: 'AUTO',
      baseUrl: 'https://api.openai.com/v1',
      apiKey: '',
      model: 'whisper-1',
      language: 'uz',
    },
    imageGenConfig: {
      baseUrl: 'https://api.openai.com/v1',
      apiKey: '',
      model: 'dall-e-3',
    },
    githubConfig: {
      token: '',
      defaultUsername: '',
    },
    settings: {
      language: 'UZ',
      themeStyle: 'MONO',
      darkMode: 'DARK',
      agentToolsEnabled: true,
      webSearchFallbackEnabled: true,
      streamAnimationsEnabled: true,
      screenIndicatorEnabled: true,
      wakeWordEnabled: false,
      tokenBudget: 0,
      blockedPackages: DEFAULT_BLOCKED_PACKAGES,
    },
    tokenUsage: {
      promptTokens: 0,
      completionTokens: 0,
      totalTokens: 0,
      requestCount: 0,
      lastUpdated: Date.now(),
    },
    activeUser: DEFAULT_USER,
    authAccounts: [],
    authGateEnabled: false,
  };
}

export function loadState(): PersistedState {
  const base = createInitialState();
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return base;
    const parsed = JSON.parse(raw) as Partial<PersistedState>;
    // Ensure builtin spaces remain present
    const customSpaces = (parsed.spaces ?? []).filter((s) => !s.isBuiltin);
    return {
      ...base,
      ...parsed,
      spaces: [...BUILTIN_SPACES, ...customSpaces],
      aiConfig: { ...base.aiConfig, ...(parsed.aiConfig ?? {}) },
      searchConfig: { ...base.searchConfig, ...(parsed.searchConfig ?? {}) },
      voiceConfig: { ...base.voiceConfig, ...(parsed.voiceConfig ?? {}) },
      sttConfig: { ...base.sttConfig, ...(parsed.sttConfig ?? {}) },
      imageGenConfig: { ...base.imageGenConfig, ...(parsed.imageGenConfig ?? {}) },
      githubConfig: { ...base.githubConfig, ...(parsed.githubConfig ?? {}) },
      settings: {
        ...base.settings,
        ...(parsed.settings ?? {}),
        blockedPackages: parsed.settings?.blockedPackages ?? DEFAULT_BLOCKED_PACKAGES,
      },
      tokenUsage: { ...base.tokenUsage, ...(parsed.tokenUsage ?? {}) },
      connectedApps: parsed.connectedApps?.length ? parsed.connectedApps : DEFAULT_CONNECTED_APPS,
      activeUser: parsed.activeUser === undefined ? DEFAULT_USER : parsed.activeUser,
    };
  } catch {
    return base;
  }
}

export function saveState(state: PersistedState): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
  } catch (e) {
    console.warn('localStorage save quota exceeded, trimming generated images cache', e);
    try {
      const trimmed: PersistedState = {
        ...state,
        generatedImages: state.generatedImages.slice(0, 6),
      };
      localStorage.setItem(STORAGE_KEY, JSON.stringify(trimmed));
    } catch {
      // ignore
    }
  }
}

export async function hashPassword(password: string): Promise<string> {
  const data = new TextEncoder().encode(`uzassistent_salt_v1:${password}`);
  const hashBuffer = await crypto.subtle.digest('SHA-256', data);
  return Array.from(new Uint8Array(hashBuffer))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export function uid(prefix = 'id'): string {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return `${prefix}_${crypto.randomUUID()}`;
  }
  return `${prefix}_${Date.now()}_${Math.random().toString(36).slice(2, 9)}`;
}
