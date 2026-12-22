export type Role = 'SYSTEM' | 'USER' | 'ASSISTANT';

export type SearchMode = 'QUICK' | 'PRO' | 'DEEP';

export type SearchFocus = 'ALL' | 'ACADEMIC' | 'NEWS' | 'VIDEO' | 'SOCIAL' | 'FINANCE';

export type AttachmentKind = 'IMAGE' | 'DOCUMENT';

export interface Attachment {
  id: string;
  name: string;
  mimeType: string;
  kind: AttachmentKind;
  base64Data?: string;
  textContent?: string;
  sizeBytes?: number;
}

export interface Source {
  index: number;
  title: string;
  url: string;
  snippet: string;
  domain: string;
  date?: string;
}

export interface ToolStep {
  id: string;
  toolName: string;
  inputSummary: string;
  outputSummary: string;
  actionType?: string;
  actionPayload?: string;
  confirmed?: boolean;
  cancelled?: boolean;
}

export interface ChatMessage {
  id: string;
  conversationId: string;
  role: Role;
  content: string;
  thinkingSummary?: string;
  sources?: Source[];
  toolSteps?: ToolStep[];
  attachments?: Attachment[];
  relatedQuestions?: string[];
  createdAt: number;
  isStreaming?: boolean;
  isError?: boolean;
}

export interface Conversation {
  id: string;
  title: string;
  spaceId?: string | null;
  mode: SearchMode;
  focus: SearchFocus;
  pinned: boolean;
  createdAt: number;
  updatedAt: number;
}

export interface Space {
  id: string;
  name: string;
  description: string;
  instructions: string;
  defaultFocus: SearchFocus;
  iconName: string;
  isBuiltin: boolean;
  createdAt: number;
}

export interface MemoryFact {
  id: string;
  content: string;
  createdAt: number;
}

export interface ToolLogEntry {
  id: string;
  toolName: string;
  status: 'SUCCESS' | 'BLOCKED' | 'CANCELLED' | 'ERROR';
  summary: string;
  timestamp: number;
}

export interface AgentRoutine {
  id: string;
  title: string;
  prompt: string;
  intervalMinutes: number;
  nextRunAt: number;
  lastResult?: string;
  enabled: boolean;
}

export interface ReminderItem {
  id: string;
  title: string;
  message: string;
  triggerAt: number;
  fired: boolean;
}

export interface GeneratedFileItem {
  id: string;
  filename: string;
  mimeType: string;
  content: string;
  sizeBytes: number;
  createdAt: number;
}

export interface GeneratedImageItem {
  id: string;
  prompt: string;
  dataUrl: string;
  createdAt: number;
}

export type AiProviderType = 'OPENAI_COMPAT' | 'GEMINI' | 'ANTHROPIC';

export interface AiConfig {
  baseUrl: string;
  model: string;
  apiKey: string;
  providerType?: AiProviderType;
}

export interface ModelProfile {
  id: string;
  name: string;
  baseUrl: string;
  model: string;
  apiKey: string;
  providerType: AiProviderType;
  enabled: boolean;
}

export interface ProviderCapabilities {
  baseUrl: string;
  supportsVision: boolean;
  supportsToolCalling: boolean;
  supportsImageGeneration: boolean;
  supportsSpeechToText: boolean;
  supportsTextToSpeech: boolean;
  discoveredModels: string[];
  checkedAt: number;
  error?: string;
}

export interface SearchConfig {
  provider: 'TAVILY' | 'FALLBACK';
  tavilyApiKey: string;
}

export type VoiceProviderMode = 'AUTO' | 'SYSTEM' | 'OPENAI_COMPAT' | 'ELEVENLABS';

export interface VoiceConfig {
  provider: VoiceProviderMode;
  ttsBaseUrl: string;
  ttsApiKey: string;
  ttsModel: string;
  ttsVoice: string;
}

export type SttProviderMode = 'AUTO' | 'WEB_SPEECH' | 'CLOUD_WHISPER';

export interface SttConfig {
  provider: SttProviderMode;
  baseUrl: string;
  apiKey: string;
  model: string;
  language: string;
}

export interface ImageGenConfig {
  baseUrl: string;
  apiKey: string;
  model: string;
}

export interface GitHubConfig {
  token: string;
  defaultUsername: string;
}

export type AppLanguage = 'SYSTEM' | 'UZ' | 'RU' | 'EN';
export type ThemeStyle = 'MONO' | 'TEAL' | 'DYNAMIC';
export type DarkMode = 'DARK' | 'LIGHT' | 'SYSTEM';

export interface AppSettings {
  language: AppLanguage;
  themeStyle: ThemeStyle;
  darkMode: DarkMode;
  agentToolsEnabled: boolean;
  webSearchFallbackEnabled: boolean;
  streamAnimationsEnabled: boolean;
  screenIndicatorEnabled: boolean;
  wakeWordEnabled: boolean;
  tokenBudget: number; // 0 = unlimited
  blockedPackages: string[];
}

export interface TokenUsageStats {
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
  requestCount: number;
  lastUpdated: number;
}

export interface UserAccount {
  id: string;
  displayName: string;
  email: string;
  phone: string;
  roleOrBio: string;
  avatarDataUrl?: string;
  createdAt: number;
}

export type PhoneAppCategory =
  | 'MESSAGING'
  | 'MEDIA'
  | 'PRODUCTIVITY'
  | 'MAPS_TRAVEL'
  | 'SYSTEM'
  | 'OTHER';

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

export interface ConnectedWebApp {
  id: string;
  packageName: string;
  label: string;
  category: PhoneAppCategory;
  supportedActions: PhoneAppActionKind[];
  webUrl: string;
  isConnected: boolean;
}

export type JarvisOrbState =
  | 'IDLE'
  | 'LISTENING'
  | 'THINKING'
  | 'SPEAKING'
  | 'AWAITING_CONFIRMATION'
  | 'BLOCKED'
  | 'ERROR';

export type AppRoute =
  | 'HOME'
  | 'CHAT'
  | 'VOICE'
  | 'DISCOVER'
  | 'LIBRARY'
  | 'SPACES'
  | 'AGENTS'
  | 'CONNECTED_APPS'
  | 'SETTINGS'
  | 'AUTH';

export interface PipelineProgress {
  phase: 'IDLE' | 'AGENT_TOOL' | 'PLANNING' | 'SEARCHING' | 'THINKING' | 'STREAMING';
  label: string;
  activeProvider?: string;
  isFallback?: boolean;
}
