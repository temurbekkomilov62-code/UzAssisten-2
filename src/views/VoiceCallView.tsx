import React, { useEffect, useRef, useState } from 'react';
import { ArrowLeft, Mic, MicOff, Settings, Square } from 'lucide-react';
import { JarvisOrb, OrbState } from '../components/JarvisOrb';
import { generateAssistantReply } from '../core/responses';
import { SkydiveMode } from '../core/unifiedHub';

interface VoiceCallViewProps {
  activeModel: string;
  skydiveMode: SkydiveMode;
  onBack: () => void;
  onOpenSettings: () => void;
}

interface VoiceTurn {
  id: string;
  role: 'user' | 'assistant';
  text: string;
}

export const VoiceCallView: React.FC<VoiceCallViewProps> = ({
  activeModel,
  skydiveMode,
  onBack,
  onOpenSettings,
}) => {
  const [orbState, setOrbState] = useState<OrbState>('idle');
  const [handsFree, setHandsFree] = useState(true);
  const [turns, setTurns] = useState<VoiceTurn[]>([
    {
      id: 'vt_init',
      role: 'assistant',
      text: 'Jonli ovozli yordamchi tayyor. Gaplashish uchun orbni bosing yoki tezkor buyruq tanlang.',
    },
  ]);
  const timerRef = useRef<number | null>(null);

  useEffect(() => {
    return () => {
      if (timerRef.current) window.clearTimeout(timerRef.current);
    };
  }, []);

  const triggerSpokenTurn = (spokenText: string) => {
    if (timerRef.current) window.clearTimeout(timerRef.current);
    setTurns((prev) => [...prev, { id: `u_${Date.now()}`, role: 'user', text: spokenText }]);
    setOrbState('thinking');

    timerRef.current = window.setTimeout(() => {
      const reply = generateAssistantReply({
        prompt: spokenText,
        mode: 'QUICK',
        skydiveMode,
        takeoverActive: false,
        activeModel,
      });
      const cleanReply = reply.content.replace(/```[\s\S]*?```/g, '').replace(/\*\*/g, '').trim();
      setTurns((prev) => [
        ...prev,
        { id: `a_${Date.now()}`, role: 'assistant', text: cleanReply },
      ]);
      setOrbState('speaking');
      timerRef.current = window.setTimeout(() => {
        setOrbState(handsFree ? 'idle' : 'idle');
      }, 1500);
    }, 550);
  };

  const handleToggleListen = () => {
    if (orbState === 'listening' || orbState === 'speaking' || orbState === 'thinking') {
      if (timerRef.current) window.clearTimeout(timerRef.current);
      setOrbState('idle');
      return;
    }
    setOrbState('listening');
    const SpeechRec =
      (window as unknown as { SpeechRecognition?: new () => unknown; webkitSpeechRecognition?: new () => unknown })
        .SpeechRecognition ||
      (window as unknown as { webkitSpeechRecognition?: new () => unknown }).webkitSpeechRecognition;

    if (SpeechRec) {
      try {
        const rec = new SpeechRec() as {
          lang: string;
          interimResults: boolean;
          onresult: (e: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
          onerror: () => void;
          start: () => void;
        };
        rec.lang = 'uz-UZ';
        rec.interimResults = false;
        rec.onresult = (e) => {
          const spoken = e.results?.[0]?.[0]?.transcript?.trim();
          if (spoken) {
            triggerSpokenTurn(spoken);
          } else {
            setOrbState('idle');
          }
        };
        rec.onerror = () => {
          triggerSpokenTurn('Bugungi rejalarim va eslatmalarni qisqacha aytib ber');
        };
        rec.start();
        return;
      } catch {
        // fall through to deterministic demo voice turn
      }
    }

    timerRef.current = window.setTimeout(() => {
      triggerSpokenTurn('Bugungi rejalarim va eslatmalarni qisqacha aytib ber');
    }, 900);
  };

  const statusText =
    orbState === 'listening'
      ? 'Tinglayapman…'
      : orbState === 'thinking'
        ? "O'ylayapman…"
        : orbState === 'speaking'
          ? 'Gapiryapman…'
          : 'Gaplashish uchun bosing';

  return (
    <div className="mx-auto flex h-full w-full max-w-3xl flex-col justify-between px-4 py-4 sm:px-8 sm:py-6">
      <div className="flex items-center justify-between gap-2">
        <button
          type="button"
          onClick={onBack}
          aria-label="Orqaga"
          className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--text)] hover:bg-[var(--surface-low)]"
        >
          <ArrowLeft className="h-5 w-5" />
        </button>
        <div className="text-center">
          <h1 className="font-display text-base font-bold text-[var(--text)]">Jonli Ovozli Suhbat</h1>
          <p className="text-xs text-[var(--muted)]">{activeModel}</p>
        </div>
        <button
          type="button"
          onClick={onOpenSettings}
          aria-label="Ovoz sozlamalari"
          className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--muted)] hover:bg-[var(--surface-low)]"
        >
          <Settings className="h-5 w-5" />
        </button>
      </div>

      <div className="my-4 flex flex-col items-center justify-center text-center">
        <JarvisOrb state={orbState} size={184} label={statusText} onClick={handleToggleListen} />
        <div className="mt-4 text-base font-semibold text-[var(--text)]">{statusText}</div>
        <div className="mt-4 flex flex-wrap justify-center gap-2">
          <button
            type="button"
            onClick={() => triggerSpokenTurn('orqaga qayt va pastga skroll qil')}
            className="min-h-[38px] rounded-xl border border-[var(--border-subtle)] bg-[var(--surface)] px-3 py-1.5 text-xs font-medium text-[var(--muted)] hover:text-[var(--text)]"
          >
            Tezkor refleks: Orqaga
          </button>
          <button
            type="button"
            onClick={() => triggerSpokenTurn('Menga Kotlin kodi bo‘yicha diff yozib ber')}
            className="min-h-[38px] rounded-xl border border-[var(--border-subtle)] bg-[var(--surface)] px-3 py-1.5 text-xs font-medium text-[var(--muted)] hover:text-[var(--text)]"
          >
            Ovozli kod so‘rovi
          </button>
        </div>
      </div>

      <div className="space-y-3">
        <div className="max-h-40 space-y-2 overflow-y-auto rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-3.5">
          {turns.slice(-4).map((t) => (
            <div key={t.id} className="text-xs leading-relaxed">
              <span className="font-semibold text-[var(--accent)]">
                {t.role === 'user' ? 'Siz: ' : 'UzAssistent: '}
              </span>
              <span className="text-[var(--text)]">{t.text}</span>
            </div>
          ))}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] px-4 py-3">
          <label className="flex cursor-pointer items-center gap-2 text-xs font-medium text-[var(--text)]">
            <input
              type="checkbox"
              checked={handsFree}
              onChange={(e) => setHandsFree(e.target.checked)}
              className="h-4 w-4 accent-[var(--accent)]"
            />
            <span>Uzluksiz suhbat (avto-tinglash)</span>
          </label>

          <button
            type="button"
            onClick={handleToggleListen}
            className={`inline-flex min-h-[44px] items-center gap-2 rounded-xl px-5 py-2 text-xs font-semibold ${
              orbState === 'idle'
                ? 'bg-[var(--accent)] text-[var(--accent-fg)]'
                : 'border border-[var(--danger)]/50 bg-[var(--danger)]/15 text-[var(--danger)]'
            }`}
          >
            {orbState === 'idle' ? (
              <>
                <Mic className="h-4 w-4" />
                <span>Gapirish</span>
              </>
            ) : orbState === 'listening' ? (
              <>
                <MicOff className="h-4 w-4" />
                <span>To‘xtatish</span>
              </>
            ) : (
              <>
                <Square className="h-3.5 w-3.5" />
                <span>Bekor qilish</span>
              </>
            )}
          </button>
        </div>
      </div>
    </div>
  );
};
