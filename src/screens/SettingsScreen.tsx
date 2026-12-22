import React, { useMemo, useRef, useState } from 'react';
import {
  Bot,
  Check,
  Cpu,
  Database,
  Eye,
  EyeOff,
  Globe,
  KeyRound,
  LogOut,
  Palette,
  Plus,
  RefreshCw,
  Search,
  Shield,
  Trash2,
  Upload,
  Volume2,
  X,
} from 'lucide-react';
import {
  AppLanguage,
  DarkMode,
  SttProviderMode,
  ThemeStyle,
  VoiceProviderMode,
} from '../types/models';
import { useApp } from '../services/AppContext';
import {
  API_PRESETS,
  detectByKey,
  detectProviderType,
  maskApiKey,
} from '../domain/apiConfigPolicy';
import { displayBlockedLabel } from '../domain/blockedAppsPolicy';
import { inspectProviderCapabilities } from '../services/aiProvider';
import {
  GradientPrimaryButton,
  ObsidianCard,
  UserInitialsAvatar,
} from '../components/UzBrandComponents';

export const SettingsScreen: React.FC = () => {
  const {
    state,
    strings,
    updateAiConfig,
    updateSettings,
    updateSearchConfig,
    updateVoiceConfig,
    updateSttConfig,
    updateImageGenConfig,
    updateGitHubConfig,
    saveCapabilities,
    addModelProfile,
    toggleModelProfile,
    deleteModelProfile,
    addMemoryFact,
    deleteMemoryFact,
    addBlockedPackage,
    removeBlockedPackage,
    resetTokenUsage,
    updateUserProfile,
    signOutLocal,
    showToast,
  } = useApp();

  const [apiKeyInput, setApiKeyInput] = useState(state.aiConfig.apiKey);
  const [showApiKey, setShowApiKey] = useState(false);
  const [inspecting, setInspecting] = useState(false);
  const [showModelPicker, setShowModelPicker] = useState(false);
  const [modelSearch, setModelSearch] = useState('');
  const [newMemory, setNewMemory] = useState('');
  const [newBlocked, setNewBlocked] = useState('');

  // Fallback profile draft
  const [fbName, setFbName] = useState('');
  const [fbBase, setFbBase] = useState('https://openrouter.ai/api/v1');
  const [fbModel, setFbModel] = useState('');
  const [fbKey, setFbKey] = useState('');

  const avatarInputRef = useRef<HTMLInputElement | null>(null);
  const caps = state.capabilitiesCache[state.aiConfig.baseUrl];

  const filteredModels = useMemo(() => {
    const list = caps?.discoveredModels ?? [];
    const q = modelSearch.trim().toLowerCase();
    return q ? list.filter((m) => m.toLowerCase().includes(q)) : list;
  }, [caps, modelSearch]);

  const handleApiKeyChange = (val: string) => {
    setApiKeyInput(val);
    const detected = detectByKey(val);
    if (detected) {
      updateAiConfig({
        apiKey: val.trim(),
        baseUrl: detected.baseUrl,
        model: state.aiConfig.model || detected.defaultModel,
        providerType: detected.providerType,
      });
    } else {
      updateAiConfig({
        apiKey: val.trim(),
        providerType: detectProviderType(state.aiConfig.baseUrl, val.trim()),
      });
    }
  };

  const handleInspect = async () => {
    setInspecting(true);
    const result = await inspectProviderCapabilities({
      ...state.aiConfig,
      apiKey: apiKeyInput.trim() || state.aiConfig.apiKey,
    });
    saveCapabilities(result);
    setInspecting(false);
    if (result.error) {
      showToast(result.error, 'error');
    } else {
      showToast(`${result.discoveredModels.length} ta model topildi`, 'success');
      if (result.discoveredModels.length > 0) setShowModelPicker(true);
    }
  };

  const handleAvatarUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      updateUserProfile({ avatarDataUrl: String(reader.result ?? '') });
      showToast('Profil rasmi yangilandi', 'success');
    };
    reader.readAsDataURL(file);
  };

  const budgetPct =
    state.settings.tokenBudget > 0
      ? Math.min(100, Math.round((state.tokenUsage.totalTokens / state.settings.tokenBudget) * 100))
      : 0;

  return (
    <div className="max-w-4xl mx-auto px-4 py-6 space-y-6 pb-24">
      <h1 className="font-display text-2xl font-bold">{strings.settingsTitle}</h1>

      {/* Profile Section */}
      <ObsidianCard className="p-4 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3.5">
            <UserInitialsAvatar
              name={state.activeUser?.displayName ?? 'User'}
              avatarDataUrl={state.activeUser?.avatarDataUrl}
              size={52}
            />
            <div>
              <input
                value={state.activeUser?.displayName ?? ''}
                onChange={(e) => updateUserProfile({ displayName: e.target.value })}
                placeholder="Ismingiz"
                className="font-display font-bold text-base bg-transparent border-b border-transparent focus:border-[#8B7CFF] focus:outline-none"
              />
              <div className="text-xs text-[var(--text-secondary)]">
                {state.activeUser?.email || 'Mahalliy profil'}
              </div>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <input
              ref={avatarInputRef}
              type="file"
              accept="image/*"
              onChange={handleAvatarUpload}
              className="hidden"
            />
            <button
              type="button"
              onClick={() => avatarInputRef.current?.click()}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[var(--bg-surface-mid)] border border-[var(--outline-variant)] text-xs font-medium hover:border-[#8B7CFF] cursor-pointer"
            >
              <Upload className="w-3.5 h-3.5" />
              <span>Avatar</span>
            </button>
            <button
              type="button"
              onClick={signOutLocal}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[var(--danger-surface)] border border-[var(--danger-border)] text-[var(--danger-text)] text-xs font-medium cursor-pointer"
            >
              <LogOut className="w-3.5 h-3.5" />
              <span>{strings.signOut}</span>
            </button>
          </div>
        </div>
      </ObsidianCard>

      {/* AI Provider & Models */}
      <ObsidianCard className="p-5 space-y-4">
        <div className="flex items-center gap-2 font-display font-bold text-base">
          <KeyRound className="w-4 h-4 text-[#8B7CFF]" />
          <span>{strings.aiProviderSection}</span>
        </div>

        {/* Presets */}
        <div className="space-y-1.5">
          <div className="text-xs font-mono-code uppercase text-[var(--text-secondary)]">
            {strings.presetsLabel}
          </div>
          <div className="flex flex-wrap gap-2">
            {API_PRESETS.map((p) => {
              const active = state.aiConfig.baseUrl === p.baseUrl;
              return (
                <button
                  key={p.name}
                  type="button"
                  onClick={() =>
                    updateAiConfig({
                      baseUrl: p.baseUrl,
                      model: p.defaultModel,
                      providerType: p.providerType,
                    })
                  }
                  className={`px-3 py-1.5 rounded-xl text-xs font-semibold border transition-colors cursor-pointer ${
                    active
                      ? 'bg-[#8B7CFF]/20 border-[#8B7CFF] text-[var(--text-primary)]'
                      : 'bg-[var(--bg-surface)] border-[var(--outline-variant)] text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
                  }`}
                >
                  {p.name}
                </button>
              );
            })}
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">
              {strings.baseUrlLabel}
            </label>
            <input
              value={state.aiConfig.baseUrl}
              onChange={(e) =>
                updateAiConfig({
                  baseUrl: e.target.value,
                  providerType: detectProviderType(e.target.value, apiKeyInput),
                })
              }
              className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm font-mono-code focus:outline-none focus:border-[#8B7CFF]"
            />
          </div>

          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">
              {strings.modelLabel}
            </label>
            <input
              value={state.aiConfig.model}
              onChange={(e) => updateAiConfig({ model: e.target.value })}
              className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm font-mono-code focus:outline-none focus:border-[#8B7CFF]"
            />
          </div>
        </div>

        <div>
          <div className="flex items-center justify-between mb-1">
            <label className="text-xs text-[var(--text-secondary)]">{strings.apiKeyLabel}</label>
            {state.aiConfig.apiKey && (
              <span className="text-[11px] font-mono-code text-[#2DD4BF]">
                {maskApiKey(state.aiConfig.apiKey)}
              </span>
            )}
          </div>
          <div className="flex gap-2">
            <div className="relative flex-1">
              <input
                type={showApiKey ? 'text' : 'password'}
                value={apiKeyInput}
                onChange={(e) => handleApiKeyChange(e.target.value)}
                placeholder="sk-... / AIza... / gsk_... / sk-or-..."
                className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] pl-3 pr-10 py-2 text-sm font-mono-code focus:outline-none focus:border-[#8B7CFF]"
              />
              <button
                type="button"
                onClick={() => setShowApiKey((v) => !v)}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 text-[var(--text-secondary)] cursor-pointer"
              >
                {showApiKey ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
              </button>
            </div>
            {state.aiConfig.apiKey && (
              <button
                type="button"
                onClick={() => {
                  setApiKeyInput('');
                  updateAiConfig({ apiKey: '' });
                }}
                className="px-3 py-2 rounded-xl bg-[var(--danger-surface)] border border-[var(--danger-border)] text-[var(--danger-text)] text-xs font-semibold cursor-pointer"
              >
                {strings.delete}
              </button>
            )}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <GradientPrimaryButton onClick={handleInspect} disabled={inspecting}>
            <RefreshCw className={`w-4 h-4 ${inspecting ? 'animate-spin' : ''}`} />
            <span>{strings.inspectProvider}</span>
          </GradientPrimaryButton>

          {caps && caps.discoveredModels.length > 0 && (
            <button
              type="button"
              onClick={() => setShowModelPicker(true)}
              className="px-3.5 py-2.5 rounded-xl bg-[var(--bg-surface-mid)] border border-[var(--outline)] text-xs font-semibold cursor-pointer"
            >
              {strings.pickModel} ({caps.discoveredModels.length})
            </button>
          )}
        </div>

        {caps && !caps.error && (
          <div className="flex flex-wrap gap-2 text-[11px] font-mono-code pt-1">
            {[
              { label: 'Vision', ok: caps.supportsVision },
              { label: 'Tools', ok: caps.supportsToolCalling },
              { label: 'Images', ok: caps.supportsImageGeneration },
              { label: 'STT', ok: caps.supportsSpeechToText },
              { label: 'TTS', ok: caps.supportsTextToSpeech },
            ].map((cap) => (
              <span
                key={cap.label}
                className={`px-2 py-0.5 rounded-md border ${
                  cap.ok
                    ? 'bg-[#2DD4BF]/10 border-[#2DD4BF]/35 text-[#2DD4BF]'
                    : 'bg-[var(--bg-surface)] border-[var(--outline-variant)] text-[var(--text-tertiary)]'
                }`}
              >
                {cap.ok ? '✓' : '—'} {cap.label}
              </span>
            ))}
          </div>
        )}

        {/* Fallback Model Profiles */}
        <div className="pt-3 border-t border-[var(--outline-variant)] space-y-3">
          <div className="text-xs font-mono-code uppercase text-[var(--text-secondary)]">
            {strings.fallbackProfiles}
          </div>

          {state.modelProfiles.length > 0 && (
            <div className="space-y-2">
              {state.modelProfiles.map((p) => (
                <div
                  key={p.id}
                  className="flex items-center justify-between gap-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--outline-variant)] px-3 py-2 text-xs"
                >
                  <div className="min-w-0">
                    <div className="font-semibold truncate">{p.name || p.model}</div>
                    <div className="font-mono-code text-[11px] text-[var(--text-secondary)] truncate">
                      {p.model} • {p.baseUrl}
                    </div>
                  </div>
                  <div className="flex items-center gap-2 shrink-0">
                    <input
                      type="checkbox"
                      checked={p.enabled}
                      onChange={() => toggleModelProfile(p.id)}
                      className="accent-[#8B7CFF] cursor-pointer"
                    />
                    <button
                      type="button"
                      onClick={() => deleteModelProfile(p.id)}
                      className="p-1 text-[var(--text-secondary)] hover:text-[#FF5A67] cursor-pointer"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}

          <div className="grid grid-cols-1 sm:grid-cols-4 gap-2">
            <input
              placeholder="Nom (ixtiyoriy)"
              value={fbName}
              onChange={(e) => setFbName(e.target.value)}
              className="rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-2.5 py-1.5 text-xs"
            />
            <input
              placeholder="Base URL"
              value={fbBase}
              onChange={(e) => setFbBase(e.target.value)}
              className="rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-2.5 py-1.5 text-xs font-mono-code"
            />
            <input
              placeholder="Model ID"
              value={fbModel}
              onChange={(e) => setFbModel(e.target.value)}
              className="rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-2.5 py-1.5 text-xs font-mono-code"
            />
            <div className="flex gap-1.5">
              <input
                type="password"
                placeholder="Key (ixtiyoriy)"
                value={fbKey}
                onChange={(e) => setFbKey(e.target.value)}
                className="flex-1 min-w-0 rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-2.5 py-1.5 text-xs"
              />
              <button
                type="button"
                onClick={() => {
                  if (!fbModel.trim() || !fbBase.trim()) return;
                  addModelProfile({
                    name: fbName.trim() || fbModel.trim(),
                    baseUrl: fbBase.trim(),
                    model: fbModel.trim(),
                    apiKey: fbKey.trim(),
                    providerType: detectProviderType(fbBase, fbKey),
                    enabled: true,
                  });
                  setFbName('');
                  setFbModel('');
                  setFbKey('');
                  showToast('Zaxira model qo‘shildi', 'success');
                }}
                className="px-2.5 py-1.5 rounded-xl bg-[#8B7CFF] text-white text-xs font-semibold cursor-pointer"
                title={strings.addProfile}
              >
                <Plus className="w-4 h-4" />
              </button>
            </div>
          </div>
        </div>
      </ObsidianCard>

      {/* Token Usage & Budget */}
      <ObsidianCard className="p-5 space-y-3">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2 font-display font-bold text-base">
            <Cpu className="w-4 h-4 text-[#38D3D8]" />
            <span>{strings.tokenSection}</span>
          </div>
          <button
            type="button"
            onClick={resetTokenUsage}
            className="text-xs font-semibold text-[#FF7A85] hover:underline cursor-pointer"
          >
            {strings.tokenReset}
          </button>
        </div>

        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-center">
          {[
            { label: 'Total', val: state.tokenUsage.totalTokens.toLocaleString() },
            { label: 'Prompt', val: state.tokenUsage.promptTokens.toLocaleString() },
            { label: 'Completion', val: state.tokenUsage.completionTokens.toLocaleString() },
            { label: 'Requests', val: state.tokenUsage.requestCount.toLocaleString() },
          ].map((stat) => (
            <div key={stat.label} className="rounded-xl bg-[var(--bg-surface)] border border-[var(--outline-variant)] p-2.5">
              <div className="text-[11px] font-mono-code text-[var(--text-secondary)]">{stat.label}</div>
              <div className="text-base font-bold font-mono-code tabular-nums text-[var(--text-primary)]">{stat.val}</div>
            </div>
          ))}
        </div>

        {state.settings.tokenBudget > 0 && (
          <div className="space-y-1">
            <div className="flex justify-between text-xs font-mono-code text-[var(--text-secondary)]">
              <span>Budget: {state.settings.tokenBudget.toLocaleString()}</span>
              <span>{budgetPct}%</span>
            </div>
            <div className="h-2 rounded-full bg-[var(--bg-surface)] overflow-hidden">
              <div
                style={{ width: `${budgetPct}%` }}
                className="h-full bg-gradient-to-r from-[#8B7CFF] to-[#38D3D8]"
              />
            </div>
          </div>
        )}

        <div className="flex flex-wrap gap-2">
          {[
            { label: 'Unlimited', val: 0 },
            { label: '50K', val: 50_000 },
            { label: '200K', val: 200_000 },
            { label: '1M', val: 1_000_000 },
          ].map((opt) => (
            <button
              key={opt.label}
              type="button"
              onClick={() => updateSettings({ tokenBudget: opt.val })}
              className={`px-3 py-1 rounded-lg text-xs font-mono-code border cursor-pointer ${
                state.settings.tokenBudget === opt.val
                  ? 'border-[#38D3D8] bg-[#38D3D8]/15 text-[#38D3D8]'
                  : 'border-[var(--outline-variant)] bg-[var(--bg-surface)] text-[var(--text-secondary)]'
              }`}
            >
              {opt.label}
            </button>
          ))}
        </div>
      </ObsidianCard>

      {/* Voice (TTS), STT & Wake Word */}
      <ObsidianCard className="p-5 space-y-4">
        <div className="flex items-center gap-2 font-display font-bold text-base">
          <Volume2 className="w-4 h-4 text-[#E09153]" />
          <span>{strings.voiceSttSection}</span>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">TTS Provayder</label>
            <select
              value={state.voiceConfig.provider}
              onChange={(e) => updateVoiceConfig({ provider: e.target.value as VoiceProviderMode })}
              className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm"
            >
              <option value="AUTO">Auto (System Web Speech)</option>
              <option value="SYSTEM">Brauzer TTS</option>
              <option value="OPENAI_COMPAT">OpenAI /audio/speech</option>
              <option value="ELEVENLABS">ElevenLabs</option>
            </select>
          </div>
          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">STT Provayder</label>
            <select
              value={state.sttConfig.provider}
              onChange={(e) => updateSttConfig({ provider: e.target.value as SttProviderMode })}
              className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm"
            >
              <option value="AUTO">Auto (Web Speech API)</option>
              <option value="WEB_SPEECH">Brauzer Web Speech</option>
              <option value="CLOUD_WHISPER">Cloud Whisper (/audio/transcriptions)</option>
            </select>
          </div>
        </div>

        {(state.voiceConfig.provider === 'OPENAI_COMPAT' || state.voiceConfig.provider === 'ELEVENLABS') && (
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
            <input
              placeholder="TTS Voice / Voice ID"
              value={state.voiceConfig.ttsVoice}
              onChange={(e) => updateVoiceConfig({ ttsVoice: e.target.value })}
              className="rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-xs"
            />
            <input
              placeholder="TTS Model"
              value={state.voiceConfig.ttsModel}
              onChange={(e) => updateVoiceConfig({ ttsModel: e.target.value })}
              className="rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-xs"
            />
            <input
              type="password"
              placeholder="TTS API Key"
              value={state.voiceConfig.ttsApiKey}
              onChange={(e) => updateVoiceConfig({ ttsApiKey: e.target.value })}
              className="rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-xs"
            />
          </div>
        )}

        <label className="flex items-center justify-between pt-2 border-t border-[var(--outline-variant)] cursor-pointer">
          <div>
            <div className="text-sm font-medium">{strings.wakeWordSection}</div>
            <div className="text-xs text-[var(--text-secondary)]">
              Brauzerda &quot;Jarvis&quot; so‘zi aytilganda Live Ovoz rejimini ochadi
            </div>
          </div>
          <input
            type="checkbox"
            checked={state.settings.wakeWordEnabled}
            onChange={(e) => updateSettings({ wakeWordEnabled: e.target.checked })}
            className="w-4 h-4 accent-[#8B7CFF]"
          />
        </label>
      </ObsidianCard>

      {/* AI Long-Term Memory */}
      <ObsidianCard className="p-5 space-y-3">
        <div className="flex items-center gap-2 font-display font-bold text-base">
          <Database className="w-4 h-4 text-[#2DD4BF]" />
          <span>{strings.memorySection} ({state.memoryFacts.length})</span>
        </div>

        <div className="flex gap-2">
          <input
            value={newMemory}
            onChange={(e) => setNewMemory(e.target.value)}
            placeholder={strings.addMemoryPlaceholder}
            className="flex-1 rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm focus:outline-none focus:border-[#8B7CFF]"
          />
          <button
            type="button"
            onClick={() => {
              if (!newMemory.trim()) return;
              addMemoryFact(newMemory);
              setNewMemory('');
            }}
            className="px-4 py-2 rounded-xl bg-[#8B7CFF] text-white text-xs font-semibold cursor-pointer"
          >
            <Plus className="w-4 h-4" />
          </button>
        </div>

        {state.memoryFacts.length > 0 && (
          <div className="space-y-1.5">
            {state.memoryFacts.map((m) => (
              <div
                key={m.id}
                className="flex items-center justify-between gap-2 px-3 py-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--outline-variant)] text-xs"
              >
                <span>{m.content}</span>
                <button
                  type="button"
                  onClick={() => deleteMemoryFact(m.id)}
                  className="text-[var(--text-secondary)] hover:text-[#FF5A67] cursor-pointer"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                </button>
              </div>
            ))}
          </div>
        )}
      </ObsidianCard>

      {/* Appearance & Language */}
      <ObsidianCard className="p-5 space-y-4">
        <div className="flex items-center gap-2 font-display font-bold text-base">
          <Palette className="w-4 h-4 text-[#8B7CFF]" />
          <span>{strings.appearanceSection}</span>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">Til / Language</label>
            <select
              value={state.settings.language}
              onChange={(e) => updateSettings({ language: e.target.value as AppLanguage })}
              className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm"
            >
              <option value="UZ">O&apos;zbekcha</option>
              <option value="RU">Русский</option>
              <option value="EN">English</option>
              <option value="SYSTEM">Tizim / System</option>
            </select>
          </div>

          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">Rejim / Theme Mode</label>
            <select
              value={state.settings.darkMode}
              onChange={(e) => updateSettings({ darkMode: e.target.value as DarkMode })}
              className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm"
            >
              <option value="DARK">Obsidian Dark</option>
              <option value="LIGHT">Jarvis Light</option>
              <option value="SYSTEM">System</option>
            </select>
          </div>

          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">Rang uslubi / Accent</label>
            <select
              value={state.settings.themeStyle}
              onChange={(e) => updateSettings({ themeStyle: e.target.value as ThemeStyle })}
              className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm"
            >
              <option value="MONO">Obsidian Violet + Cyan</option>
              <option value="TEAL">Jarvis Cyan + Teal</option>
              <option value="DYNAMIC">Dynamic</option>
            </select>
          </div>
        </div>
      </ObsidianCard>

      {/* Search, Image Gen, GitHub & Feature Toggles */}
      <ObsidianCard className="p-5 space-y-4">
        <div className="flex items-center gap-2 font-display font-bold text-base">
          <Globe className="w-4 h-4 text-[#38D3D8]" />
          <span>{strings.toolsSearchSection}</span>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">
              Tavily Web Search API Key
            </label>
            <input
              type="password"
              value={state.searchConfig.tavilyApiKey}
              onChange={(e) =>
                updateSearchConfig({
                  tavilyApiKey: e.target.value,
                  provider: e.target.value.trim() ? 'TAVILY' : 'FALLBACK',
                })
              }
              placeholder="tvly-..."
              className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm font-mono-code"
            />
          </div>
          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">GitHub Username</label>
            <input
              value={state.githubConfig.defaultUsername}
              onChange={(e) => updateGitHubConfig({ defaultUsername: e.target.value })}
              placeholder="username"
              className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm"
            />
          </div>
          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">GitHub Personal Access Token</label>
            <input
              type="password"
              value={state.githubConfig.token}
              onChange={(e) => updateGitHubConfig({ token: e.target.value })}
              placeholder="ghp_..."
              className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm font-mono-code"
            />
          </div>
          <div>
            <label className="block text-xs text-[var(--text-secondary)] mb-1">Image Gen Model (DALL-E / Flux)</label>
            <input
              value={state.imageGenConfig.model}
              onChange={(e) => updateImageGenConfig({ model: e.target.value })}
              placeholder="dall-e-3"
              className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm font-mono-code"
            />
          </div>
        </div>

        <div className="space-y-2 pt-2 border-t border-[var(--outline-variant)]">
          <label className="flex items-center justify-between text-sm cursor-pointer">
            <span>Agent Tools (Hisob-kitob, Fayl, Rasm, Eslatma, URL)</span>
            <input
              type="checkbox"
              checked={state.settings.agentToolsEnabled}
              onChange={(e) => updateSettings({ agentToolsEnabled: e.target.checked })}
              className="w-4 h-4 accent-[#8B7CFF]"
            />
          </label>
          <label className="flex items-center justify-between text-sm cursor-pointer">
            <span>Kalitsiz Wikipedia / DuckDuckGo Web Search Fallback</span>
            <input
              type="checkbox"
              checked={state.settings.webSearchFallbackEnabled}
              onChange={(e) => updateSettings({ webSearchFallbackEnabled: e.target.checked })}
              className="w-4 h-4 accent-[#8B7CFF]"
            />
          </label>
        </div>
      </ObsidianCard>

      {/* Security & Blocked Apps */}
      <ObsidianCard className="p-5 space-y-3">
        <div className="flex items-center gap-2 font-display font-bold text-base">
          <Shield className="w-4 h-4 text-[#FF5A67]" />
          <span>{strings.securitySection}</span>
        </div>
        <p className="text-xs text-[var(--text-secondary)]">{strings.blockedAppNotice}</p>

        <div className="flex gap-2">
          <input
            value={newBlocked}
            onChange={(e) => setNewBlocked(e.target.value)}
            placeholder="Masalan: com.example.bank"
            className="flex-1 rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] px-3 py-2 text-sm font-mono-code"
          />
          <button
            type="button"
            onClick={() => {
              if (!newBlocked.trim()) return;
              addBlockedPackage(newBlocked);
              setNewBlocked('');
            }}
            className="px-4 py-2 rounded-xl bg-[#8B7CFF] text-white text-xs font-semibold cursor-pointer"
          >
            <Plus className="w-4 h-4" />
          </button>
        </div>

        <div className="flex flex-wrap gap-1.5 max-h-40 overflow-y-auto pt-1">
          {state.settings.blockedPackages.map((pkg) => (
            <span
              key={pkg}
              className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-[var(--danger-surface)] border border-[var(--danger-border)] text-[var(--danger-text)] text-xs"
            >
              <span>{displayBlockedLabel(pkg)}</span>
              <button
                type="button"
                onClick={() => removeBlockedPackage(pkg)}
                className="hover:opacity-75 cursor-pointer"
              >
                <X className="w-3 h-3" />
              </button>
            </span>
          ))}
        </div>
      </ObsidianCard>

      {/* Model Picker Modal */}
      {showModelPicker && caps && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 backdrop-blur-sm p-4">
          <div className="w-full max-w-lg rounded-2xl bg-[var(--bg-surface)] border border-[var(--outline)] p-5 space-y-4 max-h-[82vh] flex flex-col">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Bot className="w-4 h-4 text-[#8B7CFF]" />
                <h2 className="font-display font-bold text-base">{strings.pickModel}</h2>
              </div>
              <button
                type="button"
                onClick={() => setShowModelPicker(false)}
                className="p-1.5 rounded-lg hover:bg-[var(--bg-surface-mid)] cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="relative">
              <Search className="w-4 h-4 text-[var(--text-secondary)] absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                value={modelSearch}
                onChange={(e) => setModelSearch(e.target.value)}
                placeholder="Model qidirish..."
                className="w-full rounded-xl bg-[var(--bg-surface-low)] border border-[var(--outline)] pl-9 pr-3 py-2 text-sm focus:outline-none"
              />
            </div>

            <div className="overflow-y-auto space-y-1.5 pr-1">
              {filteredModels.map((m) => (
                <button
                  key={m}
                  type="button"
                  onClick={() => {
                    updateAiConfig({ model: m });
                    setShowModelPicker(false);
                    showToast(`Model tanlandi: ${m}`, 'success');
                  }}
                  className={`w-full flex items-center justify-between px-3 py-2 rounded-xl border text-left text-xs font-mono-code cursor-pointer ${
                    state.aiConfig.model === m
                      ? 'border-[#8B7CFF] bg-[#8B7CFF]/15 text-[var(--text-primary)]'
                      : 'border-[var(--outline-variant)] bg-[var(--bg-surface-low)] hover:border-[var(--outline)]'
                  }`}
                >
                  <span className="truncate">{m}</span>
                  {state.aiConfig.model === m && <Check className="w-3.5 h-3.5 text-[#38D3D8] shrink-0" />}
                </button>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
