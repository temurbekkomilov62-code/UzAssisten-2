export function selectRelevantDocumentChunks(
  content: string,
  query: string,
  maxChars = 6000,
): string {
  const clean = content.trim();
  if (clean.length <= maxChars) return clean;

  const chunkSize = 900;
  const overlap = 120;
  const chunks: string[] = [];
  for (let start = 0; start < clean.length; start += chunkSize - overlap) {
    chunks.push(clean.slice(start, start + chunkSize));
    if (start + chunkSize >= clean.length) break;
  }

  const queryTerms = query
    .toLowerCase()
    .split(/[^a-zA-Z0-9\u0400-\u04FF']+/)
    .filter((w) => w.length >= 2);

  if (queryTerms.length === 0) {
    return chunks.slice(0, Math.max(1, Math.floor(maxChars / chunkSize))).join('\n\n---\n\n');
  }

  const scored = chunks.map((text, idx) => {
    const lower = text.toLowerCase();
    let score = idx === 0 ? 1.5 : 0; // slight boost to intro
    for (const term of queryTerms) {
      let count = 0;
      let pos = 0;
      while ((pos = lower.indexOf(term, pos)) !== -1) {
        count++;
        pos += term.length;
      }
      score += Math.min(count, 4) * 2;
    }
    return { idx, text, score };
  });

  scored.sort((a, b) => b.score - a.score);
  const picked: typeof scored = [];
  let total = 0;
  for (const item of scored) {
    if (total + item.text.length > maxChars && picked.length > 0) break;
    picked.push(item);
    total += item.text.length;
  }
  picked.sort((a, b) => a.idx - b.idx);
  return picked.map((p) => p.text).join('\n\n[...]\n\n');
}
