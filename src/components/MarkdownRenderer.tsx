import React, { useState } from 'react';
import ReactMarkdown from 'react-markdown';
import remarkGfm from 'remark-gfm';
import { Check, Copy, Maximize2 } from 'lucide-react';
import { Source } from '../types/models';

interface MarkdownRendererProps {
  content: string;
  sources?: Source[];
  onOpenCanvas?: (code: string, language: string) => void;
}

export const MarkdownRenderer: React.FC<MarkdownRendererProps> = ({
  content,
  sources = [],
  onOpenCanvas,
}) => {
  const [copiedCode, setCopiedCode] = useState<string | null>(null);

  const handleCopy = (code: string) => {
    navigator.clipboard.writeText(code);
    setCopiedCode(code);
    setTimeout(() => setCopiedCode(null), 1800);
  };

  // Turn inline [1], [2] citations into markdown links if matching sources exist
  const processed =
    sources.length > 0
      ? content.replace(/\[(\d+)\]/g, (match, numStr) => {
          const idx = Number(numStr);
          const hit = sources.find((s) => s.index === idx);
          return hit ? `[${numStr}](${hit.url})` : match;
        })
      : content;

  return (
    <div className="prose-uz text-[15px] leading-relaxed text-[var(--text-primary)] space-y-3 break-words">
      <ReactMarkdown
        remarkPlugins={[remarkGfm]}
        components={{
          h1: ({ children }) => (
            <h1 className="font-display text-xl font-bold mt-4 mb-2 text-[var(--text-primary)]">{children}</h1>
          ),
          h2: ({ children }) => (
            <h2 className="font-display text-lg font-bold mt-3.5 mb-1.5 text-[var(--text-primary)]">{children}</h2>
          ),
          h3: ({ children }) => (
            <h3 className="font-display text-base font-semibold mt-3 mb-1 text-[var(--text-primary)]">{children}</h3>
          ),
          p: ({ children }) => <p className="leading-[1.68]">{children}</p>,
          ul: ({ children }) => <ul className="list-disc pl-5 space-y-1">{children}</ul>,
          ol: ({ children }) => <ol className="list-decimal pl-5 space-y-1">{children}</ol>,
          li: ({ children }) => <li className="leading-relaxed">{children}</li>,
          blockquote: ({ children }) => (
            <blockquote className="border-l-2 border-[#8B7CFF] pl-3 py-0.5 text-[var(--text-secondary)] italic bg-[var(--bg-surface-mid)]/40 rounded-r-lg">
              {children}
            </blockquote>
          ),
          table: ({ children }) => (
            <div className="overflow-x-auto rounded-xl border border-[var(--outline-variant)] my-2">
              <table className="w-full text-xs text-left border-collapse">{children}</table>
            </div>
          ),
          thead: ({ children }) => (
            <thead className="bg-[var(--bg-surface-mid)] text-[var(--text-primary)] font-semibold">{children}</thead>
          ),
          th: ({ children }) => (
            <th className="px-3 py-2 border-b border-[var(--outline-variant)]">{children}</th>
          ),
          td: ({ children }) => (
            <td className="px-3 py-2 border-b border-[var(--outline-variant)]/60">{children}</td>
          ),
          a: ({ href, children }) => {
            const text = String(children);
            const isCitation = /^\d+$/.test(text);
            if (isCitation) {
              return (
                <a
                  href={href}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center justify-center min-w-[18px] h-[18px] px-1 mx-0.5 rounded bg-[#38D3D8]/15 text-[#38D3D8] border border-[#38D3D8]/30 font-mono-code text-[10px] font-semibold align-super hover:bg-[#38D3D8]/30 transition-colors"
                >
                  {text}
                </a>
              );
            }
            return (
              <a
                href={href}
                target="_blank"
                rel="noopener noreferrer"
                className="text-[#38D3D8] underline decoration-[#38D3D8]/40 hover:decoration-[#38D3D8]"
              >
                {children}
              </a>
            );
          },
          code: ({ className, children }) => {
            const match = /language-(\w+)/.exec(className || '');
            const codeText = String(children).replace(/\n$/, '');
            const isBlock = Boolean(match) || codeText.includes('\n');

            if (!isBlock) {
              return (
                <code className="font-mono-code text-[13px] px-1.5 py-0.5 rounded-md bg-[var(--bg-surface-high)] text-[#38D3D8]">
                  {children}
                </code>
              );
            }

            const lang = match?.[1] ?? 'text';
            const copied = copiedCode === codeText;

            return (
              <div className="my-2.5 rounded-xl overflow-hidden border border-[var(--outline)] bg-[#080B10] text-[#F1F5FF]">
                <div className="flex items-center justify-between px-3 py-1.5 bg-[#121722] border-b border-[#1E2636] text-xs">
                  <span className="font-mono-code uppercase tracking-wider text-[11px] text-[#8E9BB5]">
                    {lang}
                  </span>
                  <div className="flex items-center gap-1.5">
                    {onOpenCanvas && (
                      <button
                        type="button"
                        onClick={() => onOpenCanvas(codeText, lang)}
                        className="inline-flex items-center gap-1 px-2 py-0.5 rounded hover:bg-white/10 text-[#8E9BB5] hover:text-white transition-colors cursor-pointer"
                      >
                        <Maximize2 className="w-3 h-3" />
                        <span>Canvas</span>
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => handleCopy(codeText)}
                      className="inline-flex items-center gap-1 px-2 py-0.5 rounded hover:bg-white/10 text-[#8E9BB5] hover:text-white transition-colors cursor-pointer"
                    >
                      {copied ? <Check className="w-3 h-3 text-[#2DD4BF]" /> : <Copy className="w-3 h-3" />}
                      <span>{copied ? 'Nusxalandi' : 'Copy'}</span>
                    </button>
                  </div>
                </div>
                <pre className="p-3.5 overflow-x-auto font-mono-code text-[13px] leading-relaxed">
                  <code>{codeText}</code>
                </pre>
              </div>
            );
          },
        }}
      >
        {processed}
      </ReactMarkdown>
    </div>
  );
};
