import React, { useEffect, useRef, useState } from 'react';
import {
  ArrowLeft,
  Bell,
  Bot,
  Check,
  Copy,
  Download,
  ExternalLink,
  FileText,
  Globe,
  Maximize2,
  Mic,
  Pencil,
  Printer,
  RefreshCw,
  Share2,
  ShieldAlert,
  Sparkles,
  Trash2,
  Volume2,
  VolumeX,
  Wrench,
} from 'lucide-react';
import { Attachment, ChatMessage, ToolStep } from '../types/models';
import { useApp } from '../services/AppContext';
import { ComposerCapsule } from '../components/ComposerCapsule';
import { MarkdownRenderer } from '../components/MarkdownRenderer';
import { CanvasModal } from '../components/CanvasModal';
import { isDangerousStep } from '../domain/dangerousActionPolicy';

export const ChatScreen: React.FC = () => {
  const {
    state,
    strings,
    activeConversation,
    activeMessages,
    activeSpace,
    isGenerating,
    progress,
    speakingMessageId,
    setRoute,
    sendPrompt,
    regenerateAssistantMessage,
    editAndResendUserMessage,
    deleteMessage,
    confirmToolStep,
    declineToolStep,
    speakText,
    stopSpeaking,
    showToast,
  } = useApp();

  const [input, setInput] = useState('');
  const [attachments, setAttachments] = useState<Attachment[]>([]);
  const [editingMsgId, setEditingMsgId] = useState<string | null>(null);
  const [editingText, setEditingText] = useState('');
  const [copiedId, setCopiedId] = useState<string | null>(null);
  const [canvasData, setCanvasData] = useState<{ content: string; language: string; title: string } | null>(null);
  const bottomRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [activeMessages.length, isGenerating]);

  const handleExportMarkdown = () => {
    const title = activeConversation?.title ?? 'UzAssistent Suhbat';
    const md = [
      `# ${title}`,
      '',
      ...activeMessages.map((m) => `### ${m.role === 'USER' ? 'User' : 'UzAssistent'}\n\n${m.content}`),
    ].join('\n\n');
    const blob = new Blob([md], { type: 'text/markdown;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${title.replace(/[^a-zA-Z0-9_-]+/g, '_')}.md`;
    a.click();
    URL.revokeObjectURL(url);
    showToast('Markdown yuklab olindi', 'success');
  };

  const handleDownloadGeneratedFile = (fileId: string) => {
    const file = state.generatedFiles.find((f) => f.id === fileId);
    if (!file) {
      showToast('Fayl topilmadi', 'error');
      return;
    }
    const blob = new Blob([file.content], { type: file.mimeType });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = file.filename;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleCopy = (id: string, text: string) => {
    navigator.clipboard.writeText(text);
    setCopiedId(id);
    setTimeout(() => setCopiedId(null), 1800);
  };

  const handleSend = async () => {
    const txt = input;
    const atts = attachments;
    setInput('');
    setAttachments([]);
    await sendPrompt(txt, atts);
  };

  const renderToolStep = (msg: ChatMessage, step: ToolStep) => {
    const dangerous = isDangerousStep(step) && !step.confirmed && !step.cancelled;
    const isFile = step.actionType === 'OPEN_FILE' && step.actionPayload;
    const isImage = step.actionType === 'GENERATED_IMAGE' && step.actionPayload;
    const isUrl = step.actionType === 'OPEN_URL' && step.actionPayload;
    const isReminder = step.actionType === 'SET_REMINDER';
    const isBlocked = step.actionType === 'BLOCKED_APP';

    const imgId = isImage ? step.actionPayload!.split('|')[0] : '';
    const genImg = imgId ? state.generatedImages.find((im) => im.id === imgId) : undefined;

    return (
      <div
        key={step.id}
        className={`rounded-xl border p-3 text-xs space-y-2 ${
          isBlocked
            ? 'bg-[var(--danger-surface)] border-[var(--danger-border)] text-[var(--danger-text)]'
            : 'bg-[var(--bg-surface-low)] border-[var(--outline-variant)]'
        }`}
      >
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 font-mono-code">
            {isBlocked ? (
              <ShieldAlert className="w-3.5 h-3.5 text-[#FF5A67]" />
            ) : isReminder ? (
              <Bell className="w-3.5 h-3.5 text-[#E09153]" />
            ) : (
              <Wrench className="w-3.5 h-3.5 text-[#38D3D8]" />
            )}
            <span className="font-semibold text-[var(--text-primary)]">{step.toolName}</span>
            {step.inputSummary && (
              <span className="text-[var(--text-secondary)] truncate max-w-[200px]">• {step.inputSummary}</span>
            )}
          </div>
          <span className="font-mono-code text-[11px] text-[var(--text-secondary)]">{step.outputSummary}</span>
        </div>

        {isFile && (
          <button
            type="button"
            onClick={() => handleDownloadGeneratedFile(step.actionPayload!)}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[#38D3D8]/15 border border-[#38D3D8]/35 text-[#38D3D8] font-semibold hover:bg-[#38D3D8]/25 cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" />
            <span>{strings.downloadFile}: {step.inputSummary}</span>
          </button>
        )}

        {genImg && (
          <div className="space-y-2">
            <img
              src={genImg.dataUrl}
              alt={genImg.prompt}
              className="w-full max-w-sm rounded-xl border border-[var(--outline)] object-cover"
            />
            <a
              href={genImg.dataUrl}
              download={`uzassistent_${genImg.id}.png`}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[#8B7CFF]/15 border border-[#8B7CFF]/35 text-[#8B7CFF] font-semibold"
            >
              <Download className="w-3.5 h-3.5" />
              <span>{strings.downloadImage}</span>
            </a>
          </div>
        )}

        {isUrl && (
          <a
            href={step.actionPayload}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-1.5 text-[#38D3D8] hover:underline font-medium"
          >
            <ExternalLink className="w-3.5 h-3.5" />
            <span>{step.actionPayload}</span>
          </a>
        )}

        {dangerous && (
          <div className="pt-2 border-t border-[var(--outline-variant)] flex items-center justify-between gap-2">
            <span className="font-semibold text-[#E09153]">{strings.confirmDangerTitle}</span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => declineToolStep(msg.id, step.id)}
                className="px-3 py-1 rounded-lg bg-[var(--bg-surface-mid)] border border-[var(--outline)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
              >
                {strings.decline}
              </button>
              <button
                type="button"
                onClick={() => confirmToolStep(msg.id, step.id)}
                className="px-3 py-1 rounded-lg bg-[#8B7CFF] text-white font-semibold hover:brightness-110 cursor-pointer"
              >
                {strings.confirm}
              </button>
            </div>
          </div>
        )}
      </div>
    );
  };

  return (
    <div className="h-full flex flex-col">
      {/* Top Chat Header */}
      <div className="no-print shrink-0 flex items-center justify-between px-4 py-2.5 border-b border-[var(--outline-variant)] bg-[var(--bg-surface)]/80 backdrop-blur-md">
        <div className="flex items-center gap-2.5 min-w-0">
          <button
            type="button"
            onClick={() => setRoute('HOME')}
            className="p-2 rounded-xl hover:bg-[var(--bg-surface-mid)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
          >
            <ArrowLeft className="w-4 h-4" />
          </button>
          <div className="min-w-0">
            <div className="font-display font-semibold text-sm truncate">
              {activeSpace ? activeSpace.name : activeConversation?.title ?? strings.newChat}
            </div>
            <div className="text-[11px] font-mono-code text-[var(--text-secondary)] truncate">
              {state.aiConfig.model} • {activeConversation?.mode ?? 'PRO'}
            </div>
          </div>
        </div>

        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={handleExportMarkdown}
            className="p-2 rounded-xl hover:bg-[var(--bg-surface-mid)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
            title={strings.exportMd}
          >
            <FileText className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={() => window.print()}
            className="p-2 rounded-xl hover:bg-[var(--bg-surface-mid)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
            title={strings.exportPdf}
          >
            <Printer className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={() => setRoute('VOICE')}
            className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-xl bg-[#38D3D8]/15 border border-[#38D3D8]/35 text-[#38D3D8] text-xs font-semibold hover:bg-[#38D3D8]/25 cursor-pointer"
          >
            <Mic className="w-3.5 h-3.5" />
            <span className="hidden sm:inline">{strings.liveBadge}</span>
          </button>
        </div>
      </div>

      {/* Messages Stream */}
      <div className="flex-1 overflow-y-auto px-4 py-5">
        <div className="max-w-3xl mx-auto space-y-6">
          {activeMessages.length === 0 && (
            <div className="text-center py-14 space-y-3">
              <div className="inline-flex p-3 rounded-2xl bg-[#8B7CFF]/15 border border-[#8B7CFF]/35">
                <Bot className="w-7 h-7 text-[#8B7CFF]" />
              </div>
              <h2 className="font-display text-xl font-bold">
                {activeSpace ? activeSpace.name : strings.appName}
              </h2>
              <p className="text-sm text-[var(--text-secondary)] max-w-md mx-auto">
                {activeSpace ? activeSpace.description : strings.homeSubtitle}
              </p>
            </div>
          )}

          {activeMessages.map((msg) => {
            if (msg.role === 'USER') {
              const isEditing = editingMsgId === msg.id;
              return (
                <div key={msg.id} className="flex flex-col items-end gap-1.5 group">
                  <div className="max-w-[85%] rounded-2xl rounded-tr-sm bg-[#8B7CFF]/18 border border-[#8B7CFF]/35 px-4 py-3 text-[15px] text-[var(--text-primary)] space-y-2">
                    {isEditing ? (
                      <div className="space-y-2 min-w-[240px]">
                        <textarea
                          rows={3}
                          value={editingText}
                          onChange={(e) => setEditingText(e.target.value)}
                          className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] p-2 text-sm focus:outline-none"
                        />
                        <div className="flex justify-end gap-2">
                          <button
                            type="button"
                            onClick={() => setEditingMsgId(null)}
                            className="px-2.5 py-1 rounded-lg text-xs text-[var(--text-secondary)] cursor-pointer"
                          >
                            {strings.cancel}
                          </button>
                          <button
                            type="button"
                            onClick={async () => {
                              const txt = editingText;
                              setEditingMsgId(null);
                              await editAndResendUserMessage(msg.id, txt);
                            }}
                            className="px-3 py-1 rounded-lg bg-[#8B7CFF] text-white text-xs font-semibold cursor-pointer"
                          >
                            {strings.send}
                          </button>
                        </div>
                      </div>
                    ) : (
                      <>
                        {msg.attachments && msg.attachments.length > 0 && (
                          <div className="flex flex-wrap gap-2">
                            {msg.attachments.map((att) =>
                              att.kind === 'IMAGE' && att.base64Data ? (
                                <img
                                  key={att.id}
                                  src={`data:${att.mimeType};base64,${att.base64Data}`}
                                  alt={att.name}
                                  className="max-h-44 rounded-xl border border-white/15 object-cover"
                                />
                              ) : (
                                <span
                                  key={att.id}
                                  className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-[var(--bg-surface)] border border-[var(--outline-variant)] text-xs"
                                >
                                  <FileText className="w-3.5 h-3.5 text-[#38D3D8]" />
                                  {att.name}
                                </span>
                              ),
                            )}
                          </div>
                        )}
                        <div className="whitespace-pre-wrap leading-relaxed">{msg.content}</div>
                      </>
                    )}
                  </div>

                  {!isEditing && (
                    <div className="no-print flex items-center gap-1 opacity-0 group-hover:opacity-100 transition-opacity text-[var(--text-secondary)]">
                      <button
                        type="button"
                        onClick={() => handleCopy(msg.id, msg.content)}
                        className="p-1 rounded hover:bg-[var(--bg-surface-mid)] cursor-pointer"
                        title={strings.copy}
                      >
                        {copiedId === msg.id ? <Check className="w-3.5 h-3.5 text-[#2DD4BF]" /> : <Copy className="w-3.5 h-3.5" />}
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setEditingMsgId(msg.id);
                          setEditingText(msg.content);
                        }}
                        className="p-1 rounded hover:bg-[var(--bg-surface-mid)] cursor-pointer"
                        title={strings.edit}
                      >
                        <Pencil className="w-3.5 h-3.5" />
                      </button>
                      <button
                        type="button"
                        onClick={() => deleteMessage(msg.id)}
                        className="p-1 rounded hover:bg-[var(--bg-surface-mid)] hover:text-[#FF5A67] cursor-pointer"
                        title={strings.delete}
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  )}
                </div>
              );
            }

            // Assistant message
            const isSpeakingThis = speakingMessageId === msg.id;

            return (
              <div key={msg.id} className="space-y-3">
                {/* Sources Carousel */}
                {msg.sources && msg.sources.length > 0 && (
                  <div className="space-y-1.5">
                    <div className="flex items-center gap-1.5 text-xs font-mono-code uppercase tracking-wider text-[var(--text-secondary)]">
                      <Globe className="w-3.5 h-3.5 text-[#38D3D8]" />
                      <span>{strings.sourcesLabel} ({msg.sources.length})</span>
                    </div>
                    <div className="flex gap-2 overflow-x-auto pb-1 no-scrollbar">
                      {msg.sources.map((src) => (
                        <a
                          key={src.url}
                          href={src.url}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="shrink-0 w-52 rounded-xl bg-[var(--bg-surface-low)] border border-[var(--outline-variant)] hover:border-[#38D3D8]/50 p-2.5 space-y-1 transition-colors"
                        >
                          <div className="flex items-center justify-between gap-1.5">
                            <span className="font-mono-code text-[10px] px-1.5 py-0.5 rounded bg-[#38D3D8]/15 text-[#38D3D8]">
                              [{src.index}]
                            </span>
                            <span className="text-[11px] text-[var(--text-secondary)] truncate">{src.domain}</span>
                          </div>
                          <div className="text-xs font-semibold text-[var(--text-primary)] line-clamp-2">
                            {src.title}
                          </div>
                        </a>
                      ))}
                    </div>
                  </div>
                )}

                {/* Tool Steps */}
                {msg.toolSteps && msg.toolSteps.length > 0 && (
                  <div className="space-y-2">
                    {msg.toolSteps.map((step) => renderToolStep(msg, step))}
                  </div>
                )}

                {/* Streaming indicator */}
                {msg.isStreaming && progress.phase !== 'IDLE' && (
                  <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-[#8B7CFF]/12 border border-[#8B7CFF]/30 text-xs font-mono-code text-[#8B7CFF]">
                    <Sparkles className="w-3.5 h-3.5 animate-spin" />
                    <span>{progress.label}</span>
                  </div>
                )}

                {/* Assistant Content */}
                {msg.content && (
                  <div className="rounded-2xl bg-[var(--bg-surface-low)] border border-[var(--outline-variant)] p-4">
                    <MarkdownRenderer
                      content={msg.content}
                      sources={msg.sources}
                      onOpenCanvas={(code, lang) =>
                        setCanvasData({ content: code, language: lang, title: 'Code Artifact' })
                      }
                    />
                  </div>
                )}

                {/* Action Bar */}
                {!msg.isStreaming && msg.content && (
                  <div className="no-print flex flex-wrap items-center gap-1.5 text-xs text-[var(--text-secondary)]">
                    <button
                      type="button"
                      onClick={() => (isSpeakingThis ? stopSpeaking() : speakText(msg.content, msg.id))}
                      className="inline-flex items-center gap-1 px-2 py-1 rounded-lg hover:bg-[var(--bg-surface-mid)] hover:text-[var(--text-primary)] cursor-pointer"
                    >
                      {isSpeakingThis ? <VolumeX className="w-3.5 h-3.5 text-[#E09153]" /> : <Volume2 className="w-3.5 h-3.5" />}
                      <span>{isSpeakingThis ? strings.stopSpeaking : strings.speak}</span>
                    </button>

                    <button
                      type="button"
                      onClick={() => handleCopy(msg.id, msg.content)}
                      className="inline-flex items-center gap-1 px-2 py-1 rounded-lg hover:bg-[var(--bg-surface-mid)] hover:text-[var(--text-primary)] cursor-pointer"
                    >
                      {copiedId === msg.id ? <Check className="w-3.5 h-3.5 text-[#2DD4BF]" /> : <Copy className="w-3.5 h-3.5" />}
                      <span>{copiedId === msg.id ? strings.copied : strings.copy}</span>
                    </button>

                    <button
                      type="button"
                      onClick={() =>
                        setCanvasData({
                          content: msg.content,
                          language: 'markdown',
                          title: activeConversation?.title ?? 'Assistant Output',
                        })
                      }
                      className="inline-flex items-center gap-1 px-2 py-1 rounded-lg hover:bg-[var(--bg-surface-mid)] hover:text-[var(--text-primary)] cursor-pointer"
                    >
                      <Maximize2 className="w-3.5 h-3.5" />
                      <span>{strings.openCanvas}</span>
                    </button>

                    <button
                      type="button"
                      onClick={() => regenerateAssistantMessage(msg.id)}
                      className="inline-flex items-center gap-1 px-2 py-1 rounded-lg hover:bg-[var(--bg-surface-mid)] hover:text-[var(--text-primary)] cursor-pointer"
                    >
                      <RefreshCw className="w-3.5 h-3.5" />
                      <span>{strings.regenerate}</span>
                    </button>

                    <button
                      type="button"
                      onClick={() => {
                        if (navigator.share) {
                          navigator.share({ text: msg.content }).catch(() => handleCopy(msg.id, msg.content));
                        } else {
                          handleCopy(msg.id, msg.content);
                        }
                      }}
                      className="inline-flex items-center gap-1 px-2 py-1 rounded-lg hover:bg-[var(--bg-surface-mid)] hover:text-[var(--text-primary)] cursor-pointer"
                    >
                      <Share2 className="w-3.5 h-3.5" />
                      <span>{strings.share}</span>
                    </button>
                  </div>
                )}

                {/* Related Questions */}
                {!msg.isStreaming && msg.relatedQuestions && msg.relatedQuestions.length > 0 && (
                  <div className="no-print space-y-1.5 pt-1">
                    <div className="text-[11px] font-mono-code uppercase tracking-wider text-[var(--text-secondary)]">
                      {strings.relatedLabel}
                    </div>
                    <div className="flex flex-wrap gap-2">
                      {msg.relatedQuestions.map((rq) => (
                        <button
                          key={rq}
                          type="button"
                          onClick={() => sendPrompt(rq)}
                          className="text-left px-3 py-1.5 rounded-xl bg-[var(--bg-surface-low)] hover:bg-[var(--bg-surface-mid)] border border-[var(--outline-variant)] hover:border-[#8B7CFF]/45 text-xs text-[var(--text-primary)] transition-colors cursor-pointer"
                        >
                          {rq}
                        </button>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            );
          })}
          <div ref={bottomRef} />
        </div>
      </div>

      {/* Bottom Composer */}
      <div className="no-print shrink-0 px-4 py-3 border-t border-[var(--outline-variant)] bg-[var(--bg-primary)]/90 backdrop-blur-md">
        <div className="max-w-3xl mx-auto">
          <ComposerCapsule
            value={input}
            onChange={setInput}
            attachments={attachments}
            onAddAttachments={(files) => setAttachments((prev) => [...prev, ...files])}
            onRemoveAttachment={(id) => setAttachments((prev) => prev.filter((a) => a.id !== id))}
            onSubmit={handleSend}
          />
        </div>
      </div>

      {canvasData && (
        <CanvasModal
          title={canvasData.title}
          content={canvasData.content}
          language={canvasData.language}
          onClose={() => setCanvasData(null)}
        />
      )}
    </div>
  );
};
