import React, { useState } from 'react';
import {
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Circle,
  Loader2,
  Users,
  XCircle,
} from 'lucide-react';
import type { AgentTaskRole, AgentTaskStep } from '../types/models';

const ROLE_META: Record<AgentTaskRole, { label: string; colorClass: string }> = {
  PICKER: {
    label: 'Kontekst',
    colorClass: 'bg-[#38D3D8]/15 text-[#38D3D8] border-[#38D3D8]/30',
  },
  PLANNER: {
    label: 'Rejalovchi',
    colorClass: 'bg-[#8B7CFF]/15 text-[#A79BFF] border-[#8B7CFF]/30',
  },
  BUILDER: {
    label: 'Ijrochi',
    colorClass: 'bg-[#E09153]/15 text-[#F0AE78] border-[#E09153]/30',
  },
  REVIEWER: {
    label: 'Tekshiruvchi',
    colorClass: 'bg-[#2DD4BF]/15 text-[#2DD4BF] border-[#2DD4BF]/30',
  },
};

export const TaskProgressCard: React.FC<{ steps: AgentTaskStep[] }> = ({ steps }) => {
  const [expanded, setExpanded] = useState(true);

  if (!steps || steps.length === 0) return null;

  const doneCount = steps.filter((s) => s.status === 'done').length;
  const hasRunning = steps.some((s) => s.status === 'in_progress');
  const progressPct = Math.round((doneCount / steps.length) * 100);

  return (
    <div className="rounded-2xl bg-[var(--surface-low)] border border-[var(--outline-variant)] overflow-hidden">
      <button
        type="button"
        onClick={() => setExpanded((v) => !v)}
        className="w-full px-3.5 py-2.5 flex items-center justify-between gap-2 text-left hover:bg-[var(--surface-mid)]/50 transition cursor-pointer"
      >
        <div className="flex items-center gap-2 min-w-0">
          <Users className={`w-3.5 h-3.5 shrink-0 ${hasRunning ? 'text-[#38D3D8] animate-pulse' : 'text-[#8B7CFF]'}`} />
          <span className="text-xs font-semibold truncate">Jamoa jarayoni</span>
          <span className="px-2 py-0.5 rounded-full text-[10px] font-mono-code font-semibold bg-[var(--surface-high)] text-[var(--text-secondary)]">
            {doneCount} / {steps.length}
          </span>
        </div>
        <div className="flex items-center gap-2 shrink-0">
          <div className="w-16 h-1.5 rounded-full bg-[var(--surface-high)] overflow-hidden">
            <div
              className="h-full rounded-full bg-gradient-to-r from-[#38D3D8] to-[#8B7CFF] transition-all duration-300"
              style={{ width: `${progressPct}%` }}
            />
          </div>
          {expanded ? (
            <ChevronUp className="w-3.5 h-3.5 text-[var(--text-secondary)]" />
          ) : (
            <ChevronDown className="w-3.5 h-3.5 text-[var(--text-secondary)]" />
          )}
        </div>
      </button>

      {expanded && (
        <div className="px-3.5 pb-3 pt-1 space-y-2 border-t border-[var(--outline-variant)]/60">
          {steps.map((step) => {
            const meta = ROLE_META[step.role];
            return (
              <div key={step.id} className="flex items-start gap-2.5 text-xs">
                <div className="mt-0.5 shrink-0">
                  {step.status === 'done' ? (
                    <CheckCircle2 className="w-3.5 h-3.5 text-[#2DD4BF]" />
                  ) : step.status === 'in_progress' ? (
                    <Loader2 className="w-3.5 h-3.5 text-[#38D3D8] animate-spin" />
                  ) : step.status === 'failed' ? (
                    <XCircle className="w-3.5 h-3.5 text-[#FF5A67]" />
                  ) : (
                    <Circle className="w-3.5 h-3.5 text-[var(--text-secondary)]/60" />
                  )}
                </div>
                <div className="min-w-0 flex-1 space-y-0.5">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <span className={`px-1.5 py-0.5 rounded-md text-[9px] font-semibold border ${meta.colorClass}`}>
                      {meta.label}
                    </span>
                    <span className={step.status === 'pending' ? 'text-[var(--text-secondary)]' : 'text-[var(--text-primary)] font-medium'}>
                      {step.title}
                    </span>
                  </div>
                  {step.note && (
                    <div className="text-[11px] text-[var(--text-secondary)]">{step.note}</div>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
};
