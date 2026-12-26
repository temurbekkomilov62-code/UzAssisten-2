import React from 'react';

export type OrbState = 'idle' | 'listening' | 'thinking' | 'speaking' | 'blocked';

interface JarvisOrbProps {
  state: OrbState;
  size?: number;
  label: string;
  onClick?: () => void;
}

export const JarvisOrb: React.FC<JarvisOrbProps> = ({ state, size = 152, label, onClick }) => {
  const ringColors =
    state === 'blocked'
      ? ['#FF5A67', '#E09153']
      : state === 'listening'
        ? ['#2DD4BF', '#38D3D8']
        : state === 'thinking'
          ? ['#8B7CFF', '#38D3D8']
          : state === 'speaking'
            ? ['#E09153', '#8B7CFF']
            : ['#38D3D8', '#8B7CFF'];

  const scaleClass =
    state === 'listening'
      ? 'scale-[1.04]'
      : state === 'thinking'
        ? 'scale-[1.02]'
        : state === 'speaking'
          ? 'scale-[1.05]'
          : 'scale-100';

  return (
    <button
      type="button"
      onClick={onClick}
      aria-label={label}
      style={{ width: size, height: size }}
      className={`group relative inline-flex items-center justify-center rounded-full focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-[var(--accent)] transition-transform duration-200 ${scaleClass}`}
    >
      <span
        aria-hidden="true"
        className="absolute inset-0 rounded-full opacity-35 blur-xl transition-opacity duration-300 group-hover:opacity-55"
        style={{
          background: `radial-gradient(circle, ${ringColors[0]} 0%, ${ringColors[1]} 55%, transparent 75%)`,
        }}
      />
      <svg
        width={size}
        height={size}
        viewBox="0 0 160 160"
        fill="none"
        aria-hidden="true"
        className="relative"
      >
        <defs>
          <linearGradient id="orbGradMain" x1="16" y1="16" x2="144" y2="144" gradientUnits="userSpaceOnUse">
            <stop offset="0%" stopColor={ringColors[0]} />
            <stop offset="100%" stopColor={ringColors[1]} />
          </linearGradient>
          <radialGradient id="orbCoreGrad" cx="50%" cy="42%" r="58%">
            <stop offset="0%" stopColor={ringColors[0]} stopOpacity="0.42" />
            <stop offset="65%" stopColor={ringColors[1]} stopOpacity="0.16" />
            <stop offset="100%" stopColor="#0B0E14" stopOpacity="0.92" />
          </radialGradient>
        </defs>
        <circle cx="80" cy="80" r="70" stroke="url(#orbGradMain)" strokeOpacity="0.28" strokeWidth="1.5" />
        <circle
          cx="80"
          cy="80"
          r="58"
          stroke="url(#orbGradMain)"
          strokeOpacity="0.65"
          strokeWidth="2"
          strokeDasharray={state === 'thinking' ? '14 8' : state === 'listening' ? '6 5' : undefined}
        />
        <circle cx="80" cy="80" r="46" fill="url(#orbCoreGrad)" stroke="url(#orbGradMain)" strokeWidth="1.2" />
        <path
          d="M80 54L85.8 74.2L106 80L85.8 85.8L80 106L74.2 85.8L54 80L74.2 74.2L80 54Z"
          fill="url(#orbGradMain)"
          fillOpacity="0.92"
        />
      </svg>
    </button>
  );
};
