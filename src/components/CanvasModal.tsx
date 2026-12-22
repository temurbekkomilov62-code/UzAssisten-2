import React, { useState } from 'react';
import { Check, Code2, Copy, Download, Eye, X } from 'lucide-react';
import { MarkdownRenderer } from './MarkdownRenderer';

interface CanvasModalProps {
  title?: string;
  content: string;
  language?: string;
  onClose: () => void;
}

export const CanvasModal: React.FC<CanvasModalProps> = ({
  title = 'Canvas Artifact',
  content,
  language = 'markdown',
  onClose,
}) => {
  const isHtml = language.toLowerCase() === 'html' || content.trim().startsWith('<!DOCTYPE') || content.trim().startsWith('<html');
  const [tab, setTab] = useState<'preview' | 'raw'>(isHtml || language === 'markdown' ? 'preview' : 'raw');
  const [copied, setCopied] = useState(false);

  const handleCopy = () => {
    navigator.clipboard.writeText(content);
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  const handleDownload = () => {
    const ext = language === 'markdown' ? 'md' : language || 'txt';
    const blob = new Blob([content], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `uzassistent_artifact.${ext}`;
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 backdrop-blur-sm p-3 md:p-6">
      <div className="w-full max-w-4xl h-[86vh] rounded-2xl bg-[var(--bg-surface)] border border-[var(--outline)] flex flex-col overflow-hidden shadow-2xl">
        <div className="flex items-center justify-between px-4 py-3 border-b border-[var(--outline-variant)] bg-[var(--bg-surface-low)]">
          <div className="flex items-center gap-2.5">
            <Code2 className="w-4 h-4 text-[#8B7CFF]" />
            <span className="font-display font-semibold text-sm">{title}</span>
            <span className="font-mono-code text-[11px] px-2 py-0.5 rounded bg-[var(--bg-surface-mid)] text-[var(--text-secondary)] uppercase">
              {language}
            </span>
          </div>

          <div className="flex items-center gap-1.5">
            <div className="flex rounded-lg bg-[var(--bg-surface-mid)] p-0.5 border border-[var(--outline-variant)]">
              <button
                type="button"
                onClick={() => setTab('preview')}
                className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-md text-xs font-medium cursor-pointer ${
                  tab === 'preview' ? 'bg-[#8B7CFF] text-white' : 'text-[var(--text-secondary)]'
                }`}
              >
                <Eye className="w-3.5 h-3.5" />
                <span>Preview</span>
              </button>
              <button
                type="button"
                onClick={() => setTab('raw')}
                className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-md text-xs font-medium cursor-pointer ${
                  tab === 'raw' ? 'bg-[#8B7CFF] text-white' : 'text-[var(--text-secondary)]'
                }`}
              >
                <Code2 className="w-3.5 h-3.5" />
                <span>Code</span>
              </button>
            </div>

            <button
              type="button"
              onClick={handleCopy}
              className="p-2 rounded-lg hover:bg-[var(--bg-surface-mid)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
              title="Copy"
            >
              {copied ? <Check className="w-4 h-4 text-[#2DD4BF]" /> : <Copy className="w-4 h-4" />}
            </button>
            <button
              type="button"
              onClick={handleDownload}
              className="p-2 rounded-lg hover:bg-[var(--bg-surface-mid)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
              title="Download"
            >
              <Download className="w-4 h-4" />
            </button>
            <button
              type="button"
              onClick={onClose}
              className="p-2 rounded-lg hover:bg-[var(--bg-surface-mid)] text-[var(--text-secondary)] hover:text-[var(--text-primary)] cursor-pointer"
              title="Close"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        </div>

        <div className="flex-1 overflow-auto p-5">
          {tab === 'preview' ? (
            isHtml ? (
              <iframe
                title={title}
                sandbox="allow-scripts"
                srcDoc={content}
                className="w-full h-full rounded-xl bg-white border border-[var(--outline-variant)]"
              />
            ) : (
              <MarkdownRenderer content={content} />
            )
          ) : (
            <pre className="p-4 rounded-xl bg-[#080B10] text-[#F1F5FF] font-mono-code text-xs leading-relaxed overflow-auto">
              <code>{content}</code>
            </pre>
          )}
        </div>
      </div>
    </div>
  );
};
