import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import {
  AgentRoutine,
  AiConfig,
  AppRoute,
  AppSettings,
  Attachment,
  ChatMessage,
  Conversation,
  GeneratedFileItem,
  GeneratedImageItem,
  GitHubConfig,
  ImageGenConfig,
  JarvisOrbState,
  MemoryFact,
  ModelProfile,
  PipelineProgress,
  ProviderCapabilities,
  ReminderItem,
  SearchConfig,
  SearchFocus,
  SearchMode,
  Space,
  SttConfig,
  ToolLogEntry,
  ToolStep,
  UserAccount,
  VoiceConfig,
} from '../types/models';
import {
  hashPassword,
  loadState,
  PersistedState,
  saveState,
  uid,
} from './storage';
import { runAskPipeline } from './askPipeline';
import { ToolContext } from './tools';
import { speakWithCloudTts } from './aiProvider';
import { getStrings, resolveLanguage } from '../i18n/strings';

export interface ToastItem {
  id: string;
  message: string;
  tone?: 'info' | 'success' | 'error';
}

interface AppContextValue {
  state: PersistedState;
  strings: ReturnType<typeof getStrings>;
  route: AppRoute;
  setRoute: (r: AppRoute) => void;
  activeConversationId: string | null;
  activeConversation: Conversation | null;
  activeMessages: ChatMessage[];
  activeSpace: Space | null;
  setActiveSpaceId: (id: string | null) => void;
  selectedMode: SearchMode;
  setSelectedMode: (m: SearchMode) => void;
  selectedFocus: SearchFocus;
  setSelectedFocus: (f: SearchFocus) => void;
  isGenerating: boolean;
  progress: PipelineProgress;
  orbState: JarvisOrbState;
  setOrbState: (s: JarvisOrbState) => void;
  speakingMessageId: string | null;
  toasts: ToastItem[];
  showToast: (message: string, tone?: 'info' | 'success' | 'error') => void;
  openConversation: (conversationId: string) => void;
  startNewChat: (spaceId?: string | null) => void;
  sendPrompt: (
    text: string,
    attachments?: Attachment[],
    opts?: {
      mode?: SearchMode;
      focus?: SearchFocus;
      spaceId?: string | null;
      conversationId?: string | null;
    },
  ) => Promise<void>;
  stopGeneration: () => void;
  regenerateAssistantMessage: (messageId: string) => Promise<void>;
  editAndResendUserMessage: (messageId: string, newText: string) => Promise<void>;
  deleteMessage: (messageId: string) => void;
  confirmToolStep: (messageId: string, stepId: string) => void;
  declineToolStep: (messageId: string, stepId: string) => void;
  togglePinConversation: (id: string) => void;
  renameConversation: (id: string, title: string) => void;
  deleteConversation: (id: string) => void;
  createSpace: (data: { name: string; description: string; instructions: string; defaultFocus: SearchFocus; iconName: string }) => void;
  deleteSpace: (id: string) => void;
  addMemoryFact: (content: string) => void;
  deleteMemoryFact: (id: string) => void;
  updateAiConfig: (patch: Partial<AiConfig>) => void;
  updateSettings: (patch: Partial<AppSettings>) => void;
  updateSearchConfig: (patch: Partial<SearchConfig>) => void;
  updateVoiceConfig: (patch: Partial<VoiceConfig>) => void;
  updateSttConfig: (patch: Partial<SttConfig>) => void;
  updateImageGenConfig: (patch: Partial<ImageGenConfig>) => void;
  updateGitHubConfig: (patch: Partial<GitHubConfig>) => void;
  saveCapabilities: (caps: ProviderCapabilities) => void;
  addModelProfile: (profile: Omit<ModelProfile, 'id'>) => void;
  toggleModelProfile: (id: string) => void;
  deleteModelProfile: (id: string) => void;
  toggleConnectedApp: (id: string) => void;
  addBlockedPackage: (pkg: string) => void;
  removeBlockedPackage: (pkg: string) => void;
  resetTokenUsage: () => void;
  updateUserProfile: (patch: Partial<UserAccount>) => void;
  signInLocal: (email: string, password: string) => Promise<boolean>;
  registerLocal: (name: string, email: string, password: string) => Promise<boolean>;
  signOutLocal: () => void;
  speakText: (text: string, messageId?: string) => Promise<void>;
  stopSpeaking: () => void;
  cancelRoutineById: (id: string) => void;
  readAttachmentFile: (file: File) => Promise<Attachment>;
}

const AppContext = createContext<AppContextValue | null>(null);

export const AppProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [state, setState] = useState<PersistedState>(() => loadState());
  const [route, setRoute] = useState<AppRoute>(() =>
    loadState().authGateEnabled && !loadState().activeUser ? 'AUTH' : 'HOME',
  );
  const [activeConversationId, setActiveConversationId] = useState<string | null>(null);
  const [activeSpaceId, setActiveSpaceId] = useState<string | null>(null);
  const [selectedMode, setSelectedMode] = useState<SearchMode>('PRO');
  const [selectedFocus, setSelectedFocus] = useState<SearchFocus>('ALL');
  const [isGenerating, setIsGenerating] = useState(false);
  const [progress, setProgress] = useState<PipelineProgress>({ phase: 'IDLE', label: '' });
  const [orbState, setOrbState] = useState<JarvisOrbState>('IDLE');
  const [speakingMessageId, setSpeakingMessageId] = useState<string | null>(null);
  const [toasts, setToasts] = useState<ToastItem[]>([]);

  const stateRef = useRef(state);
  stateRef.current = state;

  const abortRef = useRef<AbortController | null>(null);
  const audioRef = useRef<HTMLAudioElement | null>(null);

  // Persist to localStorage
  useEffect(() => {
    saveState(state);
  }, [state]);

  // Apply Dark/Light theme and ThemeStyle
  useEffect(() => {
    const root = document.documentElement;
    const isDark =
      state.settings.darkMode === 'DARK' ||
      (state.settings.darkMode === 'SYSTEM' &&
        window.matchMedia('(prefers-color-scheme: dark)').matches);
    root.classList.toggle('dark', isDark);
    root.setAttribute('data-theme-style', state.settings.themeStyle);
    root.lang = resolveLanguage(state.settings.language).toLowerCase();
  }, [state.settings.darkMode, state.settings.themeStyle, state.settings.language]);

  const showToast = useCallback((message: string, tone: 'info' | 'success' | 'error' = 'info') => {
    const id = uid('toast');
    setToasts((prev) => [...prev, { id, message, tone }]);
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 3400);
  }, []);

  // Poll Reminders every 10s
  useEffect(() => {
    const timer = setInterval(() => {
      const now = Date.now();
      const due = stateRef.current.reminders.filter((r) => !r.fired && r.triggerAt <= now);
      if (due.length === 0) return;
      setState((prev) => ({
        ...prev,
        reminders: prev.reminders.map((r) => (r.triggerAt <= now ? { ...r, fired: true } : r)),
      }));
      for (const r of due) {
        showToast(`🔔 ${r.title}: ${r.message}`, 'info');
        if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
          new Notification(r.title, { body: r.message });
        }
      }
    }, 10_000);
    return () => clearInterval(timer);
  }, [showToast]);

  // Optional Browser Wake Word Listener ("Jarvis")
  useEffect(() => {
    if (!state.settings.wakeWordEnabled) return;
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const SpeechRec = (window as any).SpeechRecognition || (window as any).webkitSpeechRecognition;
    if (!SpeechRec) return;

    let active = true;
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const rec: any = new SpeechRec();
    rec.continuous = true;
    rec.interimResults = true;
    rec.lang = 'en-US';

    rec.onresult = (event: { results: ArrayLike<{ [0]: { transcript: string } }> }) => {
      for (let i = 0; i < event.results.length; i++) {
        const transcript = event.results[i][0]?.transcript?.toLowerCase() ?? '';
        if (transcript.includes('jarvis') || transcript.includes('uzassistent')) {
          showToast('🎙️ "Jarvis" aniqlandi — Live Ovoz ochildi', 'success');
          setRoute('VOICE');
          break;
        }
      }
    };
    rec.onerror = () => {
      // silent
    };
    rec.onend = () => {
      if (active) {
        try {
          rec.start();
        } catch {
          // ignore
        }
      }
    };
    try {
      rec.start();
    } catch {
      // ignore
    }
    return () => {
      active = false;
      try {
        rec.stop();
      } catch {
        // ignore
      }
    };
  }, [state.settings.wakeWordEnabled, showToast]);

  const strings = useMemo(() => getStrings(state.settings.language), [state.settings.language]);

  const activeConversation = useMemo(
    () => state.conversations.find((c) => c.id === activeConversationId) ?? null,
    [state.conversations, activeConversationId],
  );

  const activeMessages = useMemo(
    () => (activeConversationId ? state.messages[activeConversationId] ?? [] : []),
    [state.messages, activeConversationId],
  );

  const activeSpace = useMemo(() => {
    const id = activeConversation?.spaceId ?? activeSpaceId;
    return id ? state.spaces.find((s) => s.id === id) ?? null : null;
  }, [state.spaces, activeConversation, activeSpaceId]);

  const openConversation = useCallback((conversationId: string) => {
    setActiveConversationId(conversationId);
    const conv = stateRef.current.conversations.find((c) => c.id === conversationId);
    if (conv) {
      setSelectedMode(conv.mode);
      setSelectedFocus(conv.focus);
      setActiveSpaceId(conv.spaceId ?? null);
    }
    setRoute('CHAT');
  }, []);

  const startNewChat = useCallback((spaceId: string | null = null) => {
    setActiveConversationId(null);
    setActiveSpaceId(spaceId);
    if (spaceId) {
      const sp = stateRef.current.spaces.find((s) => s.id === spaceId);
      if (sp) setSelectedFocus(sp.defaultFocus);
      setRoute('CHAT');
    } else {
      setRoute('HOME');
    }
  }, []);

  const createToolContext = useCallback((): ToolContext => {
    const cur = stateRef.current;
    return {
      aiConfig: cur.aiConfig,
      imageGenConfig: cur.imageGenConfig,
      githubConfig: cur.githubConfig,
      blockedPackages: cur.settings.blockedPackages,
      connectedApps: cur.connectedApps,
      memoryFacts: cur.memoryFacts,
      toolLogs: cur.toolLogs,
      routines: cur.routines,
      onAddMemory: (fact: string) => {
        setState((prev) => ({
          ...prev,
          memoryFacts: prev.memoryFacts.some((m) => m.content.toLowerCase() === fact.toLowerCase())
            ? prev.memoryFacts
            : [{ id: uid('mem'), content: fact, createdAt: Date.now() }, ...prev.memoryFacts],
        }));
      },
      onSaveFile: (file: GeneratedFileItem) => {
        setState((prev) => ({
          ...prev,
          generatedFiles: [file, ...prev.generatedFiles].slice(0, 40),
        }));
      },
      onSaveImage: (img: GeneratedImageItem) => {
        setState((prev) => ({
          ...prev,
          generatedImages: [img, ...prev.generatedImages].slice(0, 20),
        }));
      },
      onAddReminder: (reminder: ReminderItem) => {
        if (typeof Notification !== 'undefined' && Notification.permission === 'default') {
          Notification.requestPermission().catch(() => undefined);
        }
        setState((prev) => ({
          ...prev,
          reminders: [reminder, ...prev.reminders],
        }));
      },
      onSaveRoutine: (routine: AgentRoutine) => {
        setState((prev) => ({
          ...prev,
          routines: [routine, ...prev.routines],
        }));
      },
      onCancelRoutine: (query: string, all: boolean) => {
        let removed = 0;
        setState((prev) => {
          const next = all
            ? []
            : prev.routines.filter((r) => {
                const match =
                  r.id === query ||
                  r.title.toLowerCase().includes(query.toLowerCase()) ||
                  r.prompt.toLowerCase().includes(query.toLowerCase());
                if (match) removed++;
                return !match;
              });
          if (all) removed = prev.routines.length;
          return { ...prev, routines: next };
        });
        return removed;
      },
      onLogTool: (entry: ToolLogEntry) => {
        setState((prev) => ({
          ...prev,
          toolLogs: [entry, ...prev.toolLogs].slice(0, 100),
        }));
      },
    };
  }, []);

  const executePipelineForMessage = useCallback(
    async (convId: string, question: string, attachments: Attachment[], assistantMsgId: string, historyBeforeUser: ChatMessage[], mode: SearchMode, focus: SearchFocus, space: Space | null) => {
      const controller = new AbortController();
      abortRef.current = controller;
      setIsGenerating(true);
      setOrbState('THINKING');
      setProgress({ phase: 'PLANNING', label: 'Tayyorlanmoqda...' });

      const cur = stateRef.current;

      try {
        const result = await runAskPipeline({
          conversationId: convId,
          question,
          history: historyBeforeUser,
          attachments,
          mode,
          focus,
          space,
          aiConfig: cur.aiConfig,
          fallbacks: cur.modelProfiles,
          searchConfig: cur.searchConfig,
          webSearchFallbackEnabled: cur.settings.webSearchFallbackEnabled,
          agentToolsEnabled: cur.settings.agentToolsEnabled,
          memoryFacts: cur.memoryFacts.map((m) => m.content),
          userName: cur.activeUser?.displayName,
          toolContext: createToolContext(),
          signal: controller.signal,
          onProgress: (p) => setProgress(p),
          onToolStep: (step) => {
            if (step.actionType === 'BLOCKED_APP') setOrbState('BLOCKED');
            setState((prev) => ({
              ...prev,
              messages: {
                ...prev.messages,
                [convId]: (prev.messages[convId] ?? []).map((m) =>
                  m.id === assistantMsgId ? { ...m, toolSteps: [...(m.toolSteps ?? []), step] } : m,
                ),
              },
            }));
          },
          onSources: (sources) => {
            setState((prev) => ({
              ...prev,
              messages: {
                ...prev.messages,
                [convId]: (prev.messages[convId] ?? []).map((m) =>
                  m.id === assistantMsgId ? { ...m, sources } : m,
                ),
              },
            }));
          },
          onToken: (delta) => {
            setState((prev) => ({
              ...prev,
              messages: {
                ...prev.messages,
                [convId]: (prev.messages[convId] ?? []).map((m) =>
                  m.id === assistantMsgId ? { ...m, content: m.content + delta } : m,
                ),
              },
            }));
          },
          onRelated: (relatedQuestions) => {
            setState((prev) => ({
              ...prev,
              messages: {
                ...prev.messages,
                [convId]: (prev.messages[convId] ?? []).map((m) =>
                  m.id === assistantMsgId ? { ...m, relatedQuestions } : m,
                ),
              },
            }));
          },
          onUsage: (pTok, cTok) => {
            setState((prev) => ({
              ...prev,
              tokenUsage: {
                promptTokens: prev.tokenUsage.promptTokens + pTok,
                completionTokens: prev.tokenUsage.completionTokens + cTok,
                totalTokens: prev.tokenUsage.totalTokens + pTok + cTok,
                requestCount: prev.tokenUsage.requestCount + 1,
                lastUpdated: Date.now(),
              },
            }));
          },
        });

        setState((prev) => ({
          ...prev,
          conversations: prev.conversations.map((c) =>
            c.id === convId ? { ...c, updatedAt: Date.now() } : c,
          ),
          messages: {
            ...prev.messages,
            [convId]: (prev.messages[convId] ?? []).map((m) =>
              m.id === assistantMsgId
                ? {
                    ...m,
                    content: result.content || m.content,
                    thinkingSummary: result.thinkingSummary,
                    isStreaming: false,
                  }
                : m,
            ),
          },
        }));
        setOrbState('IDLE');
      } catch (err) {
        const aborted = controller.signal.aborted;
        const errMsg = aborted
          ? ''
          : err instanceof Error
            ? err.message
            : 'Noma’lum xato yuz berdi';
        setState((prev) => ({
          ...prev,
          messages: {
            ...prev.messages,
            [convId]: (prev.messages[convId] ?? []).map((m) =>
              m.id === assistantMsgId
                ? {
                    ...m,
                    content: aborted
                      ? m.content || "_To'xtatildi_"
                      : m.content
                        ? `${m.content}\n\n⚠️ ${errMsg}`
                        : `⚠️ ${errMsg}`,
                    isStreaming: false,
                    isError: !aborted,
                  }
                : m,
            ),
          },
        }));
        setOrbState(aborted ? 'IDLE' : 'ERROR');
        if (!aborted) showToast(errMsg, 'error');
      } finally {
        abortRef.current = null;
        setIsGenerating(false);
        setProgress({ phase: 'IDLE', label: '' });
      }
    },
    [createToolContext, showToast],
  );

  const sendPrompt = useCallback(
    async (
      text: string,
      attachments: Attachment[] = [],
      opts?: {
        mode?: SearchMode;
        focus?: SearchFocus;
        spaceId?: string | null;
        conversationId?: string | null;
      },
    ) => {
      const clean = text.trim();
      if (!clean && attachments.length === 0) return;
      if (isGenerating) return;

      const cur = stateRef.current;
      if (cur.settings.tokenBudget > 0 && cur.tokenUsage.totalTokens >= cur.settings.tokenBudget) {
        showToast('Token byudjeti limitiga yetdi. Sozlamalarda byudjetni oshiring.', 'error');
        return;
      }

      const targetConvId = opts?.conversationId !== undefined ? opts.conversationId : activeConversationId;
      const mode = opts?.mode ?? selectedMode;
      const focus = opts?.focus ?? selectedFocus;
      const spaceId = opts?.spaceId !== undefined ? opts.spaceId : activeSpaceId;
      const space = spaceId ? cur.spaces.find((s) => s.id === spaceId) ?? null : null;

      let convId = targetConvId;
      const now = Date.now();
      const userMsgId = uid('msg');
      const assistantMsgId = uid('msg');

      const userMessage: ChatMessage = {
        id: userMsgId,
        conversationId: convId ?? 'pending',
        role: 'USER',
        content: clean || (attachments.length > 0 ? 'Biriktirilgan fayllarni tahlil qil' : ''),
        attachments,
        createdAt: now,
      };

      const assistantPlaceholder: ChatMessage = {
        id: assistantMsgId,
        conversationId: convId ?? 'pending',
        role: 'ASSISTANT',
        content: '',
        sources: [],
        toolSteps: [],
        relatedQuestions: [],
        createdAt: now + 1,
        isStreaming: true,
      };

      let historyBeforeUser: ChatMessage[] = [];

      if (!convId) {
        convId = uid('conv');
        userMessage.conversationId = convId;
        assistantPlaceholder.conversationId = convId;
        const title = (clean || attachments[0]?.name || 'Yangi suhbat').slice(0, 60);
        const newConv: Conversation = {
          id: convId,
          title,
          spaceId: spaceId ?? null,
          mode,
          focus,
          pinned: false,
          createdAt: now,
          updatedAt: now,
        };
        setState((prev) => ({
          ...prev,
          conversations: [newConv, ...prev.conversations],
          messages: {
            ...prev.messages,
            [convId!]: [userMessage, assistantPlaceholder],
          },
        }));
        setActiveConversationId(convId);
      } else {
        historyBeforeUser = cur.messages[convId] ?? [];
        setState((prev) => ({
          ...prev,
          conversations: prev.conversations.map((c) =>
            c.id === convId ? { ...c, updatedAt: now, mode, focus } : c,
          ),
          messages: {
            ...prev.messages,
            [convId!]: [...(prev.messages[convId!] ?? []), userMessage, assistantPlaceholder],
          },
        }));
      }

      setRoute('CHAT');
      await executePipelineForMessage(
        convId,
        userMessage.content,
        attachments,
        assistantMsgId,
        historyBeforeUser,
        mode,
        focus,
        space,
      );
    },
    [activeConversationId, activeSpaceId, executePipelineForMessage, isGenerating, selectedFocus, selectedMode, showToast],
  );

  const stopGeneration = useCallback(() => {
    abortRef.current?.abort();
  }, []);

  const regenerateAssistantMessage = useCallback(
    async (messageId: string) => {
      if (!activeConversationId || isGenerating) return;
      const msgs = stateRef.current.messages[activeConversationId] ?? [];
      const idx = msgs.findIndex((m) => m.id === messageId);
      if (idx <= 0) return;
      const prevUser = [...msgs.slice(0, idx)].reverse().find((m) => m.role === 'USER');
      if (!prevUser) return;
      const userIdx = msgs.findIndex((m) => m.id === prevUser.id);
      const historyBefore = msgs.slice(0, userIdx);

      const newAssistantId = uid('msg');
      const placeholder: ChatMessage = {
        id: newAssistantId,
        conversationId: activeConversationId,
        role: 'ASSISTANT',
        content: '',
        sources: [],
        toolSteps: [],
        relatedQuestions: [],
        createdAt: Date.now(),
        isStreaming: true,
      };
      setState((prev) => ({
        ...prev,
        messages: {
          ...prev.messages,
          [activeConversationId]: [...msgs.slice(0, idx), placeholder],
        },
      }));
      await executePipelineForMessage(
        activeConversationId,
        prevUser.content,
        prevUser.attachments ?? [],
        newAssistantId,
        historyBefore,
        selectedMode,
        selectedFocus,
        activeSpace,
      );
    },
    [activeConversationId, activeSpace, executePipelineForMessage, isGenerating, selectedFocus, selectedMode],
  );

  const editAndResendUserMessage = useCallback(
    async (messageId: string, newText: string) => {
      if (!activeConversationId || isGenerating || !newText.trim()) return;
      const msgs = stateRef.current.messages[activeConversationId] ?? [];
      const idx = msgs.findIndex((m) => m.id === messageId);
      if (idx < 0) return;
      const target = msgs[idx];
      const historyBefore = msgs.slice(0, idx);
      const updatedUser: ChatMessage = { ...target, content: newText.trim(), createdAt: Date.now() };
      const newAssistantId = uid('msg');
      const placeholder: ChatMessage = {
        id: newAssistantId,
        conversationId: activeConversationId,
        role: 'ASSISTANT',
        content: '',
        sources: [],
        toolSteps: [],
        relatedQuestions: [],
        createdAt: Date.now() + 1,
        isStreaming: true,
      };
      setState((prev) => ({
        ...prev,
        messages: {
          ...prev.messages,
          [activeConversationId]: [...historyBefore, updatedUser, placeholder],
        },
      }));
      await executePipelineForMessage(
        activeConversationId,
        updatedUser.content,
        updatedUser.attachments ?? [],
        newAssistantId,
        historyBefore,
        selectedMode,
        selectedFocus,
        activeSpace,
      );
    },
    [activeConversationId, activeSpace, executePipelineForMessage, isGenerating, selectedFocus, selectedMode],
  );

  const deleteMessage = useCallback(
    (messageId: string) => {
      if (!activeConversationId) return;
      setState((prev) => ({
        ...prev,
        messages: {
          ...prev.messages,
          [activeConversationId]: (prev.messages[activeConversationId] ?? []).filter((m) => m.id !== messageId),
        },
      }));
    },
    [activeConversationId],
  );

  const confirmToolStep = useCallback(
    (messageId: string, stepId: string) => {
      if (!activeConversationId) return;
      const msgs = stateRef.current.messages[activeConversationId] ?? [];
      const msg = msgs.find((m) => m.id === messageId);
      const step = msg?.toolSteps?.find((s) => s.id === stepId);
      if (step) {
        const type = (step.actionType ?? '').toUpperCase();
        const payload = step.actionPayload ?? '';
        if (type === 'COMPOSE_EMAIL') {
          const [to, subject, body] = payload.split('|');
          window.open(
            `mailto:${encodeURIComponent(to ?? '')}?subject=${encodeURIComponent(subject ?? '')}&body=${encodeURIComponent(body ?? '')}`,
            '_blank',
            'noopener',
          );
        } else if (type === 'SHARE_TEXT') {
          if (navigator.share) {
            navigator.share({ text: payload }).catch(() => navigator.clipboard.writeText(payload));
          } else {
            navigator.clipboard.writeText(payload);
            showToast('Matn nusxalandi (ulashish uchun tayyor)', 'success');
          }
        } else if (type === 'OPEN_URL' && payload) {
          window.open(payload, '_blank', 'noopener');
        }
      }
      setState((prev) => ({
        ...prev,
        messages: {
          ...prev.messages,
          [activeConversationId]: (prev.messages[activeConversationId] ?? []).map((m) =>
            m.id === messageId
              ? {
                  ...m,
                  toolSteps: (m.toolSteps ?? []).map((s) =>
                    s.id === stepId ? { ...s, confirmed: true, outputSummary: 'Tasdiqlandi va bajarildi' } : s,
                  ),
                }
              : m,
          ),
        },
      }));
      showToast('Amal tasdiqlandi', 'success');
    },
    [activeConversationId, showToast],
  );

  const declineToolStep = useCallback(
    (messageId: string, stepId: string) => {
      if (!activeConversationId) return;
      setState((prev) => ({
        ...prev,
        messages: {
          ...prev.messages,
          [activeConversationId]: (prev.messages[activeConversationId] ?? []).map((m) =>
            m.id === messageId
              ? {
                  ...m,
                  toolSteps: (m.toolSteps ?? []).map((s) =>
                    s.id === stepId ? { ...s, cancelled: true, outputSummary: 'Bekor qilindi' } : s,
                  ),
                }
              : m,
          ),
        },
      }));
      showToast('Amal bekor qilindi', 'info');
    },
    [activeConversationId, showToast],
  );

  const stopSpeaking = useCallback(() => {
    if (audioRef.current) {
      audioRef.current.pause();
      audioRef.current = null;
    }
    if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
      window.speechSynthesis.cancel();
    }
    setSpeakingMessageId(null);
    setOrbState((prev) => (prev === 'SPEAKING' ? 'IDLE' : prev));
  }, []);

  const speakText = useCallback(
    async (text: string, messageId?: string) => {
      stopSpeaking();
      const clean = text.replace(/[#*`_\[\]()]/g, ' ').replace(/\s+/g, ' ').trim();
      if (!clean) return;
      if (messageId) setSpeakingMessageId(messageId);
      setOrbState('SPEAKING');

      const cur = stateRef.current;
      if (cur.voiceConfig.provider === 'ELEVENLABS' || cur.voiceConfig.provider === 'OPENAI_COMPAT') {
        try {
          const audio = await speakWithCloudTts(clean, cur.voiceConfig, cur.aiConfig.apiKey);
          if (audio) {
            audioRef.current = audio;
            audio.onended = () => {
              setSpeakingMessageId(null);
              setOrbState('IDLE');
            };
            await audio.play();
            return;
          }
        } catch {
          // fallback to browser speechSynthesis
        }
      }

      if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
        const utter = new SpeechSynthesisUtterance(clean.slice(0, 2800));
        const lang = resolveLanguage(cur.settings.language);
        utter.lang = lang === 'RU' ? 'ru-RU' : lang === 'EN' ? 'en-US' : 'uz-UZ';
        utter.onend = () => {
          setSpeakingMessageId(null);
          setOrbState('IDLE');
        };
        utter.onerror = () => {
          setSpeakingMessageId(null);
          setOrbState('IDLE');
        };
        window.speechSynthesis.speak(utter);
      } else {
        setSpeakingMessageId(null);
        setOrbState('IDLE');
      }
    },
    [stopSpeaking],
  );

  const readAttachmentFile = useCallback(async (file: File): Promise<Attachment> => {
    const isImage = file.type.startsWith('image/');
    if (isImage) {
      const dataUrl = await new Promise<string>((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(String(reader.result ?? ''));
        reader.onerror = reject;
        reader.readAsDataURL(file);
      });
      const base64Data = dataUrl.includes(',') ? dataUrl.split(',')[1] : dataUrl;
      return {
        id: uid('att'),
        name: file.name,
        mimeType: file.type || 'image/png',
        kind: 'IMAGE',
        base64Data,
        sizeBytes: file.size,
      };
    }
    const textContent = await file.text().catch(() => '');
    return {
      id: uid('att'),
      name: file.name,
      mimeType: file.type || 'text/plain',
      kind: 'DOCUMENT',
      textContent: textContent.slice(0, 60000),
      sizeBytes: file.size,
    };
  }, []);

  const value: AppContextValue = {
    state,
    strings,
    route,
    setRoute,
    activeConversationId,
    activeConversation,
    activeMessages,
    activeSpace,
    setActiveSpaceId,
    selectedMode,
    setSelectedMode,
    selectedFocus,
    setSelectedFocus,
    isGenerating,
    progress,
    orbState,
    setOrbState,
    speakingMessageId,
    toasts,
    showToast,
    openConversation,
    startNewChat,
    sendPrompt,
    stopGeneration,
    regenerateAssistantMessage,
    editAndResendUserMessage,
    deleteMessage,
    confirmToolStep,
    declineToolStep,
    togglePinConversation: (id) =>
      setState((prev) => ({
        ...prev,
        conversations: prev.conversations.map((c) => (c.id === id ? { ...c, pinned: !c.pinned } : c)),
      })),
    renameConversation: (id, title) =>
      setState((prev) => ({
        ...prev,
        conversations: prev.conversations.map((c) => (c.id === id ? { ...c, title } : c)),
      })),
    deleteConversation: (id) => {
      setState((prev) => {
        const nextMsgs = { ...prev.messages };
        delete nextMsgs[id];
        return {
          ...prev,
          conversations: prev.conversations.filter((c) => c.id !== id),
          messages: nextMsgs,
        };
      });
      if (activeConversationId === id) {
        setActiveConversationId(null);
        setRoute('LIBRARY');
      }
    },
    createSpace: (data) => {
      const sp: Space = {
        id: uid('space'),
        name: data.name,
        description: data.description,
        instructions: data.instructions,
        defaultFocus: data.defaultFocus,
        iconName: data.iconName,
        isBuiltin: false,
        createdAt: Date.now(),
      };
      setState((prev) => ({ ...prev, spaces: [...prev.spaces, sp] }));
    },
    deleteSpace: (id) =>
      setState((prev) => ({
        ...prev,
        spaces: prev.spaces.filter((s) => s.id !== id || s.isBuiltin),
      })),
    addMemoryFact: (content) => {
      const clean = content.trim();
      if (!clean) return;
      setState((prev) => ({
        ...prev,
        memoryFacts: [{ id: uid('mem'), content: clean, createdAt: Date.now() }, ...prev.memoryFacts],
      }));
    },
    deleteMemoryFact: (id) =>
      setState((prev) => ({
        ...prev,
        memoryFacts: prev.memoryFacts.filter((m) => m.id !== id),
      })),
    updateAiConfig: (patch) =>
      setState((prev) => ({ ...prev, aiConfig: { ...prev.aiConfig, ...patch } })),
    updateSettings: (patch) =>
      setState((prev) => ({ ...prev, settings: { ...prev.settings, ...patch } })),
    updateSearchConfig: (patch) =>
      setState((prev) => ({ ...prev, searchConfig: { ...prev.searchConfig, ...patch } })),
    updateVoiceConfig: (patch) =>
      setState((prev) => ({ ...prev, voiceConfig: { ...prev.voiceConfig, ...patch } })),
    updateSttConfig: (patch) =>
      setState((prev) => ({ ...prev, sttConfig: { ...prev.sttConfig, ...patch } })),
    updateImageGenConfig: (patch) =>
      setState((prev) => ({ ...prev, imageGenConfig: { ...prev.imageGenConfig, ...patch } })),
    updateGitHubConfig: (patch) =>
      setState((prev) => ({ ...prev, githubConfig: { ...prev.githubConfig, ...patch } })),
    saveCapabilities: (caps) =>
      setState((prev) => ({
        ...prev,
        capabilitiesCache: { ...prev.capabilitiesCache, [caps.baseUrl]: caps },
      })),
    addModelProfile: (profile) =>
      setState((prev) => ({
        ...prev,
        modelProfiles: [...prev.modelProfiles, { ...profile, id: uid('prof') }],
      })),
    toggleModelProfile: (id) =>
      setState((prev) => ({
        ...prev,
        modelProfiles: prev.modelProfiles.map((p) => (p.id === id ? { ...p, enabled: !p.enabled } : p)),
      })),
    deleteModelProfile: (id) =>
      setState((prev) => ({
        ...prev,
        modelProfiles: prev.modelProfiles.filter((p) => p.id !== id),
      })),
    toggleConnectedApp: (id) =>
      setState((prev) => ({
        ...prev,
        connectedApps: prev.connectedApps.map((a) => (a.id === id ? { ...a, isConnected: !a.isConnected } : a)),
      })),
    addBlockedPackage: (pkg) => {
      const clean = pkg.trim();
      if (!clean) return;
      setState((prev) => ({
        ...prev,
        settings: {
          ...prev.settings,
          blockedPackages: prev.settings.blockedPackages.includes(clean)
            ? prev.settings.blockedPackages
            : [...prev.settings.blockedPackages, clean],
        },
      }));
    },
    removeBlockedPackage: (pkg) =>
      setState((prev) => ({
        ...prev,
        settings: {
          ...prev.settings,
          blockedPackages: prev.settings.blockedPackages.filter((p) => p !== pkg),
        },
      })),
    resetTokenUsage: () =>
      setState((prev) => ({
        ...prev,
        tokenUsage: { promptTokens: 0, completionTokens: 0, totalTokens: 0, requestCount: 0, lastUpdated: Date.now() },
      })),
    updateUserProfile: (patch) =>
      setState((prev) => ({
        ...prev,
        activeUser: prev.activeUser ? { ...prev.activeUser, ...patch } : null,
      })),
    signInLocal: async (email, password) => {
      const hash = await hashPassword(password);
      const hit = stateRef.current.authAccounts.find(
        (a) => a.user.email.toLowerCase() === email.trim().toLowerCase() && a.passwordHash === hash,
      );
      if (!hit) return false;
      setState((prev) => ({ ...prev, activeUser: hit.user, authGateEnabled: false }));
      setRoute('HOME');
      return true;
    },
    registerLocal: async (name, email, password) => {
      const cleanEmail = email.trim().toLowerCase();
      if (stateRef.current.authAccounts.some((a) => a.user.email.toLowerCase() === cleanEmail)) {
        return false;
      }
      const hash = await hashPassword(password);
      const user: UserAccount = {
        id: uid('usr'),
        displayName: name.trim(),
        email: cleanEmail,
        phone: '',
        roleOrBio: 'UzAssistent AI Foydalanuvchi',
        createdAt: Date.now(),
      };
      setState((prev) => ({
        ...prev,
        authAccounts: [...prev.authAccounts, { user, passwordHash: hash }],
        activeUser: user,
        authGateEnabled: false,
      }));
      setRoute('HOME');
      return true;
    },
    signOutLocal: () => {
      setState((prev) => ({ ...prev, activeUser: null, authGateEnabled: true }));
      setRoute('AUTH');
    },
    speakText,
    stopSpeaking,
    cancelRoutineById: (id) =>
      setState((prev) => ({
        ...prev,
        routines: prev.routines.filter((r) => r.id !== id),
      })),
    readAttachmentFile,
  };

  return <AppContext.Provider value={value}>{children}</AppContext.Provider>;
};

export function useApp() {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error('useApp must be used inside AppProvider');
  return ctx;
}
