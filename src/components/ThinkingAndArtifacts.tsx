import React, { useState } from 'react';
import {
  Check,
  ChevronDown,
  ChevronUp,
  Code2,
  Copy,
  Eye,
  Play,
  ShieldAlert,
  Sparkles,
  X,
} from 'lucide-react';
import {
  ExtractedArtifact,
  parseUnifiedDiff,
  SkydiveMode,
  ThinkingTraceStep,
  UnifiedCapability,
} from '../core/unifiedHub';
import { DiffPayload } from '../core/responses';

function capabilityColor(engine: UnifiedCapability): string {
  switch (engine) {
    case 'JARVIS':
      return 'var(--accent)';
    case 'ULTRON':
      return 'var(--amber)';
    case 'SKYDIVE':
      return 'var(--success)';
    case 'FREEBUFF':
      return 'var(--violet)';
  }
}

export const UnifiedModeRibbon: React.FC<{
  mode: SkydiveMode;
  takeoverActive: boolean;
  onSelectMode: (mode: SkydiveMode) => void;
  onResume: () => void;
  onPauseTakeover?: () => void;
}> = ({ mode, takeoverActive, onSelectMode, onResume, onPauseTakeover }) => {
  const modes: Array<{ id: SkydiveMode; label: string }> = [
    { id: 'OBSERVE_ONLY', label: 'Kuzatish' },
    { id: 'ANNOTATE_GUIDE', label: "Yo'riqnoma" },
    { id: 'AUTOPILOT', label: 'Avtopilot' },
  ];

  return (
    <div
      role="region"
      aria-label="Skydive ish rejimi"
      className="flex items-center gap-1.5 overflow-x-auto rounded-xl border border-[var(--border-subtle)] bg-[var(--surface)] px-2 py-1.5"
    >
      {modes.map((item) => {
        const selected = mode === item.id && !takeoverActive;
        return (
          <button
            key={item.id}
            type="button"
            onClick={() => onSelectMode(item.id)}
            aria-pressed={selected}
            className={`min-h-[36px] shrink-0 whitespace-nowrap rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ${
              selected
                ? 'border border-[var(--accent)]/50 bg-[var(--accent-soft)] text-[var(--accent)]'
                : 'text-[var(--muted)] hover:bg-[var(--surface-low)] hover:text-[var(--text)]'
            }`}
          >
            {item.label}
          </button>
        );
      })}
      {!takeoverActive && mode !== 'OBSERVE_ONLY' && onPauseTakeover && (
        <button
          type="button"
          onClick={onPauseTakeover}
          className="ml-auto min-h-[36px] shrink-0 whitespace-nowrap rounded-lg border border-[var(--amber)]/40 bg-[var(--amber)]/10 px-3 py-1.5 text-xs font-semibold text-[var(--amber)]"
        >
          To'xtatish
        </button>
      )}
      {takeoverActive && (
        <button
          type="button"
          onClick={onResume}
          className="ml-auto inline-flex min-h-[36px] shrink-0 items-center gap-1.5 whitespace-nowrap rounded-lg border border-[var(--amber)]/50 bg-[var(--amber)]/15 px-3 py-1.5 text-xs font-semibold text-[var(--amber)]"
        >
          <Play className="h-3.5 w-3.5" />
          Davom etish
        </button>
      )}
    </div>
  );
};

export const UnifiedThinkingBlock: React.FC<{
  steps: ThinkingTraceStep[];
  initiallyExpanded?: boolean;
}> = ({ steps, initiallyExpanded = false }) => {
  const [expanded, setExpanded] = useState(initiallyExpanded);
  if (!steps.length) return null;

  const engines = Array.from(new Set(steps.map((s) => s.engine)));

  return (
    <div className="rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface-low)]">
      <button
        type="button"
        onClick={() => setExpanded((v) => !v)}
        aria-expanded={expanded}
        className="flex min-h-[44px] w-full items-center gap-2.5 px-3.5 py-2.5 text-left"
      >
        <Sparkles className="h-4 w-4 shrink-0 text-[var(--accent)]" />
        <span className="flex-1 truncate text-xs font-semibold text-[var(--text)]">
          Jarayon · {engines.join(' + ')}
        </span>
        <span className="text-xs text-[var(--muted)] tabular-nums">{steps.length} qadam</span>
        {expanded ? (
          <ChevronUp className="h-4 w-4 shrink-0 text-[var(--muted)]" />
        ) : (
          <ChevronDown className="h-4 w-4 shrink-0 text-[var(--muted)]" />
        )}
      </button>

      {expanded && (
        <div className="space-y-2.5 border-t border-[var(--border-subtle)] px-3.5 py-3">
          {steps.map((step, i) => (
            <div key={`${step.engine}_${i}`} className="flex items-start gap-2.5">
              <span
                aria-hidden="true"
                className="mt-1.5 h-2 w-2 shrink-0 rounded-full"
                style={{
                  backgroundColor:
                    step.status === 'blocked'
                      ? 'var(--danger)'
                      : step.status === 'warn'
                        ? 'var(--amber)'
                        : 'var(--success)',
                }}
              />
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-2 text-xs">
                  <span
                    className="font-mono-code text-[11px] font-semibold"
                    style={{ color: capabilityColor(step.engine) }}
                  >
                    {step.engine}
                  </span>
                  <span className="font-semibold text-[var(--text)]">{step.titleUz}</span>
                </div>
                {step.detailUz && (
                  <p className="mt-0.5 text-xs text-[var(--muted)]">{step.detailUz}</p>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};

export const UnifiedDiffViewer: React.FC<{
  diffText: string;
}> = ({ diffText }) => {
  const parsed = parseUnifiedDiff(diffText);
  return (
    <div className="overflow-x-auto rounded-xl border border-[var(--border-subtle)] bg-[var(--code-bg)] p-3 font-mono-code text-xs leading-relaxed">
      <div className="mb-2 flex items-center gap-3 text-[11px] font-semibold tabular-nums">
        <span className="text-emerald-400">+{parsed.addedLines}</span>
        <span className="text-rose-400">-{parsed.removedLines}</span>
        <span className="text-slate-400">{parsed.hunks} hunk</span>
      </div>
      <div className="min-w-max space-y-0.5">
        {parsed.lines.map((line, idx) => {
          const cls =
            line.type === 'add'
              ? 'bg-emerald-500/15 text-emerald-300'
              : line.type === 'remove'
                ? 'bg-rose-500/15 text-rose-300'
                : line.type === 'hunk'
                  ? 'bg-cyan-500/12 text-cyan-300'
                  : line.type === 'header'
                    ? 'text-amber-300'
                    : 'text-slate-300';
          return (
            <div key={idx} className={`rounded px-1.5 py-0.5 whitespace-pre ${cls}`}>
              {line.text || ' '}
            </div>
          );
        })}
      </div>
    </div>
  );
};

export const DiffActionCard: React.FC<{
  diff: DiffPayload;
  onApply: () => void;
  onReject: () => void;
}> = ({ diff, onApply, onReject }) => {
  return (
    <div className="rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-3.5">
      <div className="mb-2.5 flex flex-wrap items-center justify-between gap-2">
        <div>
          <div className="text-xs font-semibold text-[var(--text)]">FreeBuff Kod Tahriri</div>
          <div className="font-mono-code text-xs text-[var(--muted)]">{diff.filename}</div>
        </div>
        <div className="text-xs font-semibold">
          {diff.status === 'applied' && <span className="text-[var(--success)]">Qo'llandi</span>}
          {diff.status === 'rejected' && <span className="text-[var(--danger)]">Rad etildi</span>}
          {diff.status === 'pending' && <span className="text-[var(--amber)]">Tasdiq kutilmoqda</span>}
        </div>
      </div>
      <UnifiedDiffViewer diffText={diff.diffText} />
      {diff.status === 'pending' && (
        <div className="mt-3 flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={onApply}
            className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl bg-[var(--accent)] px-4 py-2 text-xs font-semibold text-[var(--accent-fg)]"
          >
            <Check className="h-4 w-4" />
            Qo'llash
          </button>
          <button
            type="button"
            onClick={onReject}
            className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-4 py-2 text-xs font-semibold text-[var(--text)]"
          >
            <X className="h-4 w-4" />
            Bekor qilish
          </button>
        </div>
      )}
    </div>
  );
};

export const ArtifactPreviewCard: React.FC<{
  artifact: ExtractedArtifact;
  onOpen: (artifact: ExtractedArtifact) => void;
}> = ({ artifact, onOpen }) => {
  const lineCount = artifact.content.split(/\r?\n/).length;
  const Icon =
    artifact.kind === 'HTML' || artifact.kind === 'SVG'
      ? Eye
      : artifact.kind === 'DIFF'
        ? ShieldAlert
        : Code2;

  return (
    <button
      type="button"
      onClick={() => onOpen(artifact)}
      className="flex min-h-[54px] w-full items-center gap-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface-mid)] px-3.5 py-2.5 text-left transition-colors hover:border-[var(--accent)]"
    >
      <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-[var(--violet)]/15 text-[var(--violet)]">
        <Icon className="h-4 w-4" />
      </div>
      <div className="min-w-0 flex-1">
        <div className="truncate text-sm font-semibold text-[var(--text)]">{artifact.title}</div>
        <div className="text-xs text-[var(--muted)] tabular-nums">
          {artifact.language} · {lineCount} qator
        </div>
      </div>
      <span className="shrink-0 whitespace-nowrap text-xs font-semibold text-[var(--accent)]">
        Ochish
      </span>
    </button>
  );
};

export const UnifiedArtifactModal: React.FC<{
  artifact: ExtractedArtifact | null;
  onClose: () => void;
}> = ({ artifact, onClose }) => {
  const supportsPreview = artifact?.kind === 'HTML' || artifact?.kind === 'SVG';
  const [tab, setTab] = useState<'preview' | 'code'>(supportsPreview ? 'preview' : 'code');
  const [copied, setCopied] = useState(false);

  React.useEffect(() => {
    setTab(artifact?.kind === 'HTML' || artifact?.kind === 'SVG' ? 'preview' : 'code');
    setCopied(false);
  }, [artifact]);

  if (!artifact) return null;

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(artifact.content);
      setCopied(true);
      setTimeout(() => setCopied(false), 1500);
    } catch {
      // ignore clipboard restrictions
    }
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={artifact.title}
      className="fixed inset-0 z-50 flex items-end justify-center bg-black/65 p-0 backdrop-blur-sm sm:items-center sm:p-4"
    >
      <div className="flex max-h-[88vh] w-full max-w-2xl flex-col rounded-t-3xl border border-[var(--border)] bg-[var(--surface)] shadow-2xl sm:rounded-3xl">
        <div className="flex items-center justify-between gap-3 border-b border-[var(--border-subtle)] px-5 py-4">
          <div className="min-w-0">
            <h3 className="truncate text-base font-bold text-[var(--text)]">{artifact.title}</h3>
            <p className="font-mono-code text-xs uppercase text-[var(--accent)]">{artifact.language}</p>
          </div>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={handleCopy}
              aria-label="Kodni nusxalash"
              className="inline-flex min-h-[40px] items-center gap-1.5 rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 py-1.5 text-xs font-semibold text-[var(--text)]"
            >
              {copied ? <Check className="h-4 w-4 text-[var(--success)]" /> : <Copy className="h-4 w-4" />}
              <span>{copied ? 'Nusxalandi' : 'Nusxalash'}</span>
            </button>
            <button
              type="button"
              onClick={onClose}
              aria-label="Yopish"
              className="flex h-10 w-10 items-center justify-center rounded-xl border border-[var(--border)] text-[var(--muted)] hover:text-[var(--text)]"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </div>

        {supportsPreview && (
          <div className="flex items-center gap-2 border-b border-[var(--border-subtle)] px-5 py-2.5">
            <button
              type="button"
              onClick={() => setTab('preview')}
              className={`min-h-[36px] rounded-lg px-3 py-1 text-xs font-semibold ${
                tab === 'preview'
                  ? 'bg-[var(--accent-soft)] text-[var(--accent)]'
                  : 'text-[var(--muted)]'
              }`}
            >
              Ko'rinish
            </button>
            <button
              type="button"
              onClick={() => setTab('code')}
              className={`min-h-[36px] rounded-lg px-3 py-1 text-xs font-semibold ${
                tab === 'code'
                  ? 'bg-[var(--accent-soft)] text-[var(--accent)]'
                  : 'text-[var(--muted)]'
              }`}
            >
              Kod
            </button>
          </div>
        )}

        <div className="overflow-y-auto p-5">
          {artifact.kind === 'DIFF' ? (
            <UnifiedDiffViewer diffText={artifact.content} />
          ) : supportsPreview && tab === 'preview' ? (
            <iframe
              title={artifact.title}
              sandbox=""
              srcDoc={
                artifact.kind === 'SVG'
                  ? `<!doctype html><html><body style="margin:0;padding:16px;background:#0b0e14;display:flex;justify-content:center">${artifact.content}</body></html>`
                  : `<!doctype html><html><body style="margin:0;padding:16px;background:#0b0e14;color:#f1f5ff;font-family:system-ui">${artifact.content}</body></html>`
              }
              className="h-72 w-full rounded-xl border border-[var(--border-subtle)] bg-[#0b0e14]"
            />
          ) : (
            <pre className="overflow-x-auto rounded-xl border border-[var(--border-subtle)] bg-[var(--code-bg)] p-4 font-mono-code text-xs leading-relaxed text-slate-200">
              <code>{artifact.content}</code>
            </pre>
          )}
        </div>
      </div>
    </div>
  );
};
