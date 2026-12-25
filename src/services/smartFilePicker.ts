import { fetchGitHubFile, fetchGitHubRepoTree } from './connectorsService';
import { DeviceWorkspaceService } from './deviceWorkspace';

export interface PickedFileResult {
  source: 'workspace' | 'github';
  path: string;
  score: number;
  reason: string;
  snippet?: string;
  sizeBytes?: number;
}

const STOP_WORDS = new Set([
  'va',
  'bilan',
  'uchun',
  'ham',
  'shu',
  'bu',
  'u',
  'men',
  'sen',
  'biz',
  'siz',
  'qil',
  'qilib',
  'ber',
  'yoz',
  'och',
  'kor',
  'top',
  'fayl',
  'faylni',
  'kod',
  'kodni',
  'loyiha',
  'the',
  'and',
  'for',
  'with',
  'that',
  'this',
  'from',
  'into',
  'file',
  'code',
  'how',
  'what',
  'fix',
  'update',
  'check',
  'find',
]);

const CODE_EXTENSIONS = new Set([
  'ts',
  'tsx',
  'js',
  'jsx',
  'py',
  'java',
  'kt',
  'go',
  'rs',
  'json',
  'md',
  'yml',
  'yaml',
  'html',
  'css',
  'sql',
  'sh',
  'txt',
  'csv',
  'xml',
  'gradle',
]);

const SKIP_PATH_PATTERN = /(^|\/)(node_modules|dist|build|\.git|coverage|\.next|android\/\.gradle)(\/|$)|\.lock$|package-lock\.json$/i;

export function tokenizeQuery(query: string): string[] {
  return Array.from(
    new Set(
      query
        .toLowerCase()
        .replace(/[^\p{L}\p{N}_./-]+/gu, ' ')
        .split(/\s+/)
        .map((t) => t.trim())
        .filter((t) => t.length >= 2 && !STOP_WORDS.has(t)),
    ),
  );
}

function getExt(path: string): string {
  const idx = path.lastIndexOf('.');
  return idx >= 0 ? path.slice(idx + 1).toLowerCase() : '';
}

function scoreFilePath(path: string, tokens: string[]): { score: number; reason: string } {
  const lower = path.toLowerCase();
  const baseName = lower.split('/').pop() || lower;
  let score = 0;
  const matched: string[] = [];

  for (const tok of tokens) {
    if (baseName === tok) {
      score += 18;
      matched.push(tok);
    } else if (baseName.includes(tok)) {
      score += 10;
      matched.push(tok);
    } else if (lower.includes(tok)) {
      score += 5;
      matched.push(tok);
    }
  }

  // Domain hints for common Uzbek/English requests
  if (/(auth|login|oauth|token|kalit|kirish)/i.test(tokens.join(' ')) && /(auth|oauth|token|login)/i.test(lower)) {
    score += 7;
    matched.push('auth');
  }
  if (/(ui|screen|dizayn|sahifa|tugma|header|modal|chat)/i.test(tokens.join(' ')) && /(screen|component|chat|ui)/i.test(lower)) {
    score += 5;
    matched.push('ui');
  }
  if (/(build|apk|gradle|github|workflow|ci)/i.test(tokens.join(' ')) && /(workflow|gradle|capacitor|config|yml)/i.test(lower)) {
    score += 8;
    matched.push('build');
  }
  if (/(server|api|backend|route|proxy)/i.test(tokens.join(' ')) && /(server|api|route)/i.test(lower)) {
    score += 7;
    matched.push('server');
  }

  const ext = getExt(lower);
  if (CODE_EXTENSIONS.has(ext)) score += 1;
  if (/readme\.md$/i.test(baseName)) score += 1;
  if (SKIP_PATH_PATTERN.test(lower)) score -= 20;

  return {
    score,
    reason: matched.length > 0 ? `Mos kalitlar: ${Array.from(new Set(matched)).slice(0, 4).join(', ')}` : 'Tegishli fayl',
  };
}

export async function pickRelevantWorkspaceFiles(
  query: string,
  maxFiles = 4,
): Promise<PickedFileResult[]> {
  const entries = await DeviceWorkspaceService.listEntries();
  if (entries.length === 0) return [];

  const tokens = tokenizeQuery(query);
  const scored = entries
    .filter((entry) => !entry.isImage)
    .map((entry) => {
      const path = entry.path || entry.name;
      const base = scoreFilePath(path, tokens);
      return { entry, path, score: base.score, reason: base.reason };
    })
    .filter((item) => item.score >= 0);

  scored.sort((a, b) => b.score - a.score || b.entry.updatedAt - a.entry.updatedAt);
  const candidates = scored.slice(0, Math.min(8, Math.max(maxFiles * 2, 4)));

  const enriched: PickedFileResult[] = [];
  for (const item of candidates) {
    let score = item.score;
    let reason = item.reason;
    let snippet = '';

    if (item.entry.sizeBytes <= 250_000) {
      const read = await DeviceWorkspaceService.readTextFile(item.path).catch(() => null);
      if (read?.found && read.content) {
        const lowerContent = read.content.toLowerCase();
        const contentHits: string[] = [];
        for (const tok of tokens) {
          if (tok.length >= 3 && lowerContent.includes(tok)) {
            score += 4;
            contentHits.push(tok);
          }
        }
        if (contentHits.length > 0) {
          reason = `Nomi/ichida mos: ${Array.from(new Set(contentHits)).slice(0, 4).join(', ')}`;
        }
        snippet = read.content.slice(0, 1400);
      }
    }

    enriched.push({
      source: 'workspace',
      path: item.path,
      score,
      reason,
      snippet,
      sizeBytes: item.entry.sizeBytes,
    });
  }

  enriched.sort((a, b) => b.score - a.score);
  const positive = enriched.filter((e) => e.score > 1);
  return (positive.length > 0 ? positive : enriched).slice(0, maxFiles);
}

export async function pickRelevantGitHubFiles(
  repo: string,
  query: string,
  maxFiles = 4,
): Promise<PickedFileResult[]> {
  const files = await fetchGitHubRepoTree(repo);
  if (files.length === 0) return [];

  const tokens = tokenizeQuery(query);
  const scored = files
    .filter((f) => !SKIP_PATH_PATTERN.test(f.path))
    .map((f) => {
      const info = scoreFilePath(f.path, tokens);
      return {
        path: f.path,
        size: f.size,
        score: info.score,
        reason: info.reason,
      };
    })
    .filter((f) => f.score > 0)
    .sort((a, b) => b.score - a.score || a.size - b.size)
    .slice(0, maxFiles);

  const results: PickedFileResult[] = [];
  for (const item of scored) {
    let snippet = '';
    if (item.size <= 120_000) {
      try {
        snippet = (await fetchGitHubFile(repo, item.path)).slice(0, 1600);
      } catch {
        snippet = '';
      }
    }
    results.push({
      source: 'github',
      path: `${repo}:${item.path}`,
      score: item.score,
      reason: item.reason,
      snippet,
      sizeBytes: item.size,
    });
  }
  return results;
}

export function extractGitHubRepoFromText(text: string): string | null {
  const match = text.match(/(?:github\.com\/|^|\s)([A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+)(?=\s|$|[),.;:])/);
  if (!match) return null;
  const candidate = match[1].replace(/\.git$/i, '');
  // Avoid false positives like "src/App" or "application/json"
  if (/^(src|dist|public|server|api|app|http|https|text|image|audio|video|application|node_modules)\//i.test(candidate)) {
    return null;
  }
  if (/\.(ts|tsx|js|jsx|json|md|yml|yaml|png|jpg|css|html)$/i.test(candidate)) return null;
  return candidate;
}

export function formatPickedFilesForPrompt(picked: PickedFileResult[]): string {
  if (picked.length === 0) return '';
  return picked
    .map((f, idx) => {
      const head = `### [${idx + 1}] ${f.source === 'github' ? 'GitHub' : 'Workspace'}: ${f.path} (${f.reason})`;
      const body = f.snippet ? `\n\`\`\`\n${f.snippet.slice(0, 1400)}\n\`\`\`` : '';
      return `${head}${body}`;
    })
    .join('\n\n');
}
