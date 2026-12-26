export type Role = 'SYSTEM' | 'USER' | 'ASSISTANT' | 'TOOL';

export type SearchMode = 'QUICK' | 'PRO' | 'DEEP';

export type Focus = 'ALL' | 'ACADEMIC' | 'NEWS' | 'VIDEO' | 'SOCIAL' | 'FINANCE';

export type PromptLang = 'UZ' | 'RU' | 'EN';

export type AppLanguage = 'SYSTEM' | 'UZ' | 'RU' | 'EN';

export type ThemeStyle = 'TEAL' | 'MONO' | 'DYNAMIC';

export type DarkMode = 'SYSTEM' | 'LIGHT' | 'DARK';

export type JarvisOrbState =
  | 'IDLE'
  | 'LISTENING'
  | 'THINKING'
  | 'SPEAKING'
  | 'AWAITING_CONFIRMATION'
  | 'BLOCKED'
  | 'ERROR';

export interface Attachment {
  id: string;
  name: string;
  mimeType: string;
  uri: string; // data URL or blob URL
  sizeBytes: number;
  base64Data?: string; // base64 payload without prefix
  textContent?: string;
}

export interface ToolStep {
  id: string;
  toolName: string;
  inputSummary: string;
  outputSummary: string;
  actionType?: string; // OPEN_FILE | GENERATED_IMAGE | OPEN_URL | APP_ACTION | SET_REMINDER | SET_ALARM | SET_TIMER | SEND_SMS | MAKE_CALL | COMPOSE_EMAIL | SHARE_TEXT | APPLY_FILE_DIFF
  actionPayload?: string;
  isDangerous?: boolean;
  isBlocked?: boolean;
}

export type AgentTaskRole = 'PICKER' | 'PLANNER' | 'BUILDER';

export type AgentTaskStatus = 'pending' | 'in_progress' | 'done' | 'failed';

export interface AgentTaskStep {
  id: string;
  role: AgentTaskRole;
  title: string;
  status: AgentTaskStatus;
  note?: string;
}

export interface Source {
  index: number;
  title: string;
  url: string;
  domain: string;
  snippet: string;
  date: string;
}

export interface ChatMessage {
  id: number;
  conversationId: number;
  role: Role;
  content: string;
  createdAt: number;
  sources: Source[];
  related: string[];
  attachments: Attachment[];
  toolSteps: ToolStep[];
  taskSteps?: AgentTaskStep[];
  promptTokens?: number;
  completionTokens?: number;
}

export interface Conversation {
  id: number;
  title: string;
  createdAt: number;
  updatedAt: number;
  pinned: boolean;
  spaceId: number | null;
}

export interface Space {
  id: number;
  name: string;
  description: string;
  systemInstructions: string;
  iconName: string;
  defaultFocus: Focus;
  createdAt: number;
  isBuiltIn?: boolean;
}

export interface MemoryFact {
  id: number;
  content: string;
  createdAt: number;
}

export interface ToolLogEntry {
  id: number;
  timestamp: number;
  toolName: string;
  status: 'SUCCESS' | 'BLOCKED' | 'ERROR';
  summary: string;
}

export interface AiConfig {
  baseUrl: string;
  apiKey: string;
  model: string;
}

export interface ModelProfile {
  id: string;
  name: string;
  baseUrl: string;
  apiKey: string;
  model: string;
}

export interface DiscoveredModel {
  id: string;
  name: string;
  supportsTools?: boolean;
  supportsVision?: boolean;
  isAudioStt?: boolean;
  isAudioTts?: boolean;
  supportsImageOutput?: boolean;
}

export type VoiceEngineMode = 'AUTO' | 'ELEVENLABS' | 'OPENAI_COMPAT' | 'SYSTEM';

export interface VoiceConfig {
  mode: VoiceEngineMode;
  elevenLabsApiKey: string;
  elevenLabsVoiceId: string;
  ttsBaseUrl: string;
  ttsApiKey: string;
  ttsModel: string;
  ttsVoice: string;
}

export type SttEngineMode = 'AUTO' | 'CLOUD_HTTP' | 'ANDROID_SYSTEM';

export interface SttConfig {
  mode: SttEngineMode;
  baseUrl: string;
  apiKey: string;
  model: string;
  language: string;
}

export interface GitHubConfig {
  token: string;
  defaultUsername: string;
}

export interface SearchConfig {
  tavilyApiKey: string;
}

export interface AppSettings {
  themeStyle: ThemeStyle;
  darkMode: DarkMode;
  language: AppLanguage;
  responseLanguage?: 'AUTO' | 'UZ' | 'RU' | 'EN';
  agentToolsEnabled: boolean;
  webSearchFallbackEnabled: boolean;
  streamAnimationsEnabled: boolean;
  connectedApps: string[];
  autoRunAppActions: boolean;
  wakeWordEnabled: boolean;
  blockedApps: string[];
  screenIndicatorEnabled: boolean;
  backendUrl: string;
  autoSpeakReplies: boolean;
  multiAgentEnabled: boolean;
}

export interface BriefingConfig {
  enabled: boolean;
  hour: number;
  minute: number;
  city: string;
  includeNews: boolean;
  lastGeneratedDate: string;
  lastSummary: string;
  lastGeneratedAt: number;
}

export interface TokenUsageStats {
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
  requestCount: number;
  lastPromptTokens: number;
  lastCompletionTokens: number;
  lastTotalTokens: number;
  tokenBudget: number;
}

export interface UserAccountProfile {
  displayName: string;
  email: string;
  phone: string;
  roleOrBio: string;
}

export interface UserAccount {
  id: number;
  name: string;
  email: string;
  avatarPath?: string; // data URL in browser
  passwordHash?: string;
}

export type PhoneAppActionKind =
  | 'open'
  | 'message'
  | 'search'
  | 'navigate'
  | 'call'
  | 'sms'
  | 'email'
  | 'calendar'
  | 'share'
  | 'settings';

export interface PhoneAppEntry {
  packageName: string;
  label: string;
  category: string;
  webUrl: string;
  supportedActions: PhoneAppActionKind[];
  isCustom?: boolean;
}

export interface AgentRoutine {
  id: string;
  title: string;
  prompt: string;
  intervalMinutes: number;
  nextRunAt: number;
  lastResult: string;
}

export interface AiTrainingSnapshot {
  model: string;
  baseUrl: string;
  trainedAt: number;
  spacesCount: number;
  workflowsCount: number;
}

export interface PromptContext {
  date: string;
  location: string;
  language: PromptLang;
  focus: Focus;
  memory: string;
  spaceInstructions: string;
  workspaceCapabilities: string;
  fileContext: string;
  accountSummary: string;
  connectedAppsSummary: string;
  screenAgentSummary: string;
}

export interface PendingDangerousAction {
  step: ToolStep;
  question: string;
  title: string;
  detail: string;
  targetName: string;
}

export type ChatErrorCode =
  | 'NOT_CONFIGURED'
  | 'AUTH'
  | 'RATE_LIMIT'
  | 'NETWORK'
  | 'BUDGET_EXCEEDED'
  | 'UNKNOWN';

export type OAuthConnectorId = 'github' | 'notion' | 'slack' | 'spotify';

export interface CustomConnector {
  id: string;
  name: string;
  description: string;
  url: string;
  method: 'GET' | 'POST';
  authHeader: string;
  enabled: boolean;
  lastTestedAt?: number;
  lastStatus?: string;
}

export interface ManualConnectorTokens {
  notionToken: string;
  slackToken: string;
  spotifyToken: string;
  telegramBotToken: string;
  telegramDefaultChatId: string;
  instagramToken: string;
  todoistToken: string;
  trelloKey: string;
  trelloToken: string;
  dropboxToken: string;
  onedriveToken: string;
  whatsappToken: string;
  whatsappPhoneId: string;
}

export interface CloudSyncMeta {
  lastSyncedAt: number;
  driveFileId?: string;
  conversationsCount: number;
  spacesCount: number;
  memoryCount: number;
}

