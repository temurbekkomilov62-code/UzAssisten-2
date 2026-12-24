import React, { useEffect, useState } from 'react';
import { AlertTriangle, Check, ShieldAlert, X } from 'lucide-react';
import { DangerousActionPolicy } from '../domain/dangerousActionPolicy';
import type { PendingDangerousAction } from '../types/models';

export const UzStarLogo: React.FC<{ size?: number; className?: string }> = ({
  size = 34,
  className = '',
}) => (
  <img
    src="/assets/images/uz_assistent_logo.png"
    alt="UzAssistent"
    style={{ width: size, height: size }}
    className={`rounded-xl object-cover shrink-0 ${className}`}
  />
);

export const UserInitialsAvatar: React.FC<{
  name: string;
  avatarPath?: string;
  size?: number;
  onClick?: () => void;
}> = ({ name, avatarPath, size = 36, onClick }) => {
  const initials = name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() || '')
    .join('') || 'UA';

  return (
    <button
      type="button"
      onClick={onClick}
      style={{ width: size, height: size }}
      className="rounded-full overflow-hidden shrink-0 inline-flex items-center justify-center bg-gradient-to-br from-[#C87B46] via-[#8B7CFF] to-[#38D3D8] text-white font-semibold text-xs border border-white/20 cursor-pointer hover:brightness-110 transition"
      title={name}
    >
      {avatarPath ? (
        <img src={avatarPath} alt={name} className="w-full h-full object-cover" />
      ) : (
        <span>{initials}</span>
      )}
    </button>
  );
};

export function formatCompactTokens(tokens: number): string {
  if (tokens >= 1_000_000) return `${(tokens / 1_000_000).toFixed(1)}M`;
  if (tokens >= 1_000) return `${(tokens / 1_000).toFixed(1)}K`;
  return String(tokens);
}

export const DangerousActionSheetCard: React.FC<{
  pending: PendingDangerousAction;
  onConfirm: () => void;
  onCancel: () => void;
}> = ({ pending, onConfirm, onCancel }) => {
  const total = DangerousActionPolicy.CONFIRMATION_TIMEOUT_SECONDS;
  const [secondsLeft, setSecondsLeft] = useState(total);

  useEffect(() => {
    setSecondsLeft(total);
    const id = window.setInterval(() => {
      setSecondsLeft((prev) => {
        if (prev <= 1) {
          window.clearInterval(id);
          onCancel();
          return 0;
        }
        return prev - 1;
      });
    }, 1000);
    return () => window.clearInterval(id);
  }, [pending, total, onCancel]);

  return (
    <div className="rounded-2xl border border-[#7A2D36] bg-[#281318] p-4 shadow-lg text-[#F1F5FF] space-y-3">
      <div className="flex items-start gap-3">
        <div className="w-10 h-10 rounded-xl bg-[#FF5A67]/20 border border-[#FF5A67]/40 flex items-center justify-center shrink-0 text-[#FF7A85]">
          <ShieldAlert className="w-5 h-5" />
        </div>
        <div className="flex-1 min-w-0">
          <div className="flex items-center justify-between gap-2">
            <h4 className="font-display font-semibold text-base text-[#FF7A85]">
              {pending.question}
            </h4>
            <span className="font-mono-code text-xs px-2 py-0.5 rounded-full bg-[#FF5A67]/20 text-[#FF7A85]">
              {secondsLeft}s
            </span>
          </div>
          <p className="text-sm font-medium mt-1">{pending.title}</p>
          {pending.detail && (
            <p className="text-xs text-[#8E9BB5] mt-0.5 break-words">{pending.detail}</p>
          )}
        </div>
      </div>

      <div className="flex items-center gap-2 pt-1">
        <button
          type="button"
          onClick={onCancel}
          className="flex-1 h-11 rounded-full border border-[#8C4652] bg-[#4A232B]/70 text-[#F6DFE3] text-sm font-medium inline-flex items-center justify-center gap-1.5 hover:bg-[#4A232B] cursor-pointer"
        >
          <X className="w-4 h-4" />
          Yo&apos;q (Bekor qilish)
        </button>
        <button
          type="button"
          onClick={onConfirm}
          className="flex-1 h-11 rounded-full bg-[#2DD4BF] text-[#042F2E] text-sm font-semibold inline-flex items-center justify-center gap-1.5 hover:brightness-110 cursor-pointer"
        >
          <Check className="w-4 h-4" />
          Ha, bajarilsin
        </button>
      </div>
      <div className="flex items-center gap-1.5 text-[11px] text-[#8E9BB5]">
        <AlertTriangle className="w-3.5 h-3.5 text-[#E09153] shrink-0" />
        <span>Tasdiqsiz SMS, qo&apos;ng&apos;iroq va xabar yuborilmaydi.</span>
      </div>
    </div>
  );
};
