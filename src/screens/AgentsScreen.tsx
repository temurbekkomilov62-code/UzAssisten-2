import React from 'react';
import {
  Activity,
  Bell,
  Bot,
  Clock,
  Mic,
  Smartphone,
  Trash2,
} from 'lucide-react';
import { useApp } from '../services/AppContext';
import { formatTimeAgo } from '../i18n/strings';
import { ObsidianCard } from '../components/UzBrandComponents';

export const AgentsScreen: React.FC = () => {
  const { state, strings, setRoute, cancelRoutineById } = useApp();

  return (
    <div className="max-w-4xl mx-auto px-4 py-6 space-y-6">
      <div>
        <h1 className="font-display text-2xl font-bold">{strings.agentsTitle}</h1>
        <p className="text-sm text-[var(--text-secondary)]">{strings.agentsSubtitle}</p>
      </div>

      {/* Core Agent Cards */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <ObsidianCard onClick={() => setRoute('VOICE')} className="p-4 space-y-2">
          <div className="flex items-center justify-between">
            <div className="p-2 rounded-xl bg-[#38D3D8]/15 text-[#38D3D8]">
              <Mic className="w-5 h-5" />
            </div>
            <span className="font-mono-code text-[10px] px-2 py-0.5 rounded-full bg-[#2DD4BF]/15 text-[#2DD4BF]">
              READY
            </span>
          </div>
          <h3 className="font-display font-semibold text-sm">Live Voice & Vision</h3>
          <p className="text-xs text-[var(--text-secondary)]">
            Real vaqtda ovozli muloqot, Whisper/Web Speech STT va kamera tahlili.
          </p>
        </ObsidianCard>

        <ObsidianCard onClick={() => setRoute('CONNECTED_APPS')} className="p-4 space-y-2">
          <div className="flex items-center justify-between">
            <div className="p-2 rounded-xl bg-[#8B7CFF]/15 text-[#8B7CFF]">
              <Smartphone className="w-5 h-5" />
            </div>
            <span className="font-mono-code text-[10px] px-2 py-0.5 rounded-full bg-[#8B7CFF]/15 text-[#8B7CFF]">
              {state.connectedApps.filter((a) => a.isConnected).length} ACTIVE
            </span>
          </div>
          <h3 className="font-display font-semibold text-sm">{strings.navConnectedApps}</h3>
          <p className="text-xs text-[var(--text-secondary)]">
            Telegram, YouTube, Maps, GitHub va Gmail xizmatlari integratsiyasi.
          </p>
        </ObsidianCard>

        <ObsidianCard onClick={() => setRoute('SETTINGS')} className="p-4 space-y-2">
          <div className="flex items-center justify-between">
            <div className="p-2 rounded-xl bg-[#E09153]/15 text-[#E09153]">
              <Bot className="w-5 h-5" />
            </div>
            <span className="font-mono-code text-[10px] px-2 py-0.5 rounded-full bg-[#E09153]/15 text-[#E09153]">
              {state.settings.agentToolsEnabled ? 'ON' : 'OFF'}
            </span>
          </div>
          <h3 className="font-display font-semibold text-sm">Autonomous Tool Loop</h3>
          <p className="text-xs text-[var(--text-secondary)]">
            Hisob-kitob, veb-sahifa o‘qish, fayl yaratish, AI rasm va eslatmalar.
          </p>
        </ObsidianCard>
      </div>

      {/* Scheduled Routines & Reminders */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        <ObsidianCard className="p-4 space-y-3">
          <div className="flex items-center gap-2 font-display font-semibold text-sm">
            <Clock className="w-4 h-4 text-[#8B7CFF]" />
            <span>Rejali Vazifalar ({state.routines.length})</span>
          </div>
          {state.routines.length === 0 ? (
            <p className="text-xs text-[var(--text-secondary)]">
              Hali rejali vazifalar yo‘q. Chatda “har kuni soat 8:00 da ob-havoni ayt” deb yozing.
            </p>
          ) : (
            <div className="space-y-2">
              {state.routines.map((r) => (
                <div
                  key={r.id}
                  className="flex items-center justify-between gap-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--outline-variant)] p-2.5 text-xs"
                >
                  <div className="min-w-0">
                    <div className="font-semibold truncate">{r.title}</div>
                    <div className="text-[11px] text-[var(--text-secondary)] truncate">{r.prompt}</div>
                  </div>
                  <button
                    type="button"
                    onClick={() => cancelRoutineById(r.id)}
                    className="p-1.5 text-[var(--text-secondary)] hover:text-[#FF5A67] cursor-pointer"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                </div>
              ))}
            </div>
          )}
        </ObsidianCard>

        <ObsidianCard className="p-4 space-y-3">
          <div className="flex items-center gap-2 font-display font-semibold text-sm">
            <Bell className="w-4 h-4 text-[#E09153]" />
            <span>Eslatmalar ({state.reminders.length})</span>
          </div>
          {state.reminders.length === 0 ? (
            <p className="text-xs text-[var(--text-secondary)]">
              Faol eslatmalar yo‘q. Chatda “15 daqiqadan keyin suv ichishni eslat” deb so‘rang.
            </p>
          ) : (
            <div className="space-y-2">
              {state.reminders.slice(0, 6).map((rem) => (
                <div
                  key={rem.id}
                  className="flex items-center justify-between gap-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--outline-variant)] p-2.5 text-xs"
                >
                  <div className="min-w-0">
                    <div className="font-semibold truncate">{rem.title}</div>
                    <div className="text-[11px] text-[var(--text-secondary)] truncate">
                      {new Date(rem.triggerAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })} • {rem.message}
                    </div>
                  </div>
                  <span className="font-mono-code text-[10px] text-[#38D3D8]">
                    {rem.fired ? 'DONE' : 'WAIT'}
                  </span>
                </div>
              ))}
            </div>
          )}
        </ObsidianCard>
      </div>

      {/* Recent Tool Logs */}
      <ObsidianCard className="p-4 space-y-3">
        <div className="flex items-center gap-2 font-display font-semibold text-sm">
          <Activity className="w-4 h-4 text-[#2DD4BF]" />
          <span>Agent Amallari Tarixi</span>
        </div>
        {state.toolLogs.length === 0 ? (
          <p className="text-xs text-[var(--text-secondary)]">Hali agent asboblari ishga tushirilmagan.</p>
        ) : (
          <div className="space-y-1.5 max-h-60 overflow-y-auto">
            {state.toolLogs.slice(0, 20).map((log) => (
              <div
                key={log.id}
                className="flex items-center justify-between gap-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--outline-variant)] px-3 py-2 text-xs"
              >
                <div className="min-w-0 flex items-center gap-2">
                  <span className="font-mono-code font-semibold text-[#38D3D8]">{log.toolName}</span>
                  <span className="text-[var(--text-secondary)] truncate">{log.summary}</span>
                </div>
                <span className="font-mono-code text-[10px] text-[var(--text-tertiary)] shrink-0">
                  {formatTimeAgo(log.timestamp, state.settings.language)}
                </span>
              </div>
            ))}
          </div>
        )}
      </ObsidianCard>
    </div>
  );
};
