import React, { useState } from 'react';
import { Check, Copy, Maximize2 } from 'lucide-react';
import type { Source } from '../types/models';

interface MarkdownRendererProps {
  content: string;
  sources?: Source[];
  onOpenCanvas?: (title: string, code: string, language: string) => void;
}

export const MarkdownRenderer: React.FC<MarkdownRendererProps> = ({
  content,
  sources = [],
  onOpenCanvas,
}) => {
  const [copiedIdx, setCopiedIdx] = useState<number | null>(null);

  // Split text into fenced code blocks and regular markdown segments
  const segments: Array<{ type: 'text' | 'code'; lang?: string; body: string }> = [];
  const codeRegex = /```([a-zA-Z0-9_-]*)\n([\s\S]*?)```/g;
  let lastIndex = 0;
  let match: RegExpExecArray | null;

  while ((match = codeRegex.exec(content)) !== null) {
    if (match.index > lastIndex) {
      segments.push({ type: 'text', body: content.slice(lastIndex, match.index) });
    }
    segments.push({ type: 'code', lang: match[1] || 'text', body: match[2].replace(/\n$/, '') });
    lastIndex = match.index + match[0].length;
  }
  if (lastIndex < content.length) {
    segments.push({ type: 'text', body: content.slice(lastIndex) });
  }

  const copyCode = (idx: number, text: string) => {
    navigator.clipboard?.writeText(text);
    setCopiedIdx(idx);
    window.setTimeout(() => setCopiedIdx(null), 1600);
  };

  const renderInline = (text: string): React.ReactNode[] => {
    // Handle bold (**...**), inline code (`...`), links ([label](url)), and source citations ([1])
    const tokens = text.split(/(\*\*[^*]+\*\*|`[^`]+`|\[[^\]]+\]\([^)]+\)|\[\d+\])/g);
    return tokens.map((tok, i) => {
      if (!tok) return null;
      if (tok.startsWith('**') && tok.endsWith('**')) {
        return (
          <strong key={i} className="font-semibold text-[var(--text-primary)]">
            {tok.slice(2, -2)}
          </strong>
        );
      }
      if (tok.startsWith('`') && tok.endsWith('`')) {
        return (
          <code
            key={i}
            className="font-mono-code text-[0.86em] px-1.5 py-0.5 rounded bg-[var(--surface-mid)] text-[var(--accent)]"
          >
            {tok.slice(1, -1)}
          </code>
        );
      }
      const linkMatch = tok.match(/^\[([^\]]+)\]\(([^)]+)\)$/);
      if (linkMatch) {
        return (
          <a
            key={i}
            href={linkMatch[2]}
            target="_blank"
            rel="noopener noreferrer"
            className="text-[var(--accent)] underline underline-offset-2 hover:opacity-80"
          >
            {linkMatch[1]}
          </a>
        );
      }
      const citeMatch = tok.match(/^\[(\d+)\]$/);
      if (citeMatch) {
        const num = Number(citeMatch[1]);
        const src = sources.find((s) => s.index === num);
        return (
          <a
            key={i}
            href={src?.url || '#'}
            target={src ? '_blank' : undefined}
            rel={src ? 'noopener noreferrer' : undefined}
            title={src?.title || `Source ${num}`}
            className="inline-flex items-center justify-center ml-0.5 px-1.5 py-0.2 rounded-full text-[10px] font-mono-code font-semibold bg-[var(--surface-high)] text-[var(--accent)] border border-[var(--outline)] hover:border-[var(--accent)] align-baseline no-underline"
          >
            {num}
          </a>
        );
      }
      return <React.Fragment key={i}>{tok}</React.Fragment>;
    });
  };

  const renderMarkdownBlock = (block: string, blockKey: number) => {
    const lines = block.split('\n');
    const elements: React.ReactNode[] = [];
    let listItems: string[] = [];
    let tableRows: string[][] = [];

    const flushList = (keyBase: string) => {
      if (!listItems.length) return;
      elements.push(
        <ul key={keyBase} className="list-disc pl-5 space-y-1 text-[15px] leading-relaxed">
          {listItems.map((item, idx) => (
            <li key={idx}>{renderInline(item)}</li>
          ))}
        </ul>,
      );
      listItems = [];
    };

    const flushTable = (keyBase: string) => {
      if (!tableRows.length) return;
      const bodyRows = tableRows.filter((r) => !r.every((cell) => /^[-:]+$/.test(cell.trim())));
      if (bodyRows.length > 0) {
        const [header, ...rest] = bodyRows;
        elements.push(
          <div key={keyBase} className="overflow-x-auto my-2 rounded-xl border border-[var(--outline-variant)]">
            <table className="w-full text-left text-xs border-collapse">
              <thead>
                <tr className="bg-[var(--surface-mid)] border-b border-[var(--outline-variant)]">
                  {header.map((c, ci) => (
                    <th key={ci} className="px-3 py-2 font-semibold text-[var(--text-primary)]">
                      {renderInline(c.trim())}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {rest.map((row, ri) => (
                  <tr key={ri} className="border-b border-[var(--outline-variant)] last:border-0">
                    {row.map((c, ci) => (
                      <td key={ci} className="px-3 py-2 text-[var(--text-secondary)]">
                        {renderInline(c.trim())}
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>,
        );
      }
      tableRows = [];
    };

    lines.forEach((rawLine, lineIdx) => {
      const line = rawLine.trimEnd();
      if (line.trim().startsWith('|') && line.trim().endsWith('|')) {
        flushList(`${blockKey}-l-${lineIdx}`);
        tableRows.push(line.trim().slice(1, -1).split('|'));
        return;
      }
      flushTable(`${blockKey}-t-${lineIdx}`);

      if (/^###\s+/.test(line)) {
        flushList(`${blockKey}-l-${lineIdx}`);
        elements.push(
          <h4 key={lineIdx} className="font-display font-semibold text-base text-[var(--text-primary)] mt-3 mb-1">
            {renderInline(line.replace(/^###\s+/, ''))}
          </h4>,
        );
      } else if (/^##\s+/.test(line)) {
        flushList(`${blockKey}-l-${lineIdx}`);
        elements.push(
          <h3 key={lineIdx} className="font-display font-semibold text-lg text-[var(--text-primary)] mt-3.5 mb-1">
            {renderInline(line.replace(/^##\s+/, ''))}
          </h3>,
        );
      } else if (/^#\s+/.test(line)) {
        flushList(`${blockKey}-l-${lineIdx}`);
        elements.push(
          <h2 key={lineIdx} className="font-display font-bold text-xl text-[var(--text-primary)] mt-4 mb-1.5">
            {renderInline(line.replace(/^#\s+/, ''))}
          </h2>,
        );
      } else if (/^[-*•]\s+/.test(line.trim())) {
        listItems.push(line.trim().replace(/^[-*•]\s+/, ''));
      } else if (/^\d+\.\s+/.test(line.trim())) {
        listItems.push(line.trim().replace(/^\d+\.\s+/, ''));
      } else if (!line.trim()) {
        flushList(`${blockKey}-l-${lineIdx}`);
      } else {
        flushList(`${blockKey}-l-${lineIdx}`);
        elements.push(
          <p key={lineIdx} className="text-[15px] leading-relaxed text-[var(--text-primary)]">
            {renderInline(line)}
          </p>,
        );
      }
    });

    flushList(`${blockKey}-lend`);
    flushTable(`${blockKey}-tend`);
    return <div key={blockKey} className="space-y-1.5">{elements}</div>;
  };

  return (
    <div className="space-y-3 break-words">
      {segments.map((seg, idx) =>
        seg.type === 'text' ? (
          renderMarkdownBlock(seg.body, idx)
        ) : (
          <div
            key={idx}
            className="rounded-xl overflow-hidden border border-[var(--outline)] bg-[var(--code-bg)]"
          >
            <div className="flex items-center justify-between px-3 py-1.5 bg-[#121722] border-b border-[var(--outline-variant)] text-xs text-[#8E9BB5]">
              <span className="font-mono-code uppercase tracking-wider">{seg.lang || 'code'}</span>
              <div className="flex items-center gap-2">
                {onOpenCanvas && (
                  <button
                    type="button"
                    onClick={() => onOpenCanvas(seg.lang || 'Canvas', seg.body, seg.lang || 'text')}
                    className="inline-flex items-center gap-1 hover:text-white cursor-pointer"
                  >
                    <Maximize2 className="w-3.5 h-3.5" />
                    <span>Canvas</span>
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => copyCode(idx, seg.body)}
                  className="inline-flex items-center gap-1 hover:text-white cursor-pointer"
                >
                  {copiedIdx === idx ? (
                    <>
                      <Check className="w-3.5 h-3.5 text-[#2DD4BF]" />
                      <span className="text-[#2DD4BF]">Copied</span>
                    </>
                  ) : (
                    <>
                      <Copy className="w-3.5 h-3.5" />
                      <span>Copy</span>
                    </>
                  )}
                </button>
              </div>
            </div>
            <pre className="p-3.5 overflow-x-auto text-[13px] font-mono-code leading-relaxed text-[#E2E8F0]">
              <code>{seg.body}</code>
            </pre>
          </div>
        ),
      )}
    </div>
  );
};
