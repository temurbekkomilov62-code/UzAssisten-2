import express from 'express';
import fs from 'node:fs';
import path from 'node:path';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { fileURLToPath } from 'node:url';

const execFileAsync = promisify(execFile);
const __dirname = path.dirname(fileURLToPath(import.meta.url));
const REAL_ROOT = fs.realpathSync(__dirname);
const distDir = path.join(__dirname, 'dist');
const indexPath = path.join(distDir, 'index.html');
const PORT = Number(process.env.PORT || 3000);

const MODULE_DIRS = [
  { id: 'app', label: 'app', role: 'Android ilova, Accessibility va UI qobiq' },
  { id: 'domain', label: 'domain', role: 'Sof Kotlin arxitektura, OpenJarvis & Ultron' },
  { id: 'data', label: 'data', role: 'Room DB, MCP, Shizuku va API mijozlar' },
  { id: 'core', label: 'core', role: 'Umumiy resurslar, stringlar va mavzular' },
  { id: 'feature-chat', label: 'feature-chat', role: 'Chat, ovozli qo‘ng‘iroq va agent ekrani' },
  { id: 'feature-home', label: 'feature-home', role: 'Bosh sahifa va tezkor amallar' },
  { id: 'feature-spaces', label: 'feature-spaces', role: 'Ish maydonlari va kontekstlar' },
  { id: 'feature-library', label: 'feature-library', role: 'Saqlangan bilimlar va tarix' },
  { id: 'feature-discover', label: 'feature-discover', role: 'Kashfiyot va shablonlar' },
  { id: 'feature-settings', label: 'feature-settings', role: 'Sozlamalar, xavfsizlik va bloklangan ilovalar' },
];

const STAGE_HIGHLIGHTS = [
  {
    stage: 1,
    key: 'openjarvis',
    title: 'OpenJarvis poydevori',
    status: 'done',
    summary: 'EventBus, Registry, ModelCatalog, ComplexityAnalyzer, HeuristicRouter, SecurityGuardrails, TraceStore va MCP mijoz.',
    files: [
      'domain/src/main/kotlin/uz/assistent/domain/core/EventBus.kt',
      'domain/src/main/kotlin/uz/assistent/domain/core/Registry.kt',
      'domain/src/main/kotlin/uz/assistent/domain/intelligence/ModelCatalog.kt',
      'domain/src/main/kotlin/uz/assistent/domain/routing/ComplexityAnalyzer.kt',
      'domain/src/main/kotlin/uz/assistent/domain/routing/HeuristicRouter.kt',
      'domain/src/main/kotlin/uz/assistent/domain/security/SecurityGuardrails.kt',
      'domain/src/main/kotlin/uz/assistent/domain/traces/TraceModels.kt',
      'domain/src/main/kotlin/uz/assistent/domain/agents/JarvisAgent.kt',
      'domain/src/main/kotlin/uz/assistent/domain/mcp/McpModels.kt',
      'data/src/main/kotlin/uz/assistent/data/traces/RoomTraceStore.kt',
      'data/src/main/kotlin/uz/assistent/data/mcp/HttpMcpClient.kt',
    ],
  },
  {
    stage: 2,
    key: 'ultron',
    title: 'Ultron ekran agenti',
    status: 'done',
    summary: 'UltronSafetyShield (OTP/karta/parol himoyasi), UltronScreenVerifier, UltronNodeGrounder, UltronTreePruner, koordinata bosish va dublikatlarni tozalash.',
    files: [
      'domain/src/main/kotlin/uz/assistent/domain/ultron/UltronEngine.kt',
      'domain/src/main/kotlin/uz/assistent/domain/ai/ScreenAgentController.kt',
      'app/src/main/kotlin/uz/assistent/app/accessibility/UzScreenAgentService.kt',
      'data/src/main/kotlin/uz/assistent/data/tools/AndroidScreenAgentController.kt',
      'data/src/main/kotlin/uz/assistent/data/tools/ShizukuShell.kt',
      'domain/src/test/kotlin/uz/assistent/domain/UltronEngineTest.kt',
    ],
  },
  {
    stage: 3,
    key: 'skaydive',
    title: 'Skaydive (Skydive)',
    status: 'done',
    summary: 'Read-only standart rejim (OBSERVE_ONLY), vizual strelka/qadam/ramka annotatsiyalari, darhol to‘xtatish (takeover & voice barge-in), UZ/RU/EN mahalliy refleks dvigateli, jonli ekran frame gate va 3 ta agent vositasi.',
    files: [
      'domain/src/main/kotlin/uz/assistent/domain/skydive/SkydiveEngine.kt',
      'app/src/main/kotlin/uz/assistent/app/accessibility/OverlayHighlightController.kt',
      'app/src/main/kotlin/uz/assistent/app/accessibility/UzScreenAgentService.kt',
      'data/src/main/kotlin/uz/assistent/data/tools/AgentToolRegistry.kt',
      'domain/src/test/kotlin/uz/assistent/domain/SkydiveEngineTest.kt',
    ],
  },
  {
    stage: 4,
    key: 'freebuff',
    title: 'FreeBuff',
    status: 'done',
    summary: 'Ko‘p agentli jamoa (file-picker, thinker, planner, editor, reviewer, commander), token-byudjetli aqlli fayl tanlagich, strict str_replace & SEARCH/REPLACE patcher, unified diff generator/parser, avtomatik diff reviewer va 4 ta agent vositasi.',
    files: [
      'domain/src/main/kotlin/uz/assistent/domain/freebuff/FreeBuffEngine.kt',
      'data/src/main/kotlin/uz/assistent/data/tools/AgentToolRegistry.kt',
      'domain/src/test/kotlin/uz/assistent/domain/FreeBuffEngineTest.kt',
    ],
  },
  {
    stage: 5,
    key: 'design',
    title: 'Yagona hub, Ulagichlar va UI',
    status: 'done',
    summary: 'OpenJarvis + Ultron + Skydive + FreeBuff bitta UnifiedAssistentHub ichida; Gemini/Claude/Perplexity uslubidagi Thinking bloki, Artifacts/Canvas, Unified Diff ko‘ruvchisi, Mode ribbon va MCP qo‘llab-quvvatlovchi Ulagichlar markazi.',
    files: [
      'domain/src/main/kotlin/uz/assistent/domain/hub/UnifiedAssistentHub.kt',
      'domain/src/main/kotlin/uz/assistent/domain/connectors/ConnectorModels.kt',
      'domain/src/main/kotlin/uz/assistent/domain/pipeline/AskPipeline.kt',
      'feature-chat/src/main/kotlin/uz/assistent/feature/chat/ThinkingAndArtifactsUi.kt',
      'feature-chat/src/main/kotlin/uz/assistent/feature/chat/ChatScreen.kt',
      'feature-chat/src/main/kotlin/uz/assistent/feature/chat/ChatViewModel.kt',
      'feature-settings/src/main/kotlin/uz/assistent/feature/settings/ConnectorsScreen.kt',
      'feature-settings/src/main/kotlin/uz/assistent/feature/settings/AgentsScreen.kt',
      'app/src/main/kotlin/uz/assistent/app/navigation/UzAssistentApp.kt',
      'domain/src/test/kotlin/uz/assistent/domain/UnifiedHubAndConnectorsTest.kt',
    ],
  },
];

const ALLOWED_EXTENSIONS = new Set(['.kt', '.kts', '.md', '.xml', '.py', '.yml', '.yaml', '.toml', '.txt']);
const BLOCKED_NAME_PATTERNS = [/^\.env/i, /local\.properties$/i, /google-services\.json$/i, /keystore/i, /secret/i, /\.jks$/i];

let cachedCheck = { at: 0, ok: false, output: '', durationMs: 0 };

function countFilesRecursive(dirPath, predicate, out = []) {
  if (!fs.existsSync(dirPath)) return out;
  const entries = fs.readdirSync(dirPath, { withFileTypes: true });
  for (const entry of entries) {
    if (entry.name.startsWith('.') || entry.name === 'node_modules' || entry.name === 'build') continue;
    const full = path.join(dirPath, entry.name);
    if (entry.isDirectory()) {
      countFilesRecursive(full, predicate, out);
    } else if (predicate(full, entry.name)) {
      out.push(full);
    }
  }
  return out;
}

function getFileLineCount(relPath) {
  try {
    const abs = path.join(__dirname, relPath);
    if (!fs.existsSync(abs)) return null;
    const content = fs.readFileSync(abs, 'utf8');
    return content.split(/\r?\n/).length;
  } catch {
    return null;
  }
}

async function runStaticCheck(force = false) {
  const now = Date.now();
  if (!force && cachedCheck.at > 0 && now - cachedCheck.at < 10_000) {
    return cachedCheck;
  }
  const start = Date.now();
  try {
    const { stdout, stderr } = await execFileAsync('python3', ['scripts/static_check.py'], {
      cwd: __dirname,
      timeout: 8_000,
      maxBuffer: 256 * 1024,
    });
    const combined = [stdout, stderr].filter(Boolean).join('\n').trim() || 'Statik tekshiruv: xato topilmadi';
    cachedCheck = { at: now, ok: true, output: combined, durationMs: Date.now() - start };
  } catch (err) {
    const out = [err?.stdout, err?.stderr, err?.message].filter(Boolean).join('\n').trim();
    cachedCheck = { at: now, ok: false, output: out || 'Tekshiruvda xatolik yuz berdi', durationMs: Date.now() - start };
  }
  return cachedCheck;
}

function safeResolveRepoFile(relPath) {
  if (typeof relPath !== 'string' || relPath.trim() === '' || relPath.includes('\0')) {
    return { error: 'Noto‘g‘ri fayl yo‘li', status: 400 };
  }
  const normalized = relPath.replace(/\\/g, '/').replace(/^\/+/, '');
  const resolved = path.resolve(__dirname, normalized);
  if (resolved === __dirname || !resolved.startsWith(__dirname + path.sep)) {
    return { error: 'Ruxsat etilmagan yo‘l', status: 403 };
  }
  const baseName = path.basename(resolved);
  const ext = path.extname(baseName).toLowerCase();
  if (!ALLOWED_EXTENSIONS.has(ext) || BLOCKED_NAME_PATTERNS.some((re) => re.test(baseName))) {
    return { error: 'Bu turdagi faylni ko‘rish cheklangan', status: 403 };
  }
  if (!fs.existsSync(resolved)) {
    return { error: 'Fayl topilmadi', status: 404 };
  }
  const real = fs.realpathSync(resolved);
  if (!real.startsWith(REAL_ROOT + path.sep)) {
    return { error: 'Ruxsat etilmagan symlink yo‘li', status: 403 };
  }
  const stat = fs.statSync(real);
  if (!stat.isFile()) {
    return { error: 'Bu oddiy fayl emas', status: 400 };
  }
  if (stat.size > 160 * 1024) {
    return { error: 'Fayl hajmi juda katta (160 KB chegarasi)', status: 413 };
  }
  return { real, rel: path.relative(REAL_ROOT, real).replace(/\\/g, '/'), size: stat.size };
}

const app = express();
app.disable('x-powered-by');

app.get('/api/project', async (req, res) => {
  try {
    const force = req.query.refresh === '1';
    const staticCheck = await runStaticCheck(force);

    let totalKt = 0;
    let totalTests = 0;
    const modules = MODULE_DIRS.map((mod) => {
      const modRoot = path.join(__dirname, mod.id);
      const ktFiles = countFilesRecursive(modRoot, (_f, name) => name.endsWith('.kt'));
      const testFiles = ktFiles.filter((f) => f.includes(`${path.sep}src${path.sep}test${path.sep}`));
      totalKt += ktFiles.length;
      totalTests += testFiles.length;
      return {
        id: mod.id,
        label: mod.label,
        role: mod.role,
        kotlinFiles: ktFiles.length,
        testFiles: testFiles.length,
        exists: fs.existsSync(modRoot),
      };
    }).filter((m) => m.exists);

    const stages = STAGE_HIGHLIGHTS.map((s) => ({
      stage: s.stage,
      key: s.key,
      title: s.title,
      status: s.status,
      summary: s.summary,
      files: s.files.map((relPath) => ({
        path: relPath,
        name: path.basename(relPath),
        lines: getFileLineCount(relPath),
        exists: fs.existsSync(path.join(__dirname, relPath)),
      })),
    }));

    const hasWorkflow = fs.existsSync(path.join(__dirname, '.github/workflows/build-apk.yml'));

    res.json({
      name: 'UzAssisten-2',
      stack: 'Kotlin · Jetpack Compose · Android · Pure Domain Core',
      totalKotlinFiles: totalKt,
      totalTestFiles: totalTests,
      moduleCount: modules.length,
      hasGithubActions: hasWorkflow,
      staticCheck,
      modules,
      stages,
    });
  } catch (err) {
    res.status(500).json({ error: err?.message || 'Loyiha ma’lumotini o‘qib bo‘lmadi' });
  }
});

app.get('/api/files', (req, res) => {
  const moduleId = String(req.query.module || '').trim();
  const allowed = MODULE_DIRS.find((m) => m.id === moduleId);
  if (!allowed) {
    res.status(400).json({ error: 'Noma’lum modul' });
    return;
  }
  const modRoot = path.join(__dirname, allowed.id);
  const files = countFilesRecursive(modRoot, (_f, name) => name.endsWith('.kt'))
    .map((abs) => {
      const rel = path.relative(__dirname, abs).replace(/\\/g, '/');
      return {
        path: rel,
        name: path.basename(abs),
        isTest: rel.includes('/src/test/'),
        lines: getFileLineCount(rel),
      };
    })
    .sort((a, b) => a.path.localeCompare(b.path));
  res.json({ module: allowed, files });
});

app.get('/api/file', (req, res) => {
  const check = safeResolveRepoFile(String(req.query.path || ''));
  if (check.error) {
    res.status(check.status).json({ error: check.error });
    return;
  }
  try {
    const content = fs.readFileSync(check.real, 'utf8');
    res.json({
      path: check.rel,
      name: path.basename(check.rel),
      lines: content.split(/\r?\n/).length,
      size: check.size,
      content,
    });
  } catch {
    res.status(500).json({ error: 'Faylni o‘qishda xatolik yuz berdi' });
  }
});

const DASHBOARD_HTML = `<!doctype html>
<html lang="uz">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>UzAssisten-2 — Kotlin Arxitektura Paneli</title>
  <meta name="description" content="UzAssisten-2 Android/Kotlin loyihasi uchun jonli arxitektura, OpenJarvis & Ultron bosqichlari va statik tekshiruv paneli." />
  <style>
    :root {
      --bg: #0b0e14;
      --surface: #121722;
      --surface-2: #171e2c;
      --border: #232c3d;
      --text: #e6edf7;
      --muted: #8b98ae;
      --accent: #38d3d8;
      --accent-soft: rgba(56, 211, 216, 0.12);
      --done: #34d399;
      --done-soft: rgba(52, 211, 153, 0.12);
      --pending: #e09153;
      --pending-soft: rgba(224, 145, 83, 0.12);
      --danger: #f87171;
      --danger-soft: rgba(248, 113, 113, 0.14);
      --radius: 14px;
      --font: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Inter, sans-serif;
      --mono: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
    }
    * { box-sizing: border-box; }
    html, body {
      margin: 0;
      padding: 0;
      background: var(--bg);
      color: var(--text);
      font-family: var(--font);
      -webkit-font-smoothing: antialiased;
      overflow-x: hidden;
    }
    body {
      background-image:
        radial-gradient(900px 420px at 8% -10%, rgba(56, 211, 216, 0.08), transparent 60%),
        radial-gradient(700px 380px at 92% 0%, rgba(139, 124, 255, 0.07), transparent 60%);
      min-height: 100vh;
    }
    .wrap {
      max-width: 1120px;
      margin: 0 auto;
      padding: 20px 16px 48px;
    }
    header {
      display: flex;
      flex-wrap: wrap;
      align-items: flex-start;
      justify-content: space-between;
      gap: 14px;
      padding-bottom: 18px;
      border-bottom: 1px solid var(--border);
    }
    .brand h1 {
      margin: 0;
      font-size: clamp(22px, 4vw, 30px);
      font-weight: 700;
      letter-spacing: -0.02em;
    }
    .brand p {
      margin: 5px 0 0;
      color: var(--muted);
      font-size: 13.5px;
    }
    .actions {
      display: flex;
      align-items: center;
      gap: 10px;
    }
    button {
      font-family: inherit;
      cursor: pointer;
      border: 1px solid var(--border);
      background: var(--surface-2);
      color: var(--text);
      border-radius: 10px;
      padding: 9px 14px;
      font-size: 13px;
      font-weight: 600;
      transition: background 0.15s, border-color 0.15s;
    }
    button:hover { border-color: var(--accent); background: #1c2536; }
    button:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
    .btn-primary {
      background: var(--accent-soft);
      border-color: rgba(56, 211, 216, 0.4);
      color: var(--accent);
    }
    .btn-primary:hover { background: rgba(56, 211, 216, 0.2); }
    .stats {
      display: grid;
      grid-template-columns: repeat(4, minmax(0, 1fr));
      gap: 12px;
      margin-top: 18px;
    }
    .stat {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: var(--radius);
      padding: 14px 16px;
    }
    .stat-label { color: var(--muted); font-size: 12px; font-weight: 500; }
    .stat-val {
      margin-top: 6px;
      font-size: 24px;
      font-weight: 700;
      letter-spacing: -0.02em;
    }
    .stat-val.ok { color: var(--done); font-size: 18px; }
    .stat-val.err { color: var(--danger); font-size: 18px; }
    .stat-sub { margin-top: 3px; font-size: 11.5px; color: var(--muted); }

    .notice {
      margin-top: 14px;
      padding: 12px 14px;
      border-radius: 12px;
      border: 1px solid var(--border);
      background: var(--surface);
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      font-size: 13px;
    }
    .notice.ok { border-color: rgba(52, 211, 153, 0.35); background: var(--done-soft); }
    .notice.err { border-color: rgba(248, 113, 113, 0.4); background: var(--danger-soft); }
    .notice code { font-family: var(--mono); font-size: 12px; white-space: pre-wrap; word-break: break-word; }

    section { margin-top: 26px; }
    .section-head {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      justify-content: space-between;
      gap: 8px;
      margin-bottom: 12px;
    }
    .section-head h2 {
      margin: 0;
      font-size: 16px;
      font-weight: 700;
      letter-spacing: -0.01em;
    }
    .section-head span { font-size: 12.5px; color: var(--muted); }

    .roadmap {
      display: grid;
      grid-template-columns: 1fr;
      gap: 12px;
    }
    .stage-card {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: var(--radius);
      padding: 16px;
    }
    .stage-top {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
    }
    .stage-title {
      display: flex;
      align-items: center;
      gap: 10px;
      min-width: 0;
    }
    .stage-num {
      width: 28px;
      height: 28px;
      border-radius: 8px;
      display: inline-flex;
      align-items: center;
      justify-content: center;
      font-size: 13px;
      font-weight: 700;
      flex-shrink: 0;
      background: var(--surface-2);
      border: 1px solid var(--border);
      color: var(--muted);
    }
    .stage-card.done .stage-num {
      background: var(--done-soft);
      border-color: rgba(52, 211, 153, 0.35);
      color: var(--done);
    }
    .stage-card.pending .stage-num {
      background: var(--pending-soft);
      border-color: rgba(224, 145, 83, 0.3);
      color: var(--pending);
    }
    .stage-title h3 { margin: 0; font-size: 15px; font-weight: 600; }
    .status-text {
      font-size: 12px;
      font-weight: 600;
      flex-shrink: 0;
    }
    .status-text.done { color: var(--done); }
    .status-text.pending { color: var(--pending); }
    .stage-summary {
      margin: 8px 0 0;
      font-size: 13px;
      line-height: 1.5;
      color: var(--muted);
    }
    .file-list {
      margin-top: 12px;
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
      gap: 8px;
    }
    .file-btn {
      text-align: left;
      padding: 9px 11px;
      background: var(--surface-2);
      border: 1px solid var(--border);
      border-radius: 10px;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      min-width: 0;
    }
    .file-name {
      font-family: var(--mono);
      font-size: 12px;
      color: var(--text);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .file-lines {
      font-family: var(--mono);
      font-size: 11px;
      color: var(--muted);
      flex-shrink: 0;
    }

    .modules {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
      gap: 10px;
    }
    .mod-card {
      text-align: left;
      padding: 13px 14px;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: var(--radius);
      display: flex;
      flex-direction: column;
      gap: 5px;
    }
    .mod-card.active {
      border-color: var(--accent);
      background: #142030;
    }
    .mod-top {
      display: flex;
      align-items: center;
      justify-content: space-between;
      width: 100%;
    }
    .mod-name { font-family: var(--mono); font-size: 13.5px; font-weight: 700; color: var(--accent); }
    .mod-count { font-size: 12px; color: var(--muted); font-family: var(--mono); }
    .mod-role { font-size: 12px; color: var(--muted); line-height: 1.4; }

    .browser-panel {
      margin-top: 12px;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: var(--radius);
      padding: 14px;
    }
    .browser-bar {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      margin-bottom: 10px;
    }
    .search-input {
      background: var(--bg);
      border: 1px solid var(--border);
      color: var(--text);
      border-radius: 9px;
      padding: 8px 11px;
      font-size: 13px;
      min-width: 210px;
      font-family: inherit;
    }
    .search-input:focus { outline: 2px solid var(--accent); border-color: transparent; }

    .footer-note {
      margin-top: 28px;
      padding-top: 16px;
      border-top: 1px solid var(--border);
      color: var(--muted);
      font-size: 12.5px;
      line-height: 1.55;
    }

    dialog {
      width: min(920px, calc(100vw - 20px));
      max-height: calc(100vh - 28px);
      background: var(--surface);
      color: var(--text);
      border: 1px solid var(--border);
      border-radius: 16px;
      padding: 0;
      box-shadow: 0 24px 60px rgba(0, 0, 0, 0.55);
    }
    dialog::backdrop { background: rgba(5, 8, 13, 0.78); }
    .dlg-head {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      padding: 14px 16px;
      border-bottom: 1px solid var(--border);
      position: sticky;
      top: 0;
      background: var(--surface);
    }
    .dlg-path {
      font-family: var(--mono);
      font-size: 12.5px;
      color: var(--accent);
      word-break: break-all;
    }
    .dlg-body {
      padding: 14px 16px;
      overflow: auto;
      max-height: calc(100vh - 120px);
    }
    pre {
      margin: 0;
      font-family: var(--mono);
      font-size: 12px;
      line-height: 1.55;
      white-space: pre;
      color: #dbe5f4;
    }

    @media (max-width: 720px) {
      .stats { grid-template-columns: repeat(2, minmax(0, 1fr)); }
      .file-list { grid-template-columns: 1fr; }
      .search-input { width: 100%; min-width: 0; }
      .dlg-head { flex-wrap: wrap; }
    }
  </style>
</head>
<body>
  <div class="wrap">
    <header>
      <div class="brand">
        <h1>UzAssisten-2</h1>
        <p id="subtitle">Kotlin &amp; Android arxitektura paneli yuklanmoqda…</p>
      </div>
      <div class="actions">
        <button id="refreshBtn" type="button" class="btn-primary">Qayta tekshirish</button>
      </div>
    </header>

    <main>
      <div class="stats" aria-label="Loyiha ko‘rsatkichlari">
        <div class="stat">
          <div class="stat-label">Kotlin fayllar</div>
          <div class="stat-val" id="statKt">—</div>
          <div class="stat-sub">Barcha modullar bo‘yicha</div>
        </div>
        <div class="stat">
          <div class="stat-label">Modullar</div>
          <div class="stat-val" id="statMod">—</div>
          <div class="stat-sub">Gradle sub-loyihalari</div>
        </div>
        <div class="stat">
          <div class="stat-label">Test fayllar</div>
          <div class="stat-val" id="statTests">—</div>
          <div class="stat-sub">Unit &amp; migratsiya testlari</div>
        </div>
        <div class="stat">
          <div class="stat-label">Statik tekshiruv</div>
          <div class="stat-val" id="statCheck">—</div>
          <div class="stat-sub" id="statCheckSub">static_check.py</div>
        </div>
      </div>

      <div id="checkBanner" class="notice" role="status" aria-live="polite">
        <code>Tekshiruv natijasi yuklanmoqda…</code>
      </div>

      <section aria-labelledby="roadmapHeading">
        <div class="section-head">
          <h2 id="roadmapHeading">Rivojlantirish bosqichlari</h2>
          <span>Faylni bosing — kodni shu yerning o‘zida ko‘rasiz</span>
        </div>
        <div id="roadmap" class="roadmap"></div>
      </section>

      <section aria-labelledby="modulesHeading">
        <div class="section-head">
          <h2 id="modulesHeading">Modullar</h2>
          <span>Modulni tanlab, uning Kotlin fayllarini ko‘ring</span>
        </div>
        <div id="modules" class="modules"></div>
        <div id="browserPanel" class="browser-panel" hidden>
          <div class="browser-bar">
            <strong id="browserTitle" style="font-size:14px;"></strong>
            <input id="fileSearch" class="search-input" type="search" placeholder="Fayl nomi bo‘yicha qidirish…" aria-label="Fayl qidirish" />
          </div>
          <div id="browserList" class="file-list"></div>
        </div>
      </section>

      <p class="footer-note">
        Eslatma: bu konteynerda Java / Android SDK o‘rnatilmagan, shuning uchun bu yerda jonli Kotlin statik tekshiruvi ishlaydi.
        To‘liq Gradle testlari va APK yig‘ish GitHub Actions orqali bajariladi.
      </p>
    </main>
  </div>

  <dialog id="codeDialog" aria-labelledby="dlgPath">
    <div class="dlg-head">
      <div class="dlg-path" id="dlgPath"></div>
      <div class="actions">
        <button id="copyBtn" type="button">Nusxa olish</button>
        <button id="closeDlgBtn" type="button">Yopish</button>
      </div>
    </div>
    <div class="dlg-body">
      <pre id="dlgCode"></pre>
    </div>
  </dialog>

  <script>
    const state = { project: null, activeModule: null, moduleFiles: [], activeCode: '' };
    const el = (id) => document.getElementById(id);

    function clear(node) {
      while (node.firstChild) node.removeChild(node.firstChild);
    }

    function createFileButton(file) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'file-btn';
      btn.setAttribute('aria-label', file.name + ' faylini ochish');
      const name = document.createElement('span');
      name.className = 'file-name';
      name.textContent = file.name;
      const lines = document.createElement('span');
      lines.className = 'file-lines';
      lines.textContent = file.lines ? file.lines + ' qator' : (file.isTest ? 'test' : '');
      btn.appendChild(name);
      btn.appendChild(lines);
      btn.addEventListener('click', () => openFile(file.path));
      return btn;
    }

    function renderRoadmap(stages) {
      const root = el('roadmap');
      clear(root);
      for (const stage of stages) {
        const card = document.createElement('article');
        card.className = 'stage-card ' + stage.status;

        const top = document.createElement('div');
        top.className = 'stage-top';

        const titleWrap = document.createElement('div');
        titleWrap.className = 'stage-title';
        const num = document.createElement('span');
        num.className = 'stage-num';
        num.textContent = String(stage.stage);
        const h3 = document.createElement('h3');
        h3.textContent = stage.title;
        titleWrap.appendChild(num);
        titleWrap.appendChild(h3);

        const st = document.createElement('span');
        st.className = 'status-text ' + stage.status;
        st.textContent = stage.status === 'done' ? 'Tayyor' : 'Navbatda';

        top.appendChild(titleWrap);
        top.appendChild(st);
        card.appendChild(top);

        const summary = document.createElement('p');
        summary.className = 'stage-summary';
        summary.textContent = stage.summary;
        card.appendChild(summary);

        const existingFiles = (stage.files || []).filter((f) => f.exists);
        if (existingFiles.length > 0) {
          const list = document.createElement('div');
          list.className = 'file-list';
          for (const f of existingFiles) {
            list.appendChild(createFileButton(f));
          }
          card.appendChild(list);
        }
        root.appendChild(card);
      }
    }

    function renderModules(modules) {
      const root = el('modules');
      clear(root);
      for (const mod of modules) {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'mod-card' + (state.activeModule === mod.id ? ' active' : '');
        btn.setAttribute('aria-pressed', String(state.activeModule === mod.id));

        const top = document.createElement('div');
        top.className = 'mod-top';
        const name = document.createElement('span');
        name.className = 'mod-name';
        name.textContent = ':' + mod.label;
        const count = document.createElement('span');
        count.className = 'mod-count';
        count.textContent = mod.kotlinFiles + ' fayl';
        top.appendChild(name);
        top.appendChild(count);

        const role = document.createElement('span');
        role.className = 'mod-role';
        role.textContent = mod.role;

        btn.appendChild(top);
        btn.appendChild(role);
        btn.addEventListener('click', () => loadModuleFiles(mod.id, mod.label));
        root.appendChild(btn);
      }
    }

    function renderModuleFiles() {
      const q = el('fileSearch').value.trim().toLowerCase();
      const filtered = q
        ? state.moduleFiles.filter((f) => f.path.toLowerCase().includes(q))
        : state.moduleFiles;
      const list = el('browserList');
      clear(list);
      if (filtered.length === 0) {
        const empty = document.createElement('div');
        empty.style.color = '#8b98ae';
        empty.style.fontSize = '13px';
        empty.textContent = 'Mos fayl topilmadi.';
        list.appendChild(empty);
        return;
      }
      for (const f of filtered) {
        list.appendChild(createFileButton(f));
      }
    }

    async function loadModuleFiles(id, label) {
      state.activeModule = id;
      if (state.project) renderModules(state.project.modules);
      const panel = el('browserPanel');
      panel.hidden = false;
      el('browserTitle').textContent = ':' + label + ' — Kotlin fayllar';
      el('fileSearch').value = '';
      try {
        const res = await fetch('/api/files?module=' + encodeURIComponent(id));
        const data = await res.json();
        state.moduleFiles = data.files || [];
        renderModuleFiles();
      } catch {
        state.moduleFiles = [];
        renderModuleFiles();
      }
    }

    async function openFile(filePath) {
      const dlg = el('codeDialog');
      el('dlgPath').textContent = filePath;
      el('dlgCode').textContent = 'Yuklanmoqda…';
      state.activeCode = '';
      if (typeof dlg.showModal === 'function') dlg.showModal();
      try {
        const res = await fetch('/api/file?path=' + encodeURIComponent(filePath));
        const data = await res.json();
        if (!res.ok) throw new Error(data.error || 'Yuklab bo‘lmadi');
        state.activeCode = data.content || '';
        el('dlgPath').textContent = data.path + ' (' + data.lines + ' qator)';
        el('dlgCode').textContent = state.activeCode;
      } catch (err) {
        el('dlgCode').textContent = 'Xato: ' + (err.message || 'Faylni o‘qib bo‘lmadi');
      }
    }

    async function loadProject(refresh = false) {
      const btn = el('refreshBtn');
      btn.disabled = true;
      btn.textContent = refresh ? 'Tekshirilmoqda…' : 'Yuklanmoqda…';
      try {
        const res = await fetch('/api/project' + (refresh ? '?refresh=1' : ''));
        const data = await res.json();
        if (!res.ok) throw new Error(data.error || 'Server xatosi');
        state.project = data;

        el('subtitle').textContent = data.stack;
        el('statKt').textContent = String(data.totalKotlinFiles);
        el('statMod').textContent = String(data.moduleCount);
        el('statTests').textContent = String(data.totalTestFiles);

        const ok = Boolean(data.staticCheck && data.staticCheck.ok);
        const statCheck = el('statCheck');
        statCheck.textContent = ok ? 'Toza' : 'Xato bor';
        statCheck.className = 'stat-val ' + (ok ? 'ok' : 'err');
        el('statCheckSub').textContent = (data.staticCheck.durationMs || 0) + ' ms · static_check.py';

        const banner = el('checkBanner');
        banner.className = 'notice ' + (ok ? 'ok' : 'err');
        clear(banner);
        const code = document.createElement('code');
        code.textContent = data.staticCheck.output || '';
        banner.appendChild(code);

        renderRoadmap(data.stages || []);
        renderModules(data.modules || []);
      } catch (err) {
        const banner = el('checkBanner');
        banner.className = 'notice err';
        clear(banner);
        const code = document.createElement('code');
        code.textContent = 'Ma’lumot yuklanmadi: ' + (err.message || 'noma’lum xato');
        banner.appendChild(code);
      } finally {
        btn.disabled = false;
        btn.textContent = 'Qayta tekshirish';
      }
    }

    el('refreshBtn').addEventListener('click', () => loadProject(true));
    el('fileSearch').addEventListener('input', renderModuleFiles);
    el('closeDlgBtn').addEventListener('click', () => el('codeDialog').close());
    el('copyBtn').addEventListener('click', async () => {
      if (!state.activeCode) return;
      try {
        await navigator.clipboard.writeText(state.activeCode);
        el('copyBtn').textContent = 'Nusxalandi';
        setTimeout(() => { el('copyBtn').textContent = 'Nusxa olish'; }, 1400);
      } catch {
        el('copyBtn').textContent = 'Nusxalab bo‘lmadi';
      }
    });

    loadProject(false);
  </script>
</body>
</html>`;

if (fs.existsSync(distDir) && fs.existsSync(indexPath)) {
  app.use(express.static(distDir));
}

app.use((_req, res) => {
  if (fs.existsSync(indexPath)) {
    res.sendFile(indexPath);
    return;
  }
  res.type('html').send(DASHBOARD_HTML);
});

app.listen(PORT, '0.0.0.0', () => {
  console.log(`UzAssisten-2 dashboard running on http://0.0.0.0:${PORT}`);
});
