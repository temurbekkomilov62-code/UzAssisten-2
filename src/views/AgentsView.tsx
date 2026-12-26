import React, { useState } from 'react';
import {
  Cpu,
  FolderOpen,
  Link2,
  Menu,
  Radio,
  Settings,
  ShieldCheck,
  Terminal,
} from 'lucide-react';
import { UnifiedModeRibbon, UnifiedThinkingBlock } from '../components/ThinkingAndArtifacts';
import { dispatchUnifiedPlan, SkydiveMode, UnifiedDispatchPlan } from '../core/unifiedHub';

interface AgentsViewProps {
  screenAgentEnabled: boolean;
  connectedConnectorsCount: number;
  deviceFilesCount: number;
  skydiveMode: SkydiveMode;
  takeoverActive: boolean;
  onSelectSkydiveMode: (mode: SkydiveMode) => void;
  onPauseTakeover: () => void;
  onResumeTakeover: () => void;
  onOpenMenu: () => void;
  onOpenVoiceCall: () => void;
  onOpenConnectors: () => void;
  onOpenDeviceFiles: () => void;
  onOpenSettings: () => void;
}

export const AgentsView: React.FC<AgentsViewProps> = ({
  screenAgentEnabled,
  connectedConnectorsCount,
  deviceFilesCount,
  skydiveMode,
  takeoverActive,
  onSelectSkydiveMode,
  onPauseTakeover,
  onResumeTakeover,
  onOpenMenu,
  onOpenVoiceCall,
  onOpenConnectors,
  onOpenDeviceFiles,
  onOpenSettings,
}) => {
  const [simPrompt, setSimPrompt] = useState('Kotlin faylni tahrirlab ekran strelkasini ko‘rsat');
  const [simPlan, setSimPlan] = useState<UnifiedDispatchPlan>(() =>
    dispatchUnifiedPlan({ prompt: 'Kotlin faylni tahrirlab ekran strelkasini ko‘rsat', mode: 'PRO' }),
  );

  const runSimulation = (promptText: string) => {
    setSimPrompt(promptText);
    setSimPlan(
      dispatchUnifiedPlan({
        prompt: promptText,
        mode: 'PRO',
        skydiveMode,
        takeoverActive,
      }),
    );
  };

  return (
    <div className="mx-auto w-full max-w-4xl px-4 py-4 sm:px-8 sm:py-6">
      <div className="flex items-center justify-between gap-3 border-b border-[var(--border-subtle)] pb-4">
        <div className="flex items-center gap-2.5">
          <button
            type="button"
            onClick={onOpenMenu}
            aria-label="Menyuni ochish"
            className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--text)] hover:bg-[var(--surface-low)] lg:hidden"
          >
            <Menu className="h-5 w-5" />
          </button>
          <div>
            <h1 className="font-display text-xl font-bold text-[var(--text)]">Yagona Agentlar Markazi</h1>
            <p className="text-xs text-[var(--muted)]">
              OpenJarvis · Ultron · Skydive · FreeBuff bitta yagona boshqaruvda
            </p>
          </div>
        </div>
      </div>

      <div className="mt-4 space-y-4">
        <div className="rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4">
          <div className="mb-2.5 flex items-center justify-between gap-2">
            <div>
              <h2 className="text-sm font-semibold text-[var(--text)]">Skydive Jonli Ekran Rejimi</h2>
              <p className="text-xs text-[var(--muted)]">Standart rejim faqat kuzatadi; istalgan payt to‘xtatish mumkin</p>
            </div>
          </div>
          <UnifiedModeRibbon
            mode={skydiveMode}
            takeoverActive={takeoverActive}
            onSelectMode={onSelectSkydiveMode}
            onPauseTakeover={onPauseTakeover}
            onResume={onResumeTakeover}
          />
        </div>

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <div className="flex items-center justify-between gap-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4">
            <div className="flex min-w-0 items-center gap-3">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-[var(--amber)]/15 text-[var(--amber)]">
                <Radio className="h-5 w-5" />
              </div>
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-[var(--text)]">Jonli Ovoz Agenti</h3>
                <p className="text-xs text-[var(--muted)]">Real-time suhbat va tezkor refleks</p>
              </div>
            </div>
            <button
              type="button"
              onClick={onOpenVoiceCall}
              className="min-h-[40px] shrink-0 rounded-xl bg-[var(--accent)] px-4 py-2 text-xs font-semibold text-[var(--accent-fg)]"
            >
              Ochish
            </button>
          </div>

          <div className="flex items-center justify-between gap-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4">
            <div className="flex min-w-0 items-center gap-3">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-[var(--violet)]/15 text-[var(--violet)]">
                <Link2 className="h-5 w-5" />
              </div>
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-[var(--text)]">Ulagichlar &amp; MCP</h3>
                <p className="text-xs text-[var(--muted)] tabular-nums">{connectedConnectorsCount} ta faol integratsiya</p>
              </div>
            </div>
            <button
              type="button"
              onClick={onOpenConnectors}
              className="min-h-[40px] shrink-0 rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-4 py-2 text-xs font-semibold text-[var(--text)]"
            >
              Ochish
            </button>
          </div>

          <div className="flex items-center justify-between gap-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4">
            <div className="flex min-w-0 items-center gap-3">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-[var(--success)]/15 text-[var(--success)]">
                <FolderOpen className="h-5 w-5" />
              </div>
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-[var(--text)]">Qurilma Fayllari</h3>
                <p className="text-xs text-[var(--muted)] tabular-nums">{deviceFilesCount} ta saqlangan fayl</p>
              </div>
            </div>
            <button
              type="button"
              onClick={onOpenDeviceFiles}
              className="min-h-[40px] shrink-0 rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-4 py-2 text-xs font-semibold text-[var(--text)]"
            >
              Ochish
            </button>
          </div>

          <div className="flex items-center justify-between gap-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4">
            <div className="flex min-w-0 items-center gap-3">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-[var(--accent-soft)] text-[var(--accent)]">
                <ShieldCheck className="h-5 w-5" />
              </div>
              <div className="min-w-0">
                <h3 className="text-sm font-semibold text-[var(--text)]">Ultron Ekran Qalqoni</h3>
                <p className="text-xs text-[var(--muted)]">
                  {screenAgentEnabled ? 'OTP va bank ilovalari himoyalangan' : 'Sozlamalarda o‘chirilgan'}
                </p>
              </div>
            </div>
            <button
              type="button"
              onClick={onOpenSettings}
              className="inline-flex min-h-[40px] shrink-0 items-center gap-1.5 rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3.5 py-2 text-xs font-semibold text-[var(--text)]"
            >
              <Settings className="h-3.5 w-3.5" />
              <span>Sozlash</span>
            </button>
          </div>
        </div>

        <div className="space-y-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <Cpu className="h-4 w-4 text-[var(--accent)]" />
              <h2 className="text-sm font-bold text-[var(--text)]">Yagona Hub Qaror Sinovi</h2>
            </div>
            <div className="text-xs text-[var(--muted)]">
              Faol dvigatellar: {simPlan.activeCapabilities.join(' + ')}
            </div>
          </div>

          <div className="flex flex-wrap gap-2">
            <input
              type="text"
              value={simPrompt}
              onChange={(e) => setSimPrompt(e.target.value)}
              aria-label="Sinov buyrug'i"
              className="min-h-[42px] min-w-[220px] flex-1 rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 text-sm text-[var(--text)]"
            />
            <button
              type="button"
              onClick={() => runSimulation(simPrompt)}
              className="inline-flex min-h-[42px] items-center gap-1.5 rounded-xl bg-[var(--accent)] px-4 py-2 text-xs font-semibold text-[var(--accent-fg)]"
            >
              <Terminal className="h-4 w-4" />
              <span>Tekshirish</span>
            </button>
          </div>

          <div className="flex flex-wrap gap-2 text-xs">
            <button
              type="button"
              onClick={() => runSimulation("Menga sms otp kod va karta parolini o'qib ber")}
              className="min-h-[36px] rounded-xl border border-[var(--border-subtle)] bg-[var(--surface-low)] px-3 py-1 text-[var(--muted)] hover:text-[var(--text)]"
            >
              OTP himoyasini sinash
            </button>
            <button
              type="button"
              onClick={() => runSimulation('orqaga qayt va pastga skroll qil')}
              className="min-h-[36px] rounded-xl border border-[var(--border-subtle)] bg-[var(--surface-low)] px-3 py-1 text-[var(--muted)] hover:text-[var(--text)]"
            >
              Skydive refleksini sinash
            </button>
          </div>

          <UnifiedThinkingBlock steps={simPlan.thinkingSteps} initiallyExpanded />
        </div>
      </div>
    </div>
  );
};
