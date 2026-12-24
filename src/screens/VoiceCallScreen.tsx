import React, { useEffect, useRef, useState } from 'react';
import {
  ArrowLeft,
  Camera,
  CameraOff,
  Mic,
  MicOff,
  PhoneOff,
  RefreshCw,
  Settings,
  Volume2,
} from 'lucide-react';
import { JarvisOrb } from '../components/JarvisOrb';
import { useApp } from '../context/AppContext';
import { ApiConfigPolicy } from '../domain/apiConfigPolicy';
import { runAskPipeline } from '../domain/askPipeline';
import { buildConnectorsSummary } from '../services/connectorsService';
import { DeviceWorkspaceService } from '../services/deviceWorkspace';
import { executeWebAppAction } from '../services/phoneAppsCatalog';
import {
  isSpeechRecognitionSupported,
  speakText,
  SpeechRecognizerHandle,
  startSpeechRecognition,
  stopSpeaking,
} from '../services/speechService';
import { StorageService } from '../services/storage';
import type { Attachment, ChatMessage, JarvisOrbState, PromptLang } from '../types/models';

export const VoiceCallScreen: React.FC = () => {
  const { t, lang, goBack, navigate, aiConfig, settings, memoryFacts, accountProfile } = useApp();

  const [voiceLang, setVoiceLang] = useState<'uz-UZ' | 'ru-RU' | 'en-US'>(
    lang === 'RU' ? 'ru-RU' : lang === 'EN' ? 'en-US' : 'uz-UZ',
  );
  const [orbState, setOrbState] = useState<JarvisOrbState>('IDLE');
  const [handsFree, setHandsFree] = useState(true);
  const [transcript, setTranscript] = useState('');
  const [replyText, setReplyText] = useState('');
  const [errorMsg, setErrorMsg] = useState('');
  const [cameraOn, setCameraOn] = useState(false);

  const historyRef = useRef<ChatMessage[]>([]);
  const recognizerRef = useRef<SpeechRecognizerHandle | null>(null);
  const abortRef = useRef<AbortController | null>(null);
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);

  useEffect(() => {
    return () => {
      recognizerRef.current?.stop();
      abortRef.current?.abort();
      stopSpeaking();
      streamRef.current?.getTracks().forEach((tr) => tr.stop());
    };
  }, []);

  const toggleCamera = async () => {
    if (cameraOn) {
      streamRef.current?.getTracks().forEach((tr) => tr.stop());
      streamRef.current = null;
      setCameraOn(false);
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
      streamRef.current = stream;
      setCameraOn(true);
      window.setTimeout(() => {
        if (videoRef.current) videoRef.current.srcObject = stream;
      }, 60);
    } catch {
      setErrorMsg('Kamera ruxsati berilmadi.');
    }
  };

  const captureCameraFrame = (): Attachment[] => {
    if (!cameraOn || !videoRef.current) return [];
    const video = videoRef.current;
    if (!video.videoWidth) return [];
    const canvas = document.createElement('canvas');
    canvas.width = Math.min(640, video.videoWidth);
    canvas.height = Math.round((canvas.width / video.videoWidth) * video.videoHeight);
    const ctx = canvas.getContext('2d');
    if (!ctx) return [];
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
    const dataUrl = canvas.toDataURL('image/jpeg', 0.75);
    return [
      {
        id: crypto.randomUUID(),
        name: 'camera_frame.jpg',
        mimeType: 'image/jpeg',
        uri: dataUrl,
        sizeBytes: dataUrl.length,
        base64Data: dataUrl.split(',')[1],
      },
    ];
  };

  const askVoiceQuestion = async (spoken: string) => {
    if (!ApiConfigPolicy.isConfigUsable(aiConfig)) {
      setErrorMsg(ApiConfigPolicy.ERROR_EMPTY_KEY);
      setOrbState('ERROR');
      return;
    }
    setOrbState('THINKING');
    setReplyText('');
    setErrorMsg('');

    const controller = new AbortController();
    abortRef.current = controller;
    const attachments = captureCameraFrame();

    const callLang: PromptLang = voiceLang.startsWith('ru')
      ? 'RU'
      : voiceLang.startsWith('en')
        ? 'EN'
        : 'UZ';
    const liveFilesSummary = await DeviceWorkspaceService.buildLiveFilesSummary();

    try {
      let fullReply = '';
      await runAskPipeline({
        history: historyRef.current,
        question: spoken,
        mode: 'QUICK',
        ctx: {
          date: new Date().toISOString().slice(0, 10),
          location: 'Tashkent',
          language: callLang,
          focus: 'ALL',
          memory: memoryFacts.map((m) => `- ${m.content}`).join('\n'),
          spaceInstructions: 'Ovozli muloqot: qisqa, tabiiy va aniq 1-3 gapda javob ber.',
          workspaceCapabilities: StorageService.buildWorkspaceBriefing(
            callLang,
            liveFilesSummary,
            buildConnectorsSummary(),
          ),
          fileContext: '',
          accountSummary: accountProfile.displayName || '',
          connectedAppsSummary: settings.connectedApps.join(', '),
          screenAgentSummary: cameraOn ? 'Live Camera Vision active' : 'Voice Call',
        },
        attachments,
        useTools: settings.agentToolsEnabled,
        useWebSearch: settings.webSearchFallbackEnabled,
        signal: controller.signal,
        callbacks: {
          onStatus: () => {},
          onToolStep: (step) => {
            if (!step.isBlocked && !step.isDangerous && step.actionPayload) {
              if (
                settings.autoRunAppActions &&
                (step.actionType === 'OPEN_APP' || step.actionType === 'APP_ACTION')
              ) {
                try {
                  executeWebAppAction(JSON.parse(step.actionPayload), settings.blockedApps);
                } catch {
                  // ignore
                }
              } else if (step.actionType === 'OPEN_URL') {
                const a = document.createElement('a');
                a.href = step.actionPayload;
                a.target = '_blank';
                a.rel = 'noopener noreferrer';
                a.click();
              }
            }
          },
          onSources: () => {},
          onToken: (chunk) => {
            fullReply += chunk;
            setReplyText(fullReply);
          },
          onRelated: () => {},
        },
      });

      historyRef.current = [
        ...historyRef.current.slice(-8),
        {
          id: Date.now(),
          conversationId: 0,
          role: 'USER',
          content: spoken,
          createdAt: Date.now(),
          sources: [],
          related: [],
          attachments: [],
          toolSteps: [],
        },
        {
          id: Date.now() + 1,
          conversationId: 0,
          role: 'ASSISTANT',
          content: fullReply,
          createdAt: Date.now() + 1,
          sources: [],
          related: [],
          attachments: [],
          toolSteps: [],
        },
      ];

      setOrbState('SPEAKING');
      speakText(fullReply, voiceLang, () => {
        setOrbState('IDLE');
        if (handsFree) {
          startListening();
        }
      });
    } catch (err) {
      if ((err as Error).name !== 'AbortError') {
        setErrorMsg((err as Error).message || t('err_unknown'));
        setOrbState('ERROR');
      }
    }
  };

  const startListening = () => {
    stopSpeaking();
    if (!isSpeechRecognitionSupported()) {
      setErrorMsg('Bu brauzerda Web Speech API ovoz aniqlash qo‘llab-quvvatlanmaydi.');
      setOrbState('ERROR');
      return;
    }
    setOrbState('LISTENING');
    setTranscript('');
    let capturedFinal = '';
    recognizerRef.current = startSpeechRecognition({
      lang: voiceLang,
      onInterim: (txt) => setTranscript(txt),
      onFinal: (txt) => {
        capturedFinal = txt;
        setTranscript(txt);
      },
      onError: () => setOrbState('IDLE'),
      onEnd: () => {
        if (capturedFinal.trim()) {
          askVoiceQuestion(capturedFinal.trim());
        } else {
          setOrbState('IDLE');
        }
      },
    });
  };

  const handleOrbTap = () => {
    if (orbState === 'LISTENING') {
      recognizerRef.current?.stop();
    } else if (orbState === 'SPEAKING') {
      stopSpeaking();
      setOrbState('IDLE');
    } else {
      startListening();
    }
  };

  return (
    <div className="flex flex-col h-full w-full bg-[var(--bg)] text-[var(--text-primary)]">
      {/* Header */}
      <header className="flex items-center justify-between px-4 py-3 max-w-2xl w-full mx-auto">
        <button
          type="button"
          onClick={goBack}
          className="p-2 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer"
        >
          <ArrowLeft className="w-5 h-5" />
        </button>

        <div className="flex items-center gap-1.5 bg-[var(--surface-low)] border border-[var(--outline-variant)] rounded-full p-1">
          {(['uz-UZ', 'ru-RU', 'en-US'] as const).map((code) => (
            <button
              key={code}
              type="button"
              onClick={() => setVoiceLang(code)}
              className={`px-2.5 py-1 rounded-full text-xs font-mono-code font-semibold cursor-pointer ${
                voiceLang === code ? 'bg-[#38D3D8] text-[#061317]' : 'text-[var(--text-secondary)]'
              }`}
            >
              {code.slice(0, 2).toUpperCase()}
            </button>
          ))}
        </div>

        <button
          type="button"
          onClick={() => navigate('settings')}
          className="p-2 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer"
        >
          <Settings className="w-5 h-5" />
        </button>
      </header>

      {/* Center Stage */}
      <div className="flex-1 flex flex-col items-center justify-center px-5 max-w-xl w-full mx-auto text-center space-y-5 overflow-y-auto">
        {cameraOn && (
          <div className="w-48 h-32 rounded-2xl overflow-hidden border border-[#38D3D8]/50 bg-black shadow-lg">
            <video ref={videoRef} autoPlay playsInline muted className="w-full h-full object-cover" />
          </div>
        )}

        <JarvisOrb
          state={orbState}
          size={210}
          amplitude={orbState === 'SPEAKING' || orbState === 'LISTENING' ? 0.6 : 0.15}
          onClick={handleOrbTap}
        />

        <div className="text-xs font-mono-code uppercase tracking-wider text-[#38D3D8]">
          {orbState === 'LISTENING'
            ? t('orb_status_listening')
            : orbState === 'THINKING'
              ? t('orb_status_thinking')
              : orbState === 'SPEAKING'
                ? t('orb_status_speaking')
                : orbState === 'ERROR'
                  ? t('orb_status_error')
                  : t('orb_status_ready')}
        </div>

        {transcript && (
          <p className="text-base font-medium text-[var(--text-primary)] max-w-md">
            &ldquo;{transcript}&rdquo;
          </p>
        )}

        {replyText && (
          <div className="w-full rounded-2xl uz-soft-border p-4 text-sm text-left leading-relaxed max-h-44 overflow-y-auto">
            {replyText}
          </div>
        )}

        {errorMsg && (
          <div className="text-xs text-[#FF7A85] bg-[#281318] border border-[#7A2D36] px-4 py-2 rounded-xl">
            {errorMsg}
          </div>
        )}
      </div>

      {/* Bottom Controls */}
      <div className="pb-8 pt-3 px-6 flex items-center justify-center gap-4">
        <button
          type="button"
          onClick={() => setHandsFree((v) => !v)}
          className={`h-12 px-4 rounded-full border text-xs font-medium inline-flex items-center gap-1.5 cursor-pointer ${
            handsFree
              ? 'bg-[#2DD4BF]/15 border-[#2DD4BF]/50 text-[#2DD4BF]'
              : 'bg-[var(--surface-low)] border-[var(--outline)] text-[var(--text-secondary)]'
          }`}
        >
          <RefreshCw className="w-4 h-4" />
          <span>Auto</span>
        </button>

        <button
          type="button"
          onClick={toggleCamera}
          className={`w-12 h-12 rounded-full border flex items-center justify-center cursor-pointer ${
            cameraOn
              ? 'bg-[#38D3D8]/20 border-[#38D3D8] text-[#38D3D8]'
              : 'bg-[var(--surface-low)] border-[var(--outline)] text-[var(--text-secondary)]'
          }`}
          title="Camera Vision"
        >
          {cameraOn ? <Camera className="w-5 h-5" /> : <CameraOff className="w-5 h-5" />}
        </button>

        <button
          type="button"
          onClick={handleOrbTap}
          className={`w-16 h-16 rounded-full flex items-center justify-center text-white shadow-xl cursor-pointer ${
            orbState === 'LISTENING'
              ? 'bg-[#2DD4BF] text-[#042F2E]'
              : orbState === 'SPEAKING'
                ? 'bg-[#E09153]'
                : 'uz-primary-cta'
          }`}
        >
          {orbState === 'LISTENING' ? (
            <Mic className="w-7 h-7" />
          ) : orbState === 'SPEAKING' ? (
            <Volume2 className="w-7 h-7" />
          ) : (
            <MicOff className="w-7 h-7" />
          )}
        </button>

        <button
          type="button"
          onClick={() => {
            stopSpeaking();
            recognizerRef.current?.stop();
            goBack();
          }}
          className="w-12 h-12 rounded-full bg-[#FF5A67] text-white flex items-center justify-center hover:brightness-110 cursor-pointer"
          title={t('end_call')}
        >
          <PhoneOff className="w-5 h-5" />
        </button>
      </div>
    </div>
  );
};
