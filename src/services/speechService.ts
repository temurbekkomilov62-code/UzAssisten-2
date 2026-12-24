import { StorageService } from './storage';

let currentAudio: HTMLAudioElement | null = null;

export function stopSpeaking() {
  if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
    window.speechSynthesis.cancel();
  }
  if (currentAudio) {
    currentAudio.pause();
    currentAudio.src = '';
    currentAudio = null;
  }
}

export async function speakText(
  text: string,
  langTag: string = 'uz-UZ',
  onEnd?: () => void,
): Promise<void> {
  stopSpeaking();
  const clean = text.replace(/```[\s\S]*?```/g, ' kod ').replace(/[#*`_\[\]]/g, '').trim();
  if (!clean) {
    onEnd?.();
    return;
  }

  const voiceCfg = StorageService.getVoiceConfig();

  // Optional ElevenLabs TTS
  if (
    (voiceCfg.mode === 'ELEVENLABS' || voiceCfg.mode === 'AUTO') &&
    voiceCfg.elevenLabsApiKey.trim()
  ) {
    try {
      const resp = await fetch(
        `https://api.elevenlabs.io/v1/text-to-speech/${encodeURIComponent(voiceCfg.elevenLabsVoiceId || 'EXAVITQu4vr4xnSDxMaL')}`,
        {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'xi-api-key': voiceCfg.elevenLabsApiKey.trim(),
          },
          body: JSON.stringify({
            text: clean.slice(0, 1200),
            model_id: 'eleven_multilingual_v2',
          }),
        },
      );
      if (resp.ok) {
        const blob = await resp.blob();
        const url = URL.createObjectURL(blob);
        currentAudio = new Audio(url);
        currentAudio.onended = () => {
          URL.revokeObjectURL(url);
          onEnd?.();
        };
        currentAudio.onerror = () => onEnd?.();
        await currentAudio.play();
        return;
      }
    } catch {
      // fall through to system TTS
    }
  }

  // Optional OpenAI-compatible TTS
  if (
    (voiceCfg.mode === 'OPENAI_COMPAT' || voiceCfg.mode === 'AUTO') &&
    voiceCfg.ttsApiKey.trim()
  ) {
    try {
      const base = voiceCfg.ttsBaseUrl.replace(/\/+$/, '');
      const resp = await fetch(`${base}/audio/speech`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${voiceCfg.ttsApiKey.trim()}`,
        },
        body: JSON.stringify({
          model: voiceCfg.ttsModel || 'tts-1',
          voice: voiceCfg.ttsVoice || 'alloy',
          input: clean.slice(0, 1500),
        }),
      });
      if (resp.ok) {
        const blob = await resp.blob();
        const url = URL.createObjectURL(blob);
        currentAudio = new Audio(url);
        currentAudio.onended = () => {
          URL.revokeObjectURL(url);
          onEnd?.();
        };
        currentAudio.onerror = () => onEnd?.();
        await currentAudio.play();
        return;
      }
    } catch {
      // fall through to system TTS
    }
  }

  // Browser Web Speech Synthesis
  if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
    const utter = new SpeechSynthesisUtterance(clean.slice(0, 2000));
    utter.lang = langTag;
    utter.rate = 1.0;
    utter.onend = () => onEnd?.();
    utter.onerror = () => onEnd?.();
    window.speechSynthesis.speak(utter);
  } else {
    onEnd?.();
  }
}

export interface SpeechRecognizerHandle {
  stop: () => void;
}

export function isSpeechRecognitionSupported(): boolean {
  if (typeof window === 'undefined') return false;
  const w = window as unknown as Record<string, unknown>;
  return Boolean(w.SpeechRecognition || w.webkitSpeechRecognition);
}

export function startSpeechRecognition(params: {
  lang?: string;
  onInterim?: (text: string) => void;
  onFinal: (text: string) => void;
  onError?: (err: string) => void;
  onEnd?: () => void;
}): SpeechRecognizerHandle | null {
  const w = window as unknown as Record<string, unknown>;
  const Ctor = (w.SpeechRecognition || w.webkitSpeechRecognition) as
    | (new () => {
        lang: string;
        interimResults: boolean;
        continuous: boolean;
        onresult: ((ev: { results: ArrayLike<{ isFinal: boolean; 0: { transcript: string } }> }) => void) | null;
        onerror: ((ev: { error: string }) => void) | null;
        onend: (() => void) | null;
        start: () => void;
        stop: () => void;
      })
    | undefined;

  if (!Ctor) {
    params.onError?.('Browser speech recognition not supported');
    return null;
  }

  const rec = new Ctor();
  rec.lang = params.lang || 'uz-UZ';
  rec.interimResults = true;
  rec.continuous = false;

  let finalBuf = '';
  rec.onresult = (ev) => {
    let interim = '';
    for (let i = 0; i < ev.results.length; i++) {
      const res = ev.results[i];
      if (res.isFinal) finalBuf += res[0].transcript + ' ';
      else interim += res[0].transcript;
    }
    if (interim.trim()) params.onInterim?.(interim.trim());
    if (finalBuf.trim()) params.onFinal(finalBuf.trim());
  };
  rec.onerror = (ev) => params.onError?.(ev.error || 'mic_error');
  rec.onend = () => params.onEnd?.();
  try {
    rec.start();
  } catch {
    params.onError?.('Failed to start microphone');
  }
  return {
    stop: () => {
      try {
        rec.stop();
      } catch {
        // ignore
      }
    },
  };
}
