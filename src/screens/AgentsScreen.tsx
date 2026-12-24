import React, { useEffect, useState } from 'react';
import { AudioLines, ArrowRight, FolderOpen, Menu, MonitorSmartphone, Plug, Settings } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { DeviceWorkspaceService, subscribeDeviceWorkspace } from '../services/deviceWorkspace';

export const AgentsScreen: React.FC<{ onOpenMenu: () => void }> = ({ onOpenMenu }) => {
  const { t, navigate, settings } = useApp();
  const [filesCount, setFilesCount] = useState(0);
  const folderName = DeviceWorkspaceService.getConnectedFolderName();

  useEffect(() => {
    const refresh = () => {
      DeviceWorkspaceService.listEntries().then((list) => setFilesCount(list.length));
    };
    refresh();
    return subscribeDeviceWorkspace(refresh);
  }, []);

  return (
    <div className="flex flex-col h-full w-full bg-[var(--bg)]">
      <div className="max-w-2xl w-full mx-auto px-4 pt-3 pb-8 overflow-y-auto space-y-4">
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onOpenMenu}
            className="p-2 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer"
          >
            <Menu className="w-5 h-5" />
          </button>
          <div>
            <h1 className="font-display font-semibold text-2xl">{t('agents_screen_title')}</h1>
            <p className="text-xs text-[var(--text-secondary)]">{t('agents_screen_subtitle')}</p>
          </div>
        </div>

        {/* Voice Agent Card */}
        <div className="rounded-2xl uz-soft-border p-4 flex items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-11 h-11 rounded-2xl bg-[#E09153]/15 border border-[#E09153]/40 flex items-center justify-center text-[#E09153] shrink-0">
              <AudioLines className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <div className="font-display font-semibold text-base">{t('agent_voice_title')}</div>
              <div className="text-xs text-[var(--text-secondary)]">{t('agent_voice_desc')}</div>
            </div>
          </div>
          <button
            type="button"
            onClick={() => navigate('voice_call')}
            className="h-9 px-4 rounded-full uz-primary-cta text-xs font-semibold inline-flex items-center gap-1.5 shrink-0 cursor-pointer"
          >
            <span>{t('agent_open')}</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </button>
        </div>

        {/* Connected Apps Agent Card */}
        <div className="rounded-2xl uz-soft-border p-4 flex items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-11 h-11 rounded-2xl bg-[#38D3D8]/15 border border-[#38D3D8]/40 flex items-center justify-center text-[#38D3D8] shrink-0">
              <MonitorSmartphone className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <div className="font-display font-semibold text-base">{t('agent_apps_title')}</div>
              <div className="text-xs text-[var(--text-secondary)]">
                {t('agent_apps_desc')} ({settings.connectedApps.length})
              </div>
            </div>
          </div>
          <button
            type="button"
            onClick={() => navigate('connected_apps')}
            className="h-9 px-4 rounded-full border border-[var(--outline)] bg-[var(--surface-low)] text-xs font-semibold inline-flex items-center gap-1.5 shrink-0 hover:border-[var(--accent)] cursor-pointer"
          >
            <span>{t('agent_open')}</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </button>
        </div>

        {/* Connectors Hub Card */}
        <div className="rounded-2xl uz-soft-border p-4 flex items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-11 h-11 rounded-2xl bg-[#8B7CFF]/15 border border-[#8B7CFF]/40 flex items-center justify-center text-[#8B7CFF] shrink-0">
              <Plug className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <div className="font-display font-semibold text-base">Connectors (Bulut, Git & AI)</div>
              <div className="text-xs text-[var(--text-secondary)] truncate">
                Google Drive, Gmail, Calendar, GitHub, Notion, Slack, Spotify va Webhooklar
              </div>
            </div>
          </div>
          <button
            type="button"
            onClick={() => navigate('connectors')}
            className="h-9 px-4 rounded-full border border-[var(--outline)] bg-[var(--surface-low)] text-xs font-semibold inline-flex items-center gap-1.5 shrink-0 hover:border-[var(--accent)] cursor-pointer"
          >
            <span>{t('agent_open')}</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </button>
        </div>

        {/* Device Files & Images Bridge Card */}
        <div className="rounded-2xl uz-soft-border p-4 flex items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-11 h-11 rounded-2xl bg-[#2DD4BF]/15 border border-[#2DD4BF]/40 flex items-center justify-center text-[#2DD4BF] shrink-0">
              <FolderOpen className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <div className="font-display font-semibold text-base">Qurilma fayllari va rasmlar</div>
              <div className="text-xs text-[var(--text-secondary)] truncate">
                {folderName
                  ? `Ulangan jild: ${folderName} • ${filesCount} ta fayl`
                  : `Ko‘rish, ochish va tahrirlash (${filesCount} ta fayl/rasm)`}
              </div>
            </div>
          </div>
          <button
            type="button"
            onClick={() => navigate('device_files')}
            className="h-9 px-4 rounded-full border border-[var(--outline)] bg-[var(--surface-low)] text-xs font-semibold inline-flex items-center gap-1.5 shrink-0 hover:border-[var(--accent)] cursor-pointer"
          >
            <span>{t('agent_open')}</span>
            <ArrowRight className="w-3.5 h-3.5" />
          </button>
        </div>

        {/* Screen Agent Info Card (Web adapted note) */}
        <div className="rounded-2xl bg-[var(--surface)] border border-[var(--outline-variant)] p-4 flex items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-11 h-11 rounded-2xl bg-[#8B7CFF]/15 border border-[#8B7CFF]/40 flex items-center justify-center text-[#8B7CFF] shrink-0">
              <MonitorSmartphone className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <div className="font-display font-semibold text-base">{t('agent_screen_title')}</div>
              <div className="text-xs text-[var(--text-secondary)]">
                {t('agent_screen_desc')} — Web browser sandbox
              </div>
            </div>
          </div>
          <button
            type="button"
            onClick={() => navigate('settings')}
            className="h-9 px-3.5 rounded-full border border-[var(--outline-variant)] text-xs font-medium inline-flex items-center gap-1.5 shrink-0 cursor-pointer"
          >
            <Settings className="w-3.5 h-3.5" />
            <span>{t('agent_open_settings')}</span>
          </button>
        </div>
      </div>
    </div>
  );
};
