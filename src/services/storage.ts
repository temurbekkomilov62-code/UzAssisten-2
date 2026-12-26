import { ApiConfigPolicy } from '../domain/apiConfigPolicy';
import { BlockedAppsPolicy } from '../domain/blockedAppsPolicy';
import { DISCOVER_TEMPLATES } from '../domain/discoverTemplates';
import type {
  AgentRoutine,
  AiConfig,
  AiTrainingSnapshot,
  AppSettings,
  BriefingConfig,
  ChatMessage,
  CloudSyncMeta,
  Conversation,
  CustomConnector,
  DiscoveredModel,
  GitHubConfig,
  ManualConnectorTokens,
  MemoryFact,
  ModelProfile,
  PhoneAppEntry,
  PromptLang,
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
  AI_TRAINING: 'uz_ai_training',
  CUSTOM_APPS: 'uz_custom_apps',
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
  CUSTOM_CONNECTORS: 'uz_custom_connectors',
  MANUAL_CONNECTOR_TOKENS: 'uz_manual_connector_tokens',
  CLOUD_SYNC_META: 'uz_cloud_sync_meta',
  BRIEFING_CONFIG: 'uz_briefing_config',
  REMINDERS: 'uz_reminders',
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

export interface StoredReminder {
  id: number;
  title: string;
  message: string;
  triggerAt: number;
}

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
  connectedApps: [
    'org.telegram.messenger',
    'com.whatsapp',
    'com.google.android.youtube',
    'com.google.android.gm',
    'com.google.android.apps.maps',
    'com.instagram.android',
    'com.github.android',
    'com.google.android.calendar',
    'com.android.chrome',
    'com.android.dialer',
    'com.android.mms',
    'com.spotify.music',
  ],
  autoRunAppActions: true,
  wakeWordEnabled: false,
  blockedApps: [...BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES],
  screenIndicatorEnabled: true,
  backendUrl: '',
  autoSpeakReplies: false,
  multiAgentEnabled: false,
};

export const defaultBriefingConfig: BriefingConfig = {
  enabled: true,
  hour: 8,
  minute: 0,
  city: 'Tashkent',
  includeNews: true,
  lastGeneratedDate: '',
  lastSummary: '',
  lastGeneratedAt: 0,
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
  saveAiConfig: (cfg: AiConfig) => {
    writeJson(KEYS.AI_CONFIG, cfg);
    StorageService.refreshAiTraining(cfg);
  },

  getAiTraining: (): AiTrainingSnapshot | null => readJson<AiTrainingSnapshot | null>(KEYS.AI_TRAINING, null),
  refreshAiTraining: (cfgOverride?: AiConfig): AiTrainingSnapshot | null => {
    const cfg = cfgOverride ?? StorageService.getAiConfig();
    if (!ApiConfigPolicy.isConfigUsable(cfg)) {
      try {
        localStorage.removeItem(KEYS.AI_TRAINING);
        emitUpdate();
      } catch {
        // ignore
      }
      return null;
    }
    const snapshot: AiTrainingSnapshot = {
      model: cfg.model.trim(),
      baseUrl: cfg.baseUrl.trim(),
      trainedAt: Date.now(),
      spacesCount: StorageService.getSpaces().length,
      workflowsCount: DISCOVER_TEMPLATES.length,
    };
    writeJson(KEYS.AI_TRAINING, snapshot);
    return snapshot;
  },

  buildWorkspaceBriefing: (
    lang: PromptLang,
    liveFilesSummary = '',
    connectorsSummary = '',
  ): string => {
    const spaces = StorageService.getSpaces();
    const spaceLines = spaces
      .map((s) => `- ${s.name} (${s.defaultFocus}): ${s.description}. Qoidasi: ${s.systemInstructions}`)
      .join('\n');

    const discoverLines = DISCOVER_TEMPLATES.map((tpl) => {
      const cap =
        lang === 'RU' ? tpl.capabilityRu : lang === 'EN' ? tpl.capabilityEn : tpl.capabilityUz;
      return `- ${cap}`;
    }).join('\n');

    const settings = StorageService.getSettings();
    const customApps = StorageService.getCustomApps();
    const customAppsNote = customApps.length
      ? customApps.map((a) => `${a.label} (${a.webUrl})`).join(', ')
      : '';
    const liveFilesNote = liveFilesSummary.trim()
      ? `\n${liveFilesSummary.trim()}`
      : '';
    const connectorsNote = connectorsSummary.trim()
      ? `\n5) ULANGAN CONNECTORS (Bulut, Git, AI va Tashqi Xizmatlar):\n${connectorsSummary.trim()}`
      : '';

    if (lang === 'RU') {
      return `Авто-обучение рабочего пространства UzAssistent:
1) Доступные роли Spaces (используй автоматически по запросу пользователя):
${spaceLines}

2) Доступные сценарии Discover и быстрые инструменты (AI Картинка / Создать файл):
${discoverLines}

3) УСТАНОВЛЕННЫЕ ПРИЛОЖЕНИЯ, ФАЙЛЫ И КАРТИНКИ НА УСТРОЙСТВЕ (АВТО-РЕЖИМ):
- Подключённые и пользовательские приложения (${settings.connectedApps.length} шт.${customAppsNote ? `; пользовательские: ${customAppsNote}` : ''}): автоматически используй connected_apps, open_app, run_app_action, compose_email без лишних вопросов (безопасные открытия, поиск, навигация выполняются автоматически; только перед отправкой SMS/звонков/сообщений/email проси «Yuboraymi, janob?»).
- Файлы и картинки устройства (list_device_files, read_device_file, inspect_image, open_device_file, edit_device_file, edit_device_image): читай, просматривай, открывай и редактируй автоматически.${liveFilesNote}

4) ТОЧНЫЕ МЕСТА СОХРАНЕНИЯ ФАЙЛОВ И КАРТИНОК:
- Картинки (generate_image / edit_device_image): готовое PNG-изображение появляется прямо в карточке ответа в чате и автоматически сохраняется в папку Downloads браузера и рабочее пространство.
- Файлы (create_file / edit_device_file): файл появляется в карточке ответа в чате (OPEN_FILE), обновляет подключённую папку и автоматически скачивается в папку Downloads браузера.${connectorsNote}`;
    }

    if (lang === 'EN') {
      return `UzAssistent Auto-Trained Workspace Knowledge:
1) Specialist Spaces (apply these personas automatically whenever relevant):
${spaceLines}

2) Discover Workflows & Chat Tools (AI Image / Create File):
${discoverLines}

3) INSTALLED APPS, DEVICE FILES & IMAGES (AUTO MODE):
- Connected & custom apps (${settings.connectedApps.length} active${customAppsNote ? `; custom: ${customAppsNote}` : ''}): automatically call connected_apps, open_app, run_app_action, compose_email to open, search, navigate, or run tasks immediately (only ask "Yuboraymi, janob?" before sending calls/SMS/messages/emails).
- Device Files & Images (list_device_files, read_device_file, inspect_image, open_device_file, edit_device_file, edit_device_image): automatically inspect, read, open, and edit files & images.${liveFilesNote}

4) EXACT OUTPUT DESTINATIONS FOR GENERATED IMAGES & CREATED FILES:
- Images (generate_image / edit_device_image): lands directly inside the chat card (GENERATED_IMAGE), saves to Device Workspace, and auto-downloads to browser Downloads folder.
- Files (create_file / edit_device_file): lands inside the chat card (OPEN_FILE), updates the connected folder if active, and auto-downloads to browser Downloads folder.${connectorsNote}`;
    }

    return `UzAssistent avto-o'qitilgan ish maydoni bilimlari (API modeli ulanganda avtomatik yuklanadi):
1) Mavjud Spaces mutaxassis rollari (foydalanuvchi so'roviga ko'ra avtomatik shu rolda javob ber):
${spaceLines}

2) Mavjud Discover yo'nalishlari va tezkor imkoniyatlar (AI Rasm / Fayl yaratish):
${discoverLines}

3) TELEFONDAGI ILOVALAR, FAYLLAR VA RASMLAR BILAN AVTO ISHLASH:
- O'rnatilgan va ulangan ilovalar (${settings.connectedApps.length} ta faol${customAppsNote ? `; qo'shilganlar: ${customAppsNote}` : ''}): foydalanuvchi ilova ochish, qidirish, yo'l ko'rsatish yoki vazifa bajarishni so'rasa connected_apps / open_app / run_app_action asboblarini avtomatik ishga tushir — UI xavfsiz amallarni darhol avtomatik bajaradi (faqat SMS/qo'ng'iroq/xabar/email yuborishdan oldin "Yuboraymi, janob?" deb so'ra).
- Qurilmadagi fayl va rasmlar (list_device_files, read_device_file, inspect_image, open_device_file, edit_device_file, edit_device_image): matn/kod fayllarini o'qi, rasmlarni ko'rib tahlil qil, och va tahrirlab saqla.${liveFilesNote}

4) YARATILGAN YOKI TAHRIRLANGAN RASM VA FAYLLAR QAYERGA TUSHISHI:
- AI Rasm (generate_image / edit_device_image): natija darhol chatdagi rasm kartasiga (GENERATED_IMAGE) chiqadi, qurilma ish maydoniga saqlanadi va avtomatik brauzerning Downloads jildiga tushadi.
- Fayl (create_file / edit_device_file): natija darhol chatdagi fayl kartasiga (OPEN_FILE) chiqadi, ulangan jild bo'lsa to'g'ridan-to'g'ri yangilanadi va avtomatik brauzerning Downloads jildiga tushadi.${connectorsNote}`;
  },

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

  getCustomApps: (): PhoneAppEntry[] => readJson<PhoneAppEntry[]>(KEYS.CUSTOM_APPS, []),
  saveCustomApp: (app: PhoneAppEntry) => {
    const cleanPkg = app.packageName.trim() || `custom.${app.label.toLowerCase().replace(/[^a-z0-9]+/g, '.')}`;
    const entry: PhoneAppEntry = { ...app, packageName: cleanPkg, isCustom: true };
    const list = StorageService.getCustomApps().filter((a) => a.packageName !== cleanPkg);
    writeJson(KEYS.CUSTOM_APPS, [entry, ...list]);
    return entry;
  },
  deleteCustomApp: (packageName: string) => {
    writeJson(
      KEYS.CUSTOM_APPS,
      StorageService.getCustomApps().filter((a) => a.packageName !== packageName),
    );
  },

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
      StorageService.refreshAiTraining();
      return updatedItem!;
    }
    const created: Space = {
      ...space,
      id: nextId(),
      createdAt: Date.now(),
      isBuiltIn: false,
    };
    writeJson(KEYS.SPACES, [created, ...list]);
    StorageService.refreshAiTraining();
    return created;
  },
  deleteSpace(id: number) {
    const list = StorageService.getSpaces().filter((s) => s.id !== id || s.isBuiltIn);
    writeJson(KEYS.SPACES, list);
    StorageService.refreshAiTraining();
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

  // Custom Webhook / REST Connectors
  getCustomConnectors: (): CustomConnector[] => readJson<CustomConnector[]>(KEYS.CUSTOM_CONNECTORS, []),
  saveCustomConnector(conn: CustomConnector) {
    const list = StorageService.getCustomConnectors().filter((c) => c.id !== conn.id);
    writeJson(KEYS.CUSTOM_CONNECTORS, [conn, ...list]);
  },
  deleteCustomConnector(id: string) {
    writeJson(
      KEYS.CUSTOM_CONNECTORS,
      StorageService.getCustomConnectors().filter((c) => c.id !== id),
    );
  },

  // Manual 3P Connector Tokens (optional fallback when OAuth secrets aren't set)
  getManualConnectorTokens: (): ManualConnectorTokens => ({
    notionToken: '',
    slackToken: '',
    spotifyToken: '',
    telegramBotToken: '',
    telegramDefaultChatId: '',
    instagramToken: '',
    todoistToken: '',
    trelloKey: '',
    trelloToken: '',
    dropboxToken: '',
    onedriveToken: '',
    whatsappToken: '',
    whatsappPhoneId: '',
    ...readJson<Partial<ManualConnectorTokens>>(KEYS.MANUAL_CONNECTOR_TOKENS, {}),
  }),
  saveManualConnectorTokens(tokens: ManualConnectorTokens) {
    writeJson(KEYS.MANUAL_CONNECTOR_TOKENS, tokens);
  },

  // Google Drive Cloud Sync Metadata & Snapshot
  getCloudSyncMeta: (): CloudSyncMeta | null =>
    readJson<CloudSyncMeta | null>(KEYS.CLOUD_SYNC_META, null),
  saveCloudSyncMeta(meta: CloudSyncMeta) {
    writeJson(KEYS.CLOUD_SYNC_META, meta);
  },

  // Smart Reminders
  getReminders: (): StoredReminder[] =>
    [...readJson<StoredReminder[]>(KEYS.REMINDERS, [])].sort((a, b) => a.triggerAt - b.triggerAt),
  saveReminder(reminder: StoredReminder) {
    const list = StorageService.getReminders().filter((r) => r.id !== reminder.id);
    writeJson(KEYS.REMINDERS, [...list, reminder]);
  },
  deleteReminder(id: number) {
    writeJson(KEYS.REMINDERS, StorageService.getReminders().filter((r) => r.id !== id));
  },

  // Daily Smart Briefing
  getBriefingConfig: (): BriefingConfig => ({
    ...defaultBriefingConfig,
    ...readJson<Partial<BriefingConfig>>(KEYS.BRIEFING_CONFIG, {}),
  }),
  saveBriefingConfig(cfg: BriefingConfig) {
    writeJson(KEYS.BRIEFING_CONFIG, cfg);
  },

  exportWorkspaceSnapshotJson(): { json: string; meta: Omit<CloudSyncMeta, 'lastSyncedAt' | 'driveFileId'> } {
    const conversations = StorageService.getConversations();
    const messages = readJson<Record<string, ChatMessage[]>>(KEYS.MESSAGES, {});
    const spaces = StorageService.getSpaces();
    const memoryFacts = StorageService.getMemoryFacts();
    const settings = StorageService.getSettings();
    const routines = StorageService.getRoutines();
    const customApps = StorageService.getCustomApps();
    const customConnectors = StorageService.getCustomConnectors().map((c) => ({
      ...c,
      authHeader: '', // never back up secrets into Drive JSON
    }));
    const reminders = StorageService.getReminders();
    const payload = {
      version: 2,
      app: 'UzAssisten',
      exportedAt: Date.now(),
      conversations,
      messages,
      spaces,
      memoryFacts,
      settings,
      routines,
      reminders,
      customApps,
      customConnectors,
    };
    return {
      json: JSON.stringify(payload, null, 2),
      meta: {
        conversationsCount: conversations.length,
        spacesCount: spaces.length,
        memoryCount: memoryFacts.length,
      },
    };
  },

  importWorkspaceSnapshotJson(rawJson: string): Omit<CloudSyncMeta, 'lastSyncedAt' | 'driveFileId'> {
    const parsed = JSON.parse(rawJson) as Record<string, unknown>;
    const now = Date.now();
    let conversationsCount = 0;
    let spacesCount = 0;
    let memoryCount = 0;

    if (Array.isArray(parsed['conversations'])) {
      const conversations = (parsed['conversations'] as Array<Record<string, unknown>>).map((c) => ({
        id: Number(c['id']) || nextId(),
        title: String(c['title'] ?? 'Chat'),
        createdAt: Number(c['createdAt'] ?? c['updatedAt'] ?? now),
        updatedAt: Number(c['updatedAt'] ?? now),
        pinned: Boolean(c['pinned']),
        spaceId: c['spaceId'] === null || c['spaceId'] === undefined ? null : Number(c['spaceId']),
      }));
      conversationsCount = conversations.length;
      writeJson(KEYS.CONVERSATIONS, conversations);
    }

    const rawMessages = parsed['messages'];
    if (Array.isArray(rawMessages)) {
      // Android app formati: xabarlar tekis massiv, conversationId bilan
      const grouped: Record<string, ChatMessage[]> = {};
      (rawMessages as Array<Record<string, unknown>>).forEach((m) => {
        const convId = Number(m['conversationId']);
        if (!convId) return;
        const rawRole = String(m['role'] ?? 'USER').toUpperCase();
        const role: ChatMessage['role'] =
          rawRole === 'ASSISTANT' || rawRole === 'SYSTEM' || rawRole === 'TOOL' ? rawRole : 'USER';
        const msg: ChatMessage = {
          id: Number(m['id']) || nextId(),
          conversationId: convId,
          role,
          content: String(m['content'] ?? ''),
          createdAt: Number(m['createdAt'] ?? now),
          sources: Array.isArray(m['sources']) ? (m['sources'] as ChatMessage['sources']) : [],
          related: Array.isArray(m['related']) ? (m['related'] as string[]) : [],
          attachments: Array.isArray(m['attachments']) ? (m['attachments'] as ChatMessage['attachments']) : [],
          toolSteps: Array.isArray(m['toolSteps']) ? (m['toolSteps'] as ChatMessage['toolSteps']) : [],
        };
        if (!grouped[String(convId)]) grouped[String(convId)] = [];
        grouped[String(convId)].push(msg);
      });
      writeJson(KEYS.MESSAGES, grouped);
    } else if (rawMessages && typeof rawMessages === 'object') {
      writeJson(KEYS.MESSAGES, rawMessages);
    }

    if (Array.isArray(parsed['spaces'])) {
      const spaces = (parsed['spaces'] as Array<Record<string, unknown>>).map((s, idx) => ({
        id: Number(s['id']) || idx + 1,
        name: String(s['name'] ?? 'Space'),
        description: String(s['description'] ?? ''),
        systemInstructions: String(s['systemInstructions'] ?? s['instructions'] ?? ''),
        iconName: String(s['iconName'] ?? s['iconKey'] ?? 'spark'),
        defaultFocus: String(s['defaultFocus'] ?? 'ALL') as unknown as Space['defaultFocus'],
        createdAt: Number(s['createdAt'] ?? s['updatedAt'] ?? now),
        isBuiltIn: Boolean(s['isBuiltIn'] ?? s['isBuiltin'] ?? false),
      }));
      spacesCount = spaces.length;
      writeJson(KEYS.SPACES, spaces);
    }

    if (Array.isArray(parsed['memoryFacts'])) {
      const facts = (parsed['memoryFacts'] as Array<Record<string, unknown>>)
        .map((m, idx) => ({
          id: Number(m['id']) || idx + 1,
          content: String(m['content'] ?? m['fact'] ?? ''),
          createdAt: Number(m['createdAt'] ?? now),
        }))
        .filter((m) => m.content.trim().length > 0);
      memoryCount = facts.length;
      writeJson(KEYS.MEMORY, facts);
    }

    if (parsed['settings'] && typeof parsed['settings'] === 'object') {
      const rawSettings = parsed['settings'] as Record<string, unknown>;
      const nextSettings = { ...rawSettings } as Partial<AppSettings>;
      if (!nextSettings.responseLanguage || nextSettings.responseLanguage === ('SYSTEM' as unknown as AppSettings['responseLanguage'])) {
        nextSettings.responseLanguage = 'AUTO';
      }
      writeJson(KEYS.SETTINGS, { ...defaultSettings, ...nextSettings });
    }

    if (Array.isArray(parsed['routines'])) {
      writeJson(KEYS.ROUTINES, parsed['routines']);
    }

    if (Array.isArray(parsed['reminders'])) {
      const reminders: StoredReminder[] = (parsed['reminders'] as Array<Record<string, unknown>>)
        .map((r, idx) => ({
          id: Number(r['id']) || idx + 1,
          title: String(r['title'] ?? ''),
          message: String(r['message'] ?? r['body'] ?? ''),
          triggerAt: Number(r['triggerAt'] ?? r['triggerAtMs'] ?? 0),
        }))
        .filter((r) => r.title.trim().length > 0 && r.triggerAt > now);
      writeJson(KEYS.REMINDERS, reminders);
    }

    if (Array.isArray(parsed['customApps'])) {
      writeJson(KEYS.CUSTOM_APPS, parsed['customApps']);
    }
    if (Array.isArray(parsed['customConnectors'])) {
      const existing = StorageService.getCustomConnectors();
      const merged = (parsed['customConnectors'] as CustomConnector[]).map((c) => {
        const match = existing.find((e) => e.id === c.id);
        return { ...c, authHeader: match?.authHeader || c.authHeader || '' };
      });
      writeJson(KEYS.CUSTOM_CONNECTORS, merged);
    }
    return {
      conversationsCount,
      spacesCount,
      memoryCount,
    };
  },
};
