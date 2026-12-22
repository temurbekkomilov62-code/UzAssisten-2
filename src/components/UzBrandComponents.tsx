import React, { useState } from 'react';
import { Sparkles } from 'lucide-react';

export const UzStarLogo: React.FC<{ size?: number; className?: string }> = ({
  size = 36,
  className = '',
}) => {
  const [imgErr, setImgErr] = useState(false);

  return (
    <div
      style={{ width: size, height: size }}
      className={`relative shrink-0 rounded-xl overflow-hidden flex items-center justify-center bg-gradient-to-br from-[#8B7CFF]/25 via-[#38D3D8]/20 to-[#E09153]/25 border border-[#8B7CFF]/35 shadow-sm ${className}`}
    >
      {!imgErr ? (
        <img
          src="/assets/uz_assistent_logo.png"
          alt="UzAssistent"
          referrerPolicy="no-referrer"
          onError={() => setImgErr(true)}
          className="w-full h-full object-cover"
        />
      ) : (
        <Sparkles className="w-1/2 h-1/2 text-[#38D3D8]" />
      )}
    </div>
  );
};

export const UserInitialsAvatar: React.FC<{
  name: string;
  avatarDataUrl?: string;
  size?: number;
}> = ({ name, avatarDataUrl, size = 38 }) => {
  const initials = (name || 'U')
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() ?? '')
    .join('') || 'U';

  return (
    <div
      style={{ width: size, height: size }}
      className="shrink-0 rounded-full overflow-hidden flex items-center justify-center bg-gradient-to-br from-[#8B7CFF] to-[#38D3D8] text-white font-display font-bold text-xs shadow-sm border border-white/15"
    >
      {avatarDataUrl ? (
        <img
          src={avatarDataUrl}
          alt={name}
          referrerPolicy="no-referrer"
          className="w-full h-full object-cover"
        />
      ) : (
        <span>{initials}</span>
      )}
    </div>
  );
};

export const ObsidianCard: React.FC<{
  children: React.ReactNode;
  className?: string;
  onClick?: () => void;
}> = ({ children, className = '', onClick }) => (
  <div
    onClick={onClick}
    className={`rounded-2xl bg-[var(--bg-surface-low)] border border-[var(--outline-variant)] transition-colors ${
      onClick ? 'cursor-pointer hover:border-[#8B7CFF]/45 hover:bg-[var(--bg-surface-mid)]' : ''
    } ${className}`}
  >
    {children}
  </div>
);

export const GradientPrimaryButton: React.FC<{
  children: React.ReactNode;
  onClick?: () => void;
  disabled?: boolean;
  className?: string;
  type?: 'button' | 'submit';
}> = ({ children, onClick, disabled, className = '', type = 'button' }) => (
  <button
    type={type}
    disabled={disabled}
    onClick={onClick}
    className={`inline-flex items-center justify-center gap-2 rounded-xl px-4 py-2.5 text-sm font-semibold text-white bg-gradient-to-r from-[#8B7CFF] via-[#6B63F6] to-[#38D3D8] hover:brightness-110 active:scale-[0.98] disabled:opacity-45 disabled:pointer-events-none transition-all shadow-sm cursor-pointer ${className}`}
  >
    {children}
  </button>
);
