import { BlockedAppsPolicy } from '../domain/blockedAppsPolicy';
import type {
  AgentRoutine,
  AiConfig,
  AppSettings,
  ChatMessage,
  Conversation,
  DiscoveredModel,
  GitHubConfig,
  MemoryFact,
  ModelProfile,
  SearchConfig,
  Space,
  SttConfig,
  TokenUsageStats,
  ToolLogEntry,
  UserAccount,
  UserAccountProfile,
  VoiceConfig,
} from '../types/models';

const KEYS = {
  AI_CONFIG: 'uz_ai_config',
  EXTRA_MODELS: 'uz_extra_models',
  DISCOVERED_MODELS: 'uz_discovered_models',
  VOICE_CONFIG: 'uz_voice_config',
  STT_CONFIG: 'uz_stt_config',
  GITHUB_CONFIG: 'uz_github_config',
  SEARCH_CONFIG: 'uz_search_config',
  SETTINGS: 'uz_settings',
  TOKEN_USAGE: 'uz_token_usage',
  ACCOUNT_PROFILE: 'uz_account_profile',
  USERS: 'uz_users',
  ACTIVE_USER_ID: 'uz_active_user_id',
  CONVERSATIONS: 'uz_conversations',
  MESSAGES: 'uz_messages',
  SPACES: 'uz_spaces',
  MEMORY: 'uz_memory_facts',
  TOOL_LOGS: 'uz_tool_logs',
  ROUTINES: 'uz_routines',
  NEXT_ID: 'uz_next_id',
};

const BUILTIN_SPACES: Space[] = [
  {
    id: 1,
    name: 'Dasturchi / Code Architect',
    description: 'Toza kod, arxitektura, debugging va skriptlar',
    systemInstructions:
      "Sen tajribali Senior Software Engineer'san. Har doim ishlaydigan, zamonaviy va xavfsiz kod yoz, qisqa tushuntir va xatolarni aniq ko'rsat.",
    defaultFocus: 'ALL',
    iconName: 'code',
    createdAt: Date.now(),
    isBuiltIn: true,
  },
  {
    id: 2,
    name: 'Tarjimon (UZ · RU · EN)',
    description: 'Tabiiy, kontekstga mos professional tarjima',
    systemInstructions:
      "Sen professional tarjimon va muharrirsan. Matnni ma'nosini yo'qotmasdan tabiiy va ravon tarjima qil, kerak bo'lsa terminlarni izohla.",
    defaultFocus: 'ALL',
    iconName: 'translate',
    createdAt: Date.now() - 1,
    isBuiltIn: true,
  },
  {
    id: 3,
    name: 'Ilmiy tadqiqotchi',
    description: 'Maqolalar, chuqur tahlil va faktlarga asoslangan hisobot',
    systemInstructions:
      "Sen ilmiy tadqiqotchi yordamchisan. Dalillarga asoslan, har bir da'voga manba keltir, faraz va faktni ajratib ko'rsat.",
    defaultFocus: 'ACADEMIC',
    iconName: 'science',
    createdAt: Date.now() - 2,
    isBuiltIn: true,
  },
  {
    id: 4,
    name: 'Biznes va Strategiya',
    description: 'Reja, tahlil, marketing matnlari va KPI',
    systemInstructions:
      'Sen biznes maslahatchi va strategsan. Amaliy rejalar, jadval ko‘rinishidagi taqqoslashlar va aniq harakat qadamlarini ber.',
    defaultFocus: 'FINANCE',
    iconName: 'business',
    createdAt: Date.now() - 3,
    isBuiltIn: true,
  },
  {
    id: 5,
    name: "O'qituvchi / Repetitor",
    description: 'Murakkab mavzularni sodda tushuntirish va mashqlar',
    systemInstructions:
      "Sen sabrli va tushunarli o'qituvchisan. Mavzuni oddiy misollar bilan bosqichma-bosqich tushuntir va oxirida kichik tekshiruv savoli ber.",
    defaultFocus: 'ALL',
    iconName: 'school',
    createdAt: Date.now() - 4,
    isBuiltIn: true,
  },
];

const DEFAULT_USER: UserAccount = {
  id: 1,
  name: 'Komilov Temurbek',
  email: 'temurbek@uzassistent.uz',
};

const STORE_EVENT = 'uzassistent-store-updated';

function emitUpdate() {
  window.dispatchEvent(new CustomEvent(STORE_EVENT));
}

export function subscribeStore(listener: () => void): () => void {
  window.addEventListener(STORE_EVENT, listener);
  window.addEventListener('storage', listener);
  return () => {
    window.removeEventListener(STORE_EVENT, listener);
    window.removeEventListener('storage', listener);
  };
}

function readJson<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function writeJson<T>(key: string, value: T) {
  try {
    localStorage.setItem(key, JSON.stringify(value));
    emitUpdate();
  } catch {
    // ignore storage quota overflow
  }
}

export function nextId(): number {
  const curr = readJson<number>(KEYS.NEXT_ID, 100);
  const next = curr + 1;
  localStorage.setItem(KEYS.NEXT_ID, JSON.stringify(next));
  return next;
}

export const defaultAiConfig: AiConfig = {
  baseUrl: 'https://openrouter.ai/api/v1',
  apiKey: '',
  model: 'openai/gpt-4o-mini',
};

export const defaultVoiceConfig: VoiceConfig = {
  mode: 'AUTO',
  elevenLabsApiKey: '',
  elevenLabsVoiceId: 'EXAVITQu4vr4xnSDxMaL',
  ttsBaseUrl: 'https://api.openai.com/v1',
  ttsApiKey: '',
  ttsModel: 'tts-1',
  ttsVoice: 'alloy',
};

export const defaultSttConfig: SttConfig = {
  mode: 'AUTO',
  baseUrl: 'https://api.openai.com/v1',
  apiKey: '',
  model: 'whisper-1',
  language: 'uz',
};

export const defaultSettings: AppSettings = {
  themeStyle: 'MONO',
  darkMode: 'DARK',
  language: 'SYSTEM',
  agentToolsEnabled: true,
  webSearchFallbackEnabled: true,
  streamAnimationsEnabled: true,
  connectedApps: ['org.telegram.messenger', 'com.google.android.youtube', 'com.google.android.gm', 'com.google.android.apps.maps'],
  autoRunAppActions: true,
  wakeWordEnabled: false,
  blockedApps: [...BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES],
  screenIndicatorEnabled: true,
};

export const defaultTokenUsage: TokenUsageStats = {
  promptTokens: 0,
  completionTokens: 0,
  totalTokens: 0,
  requestCount: 0,
  lastPromptTokens: 0,
  lastCompletionTokens: 0,
  lastTotalTokens: 0,
  tokenBudget: 0,
};

export const StorageService = {
  getAiConfig: (): AiConfig => ({ ...defaultAiConfig, ...readJson<Partial<AiConfig>>(KEYS.AI_CONFIG, {}) }),
  saveAiConfig: (cfg: AiConfig) => writeJson(KEYS.AI_CONFIG, cfg),

  getExtraModels: (): ModelProfile[] => readJson<ModelProfile[]>(KEYS.EXTRA_MODELS, []),
  saveExtraModels: (models: ModelProfile[]) => writeJson(KEYS.EXTRA_MODELS, models),

  getDiscoveredModels: (): DiscoveredModel[] => readJson<DiscoveredModel[]>(KEYS.DISCOVERED_MODELS, []),
  saveDiscoveredModels: (models: DiscoveredModel[]) => writeJson(KEYS.DISCOVERED_MODELS, models),

  getVoiceConfig: (): VoiceConfig => ({ ...defaultVoiceConfig, ...readJson<Partial<VoiceConfig>>(KEYS.VOICE_CONFIG, {}) }),
  saveVoiceConfig: (cfg: VoiceConfig) => writeJson(KEYS.VOICE_CONFIG, cfg),

  getSttConfig: (): SttConfig => ({ ...defaultSttConfig, ...readJson<Partial<SttConfig>>(KEYS.STT_CONFIG, {}) }),
  saveSttConfig: (cfg: SttConfig) => writeJson(KEYS.STT_CONFIG, cfg),

  getGitHubConfig: (): GitHubConfig => ({ token: '', defaultUsername: '', ...readJson<Partial<GitHubConfig>>(KEYS.GITHUB_CONFIG, {}) }),
  saveGitHubConfig: (cfg: GitHubConfig) => writeJson(KEYS.GITHUB_CONFIG, cfg),

  getSearchConfig: (): SearchConfig => ({ tavilyApiKey: '', ...readJson<Partial<SearchConfig>>(KEYS.SEARCH_CONFIG, {}) }),
  saveSearchConfig: (cfg: SearchConfig) => writeJson(KEYS.SEARCH_CONFIG, cfg),

  getSettings: (): AppSettings => ({ ...defaultSettings, ...readJson<Partial<AppSettings>>(KEYS.SETTINGS, {}) }),
  saveSettings: (s: AppSettings) => writeJson(KEYS.SETTINGS, s),

  getTokenUsage: (): TokenUsageStats => ({ ...defaultTokenUsage, ...readJson<Partial<TokenUsageStats>>(KEYS.TOKEN_USAGE, {}) }),
  recordTokens(prompt: number, completion: number) {
    const curr = StorageService.getTokenUsage();
    const total = prompt + completion;
    writeJson(KEYS.TOKEN_USAGE, {
      ...curr,
      promptTokens: curr.promptTokens + prompt,
      completionTokens: curr.completionTokens + completion,
      totalTokens: curr.totalTokens + total,
      requestCount: curr.requestCount + 1,
      lastPromptTokens: prompt,
      lastCompletionTokens: completion,
      lastTotalTokens: total,
    });
  },
  setTokenBudget(budget: number) {
    const curr = StorageService.getTokenUsage();
    writeJson(KEYS.TOKEN_USAGE, { ...curr, tokenBudget: budget });
  },
  resetTokenUsage() {
    const curr = StorageService.getTokenUsage();
    writeJson(KEYS.TOKEN_USAGE, { ...defaultTokenUsage, tokenBudget: curr.tokenBudget });
  },

  getAccountProfile: (): UserAccountProfile => ({
    displayName: '',
    email: '',
    phone: '',
    roleOrBio: '',
    ...readJson<Partial<UserAccountProfile>>(KEYS.ACCOUNT_PROFILE, {}),
  }),
  saveAccountProfile: (p: UserAccountProfile) => writeJson(KEYS.ACCOUNT_PROFILE, p),

  // Users / Auth
  getActiveUser(): UserAccount {
    const users = readJson<UserAccount[]>(KEYS.USERS, [DEFAULT_USER]);
    const activeId = readJson<number | null>(KEYS.ACTIVE_USER_ID, 1);
    return users.find((u) => u.id === activeId) ?? users[0] ?? DEFAULT_USER;
  },
  getUsers(): UserAccount[] {
    return readJson<UserAccount[]>(KEYS.USERS, [DEFAULT_USER]);
  },
  updateActiveUser(name: string, avatarPath?: string) {
    const users = StorageService.getUsers();
    const active = StorageService.getActiveUser();
    const updated = users.map((u) =>
      u.id === active.id
        ? { ...u, name: name.trim() || u.name, avatarPath: avatarPath !== undefined ? avatarPath : u.avatarPath }
        : u,
    );
    writeJson(KEYS.USERS, updated);
  },
  registerOrLoginUser(user: UserAccount) {
    const users = StorageService.getUsers();
    const existing = users.find((u) => u.email.toLowerCase() === user.email.toLowerCase());
    if (existing) {
      writeJson(KEYS.ACTIVE_USER_ID, existing.id);
      return existing;
    }
    const created = { ...user, id: nextId() };
    writeJson(KEYS.USERS, [...users, created]);
    writeJson(KEYS.ACTIVE_USER_ID, created.id);
    return created;
  },

  // Conversations & Messages
  getConversations(): Conversation[] {
    const list = readJson<Conversation[]>(KEYS.CONVERSATIONS, []);
    return [...list].sort((a, b) => {
      if (a.pinned !== b.pinned) return a.pinned ? -1 : 1;
      return b.updatedAt - a.updatedAt;
    });
  },
  getConversation(id: number): Conversation | undefined {
    return StorageService.getConversations().find((c) => c.id === id);
  },
  createConversation(title: string, spaceId: number | null = null): Conversation {
    const now = Date.now();
    const conv: Conversation = {
      id: nextId(),
      title: title.trim() || 'Yangi suhbat',
      createdAt: now,
      updatedAt: now,
      pinned: false,
      spaceId,
    };
    const list = StorageService.getConversations();
    writeJson(KEYS.CONVERSATIONS, [conv, ...list]);
    return conv;
  },
  updateConversation(id: number, patch: Partial<Conversation>) {
    const list = StorageService.getConversations().map((c) =>
      c.id === id ? { ...c, ...patch, updatedAt: patch.updatedAt ?? Date.now() } : c,
    );
    writeJson(KEYS.CONVERSATIONS, list);
  },
  deleteConversation(id: number) {
    const list = StorageService.getConversations().filter((c) => c.id !== id);
    writeJson(KEYS.CONVERSATIONS, list);
    const allMsgs = readJson<Record<string, ChatMessage[]>>(KEYS.MESSAGES, {});
    delete allMsgs[String(id)];
    writeJson(KEYS.MESSAGES, allMsgs);
  },

  getMessages(conversationId: number): ChatMessage[] {
    const all = readJson<Record<string, ChatMessage[]>>(KEYS.MESSAGES, {});
    return all[String(conversationId)] ?? [];
  },
  saveMessages(conversationId: number, msgs: ChatMessage[]) {
    const all = readJson<Record<string, ChatMessage[]>>(KEYS.MESSAGES, {});
    // Strip raw huge base64 binary if already persisted or trim huge fields if needed
    all[String(conversationId)] = msgs;
    writeJson(KEYS.MESSAGES, all);
    const conv = StorageService.getConversation(conversationId);
    if (conv) {
      StorageService.updateConversation(conversationId, { updatedAt: Date.now() });
    }
  },

  // Spaces
  getSpaces(): Space[] {
    const saved = readJson<Space[] | null>(KEYS.SPACES, null);
    if (!saved || saved.length === 0) {
      writeJson(KEYS.SPACES, BUILTIN_SPACES);
      return BUILTIN_SPACES;
    }
    return saved;
  },
  getSpace(id: number): Space | undefined {
    return StorageService.getSpaces().find((s) => s.id === id);
  },
  saveSpace(space: Omit<Space, 'id' | 'createdAt'> & { id?: number }): Space {
    const list = StorageService.getSpaces();
    if (space.id) {
      let updatedItem: Space | undefined;
      const next = list.map((s) => {
        if (s.id === space.id) {
          updatedItem = { ...s, ...space };
          return updatedItem;
        }
        return s;
      });
      writeJson(KEYS.SPACES, next);
      return updatedItem!;
    }
    const created: Space = {
      ...space,
      id: nextId(),
      createdAt: Date.now(),
      isBuiltIn: false,
    };
    writeJson(KEYS.SPACES, [created, ...list]);
    return created;
  },
  deleteSpace(id: number) {
    const list = StorageService.getSpaces().filter((s) => s.id !== id || s.isBuiltIn);
    writeJson(KEYS.SPACES, list);
  },

  // Memory
  getMemoryFacts(): MemoryFact[] {
    return readJson<MemoryFact[]>(KEYS.MEMORY, []);
  },
  addMemoryFact(content: string): MemoryFact {
    const clean = content.trim();
    const list = StorageService.getMemoryFacts();
    const existing = list.find((m) => m.content.toLowerCase() === clean.toLowerCase());
    if (existing) return existing;
    const fact: MemoryFact = { id: nextId(), content: clean, createdAt: Date.now() };
    writeJson(KEYS.MEMORY, [fact, ...list]);
    return fact;
  },
  deleteMemoryFact(id: number) {
    writeJson(
      KEYS.MEMORY,
      StorageService.getMemoryFacts().filter((m) => m.id !== id),
    );
  },

  // Tool Logs
  getToolLogs(): ToolLogEntry[] {
    return readJson<ToolLogEntry[]>(KEYS.TOOL_LOGS, []);
  },
  appendToolLog(entry: Omit<ToolLogEntry, 'id' | 'timestamp'>) {
    const curr = StorageService.getToolLogs();
    const next: ToolLogEntry = {
      ...entry,
      id: nextId(),
      timestamp: Date.now(),
    };
    writeJson(KEYS.TOOL_LOGS, [...curr.slice(-99), next]);
  },

  // Routines
  getRoutines(): AgentRoutine[] {
    return readJson<AgentRoutine[]>(KEYS.ROUTINES, []);
  },
  saveRoutine(routine: AgentRoutine) {
    const list = StorageService.getRoutines().filter((r) => r.id !== routine.id);
    writeJson(KEYS.ROUTINES, [...list, routine]);
  },
  deleteRoutine(id: string) {
    writeJson(
      KEYS.ROUTINES,
      StorageService.getRoutines().filter((r) => r.id !== id),
    );
  },
  clearRoutines() {
    writeJson(KEYS.ROUTINES, []);
  },
};
