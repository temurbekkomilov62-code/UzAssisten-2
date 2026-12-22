import React, { useEffect, useRef, useState } from 'react';
import {
  ArrowLeft,
  Camera,
  CameraOff,
  Mic,
  MicOff,
  PhoneOff,
  RefreshCw,
} from 'lucide-react';
import { Attachment, ChatMessage } from '../types/models';
import { useApp } from '../services/AppContext';
import { JarvisOrb } from '../components/JarvisOrb';
import { completeAiWithFallback, transcribeWithWhisper } from '../services/aiProvider';

const VOICE_LANGS = [
  { code: 'uz-UZ', label: "O'zbek" },
  { code: 'ru-RU', label: 'Русский' },
  { code: 'en-US', label: 'English' },
];

export const VoiceCallScreen: React.FC = () => {
  const {
    state,
    strings,
    orbState,
    setOrbState,
    setRoute,
    speakText,
    stopSpeaking,
    showToast,
  } = useApp();

  const [voiceLang, setVoiceLang] = useState('uz-UZ');
  const [handsFree, setHandsFree] = useState(true);
  const [isListening, setIsListening] = useState(false);
  const [isProcessing, setIsProcessing] = useState(false);
  const [cameraOn, setCameraOn] = useState(false);
  const [audioLevel, setAudioLevel] = useState(0);
  const [transcript, setTranscript] = useState('');
  const [reply, setReply] = useState('');
  const [history, setHistory] = useState<Array<{ role: 'USER' | 'ASSISTANT'; text: string }>>([]);

  const videoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const micStreamRef = useRef<MediaStream | null>(null);
  const recorderRef = useRef<MediaRecorder | null>(null);
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  const speechRecRef = useRef<any>(null);
  const rafRef = useRef<number | null>(null);
  const handsFreeRef = useRef(handsFree);
  handsFreeRef.current = handsFree;

  // Cleanup camera & mic on unmount
  useEffect(() => {
    return () => {
      stopSpeaking();
      stopAllCapture();
    };
  }, [stopSpeaking]);

  const stopAllCapture = () => {
    if (rafRef.current) cancelAnimationFrame(rafRef.current);
    try {
      speechRecRef.current?.stop();
    } catch {
      // ignore
    }
    try {
      if (recorderRef.current && recorderRef.current.state !== 'inactive') {
        recorderRef.current.stop();
      }
    } catch {
      // ignore
    }
    micStreamRef.current?.getTracks().forEach((t) => t.stop());
    streamRef.current?.getTracks().forEach((t) => t.stop());
    micStreamRef.current = null;
    streamRef.current = null;
    setIsListening(false);
    setAudioLevel(0);
  };

  const toggleCamera = async () => {
    if (cameraOn) {
      streamRef.current?.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
      setCameraOn(false);
      return;
    }
    try {
      const media = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
      streamRef.current = media;
      setCameraOn(true);
      setTimeout(() => {
        if (videoRef.current) {
          videoRef.current.srcObject = media;
        }
      }, 60);
    } catch {
      showToast('Kamera ruxsati berilmadi', 'error');
    }
  };

  const captureVideoSnapshot = (): Attachment | null => {
    if (!cameraOn || !videoRef.current) return null;
    const video = videoRef.current;
    if (!video.videoWidth || !video.videoHeight) return null;
    const canvas = document.createElement('canvas');
    canvas.width = 640;
    canvas.height = Math.round((video.videoHeight / video.videoWidth) * 640);
    const ctx = canvas.getContext('2d');
    if (!ctx) return null;
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
    const dataUrl = canvas.toDataURL('image/jpeg', 0.72);
    return {
      id: 'cam_snap',
      name: 'camera_frame.jpg',
      mimeType: 'image/jpeg',
      kind: 'IMAGE',
      base64Data: dataUrl.split(',')[1],
    };
  };

  const processUserUtterance = async (spokenText: string) => {
    const clean = spokenText.trim();
    if (!clean) return;
    setTranscript(clean);
    setIsProcessing(true);
    setOrbState('THINKING');

    const snapshot = captureVideoSnapshot();
    const msgList: ChatMessage[] = [
      {
        id: 'v_sys',
        conversationId: 'voice',
        role: 'SYSTEM',
        content:
          'Siz UzAssistent jonli ovozli yordamchisisiz. Qisqa, tabiiy va tushunarli gapiring (markdown belgilarsiz).',
        createdAt: Date.now(),
      },
      ...history.slice(-6).map((h, idx) => ({
        id: `vh_${idx}`,
        conversationId: 'voice',
        role: h.role,
        content: h.text,
        createdAt: Date.now(),
      })),
      {
        id: 'v_usr',
        conversationId: 'voice',
        role: 'USER',
        content: clean,
        attachments: snapshot ? [snapshot] : [],
        createdAt: Date.now(),
      },
    ];

    try {
      const answer = await completeAiWithFallback(state.aiConfig, state.modelProfiles, msgList);
      setReply(answer);
      setHistory((prev) => [...prev, { role: 'USER', text: clean }, { role: 'ASSISTANT', text: answer }]);
      setIsProcessing(false);
      await speakText(answer);
    } catch (err) {
      setIsProcessing(false);
      setOrbState('ERROR');
      showToast(err instanceof Error ? err.message : 'Ovozli javob xatosi', 'error');
    }
  };

  const startAudioMeter = (stream: MediaStream) => {
    try {
      const audioCtx = new AudioContext();
      const src = audioCtx.createMediaStreamSource(stream);
      const analyser = audioCtx.createAnalyser();
      analyser.fftSize = 256;
      src.connect(analyser);
      const data = new Uint8Array(analyser.frequencyBinCount);
      const tick = () => {
        if (!micStreamRef.current) {
          audioCtx.close().catch(() => undefined);
          return;
        }
        analyser.getByteFrequencyData(data);
        const avg = data.reduce((a, b) => a + b, 0) / data.length / 255;
        setAudioLevel(Math.min(1, avg * 2.5));
        rafRef.current = requestAnimationFrame(tick);
      };
      tick();
    } catch {
      // ignore AudioContext restriction
    }
  };

  const startListening = async () => {
    stopSpeaking();
    const useWhisper =
      state.sttConfig.provider === 'CLOUD_WHISPER' &&
      Boolean(state.sttConfig.apiKey.trim() || state.aiConfig.apiKey.trim());

    if (useWhisper) {
      try {
        const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
        micStreamRef.current = stream;
        startAudioMeter(stream);
        const chunks: BlobPart[] = [];
        const recorder = new MediaRecorder(stream);
        recorderRef.current = recorder;
        recorder.ondataavailable = (e) => {
          if (e.data.size > 0) chunks.push(e.data);
        };
        recorder.onstop = async () => {
          stream.getTracks().forEach((t) => t.stop());
          micStreamRef.current = null;
          setIsListening(false);
          setAudioLevel(0);
          if (chunks.length === 0) return;
          const blob = new Blob(chunks, { type: 'audio/webm' });
          try {
            const text = await transcribeWithWhisper(blob, state.sttConfig, state.aiConfig.apiKey);
            if (text) await processUserUtterance(text);
          } catch (err) {
            showToast(err instanceof Error ? err.message : 'Whisper STT xatosi', 'error');
          }
        };
        setIsListening(true);
        setOrbState('LISTENING');
        recorder.start();
      } catch {
        showToast('Mikrofon ruxsati berilmadi', 'error');
      }
      return;
    }

    // Web Speech API
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const SpeechRec = (window as any).SpeechRecognition || (window as any).webkitSpeechRecognition;
    if (!SpeechRec) {
      showToast('Brauzer Web Speech API ni qo‘llab-quvvatlamaydi (Cloud Whisper tanlang)', 'error');
      return;
    }

    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      micStreamRef.current = stream;
      startAudioMeter(stream);
    } catch {
      // meter optional
    }

    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const rec: any = new SpeechRec();
    rec.lang = voiceLang;
    rec.interimResults = true;
    rec.onresult = (event: { results: ArrayLike<{ isFinal?: boolean; 0: { transcript: string } }> }) => {
      const last = event.results[event.results.length - 1];
      const txt = last?.[0]?.transcript ?? '';
      setTranscript(txt);
      if (last?.isFinal) {
        rec.stop();
        processUserUtterance(txt);
      }
    };
    rec.onerror = () => {
      setIsListening(false);
      setOrbState('IDLE');
    };
    rec.onend = () => {
      setIsListening(false);
      micStreamRef.current?.getTracks().forEach((t) => t.stop());
      micStreamRef.current = null;
      setAudioLevel(0);
    };
    speechRecRef.current = rec;
    setIsListening(true);
    setOrbState('LISTENING');
    rec.start();
  };

  const stopListening = () => {
    try {
      speechRecRef.current?.stop();
      if (recorderRef.current && recorderRef.current.state !== 'inactive') {
        recorderRef.current.stop();
      }
    } catch {
      // ignore
    }
    setIsListening(false);
    setOrbState('IDLE');
  };

  return (
    <div className="h-full flex flex-col justify-between bg-[#0B0E14] text-[#F1F5FF] relative overflow-hidden">
      {/* Ambient Backdrop */}
      <div
        className="absolute inset-0 pointer-events-none opacity-45"
        style={{
          background:
            'radial-gradient(circle at 20% 20%, rgba(139,124,255,0.18), transparent 45%), radial-gradient(circle at 80% 75%, rgba(56,211,216,0.16), transparent 50%), radial-gradient(circle at 50% 50%, rgba(224,145,83,0.10), transparent 60%)',
        }}
      />

      {/* Top Controls */}
      <div className="relative z-10 flex items-center justify-between px-4 py-3 border-b border-white/10">
        <div className="flex items-center gap-2.5">
          <button
            type="button"
            onClick={() => {
              stopSpeaking();
              stopAllCapture();
              setRoute('HOME');
            }}
            className="p-2 rounded-xl hover:bg-white/10 cursor-pointer"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <div>
            <div className="flex items-center gap-2">
              <span className="font-display font-bold text-base">{strings.voiceTitle}</span>
              <span className="px-2 py-0.5 rounded-full bg-[#2DD4BF]/15 border border-[#2DD4BF]/40 text-[#2DD4BF] font-mono-code text-[10px]">
                {strings.liveBadge}
              </span>
            </div>
            <div className="text-xs text-[#8E9BB5] font-mono-code">{state.aiConfig.model}</div>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <select
            value={voiceLang}
            onChange={(e) => setVoiceLang(e.target.value)}
            className="rounded-xl bg-[#141923] border border-[#2C364A] px-2.5 py-1.5 text-xs text-[#F1F5FF] focus:outline-none"
          >
            {VOICE_LANGS.map((l) => (
              <option key={l.code} value={l.code}>
                {l.label}
              </option>
            ))}
          </select>

          <button
            type="button"
            onClick={() => setHandsFree((v) => !v)}
            className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border text-xs font-medium cursor-pointer ${
              handsFree
                ? 'bg-[#8B7CFF]/20 border-[#8B7CFF]/50 text-[#F1F5FF]'
                : 'bg-[#141923] border-[#2C364A] text-[#8E9BB5]'
            }`}
          >
            <RefreshCw className="w-3.5 h-3.5" />
            <span className="hidden sm:inline">{strings.voiceHandsFree}</span>
          </button>
        </div>
      </div>

      {/* Main Center Stage */}
      <div className="relative z-10 flex-1 flex flex-col items-center justify-center px-6 py-4 gap-5">
        {cameraOn && (
          <div className="w-48 h-36 rounded-2xl overflow-hidden border border-[#38D3D8]/50 shadow-xl bg-black">
            <video ref={videoRef} autoPlay playsInline muted className="w-full h-full object-cover" />
          </div>
        )}

        <JarvisOrb
          state={isListening ? 'LISTENING' : isProcessing ? 'THINKING' : orbState}
          size={172}
          audioLevel={audioLevel}
          onClick={() => (isListening ? stopListening() : startListening())}
        />

        <div className="text-center space-y-2 max-w-xl">
          <div className="text-xs font-mono-code uppercase tracking-widest text-[#38D3D8]">
            {isListening
              ? strings.voiceListening
              : isProcessing
                ? strings.voiceThinking
                : orbState === 'SPEAKING'
                  ? strings.voiceSpeaking
                  : strings.voiceTapToSpeak}
          </div>

          {transcript && (
            <div className="rounded-2xl bg-[#141923]/90 border border-[#2C364A] px-4 py-2.5 text-sm text-[#F1F5FF]">
              “{transcript}”
            </div>
          )}

          {reply && (
            <div className="rounded-2xl bg-[#19202E]/90 border border-[#8B7CFF]/35 px-4 py-3 text-sm text-[#F1F5FF] leading-relaxed max-h-40 overflow-y-auto">
              {reply}
            </div>
          )}
        </div>
      </div>

      {/* Bottom Controls */}
      <div className="relative z-10 flex items-center justify-center gap-4 pb-8 pt-3 px-4">
        <button
          type="button"
          onClick={toggleCamera}
          className={`inline-flex items-center gap-2 px-4 py-3 rounded-2xl border text-xs font-semibold cursor-pointer ${
            cameraOn
              ? 'bg-[#38D3D8]/20 border-[#38D3D8] text-[#38D3D8]'
              : 'bg-[#141923] border-[#2C364A] text-[#8E9BB5] hover:text-white'
          }`}
        >
          {cameraOn ? <Camera className="w-4 h-4" /> : <CameraOff className="w-4 h-4" />}
          <span>{cameraOn ? strings.voiceCameraOn : strings.voiceCameraOff}</span>
        </button>

        <button
          type="button"
          onClick={() => (isListening ? stopListening() : startListening())}
          className={`w-16 h-16 rounded-full flex items-center justify-center transition-all shadow-xl cursor-pointer ${
            isListening
              ? 'bg-[#FF5A67] text-white scale-105'
              : 'bg-gradient-to-tr from-[#8B7CFF] to-[#38D3D8] text-white hover:brightness-110'
          }`}
        >
          {isListening ? <MicOff className="w-6 h-6" /> : <Mic className="w-6 h-6" />}
        </button>

        <button
          type="button"
          onClick={() => {
            stopSpeaking();
            stopAllCapture();
            setRoute('HOME');
          }}
          className="inline-flex items-center gap-2 px-4 py-3 rounded-2xl bg-[#4A232B] border border-[#8C4652] text-[#F6DFE3] text-xs font-semibold hover:brightness-110 cursor-pointer"
        >
          <PhoneOff className="w-4 h-4" />
          <span>{strings.voiceStopBtn}</span>
        </button>
      </div>
    </div>
  );
};
