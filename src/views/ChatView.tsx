import React, { useEffect, useRef, useState } from 'react';
import {
  ArrowLeft,
  ArrowUp,
  Check,
  Copy,
  Mic,
  Paperclip,
  Radio,
  RotateCcw,
  Trash2,
} from 'lucide-react';
import {
  ArtifactPreviewCard,
  DiffActionCard,
  UnifiedArtifactModal,
  UnifiedModeRibbon,
  UnifiedThinkingBlock,
} from '../components/ThinkingAndArtifacts';
import { ChatMessage, Conversation, SearchMode } from '../core/responses';
import { extractArtifacts, ExtractedArtifact, SkydiveMode } from '../core/unifiedHub';

interface ChatViewProps {
  conversation: Conversation;
  skydiveMode: SkydiveMode;
  takeoverActive: boolean;
  onSelectSkydiveMode: (mode: SkydiveMode) => void;
  onPauseTakeover: () => void;
  onResumeTakeover: () => void;
  onSendMessage: (prompt: string, mode: SearchMode) => void;
  onApplyDiff: (messageId: string) => void;
  onRejectDiff: (messageId: string) => void;
  onDeleteMessage: (messageId: string) => void;
  onBack: () => void;
  onOpenVoiceCall: () => void;
}

function renderFormattedText(text: string): React.ReactNode {
  const parts = text.split(/(```[\s\S]*?```)/g);
  return parts.map((part, idx) => {
    if (part.startsWith('```') && part.endsWith('```')) {
      const inner = part.slice(3, -3).replace(/^[a-zA-Z0-9_+-]*\r?\n/, '');
      return (
        <pre
          key={idx}
          className="my-2.5 overflow-x-auto rounded-xl border border-[var(--border-subtle)] bg-[var(--code-bg)] p-3 font-mono-code text-xs leading-relaxed text-slate-200"
        >
          <code>{inner}</code>
        </pre>
      );
    }
    return (
      <div key={idx} className="space-y-1.5 whitespace-pre-wrap text-sm leading-relaxed text-[var(--text)]">
        {part.split('\n').map((line, lIdx) => {
          const boldParts = line.split(/(\*\*[^*]+\*\*|`[^`]+`)/g);
          return (
            <p key={lIdx} className="min-h-[1em]">
              {boldParts.map((seg, sIdx) => {
                if (seg.startsWith('**') && seg.endsWith('**')) {
                  return (
                    <strong key={sIdx} className="font-semibold text-[var(--text)]">
                      {seg.slice(2, -2)}
                    </strong>
                  );
                }
                if (seg.startsWith('`') && seg.endsWith('`')) {
                  return (
                    <code
                      key={sIdx}
                      className="rounded bg-[var(--surface-mid)] px-1.5 py-0.5 font-mono-code text-xs text-[var(--accent)]"
                    >
                      {seg.slice(1, -1)}
                    </code>
                  );
                }
                return <React.Fragment key={sIdx}>{seg}</React.Fragment>;
              })}
            </p>
          );
        })}
      </div>
    );
  });
}

export const ChatView: React.FC<ChatViewProps> = ({
  conversation,
  skydiveMode,
  takeoverActive,
  onSelectSkydiveMode,
  onPauseTakeover,
  onResumeTakeover,
  onSendMessage,
  onApplyDiff,
  onRejectDiff,
  onDeleteMessage,
  onBack,
  onOpenVoiceCall,
}) => {
  const [input, setInput] = useState('');
  const [mode, setMode] = useState<SearchMode>('QUICK');
  const [activeArtifact, setActiveArtifact] = useState<ExtractedArtifact | null>(null);
  const [copiedId, setCopiedId] = useState<string | null>(null);
  const bottomRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [conversation.messages.length]);

  const handleSubmit = (e?: React.FormEvent) => {
    e?.preventDefault();
    const clean = input.trim();
    if (!clean) return;
    onSendMessage(clean, mode);
    setInput('');
  };

  const handleCopyMessage = async (msg: ChatMessage) => {
    try {
      await navigator.clipboard.writeText(msg.content);
      setCopiedId(msg.id);
      setTimeout(() => setCopiedId(null), 1400);
    } catch {
      // ignore
    }
  };

  return (
    <div className="mx-auto flex h-full w-full max-w-4xl flex-col">
      <div className="border-b border-[var(--border-subtle)] bg-[var(--surface)] px-4 py-3">
        <div className="flex items-center justify-between gap-3">
          <div className="flex min-w-0 items-center gap-2">
            <button
              type="button"
              onClick={onBack}
              aria-label="Orqaga"
              className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl text-[var(--text)] hover:bg-[var(--surface-low)]"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
            <div className="min-w-0">
              <h2 className="font-display truncate text-base font-bold text-[var(--text)]">
                {conversation.title}
              </h2>
              <p className="text-xs text-[var(--muted)] tabular-nums">
                {conversation.messages.length} xabar · Yagona Hub
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={onOpenVoiceCall}
            className="inline-flex min-h-[40px] shrink-0 items-center gap-1.5 whitespace-nowrap rounded-xl border border-[var(--border)] bg-[var(--surface-low)] px-3 py-1.5 text-xs font-semibold text-[var(--accent)]"
          >
            <Radio className="h-4 w-4" />
            <span>Jonli ovoz</span>
          </button>
        </div>

        <div className="mt-2.5">
          <UnifiedModeRibbon
            mode={skydiveMode}
            takeoverActive={takeoverActive}
            onSelectMode={onSelectSkydiveMode}
            onPauseTakeover={onPauseTakeover}
            onResume={onResumeTakeover}
          />
        </div>
      </div>

      <div className="flex-1 space-y-5 overflow-y-auto px-4 py-5 sm:px-6">
        {conversation.messages.map((msg) => {
          if (msg.role === 'user') {
            return (
              <div key={msg.id} className="flex justify-end">
                <div className="max-w-[86%] rounded-2xl rounded-br-md border border-[var(--border-subtle)] bg-[var(--surface-mid)] px-4 py-3 text-sm text-[var(--text)]">
                  <p className="whitespace-pre-wrap leading-relaxed">{msg.content}</p>
                  {msg.attachments && msg.attachments.length > 0 && (
                    <div className="mt-2 font-mono-code text-xs text-[var(--muted)]">
                      Biriktirma: {msg.attachments.join(', ')}
                    </div>
                  )}
                </div>
              </div>
            );
          }

          const artifacts = extractArtifacts(msg.content);
          return (
            <div key={msg.id} className="space-y-3">
              {msg.thinkingSteps && msg.thinkingSteps.length > 0 && (
                <UnifiedThinkingBlock steps={msg.thinkingSteps} />
              )}

              <div className="rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface)] p-4">
                {renderFormattedText(msg.content)}

                {msg.sources && msg.sources.length > 0 && (
                  <div className="mt-3 border-t border-[var(--border-subtle)] pt-3">
                    <div className="mb-1 text-xs font-semibold text-[var(--muted)]">Manbalar</div>
                    <div className="flex flex-wrap items-center gap-2 text-xs text-[var(--accent)]">
                      {msg.sources.map((src, i) => (
                        <React.Fragment key={src.title}>
                          {i > 0 && <span className="text-[var(--muted)]">·</span>}
                          <span className="font-mono-code">{src.title}</span>
                        </React.Fragment>
                      ))}
                    </div>
                  </div>
                )}

                {msg.toolSteps && msg.toolSteps.length > 0 && (
                  <div className="mt-2.5 text-xs text-[var(--muted)]">
                    {msg.toolSteps.join(' · ')}
                  </div>
                )}

                <div className="mt-3 flex flex-wrap items-center gap-2 border-t border-[var(--border-subtle)] pt-2.5">
                  <button
                    type="button"
                    onClick={() => handleCopyMessage(msg)}
                    className="inline-flex min-h-[36px] items-center gap-1.5 rounded-lg px-2.5 py-1 text-xs font-medium text-[var(--muted)] hover:bg-[var(--surface-low)] hover:text-[var(--text)]"
                  >
                    {copiedId === msg.id ? (
                      <Check className="h-3.5 w-3.5 text-[var(--success)]" />
                    ) : (
                      <Copy className="h-3.5 w-3.5" />
                    )}
                    <span>{copiedId === msg.id ? 'Nusxalandi' : 'Nusxalash'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onSendMessage('Oxirgi javobni qisqacha xulosala', mode)}
                    className="inline-flex min-h-[36px] items-center gap-1.5 rounded-lg px-2.5 py-1 text-xs font-medium text-[var(--muted)] hover:bg-[var(--surface-low)] hover:text-[var(--text)]"
                  >
                    <RotateCcw className="h-3.5 w-3.5" />
                    <span>Qisqartir</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onDeleteMessage(msg.id)}
                    aria-label="Xabarni o'chirish"
                    className="ml-auto inline-flex min-h-[36px] items-center gap-1 rounded-lg px-2.5 py-1 text-xs font-medium text-[var(--muted)] hover:text-[var(--danger)]"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                  </button>
                </div>
              </div>

              {msg.diffPayload && (
                <DiffActionCard
                  diff={msg.diffPayload}
                  onApply={() => onApplyDiff(msg.id)}
                  onReject={() => onRejectDiff(msg.id)}
                />
              )}

              {artifacts.map((art) => (
                <ArtifactPreviewCard key={art.id} artifact={art} onOpen={setActiveArtifact} />
              ))}

              {msg.related && msg.related.length > 0 && (
                <div className="flex flex-wrap gap-2 pt-1">
                  {msg.related.map((rel) => (
                    <button
                      key={rel}
                      type="button"
                      onClick={() => onSendMessage(rel, mode)}
                      className="min-h-[38px] rounded-xl border border-[var(--border-subtle)] bg-[var(--surface-low)] px-3 py-1.5 text-left text-xs font-medium text-[var(--text)] transition-colors hover:border-[var(--accent)]"
                    >
                      {rel}
                    </button>
                  ))}
                </div>
              )}
            </div>
          );
        })}
        <div ref={bottomRef} />
      </div>

      <form onSubmit={handleSubmit} className="border-t border-[var(--border-subtle)] bg-[var(--bg)] px-4 py-3">
        <div className="tri-border rounded-2xl p-2.5">
          <div className="flex items-end gap-2">
            <label htmlFor="chat-reply-input" className="sr-only">
              Savol yozing
            </label>
            <textarea
              id="chat-reply-input"
              rows={1}
              value={input}
              onChange={(e) => setInput(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.shiftKey) {
                  e.preventDefault();
                  handleSubmit();
                }
              }}
              placeholder="Savol yozing…"
              className="max-h-28 flex-1 resize-none bg-transparent px-2 py-2 text-sm text-[var(--text)] placeholder:text-[var(--muted)] focus:outline-none"
            />
            <select
              aria-label="Qidiruv rejimi"
              value={mode}
              onChange={(e) => setMode(e.target.value as SearchMode)}
              className="min-h-[40px] rounded-xl border border-[var(--border-subtle)] bg-[var(--surface)] px-2 text-xs font-semibold text-[var(--muted)]"
            >
              <option value="QUICK">Tezkor</option>
              <option value="PRO">Pro</option>
              <option value="DEEP">Deep</option>
            </select>
            <button
              type="button"
              onClick={() => setInput("Menga HTML va SVG ko'rinishida hisobot yarat")}
              aria-label="Shablon qo'shish"
              className="hidden h-10 w-10 items-center justify-center rounded-xl text-[var(--muted)] hover:bg-[var(--surface-mid)] sm:flex"
            >
              <Paperclip className="h-4 w-4" />
            </button>
            <button
              type="button"
              onClick={onOpenVoiceCall}
              aria-label="Jonli ovoz"
              className="flex h-10 w-10 items-center justify-center rounded-xl text-[var(--muted)] hover:bg-[var(--surface-mid)] hover:text-[var(--text)]"
            >
              <Mic className="h-4 w-4" />
            </button>
            <button
              type="submit"
              aria-label="Yuborish"
              disabled={!input.trim()}
              className="flex h-10 w-10 items-center justify-center rounded-xl bg-[var(--accent)] text-[var(--accent-fg)] disabled:opacity-40"
            >
              <ArrowUp className="h-4 w-4" />
            </button>
          </div>
        </div>
      </form>

      <UnifiedArtifactModal artifact={activeArtifact} onClose={() => setActiveArtifact(null)} />
    </div>
  );
};
