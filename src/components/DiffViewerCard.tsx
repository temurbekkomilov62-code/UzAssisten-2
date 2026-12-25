import React, { useMemo, useState } from 'react';
import { Check, FileDiff, X } from 'lucide-react';
import { collapseDiffContext, computeLineDiff, countDiffStats } from '../domain/diffUtils';

export interface DiffViewerCardProps {
  filename: string;
  oldText: string;
  newText: string;
  modeLabel?: string;
  status?: 'pending' | 'applied' | 'rejected';
  summary?: string;
  onApply?: () => void;
  onReject?: () => void;
}

export const DiffViewerCard: React.FC<DiffViewerCardProps> = ({
  filename,
  oldText,
  newText,
  modeLabel,
  status,
  summary,
  onApply,
  onReject,
}) => {
  const [showAll, setShowAll] = useState(false);

  const { lines, stats, displayRows } = useMemo(() => {
    const computed = computeLineDiff(oldText, newText);
    const diffStats = countDiffStats(computed);
    const collapsed = showAll ? computed : collapseDiffContext(computed, 3);
    return { lines: computed, stats: diffStats, displayRows: collapsed };
  }, [oldText, newText, showAll]);

  const canToggleAll = lines.length > displayRows.length || showAll;

  return (
    <div className="rounded-2xl border border-[var(--outline)] bg-[#0C1118] overflow-hidden text-xs">
      <div className="flex flex-wrap items-center justify-between gap-2 px-3 py-2 bg-[#141C27] border-b border-white/10">
        <div className="flex items-center gap-2 min-w-0">
          <FileDiff className="w-3.5 h-3.5 text-[#38D3D8] shrink-0" />
          <span className="font-mono-code font-semibold text-[#E2E8F0] truncate">{filename}</span>
          {modeLabel && (
            <span className="px-1.5 py-0.5 rounded bg-white/10 text-[10px] font-mono-code text-[#CBD5E1]">
              {modeLabel}
            </span>
          )}
        </div>
        <div className="flex items-center gap-1.5 font-mono-code text-[10px] shrink-0">
          <span className="px-1.5 py-0.5 rounded bg-[#10B981]/20 text-[#34D399]">+{stats.added}</span>
          <span className="px-1.5 py-0.5 rounded bg-[#EF4444]/20 text-[#F87171]">-{stats.removed}</span>
          {status === 'applied' && (
            <span className="px-2 py-0.5 rounded-full bg-[#2DD4BF]/20 text-[#2DD4BF] font-sans font-semibold">
              Qo‘llandi
            </span>
          )}
          {status === 'rejected' && (
            <span className="px-2 py-0.5 rounded-full bg-[#EF4444]/20 text-[#FCA5A5] font-sans font-semibold">
              Bekor qilindi
            </span>
          )}
        </div>
      </div>

      {summary && (
        <div className="px-3 py-1.5 bg-[#101722] text-[11px] text-[#94A3B8] border-b border-white/5">
          {summary}
        </div>
      )}

      <div className="max-h-72 overflow-auto font-mono-code text-[11px] leading-5">
        {displayRows.length === 0 ? (
          <div className="p-3 text-[#94A3B8]">Hech qanday farq topilmadi.</div>
        ) : (
          displayRows.map((row, idx) => {
            if (row.kind === 'hunk') {
              return (
                <div
                  key={`hunk-${idx}`}
                  className="px-3 py-1 bg-[#162030] text-[#64748B] text-[10px] border-y border-white/5"
                >
                  {row.label}
                </div>
              );
            }

            const rowClass =
              row.kind === 'add'
                ? 'bg-[#10B981]/15 text-[#A7F3D0]'
                : row.kind === 'remove'
                  ? 'bg-[#EF4444]/15 text-[#FECACA]'
                  : 'text-[#CBD5E1]';
            const prefix = row.kind === 'add' ? '+' : row.kind === 'remove' ? '-' : ' ';
            const num = row.kind === 'add' ? row.newLine : row.oldLine;

            return (
              <div key={`line-${idx}`} className={`flex min-w-max ${rowClass}`}>
                <span className="w-9 shrink-0 select-none text-right pr-2 text-[#64748B] border-r border-white/5">
                  {num ?? ''}
                </span>
                <span className="w-5 shrink-0 select-none text-center font-bold">{prefix}</span>
                <span className="pr-4 whitespace-pre">{row.text || ' '}</span>
              </div>
            );
          })
        )}
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2 px-3 py-2 bg-[#141C27] border-t border-white/10">
        {canToggleAll ? (
          <button
            type="button"
            onClick={() => setShowAll((v) => !v)}
            className="text-[11px] text-[#94A3B8] hover:text-white cursor-pointer"
          >
            {showAll ? 'Faqat o‘zgarishlarni ko‘rsatish' : `Barcha ${lines.length} qatorni ko‘rish`}
          </button>
        ) : (
          <span className="text-[11px] text-[#64748B]">{lines.length} qator</span>
        )}

        {status === 'pending' && (onApply || onReject) && (
          <div className="flex items-center gap-2">
            {onReject && (
              <button
                type="button"
                onClick={onReject}
                className="inline-flex items-center gap-1 px-3 py-1 rounded-full bg-white/10 hover:bg-white/15 text-[#E2E8F0] font-medium cursor-pointer"
              >
                <X className="w-3 h-3" />
                <span>Bekor qilish</span>
              </button>
            )}
            {onApply && (
              <button
                type="button"
                onClick={onApply}
                className="inline-flex items-center gap-1 px-3 py-1 rounded-full bg-[#2DD4BF] hover:brightness-110 text-[#04211E] font-semibold cursor-pointer"
              >
                <Check className="w-3 h-3" />
                <span>Qo‘llash</span>
              </button>
            )}
          </div>
        )}
      </div>
    </div>
  );
};
