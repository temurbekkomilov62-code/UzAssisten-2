import React, { useRef, useState } from 'react';
import {
  ArrowLeft,
  BellRing,
  Brain,
  Check,
  ChevronRight,
  Cpu,
  Database,
  Download,
  Edit3,
  Globe,
  KeyRound,
  MonitorSmartphone,
  Plus,
  RotateCcw,
  ShieldBan,
  Sparkles,
  Sun,
  Trash2,
  Upload,
  Volume2,
  X,
} from 'lucide-react';
import { UserInitialsAvatar } from '../components/BrandWidgets';
import { useApp } from '../context/AppContext';
import { ApiConfigPolicy } from '../domain/apiConfigPolicy';
import { BlockedAppsPolicy } from '../domain/blockedAppsPolicy';
import { AiClient } from '../services/aiClient';
import {
  generateDailyBriefing,
  syncMorningBriefingNotification,
} from '../services/dailyBriefingService';
import { requestAppNotificationPermission } from '../services/nativeBridge';
import { StorageService } from '../services/storage';
import type {
  AppLanguage,
  BriefingConfig,
  DarkMode,
  SttEngineMode,
  ThemeStyle,
  VoiceEngineMode,
} from '../types/models';

export const SettingsScreen: React.FC = () => {
  const {
    t,
    goBack,
    navigate,
    settings,
    updateSettings,
    aiConfig,
    extraModels,
    discoveredModels,
    tokenUsage,
    memoryFacts,
    currentUser,
  } = useApp();

  // AI Provider local draft
  const [baseUrl, setBaseUrl] = useState(aiConfig.baseUrl);
  const [apiKeyDraft, setApiKeyDraft] = useState('');
  const [model, setModel] = useState(aiConfig.model);
  const [testResult, setTestResult] = useState<{ ok: boolean; msg: string } | null>(null);
  const [isTesting, setIsTesting] = useState(false);

  // Extra fallback profile form
  const [showAddExtra, setShowAddExtra] = useState(false);
  const [extraName, setExtraName] = useState('');
  const [extraUrl, setExtraUrl] = useState('');
  const [extraModel, setExtraModel] = useState('');
  const [extraKey, setExtraKey] = useState('');

  // Voice & STT & Search & GitHub
  const voiceCfg = StorageService.getVoiceConfig();
  const sttCfg = StorageService.getSttConfig();
  const ghCfg = StorageService.getGitHubConfig();
  const searchCfg = StorageService.getSearchConfig();

  const [voiceMode, setVoiceMode] = useState<VoiceEngineMode>(voiceCfg.mode);
  const [elevenKey, setElevenKey] = useState('');
  const [elevenVoiceId, setElevenVoiceId] = useState(voiceCfg.elevenLabsVoiceId);
  const [ttsBaseUrl, setTtsBaseUrl] = useState(voiceCfg.ttsBaseUrl);
  const [ttsApiKey, setTtsApiKey] = useState('');
  const [ttsModel, setTtsModel] = useState(voiceCfg.ttsModel);
  const [ttsVoice, setTtsVoice] = useState(voiceCfg.ttsVoice);
  const [sttMode, setSttMode] = useState<SttEngineMode>(sttCfg.mode);

  const [tavilyDraft, setTavilyDraft] = useState('');
  const [ghTokenDraft, setGhTokenDraft] = useState('');
  const [ghUsername, setGhUsername] = useState(ghCfg.defaultUsername);

  // Memory & Blocked Apps
  const [newMemory, setNewMemory] = useState('');
  const [newBlockedPkg, setNewBlockedPkg] = useState('');
  const [showBlockedExpanded, setShowBlockedExpanded] = useState(false);

  // Profile Editor
  const [editingProfile, setEditingProfile] = useState(false);
  const [profileName, setProfileName] = useState(currentUser.name);
  const [profileAvatar, setProfileAvatar] = useState<string | undefined>(currentUser.avatarPath);
  const avatarInputRef = useRef<HTMLInputElement | null>(null);
  const backupInputRef = useRef<HTMLInputElement | null>(null);

  // Daily Briefing
  const [briefingCfg, setBriefingCfg] = useState<BriefingConfig>(() => StorageService.getBriefingConfig());
  const [briefingRunning, setBriefingRunning] = useState(false);

  const [savedBanner, setSavedBanner] = useState('');

  const flashSaved = (msg: string) => {
    setSavedBanner(msg);
    window.setTimeout(() => setSavedBanner(''), 2500);
  };

  const aiTraining = StorageService.getAiTraining();

  const handleExportBackup = () => {
    try {
      const { json } = StorageService.exportWorkspaceSnapshotJson();
      const blob = new Blob([json], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement('a');
      anchor.href = url;
      anchor.download = 'uzassistent-backup.json';
      anchor.click();
      URL.revokeObjectURL(url);
      flashSaved(t('backup_exported'));
    } catch {
      flashSaved(t('backup_import_error'));
    }
  };

  const handleImportBackupFile = async (file: File) => {
    try {
      const raw = await file.text();
      const meta = StorageService.importWorkspaceSnapshotJson(raw);
      flashSaved(t('backup_imported', meta.conversationsCount));
      window.setTimeout(() => window.location.reload(), 900);
    } catch {
      flashSaved(t('backup_import_error'));
    }
  };

  const handleSaveAi = () => {
    const nextCfg = {
      baseUrl: baseUrl.trim(),
      apiKey: apiKeyDraft.trim() ? apiKeyDraft.trim() : aiConfig.apiKey,
      model: model.trim(),
    };
    StorageService.saveAiConfig(nextCfg);
    setApiKeyDraft('');
    if (ApiConfigPolicy.isConfigUsable(nextCfg)) {
      flashSaved(
        `${t('status_saved')} — ${nextCfg.model} Discover, Spaces, Rasm va Fayl manzillariga avto-o‘qitildi`,
      );
    } else {
      flashSaved(t('status_saved'));
    }
  };

  const handleTestAi = async () => {
    setIsTesting(true);
    setTestResult(null);
    const effective = {
      baseUrl: baseUrl.trim(),
      apiKey: apiKeyDraft.trim() ? apiKeyDraft.trim() : aiConfig.apiKey,
      model: model.trim(),
    };
    const res = await AiClient.testAndDiscoverModels(effective);
    if (res.ok && ApiConfigPolicy.isConfigUsable(effective)) {
      StorageService.saveAiConfig(effective);
      setApiKeyDraft('');
    }
    setTestResult({ ok: res.ok, msg: res.message });
    setIsTesting(false);
  };

  const handlePickAvatar = async (files: FileList | null) => {
    const file = files?.[0];
    if (!file) return;
    const dataUrl = await new Promise<string>((res) => {
      const r = new FileReader();
      r.onloadend = () => res(String(r.result || ''));
      r.readAsDataURL(file);
    });
    setProfileAvatar(dataUrl);
  };

  const maskedKey = ApiConfigPolicy.maskApiKey(aiConfig.apiKey);
  const toolSupported = ApiConfigPolicy.supportsToolCalling(model, baseUrl);
  const isVerified = ApiConfigPolicy.isVerifiedUrl(baseUrl);

  return (
    <div className="flex flex-col h-full w-full bg-[var(--bg)]">
      {/* Header */}
      <header className="flex items-center justify-between px-4 py-3 border-b border-[var(--outline-variant)] bg-[var(--surface)]/80 backdrop-blur-md shrink-0">
        <div className="flex items-center gap-2 max-w-2xl mx-auto w-full">
          <button
            type="button"
            onClick={goBack}
            className="p-2 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <h1 className="font-display font-semibold text-xl">{t('settings')}</h1>
        </div>
      </header>

      <div className="flex-1 overflow-y-auto px-4 py-4">
        <div className="max-w-2xl mx-auto space-y-5 pb-12">
          {savedBanner && (
            <div className="px-4 py-2.5 rounded-2xl bg-[#2DD4BF]/15 border border-[#2DD4BF]/40 text-[#2DD4BF] text-xs font-semibold flex items-center gap-2">
              <Check className="w-4 h-4" />
              <span>{savedBanner}</span>
            </div>
          )}

          {/* User Profile Card */}
          <section className="rounded-3xl uz-soft-border p-4 flex items-center gap-3.5">
            <UserInitialsAvatar
              name={currentUser.name}
              avatarPath={currentUser.avatarPath}
              size={52}
              onClick={() => setEditingProfile(true)}
            />
            <div className="flex-1 min-w-0">
              <div className="font-display font-semibold text-base truncate">{currentUser.name}</div>
              <div className="text-xs text-[var(--text-secondary)] truncate">{currentUser.email}</div>
            </div>
            <button
              type="button"
              onClick={() => {
                setProfileName(currentUser.name);
                setProfileAvatar(currentUser.avatarPath);
                setEditingProfile(true);
              }}
              className="h-9 px-3.5 rounded-full border border-[var(--outline)] text-xs font-medium inline-flex items-center gap-1.5 hover:bg-[var(--surface-mid)] cursor-pointer"
            >
              <Edit3 className="w-3.5 h-3.5" />
              <span>{t('edit')}</span>
            </button>
          </section>

          {/* AI Provider Configuration */}
          <section className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3.5">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <KeyRound className="w-4 h-4 text-[#E09153]" />
                <h2 className="font-display font-semibold text-base">{t('settings_group_ai')}</h2>
              </div>
              {!isVerified && baseUrl.trim() && (
                <span className="text-[10px] px-2 py-0.5 rounded-full bg-[#E09153]/15 text-[#E09153]">
                  {ApiConfigPolicy.UNVERIFIED_BADGE}
                </span>
              )}
            </div>

            {/* Quick Presets */}
            <div className="flex flex-wrap gap-1.5">
              {ApiConfigPolicy.Presets.map((p) => {
                const active = baseUrl.toLowerCase().startsWith(p.baseUrl.toLowerCase());
                return (
                  <button
                    key={p.name}
                    type="button"
                    onClick={() => {
                      setBaseUrl(p.baseUrl);
                      setModel(p.recommendedModel);
                    }}
                    className={`px-3 py-1 rounded-full text-xs border cursor-pointer ${
                      active
                        ? 'bg-[var(--primary)] text-[var(--on-primary)] border-[var(--primary)] font-semibold'
                        : 'bg-[var(--surface-low)] border-[var(--outline-variant)] hover:border-[var(--outline)]'
                    }`}
                  >
                    {p.name}
                  </button>
                );
              })}
            </div>

            <div className="space-y-2.5">
              <label className="block text-xs text-[var(--text-secondary)]">
                Base URL
                <input
                  type="text"
                  value={baseUrl}
                  onChange={(e) => setBaseUrl(e.target.value)}
                  className="mt-1 w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] font-mono-code text-xs text-[var(--text-primary)] focus:outline-none"
                />
              </label>

              <label className="block text-xs text-[var(--text-secondary)]">
                Model ID
                <input
                  type="text"
                  value={model}
                  onChange={(e) => setModel(e.target.value)}
                  className="mt-1 w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] font-mono-code text-xs text-[var(--text-primary)] focus:outline-none"
                />
              </label>

              {!toolSupported && model.trim() && (
                <p className="text-[11px] text-[#E09153]">{ApiConfigPolicy.NO_TOOL_CALLING_WARNING}</p>
              )}

              <label className="block text-xs text-[var(--text-secondary)]">
                API Key {maskedKey && <span className="font-mono-code text-[#2DD4BF]">({maskedKey})</span>}
                {!maskedKey && (
                  <p className="mt-1 text-[11px] text-[#2DD4BF]">{t('api_key_empty_message')}</p>
                )}
                <div className="flex gap-2 mt-1">
                  <input
                    type="password"
                    value={apiKeyDraft}
                    onChange={(e) => setApiKeyDraft(e.target.value)}
                    placeholder={maskedKey || 'sk-...'}
                    className="flex-1 h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] font-mono-code text-xs text-[var(--text-primary)] focus:outline-none"
                  />
                  {aiConfig.apiKey && (
                    <button
                      type="button"
                      onClick={() => {
                        StorageService.saveAiConfig({ ...aiConfig, apiKey: '' });
                        flashSaved(t('delete'));
                      }}
                      className="px-3 rounded-xl bg-[#281318] border border-[#7A2D36] text-[#FF7A85] text-xs cursor-pointer"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  )}
                </div>
              </label>
            </div>

            <div className="flex flex-wrap gap-2 pt-1">
              <button
                type="button"
                onClick={handleSaveAi}
                className="h-10 px-5 rounded-full uz-primary-cta text-xs font-semibold cursor-pointer"
              >
                {t('save')}
              </button>
              <button
                type="button"
                disabled={isTesting}
                onClick={handleTestAi}
                className="h-10 px-4 rounded-full border border-[var(--outline)] bg-[var(--surface-low)] text-xs font-medium inline-flex items-center gap-1.5 hover:border-[var(--accent)] cursor-pointer"
              >
                <Sparkles className="w-3.5 h-3.5 text-[#38D3D8]" />
                <span>{isTesting ? 'Checking...' : t('test_connection')}</span>
              </button>
            </div>

            {testResult && (
              <div
                className={`text-xs px-3 py-2 rounded-xl border ${
                  testResult.ok
                    ? 'bg-[#2DD4BF]/10 border-[#2DD4BF]/40 text-[#2DD4BF]'
                    : 'bg-[#281318] border-[#7A2D36] text-[#FF7A85]'
                }`}
              >
                {testResult.msg}
              </div>
            )}

            {aiTraining && (
              <div className="rounded-2xl bg-[#38D3D8]/10 border border-[#38D3D8]/30 px-3.5 py-2.5 text-xs space-y-1">
                <div className="flex items-center justify-between gap-2 font-semibold text-[#38D3D8]">
                  <span>Avto-o‘qitilgan model: {aiTraining.model}</span>
                  <span className="font-mono-code text-[10px]">
                    {aiTraining.workflowsCount} Discover • {aiTraining.spacesCount} Spaces
                  </span>
                </div>
                <p className="text-[11px] text-[var(--text-secondary)] leading-relaxed">
                  Discover yo‘nalishlari, Spaces rollari hamda chat tepasidagi AI Rasm va Fayl yaratish
                  natijalari qayerga tushishi (Chat kartasi + brauzer Downloads jildi) avtomatik o‘rgatildi.
                </p>
              </div>
            )}

            {discoveredModels.length > 0 && (
              <div className="pt-1 space-y-1.5">
                <div className="text-xs text-[var(--text-secondary)]">Discovered models:</div>
                <div className="flex flex-wrap gap-1.5 max-h-28 overflow-y-auto">
                  {discoveredModels.slice(0, 16).map((m) => (
                    <button
                      key={m.id}
                      type="button"
                      onClick={() => setModel(m.id)}
                      className={`px-2.5 py-1 rounded-full font-mono-code text-[11px] border cursor-pointer ${
                        model === m.id
                          ? 'bg-[#38D3D8]/20 border-[#38D3D8] text-[#38D3D8]'
                          : 'bg-[var(--surface-low)] border-[var(--outline-variant)] text-[var(--text-secondary)]'
                      }`}
                    >
                      {m.id}
                    </button>
                  ))}
                </div>
              </div>
            )}

            {/* Fallback Model Profiles */}
            <div className="border-t border-[var(--outline-variant)] pt-3 space-y-2">
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold text-[var(--text-secondary)]">
                  Fallback Models ({extraModels.length})
                </span>
                <button
                  type="button"
                  onClick={() => setShowAddExtra((v) => !v)}
                  className="text-xs text-[#38D3D8] inline-flex items-center gap-1 cursor-pointer"
                >
                  <Plus className="w-3.5 h-3.5" />
                  <span>{t('add')}</span>
                </button>
              </div>
              {extraModels.map((p) => (
                <div
                  key={p.id}
                  className="flex items-center justify-between gap-2 px-3 py-2 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
                >
                  <div className="min-w-0">
                    <div className="font-semibold truncate">{p.name}</div>
                    <div className="font-mono-code text-[11px] text-[var(--text-secondary)] truncate">
                      {p.model}
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() =>
                      StorageService.saveExtraModels(extraModels.filter((x) => x.id !== p.id))
                    }
                    className="p-1.5 text-[var(--text-secondary)] hover:text-[#FF5A67] cursor-pointer"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                </div>
              ))}
              {showAddExtra && (
                <div className="p-3 rounded-2xl bg-[var(--surface-low)] border border-[var(--outline)] space-y-2">
                  <input
                    type="text"
                    placeholder="Profile name"
                    value={extraName}
                    onChange={(e) => setExtraName(e.target.value)}
                    className="w-full h-9 px-3 rounded-lg bg-[var(--surface)] border border-[var(--outline-variant)] text-xs"
                  />
                  <input
                    type="text"
                    placeholder="Base URL"
                    value={extraUrl}
                    onChange={(e) => setExtraUrl(e.target.value)}
                    className="w-full h-9 px-3 rounded-lg bg-[var(--surface)] border border-[var(--outline-variant)] text-xs font-mono-code"
                  />
                  <input
                    type="text"
                    placeholder="Model ID"
                    value={extraModel}
                    onChange={(e) => setExtraModel(e.target.value)}
                    className="w-full h-9 px-3 rounded-lg bg-[var(--surface)] border border-[var(--outline-variant)] text-xs font-mono-code"
                  />
                  <input
                    type="password"
                    placeholder="API Key (optional)"
                    value={extraKey}
                    onChange={(e) => setExtraKey(e.target.value)}
                    className="w-full h-9 px-3 rounded-lg bg-[var(--surface)] border border-[var(--outline-variant)] text-xs font-mono-code"
                  />
                  <button
                    type="button"
                    onClick={() => {
                      if (!extraUrl.trim() || !extraModel.trim()) return;
                      StorageService.saveExtraModels([
                        ...extraModels,
                        {
                          id: crypto.randomUUID(),
                          name: extraName.trim() || extraModel.trim(),
                          baseUrl: extraUrl.trim(),
                          model: extraModel.trim(),
                          apiKey: extraKey.trim(),
                        },
                      ]);
                      setExtraName('');
                      setExtraUrl('');
                      setExtraModel('');
                      setExtraKey('');
                      setShowAddExtra(false);
                    }}
                    className="h-9 px-4 rounded-full uz-primary-cta text-xs font-semibold cursor-pointer"
                  >
                    {t('save')}
                  </button>
                </div>
              )}
            </div>
          </section>

          {/* Token Control Dashboard */}
          <section className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Database className="w-4 h-4 text-[#8B7CFF]" />
                <h2 className="font-display font-semibold text-base">{t('token_sheet_title')}</h2>
              </div>
              <button
                type="button"
                onClick={() => StorageService.resetTokenUsage()}
                className="text-xs text-[var(--text-secondary)] hover:text-[#FF5A67] inline-flex items-center gap-1 cursor-pointer"
              >
                <RotateCcw className="w-3.5 h-3.5" />
                <span>Reset</span>
              </button>
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
              <StatTile label={t('token_total_label')} value={tokenUsage.totalTokens.toLocaleString()} />
              <StatTile label={t('token_prompt_label')} value={tokenUsage.promptTokens.toLocaleString()} />
              <StatTile label={t('token_completion_label')} value={tokenUsage.completionTokens.toLocaleString()} />
              <StatTile label={t('token_requests_label')} value={tokenUsage.requestCount.toLocaleString()} />
            </div>
            <div className="flex flex-wrap items-center gap-2 pt-1">
              {[0, 50_000, 200_000, 1_000_000].map((limit) => (
                <button
                  key={limit}
                  type="button"
                  onClick={() => StorageService.setTokenBudget(limit)}
                  className={`px-3 py-1 rounded-full text-xs border cursor-pointer ${
                    tokenUsage.tokenBudget === limit
                      ? 'bg-[#8B7CFF] text-white border-[#8B7CFF]'
                      : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                  }`}
                >
                  {limit === 0 ? 'Unlimited' : `${limit / 1000}K`}
                </button>
              ))}
            </div>
            {tokenUsage.tokenBudget > 0 && (
              <div className="w-full h-2 rounded-full bg-[var(--surface-high)] overflow-hidden">
                <div
                  className={`h-full ${tokenUsage.totalTokens >= tokenUsage.tokenBudget ? 'bg-[#FF5A67]' : 'bg-[#8B7CFF]'}`}
                  style={{
                    width: `${Math.min(100, (tokenUsage.totalTokens / tokenUsage.tokenBudget) * 100)}%`,
                  }}
                />
              </div>
            )}
          </section>

          {/* Voice & STT Configuration */}
          <section className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
            <div className="flex items-center gap-2">
              <Volume2 className="w-4 h-4 text-[#38D3D8]" />
              <h2 className="font-display font-semibold text-base">{t('voice_settings_title')}</h2>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {(['AUTO', 'SYSTEM', 'ELEVENLABS', 'OPENAI_COMPAT'] as VoiceEngineMode[]).map((m) => (
                <button
                  key={m}
                  type="button"
                  onClick={() => setVoiceMode(m)}
                  className={`px-3 py-1 rounded-full text-xs border cursor-pointer ${
                    voiceMode === m
                      ? 'bg-[var(--primary)] text-[var(--on-primary)] border-[var(--primary)]'
                      : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                  }`}
                >
                  {m}
                </button>
              ))}
            </div>
            <div className="grid sm:grid-cols-2 gap-2.5">
              <input
                type="password"
                placeholder={`ElevenLabs Key (${ApiConfigPolicy.maskApiKey(voiceCfg.elevenLabsApiKey) || 'empty'})`}
                value={elevenKey}
                onChange={(e) => setElevenKey(e.target.value)}
                className="h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
              />
              <input
                type="text"
                placeholder="ElevenLabs Voice ID"
                value={elevenVoiceId}
                onChange={(e) => setElevenVoiceId(e.target.value)}
                className="h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
              />
              <input
                type="text"
                placeholder="OpenAI TTS Base URL"
                value={ttsBaseUrl}
                onChange={(e) => setTtsBaseUrl(e.target.value)}
                className="h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
              />
              <input
                type="password"
                placeholder={`OpenAI TTS Key (${ApiConfigPolicy.maskApiKey(voiceCfg.ttsApiKey) || 'empty'})`}
                value={ttsApiKey}
                onChange={(e) => setTtsApiKey(e.target.value)}
                className="h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
              />
            </div>
            <button
              type="button"
              onClick={() => {
                StorageService.saveVoiceConfig({
                  mode: voiceMode,
                  elevenLabsApiKey: elevenKey.trim() || voiceCfg.elevenLabsApiKey,
                  elevenLabsVoiceId: elevenVoiceId.trim() || voiceCfg.elevenLabsVoiceId,
                  ttsBaseUrl: ttsBaseUrl.trim() || voiceCfg.ttsBaseUrl,
                  ttsApiKey: ttsApiKey.trim() || voiceCfg.ttsApiKey,
                  ttsModel,
                  ttsVoice,
                });
                StorageService.saveSttConfig({ ...sttCfg, mode: sttMode });
                setElevenKey('');
                setTtsApiKey('');
                flashSaved(t('status_saved'));
              }}
              className="h-9 px-4 rounded-full uz-primary-cta text-xs font-semibold cursor-pointer"
            >
              {t('save')}
            </button>
          </section>

          {/* Search & GitHub Keys */}
          <section className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
            <div className="flex items-center gap-2">
              <Globe className="w-4 h-4 text-[#2DD4BF]" />
              <h2 className="font-display font-semibold text-base">Tavily Search & GitHub</h2>
            </div>
            <div className="grid sm:grid-cols-2 gap-2.5">
              <input
                type="password"
                placeholder={`Tavily API Key (${ApiConfigPolicy.maskApiKey(searchCfg.tavilyApiKey) || 'optional'})`}
                value={tavilyDraft}
                onChange={(e) => setTavilyDraft(e.target.value)}
                className="h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
              />
              <input
                type="password"
                placeholder={`GitHub Token (${ApiConfigPolicy.maskApiKey(ghCfg.token) || 'optional'})`}
                value={ghTokenDraft}
                onChange={(e) => setGhTokenDraft(e.target.value)}
                className="h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
              />
              <input
                type="text"
                placeholder="GitHub Default Username"
                value={ghUsername}
                onChange={(e) => setGhUsername(e.target.value)}
                className="h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code sm:col-span-2"
              />
            </div>
            <button
              type="button"
              onClick={() => {
                StorageService.saveSearchConfig({
                  tavilyApiKey: tavilyDraft.trim() || searchCfg.tavilyApiKey,
                });
                StorageService.saveGitHubConfig({
                  token: ghTokenDraft.trim() || ghCfg.token,
                  defaultUsername: ghUsername.trim(),
                });
                setTavilyDraft('');
                setGhTokenDraft('');
                flashSaved(t('status_saved'));
              }}
              className="h-9 px-4 rounded-full border border-[var(--outline)] text-xs font-semibold hover:bg-[var(--surface-mid)] cursor-pointer"
            >
              {t('save')}
            </button>
          </section>

          {/* Backup (JSON) */}
          <section className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
            <div className="flex items-center gap-2">
              <Database className="w-4 h-4 text-[#38D3D8]" />
              <h2 className="font-display font-semibold text-base">{t('backup_title')}</h2>
            </div>
            <p className="text-xs text-[var(--text-secondary)]">{t('backup_note')}</p>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={handleExportBackup}
                className="h-10 px-4 rounded-full uz-primary-cta text-xs font-semibold inline-flex items-center gap-1.5 cursor-pointer"
              >
                <Download className="w-4 h-4" />
                <span>{t('backup_export')}</span>
              </button>
              <button
                type="button"
                onClick={() => backupInputRef.current?.click()}
                className="h-10 px-4 rounded-full border border-[var(--outline)] text-xs font-semibold inline-flex items-center gap-1.5 hover:bg-[var(--surface-mid)] cursor-pointer"
              >
                <Upload className="w-4 h-4" />
                <span>{t('backup_import')}</span>
              </button>
              <input
                ref={backupInputRef}
                type="file"
                accept="application/json,.json"
                className="hidden"
                onChange={(e) => {
                  const file = e.target.files?.[0];
                  e.target.value = '';
                  if (file) void handleImportBackupFile(file);
                }}
              />
            </div>
          </section>

          {/* AI Memory Facts */}
          <section className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
            <div className="flex items-center gap-2">
              <Brain className="w-4 h-4 text-[#8B7CFF]" />
              <h2 className="font-display font-semibold text-base">
                AI Memory ({memoryFacts.length})
              </h2>
            </div>
            <div className="flex gap-2">
              <input
                type="text"
                value={newMemory}
                onChange={(e) => setNewMemory(e.target.value)}
                placeholder="Yangi fakt qo'shish..."
                className="flex-1 h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs focus:outline-none"
              />
              <button
                type="button"
                onClick={() => {
                  if (!newMemory.trim()) return;
                  StorageService.addMemoryFact(newMemory.trim());
                  setNewMemory('');
                }}
                className="h-10 px-4 rounded-xl uz-primary-cta text-xs font-semibold cursor-pointer"
              >
                {t('add')}
              </button>
            </div>
            <div className="space-y-1.5 max-h-40 overflow-y-auto">
              {memoryFacts.map((m) => (
                <div
                  key={m.id}
                  className="flex items-center justify-between gap-2 px-3 py-2 rounded-xl bg-[var(--surface-low)] text-xs"
                >
                  <span className="truncate">{m.content}</span>
                  <button
                    type="button"
                    onClick={() => StorageService.deleteMemoryFact(m.id)}
                    className="text-[var(--text-secondary)] hover:text-[#FF5A67] cursor-pointer"
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                </div>
              ))}
            </div>
          </section>

          {/* App Settings & Appearance */}
          <section className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
            <h2 className="font-display font-semibold text-base">{t('settings_group_app')}</h2>

            {/* Language */}
            <div className="flex items-center justify-between gap-2">
              <span className="text-sm">{t('language')}</span>
              <div className="flex gap-1">
                {(['SYSTEM', 'UZ', 'RU', 'EN'] as AppLanguage[]).map((l) => (
                  <button
                    key={l}
                    type="button"
                    onClick={() => updateSettings({ language: l })}
                    className={`px-2.5 py-1 rounded-full text-xs border cursor-pointer ${
                      settings.language === l
                        ? 'bg-[var(--primary)] text-[var(--on-primary)] border-[var(--primary)]'
                        : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                    }`}
                  >
                    {l}
                  </button>
                ))}
              </div>
            </div>

            {/* Response language */}
            <div className="flex items-center justify-between gap-2">
              <span className="text-sm">{t('response_language')}</span>
              <div className="flex gap-1">
                {(['AUTO', 'UZ', 'RU', 'EN'] as const).map((l) => (
                  <button
                    key={l}
                    type="button"
                    onClick={() => updateSettings({ responseLanguage: l })}
                    className={`px-2.5 py-1 rounded-full text-xs border cursor-pointer ${
                      (settings.responseLanguage || 'AUTO') === l
                        ? 'bg-[var(--primary)] text-[var(--on-primary)] border-[var(--primary)]'
                        : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                    }`}
                  >
                    {l}
                  </button>
                ))}
              </div>
            </div>

            {/* Dark Mode */}
            <div className="flex items-center justify-between gap-2">
              <span className="text-sm">{t('theme_mode')}</span>
              <div className="flex gap-1">
                {(['DARK', 'LIGHT', 'SYSTEM'] as DarkMode[]).map((d) => (
                  <button
                    key={d}
                    type="button"
                    onClick={() => updateSettings({ darkMode: d })}
                    className={`px-2.5 py-1 rounded-full text-xs border cursor-pointer ${
                      settings.darkMode === d
                        ? 'bg-[var(--primary)] text-[var(--on-primary)] border-[var(--primary)]'
                        : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                    }`}
                  >
                    {d}
                  </button>
                ))}
              </div>
            </div>

            {/* Theme Style */}
            <div className="flex items-center justify-between gap-2">
              <span className="text-sm">{t('theme_style')}</span>
              <div className="flex gap-1">
                {(['MONO', 'TEAL'] as ThemeStyle[]).map((st) => (
                  <button
                    key={st}
                    type="button"
                    onClick={() => updateSettings({ themeStyle: st })}
                    className={`px-2.5 py-1 rounded-full text-xs border cursor-pointer ${
                      settings.themeStyle === st
                        ? 'bg-[#8B7CFF] text-white border-[#8B7CFF]'
                        : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                    }`}
                  >
                    {st === 'MONO' ? 'Obsidian' : 'Teal'}
                  </button>
                ))}
              </div>
            </div>

            <ToggleRow
              label={t('agent_tools_label')}
              checked={settings.agentToolsEnabled}
              onChange={(v) => updateSettings({ agentToolsEnabled: v })}
            />
            <ToggleRow
              label={t('web_search_fallback')}
              checked={settings.webSearchFallbackEnabled}
              onChange={(v) => updateSettings({ webSearchFallbackEnabled: v })}
            />
            <ToggleRow
              label={t('stream_animations')}
              checked={settings.streamAnimationsEnabled}
              onChange={(v) => updateSettings({ streamAnimationsEnabled: v })}
            />
            <ToggleRow
              label="Chatda javoblarni jumlama-jumla ovozda o‘qish"
              checked={settings.autoSpeakReplies}
              onChange={(v) => updateSettings({ autoSpeakReplies: v })}
            />
            <ToggleRow
              label="Jamoa rejimi (Multi-Agent: Kontekst → Reja → Javob)"
              checked={settings.multiAgentEnabled}
              onChange={(v) => updateSettings({ multiAgentEnabled: v })}
            />

            <button
              type="button"
              onClick={() => navigate('connected_apps')}
              className="w-full pt-2 flex items-center justify-between text-sm hover:text-[var(--accent)] cursor-pointer"
            >
              <span className="inline-flex items-center gap-2">
                <MonitorSmartphone className="w-4 h-4 text-[#38D3D8]" />
                <span>{t('nav_connected_apps')}</span>
              </span>
              <ChevronRight className="w-4 h-4" />
            </button>
          </section>

          {/* Morning Smart Briefing Card */}
          <section className="rounded-3xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 space-y-3">
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <Sun className="w-4 h-4 text-[#E09153]" />
                <h2 className="font-display font-semibold text-base">Ertalabki Aqlli Brifing</h2>
              </div>
              <button
                type="button"
                onClick={async () => {
                  const granted = await requestAppNotificationPermission();
                  await syncMorningBriefingNotification(briefingCfg);
                  flashSaved(granted ? 'Bildirishnomalar yoqildi' : 'Sozlandi');
                }}
                className="h-8 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs inline-flex items-center gap-1.5 cursor-pointer"
              >
                <BellRing className="w-3.5 h-3.5 text-[#38D3D8]" />
                <span>Bildirishnoma</span>
              </button>
            </div>
            <p className="text-xs text-[var(--text-secondary)]">
              Har kuni ertalab Google Calendar, Gmail, rejalar va ob-havodan qisqa xulosa tayyorlaydi.
            </p>
            <ToggleRow
              label="Ertalabki brifingni yoqish"
              checked={briefingCfg.enabled}
              onChange={(v) => {
                const next = { ...briefingCfg, enabled: v };
                setBriefingCfg(next);
                StorageService.saveBriefingConfig(next);
                void syncMorningBriefingNotification(next);
              }}
            />
            <ToggleRow
              label="Qisqa yangiliklar qo‘shish"
              checked={briefingCfg.includeNews}
              onChange={(v) => {
                const next = { ...briefingCfg, includeNews: v };
                setBriefingCfg(next);
                StorageService.saveBriefingConfig(next);
              }}
            />
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
              <div>
                <label className="block text-[11px] text-[var(--text-secondary)] mb-1">Vaqt (HH:MM)</label>
                <input
                  type="time"
                  value={`${String(briefingCfg.hour).padStart(2, '0')}:${String(briefingCfg.minute).padStart(2, '0')}`}
                  onChange={(e) => {
                    const [h, m] = e.target.value.split(':').map(Number);
                    if (Number.isFinite(h) && Number.isFinite(m)) {
                      const next = { ...briefingCfg, hour: h, minute: m };
                      setBriefingCfg(next);
                      StorageService.saveBriefingConfig(next);
                      void syncMorningBriefingNotification(next);
                    }
                  }}
                  className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs font-mono-code"
                />
              </div>
              <div>
                <label className="block text-[11px] text-[var(--text-secondary)] mb-1">Shahar (ob-havo)</label>
                <input
                  type="text"
                  value={briefingCfg.city}
                  onChange={(e) => {
                    const next = { ...briefingCfg, city: e.target.value };
                    setBriefingCfg(next);
                    StorageService.saveBriefingConfig(next);
                  }}
                  placeholder="Tashkent"
                  className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] text-xs"
                />
              </div>
            </div>
            <button
              type="button"
              disabled={briefingRunning}
              onClick={async () => {
                setBriefingRunning(true);
                try {
                  const res = await generateDailyBriefing(
                    settings.language === 'RU' ? 'RU' : settings.language === 'EN' ? 'EN' : 'UZ',
                  );
                  setBriefingCfg(res);
                  flashSaved('Kunlik brifing yangilandi');
                } finally {
                  setBriefingRunning(false);
                }
              }}
              className="h-9 px-4 rounded-full border border-[var(--outline)] text-xs font-semibold hover:bg-[var(--surface-mid)] cursor-pointer disabled:opacity-50"
            >
              {briefingRunning ? 'Tayyorlanmoqda...' : 'Hozir brifing tuzish'}
            </button>
          </section>

          {/* Blocked Banking Apps Policy Card */}
          <section className="rounded-3xl bg-[var(--surface)] border border-[#7A2D36] p-4 space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 text-[#FF7A85]">
                <ShieldBan className="w-4 h-4" />
                <h2 className="font-display font-semibold text-base">
                  {t('blocked_apps_title')} ({settings.blockedApps.length})
                </h2>
              </div>
              <button
                type="button"
                onClick={() =>
                  updateSettings({ blockedApps: [...BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES] })
                }
                className="text-xs text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
              >
                Reset Defaults
              </button>
            </div>
            <p className="text-xs text-[var(--text-secondary)]">{t('blocked_apps_desc')}</p>

            <div className="flex gap-2">
              <input
                type="text"
                value={newBlockedPkg}
                onChange={(e) => setNewBlockedPkg(e.target.value)}
                placeholder="uz.example.bank"
                className="flex-1 h-9 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] font-mono-code text-xs"
              />
              <button
                type="button"
                onClick={() => {
                  const pkg = newBlockedPkg.trim();
                  if (!pkg || settings.blockedApps.includes(pkg)) return;
                  updateSettings({ blockedApps: [pkg, ...settings.blockedApps] });
                  setNewBlockedPkg('');
                }}
                className="h-9 px-3.5 rounded-xl bg-[#4A232B] text-[#F6DFE3] text-xs font-semibold cursor-pointer"
              >
                {t('add')}
              </button>
            </div>

            <button
              type="button"
              onClick={() => setShowBlockedExpanded((v) => !v)}
              className="text-xs text-[#FF7A85] hover:underline cursor-pointer"
            >
              {showBlockedExpanded ? 'Hide packages' : `Show all (${settings.blockedApps.length})`}
            </button>

            {showBlockedExpanded && (
              <div className="flex flex-wrap gap-1.5 max-h-40 overflow-y-auto pt-1">
                {settings.blockedApps.map((pkg) => (
                  <span
                    key={pkg}
                    className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-[#281318] border border-[#7A2D36] font-mono-code text-[10px] text-[#FF7A85]"
                  >
                    {pkg}
                    <button
                      type="button"
                      onClick={() =>
                        updateSettings({
                          blockedApps: settings.blockedApps.filter((x) => x !== pkg),
                        })
                      }
                      className="cursor-pointer"
                    >
                      <X className="w-3 h-3" />
                    </button>
                  </span>
                ))}
              </div>
            )}
          </section>

          <div className="text-center text-xs text-[var(--text-secondary)]">
            {t('settings_about_title')}: UzAssistent Web v0.1.0
          </div>
        </div>
      </div>

      {/* Edit Profile Modal */}
      {editingProfile && (
        <div
          className="fixed inset-0 z-50 bg-black/60 flex items-center justify-center p-4"
          onClick={() => setEditingProfile(false)}
        >
          <div
            className="w-full max-w-sm rounded-3xl bg-[var(--surface)] border border-[var(--outline)] p-5 space-y-4"
            onClick={(e) => e.stopPropagation()}
          >
            <h3 className="font-display font-semibold text-base">Profilni tahrirlash</h3>
            <div className="flex items-center gap-3">
              <UserInitialsAvatar name={profileName} avatarPath={profileAvatar} size={54} />
              <input
                ref={avatarInputRef}
                type="file"
                accept="image/*"
                className="hidden"
                onChange={(e) => handlePickAvatar(e.target.files)}
              />
              <button
                type="button"
                onClick={() => avatarInputRef.current?.click()}
                className="h-9 px-3 rounded-full border border-[var(--outline)] text-xs inline-flex items-center gap-1.5 cursor-pointer"
              >
                <Upload className="w-3.5 h-3.5" />
                <span>Rasm yuklash</span>
              </button>
            </div>
            <input
              type="text"
              value={profileName}
              onChange={(e) => setProfileName(e.target.value)}
              placeholder="Ism"
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] text-sm"
            />
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setEditingProfile(false)}
                className="px-4 py-2 rounded-full text-sm cursor-pointer"
              >
                {t('cancel')}
              </button>
              <button
                type="button"
                onClick={() => {
                  StorageService.updateActiveUser(profileName, profileAvatar);
                  setEditingProfile(false);
                  flashSaved(t('status_saved'));
                }}
                className="px-4 py-2 rounded-full uz-primary-cta text-sm font-semibold cursor-pointer"
              >
                {t('save')}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

const StatTile: React.FC<{ label: string; value: string }> = ({ label, value }) => (
  <div className="rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] p-2.5">
    <div className="text-[11px] text-[var(--text-secondary)] truncate">{label}</div>
    <div className="font-mono-code font-semibold text-sm mt-0.5">{value}</div>
  </div>
);

const ToggleRow: React.FC<{
  label: string;
  checked: boolean;
  onChange: (v: boolean) => void;
}> = ({ label, checked, onChange }) => (
  <label className="flex items-center justify-between gap-3 py-1 cursor-pointer">
    <span className="text-sm">{label}</span>
    <input
      type="checkbox"
      checked={checked}
      onChange={(e) => onChange(e.target.checked)}
      className="w-5 h-5 accent-[#38D3D8] cursor-pointer"
    />
  </label>
);
