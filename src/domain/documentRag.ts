import type { Attachment } from '../types/models';

export interface DocumentChunk {
  fileName: string;
  text: string;
}

export function buildDocumentRagContext(
  attachments: Attachment[],
  question: string,
  maxTotalChars = 12000,
): string {
  const docs = attachments.filter((a) => a.textContent && a.textContent.trim().length > 0);
  if (!docs.length) return '';

  const chunks: DocumentChunk[] = [];
  docs.forEach((doc) => {
    const raw = doc.textContent!.trim();
    if (raw.length <= 1600) {
      chunks.push({ fileName: doc.name, text: raw });
      return;
    }
    for (let i = 0; i < raw.length; i += 1400) {
      chunks.push({ fileName: doc.name, text: raw.slice(i, i + 1600) });
    }
  });

  const qTerms = Array.from(
    new Set(
      question
        .toLowerCase()
        .split(/[\s.,;:!?()[\]{}"']+/)
        .filter((w) => w.length >= 3),
    ),
  );

  const scored = chunks.map((chunk, idx) => {
    const lower = chunk.text.toLowerCase();
    let score = idx === 0 ? 1 : 0; // slight boost to intro chunk
    qTerms.forEach((t) => {
      if (lower.includes(t)) score += 2;
    });
    return { chunk, score };
  });

  scored.sort((a, b) => b.score - a.score);

  let used = 0;
  const parts: string[] = [];
  for (const item of scored) {
    const entry = `[${item.chunk.fileName}]\n${item.chunk.text}`;
    if (used + entry.length > maxTotalChars && parts.length > 0) break;
    parts.push(entry);
    used += entry.length;
  }
  return parts.join('\n\n---\n\n');
}
