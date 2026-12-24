import React, { useState } from 'react';
import {
  ArrowLeft,
  Check,
  Grid,
  Play,
  Plus,
  Search,
  Send,
  ShieldAlert,
  Sparkles,
  Trash2,
  X,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { BlockedAppsPolicy } from '../domain/blockedAppsPolicy';
import { DangerousActionPolicy } from '../domain/dangerousActionPolicy';
import {
  AppActionPayload,
  executeWebAppAction,
  getAllPhoneApps,
} from '../services/phoneAppsCatalog';
import { StorageService } from '../services/storage';
import type { PhoneAppActionKind, PhoneAppEntry } from '../types/models';

export const ConnectedAppsScreen: React.FC = () => {
  const { t, goBack, navigate, settings, updateSettings } = useApp();

  const [search, setSearch] = useState('');
  const [onlyConnected, setOnlyConnected] = useState(false);
  const [taskApp, setTaskApp] = useState<PhoneAppEntry | null>(null);
  const [selectedAction, setSelectedAction] = useState<PhoneAppActionKind>('open');
  const [target, setTarget] = useState('');
  const [title, setTitle] = useState('');
  const [text, setText] = useState('');
  const [toastMsg, setToastMsg] = useState('');
  const [pendingDanger, setPendingDanger] = useState<AppActionPayload | null>(null);
  const [showAddCustom, setShowAddCustom] = useState(false);
  const [customLabel, setCustomLabel] = useState('');
  const [customUrl, setCustomUrl] = useState('');
  const [customPkg, setCustomPkg] = useState('');

  const allApps = getAllPhoneApps();
  const connectedSet = new Set(settings.connectedApps);

  const filtered = allApps.filter((app) => {
    const matchesSearch =
      !search.trim() ||
      app.label.toLowerCase().includes(search.toLowerCase()) ||
      app.packageName.toLowerCase().includes(search.toLowerCase());
    const isConn = connectedSet.has(app.packageName);
    return matchesSearch && (!onlyConnected || isConn);
  });

  const toggleConnected = (pkg: string) => {
    const next = new Set(settings.connectedApps);
    if (next.has(pkg)) next.delete(pkg);
    else next.add(pkg);
    updateSettings({ connectedApps: Array.from(next) });
  };

  const showToast = (msg: string) => {
    setToastMsg(msg);
    window.setTimeout(() => setToastMsg(''), 3000);
  };

  const runDirectAction = (payload: AppActionPayload) => {
    const block = BlockedAppsPolicy.checkAction(
      payload.packageName,
      payload.appLabel,
      payload.target,
      settings.blockedApps,
    );
    if (block.blocked) {
      StorageService.appendToolLog({
        toolName: 'connected_apps',
        status: 'BLOCKED',
        summary: payload.appLabel,
      });
      showToast(block.reason || t('blocked_app_message'));
      return;
    }

    if (DangerousActionPolicy.DANGEROUS_APP_ACTIONS.has(payload.action)) {
      setPendingDanger(payload);
      return;
    }

    const res = executeWebAppAction(payload, settings.blockedApps);
    StorageService.appendToolLog({
      toolName: 'connected_apps',
      status: res.ok ? 'SUCCESS' : 'BLOCKED',
      summary: `${payload.appLabel} -> ${payload.action}`,
    });
    showToast(res.message);
  };

  return (
    <div className="flex flex-col h-full w-full bg-[var(--bg)]">
      <div className="max-w-2xl w-full mx-auto flex flex-col h-full px-4">
        {/* Header */}
        <div className="flex items-center justify-between pt-3 pb-2 shrink-0">
          <div className="flex items-center gap-2 min-w-0">
            <button
              type="button"
              onClick={goBack}
              className="p-2 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer"
            >
              <ArrowLeft className="w-5 h-5" />
            </button>
            <h1 className="font-display font-semibold text-xl truncate">
              {t('nav_connected_apps')}
            </h1>
          </div>
          <span className="px-3 py-1 rounded-full bg-[var(--primary)]/15 text-[var(--primary)] text-xs font-semibold">
            {t('connected_apps_count_badge', settings.connectedApps.length)}
          </span>
        </div>

        <p className="text-xs text-[var(--text-secondary)] px-1 pb-3 shrink-0">
          {t('connected_apps_subtitle')}
        </p>

        {/* Auto-run switch */}
        <div className="rounded-2xl bg-[var(--surface)] border border-[var(--outline-variant)] px-4 py-3 flex items-center justify-between gap-3 mb-3 shrink-0">
          <span className="text-sm">{t('connected_apps_auto_run')}</span>
          <input
            type="checkbox"
            checked={settings.autoRunAppActions}
            onChange={(e) => updateSettings({ autoRunAppActions: e.target.checked })}
            className="w-5 h-5 accent-[#38D3D8] cursor-pointer"
          />
        </div>

        {/* Search & Filter */}
        <div className="space-y-2.5 mb-3 shrink-0">
          <div className="relative">
            <Search className="w-4 h-4 text-[var(--text-secondary)] absolute left-3.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder={t('connected_apps_search_hint')}
              className="w-full h-11 pl-10 pr-4 rounded-2xl bg-[var(--surface)] border border-[var(--outline-variant)] text-sm focus:outline-none"
            />
          </div>
          <div className="flex gap-2">
            <button
              type="button"
              onClick={() => setOnlyConnected(false)}
              className={`px-3.5 py-1.5 rounded-full text-xs font-medium border cursor-pointer ${
                !onlyConnected
                  ? 'bg-[var(--primary)] text-[var(--on-primary)] border-[var(--primary)]'
                  : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
              }`}
            >
              {t('connected_apps_filter_all', allApps.length)}
            </button>
            <button
              type="button"
              onClick={() => setOnlyConnected(true)}
              className={`px-3.5 py-1.5 rounded-full text-xs font-medium border cursor-pointer ${
                onlyConnected
                  ? 'bg-[var(--primary)] text-[var(--on-primary)] border-[var(--primary)]'
                  : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
              }`}
            >
              {t('connected_apps_filter_connected', settings.connectedApps.length)}
            </button>
            <button
              type="button"
              onClick={() => setShowAddCustom(true)}
              className="ml-auto px-3.5 py-1.5 rounded-full border border-[#38D3D8]/50 bg-[#38D3D8]/10 text-[#38D3D8] text-xs font-semibold inline-flex items-center gap-1 cursor-pointer"
            >
              <Plus className="w-3.5 h-3.5" />
              <span>Ilova qo‘shish</span>
            </button>
          </div>
        </div>

        {toastMsg && (
          <div className="mb-3 px-4 py-2.5 rounded-2xl bg-[var(--surface-mid)] border border-[var(--accent)] text-xs font-medium">
            {toastMsg}
          </div>
        )}

        {/* List */}
        <div className="flex-1 overflow-y-auto space-y-2.5 pb-6">
          {filtered.map((app) => {
            const isConn = connectedSet.has(app.packageName);
            const isBlocked = settings.blockedApps.includes(app.packageName);
            return (
              <div
                key={app.packageName}
                className={`rounded-2xl bg-[var(--surface)] border p-3.5 space-y-2.5 ${
                  isBlocked
                    ? 'border-[#7A2D36] bg-[#281318]/40'
                    : isConn
                      ? 'border-[var(--primary)]/50'
                      : 'border-[var(--outline-variant)]'
                }`}
              >
                <div className="flex items-center justify-between gap-3">
                  <div className="flex items-center gap-3 min-w-0">
                    <div className="w-10 h-10 rounded-xl bg-[var(--surface-low)] flex items-center justify-center text-[var(--accent)] shrink-0">
                      <Grid className="w-5 h-5" />
                    </div>
                    <div className="min-w-0">
                      <div className="font-medium text-sm truncate flex items-center gap-1.5">
                        <span>{app.label}</span>
                        {isBlocked && (
                          <span className="text-[10px] px-1.5 py-0.5 rounded bg-[#FF5A67]/20 text-[#FF7A85]">
                            Bloklangan
                          </span>
                        )}
                      </div>
                      <div className="font-mono-code text-[11px] text-[var(--text-secondary)] truncate">
                        {app.packageName}
                      </div>
                    </div>
                  </div>
                  <input
                    type="checkbox"
                    checked={isConn}
                    onChange={() => toggleConnected(app.packageName)}
                    className="w-5 h-5 accent-[#38D3D8] cursor-pointer"
                  />
                </div>

                <div className="flex items-center justify-between gap-2">
                  <div className="flex flex-wrap gap-1">
                    {app.supportedActions.map((act) => (
                      <span
                        key={act}
                        className="px-2 py-0.5 rounded-full bg-[var(--surface-low)] text-[10px] text-[var(--text-secondary)]"
                      >
                        {act}
                      </span>
                    ))}
                  </div>
                  <div className="flex items-center gap-1.5">
                    {app.isCustom && (
                      <button
                        type="button"
                        onClick={() => {
                          StorageService.deleteCustomApp(app.packageName);
                          updateSettings({
                            connectedApps: settings.connectedApps.filter((x) => x !== app.packageName),
                          });
                        }}
                        className="p-1.5 rounded-lg hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] hover:text-[#FF5A67] cursor-pointer"
                        title={t('delete')}
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => {
                        setTaskApp(app);
                        setSelectedAction(app.supportedActions[0] || 'open');
                        setTarget('');
                        setTitle('');
                        setText('');
                      }}
                      className="h-8 px-3 rounded-full text-xs font-medium text-[var(--primary)] hover:bg-[var(--primary)]/10 inline-flex items-center gap-1 cursor-pointer"
                    >
                      <Play className="w-3.5 h-3.5" />
                      <span>{t('connected_apps_run_task')}</span>
                    </button>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      </div>

      {/* Execute Task Dialog */}
      {taskApp && (
        <div
          className="fixed inset-0 z-50 bg-black/60 flex items-center justify-center p-4"
          onClick={() => setTaskApp(null)}
        >
          <div
            className="w-full max-w-md rounded-3xl bg-[var(--surface)] border border-[var(--outline)] p-5 space-y-3"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <div>
                <h3 className="font-display font-semibold text-base">{t('connected_apps_task_title')}</h3>
                <p className="text-xs text-[var(--text-secondary)]">{taskApp.label}</p>
              </div>
              <button
                type="button"
                onClick={() => setTaskApp(null)}
                className="p-1 rounded-lg hover:bg-[var(--surface-mid)] cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="flex flex-wrap gap-1.5">
              {taskApp.supportedActions.map((act) => (
                <button
                  key={act}
                  type="button"
                  onClick={() => setSelectedAction(act)}
                  className={`px-3 py-1 rounded-full text-xs border inline-flex items-center gap-1 cursor-pointer ${
                    selectedAction === act
                      ? 'bg-[var(--primary)] text-[var(--on-primary)] border-[var(--primary)]'
                      : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                  }`}
                >
                  {selectedAction === act && <Check className="w-3 h-3" />}
                  <span>{act}</span>
                </button>
              ))}
            </div>

            <input
              type="text"
              value={target}
              onChange={(e) => setTarget(e.target.value)}
              placeholder={t('connected_apps_target_hint')}
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] text-sm focus:outline-none"
            />
            <input
              type="text"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder={t('connected_apps_title_hint')}
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] text-sm focus:outline-none"
            />
            <textarea
              value={text}
              onChange={(e) => setText(e.target.value)}
              rows={3}
              placeholder={t('connected_apps_text_hint')}
              className="w-full p-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] text-sm focus:outline-none"
            />

            <button
              type="button"
              onClick={() => {
                const prompt = `${taskApp.label} ilovasida '${selectedAction}' amalini bajar: ${[target, title, text].filter(Boolean).join(', ')}`;
                setTaskApp(null);
                navigate('chat', { query: prompt, mode: 'QUICK' });
              }}
              className="w-full h-10 rounded-full border border-[var(--outline)] text-xs font-semibold inline-flex items-center justify-center gap-1.5 hover:bg-[var(--surface-mid)] cursor-pointer"
            >
              <Sparkles className="w-3.5 h-3.5 text-[#38D3D8]" />
              <span>{t('connected_apps_run_ai')}</span>
            </button>

            <div className="flex justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => setTaskApp(null)}
                className="px-4 py-2 rounded-full text-sm cursor-pointer"
              >
                {t('cancel')}
              </button>
              <button
                type="button"
                onClick={() => {
                  const payload: AppActionPayload = {
                    packageName: taskApp.packageName,
                    appLabel: taskApp.label,
                    action: selectedAction,
                    target: target.trim(),
                    text: text.trim(),
                    title: title.trim(),
                  };
                  setTaskApp(null);
                  runDirectAction(payload);
                }}
                className="px-4 py-2 rounded-full uz-primary-cta text-sm font-semibold inline-flex items-center gap-1.5 cursor-pointer"
              >
                <Send className="w-3.5 h-3.5" />
                <span>{t('connected_apps_execute_now')}</span>
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Dangerous Action Modal */}
      {pendingDanger && (
        <div className="fixed inset-0 z-50 bg-black/60 flex items-center justify-center p-4">
          <div className="w-full max-w-sm rounded-3xl bg-[#281318] border border-[#7A2D36] p-5 space-y-3 text-[#F1F5FF]">
            <div className="flex items-center gap-2 text-[#FF7A85]">
              <ShieldAlert className="w-5 h-5" />
              <h3 className="font-display font-semibold text-base">
                {pendingDanger.action === 'call'
                  ? DangerousActionPolicy.CALL_CONFIRM_PROMPT_UZ
                  : DangerousActionPolicy.CONFIRM_PROMPT_UZ}
              </h3>
            </div>
            <p className="text-xs text-[#8E9BB5]">
              {pendingDanger.appLabel} • {pendingDanger.action} ({pendingDanger.target})
            </p>
            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setPendingDanger(null)}
                className="px-4 py-2 rounded-full border border-[#8C4652] text-xs cursor-pointer"
              >
                {t('confirm_no')}
              </button>
              <button
                type="button"
                onClick={() => {
                  const res = executeWebAppAction(pendingDanger, settings.blockedApps);
                  setPendingDanger(null);
                  showToast(res.message);
                }}
                className="px-4 py-2 rounded-full bg-[#2DD4BF] text-[#042F2E] text-xs font-semibold cursor-pointer"
              >
                {t('confirm_yes')}
              </button>
            </div>
          </div>
        </div>
      )}
      {/* Add Custom Phone App Modal */}
      {showAddCustom && (
        <div
          className="fixed inset-0 z-50 bg-black/60 flex items-center justify-center p-4"
          onClick={() => setShowAddCustom(false)}
        >
          <div
            className="w-full max-w-md rounded-3xl bg-[var(--surface)] border border-[var(--outline)] p-5 space-y-3"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <h3 className="font-display font-semibold text-base">Telefondagi ilovani qo‘shish</h3>
              <button
                type="button"
                onClick={() => setShowAddCustom(false)}
                className="p-1 rounded-lg hover:bg-[var(--surface-mid)] cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <input
              type="text"
              value={customLabel}
              onChange={(e) => setCustomLabel(e.target.value)}
              placeholder="Ilova nomi (masalan: Notion, OLX, MyGov)"
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] text-sm focus:outline-none"
            />
            <input
              type="text"
              value={customUrl}
              onChange={(e) => setCustomUrl(e.target.value)}
              placeholder="Veb-manzil yoki URL (masalan: https://notion.so)"
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] font-mono-code text-xs focus:outline-none"
            />
            <input
              type="text"
              value={customPkg}
              onChange={(e) => setCustomPkg(e.target.value)}
              placeholder="Paket nomi (ixtiyoriy, masalan: notion.id)"
              className="w-full h-10 px-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] font-mono-code text-xs focus:outline-none"
            />
            <div className="flex justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => setShowAddCustom(false)}
                className="px-4 py-2 rounded-full text-sm cursor-pointer"
              >
                {t('cancel')}
              </button>
              <button
                type="button"
                disabled={!customLabel.trim() || !customUrl.trim()}
                onClick={() => {
                  const rawUrl = customUrl.trim();
                  const webUrl = rawUrl.includes('://') || rawUrl.includes(':') ? rawUrl : `https://${rawUrl}`;
                  const created = StorageService.saveCustomApp({
                    packageName: customPkg.trim(),
                    label: customLabel.trim(),
                    category: 'Custom',
                    webUrl,
                    supportedActions: ['open', 'search', 'share'],
                  });
                  if (!settings.connectedApps.includes(created.packageName)) {
                    updateSettings({ connectedApps: [created.packageName, ...settings.connectedApps] });
                  }
                  setCustomLabel('');
                  setCustomUrl('');
                  setCustomPkg('');
                  setShowAddCustom(false);
                  showToast(`${created.label} qo‘shildi va ulandi.`);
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
