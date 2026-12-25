import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { ApiConfigPolicy } from '../domain/apiConfigPolicy';
import { createTranslator, resolveLanguageTag } from '../i18n/useTranslation';
import { refreshOAuthStatus } from '../services/connectorsService';
import { DeviceWorkspaceService } from '../services/deviceWorkspace';
import { initGoogleWorkspaceAuth } from '../services/googleWorkspace';
import { StorageService, subscribeStore } from '../services/storage';
import type {
  AiConfig,
  AppSettings,
  Conversation,
  DiscoveredModel,
  Focus,
  MemoryFact,
  ModelProfile,
  PromptLang,
  SearchMode,
  Space,
  TokenUsageStats,
  UserAccount,
  UserAccountProfile,
} from '../types/models';

export type RouteName =
  | 'home'
  | 'discover'
  | 'library'
  | 'spaces'
  | 'chat'
  | 'voice_call'
  | 'settings'
  | 'connected_apps'
  | 'reminders'
  | 'device_files'
  | 'connectors'
  | 'agents';

export interface ChatLaunchParams {
  id?: number;
  query?: string;
  mode?: SearchMode;
  spaceId?: number;
  focus?: Focus;
  nonce?: number;
}

interface AppContextValue {
  route: RouteName;
  chatParams: ChatLaunchParams;
  navigate: (route: RouteName, chatParams?: ChatLaunchParams) => void;
  goBack: () => void;
  t: (key: string, ...args: Array<string | number>) => string;
  lang: PromptLang;
  settings: AppSettings;
  aiConfig: AiConfig;
  extraModels: ModelProfile[];
  discoveredModels: DiscoveredModel[];
  tokenUsage: TokenUsageStats;
  accountProfile: UserAccountProfile;
  currentUser: UserAccount;
  conversations: Conversation[];
  spaces: Space[];
  memoryFacts: MemoryFact[];
  activeProviderLabel: string;
  isProviderConfigured: boolean;
  updateSettings: (patch: Partial<AppSettings>) => void;
  refreshStore: () => void;
}

const AppContext = createContext<AppContextValue | null>(null);

export const AppProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [route, setRoute] = useState<RouteName>('home');
  const [historyStack, setHistoryStack] = useState<RouteName[]>(['home']);
  const [chatParams, setChatParams] = useState<ChatLaunchParams>({});
  const [tick, setTick] = useState(0);

  const refreshStore = useCallback(() => setTick((x) => x + 1), []);

  useEffect(() => subscribeStore(refreshStore), [refreshStore]);

  useEffect(() => {
    const cfg = StorageService.getAiConfig();
    if (ApiConfigPolicy.isConfigUsable(cfg) && !StorageService.getAiTraining()) {
      StorageService.refreshAiTraining(cfg);
    }
    initGoogleWorkspaceAuth();
    void refreshOAuthStatus();
    void DeviceWorkspaceService.initAutoRestore();
  }, []);

  // Read reactive snapshots from StorageService
  void tick;
  const settings = StorageService.getSettings();
  const aiConfig = StorageService.getAiConfig();
  const extraModels = StorageService.getExtraModels();
  const discoveredModels = StorageService.getDiscoveredModels();
  const tokenUsage = StorageService.getTokenUsage();
  const accountProfile = StorageService.getAccountProfile();
  const currentUser = StorageService.getActiveUser();
  const conversations = StorageService.getConversations();
  const spaces = StorageService.getSpaces();
  const memoryFacts = StorageService.getMemoryFacts();

  // Apply theme classes onto <html>
  useEffect(() => {
    const root = document.documentElement;
    root.classList.remove('theme-light', 'theme-teal', 'dark');
    const prefersDark =
      typeof window !== 'undefined' &&
      window.matchMedia &&
      window.matchMedia('(prefers-color-scheme: dark)').matches;
    const isLight =
      settings.darkMode === 'LIGHT' || (settings.darkMode === 'SYSTEM' && !prefersDark);
    if (isLight) {
      root.classList.add('theme-light');
    } else {
      root.classList.add('dark');
    }
    if (settings.themeStyle === 'TEAL') {
      root.classList.add('theme-teal');
    }
  }, [settings.darkMode, settings.themeStyle]);

  const navigate = useCallback((nextRoute: RouteName, params?: ChatLaunchParams) => {
    setRoute(nextRoute);
    setHistoryStack((prev) => [...prev.slice(-15), nextRoute]);
    if (nextRoute === 'chat') {
      setChatParams({ ...(params || {}), nonce: Date.now() });
    }
  }, []);

  const goBack = useCallback(() => {
    setHistoryStack((prev) => {
      if (prev.length <= 1) {
        setRoute('home');
        return ['home'];
      }
      const next = prev.slice(0, -1);
      setRoute(next[next.length - 1]);
      return next;
    });
  }, []);

  const updateSettings = useCallback((patch: Partial<AppSettings>) => {
    const curr = StorageService.getSettings();
    StorageService.saveSettings({ ...curr, ...patch });
  }, []);

  const responseLang =
    settings.responseLanguage === 'UZ' || settings.responseLanguage === 'RU' || settings.responseLanguage === 'EN'
      ? settings.responseLanguage
      : settings.language;
  const lang = resolveLanguageTag(responseLang);
  const t = useCallback(createTranslator(settings.language), [settings.language]);

  const isProviderConfigured = ApiConfigPolicy.isConfigUsable(aiConfig);
  const activeProviderLabel = isProviderConfigured
    ? ApiConfigPolicy.displayNameForUrl(aiConfig.baseUrl) || aiConfig.model
    : '';

  return (
    <AppContext.Provider
      value={{
        route,
        chatParams,
        navigate,
        goBack,
        t,
        lang,
        settings,
        aiConfig,
        extraModels,
        discoveredModels,
        tokenUsage,
        accountProfile,
        currentUser,
        conversations,
        spaces,
        memoryFacts,
        activeProviderLabel,
        isProviderConfigured,
        updateSettings,
        refreshStore,
      }}
    >
      {children}
    </AppContext.Provider>
  );
};

export function useApp(): AppContextValue {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error('useApp must be used inside AppProvider');
  return ctx;
}
