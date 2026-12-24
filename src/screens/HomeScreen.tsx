import React, { useEffect, useRef, useState } from 'react';
import {
  ArrowUp,
  AudioLines,
  Bot,
  Check,
  ChevronRight,
  Cpu,
  Database,
  FileText,
  Image as ImageIcon,
  KeyRound,
  Menu,
  Mic,
  MicOff,
  Paperclip,
  RefreshCw,
  Settings,
  Sun,
  X,
} from 'lucide-react';
import { formatCompactTokens, UzStarLogo } from '../components/BrandWidgets';
import { JarvisOrb } from '../components/JarvisOrb';
import { useApp } from '../context/AppContext';
import {
  generateDailyBriefing,
  shouldAutoRunMorningBriefing,
} from '../services/dailyBriefingService';
import { DeviceWorkspaceService } from '../services/deviceWorkspace';
import {
  isSpeechRecognitionSupported,
  SpeechRecognizerHandle,
  startSpeechRecognition,
} from '../services/speechService';
import { StorageService } from '../services/storage';
import type { Attachment, BriefingConfig, JarvisOrbState, SearchMode } from '../types/models';

interface HomeScreenProps {
  onOpenMenu: () => void;
}

export const HomeScreen: React.FC<HomeScreenProps> = ({ onOpenMenu }) => {
  const {
    t,
    lang,
    navigate,
    settings,
    aiConfig,
    extraModels,
    discoveredModels,
    tokenUsage,
    activeProviderLabel,
    isProviderConfigured,
  } = useApp();

  const [query, setQuery] = useState('');
  const [mode] = useState<SearchMode>('QUICK');
  const [attachments, setAttachments] = useState<Attachment[]>([]);
  const [showAttachMenu, setShowAttachMenu] = useState(false);
  const [showModelSheet, setShowModelSheet] = useState(false);
  const [isListening, setIsListening] = useState(false);
  const [briefing, setBriefing] = useState<BriefingConfig>(() => StorageService.getBriefingConfig());
  const [briefingLoading, setBriefingLoading] = useState(false);
  const [briefingExpanded, setBriefingExpanded] = useState(false);
  const recognizerRef = useRef<SpeechRecognizerHandle | null>(null);
  const imageInputRef = useRef<HTMLInputElement | null>(null);
  const docInputRef = useRef<HTMLInputElement | null>(null);

  const orbState: JarvisOrbState = isListening ? 'LISTENING' : 'IDLE';

  useEffect(() => {
    const cfg = StorageService.getBriefingConfig();
    setBriefing(cfg);
    if (shouldAutoRunMorningBriefing(cfg)) {
      setBriefingLoading(true);
      void generateDailyBriefing(lang)
        .then((next) => setBriefing(next))
        .finally(() => setBriefingLoading(false));
    }
  }, [lang]);

  const handleRefreshBriefing = async () => {
    setBriefingLoading(true);
    try {
      const next = await generateDailyBriefing(lang);
      setBriefing(next);
      setBriefingExpanded(true);
    } finally {
      setBriefingLoading(false);
    }
  };

  const handleToggleMic = () => {
    if (isListening) {
      recognizerRef.current?.stop();
      setIsListening(false);
      return;
    }
    if (!isSpeechRecognitionSupported()) {
      navigate('voice_call');
      return;
    }
    setIsListening(true);
    const speechLang = lang === 'RU' ? 'ru-RU' : lang === 'EN' ? 'en-US' : 'uz-UZ';
    recognizerRef.current = startSpeechRecognition({
      lang: speechLang,
      onInterim: (txt) => setQuery(txt),
      onFinal: (txt) => {
        setQuery((prev) => (prev ? `${prev} ${txt}` : txt).trim());
      },
      onError: () => setIsListening(false),
      onEnd: () => setIsListening(false),
    });
  };

  const handleSubmit = (overridePrompt?: string) => {
    const finalText = (overridePrompt ?? query).trim();
    if (!finalText && attachments.length === 0) return;

    // Persist pending attachments temporarily on window/sessionStorage for ChatScreen pickup
    if (attachments.length > 0) {
      sessionStorage.setItem('uz_pending_attachments', JSON.stringify(attachments));
    } else {
      sessionStorage.removeItem('uz_pending_attachments');
    }

    setQuery('');
    setAttachments([]);
    navigate('chat', { query: finalText || t('voice_attached_file'), mode });
  };

  const handleFilePicked = async (files: FileList | null, isImage: boolean) => {
    if (!files || files.length === 0) return;
    await DeviceWorkspaceService.importFileList(files);
    const loaded: Attachment[] = [];
    for (const file of Array.from(files).slice(0, 4)) {
      if (isImage || file.type.startsWith('image/')) {
        const dataUrl = await new Promise<string>((res) => {
          const r = new FileReader();
          r.onloadend = () => res(String(r.result || ''));
          r.readAsDataURL(file);
        });
        const b64 = dataUrl.includes(',') ? dataUrl.split(',')[1] : '';
        loaded.push({
          id: crypto.randomUUID(),
          name: file.name,
          mimeType: file.type || 'image/png',
          uri: dataUrl,
          sizeBytes: file.size,
          base64Data: b64,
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
    setAttachments((prev) => [...prev, ...loaded]);
    setShowAttachMenu(false);
  };

  return (
    <div className="flex flex-col h-full w-full bg-[var(--bg)] relative">
      {/* Top Bar */}
      <header className="flex items-center justify-between px-4 py-3 max-w-3xl w-full mx-auto shrink-0">
        <div className="flex items-center gap-2 min-w-0">
          <button
            type="button"
            onClick={onOpenMenu}
            className="p-2 rounded-xl hover:bg-[var(--surface-mid)] text-[var(--text-primary)] cursor-pointer"
            aria-label={t('home_open_menu')}
          >
            <Menu className="w-5 h-5" />
          </button>
          <UzStarLogo size={30} />
          <span className="font-display font-bold text-lg tracking-tight truncate">
            {t('app_name')}
          </span>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => navigate('settings')}
            className="px-2.5 py-1 rounded-full bg-[#8B7CFF]/15 border border-[#8B7CFF]/40 inline-flex items-center gap-1.5 font-mono-code text-xs text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
          >
            <Database className="w-3.5 h-3.5 text-[#8B7CFF]" />
            <span>{formatCompactTokens(tokenUsage.totalTokens)}</span>
          </button>
          <button
            type="button"
            onClick={() => navigate('settings')}
            className="p-2 rounded-xl hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
            aria-label={t('settings')}
          >
            <Settings className="w-5 h-5" />
          </button>
        </div>
      </header>

      {/* Center Hero Area */}
      <div className="flex-1 overflow-y-auto px-4 flex flex-col items-center justify-center max-w-2xl w-full mx-auto pb-4">
        {/* Status Pills */}
        <div className="flex flex-wrap items-center justify-center gap-2 mb-5">
          <StatusPill label={t('home_status_button', t('orb_status_ready'))} accent="#2DD4BF" />
          <StatusPill
            label={t(
              'home_status_agent',
              settings.agentToolsEnabled ? t('status_active') : t('status_inactive'),
            )}
            accent={settings.agentToolsEnabled ? '#38D3D8' : '#8E9BB5'}
          />
          <StatusPill
            label={t('home_mode_prefix', activeProviderLabel || t('home_models_all'))}
            accent="#8B7CFF"
          />
        </div>

        {/* Animated Jarvis Orb */}
        <JarvisOrb state={orbState} size={184} onClick={handleToggleMic} />

        {/* Headline + Subtitle */}
        <h1 className="font-display font-bold text-2xl sm:text-3xl text-center text-[var(--text-primary)] mt-4 tracking-tight">
          {isListening ? t('orb_status_listening') : t('home_hero_title')}
        </h1>
        <p className="text-sm text-[var(--text-secondary)] text-center max-w-md mt-2 leading-relaxed">
          {t('home_hero_subtitle')}
        </p>

        {/* Conditional Setup Banner when API key is missing */}
        {!isProviderConfigured && (
          <button
            type="button"
            onClick={() => navigate('settings')}
            className="mt-5 w-full max-w-md rounded-2xl uz-soft-border p-3.5 flex items-center gap-3 text-left hover:brightness-110 transition cursor-pointer"
          >
            <div className="w-10 h-10 rounded-xl bg-[#E09153]/15 border border-[#E09153]/40 flex items-center justify-center shrink-0 text-[#E09153]">
              <KeyRound className="w-5 h-5" />
            </div>
            <div className="flex-1 min-w-0">
              <div className="text-sm font-semibold text-[var(--text-primary)]">
                {t('home_setup_title')}
              </div>
              <div className="text-xs text-[var(--text-secondary)] truncate">
                {t('home_setup_subtitle')}
              </div>
            </div>
            <ChevronRight className="w-4 h-4 text-[var(--text-secondary)] shrink-0" />
          </button>
        )}

        {/* Daily Smart Briefing Card */}
        {briefing.enabled && (
          <div className="mt-4 w-full max-w-md rounded-2xl bg-[var(--surface)] border border-[var(--outline-variant)] p-3.5 space-y-2.5">
            <div className="flex items-center justify-between gap-2">
              <button
                type="button"
                onClick={() => setBriefingExpanded((v) => !v)}
                className="flex items-center gap-2.5 min-w-0 text-left cursor-pointer"
              >
                <div className="w-8 h-8 rounded-xl bg-[#E09153]/15 border border-[#E09153]/35 text-[#E09153] flex items-center justify-center shrink-0">
                  <Sun className="w-4 h-4" />
                </div>
                <div className="min-w-0">
                  <div className="text-xs font-semibold text-[var(--text-primary)] truncate">
                    Kunlik brifing · {String(briefing.hour).padStart(2, '0')}:{String(briefing.minute).padStart(2, '0')}
                  </div>
                  <div className="text-[11px] text-[var(--text-secondary)] truncate">
                    {briefingLoading
                      ? 'Taqvim, xatlar va ob-havo yig‘ilmoqda...'
                      : briefing.lastSummary
                        ? briefing.lastSummary.split('\n')[0]
                        : 'Bugungi reja, Gmail va ob-havo xulosasi'}
                  </div>
                </div>
              </button>

              <div className="flex items-center gap-1 shrink-0">
                <button
                  type="button"
                  disabled={briefingLoading}
                  onClick={() => void handleRefreshBriefing()}
                  className="h-8 px-2.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-medium inline-flex items-center gap-1 hover:border-[var(--accent)] cursor-pointer disabled:opacity-50"
                  title="Brifingni yangilash"
                >
                  <RefreshCw className={`w-3.5 h-3.5 ${briefingLoading ? 'animate-spin' : ''}`} />
                  <span>{briefing.lastSummary ? 'Yangilash' : 'Tayyorlash'}</span>
                </button>
              </div>
            </div>

            {briefingExpanded && briefing.lastSummary && (
              <div className="pt-2 border-t border-[var(--outline-variant)] space-y-2">
                <div className="text-xs text-[var(--text-secondary)] whitespace-pre-wrap leading-relaxed max-h-48 overflow-y-auto">
                  {briefing.lastSummary}
                </div>
                <div className="flex items-center justify-between gap-2">
                  <button
                    type="button"
                    onClick={() => navigate('settings')}
                    className="text-[11px] text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
                  >
                    Vaqtni sozlash
                  </button>
                  <button
                    type="button"
                    onClick={() =>
                      handleSubmit(`Mana mening bugungi kunlik brifingim:\n\n${briefing.lastSummary}\n\nBugungi kunimni samarali rejalashga yordam ber.`)
                    }
                    className="text-xs font-semibold text-[#38D3D8] hover:underline cursor-pointer"
                  >
                    Chatda muhokama →
                  </button>
                </div>
              </div>
            )}
          </div>
        )}
      </div>

      {/* Bottom Floating Input Capsule */}
      <div className="px-4 pb-4 pt-2 max-w-2xl w-full mx-auto shrink-0 space-y-2.5">
        {/* Attached files preview */}
        {attachments.length > 0 && (
          <div className="flex flex-wrap gap-2">
            {attachments.map((att) => (
              <div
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
                  className="hover:text-[#FF5A67] cursor-pointer"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </div>
            ))}
          </div>
        )}

        {/* Floating Tri-Border Input Capsule */}
        <div className="relative rounded-3xl uz-tri-border p-2.5 shadow-xl">
          {showAttachMenu && (
            <div className="absolute bottom-full left-2 mb-2 rounded-2xl bg-[var(--surface)] border border-[var(--outline)] p-1.5 shadow-2xl flex flex-col gap-1 min-w-[190px] z-20">
              <button
                type="button"
                onClick={() => imageInputRef.current?.click()}
                className="flex items-center gap-2.5 px-3 py-2 rounded-xl hover:bg-[var(--surface-mid)] text-xs font-medium cursor-pointer"
              >
                <ImageIcon className="w-4 h-4 text-[#38D3D8]" />
                <span>{t('attach_photo')}</span>
              </button>
              <button
                type="button"
                onClick={() => docInputRef.current?.click()}
                className="flex items-center gap-2.5 px-3 py-2 rounded-xl hover:bg-[var(--surface-mid)] text-xs font-medium cursor-pointer"
              >
                <FileText className="w-4 h-4 text-[#E09153]" />
                <span>{t('attach_document')}</span>
              </button>
            </div>
          )}

          <input
            ref={imageInputRef}
            type="file"
            accept="image/*"
            multiple
            className="hidden"
            onChange={(e) => handleFilePicked(e.target.files, true)}
          />
          <input
            ref={docInputRef}
            type="file"
            accept=".txt,.md,.csv,.json,.js,.ts,.py,.html,.xml,.log"
            multiple
            className="hidden"
            onChange={(e) => handleFilePicked(e.target.files, false)}
          />

          <textarea
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.shiftKey) {
                e.preventDefault();
                handleSubmit();
              }
            }}
            rows={2}
            placeholder={t('ask_anything')}
            className="w-full bg-transparent resize-none px-2 py-1 text-[15px] text-[var(--text-primary)] placeholder:text-[var(--text-secondary)] focus:outline-none"
          />

          <div className="flex items-center justify-between gap-2 pt-1">
            <div className="flex items-center gap-1.5 min-w-0">
              <button
                type="button"
                onClick={() => setShowAttachMenu((v) => !v)}
                className="w-9 h-9 rounded-full hover:bg-[var(--surface-mid)] flex items-center justify-center text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
                title={t('attach_file')}
              >
                <Paperclip className="w-4 h-4" />
              </button>

              <button
                type="button"
                onClick={() => setShowModelSheet(true)}
                className="h-8 px-2.5 rounded-full bg-[var(--surface-mid)] border border-[var(--outline-variant)] hover:border-[var(--outline)] inline-flex items-center gap-1.5 text-xs font-mono-code text-[var(--text-secondary)] hover:text-[var(--text-primary)] max-w-[175px] cursor-pointer"
              >
                <Cpu className="w-3.5 h-3.5 text-[#8B7CFF] shrink-0" />
                <span className="truncate">{aiConfig.model || t('home_models_all')}</span>
              </button>
            </div>

            <div className="flex items-center gap-1.5">
              <button
                type="button"
                onClick={handleToggleMic}
                className={`w-9 h-9 rounded-full flex items-center justify-center transition cursor-pointer ${
                  isListening
                    ? 'bg-[#FF5A67]/20 text-[#FF5A67] border border-[#FF5A67]/40'
                    : 'hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
                }`}
                title={t('voice_input')}
              >
                {isListening ? <MicOff className="w-4 h-4" /> : <Mic className="w-4 h-4" />}
              </button>

              <button
                type="button"
                onClick={() => navigate('voice_call')}
                className="w-9 h-9 rounded-full bg-[#E09153]/15 border border-[#E09153]/40 text-[#E09153] flex items-center justify-center hover:brightness-110 cursor-pointer"
                title={t('drawer_live_voice')}
              >
                <AudioLines className="w-4 h-4" />
              </button>

              <button
                type="button"
                disabled={!query.trim() && attachments.length === 0}
                onClick={() => handleSubmit()}
                className="w-9 h-9 rounded-full uz-primary-cta flex items-center justify-center cursor-pointer"
                aria-label={t('send')}
              >
                <ArrowUp className="w-4 h-4" />
              </button>
            </div>
          </div>
        </div>
      </div>

      {/* Model Switcher Modal */}
      {showModelSheet && (
        <div
          className="fixed inset-0 z-50 bg-black/60 flex items-end sm:items-center justify-center p-4"
          onClick={() => setShowModelSheet(false)}
        >
          <div
            className="w-full max-w-md rounded-3xl bg-[var(--surface)] border border-[var(--outline)] p-5 space-y-3 max-h-[80vh] overflow-y-auto"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <h3 className="font-display font-semibold text-base">{t('model_switch_title')}</h3>
              <button
                type="button"
                onClick={() => setShowModelSheet(false)}
                className="p-1.5 rounded-lg hover:bg-[var(--surface-mid)] cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {extraModels.length === 0 && discoveredModels.length === 0 ? (
              <p className="text-sm text-[var(--text-secondary)]">{t('extra_models_empty')}</p>
            ) : (
              <div className="space-y-2">
                {extraModels.map((p) => {
                  const active = p.baseUrl === aiConfig.baseUrl && p.model === aiConfig.model;
                  return (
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
                      className={`w-full p-3 rounded-2xl border text-left flex items-center justify-between gap-2 cursor-pointer ${
                        active
                          ? 'bg-[var(--primary)]/15 border-[var(--primary)]'
                          : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                      }`}
                    >
                      <div className="min-w-0">
                        <div className="text-sm font-semibold truncate">{p.name}</div>
                        <div className="text-xs font-mono-code text-[var(--text-secondary)] truncate">
                          {p.model}
                        </div>
                      </div>
                      {active && <Check className="w-4 h-4 text-[var(--primary)] shrink-0" />}
                    </button>
                  );
                })}
                {discoveredModels
                  .filter((m) => !m.isAudioStt && !m.isAudioTts && !m.supportsImageOutput)
                  .slice(0, 12)
                  .map((m) => {
                    const active = m.id === aiConfig.model;
                    return (
                      <button
                        key={m.id}
                        type="button"
                        onClick={() => {
                          StorageService.saveAiConfig({ ...aiConfig, model: m.id });
                          setShowModelSheet(false);
                        }}
                        className={`w-full px-3.5 py-2.5 rounded-2xl border text-left flex items-center justify-between gap-2 cursor-pointer ${
                          active
                            ? 'bg-[var(--primary)]/15 border-[var(--primary)]'
                            : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                        }`}
                      >
                        <span className="text-sm font-mono-code truncate">{m.name}</span>
                        {active && <Check className="w-4 h-4 text-[var(--primary)] shrink-0" />}
                      </button>
                    );
                  })}
              </div>
            )}

            <button
              type="button"
              onClick={() => {
                setShowModelSheet(false);
                navigate('settings');
              }}
              className="w-full h-11 rounded-full border border-[var(--outline)] text-sm font-medium hover:bg-[var(--surface-mid)] cursor-pointer"
            >
              {t('open_settings')}
            </button>
          </div>
        </div>
      )}
    </div>
  );
};

const StatusPill: React.FC<{ label: string; accent: string }> = ({ label, accent }) => (
  <span
    className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-[11px] font-medium border bg-[var(--surface-low)]"
    style={{ borderColor: `${accent}55` }}
  >
    <Bot className="w-3 h-3" style={{ color: accent }} />
    <span className="text-[var(--text-secondary)]">{label}</span>
  </span>
);
