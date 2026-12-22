import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  Bot,
  ChevronRight,
  Code2,
  FilePlus2,
  Globe,
  Image as ImageIcon,
  Mic,
  Radio,
  Settings,
  Smartphone,
  Sparkles,
  X,
} from 'lucide-react';
import { Attachment } from '../types/models';
import { useApp } from '../services/AppContext';
import { JarvisOrb } from '../components/JarvisOrb';
import { ComposerCapsule } from '../components/ComposerCapsule';
import { API_PRESETS } from '../domain/apiConfigPolicy';

export const HomeScreen: React.FC = () => {
  const {
    state,
    strings,
    orbState,
    setRoute,
    sendPrompt,
    updateAiConfig,
    showToast,
  } = useApp();

  const [input, setInput] = useState('');
  const [attachments, setAttachments] = useState<Attachment[]>([]);
  const [showModelModal, setShowModelModal] = useState(false);

  const isConfigured = Boolean(
    state.aiConfig.apiKey.trim() ||
      state.aiConfig.baseUrl.includes('localhost') ||
      state.aiConfig.baseUrl.includes('127.0.0.1'),
  );

  const caps = state.capabilitiesCache[state.aiConfig.baseUrl];
  const quickModels = useMemo(() => {
    const discovered = caps?.discoveredModels ?? [];
    const profileModels = state.modelProfiles.map((p) => p.model);
    const merged = Array.from(new Set([state.aiConfig.model, ...profileModels, ...discovered])).filter(Boolean);
    return merged.slice(0, 12);
  }, [caps, state.aiConfig.model, state.modelProfiles]);

  const suggestionChips = [
    {
      label: strings.chipImageGen,
      icon: <ImageIcon className="w-3.5 h-3.5 text-[#E09153]" />,
      prompt: 'Futuristik Toshkent shahrining tungi neonga boy illyustratsiyasini chizib ber',
    },
    {
      label: strings.chipCreateFile,
      icon: <FilePlus2 className="w-3.5 h-3.5 text-[#38D3D8]" />,
      prompt: 'Menga haftalik shaxsiy samaradorlik jadvalini Markdown fayl (.md) qilib yaratib ber',
    },
    {
      label: strings.chipCodeDebug,
      icon: <Code2 className="w-3.5 h-3.5 text-[#8B7CFF]" />,
      prompt: 'React TypeScript da debounced search hook yozib ber va misol ko‘rsat',
    },
    {
      label: strings.chipDeepResearch,
      icon: <Globe className="w-3.5 h-3.5 text-[#2DD4BF]" />,
      prompt: '2025-2026 yillarda Markaziy Osiyoda sun’iy intellekt rivojlanishi haqida chuqur tahlil ber',
    },
    {
      label: strings.chipPhoneAgent,
      icon: <Smartphone className="w-3.5 h-3.5 text-[#E09153]" />,
      prompt: 'Ulangan ilovalar ro‘yxatini tekshir va menga Telegram web ilovasini ochishga tayyorla',
    },
  ];

  const handleSubmit = async () => {
    const txt = input;
    const atts = attachments;
    setInput('');
    setAttachments([]);
    await sendPrompt(txt, atts);
  };

  return (
    <div className="h-full flex flex-col justify-between max-w-4xl mx-auto w-full px-4 py-4 md:py-6">
      {/* Top Quick Model Strip & Status Bar */}
      <div className="space-y-3">
        <div className="flex items-center gap-2 overflow-x-auto pb-1 no-scrollbar">
          <button
            type="button"
            onClick={() => setShowModelModal(true)}
            className="shrink-0 inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[var(--bg-surface)] border border-[#8B7CFF]/40 text-xs font-semibold text-[var(--text-primary)] hover:border-[#8B7CFF] cursor-pointer"
          >
            <Sparkles className="w-3.5 h-3.5 text-[#8B7CFF]" />
            <span className="max-w-[160px] truncate">{state.aiConfig.model || 'Model tanlash'}</span>
            <ChevronRight className="w-3.5 h-3.5 text-[var(--text-secondary)]" />
          </button>

          {quickModels
            .filter((m) => m !== state.aiConfig.model)
            .slice(0, 5)
            .map((modelId) => (
              <button
                key={modelId}
                type="button"
                onClick={() => {
                  updateAiConfig({ model: modelId });
                  showToast(`Model tanlandi: ${modelId}`, 'success');
                }}
                className="shrink-0 px-2.5 py-1.5 rounded-xl bg-[var(--bg-surface-low)] border border-[var(--outline-variant)] hover:border-[var(--outline)] text-xs text-[var(--text-secondary)] hover:text-[var(--text-primary)] transition-colors cursor-pointer"
              >
                {modelId}
              </button>
            ))}

          <button
            type="button"
            onClick={() => setShowModelModal(true)}
            className="shrink-0 px-2.5 py-1.5 rounded-xl text-xs font-medium text-[#38D3D8] hover:bg-[#38D3D8]/10 transition-colors cursor-pointer"
          >
            {strings.allModels}
          </button>
        </div>

        {/* Jarvis Status Strip */}
        <div className="flex flex-wrap items-center gap-2 text-[11px] font-mono-code">
          <button
            type="button"
            onClick={() => setRoute('SETTINGS')}
            className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg border cursor-pointer ${
              state.settings.wakeWordEnabled
                ? 'bg-[#2DD4BF]/10 border-[#2DD4BF]/35 text-[#2DD4BF]'
                : 'bg-[var(--bg-surface-low)] border-[var(--outline-variant)] text-[var(--text-secondary)]'
            }`}
          >
            <Radio className="w-3 h-3" />
            <span>{state.settings.wakeWordEnabled ? strings.statusWakeActive : strings.statusWakeOff}</span>
          </button>

          <button
            type="button"
            onClick={() => setRoute('VOICE')}
            className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-[var(--bg-surface-low)] border border-[var(--outline-variant)] text-[var(--text-secondary)] hover:text-[#38D3D8] hover:border-[#38D3D8]/40 cursor-pointer"
          >
            <Mic className="w-3 h-3 text-[#38D3D8]" />
            <span>{strings.statusMicReady}</span>
          </button>

          <button
            type="button"
            onClick={() => setRoute('AGENTS')}
            className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-[var(--bg-surface-low)] border border-[var(--outline-variant)] text-[var(--text-secondary)] hover:text-[#8B7CFF] hover:border-[#8B7CFF]/40 cursor-pointer"
          >
            <Bot className="w-3 h-3 text-[#8B7CFF]" />
            <span>{strings.statusAgentActive}</span>
          </button>
        </div>
      </div>

      {/* Center Hero Orb + Greeting */}
      <div className="flex-1 flex flex-col items-center justify-center text-center py-6 space-y-5">
        <JarvisOrb
          state={orbState}
          size={132}
          onClick={() => setRoute('VOICE')}
        />

        <div className="space-y-2 max-w-xl">
          <h1 className="font-display text-3xl md:text-4xl font-bold tracking-tight text-[var(--text-primary)]">
            {strings.homeHeadline}
          </h1>
          <p className="text-sm md:text-base text-[var(--text-secondary)] leading-relaxed">
            {strings.homeSubtitle}
          </p>
        </div>

        {!isConfigured && (
          <div className="w-full max-w-lg rounded-2xl bg-[#281318]/70 dark:bg-[#281318] border border-[#E09153]/45 p-3.5 flex items-center justify-between gap-3 text-left">
            <div className="flex items-start gap-2.5">
              <AlertTriangle className="w-5 h-5 text-[#E09153] shrink-0 mt-0.5" />
              <div>
                <div className="text-sm font-semibold text-[#F1F5FF]">{strings.setupApiBannerTitle}</div>
                <div className="text-xs text-[#8E9BB5]">{strings.setupApiBannerDesc}</div>
              </div>
            </div>
            <button
              type="button"
              onClick={() => setRoute('SETTINGS')}
              className="shrink-0 inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[#E09153] text-[#0B0E14] text-xs font-bold hover:brightness-110 cursor-pointer"
            >
              <Settings className="w-3.5 h-3.5" />
              <span>{strings.setupApiCta}</span>
            </button>
          </div>
        )}
      </div>

      {/* Bottom Suggestion Chips & Composer */}
      <div className="space-y-3 pb-1">
        <div className="flex items-center gap-2 overflow-x-auto pb-1 no-scrollbar">
          {suggestionChips.map((chip) => (
            <button
              key={chip.label}
              type="button"
              onClick={() => setInput(chip.prompt)}
              className="shrink-0 inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[var(--bg-surface-low)] hover:bg-[var(--bg-surface-mid)] border border-[var(--outline-variant)] hover:border-[#8B7CFF]/45 text-xs font-medium text-[var(--text-primary)] transition-colors cursor-pointer"
            >
              {chip.icon}
              <span>{chip.label}</span>
            </button>
          ))}
        </div>

        <ComposerCapsule
          value={input}
          onChange={setInput}
          attachments={attachments}
          onAddAttachments={(files) => setAttachments((prev) => [...prev, ...files])}
          onRemoveAttachment={(id) => setAttachments((prev) => prev.filter((a) => a.id !== id))}
          onSubmit={handleSubmit}
        />
      </div>

      {/* Model Picker Modal */}
      {showModelModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 backdrop-blur-sm p-4">
          <div className="w-full max-w-lg rounded-2xl bg-[var(--bg-surface)] border border-[var(--outline)] p-5 space-y-4 max-h-[82vh] flex flex-col">
            <div className="flex items-center justify-between">
              <h2 className="font-display text-lg font-bold">{strings.allModels}</h2>
              <button
                type="button"
                onClick={() => setShowModelModal(false)}
                className="p-1.5 rounded-lg hover:bg-[var(--bg-surface-mid)] cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="overflow-y-auto space-y-4 pr-1">
              {quickModels.length > 0 && (
                <div className="space-y-1.5">
                  <div className="text-xs font-mono-code uppercase text-[var(--text-secondary)]">
                    {strings.quickModels}
                  </div>
                  <div className="grid grid-cols-1 gap-1.5">
                    {quickModels.map((m) => (
                      <button
                        key={m}
                        type="button"
                        onClick={() => {
                          updateAiConfig({ model: m });
                          setShowModelModal(false);
                        }}
                        className={`flex items-center justify-between px-3 py-2 rounded-xl border text-left text-sm cursor-pointer ${
                          state.aiConfig.model === m
                            ? 'border-[#8B7CFF] bg-[#8B7CFF]/15 font-semibold'
                            : 'border-[var(--outline-variant)] bg-[var(--bg-surface-low)] hover:border-[var(--outline)]'
                        }`}
                      >
                        <span className="truncate">{m}</span>
                        {state.aiConfig.model === m && (
                          <span className="text-[11px] font-mono-code text-[#38D3D8]">ACTIVE</span>
                        )}
                      </button>
                    ))}
                  </div>
                </div>
              )}

              <div className="space-y-1.5">
                <div className="text-xs font-mono-code uppercase text-[var(--text-secondary)]">
                  {strings.presetsLabel}
                </div>
                <div className="grid grid-cols-2 gap-2">
                  {API_PRESETS.map((p) => (
                    <button
                      key={p.name}
                      type="button"
                      onClick={() => {
                        updateAiConfig({
                          baseUrl: p.baseUrl,
                          model: p.defaultModel,
                          providerType: p.providerType,
                        });
                        setShowModelModal(false);
                        showToast(`${p.name}: ${p.defaultModel}`, 'success');
                      }}
                      className="p-2.5 rounded-xl bg-[var(--bg-surface-low)] border border-[var(--outline-variant)] hover:border-[#38D3D8]/50 text-left cursor-pointer"
                    >
                      <div className="text-xs font-bold text-[var(--text-primary)]">{p.name}</div>
                      <div className="text-[11px] text-[var(--text-secondary)] truncate">{p.defaultModel}</div>
                    </button>
                  ))}
                </div>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
