export type DiffLineKind = 'context' | 'add' | 'remove';

export interface DiffLine {
  kind: DiffLineKind;
  oldLine?: number;
  newLine?: number;
  text: string;
}

export interface DiffStats {
  added: number;
  removed: number;
  unchanged: number;
}

export interface FileDiffPayload {
  filename: string;
  mode: 'overwrite' | 'append' | 'prepend' | 'replace';
  oldText: string;
  newText: string;
  content?: string;
  find?: string;
  replaceWith?: string;
  status?: 'pending' | 'applied' | 'rejected';
  summary?: string;
}

const MAX_LCS_LINES = 360;

function splitLines(text: string): string[] {
  if (!text) return [];
  return text.replace(/\r\n/g, '\n').split('\n');
}

/**
 * Computes a line-level unified diff between oldText and newText using LCS.
 * Falls back to a fast prefix/suffix chunk diff when either side exceeds MAX_LCS_LINES.
 */
export function computeLineDiff(oldText: string, newText: string): DiffLine[] {
  const a = splitLines(oldText);
  const b = splitLines(newText);

  if (a.length === 0 && b.length === 0) return [];
  if (a.length === 0) {
    return b.map((text, idx) => ({ kind: 'add', newLine: idx + 1, text }));
  }
  if (b.length === 0) {
    return a.map((text, idx) => ({ kind: 'remove', oldLine: idx + 1, text }));
  }

  // Common prefix & suffix trim keeps LCS tiny for targeted edits even on big files
  let prefix = 0;
  while (prefix < a.length && prefix < b.length && a[prefix] === b[prefix]) {
    prefix++;
  }

  let suffix = 0;
  while (
    suffix < a.length - prefix &&
    suffix < b.length - prefix &&
    a[a.length - 1 - suffix] === b[b.length - 1 - suffix]
  ) {
    suffix++;
  }

  const midA = a.slice(prefix, a.length - suffix);
  const midB = b.slice(prefix, b.length - suffix);

  const out: DiffLine[] = [];
  for (let i = 0; i < prefix; i++) {
    out.push({ kind: 'context', oldLine: i + 1, newLine: i + 1, text: a[i] });
  }

  if (midA.length === 0 && midB.length === 0) {
    // identical files
  } else if (midA.length > MAX_LCS_LINES || midB.length > MAX_LCS_LINES) {
    midA.forEach((text, idx) => {
      out.push({ kind: 'remove', oldLine: prefix + idx + 1, text });
    });
    midB.forEach((text, idx) => {
      out.push({ kind: 'add', newLine: prefix + idx + 1, text });
    });
  } else {
    const m = midA.length;
    const n = midB.length;
    const dp: Uint16Array[] = Array.from({ length: m + 1 }, () => new Uint16Array(n + 1));

    for (let i = m - 1; i >= 0; i--) {
      const row = dp[i];
      const nextRow = dp[i + 1];
      for (let j = n - 1; j >= 0; j--) {
        if (midA[i] === midB[j]) {
          row[j] = nextRow[j + 1] + 1;
        } else {
          row[j] = row[j + 1] >= nextRow[j] ? row[j + 1] : nextRow[j];
        }
      }
    }

    let i = 0;
    let j = 0;
    while (i < m && j < n) {
      if (midA[i] === midB[j]) {
        out.push({
          kind: 'context',
          oldLine: prefix + i + 1,
          newLine: prefix + j + 1,
          text: midA[i],
        });
        i++;
        j++;
      } else if (dp[i + 1][j] >= dp[i][j + 1]) {
        out.push({ kind: 'remove', oldLine: prefix + i + 1, text: midA[i] });
        i++;
      } else {
        out.push({ kind: 'add', newLine: prefix + j + 1, text: midB[j] });
        j++;
      }
    }
    while (i < m) {
      out.push({ kind: 'remove', oldLine: prefix + i + 1, text: midA[i] });
      i++;
    }
    while (j < n) {
      out.push({ kind: 'add', newLine: prefix + j + 1, text: midB[j] });
      j++;
    }
  }

  const tailStartA = a.length - suffix;
  const tailStartB = b.length - suffix;
  for (let k = 0; k < suffix; k++) {
    out.push({
      kind: 'context',
      oldLine: tailStartA + k + 1,
      newLine: tailStartB + k + 1,
      text: a[tailStartA + k],
    });
  }

  return out;
}

export function countDiffStats(lines: DiffLine[]): DiffStats {
  let added = 0;
  let removed = 0;
  let unchanged = 0;
  for (const line of lines) {
    if (line.kind === 'add') added++;
    else if (line.kind === 'remove') removed++;
    else unchanged++;
  }
  return { added, removed, unchanged };
}

/**
 * Returns a compact slice showing changed lines plus surrounding context lines.
 */
export function collapseDiffContext(lines: DiffLine[], contextRadius = 3): Array<DiffLine | { kind: 'hunk'; label: string }> {
  const changedIndices = new Set<number>();
  lines.forEach((line, idx) => {
    if (line.kind !== 'context') {
      for (let d = -contextRadius; d <= contextRadius; d++) {
        const target = idx + d;
        if (target >= 0 && target < lines.length) {
          changedIndices.add(target);
        }
      }
    }
  });

  if (changedIndices.size === 0) return lines.slice(0, 12);

  const result: Array<DiffLine | { kind: 'hunk'; label: string }> = [];
  let skipping = false;
  let skippedCount = 0;

  for (let i = 0; i < lines.length; i++) {
    if (changedIndices.has(i)) {
      if (skipping && skippedCount > 0) {
        result.push({ kind: 'hunk', label: `... ${skippedCount} qator o‘zgarishsiz ...` });
      }
      skipping = false;
      skippedCount = 0;
      result.push(lines[i]);
    } else {
      skipping = true;
      skippedCount++;
    }
  }
  if (skipping && skippedCount > 0) {
    result.push({ kind: 'hunk', label: `... ${skippedCount} qator o‘zgarishsiz ...` });
  }
  return result;
}
