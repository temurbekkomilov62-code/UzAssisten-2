import React, { useEffect, useRef, useState } from 'react';
import {
  ArrowLeft,
  ArrowUp,
  AudioLines,
  Check,
  Copy,
  Cpu,
  Database,
  Download,
  Edit3,
  ExternalLink,
  FileDiff,
  FileDown,
  FileText,
  Globe,
  Image as ImageIcon,
  Layers,
  Mic,
  MicOff,
  MoreVertical,
  Paperclip,
  RefreshCw,
  SlidersHorizontal,
  Sparkles,
  Square,
  Trash2,
  Users,
  Volume2,
  VolumeX,
  Wrench,
  X,
} from 'lucide-react';
import {
  DangerousActionSheetCard,
  formatCompactTokens,
} from '../components/BrandWidgets';
import { DiffViewerCard } from '../components/DiffViewerCard';
import { MarkdownRenderer } from '../components/MarkdownRenderer';
import { TaskProgressCard } from '../components/TaskProgressCard';
import { useApp } from '../context/AppContext';
import { ApiConfigPolicy } from '../domain/apiConfigPolicy';
import { PipelineStepStatus, runAskPipeline, runFreeModePipeline } from '../domain/askPipeline';
import { DangerousActionPolicy } from '../domain/dangerousActionPolicy';
import type { FileDiffPayload } from '../domain/diffUtils';
import { buildDocumentRagContext } from '../domain/documentRag';
import { runMultiAgentTeamPipeline } from '../domain/multiAgentTeam';
import {
  buildConnectorsSummary,
  runCustomWebhookConnector,
  sendSlackMessage,
  sendTelegramMessage,
} from '../services/connectorsService';
import { DeviceWorkspaceService } from '../services/deviceWorkspace';
import {
  appendGoogleDoc,
  appendGoogleSheetRow,
  createCalendarEvent,
  createDriveFile,
  createGoogleDoc,
  createGoogleTask,
  deleteCalendarEvent,
  deleteDriveFile,
  renameDriveFile,
  replyGmailMessage,
  sendGmailMessage,
  updateCalendarEvent,
  updateGoogleSheet,
} from '../services/googleWorkspace';
import {
  addInstagramComment,
  createTodoistTask,
  createTrelloCard,
  sendInstagramDm,
  sendWhatsappMessage,
  uploadDropbox,
  uploadOneDrive,
} from '../services/extraConnectorsService';
import { executeWebAppAction } from '../services/phoneAppsCatalog';
import {
  createStreamingSpeechQueue,
  isSpeechRecognitionSupported,
  speakText,
  SpeechRecognizerHandle,
  startSpeechRecognition,
  stopSpeaking,
  type StreamingSpeechQueue,
} from '../services/speechService';
import { nextId, StorageService } from '../services/storage';
import type {
  Attachment,
  ChatErrorCode,
  ChatMessage,
  Focus,
  PendingDangerousAction,
  SearchMode,
  ToolStep,
} from '../types/models';

export const ChatScreen: React.FC = () => {
  const {
    t,
    lang,
    chatParams,
    goBack,
    navigate,
    settings,
    updateSettings,
    aiConfig,
    tokenUsage,
    memoryFacts,
    accountProfile,
    extraModels,
    discoveredModels,
    spaces,
  } = useApp();

  const [conversationId, setConversationId] = useState<number | null>(null);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState('');
  const [attachments, setAttachments] = useState<Attachment[]>([]);
  const [mode, setMode] = useState<SearchMode>(chatParams.mode || 'QUICK');
  const [focus, setFocus] = useState<Focus>(chatParams.focus || 'ALL');
  const [isStreaming, setIsStreaming] = useState(false);
  const [statusStep, setStatusStep] = useState<PipelineStepStatus | null>(null);
  const [chatError, setChatError] = useState<{ code: ChatErrorCode; detail: string } | null>(null);
  const [pendingDanger, setPendingDanger] = useState<PendingDangerousAction | null>(null);
  const [speakingMsgId, setSpeakingMsgId] = useState<number | null>(null);
  const [copiedMsgId, setCopiedMsgId] = useState<number | null>(null);
  const [editingMsg, setEditingMsg] = useState<ChatMessage | null>(null);
  const [editDraft, setEditDraft] = useState('');
  const [showModeSheet, setShowModeSheet] = useState(false);
  const [showTokenSheet, setShowTokenSheet] = useState(false);
  const [showModelSheet, setShowModelSheet] = useState(false);
  const [showMoreMenu, setShowMoreMenu] = useState(false);
  const [canvasData, setCanvasData] = useState<{ title: string; code: string; lang: string } | null>(null);
  const [canvasDiffMode, setCanvasDiffMode] = useState(false);
  const [canvasCompareText, setCanvasCompareText] = useState('');
  const [canvasWorkspaceFiles, setCanvasWorkspaceFiles] = useState<string[]>([]);
  const [canvasSelectedFile, setCanvasSelectedFile] = useState('');
  const [isListening, setIsListening] = useState(false);
  const [voiceInterim, setVoiceInterim] = useState('');
  const [autoSendVoice, setAutoSendVoice] = useState(true);
  const [isAutoSpeaking, setIsAutoSpeaking] = useState(false);
  const [actionNotice, setActionNotice] = useState<string | null>(null);

  const abortRef = useRef<AbortController | null>(null);
  const listEndRef = useRef<HTMLDivElement | null>(null);
  const recognizerRef = useRef<SpeechRecognizerHandle | null>(null);
  const speechQueueRef = useRef<StreamingSpeechQueue | null>(null);
  const autoSendVoiceRef = useRef(true);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const devicePickInputRef = useRef<HTMLInputElement | null>(null);
  const autoSentNonceRef = useRef<number | undefined>(undefined);
  const pendingRetryPromptRef = useRef<string>('');

  useEffect(() => {
    autoSendVoiceRef.current = autoSendVoice;
  }, [autoSendVoice]);

  const activeSpace = chatParams.spaceId ? spaces.find((s) => s.id === chatParams.spaceId) : undefined;
  const activeConv = conversationId ? StorageService.getConversation(conversationId) : undefined;

  // Initialize from chatParams whenever nonce changes
  useEffect(() => {
    setMode(chatParams.mode || 'QUICK');
    setFocus(chatParams.focus || activeSpace?.defaultFocus || 'ALL');

    if (chatParams.id && chatParams.id > 0) {
      setConversationId(chatParams.id);
      setMessages(StorageService.getMessages(chatParams.id));
    } else {
      setConversationId(null);
      setMessages([]);
    }

    if (chatParams.query && autoSentNonceRef.current !== chatParams.nonce) {
      autoSentNonceRef.current = chatParams.nonce;
      let pendingAtt: Attachment[] = [];
      try {
        const raw = sessionStorage.getItem('uz_pending_attachments');
        if (raw) {
          pendingAtt = JSON.parse(raw);
          sessionStorage.removeItem('uz_pending_attachments');
        }
      } catch {
        // ignore
      }
      sendPrompt(chatParams.query, pendingAtt, chatParams.id && chatParams.id > 0 ? chatParams.id : null);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [chatParams.nonce]);

  useEffect(() => {
    listEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages.length, isStreaming]);

  useEffect(() => {
    return () => {
      abortRef.current?.abort();
      speechQueueRef.current?.stop();
      stopSpeaking();
    };
  }, []);

  const persistMessages = (convId: number, nextMsgs: ChatMessage[]) => {
    setMessages(nextMsgs);
    StorageService.saveMessages(convId, nextMsgs);
  };

  const sendPrompt = async (
    rawText: string,
    extraAttachments: Attachment[] = attachments,
    explicitConvId: number | null = conversationId,
    baseMessagesOverride?: ChatMessage[],
  ) => {
    const cleanText = rawText.trim();
    if (!cleanText && extraAttachments.length === 0) return;

    const isFreeMode = !ApiConfigPolicy.isConfigUsable(aiConfig);
    if (tokenUsage.tokenBudget > 0 && tokenUsage.totalTokens >= tokenUsage.tokenBudget) {
      setChatError({ code: 'BUDGET_EXCEEDED', detail: t('token_budget_exceeded') });
      return;
    }

    setChatError(null);
    setPendingDanger(null);
    abortRef.current?.abort();
    speechQueueRef.current?.stop();
    speechQueueRef.current = null;
    const controller = new AbortController();
    abortRef.current = controller;

    const speechLang = lang === 'RU' ? 'ru-RU' : lang === 'EN' ? 'en-US' : 'uz-UZ';
    if (settings.autoSpeakReplies) {
      speechQueueRef.current = createStreamingSpeechQueue(speechLang, setIsAutoSpeaking);
    }

    let cid = explicitConvId;
    if (!cid) {
      const conv = StorageService.createConversation(
        cleanText.slice(0, 48) || t('new_chat'),
        activeSpace?.id ?? null,
      );
      cid = conv.id;
      setConversationId(cid);
    }

    const existingMsgs = baseMessagesOverride ?? (explicitConvId ? StorageService.getMessages(cid) : messages);

    const userMsg: ChatMessage = {
      id: nextId(),
      conversationId: cid,
      role: 'USER',
      content: cleanText,
      createdAt: Date.now(),
      sources: [],
      related: [],
      attachments: extraAttachments,
      toolSteps: [],
    };

    const assistantMsgId = nextId();
    const assistantMsg: ChatMessage = {
      id: assistantMsgId,
      conversationId: cid,
      role: 'ASSISTANT',
      content: '',
      createdAt: Date.now() + 1,
      sources: [],
      related: [],
      attachments: [],
      toolSteps: [],
    };

    const nextList = [...existingMsgs, userMsg, assistantMsg];
    persistMessages(cid, nextList);
    setInput('');
    setAttachments([]);
    setIsStreaming(true);

    const ragContext = buildDocumentRagContext(extraAttachments, cleanText);
    const liveFilesSummary = await DeviceWorkspaceService.buildLiveFilesSummary();
    const ctx = {
      date: new Date().toISOString().slice(0, 10),
      location: Intl.DateTimeFormat().resolvedOptions().timeZone || 'Tashkent',
      language: lang,
      focus,
      memory: memoryFacts.map((m) => `- ${m.content}`).join('\n'),
      spaceInstructions: activeSpace?.systemInstructions || '',
      workspaceCapabilities: StorageService.buildWorkspaceBriefing(
        lang,
        liveFilesSummary,
        buildConnectorsSummary(),
      ),
      fileContext: ragContext,
      accountSummary: accountProfile.displayName
        ? `${accountProfile.displayName} (${accountProfile.roleOrBio})`
        : '',
      connectedAppsSummary: settings.connectedApps.join(', '),
      screenAgentSummary: 'Web workspace mode',
    };

    let runningList = nextList;
    const patchAssistant = (updater: (m: ChatMessage) => ChatMessage) => {
      runningList = runningList.map((m) => (m.id === assistantMsgId ? updater(m) : m));
      setMessages(runningList);
    };

    const AUTO_DOWNLOAD_TOOLS = new Set([
      'create_file',
      'generate_image',
      'edit_device_image',
    ]);

    try {
      const commonCallbacks = {
        onStatus: (step: PipelineStepStatus) => setStatusStep(step),
        onToolStep: (step: ToolStep) => {
          patchAssistant((m) => ({ ...m, toolSteps: [...m.toolSteps, step] }));
          if (step.isDangerous) {
            setPendingDanger({
              step,
              question: DangerousActionPolicy.confirmQuestion(step),
              title: step.inputSummary,
              detail: step.outputSummary,
              targetName: step.toolName,
            });
          } else if (!step.isBlocked && step.actionPayload) {
            if (
              AUTO_DOWNLOAD_TOOLS.has(step.toolName) &&
              (step.actionType === 'OPEN_FILE' || step.actionType === 'GENERATED_IMAGE')
            ) {
              handleRunToolAction(step);
            } else if (
              settings.autoRunAppActions &&
              (step.actionType === 'OPEN_APP' ||
                step.actionType === 'APP_ACTION' ||
                step.actionType === 'OPEN_URL')
            ) {
              handleRunToolAction(step);
            }
          }
        },
        onSources: (sources: ChatMessage['sources']) => patchAssistant((m) => ({ ...m, sources })),
        onToken: (chunk: string) => {
          patchAssistant((m) => ({ ...m, content: m.content + chunk }));
          speechQueueRef.current?.pushChunk(chunk);
        },
        onRelated: (related: string[]) => patchAssistant((m) => ({ ...m, related })),
      };

      const result = isFreeMode
        ? await runFreeModePipeline({
            history: existingMsgs,
            question: cleanText,
            mode,
            ctx,
            attachments: extraAttachments,
            signal: controller.signal,
            callbacks: commonCallbacks,
          })
        : settings.multiAgentEnabled
        ? await runMultiAgentTeamPipeline({
            history: existingMsgs,
            question: cleanText,
            mode,
            ctx,
            attachments: extraAttachments,
            useTools: settings.agentToolsEnabled,
            useWebSearch: settings.webSearchFallbackEnabled,
            signal: controller.signal,
            callbacks: {
              ...commonCallbacks,
              onTaskSteps: (taskSteps) => patchAssistant((m) => ({ ...m, taskSteps })),
            },
          })
        : await runAskPipeline({
            history: existingMsgs,
            question: cleanText,
            mode,
            ctx,
            attachments: extraAttachments,
            useTools: settings.agentToolsEnabled,
            useWebSearch: settings.webSearchFallbackEnabled,
            signal: controller.signal,
            callbacks: commonCallbacks,
          });

      speechQueueRef.current?.flush();
      StorageService.saveMessages(cid, runningList);
      void result;
    } catch (err) {
      if ((err as Error).name !== 'AbortError') {
        const msg = (err as Error).message || t('err_unknown');
        const lower = msg.toLowerCase();
        const code: ChatErrorCode =
          lower.includes('bepul rejim') ||
          lower.includes('limit') ||
          lower.includes('429') ||
          lower.includes('402')
            ? 'RATE_LIMIT'
            : lower.includes('kalit') || lower.includes('401') || lower.includes('403')
              ? 'AUTH'
              : lower.includes('internet') || lower.includes('fetch')
                ? 'NETWORK'
                : 'UNKNOWN';
        setChatError({ code, detail: msg });
        if (!runningList.find((m) => m.id === assistantMsgId)?.content) {
          runningList = runningList.filter((m) => m.id !== assistantMsgId);
          StorageService.saveMessages(cid, runningList);
          setMessages(runningList);
        }
      }
    } finally {
      setIsStreaming(false);
      setStatusStep(null);
    }
  };

  const handleStop = () => {
    abortRef.current?.abort();
    speechQueueRef.current?.stop();
    setIsStreaming(false);
    setStatusStep(null);
  };

  const handleRunToolAction = (step: ToolStep) => {
    if (!step.actionPayload) return;
    if (step.actionType === 'OPEN_FILE') {
      const [filename, dataUrl] = step.actionPayload.split('|');
      const a = document.createElement('a');
      a.href = dataUrl;
      a.download = filename || 'file';
      a.click();
      return;
    }
    if (step.actionType === 'GENERATED_IMAGE') {
      const [src] = step.actionPayload.split('|');
      const a = document.createElement('a');
      a.href = src;
      a.download = `uzassistent_${Date.now()}.png`;
      a.click();
      return;
    }
    if (step.actionType === 'OPEN_URL') {
      const a = document.createElement('a');
      a.href = step.actionPayload;
      a.target = '_blank';
      a.rel = 'noopener noreferrer';
      a.click();
      return;
    }
    if (step.actionType === 'PICK_DEVICE_FILES') {
      const prevUser = [...messages].reverse().find((m) => m.role === 'USER');
      pendingRetryPromptRef.current = prevUser?.content || '';
      if (DeviceWorkspaceService.isFolderPickerSupported()) {
        void DeviceWorkspaceService.connectDeviceFolder().then((res) => {
          if (res.ok && pendingRetryPromptRef.current) {
            const retry = pendingRetryPromptRef.current;
            pendingRetryPromptRef.current = '';
            void sendPrompt(retry);
          } else if (!res.ok) {
            devicePickInputRef.current?.click();
          }
        });
      } else {
        devicePickInputRef.current?.click();
      }
      return;
    }
    if (
      step.actionType === 'GMAIL_SEND' ||
      step.actionType === 'CALENDAR_CREATE' ||
      step.actionType === 'DRIVE_CREATE' ||
      step.actionType === 'DOCS_CREATE' ||
      step.actionType === 'SHEETS_APPEND' ||
      step.actionType === 'SLACK_SEND' ||
      step.actionType === 'TELEGRAM_SEND' ||
      step.actionType === 'WEBHOOK_CALL' ||
      step.actionType === 'GMAIL_REPLY' ||
      step.actionType === 'CALENDAR_UPDATE' ||
      step.actionType === 'CALENDAR_DELETE' ||
      step.actionType === 'DRIVE_DELETE' ||
      step.actionType === 'DRIVE_RENAME' ||
      step.actionType === 'DOCS_APPEND' ||
      step.actionType === 'SHEETS_UPDATE' ||
      step.actionType === 'TASKS_CREATE' ||
      step.actionType === 'INSTAGRAM_COMMENT' ||
      step.actionType === 'INSTAGRAM_DM' ||
      step.actionType === 'TODOIST_CREATE' ||
      step.actionType === 'TRELLO_CARD_CREATE' ||
      step.actionType === 'DROPBOX_UPLOAD' ||
      step.actionType === 'ONEDRIVE_UPLOAD' ||
      step.actionType === 'WHATSAPP_SEND'
    ) {
      void (async () => {
        try {
          const data = JSON.parse(step.actionPayload || '{}') as Record<string, unknown>;
          if (step.actionType === 'GMAIL_SEND') {
            await sendGmailMessage(String(data['to'] || ''), String(data['subject'] || ''), String(data['body'] || ''));
            setActionNotice(`Gmail xati yuborildi: ${String(data['to'] || '')}`);
          } else if (step.actionType === 'CALENDAR_CREATE') {
            const ev = await createCalendarEvent({
              summary: String(data['summary'] || ''),
              startIso: String(data['startIso'] || ''),
              endIso: String(data['endIso'] || '') || undefined,
              description: String(data['description'] || ''),
            });
            setActionNotice(`Calendar tadbiri yaratildi: ${ev.summary}`);
          } else if (step.actionType === 'DRIVE_CREATE') {
            const f = await createDriveFile(String(data['name'] || 'hujjat.txt'), String(data['content'] || ''), String(data['mimeType'] || 'text/plain'));
            setActionNotice(`Google Drive’ga saqlandi: ${f.name}`);
          } else if (step.actionType === 'DOCS_CREATE') {
            const d = await createGoogleDoc(String(data['title'] || 'Hujjat'), String(data['content'] || ''));
            setActionNotice(`Google Docs yaratildi: ${d.title}`);
          } else if (step.actionType === 'SHEETS_APPEND') {
            await appendGoogleSheetRow(
              String(data['spreadsheetId'] || ''),
              Array.isArray(data['values']) ? (data['values'] as string[]) : [],
              String(data['range'] || ''),
            );
            setActionNotice('Google Sheets jadvaliga yangi qator qo‘shildi.');
          } else if (step.actionType === 'SLACK_SEND') {
            await sendSlackMessage(String(data['channel'] || ''), String(data['text'] || ''));
            setActionNotice('Slack kanaliga xabar yuborildi.');
          } else if (step.actionType === 'TELEGRAM_SEND') {
            await sendTelegramMessage(String(data['chatId'] || ''), String(data['text'] || ''));
            setActionNotice(`Telegram xabari yuborildi (${String(data['chatId'] || '')}).`);
          } else if (step.actionType === 'WEBHOOK_CALL') {
            const res = await runCustomWebhookConnector(String(data['name'] || ''), data['payload']);
            setActionNotice(`${res.name} bajarildi (HTTP ${res.status}).`);
          } else if (step.actionType === 'GMAIL_REPLY') {
            await replyGmailMessage(String(data['messageId'] || ''), String(data['body'] || ''));
            setActionNotice('Gmail javobi yuborildi.');
          } else if (step.actionType === 'CALENDAR_UPDATE') {
            const ev = await updateCalendarEvent(String(data['eventId'] || ''), {
              summary: String(data['summary'] || ''),
              startIso: String(data['startIso'] || ''),
              endIso: String(data['endIso'] || ''),
              description: String(data['description'] || ''),
            });
            setActionNotice(`Calendar tadbiri yangilandi: ${ev.summary || ev.id}`);
          } else if (step.actionType === 'CALENDAR_DELETE') {
            await deleteCalendarEvent(String(data['eventId'] || ''));
            setActionNotice('Calendar tadbiri o‘chirildi.');
          } else if (step.actionType === 'DRIVE_DELETE') {
            await deleteDriveFile(String(data['fileId'] || ''));
            setActionNotice('Google Drive fayli o‘chirildi.');
          } else if (step.actionType === 'DRIVE_RENAME') {
            const renamed = await renameDriveFile(String(data['fileId'] || ''), String(data['name'] || ''));
            setActionNotice(`Drive fayli qayta nomlandi: ${renamed.name}`);
          } else if (step.actionType === 'DOCS_APPEND') {
            await appendGoogleDoc(String(data['documentId'] || ''), String(data['text'] || ''));
            setActionNotice('Google Docs hujjatiga matn qo‘shildi.');
          } else if (step.actionType === 'SHEETS_UPDATE') {
            await updateGoogleSheet(
              String(data['spreadsheetId'] || ''),
              String(data['range'] || ''),
              Array.isArray(data['values']) ? (data['values'] as string[]) : [],
            );
            setActionNotice('Google Sheets yangilandi.');
          } else if (step.actionType === 'TASKS_CREATE') {
            const task = await createGoogleTask({
              title: String(data['title'] || ''),
              notes: String(data['notes'] || ''),
              due: String(data['due'] || ''),
            });
            setActionNotice(`Google Tasks vazifasi qo‘shildi: ${task.title}`);
          } else if (step.actionType === 'INSTAGRAM_COMMENT') {
            await addInstagramComment(String(data['mediaId'] || ''), String(data['text'] || ''));
            setActionNotice('Instagram postiga izoh yozildi.');
          } else if (step.actionType === 'INSTAGRAM_DM') {
            await sendInstagramDm(String(data['recipient'] || ''), String(data['text'] || ''));
            setActionNotice('Instagram Direct xabari yuborildi.');
          } else if (step.actionType === 'TODOIST_CREATE') {
            const task = await createTodoistTask({
              content: String(data['content'] || ''),
              due: String(data['due'] || ''),
              projectId: String(data['projectId'] || ''),
            });
            setActionNotice(`Todoist vazifasi qo‘shildi${task.id ? ` (${task.id})` : ''}.`);
          } else if (step.actionType === 'TRELLO_CARD_CREATE') {
            await createTrelloCard({
              listId: String(data['listId'] || ''),
              name: String(data['name'] || ''),
              desc: String(data['desc'] || ''),
            });
            setActionNotice('Trello kartasi yaratildi.');
          } else if (step.actionType === 'DROPBOX_UPLOAD') {
            await uploadDropbox(String(data['name'] || ''), String(data['content'] || ''));
            setActionNotice(`Dropbox’ga yuklandi: ${String(data['name'] || '')}`);
          } else if (step.actionType === 'ONEDRIVE_UPLOAD') {
            await uploadOneDrive(String(data['name'] || ''), String(data['content'] || ''));
            setActionNotice(`OneDrive’ga yuklandi: ${String(data['name'] || '')}`);
          } else if (step.actionType === 'WHATSAPP_SEND') {
            await sendWhatsappMessage(String(data['to'] || ''), String(data['text'] || ''));
            setActionNotice('WhatsApp xabari yuborildi.');
          }
          window.setTimeout(() => setActionNotice(null), 4000);
        } catch (err) {
          setChatError({
            code: 'UNKNOWN',
            detail: err instanceof Error ? err.message : 'Amal bajarilmadi',
          });
        }
      })();
      return;
    }
    if (step.actionType === 'APP_ACTION' || step.actionType === 'OPEN_APP' || step.actionType === 'COMPOSE_EMAIL') {
      try {
        const payload = JSON.parse(step.actionPayload);
        executeWebAppAction(payload, settings.blockedApps);
      } catch {
        // ignore
      }
    }
  };

  const handleApplyDiffStep = async (msgId: number, stepId: string, diff: FileDiffPayload) => {
    try {
      const res = await DeviceWorkspaceService.editTextFile({
        filename: diff.filename,
        mode: diff.mode,
        content: diff.content,
        find: diff.find,
        replaceWith: diff.replaceWith,
      });
      if (!res.ok) {
        setChatError({ code: 'UNKNOWN', detail: res.summary });
        return;
      }
      const nextPayload: FileDiffPayload = { ...diff, status: 'applied', summary: res.summary };
      const updated = messages.map((m) =>
        m.id !== msgId
          ? m
          : {
              ...m,
              toolSteps: m.toolSteps.map((s) =>
                s.id !== stepId
                  ? s
                  : {
                      ...s,
                      outputSummary: 'Qo‘llandi',
                      actionPayload: JSON.stringify(nextPayload),
                    },
              ),
            },
      );
      if (conversationId) persistMessages(conversationId, updated);
      else setMessages(updated);
      setActionNotice(res.summary);
      window.setTimeout(() => setActionNotice(null), 4000);
    } catch (err) {
      setChatError({
        code: 'UNKNOWN',
        detail: err instanceof Error ? err.message : 'Faylni saqlashda xato.',
      });
    }
  };

  const handleRejectDiffStep = (msgId: number, stepId: string, diff: FileDiffPayload) => {
    const nextPayload: FileDiffPayload = {
      ...diff,
      status: 'rejected',
      summary: 'O‘zgarishlar bekor qilindi — fayl o‘zgartirilmadi.',
    };
    const updated = messages.map((m) =>
      m.id !== msgId
        ? m
        : {
            ...m,
            toolSteps: m.toolSteps.map((s) =>
              s.id !== stepId
                ? s
                : {
                    ...s,
                    outputSummary: 'Bekor qilindi',
                    actionPayload: JSON.stringify(nextPayload),
                  },
            ),
          },
    );
    if (conversationId) persistMessages(conversationId, updated);
    else setMessages(updated);
    setActionNotice(`"${diff.filename}" tahriri bekor qilindi.`);
    window.setTimeout(() => setActionNotice(null), 3500);
  };

  const handleExportMarkdown = () => {
    const title = activeConv?.title || 'UzAssistent Chat';
    const md = [
      `# ${title}`,
      '',
      ...messages.map((m) => `### ${m.role}\n\n${m.content}\n`),
    ].join('\n');
    const blob = new Blob([md], { type: 'text/markdown;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${title.replace(/[^\w-]+/g, '_')}.md`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleToggleMic = () => {
    if (isListening) {
      recognizerRef.current?.stop();
      setIsListening(false);
      setVoiceInterim('');
      return;
    }
    if (!isSpeechRecognitionSupported()) {
      setActionNotice('Brauzer ovoz yozishni qo‘llamaydi — o‘ng tarafdagi Ovozli qo‘ng‘iroq tugmasini bosing.');
      window.setTimeout(() => setActionNotice(null), 4000);
      return;
    }
    speechQueueRef.current?.stop();
    stopSpeaking();
    setIsListening(true);
    setVoiceInterim('');
    const speechLang = lang === 'RU' ? 'ru-RU' : lang === 'EN' ? 'en-US' : 'uz-UZ';
    recognizerRef.current = startSpeechRecognition({
      lang: speechLang,
      onInterim: (txt) => setVoiceInterim(txt),
      onFinal: (txt) => {
        setVoiceInterim('');
        const clean = txt.trim();
        if (!clean) return;
        if (autoSendVoiceRef.current && !input.trim()) {
          void sendPrompt(clean);
        } else {
          setInput((prev) => (prev ? `${prev} ${clean}` : clean).trim());
        }
      },
      onError: () => {
        setIsListening(false);
        setVoiceInterim('');
      },
      onEnd: () => {
        setIsListening(false);
        setVoiceInterim('');
      },
    });
  };

  const handlePickFiles = async (files: FileList | null) => {
    if (!files) return;
    await DeviceWorkspaceService.importFileList(files);
    const loaded: Attachment[] = [];
    for (const file of Array.from(files).slice(0, 4)) {
      if (file.type.startsWith('image/')) {
        const dataUrl = await new Promise<string>((res) => {
          const r = new FileReader();
          r.onloadend = () => res(String(r.result || ''));
          r.readAsDataURL(file);
        });
        loaded.push({
          id: crypto.randomUUID(),
          name: file.name,
          mimeType: file.type,
          uri: dataUrl,
          sizeBytes: file.size,
          base64Data: dataUrl.split(',')[1],
        });
      } else {
        const text = await file.text().catch(() => '');
        loaded.push({
          id: crypto.randomUUID(),
          name: file.name,
          mimeType: file.type || 'text/plain',
          uri: '',
          sizeBytes: file.size,
          textContent: text.slice(0, 50_000),
        });
      }
    }
    setAttachments((p) => [...p, ...loaded]);
  };

  const statusLabel =
    statusStep === 'USING_TOOLS'
      ? t('status_using_tools')
      : statusStep === 'REFORMULATING'
        ? t('status_reformulating')
        : statusStep === 'SEARCHING'
          ? t('status_searching')
          : statusStep === 'ANSWERING'
            ? t('status_answering')
            : '';

  return (
    <div className="flex flex-col h-full w-full bg-[var(--bg)]">
      {/* Top Bar */}
      <header className="relative z-20 flex items-center justify-between gap-2 px-2.5 sm:px-4 py-2 border-b border-[var(--outline-variant)] bg-[var(--surface)]/85 backdrop-blur-md shrink-0">
        <div className="flex items-center gap-1.5 sm:gap-2 min-w-0 flex-1 overflow-hidden">
          <button
            type="button"
            onClick={goBack}
            className="h-9 w-9 shrink-0 rounded-xl flex items-center justify-center hover:bg-[var(--surface-mid)] cursor-pointer"
            aria-label={t('back')}
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <div className="min-w-0 flex-1 overflow-hidden">
            <h2 className="font-display font-semibold text-sm sm:text-base truncate leading-tight">
              {activeSpace?.name || activeConv?.title || t('new_chat')}
            </h2>
            <div className="flex items-center gap-1.5 text-[11px] text-[var(--text-secondary)] truncate">
              <span className="truncate">{mode}</span>
              <span>•</span>
              <span className="truncate">{focus}</span>
            </div>
          </div>
        </div>

        <div className="flex items-center gap-1 shrink-0">
          <button
            type="button"
            onClick={() => updateSettings({ multiAgentEnabled: !settings.multiAgentEnabled })}
            className={`h-8 w-8 sm:w-auto sm:px-2.5 rounded-full border text-xs inline-flex items-center justify-center gap-1 transition cursor-pointer shrink-0 ${
              settings.multiAgentEnabled
                ? 'bg-[#8B7CFF]/20 border-[#8B7CFF]/50 text-[#C4BDFF]'
                : 'bg-[var(--surface-low)] border-[var(--outline-variant)] text-[var(--text-secondary)] hover:border-[var(--outline)]'
            }`}
            title="Jamoa rejimi"
            aria-label="Jamoa rejimi"
          >
            <Users className="w-3.5 h-3.5 shrink-0" />
            <span className="hidden sm:inline">Jamoa</span>
          </button>

          <button
            type="button"
            onClick={() => setShowModeSheet(true)}
            className="hidden sm:inline-flex h-8 px-2.5 rounded-full bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs items-center gap-1 hover:border-[var(--outline)] cursor-pointer shrink-0"
            title={t('mode_and_focus')}
          >
            <SlidersHorizontal className="w-3.5 h-3.5 text-[#38D3D8]" />
            <span>{mode}</span>
          </button>

          <button
            type="button"
            onClick={() => setShowTokenSheet(true)}
            className="hidden sm:inline-flex h-8 px-2.5 rounded-full bg-[#8B7CFF]/15 border border-[#8B7CFF]/40 font-mono-code text-xs items-center gap-1 text-[var(--text-secondary)] cursor-pointer shrink-0"
          >
            <Database className="w-3 h-3 text-[#8B7CFF]" />
            <span>{formatCompactTokens(tokenUsage.totalTokens)}</span>
          </button>

          <button
            type="button"
            onClick={() => navigate('voice_call')}
            className="h-8 w-8 rounded-full flex items-center justify-center bg-[#E09153]/15 text-[#E09153] hover:brightness-110 cursor-pointer shrink-0"
            title={t('drawer_live_voice')}
            aria-label={t('drawer_live_voice')}
          >
            <AudioLines className="w-4 h-4" />
          </button>

          <div className="relative shrink-0">
            <button
              type="button"
              onClick={() => setShowMoreMenu((v) => !v)}
              className="h-8 w-8 rounded-full flex items-center justify-center hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] cursor-pointer"
              title="Qo‘shimcha"
              aria-label="Qo‘shimcha"
            >
              <MoreVertical className="w-4 h-4" />
            </button>

            {showMoreMenu && (
              <>
                <div
                  className="fixed inset-0 z-30"
                  onClick={() => setShowMoreMenu(false)}
                />
                <div className="absolute right-0 top-10 z-40 w-56 rounded-2xl bg-[var(--surface-low)] border border-[var(--outline)] shadow-xl p-1.5 space-y-0.5 text-xs">
                  <button
                    type="button"
                    onClick={() => {
                      setShowMoreMenu(false);
                      setShowModeSheet(true);
                    }}
                    className="w-full flex items-center justify-between gap-2 px-3 py-2.5 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer text-left"
                  >
                    <span className="flex items-center gap-2">
                      <SlidersHorizontal className="w-3.5 h-3.5 text-[#38D3D8]" />
                      <span>{t('mode_and_focus')}</span>
                    </span>
                    <span className="text-[10px] text-[var(--text-secondary)]">{mode}</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      setShowMoreMenu(false);
                      updateSettings({ multiAgentEnabled: !settings.multiAgentEnabled });
                    }}
                    className="w-full flex items-center justify-between gap-2 px-3 py-2.5 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer text-left"
                  >
                    <span className="flex items-center gap-2">
                      <Users className="w-3.5 h-3.5 text-[#8B7CFF]" />
                      <span>Jamoa rejimi</span>
                    </span>
                    <span className={`text-[10px] font-semibold ${settings.multiAgentEnabled ? 'text-[#2DD4BF]' : 'text-[var(--text-secondary)]'}`}>
                      {settings.multiAgentEnabled ? 'Yoqilgan' : 'O‘chiq'}
                    </span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      setShowMoreMenu(false);
                      setShowTokenSheet(true);
                    }}
                    className="w-full flex items-center justify-between gap-2 px-3 py-2.5 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer text-left"
                  >
                    <span className="flex items-center gap-2">
                      <Database className="w-3.5 h-3.5 text-[#8B7CFF]" />
                      <span>Tokenlar</span>
                    </span>
                    <span className="font-mono-code text-[10px] text-[var(--text-secondary)]">
                      {formatCompactTokens(tokenUsage.totalTokens)}
                    </span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      setShowMoreMenu(false);
                      if (isAutoSpeaking) {
                        speechQueueRef.current?.stop();
                        stopSpeaking();
                        setIsAutoSpeaking(false);
                        return;
                      }
                      const nextVal = !settings.autoSpeakReplies;
                      updateSettings({ autoSpeakReplies: nextVal });
                      if (!nextVal) {
                        speechQueueRef.current?.stop();
                        stopSpeaking();
                      }
                    }}
                    className="w-full flex items-center justify-between gap-2 px-3 py-2.5 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer text-left"
                  >
                    <span className="flex items-center gap-2">
                      {settings.autoSpeakReplies || isAutoSpeaking ? (
                        <Volume2 className="w-3.5 h-3.5 text-[#38D3D8]" />
                      ) : (
                        <VolumeX className="w-3.5 h-3.5 text-[var(--text-secondary)]" />
                      )}
                      <span>Jonli ovozda o‘qish</span>
                    </span>
                    <span className={`text-[10px] font-semibold ${settings.autoSpeakReplies || isAutoSpeaking ? 'text-[#38D3D8]' : 'text-[var(--text-secondary)]'}`}>
                      {isAutoSpeaking ? 'Ijroda' : settings.autoSpeakReplies ? 'Yoqilgan' : 'O‘chiq'}
                    </span>
                  </button>

                  {messages.length > 0 && (
                    <button
                      type="button"
                      onClick={() => {
                        setShowMoreMenu(false);
                        void sendPrompt(t('chat_summary_prompt'));
                      }}
                      className="w-full flex items-center gap-2 px-3 py-2.5 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer text-left"
                    >
                      <Layers className="w-3.5 h-3.5 text-[var(--text-secondary)]" />
                      <span>{t('chat_summary_action')}</span>
                    </button>
                  )}

                  {messages.length > 0 && (
                    <button
                      type="button"
                      onClick={() => {
                        setShowMoreMenu(false);
                        handleExportMarkdown();
                      }}
                      className="w-full flex items-center gap-2 px-3 py-2.5 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer text-left"
                    >
                      <FileDown className="w-3.5 h-3.5 text-[var(--text-secondary)]" />
                      <span>{t('export_md')}</span>
                    </button>
                  )}
                </div>
              </>
            )}
          </div>
        </div>
      </header>

      {/* Message List */}
      <div className="flex-1 overflow-y-auto px-3 sm:px-6 py-4">
        <div className="max-w-3xl mx-auto space-y-5">
          {messages.length === 0 && (
            <div className="py-16 text-center space-y-2">
              <Layers className="w-8 h-8 mx-auto text-[#8B7CFF]" />
              <p className="font-display font-semibold text-lg">
                {activeSpace?.name || t('app_name')}
              </p>
              <p className="text-sm text-[var(--text-secondary)] max-w-md mx-auto">
                {activeSpace?.description || t('home_hero_subtitle')}
              </p>
            </div>
          )}

          {messages.map((msg, idx) => {
            if (msg.role === 'USER') {
              return (
                <div key={msg.id} className="flex flex-col items-end gap-1.5 group">
                  {msg.attachments.length > 0 && (
                    <div className="flex flex-wrap justify-end gap-2">
                      {msg.attachments.map((att) =>
                        att.mimeType.startsWith('image/') && att.uri ? (
                          <img
                            key={att.id}
                            src={att.uri}
                            alt={att.name}
                            className="w-36 h-28 object-cover rounded-2xl border border-[var(--outline)]"
                          />
                        ) : (
                          <span
                            key={att.id}
                            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[var(--surface-mid)] text-xs"
                          >
                            <FileText className="w-3.5 h-3.5 text-[#E09153]" />
                            {att.name}
                          </span>
                        ),
                      )}
                    </div>
                  )}
                  <div className="max-w-[85%] rounded-2xl rounded-tr-sm px-4 py-2.5 bg-[var(--surface-high)] border border-[var(--outline)] text-[15px] leading-relaxed whitespace-pre-wrap">
                    {msg.content}
                  </div>
                  <div className="flex items-center gap-3 text-xs text-[var(--text-secondary)]">
                    <button
                      type="button"
                      onClick={() => {
                        setEditingMsg(msg);
                        setEditDraft(msg.content);
                      }}
                      className="inline-flex items-center gap-1 hover:text-[var(--text-primary)] cursor-pointer"
                    >
                      <Edit3 className="w-3 h-3" />
                      <span>{t('edit')}</span>
                    </button>
                    <button
                      type="button"
                      disabled={isStreaming}
                      onClick={() => {
                        if (!conversationId || isStreaming) return;
                        const truncated = messages.slice(0, idx);
                        sendPrompt(msg.content, msg.attachments, conversationId, truncated);
                      }}
                      className="inline-flex items-center gap-1 hover:text-[var(--text-primary)] disabled:opacity-40 cursor-pointer"
                    >
                      <RefreshCw className="w-3 h-3" />
                      <span>{t('resend')}</span>
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        if (!conversationId) return;
                        const filtered = messages.filter((m) => m.id !== msg.id);
                        persistMessages(conversationId, filtered);
                      }}
                      className="inline-flex items-center gap-1 hover:text-[#FF5A67] cursor-pointer"
                    >
                      <Trash2 className="w-3 h-3" />
                      <span>{t('delete')}</span>
                    </button>
                  </div>
                </div>
              );
            }

            const isLast = idx === messages.length - 1;
            return (
              <div key={msg.id} className="space-y-3">
                {/* Multi-Agent Live Task Progress Checklist */}
                {msg.taskSteps && msg.taskSteps.length > 0 && (
                  <TaskProgressCard steps={msg.taskSteps} />
                )}

                {/* Tool Execution Timeline */}
                {msg.toolSteps.length > 0 && (
                  <div className="space-y-2">
                    {msg.toolSteps.map((step) => {
                      if (step.actionType === 'APPLY_FILE_DIFF' && step.actionPayload) {
                        let parsedDiff: FileDiffPayload | null = null;
                        try {
                          parsedDiff = JSON.parse(step.actionPayload) as FileDiffPayload;
                        } catch {
                          parsedDiff = null;
                        }
                        if (parsedDiff) {
                          return (
                            <DiffViewerCard
                              key={step.id}
                              filename={parsedDiff.filename}
                              oldText={parsedDiff.oldText}
                              newText={parsedDiff.newText}
                              modeLabel={parsedDiff.mode}
                              status={parsedDiff.status || 'pending'}
                              summary={parsedDiff.summary}
                              onApply={
                                (parsedDiff.status || 'pending') === 'pending'
                                  ? () => void handleApplyDiffStep(msg.id, step.id, parsedDiff!)
                                  : undefined
                              }
                              onReject={
                                (parsedDiff.status || 'pending') === 'pending'
                                  ? () => handleRejectDiffStep(msg.id, step.id, parsedDiff!)
                                  : undefined
                              }
                            />
                          );
                        }
                      }

                      return (
                      <div
                        key={step.id}
                        className={`rounded-2xl border p-3 text-xs space-y-1.5 ${
                          step.isBlocked
                            ? 'bg-[#281318] border-[#7A2D36] text-[#FF7A85]'
                            : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                        }`}
                      >
                        <div className="flex items-center justify-between gap-2">
                          <div className="flex items-center gap-2 font-mono-code font-semibold">
                            <Wrench className="w-3.5 h-3.5 text-[#38D3D8]" />
                            <span>{step.toolName}</span>
                          </div>
                          <span className="px-2 py-0.5 rounded-full text-[10px] font-semibold bg-[#2DD4BF]/15 text-[#2DD4BF]">
                            {step.isBlocked ? t('status_blocked') : step.outputSummary}
                          </span>
                        </div>
                        <div className="text-[var(--text-secondary)]">{step.inputSummary}</div>

                        {/* Inline generated image preview */}
                        {step.actionType === 'GENERATED_IMAGE' && step.actionPayload && (
                          <div className="pt-1 space-y-2">
                            <img
                              src={step.actionPayload.split('|')[0]}
                              alt="Generated"
                              className="max-h-72 rounded-xl border border-[var(--outline)]"
                            />
                          </div>
                        )}

                        {(step.actionType === 'OPEN_FILE' || step.actionType === 'GENERATED_IMAGE') && (
                          <div className="text-[11px] text-[#38D3D8] flex items-center gap-1.5">
                            <span>
                              {step.actionType === 'OPEN_FILE'
                                ? `Saqlanish joyi: Chat kartasi • Brauzer Downloads jildi (${step.actionPayload?.split('|')[0] || step.inputSummary})`
                                : 'Saqlanish joyi: Chat kartasi • Brauzer Downloads jildi (.png)'}
                            </span>
                          </div>
                        )}

                        {step.actionPayload && !step.isBlocked && !step.isDangerous && (
                          <button
                            type="button"
                            onClick={() => handleRunToolAction(step)}
                            className="mt-1 inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-[var(--primary)]/15 text-[var(--primary)] font-medium hover:brightness-110 cursor-pointer"
                          >
                            {step.actionType === 'OPEN_FILE' || step.actionType === 'GENERATED_IMAGE' ? (
                              <Download className="w-3.5 h-3.5" />
                            ) : (
                              <ExternalLink className="w-3.5 h-3.5" />
                            )}
                            <span>
                              {step.actionType === 'PICK_DEVICE_FILES'
                                ? 'Qurilmadan fayl / rasm / jild ulash'
                                : step.actionType === 'OPEN_FILE' || step.actionType === 'GENERATED_IMAGE'
                                  ? t('download')
                                  : t('action_run_phone')}
                            </span>
                          </button>
                        )}
                      </div>
                      );
                    })}
                  </div>
                )}

                {/* Sources Row */}
                {msg.sources.length > 0 && (
                  <div className="space-y-1.5">
                    <div className="flex items-center gap-1.5 text-xs font-semibold text-[var(--text-secondary)]">
                      <Globe className="w-3.5 h-3.5 text-[#38D3D8]" />
                      <span>{t('sources_title')}</span>
                    </div>
                    <div className="flex gap-2 overflow-x-auto pb-1">
                      {msg.sources.map((s) => (
                        <a
                          key={s.index}
                          href={s.url}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="shrink-0 w-48 rounded-2xl bg-[var(--surface-low)] border border-[var(--outline-variant)] hover:border-[var(--accent)] p-2.5 space-y-1 transition block"
                        >
                          <div className="flex items-center gap-1.5">
                            <span className="w-5 h-5 rounded-full bg-[var(--surface-high)] font-mono-code text-[10px] flex items-center justify-center">
                              {s.index}
                            </span>
                            <span className="font-mono-code text-[10px] text-[var(--text-secondary)] truncate">
                              {s.domain}
                            </span>
                          </div>
                          <div className="text-xs font-medium line-clamp-2 text-[var(--text-primary)]">
                            {s.title}
                          </div>
                        </a>
                      ))}
                    </div>
                  </div>
                )}

                {/* Streaming Status */}
                {isStreaming && isLast && statusLabel && (
                  <div className="relative overflow-hidden inline-flex items-center gap-2 px-3 py-1.5 rounded-full bg-[var(--surface-low)] border border-[#38D3D8]/30 text-xs">
                    <Sparkles className="w-3.5 h-3.5 text-[#38D3D8] animate-gemini-spark shrink-0" />
                    <span className="gemini-shimmer-text font-medium">{statusLabel}</span>
                    <span className="gemini-shimmer-bar absolute bottom-0 left-0 right-0 h-[2px]" />
                  </div>
                )}

                {/* Markdown Body */}
                {msg.content && (
                  <MarkdownRenderer
                    content={msg.content}
                    sources={msg.sources}
                    onOpenCanvas={(title, code, codeLang) =>
                      setCanvasData({ title, code, lang: codeLang })
                    }
                  />
                )}

                {/* Assistant Action Bar */}
                {msg.content && !(isStreaming && isLast) && (
                  <div className="flex flex-wrap items-center gap-2 pt-1 text-xs text-[var(--text-secondary)]">
                    <button
                      type="button"
                      onClick={() => {
                        navigator.clipboard?.writeText(msg.content);
                        setCopiedMsgId(msg.id);
                        window.setTimeout(() => setCopiedMsgId(null), 1500);
                      }}
                      className="inline-flex items-center gap-1 px-2 py-1 rounded-lg hover:bg-[var(--surface-mid)] cursor-pointer"
                    >
                      {copiedMsgId === msg.id ? (
                        <Check className="w-3.5 h-3.5 text-[#2DD4BF]" />
                      ) : (
                        <Copy className="w-3.5 h-3.5" />
                      )}
                      <span>{t('copy')}</span>
                    </button>

                    <button
                      type="button"
                      onClick={() => {
                        if (speakingMsgId === msg.id) {
                          stopSpeaking();
                          setSpeakingMsgId(null);
                        } else {
                          setSpeakingMsgId(msg.id);
                          const speechLang = lang === 'RU' ? 'ru-RU' : lang === 'EN' ? 'en-US' : 'uz-UZ';
                          speakText(msg.content, speechLang, () => setSpeakingMsgId(null));
                        }
                      }}
                      className="inline-flex items-center gap-1 px-2 py-1 rounded-lg hover:bg-[var(--surface-mid)] cursor-pointer"
                    >
                      {speakingMsgId === msg.id ? (
                        <VolumeX className="w-3.5 h-3.5 text-[#E09153]" />
                      ) : (
                        <Volume2 className="w-3.5 h-3.5" />
                      )}
                      <span>{speakingMsgId === msg.id ? t('stop_speaking') : t('read_aloud')}</span>
                    </button>

                    <button
                      type="button"
                      onClick={() => {
                        const prevUser = [...messages]
                          .slice(0, idx)
                          .reverse()
                          .find((m) => m.role === 'USER');
                        if (!prevUser || !conversationId) return;
                        const truncated = messages.slice(0, idx - 1);
                        sendPrompt(prevUser.content, prevUser.attachments, conversationId, truncated);
                      }}
                      className="inline-flex items-center gap-1 px-2 py-1 rounded-lg hover:bg-[var(--surface-mid)] cursor-pointer"
                    >
                      <RefreshCw className="w-3.5 h-3.5" />
                      <span>{t('regenerate')}</span>
                    </button>
                  </div>
                )}

                {/* Related Follow-ups */}
                {msg.related.length > 0 && !(isStreaming && isLast) && (
                  <div className="pt-2 space-y-1.5">
                    <div className="text-xs font-semibold text-[var(--text-secondary)]">
                      {t('related')}
                    </div>
                    <div className="flex flex-col gap-1.5">
                      {msg.related.map((q) => (
                        <button
                          key={q}
                          type="button"
                          onClick={() => sendPrompt(q)}
                          className="text-left px-3.5 py-2 rounded-2xl bg-[var(--surface-low)] border border-[var(--outline-variant)] hover:border-[var(--accent)] text-sm text-[var(--text-primary)] transition cursor-pointer"
                        >
                          {q}
                        </button>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            );
          })}

          {/* Pending Dangerous Action Card */}
          {pendingDanger && (
            <DangerousActionSheetCard
              pending={pendingDanger}
              onConfirm={() => {
                handleRunToolAction(pendingDanger.step);
                setPendingDanger(null);
              }}
              onCancel={() => setPendingDanger(null)}
            />
          )}

          {actionNotice && (
            <div className="rounded-2xl border border-[#2DD4BF]/40 bg-[#2DD4BF]/10 px-4 py-2.5 text-xs text-[#2DD4BF] font-medium">
              {actionNotice}
            </div>
          )}

          {/* Error Banner */}
          {chatError && (
            <div className="rounded-2xl border border-[#7A2D36] bg-[#281318] p-4 text-[#FF7A85] space-y-2">
              <div className="text-sm font-medium">{chatError.detail}</div>
              <div className="flex gap-2">
                {(chatError.code === 'NOT_CONFIGURED' ||
                  chatError.code === 'AUTH' ||
                  chatError.code === 'RATE_LIMIT' ||
                  chatError.code === 'BUDGET_EXCEEDED') && (
                  <button
                    type="button"
                    onClick={() => navigate('settings')}
                    className="px-3 py-1.5 rounded-full bg-[#FF5A67]/20 text-xs font-semibold cursor-pointer"
                  >
                    {t('open_settings')}
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => setChatError(null)}
                  className="px-3 py-1.5 rounded-full border border-[#7A2D36] text-xs cursor-pointer"
                >
                  {t('cancel')}
                </button>
              </div>
            </div>
          )}

          <div ref={listEndRef} />
        </div>
      </div>

      {/* Bottom Input Capsule */}
      <div className="px-3 sm:px-6 pb-3 pt-1 max-w-3xl w-full mx-auto shrink-0 space-y-2">
        {isListening && (
          <div className="rounded-2xl bg-[#FF5A67]/10 border border-[#FF5A67]/35 px-3 py-2 flex flex-wrap items-center justify-between gap-2 text-xs">
            <div className="flex items-center gap-2 min-w-0 flex-1">
              <span className="w-2.5 h-2.5 rounded-full bg-[#FF5A67] animate-ping shrink-0" />
              <span className="text-[var(--text-primary)] truncate">
                {voiceInterim || 'Eshitilmoqda... O‘zbek, rus yoki ingliz tilida gapiring'}
              </span>
            </div>
            <div className="flex items-center gap-1.5 shrink-0">
              <button
                type="button"
                onClick={() => setAutoSendVoice((v) => !v)}
                className={`px-2 py-1 rounded-lg border text-[11px] font-medium cursor-pointer ${
                  autoSendVoice
                    ? 'bg-[#38D3D8]/15 border-[#38D3D8]/40 text-[#38D3D8]'
                    : 'bg-[var(--surface-low)] border-[var(--outline-variant)] text-[var(--text-secondary)]'
                }`}
              >
                {autoSendVoice ? 'Avto-yuborish: ON' : 'Avto-yuborish: OFF'}
              </button>
              <button
                type="button"
                onClick={handleToggleMic}
                className="px-2 py-1 rounded-lg bg-[#FF5A67]/20 text-[#FF5A67] font-semibold cursor-pointer"
              >
                To‘xtatish
              </button>
            </div>
          </div>
        )}

        {attachments.length > 0 && (
          <div className="flex flex-wrap gap-2">
            {attachments.map((att) => (
              <span
                key={att.id}
                className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-xl bg-[var(--surface-mid)] border border-[var(--outline)] text-xs"
              >
                {att.mimeType.startsWith('image/') ? (
                  <ImageIcon className="w-3.5 h-3.5 text-[#38D3D8]" />
                ) : (
                  <FileText className="w-3.5 h-3.5 text-[#E09153]" />
                )}
                <span className="max-w-[140px] truncate">{att.name}</span>
                <button
                  type="button"
                  onClick={() => setAttachments((p) => p.filter((x) => x.id !== att.id))}
                  className="cursor-pointer"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </span>
            ))}
          </div>
        )}

        <div className="rounded-3xl uz-tri-border px-3 py-2 flex items-end gap-2">
          <input
            ref={devicePickInputRef}
            type="file"
            multiple
            className="hidden"
            onChange={async (e) => {
              if (!e.target.files?.length) return;
              await DeviceWorkspaceService.importFileList(e.target.files);
              e.target.value = '';
              if (pendingRetryPromptRef.current) {
                const retry = pendingRetryPromptRef.current;
                pendingRetryPromptRef.current = '';
                void sendPrompt(retry);
              }
            }}
          />
          <input
            ref={fileInputRef}
            type="file"
            multiple
            className="hidden"
            onChange={(e) => handlePickFiles(e.target.files)}
          />
          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            className="w-9 h-9 rounded-full hover:bg-[var(--surface-mid)] flex items-center justify-center text-[var(--text-secondary)] shrink-0 cursor-pointer"
            title={t('attach_file')}
          >
            <Paperclip className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={() => setShowModelSheet(true)}
            className="h-9 px-2.5 rounded-full bg-[var(--surface-mid)] text-xs font-mono-code text-[var(--text-secondary)] hidden sm:inline-flex items-center gap-1 max-w-[140px] shrink-0 cursor-pointer"
          >
            <Cpu className="w-3.5 h-3.5 text-[#8B7CFF] shrink-0" />
            <span className="truncate">{aiConfig.model}</span>
          </button>

          <textarea
            value={input}
            onChange={(e) => setInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.shiftKey) {
                e.preventDefault();
                sendPrompt(input);
              }
            }}
            rows={1}
            placeholder={t('ask_follow_up')}
            className="flex-1 bg-transparent resize-none py-2 text-[15px] text-[var(--text-primary)] placeholder:text-[var(--text-secondary)] focus:outline-none max-h-32"
          />

          <button
            type="button"
            onClick={handleToggleMic}
            className={`w-9 h-9 rounded-full flex items-center justify-center shrink-0 cursor-pointer ${
              isListening ? 'bg-[#FF5A67]/20 text-[#FF5A67]' : 'hover:bg-[var(--surface-mid)] text-[var(--text-secondary)]'
            }`}
          >
            {isListening ? <MicOff className="w-4 h-4" /> : <Mic className="w-4 h-4" />}
          </button>

          {isStreaming ? (
            <button
              type="button"
              onClick={handleStop}
              className="w-9 h-9 rounded-full bg-[#4A232B] border border-[#8C4652] text-[#F6DFE3] flex items-center justify-center shrink-0 cursor-pointer"
              title={t('stop')}
            >
              <Square className="w-3.5 h-3.5 fill-current" />
            </button>
          ) : (
            <button
              type="button"
              disabled={!input.trim() && attachments.length === 0}
              onClick={() => sendPrompt(input)}
              className="w-9 h-9 rounded-full uz-primary-cta flex items-center justify-center shrink-0 cursor-pointer"
              title={t('send')}
            >
              <ArrowUp className="w-4 h-4" />
            </button>
          )}
        </div>
      </div>

      {/* Mode & Focus Modal */}
      {showModeSheet && (
        <ModalDialog title={t('mode_and_focus')} onClose={() => setShowModeSheet(false)}>
          <div className="space-y-4">
            <div className="flex flex-wrap gap-2">
              {(['QUICK', 'PRO', 'DEEP'] as SearchMode[]).map((m) => (
                <button
                  key={m}
                  type="button"
                  onClick={() => setMode(m)}
                  className={`px-3.5 py-1.5 rounded-full text-xs font-semibold border cursor-pointer ${
                    mode === m
                      ? 'bg-[var(--primary)] text-[var(--on-primary)] border-[var(--primary)]'
                      : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                  }`}
                >
                  {m}
                </button>
              ))}
            </div>
            <div className="flex flex-wrap gap-2">
              {(['ALL', 'ACADEMIC', 'NEWS', 'VIDEO', 'SOCIAL', 'FINANCE'] as Focus[]).map((f) => (
                <button
                  key={f}
                  type="button"
                  onClick={() => setFocus(f)}
                  className={`px-3 py-1.5 rounded-full text-xs font-medium border cursor-pointer ${
                    focus === f
                      ? 'bg-[#8B7CFF] text-white border-[#8B7CFF]'
                      : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                  }`}
                >
                  {f}
                </button>
              ))}
            </div>
            <button
              type="button"
              onClick={() => updateSettings({ multiAgentEnabled: !settings.multiAgentEnabled })}
              className={`w-full p-3 rounded-2xl border text-left transition cursor-pointer ${
                settings.multiAgentEnabled
                  ? 'bg-[#8B7CFF]/15 border-[#8B7CFF]/50'
                  : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
              }`}
            >
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-2 text-xs font-semibold">
                  <Users className="w-4 h-4 text-[#8B7CFF]" />
                  <span>Jamoa rejimi (Multi-Agent)</span>
                </div>
                <span
                  className={`px-2 py-0.5 rounded-full text-[10px] font-semibold ${
                    settings.multiAgentEnabled
                      ? 'bg-[#2DD4BF]/20 text-[#2DD4BF]'
                      : 'bg-[var(--surface-high)] text-[var(--text-secondary)]'
                  }`}
                >
                  {settings.multiAgentEnabled ? 'Yoqilgan' : 'O‘chiq'}
                </span>
              </div>
              <p className="text-[11px] text-[var(--text-secondary)] mt-1">
                Kontekst (Smart File Picker) → Rejalovchi → Ijrochi subagentlari ketma-ket ishlaydi.
              </p>
            </button>
          </div>
        </ModalDialog>
      )}

      {/* Token Usage Sheet */}
      {showTokenSheet && (
        <ModalDialog title={t('token_sheet_title')} onClose={() => setShowTokenSheet(false)}>
          <div className="grid grid-cols-2 gap-2.5">
            <TokenCell label={t('token_total_label')} value={tokenUsage.totalTokens.toLocaleString()} />
            <TokenCell label={t('token_requests_label')} value={tokenUsage.requestCount.toLocaleString()} />
            <TokenCell label={t('token_prompt_label')} value={tokenUsage.promptTokens.toLocaleString()} />
            <TokenCell label={t('token_completion_label')} value={tokenUsage.completionTokens.toLocaleString()} />
          </div>
          <button
            type="button"
            onClick={() => {
              setShowTokenSheet(false);
              navigate('settings');
            }}
            className="mt-4 w-full h-10 rounded-full border border-[var(--outline)] text-sm font-medium cursor-pointer"
          >
            {t('drawer_api_settings')}
          </button>
        </ModalDialog>
      )}

      {/* Model Sheet */}
      {showModelSheet && (
        <ModalDialog title={t('model_switch_title')} onClose={() => setShowModelSheet(false)}>
          <div className="space-y-2 max-h-72 overflow-y-auto">
            {extraModels.map((p) => (
              <button
                key={p.id}
                type="button"
                onClick={() => {
                  StorageService.saveAiConfig({
                    baseUrl: p.baseUrl,
                    apiKey: p.apiKey || aiConfig.apiKey,
                    model: p.model,
                  });
                  setShowModelSheet(false);
                }}
                className="w-full p-2.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-left cursor-pointer"
              >
                <div className="text-sm font-medium">{p.name}</div>
                <div className="text-xs font-mono-code text-[var(--text-secondary)]">{p.model}</div>
              </button>
            ))}
            {discoveredModels.slice(0, 10).map((m) => (
              <button
                key={m.id}
                type="button"
                onClick={() => {
                  StorageService.saveAiConfig({ ...aiConfig, model: m.id });
                  setShowModelSheet(false);
                }}
                className="w-full p-2.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-left text-sm font-mono-code cursor-pointer"
              >
                {m.name}
              </button>
            ))}
            {extraModels.length === 0 && discoveredModels.length === 0 && (
              <p className="text-sm text-[var(--text-secondary)]">{t('extra_models_empty')}</p>
            )}
          </div>
        </ModalDialog>
      )}

      {/* Edit Message Modal */}
      {editingMsg && (
        <ModalDialog title={t('edit_message_title')} onClose={() => setEditingMsg(null)}>
          <textarea
            value={editDraft}
            onChange={(e) => setEditDraft(e.target.value)}
            rows={4}
            className="w-full rounded-2xl bg-[var(--surface-low)] border border-[var(--outline)] p-3 text-sm focus:outline-none"
          />
          <div className="flex justify-end gap-2 mt-3">
            <button
              type="button"
              onClick={() => setEditingMsg(null)}
              className="px-4 py-2 rounded-full text-sm cursor-pointer"
            >
              {t('cancel')}
            </button>
            <button
              type="button"
              disabled={!editDraft.trim()}
              onClick={() => {
                if (!conversationId) return;
                const idx = messages.findIndex((m) => m.id === editingMsg.id);
                const truncated = idx >= 0 ? messages.slice(0, idx) : messages;
                const text = editDraft.trim();
                setEditingMsg(null);
                sendPrompt(text, editingMsg.attachments, conversationId, truncated);
              }}
              className="px-4 py-2 rounded-full uz-primary-cta text-sm font-semibold cursor-pointer"
            >
              {t('edit_resend_cta')}
            </button>
          </div>
        </ModalDialog>
      )}

      {/* Fullscreen Canvas Modal */}
      {canvasData && (
        <div className="fixed inset-0 z-50 bg-black/80 flex items-center justify-center p-4">
          <div className="w-full max-w-4xl h-[85vh] rounded-3xl bg-[var(--surface)] border border-[var(--outline)] flex flex-col overflow-hidden">
            <div className="flex flex-wrap items-center justify-between gap-2 px-4 py-3 border-b border-[var(--outline-variant)]">
              <span className="font-mono-code font-semibold text-sm">{canvasData.title}</span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => {
                    const next = !canvasDiffMode;
                    setCanvasDiffMode(next);
                    if (next) {
                      void DeviceWorkspaceService.listEntries().then((items) => {
                        setCanvasWorkspaceFiles(
                          items.filter((i) => !i.isImage).map((i) => i.path || i.name),
                        );
                      });
                    }
                  }}
                  className={`inline-flex items-center gap-1 px-3 py-1 rounded-full text-xs cursor-pointer ${
                    canvasDiffMode
                      ? 'bg-[#38D3D8]/20 text-[#38D3D8] border border-[#38D3D8]/40'
                      : 'bg-[var(--surface-mid)]'
                  }`}
                >
                  <FileDiff className="w-3.5 h-3.5" />
                  <span>Diff solishtirish</span>
                </button>
                <button
                  type="button"
                  onClick={() => navigator.clipboard?.writeText(canvasData.code)}
                  className="px-3 py-1 rounded-full bg-[var(--surface-mid)] text-xs cursor-pointer"
                >
                  {t('copy')}
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setCanvasData(null);
                    setCanvasDiffMode(false);
                    setCanvasCompareText('');
                    setCanvasSelectedFile('');
                  }}
                  className="p-1.5 rounded-lg hover:bg-[var(--surface-mid)] cursor-pointer"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>
            </div>
            {canvasDiffMode ? (
              <div className="flex-1 overflow-auto p-4 space-y-3 bg-[var(--bg)]">
                <div className="space-y-2">
                  <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-[var(--text-secondary)]">
                    <span>Asl kodni joylang yoki ish maydoni faylini tanlang:</span>
                    {canvasWorkspaceFiles.length > 0 && (
                      <select
                        value={canvasSelectedFile}
                        onChange={(e) => {
                          const picked = e.target.value;
                          setCanvasSelectedFile(picked);
                          if (picked) {
                            void DeviceWorkspaceService.readTextFile(picked).then((res) => {
                              if (res.found && typeof res.content === 'string') {
                                setCanvasCompareText(res.content);
                              }
                            });
                          }
                        }}
                        className="px-2.5 py-1 rounded-lg bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs text-[var(--text-primary)]"
                      >
                        <option value="">Fayl tanlash...</option>
                        {canvasWorkspaceFiles.map((path) => (
                          <option key={path} value={path}>
                            {path}
                          </option>
                        ))}
                      </select>
                    )}
                  </div>
                  <textarea
                    value={canvasCompareText}
                    onChange={(e) => setCanvasCompareText(e.target.value)}
                    rows={5}
                    placeholder="Solishtirish uchun asl kodni shu yerga qo‘ying..."
                    className="w-full rounded-2xl bg-[var(--surface-low)] border border-[var(--outline-variant)] p-3 font-mono-code text-xs focus:outline-none"
                  />
                </div>
                <DiffViewerCard
                  filename={canvasSelectedFile || canvasData.title}
                  oldText={canvasCompareText}
                  newText={canvasData.code}
                  modeLabel="compare"
                />
              </div>
            ) : (
              <pre className="flex-1 overflow-auto p-4 font-mono-code text-xs sm:text-sm bg-[var(--code-bg)] text-[#E2E8F0]">
                <code>{canvasData.code}</code>
              </pre>
            )}
          </div>
        </div>
      )}
    </div>
  );
};

const ModalDialog: React.FC<{
  title: string;
  onClose: () => void;
  children: React.ReactNode;
}> = ({ title, onClose, children }) => (
  <div
    className="fixed inset-0 z-50 bg-black/60 flex items-end sm:items-center justify-center p-4"
    onClick={onClose}
  >
    <div
      className="w-full max-w-md rounded-3xl bg-[var(--surface)] border border-[var(--outline)] p-5"
      onClick={(e) => e.stopPropagation()}
    >
      <div className="flex items-center justify-between mb-3">
        <h3 className="font-display font-semibold text-base">{title}</h3>
        <button type="button" onClick={onClose} className="p-1 rounded-lg hover:bg-[var(--surface-mid)] cursor-pointer">
          <X className="w-4 h-4" />
        </button>
      </div>
      {children}
    </div>
  </div>
);

const TokenCell: React.FC<{ label: string; value: string }> = ({ label, value }) => (
  <div className="rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] p-3">
    <div className="text-[11px] text-[var(--text-secondary)]">{label}</div>
    <div className="font-mono-code font-semibold text-sm mt-0.5">{value}</div>
  </div>
);
