import React, { useEffect, useRef } from 'react';
import type { JarvisOrbState } from '../types/models';

interface JarvisOrbProps {
  state: JarvisOrbState;
  size?: number;
  amplitude?: number;
  onClick?: () => void;
}

const STATE_PALETTE: Record<JarvisOrbState, [string, string, string]> = {
  IDLE: ['#38D3D8', '#8B7CFF', '#E09153'],
  LISTENING: ['#2DD4BF', '#38D3D8', '#8B7CFF'],
  THINKING: ['#8B7CFF', '#E09153', '#38D3D8'],
  SPEAKING: ['#E09153', '#8B7CFF', '#38D3D8'],
  AWAITING_CONFIRMATION: ['#E09153', '#F59E0B', '#C87B46'],
  BLOCKED: ['#FF5A67', '#991B1B', '#7A2D36'],
  ERROR: ['#FF5A67', '#7B879B', '#4A232B'],
};

export const JarvisOrb: React.FC<JarvisOrbProps> = ({
  state,
  size = 180,
  amplitude = 0.25,
  onClick,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let rafId = 0;
    const dpr = window.devicePixelRatio || 1;
    canvas.width = size * dpr;
    canvas.height = size * dpr;
    ctx.scale(dpr, dpr);

    const start = performance.now();

    const draw = (now: number) => {
      const t = (now - start) / 1000;
      const cx = size / 2;
      const cy = size / 2;
      const baseR = size * 0.34;
      const [c1, c2, c3] = STATE_PALETTE[state];

      ctx.clearRect(0, 0, size, size);

      // Ambient outer glow
      const speed = state === 'THINKING' ? 2.4 : state === 'LISTENING' || state === 'SPEAKING' ? 1.8 : 0.8;
      const pulse = 1 + Math.sin(t * speed * 2) * (state === 'IDLE' ? 0.03 : 0.06 + amplitude * 0.08);
      const glow = ctx.createRadialGradient(cx, cy, baseR * 0.25, cx, cy, size * 0.49);
      glow.addColorStop(0, `${c1}44`);
      glow.addColorStop(0.55, `${c2}22`);
      glow.addColorStop(1, 'transparent');
      ctx.fillStyle = glow;
      ctx.beginPath();
      ctx.arc(cx, cy, size * 0.49, 0, Math.PI * 2);
      ctx.fill();

      // Rotating segmented outer ring
      ctx.save();
      ctx.translate(cx, cy);
      ctx.rotate(t * (state === 'THINKING' ? 1.4 : 0.35));
      for (let i = 0; i < 3; i++) {
        ctx.beginPath();
        const a0 = i * ((Math.PI * 2) / 3) + 0.15;
        const a1 = a0 + 1.45;
        ctx.arc(0, 0, baseR * 1.18 * pulse, a0, a1);
        ctx.strokeStyle = i === 0 ? `${c1}CC` : i === 1 ? `${c2}AA` : `${c3}AA`;
        ctx.lineWidth = 2.2;
        ctx.lineCap = 'round';
        ctx.stroke();
      }
      ctx.restore();

      // Inner crisp core sphere
      const coreGrad = ctx.createLinearGradient(cx - baseR, cy - baseR, cx + baseR, cy + baseR);
      coreGrad.addColorStop(0, `${c3}E6`);
      coreGrad.addColorStop(0.5, `${c2}E6`);
      coreGrad.addColorStop(1, `${c1}E6`);

      ctx.beginPath();
      ctx.arc(cx, cy, baseR * 0.84 * pulse, 0, Math.PI * 2);
      ctx.fillStyle = '#0E121B';
      ctx.fill();
      ctx.lineWidth = 2;
      ctx.strokeStyle = coreGrad;
      ctx.stroke();

      // Animated harmonic wave / star emblem inside core
      ctx.save();
      ctx.translate(cx, cy);
      const bars = 24;
      for (let i = 0; i < bars; i++) {
        const angle = (i / bars) * Math.PI * 2 + t * 0.6;
        const wave =
          Math.sin(i * 1.5 + t * (state === 'SPEAKING' || state === 'LISTENING' ? 8 : 3)) *
          (state === 'IDLE' ? 3 : 8 + amplitude * 10);
        const rInner = baseR * 0.36;
        const rOuter = rInner + Math.abs(wave) + 3;
        ctx.beginPath();
        ctx.moveTo(Math.cos(angle) * rInner, Math.sin(angle) * rInner);
        ctx.lineTo(Math.cos(angle) * rOuter, Math.sin(angle) * rOuter);
        ctx.strokeStyle = i % 2 === 0 ? c1 : c2;
        ctx.lineWidth = 2;
        ctx.lineCap = 'round';
        ctx.stroke();
      }
      ctx.restore();

      // Center core dot
      const centerGrad = ctx.createRadialGradient(cx, cy, 1, cx, cy, baseR * 0.24);
      centerGrad.addColorStop(0, '#FFFFFF');
      centerGrad.addColorStop(0.4, c1);
      centerGrad.addColorStop(1, `${c2}00`);
      ctx.fillStyle = centerGrad;
      ctx.beginPath();
      ctx.arc(cx, cy, baseR * 0.24, 0, Math.PI * 2);
      ctx.fill();

      rafId = requestAnimationFrame(draw);
    };

    rafId = requestAnimationFrame(draw);
    return () => cancelAnimationFrame(rafId);
  }, [state, size, amplitude]);

  return (
    <button
      type="button"
      onClick={onClick}
      className="relative inline-flex items-center justify-center rounded-full focus:outline-none focus-visible:ring-2 focus-visible:ring-[#38D3D8] transition-transform active:scale-95 cursor-pointer"
      style={{ width: size, height: size }}
      aria-label={`Jarvis Orb: ${state}`}
    >
      <canvas ref={canvasRef} style={{ width: size, height: size }} />
    </button>
  );
};
