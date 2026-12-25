import React, { useState } from 'react';
import {
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Circle,
  Sparkles,
  XCircle,
} from 'lucide-react';
import type { AgentTaskRole, AgentTaskStep } from '../types/models';

const ROLE_META: Record<AgentTaskRole, { label: string; activeText: string; colorClass: string }> = {
  PICKER: {
    label: 'Kontekst',
    activeText: 'Fikrlamoqda…',
    colorClass: 'bg-[#38D3D8]/15 text-[#38D3D8] border-[#38D3D8]/30',
  },
  PLANNER: {
    label: 'Reja',
    activeText: 'Reja tuzmoqda…',
    colorClass: 'bg-[#8B7CFF]/15 text-[#A79BFF] border-[#8B7CFF]/30',
  },
  BUILDER: {
    label: 'Javob',
    activeText: 'Tayyorlamoqda…',
    colorClass: 'bg-[#E09153]/15 text-[#F0AE78] border-[#E09153]/30',
  },
  REVIEWER: {
    label: 'Tekshiruv',
    activeText: 'Tekshirmoqda…',
    colorClass: 'bg-[#2DD4BF]/15 text-[#2DD4BF] border-[#2DD4BF]/30',
  },
};

export const TaskProgressCard: React.FC<{ steps: AgentTaskStep[] }> = ({ steps }) => {
  const [expanded, setExpanded] = useState(false);

  if (!steps || steps.length === 0) return null;

  const doneCount = steps.filter((s) => s.status === 'done').length;
  const activeStep = steps.find((s) => s.status === 'in_progress');
  const hasRunning = Boolean(activeStep);
  const label = activeStep
    ? ROLE_META[activeStep.role].activeText
    : `${doneCount} bosqich · Tayyor`;

  return (
    <div className="w-fit max-w-full">
      <button
        type="button"
        onClick={() => setExpanded((v) => !v)}
        className={`group relative overflow-hidden inline-flex items-center gap-2 px-3 py-1.5 rounded-full border text-xs transition cursor-pointer ${
          hasRunning
            ? 'bg-[var(--surface-low)]/90 border-[#38D3D8]/35'
            : 'bg-[var(--surface-low)]/70 border-[var(--outline-variant)] hover:border-[var(--outline)] text-[var(--text-secondary)]'
        }`}
      >
        <Sparkles
          className={`w-3.5 h-3.5 shrink-0 ${
            hasRunning ? 'text-[#38D3D8] animate-gemini-spark' : 'text-[#8B7CFF]/80'
          }`}
        />
        <span className={hasRunning ? 'gemini-shimmer-text font-medium truncate' : 'font-medium truncate'}>
          {label}
        </span>
        {!hasRunning &&
          (expanded ? (
            <ChevronUp className="w-3.5 h-3.5 shrink-0 opacity-70" />
          ) : (
            <ChevronDown className="w-3.5 h-3.5 shrink-0 opacity-70" />
          ))}
        {hasRunning && (
          <span className="gemini-shimmer-bar absolute bottom-0 left-0 right-0 h-[2px]" />
        )}
      </button>

      {expanded && (
        <div className="mt-2 w-full sm:w-80 rounded-2xl bg-[var(--surface-low)] border border-[var(--outline-variant)] px-3.5 py-2.5 space-y-2">
          {steps.map((step) => {
            const meta = ROLE_META[step.role];
            return (
              <div key={step.id} className="flex items-start gap-2 text-xs">
                <div className="mt-0.5 shrink-0">
                  {step.status === 'done' ? (
                    <CheckCircle2 className="w-3.5 h-3.5 text-[#2DD4BF]" />
                  ) : step.status === 'in_progress' ? (
                    <Sparkles className="w-3.5 h-3.5 text-[#38D3D8] animate-gemini-spark" />
                  ) : step.status === 'failed' ? (
                    <XCircle className="w-3.5 h-3.5 text-[#FF5A67]" />
                  ) : (
                    <Circle className="w-3.5 h-3.5 text-[var(--text-secondary)]/50" />
                  )}
                </div>
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <span className={`px-1.5 py-0.5 rounded text-[9px] font-semibold border ${meta.colorClass}`}>
                      {meta.label}
                    </span>
                    <span className={step.status === 'pending' ? 'text-[var(--text-secondary)]' : 'text-[var(--text-primary)] font-medium'}>
                      {step.title}
                    </span>
                  </div>
                  {step.note && (
                    <div className="text-[11px] text-[var(--text-secondary)] mt-0.5">{step.note}</div>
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
