import React from 'react';
import { JarvisOrbState } from '../types/models';

interface JarvisOrbProps {
  state: JarvisOrbState;
  size?: number;
  audioLevel?: number; // 0..1
  onClick?: () => void;
}

const STATE_PALETTE: Record<
  JarvisOrbState,
  { primary: string; secondary: string; glow: string; ringSpeed: string }
> = {
  IDLE: {
    primary: '#8B7CFF',
    secondary: '#38D3D8',
    glow: 'rgba(139, 124, 255, 0.25)',
    ringSpeed: '18s',
  },
  LISTENING: {
    primary: '#38D3D8',
    secondary: '#2DD4BF',
    glow: 'rgba(56, 211, 216, 0.42)',
    ringSpeed: '8s',
  },
  THINKING: {
    primary: '#E09153',
    secondary: '#8B7CFF',
    glow: 'rgba(224, 145, 83, 0.36)',
    ringSpeed: '4s',
  },
  SPEAKING: {
    primary: '#2DD4BF',
    secondary: '#8B7CFF',
    glow: 'rgba(45, 212, 191, 0.44)',
    ringSpeed: '6s',
  },
  AWAITING_CONFIRMATION: {
    primary: '#E09153',
    secondary: '#FF7A85',
    glow: 'rgba(224, 145, 83, 0.4)',
    ringSpeed: '5s',
  },
  BLOCKED: {
    primary: '#FF5A67',
    secondary: '#E09153',
    glow: 'rgba(255, 90, 103, 0.35)',
    ringSpeed: '20s',
  },
  ERROR: {
    primary: '#FF5A67',
    secondary: '#FF7A85',
    glow: 'rgba(255, 90, 103, 0.42)',
    ringSpeed: '14s',
  },
};

export const JarvisOrb: React.FC<JarvisOrbProps> = ({
  state,
  size = 128,
  audioLevel = 0,
  onClick,
}) => {
  const pal = STATE_PALETTE[state];
  const scaleBoost = 1 + Math.min(0.22, audioLevel * 0.25);

  return (
    <button
      type="button"
      onClick={onClick}
      aria-label={`Jarvis status: ${state}`}
      style={{
        width: size,
        height: size,
        transform: `scale(${scaleBoost})`,
      }}
      className="relative flex items-center justify-center rounded-full transition-transform duration-150 focus:outline-none cursor-pointer group"
    >
      {/* Ambient Halo */}
      <span
        style={{
          background: `radial-gradient(circle, ${pal.glow} 0%, transparent 70%)`,
        }}
        className="absolute -inset-6 rounded-full pointer-events-none animate-pulse-glow"
      />

      {/* Outer Orbit Ring */}
      <svg
        viewBox="0 0 120 120"
        style={{ animationDuration: pal.ringSpeed }}
        className="absolute inset-0 w-full h-full animate-orbit"
      >
        <defs>
          <linearGradient id={`orbRingA_${state}`} x1="0" y1="0" x2="1" y2="1">
            <stop offset="0%" stopColor={pal.primary} stopOpacity="0.95" />
            <stop offset="50%" stopColor={pal.secondary} stopOpacity="0.35" />
            <stop offset="100%" stopColor={pal.primary} stopOpacity="0.05" />
          </linearGradient>
        </defs>
        <circle
          cx="60"
          cy="60"
          r="54"
          fill="none"
          stroke={`url(#orbRingA_${state})`}
          strokeWidth="2"
          strokeDasharray="190 60"
          strokeLinecap="round"
        />
      </svg>

      {/* Counter-rotating Inner Ring */}
      <svg
        viewBox="0 0 120 120"
        className="absolute inset-2 w-[calc(100%-16px)] h-[calc(100%-16px)] animate-orbit-reverse"
      >
        <circle
          cx="60"
          cy="60"
          r="52"
          fill="none"
          stroke={pal.secondary}
          strokeOpacity="0.45"
          strokeWidth="1.4"
          strokeDasharray="70 40 20 40"
          strokeLinecap="round"
        />
      </svg>

      {/* Core Sphere */}
      <div
        style={{
          background: `radial-gradient(circle at 32% 30%, ${pal.secondary}, ${pal.primary} 62%, #0B0E14 100%)`,
          boxShadow: `0 0 28px ${pal.glow}, inset 0 0 18px rgba(255,255,255,0.22)`,
        }}
        className="relative w-[56%] h-[56%] rounded-full flex items-center justify-center border border-white/20 group-hover:scale-105 transition-transform"
      >
        <div className="w-[45%] h-[45%] rounded-full bg-white/20 blur-[4px]" />
      </div>
    </button>
  );
};
