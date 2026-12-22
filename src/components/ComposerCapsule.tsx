import React, { useRef, useState } from 'react';
import {
  ArrowUp,
  Cpu,
  FileText,
  Globe,
  Mic,
  MicOff,
  Paperclip,
  Search,
  SlidersHorizontal,
  Square,
  X,
  Zap,
} from 'lucide-react';
import { Attachment, SearchFocus, SearchMode } from '../types/models';
import { useApp } from '../services/AppContext';

interface ComposerCapsuleProps {
  value: string;
  onChange: (val: string) => void;
  attachments: Attachment[];
  onAddAttachments: (files: Attachment[]) => void;
  onRemoveAttachment: (id: string) => void;
  onSubmit: () => void;
  placeholder?: string;
}

export const ComposerCapsule: React.FC<ComposerCapsuleProps> = ({
  value,
  onChange,
  attachments,
  onAddAttachments,
  onRemoveAttachment,
  onSubmit,
  placeholder,
}) => {
  const {
    strings,
    selectedMode,
    setSelectedMode,
    selectedFocus,
    setSelectedFocus,
    isGenerating,
    stopGeneration,
    readAttachmentFile,
    showToast,
  } = useApp();

  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [showModePopover, setShowModePopover] = useState(false);
  const [isDictating, setIsDictating] = useState(false);
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  const recRef = useRef<any>(null);

  const handleFiles = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const fileList = e.target.files;
    if (!fileList || fileList.length === 0) return;
    const loaded: Attachment[] = [];
    for (const file of Array.from(fileList).slice(0, 5)) {
      loaded.push(await readAttachmentFile(file));
    }
    onAddAttachments(loaded);
    e.target.value = '';
  };

  const toggleDictation = () => {
    if (isDictating) {
      recRef.current?.stop();
      setIsDictating(false);
      return;
    }
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const SpeechRec = (window as any).SpeechRecognition || (window as any).webkitSpeechRecognition;
    if (!SpeechRec) {
      showToast('Brauzer Web Speech API ni qo‘llab-quvvatlamaydi', 'error');
      return;
    }
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const rec: any = new SpeechRec();
    rec.lang = 'uz-UZ';
    rec.interimResults = false;
    rec.onresult = (evt: { results: ArrayLike<{ [0]: { transcript: string } }> }) => {
      const spoken = evt.results[0]?.[0]?.transcript ?? '';
      if (spoken) {
        onChange(value ? `${value} ${spoken}` : spoken);
      }
    };
    rec.onerror = () => setIsDictating(false);
    rec.onend = () => setIsDictating(false);
    recRef.current = rec;
    setIsDictating(true);
    rec.start();
  };

  const modeMeta: Record<SearchMode, { label: string; icon: React.ReactNode }> = {
    QUICK: { label: strings.modeQuick, icon: <Zap className="w-3.5 h-3.5 text-[#E09153]" /> },
    PRO: { label: strings.modePro, icon: <Cpu className="w-3.5 h-3.5 text-[#8B7CFF]" /> },
    DEEP: { label: strings.modeDeep, icon: <Search className="w-3.5 h-3.5 text-[#38D3D8]" /> },
  };

  const focusLabels: Record<SearchFocus, string> = {
    ALL: strings.focusAll,
    ACADEMIC: strings.focusAcademic,
    NEWS: strings.focusNews,
    VIDEO: strings.focusVideo,
    SOCIAL: strings.focusSocial,
    FINANCE: strings.focusFinance,
  };

  const canSend = value.trim().length > 0 || attachments.length > 0;

  return (
    <div className="relative w-full">
      {showModePopover && (
        <div className="absolute bottom-full mb-2.5 left-0 right-0 md:right-auto md:w-[390px] z-30 rounded-2xl bg-[var(--bg-surface)] border border-[var(--outline)] p-4 shadow-2xl space-y-3">
          <div>
            <div className="text-xs font-mono-code uppercase tracking-wider text-[var(--text-secondary)] mb-2">
              {strings.searchModeTitle}
            </div>
            <div className="grid grid-cols-3 gap-2">
              {(['QUICK', 'PRO', 'DEEP'] as SearchMode[]).map((m) => (
                <button
                  key={m}
                  type="button"
                  onClick={() => setSelectedMode(m)}
                  className={`flex flex-col items-start gap-1 p-2.5 rounded-xl border text-left transition-all cursor-pointer ${
                    selectedMode === m
                      ? 'border-[#8B7CFF] bg-[#8B7CFF]/15 text-[var(--text-primary)]'
                      : 'border-[var(--outline-variant)] bg-[var(--bg-surface-low)] text-[var(--text-secondary)] hover:border-[var(--outline)]'
                  }`}
                >
                  <div className="flex items-center gap-1.5 text-xs font-semibold">
                    {modeMeta[m].icon}
                    <span>{modeMeta[m].label}</span>
                  </div>
                </button>
              ))}
            </div>
          </div>

          <div>
            <div className="text-xs font-mono-code uppercase tracking-wider text-[var(--text-secondary)] mb-2">
              {strings.focusTitle}
            </div>
            <div className="flex flex-wrap gap-1.5">
              {(['ALL', 'ACADEMIC', 'NEWS', 'VIDEO', 'SOCIAL', 'FINANCE'] as SearchFocus[]).map((f) => (
                <button
                  key={f}
                  type="button"
                  onClick={() => setSelectedFocus(f)}
                  className={`px-2.5 py-1 rounded-lg text-xs font-medium border transition-colors cursor-pointer ${
                    selectedFocus === f
                      ? 'border-[#38D3D8] bg-[#38D3D8]/15 text-[#38D3D8]'
                      : 'border-[var(--outline-variant)] bg-[var(--bg-surface-low)] text-[var(--text-secondary)]'
                  }`}
                >
                  {focusLabels[f]}
                </button>
              ))}
            </div>
          </div>

          <div className="flex justify-end">
            <button
              type="button"
              onClick={() => setShowModePopover(false)}
              className="text-xs font-semibold text-[#8B7CFF] hover:underline cursor-pointer"
            >
              OK
            </button>
          </div>
        </div>
      )}

      <div className="rounded-3xl bg-[var(--bg-surface)] border border-[var(--outline)] focus-within:border-[#8B7CFF]/70 shadow-lg transition-colors p-3">
        {attachments.length > 0 && (
          <div className="flex flex-wrap gap-2 mb-2.5 px-1">
            {attachments.map((att) => (
              <div
                key={att.id}
                className="inline-flex items-center gap-2 pl-2 pr-1.5 py-1 rounded-xl bg-[var(--bg-surface-mid)] border border-[var(--outline-variant)] text-xs"
              >
                {att.kind === 'IMAGE' && att.base64Data ? (
                  <img
                    src={`data:${att.mimeType};base64,${att.base64Data}`}
                    alt={att.name}
                    className="w-6 h-6 rounded object-cover"
                  />
                ) : (
                  <FileText className="w-4 h-4 text-[#38D3D8]" />
                )}
                <span className="max-w-[140px] truncate text-[var(--text-primary)]">{att.name}</span>
                <button
                  type="button"
                  onClick={() => onRemoveAttachment(att.id)}
                  className="p-0.5 rounded-full hover:bg-white/10 text-[var(--text-secondary)] cursor-pointer"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </div>
            ))}
          </div>
        )}

        <textarea
          rows={1}
          value={value}
          onChange={(e) => onChange(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter' && !e.shiftKey) {
              e.preventDefault();
              if (canSend && !isGenerating) onSubmit();
            }
          }}
          placeholder={placeholder ?? strings.askPlaceholder}
          className="w-full resize-none bg-transparent px-2 py-1.5 text-[15px] text-[var(--text-primary)] placeholder:text-[var(--text-tertiary)] focus:outline-none max-h-36 overflow-y-auto"
        />

        <div className="flex items-center justify-between pt-2 mt-1 border-t border-[var(--outline-variant)]/50">
          <div className="flex items-center gap-1.5 flex-wrap">
            <input
              ref={fileInputRef}
              type="file"
              multiple
              accept="image/*,.txt,.md,.csv,.json,.py,.js,.ts,.tsx,.kt,.html,.xml,.sql"
              onChange={handleFiles}
              className="hidden"
            />
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-xl bg-[var(--bg-surface-mid)] hover:bg-[var(--bg-surface-high)] text-xs font-medium text-[var(--text-secondary)] hover:text-[var(--text-primary)] transition-colors cursor-pointer"
              title={strings.attachFile}
            >
              <Paperclip className="w-3.5 h-3.5" />
              <span className="hidden sm:inline">{strings.attachFile}</span>
            </button>

            <button
              type="button"
              onClick={() => setShowModePopover((v) => !v)}
              className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-xl bg-[var(--bg-surface-mid)] hover:bg-[var(--bg-surface-high)] text-xs font-medium text-[var(--text-primary)] border border-[var(--outline-variant)] transition-colors cursor-pointer"
            >
              {modeMeta[selectedMode].icon}
              <span>{modeMeta[selectedMode].label}</span>
              {selectedFocus !== 'ALL' && (
                <span className="inline-flex items-center gap-1 text-[11px] text-[#38D3D8] pl-1 border-l border-[var(--outline-variant)]">
                  <Globe className="w-3 h-3" />
                  {focusLabels[selectedFocus]}
                </span>
              )}
              <SlidersHorizontal className="w-3 h-3 text-[var(--text-secondary)] ml-0.5" />
            </button>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={toggleDictation}
              className={`p-2 rounded-full transition-colors cursor-pointer ${
                isDictating
                  ? 'bg-[#FF5A67]/20 text-[#FF5A67] animate-pulse'
                  : 'bg-[var(--bg-surface-mid)] text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
              }`}
              title={strings.statusMicReady}
            >
              {isDictating ? <MicOff className="w-4 h-4" /> : <Mic className="w-4 h-4" />}
            </button>

            {isGenerating ? (
              <button
                type="button"
                onClick={stopGeneration}
                className="w-9 h-9 rounded-full flex items-center justify-center bg-[#4A232B] border border-[#8C4652] text-[#F6DFE3] hover:brightness-110 cursor-pointer"
                title={strings.stop}
              >
                <Square className="w-3.5 h-3.5 fill-current" />
              </button>
            ) : (
              <button
                type="button"
                disabled={!canSend}
                onClick={onSubmit}
                className="w-9 h-9 rounded-full flex items-center justify-center bg-gradient-to-tr from-[#8B7CFF] to-[#38D3D8] text-white disabled:opacity-35 hover:brightness-110 active:scale-95 transition-all cursor-pointer"
                title={strings.send}
              >
                <ArrowUp className="w-4 h-4" />
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
