export interface DeviceWorkspaceEntry {
  id: string;
  name: string;
  path: string;
  mimeType: string;
  sizeBytes: number;
  updatedAt: number;
  source: 'folder' | 'workspace' | 'ai';
  isImage: boolean;
  width?: number;
  height?: number;
}

interface StoredRecord {
  id: string;
  name: string;
  path: string;
  mimeType: string;
  sizeBytes: number;
  updatedAt: number;
  source: 'workspace' | 'ai';
  isImage: boolean;
  width?: number;
  height?: number;
  blob: Blob;
}

interface FolderFileRecord {
  entry: DeviceWorkspaceEntry;
  handle: FileSystemFileHandle;
}

const DB_NAME = 'uzassistent_device_ws';
const DB_VERSION = 2;
const STORE_NAME = 'files';
const HANDLES_STORE = 'handles';
const FILES_EVENT = 'uzassistent-files-updated';

let connectedDirHandle: FileSystemDirectoryHandle | null = null;
let folderRecords: FolderFileRecord[] = [];

function emitFilesUpdate() {
  window.dispatchEvent(new CustomEvent(FILES_EVENT));
}

export function subscribeDeviceWorkspace(listener: () => void): () => void {
  window.addEventListener(FILES_EVENT, listener);
  return () => window.removeEventListener(FILES_EVENT, listener);
}

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_NAME)) {
        db.createObjectStore(STORE_NAME, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(HANDLES_STORE)) {
        db.createObjectStore(HANDLES_STORE);
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

async function saveStoredDirHandle(handle: FileSystemDirectoryHandle | null): Promise<void> {
  try {
    const db = await openDb();
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(HANDLES_STORE, 'readwrite');
      const store = tx.objectStore(HANDLES_STORE);
      if (handle) store.put(handle, 'rootDir');
      else store.delete('rootDir');
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
  } catch {
    // ignore browsers that do not support structured cloning handles
  }
}

async function loadStoredDirHandle(): Promise<FileSystemDirectoryHandle | null> {
  try {
    const db = await openDb();
    return await new Promise((resolve) => {
      const tx = db.transaction(HANDLES_STORE, 'readonly');
      const req = tx.objectStore(HANDLES_STORE).get('rootDir');
      req.onsuccess = () => resolve((req.result as FileSystemDirectoryHandle) || null);
      req.onerror = () => resolve(null);
    });
  } catch {
    return null;
  }
}

async function idbGetAll(): Promise<StoredRecord[]> {
  try {
    const db = await openDb();
    return await new Promise((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readonly');
      const req = tx.objectStore(STORE_NAME).getAll();
      req.onsuccess = () => resolve((req.result as StoredRecord[]) || []);
      req.onerror = () => reject(req.error);
    });
  } catch {
    return [];
  }
}

async function idbPut(record: StoredRecord): Promise<void> {
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    tx.objectStore(STORE_NAME).put(record);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
  emitFilesUpdate();
}

async function idbDelete(id: string): Promise<void> {
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    tx.objectStore(STORE_NAME).delete(id);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
  emitFilesUpdate();
}

function inferMimeType(name: string, fallback = 'application/octet-stream'): string {
  const ext = name.split('.').pop()?.toLowerCase() || '';
  const map: Record<string, string> = {
    png: 'image/png',
    jpg: 'image/jpeg',
    jpeg: 'image/jpeg',
    webp: 'image/webp',
    gif: 'image/gif',
    svg: 'image/svg+xml',
    bmp: 'image/bmp',
    txt: 'text/plain',
    md: 'text/markdown',
    json: 'application/json',
    csv: 'text/csv',
    html: 'text/html',
    htm: 'text/html',
    css: 'text/css',
    js: 'text/javascript',
    ts: 'text/typescript',
    tsx: 'text/typescript',
    jsx: 'text/javascript',
    py: 'text/x-python',
    kt: 'text/x-kotlin',
    java: 'text/x-java',
    xml: 'application/xml',
    log: 'text/plain',
    pdf: 'application/pdf',
  };
  return map[ext] || fallback;
}

function isImageFile(name: string, mime: string): boolean {
  if (mime.startsWith('image/')) return true;
  return /\.(png|jpe?g|webp|gif|bmp|svg)$/i.test(name);
}

function blobToDataUrl(blob: Blob): Promise<string> {
  return new Promise((resolve) => {
    const reader = new FileReader();
    reader.onloadend = () => resolve(String(reader.result || ''));
    reader.readAsDataURL(blob);
  });
}

function loadImageDimensions(dataUrl: string): Promise<{ width: number; height: number } | null> {
  return new Promise((resolve) => {
    const img = new Image();
    img.onload = () => resolve({ width: img.naturalWidth, height: img.naturalHeight });
    img.onerror = () => resolve(null);
    img.src = dataUrl;
  });
}

async function indexDirectoryHandle(dir: FileSystemDirectoryHandle) {
  const collected: FolderFileRecord[] = [];
  async function walk(curr: FileSystemDirectoryHandle, prefix: string, depth: number) {
    if (depth > 3 || collected.length >= 200) return;
    const entries = (curr as unknown as {
      values: () => AsyncIterable<FileSystemHandle>;
    }).values();
    for await (const handle of entries) {
      if (collected.length >= 200) break;
      const relPath = prefix ? `${prefix}/${handle.name}` : handle.name;
      if (handle.kind === 'file') {
        const fileHandle = handle as FileSystemFileHandle;
        try {
          const file = await fileHandle.getFile();
          const mime = file.type || inferMimeType(file.name);
          collected.push({
            handle: fileHandle,
            entry: {
              id: `folder:${relPath}`,
              name: file.name,
              path: relPath,
              mimeType: mime,
              sizeBytes: file.size,
              updatedAt: file.lastModified || Date.now(),
              source: 'folder',
              isImage: isImageFile(file.name, mime),
            },
          });
        } catch {
          // ignore unreadable system file
        }
      } else if (handle.kind === 'directory' && !handle.name.startsWith('.')) {
        await walk(handle as FileSystemDirectoryHandle, relPath, depth + 1);
      }
    }
  }
  await walk(dir, '', 0);
  folderRecords = collected;
  emitFilesUpdate();
}

async function findMatch(queryName: string): Promise<{
  kind: 'folder' | 'idb';
  folderRec?: FolderFileRecord;
  idbRec?: StoredRecord;
} | null> {
  const q = queryName.trim().toLowerCase();
  if (!q) return null;

  const exactFolder = folderRecords.find(
    (r) => r.entry.path.toLowerCase() === q || r.entry.name.toLowerCase() === q,
  );
  if (exactFolder) return { kind: 'folder', folderRec: exactFolder };

  const allIdb = await idbGetAll();
  const exactIdb = allIdb.find(
    (r) => r.path.toLowerCase() === q || r.name.toLowerCase() === q || r.id.toLowerCase() === q,
  );
  if (exactIdb) return { kind: 'idb', idbRec: exactIdb };

  const partialFolder = folderRecords.find(
    (r) => r.entry.name.toLowerCase().includes(q) || r.entry.path.toLowerCase().includes(q),
  );
  if (partialFolder) return { kind: 'folder', folderRec: partialFolder };

  const partialIdb = allIdb.find(
    (r) => r.name.toLowerCase().includes(q) || r.path.toLowerCase().includes(q),
  );
  if (partialIdb) return { kind: 'idb', idbRec: partialIdb };

  return null;
}

export const DeviceWorkspaceService = {
  isFolderPickerSupported(): boolean {
    return typeof window !== 'undefined' && 'showDirectoryPicker' in window;
  },

  getConnectedFolderName(): string | null {
    return connectedDirHandle?.name ?? null;
  },

  async initAutoRestore(): Promise<void> {
    if (connectedDirHandle) return;
    const saved = await loadStoredDirHandle();
    if (!saved) return;
    try {
      const permApi = saved as unknown as {
        queryPermission?: (desc: { mode: 'read' | 'readwrite' }) => Promise<PermissionState>;
      };
      const state = permApi.queryPermission
        ? await permApi.queryPermission({ mode: 'readwrite' })
        : 'granted';
      if (state === 'granted') {
        connectedDirHandle = saved;
        await indexDirectoryHandle(saved);
      }
    } catch {
      // ignore permission check errors
    }
  },

  async connectDeviceFolder(): Promise<{ ok: boolean; folderName?: string; count: number; message: string }> {
    const picker = (window as unknown as {
      showDirectoryPicker?: (opts?: { mode?: 'read' | 'readwrite' }) => Promise<FileSystemDirectoryHandle>;
    }).showDirectoryPicker;
    if (!picker) {
      return {
        ok: false,
        count: 0,
        message: 'Brauzer to‘g‘ridan-to‘g‘ri jild ruxsatini qo‘llamaydi; fayl yoki rasmlarni tanlash tugmasidan foydalaning.',
      };
    }
    try {
      const dir = await picker({ mode: 'readwrite' });
      connectedDirHandle = dir;
      await saveStoredDirHandle(dir);
      await indexDirectoryHandle(dir);
      return {
        ok: true,
        folderName: dir.name,
        count: folderRecords.length,
        message: `"${dir.name}" jildi ulandi (${folderRecords.length} ta fayl topildi).`,
      };
    } catch (err) {
      const name = (err as Error)?.name || '';
      if (name === 'AbortError') {
        return { ok: false, count: 0, message: 'Jild tanlash bekor qilindi.' };
      }
      return { ok: false, count: 0, message: (err as Error)?.message || 'Jildga ruxsat berilmadi.' };
    }
  },

  async refreshFolder(): Promise<void> {
    if (connectedDirHandle) {
      await indexDirectoryHandle(connectedDirHandle);
    }
  },

  disconnectDeviceFolder() {
    connectedDirHandle = null;
    folderRecords = [];
    void saveStoredDirHandle(null);
    emitFilesUpdate();
  },

  async buildLiveFilesSummary(): Promise<string> {
    const list = await DeviceWorkspaceService.listEntries();
    const folder = DeviceWorkspaceService.getConnectedFolderName();
    if (list.length === 0) {
      return folder ? `Ulangan jild (${folder}): bo‘sh.` : "Hali fayl/rasm ulanmagan.";
    }
    const items = list
      .slice(0, 25)
      .map(
        (f) =>
          `- ${f.path} [${f.isImage ? 'RASM' : 'FAYL'}, ${Math.max(1, Math.round(f.sizeBytes / 1024))} KB]`,
      )
      .join('\n');
    return `${folder ? `Ulangan jild: ${folder}\n` : ''}Jami ${list.length} ta fayl/rasm:\n${items}`;
  },

  async importFileList(files: FileList | File[]): Promise<DeviceWorkspaceEntry[]> {
    const list = Array.from(files).slice(0, 60);
    const saved: DeviceWorkspaceEntry[] = [];
    for (const file of list) {
      const mime = file.type || inferMimeType(file.name);
      const isImg = isImageFile(file.name, mime);
      let dims: { width: number; height: number } | null = null;
      if (isImg) {
        const url = await blobToDataUrl(file);
        dims = await loadImageDimensions(url);
      }
      const rel = (file as File & { webkitRelativePath?: string }).webkitRelativePath || file.name;
      const rec: StoredRecord = {
        id: `ws:${rel}`,
        name: file.name,
        path: rel,
        mimeType: mime,
        sizeBytes: file.size,
        updatedAt: file.lastModified || Date.now(),
        source: 'workspace',
        isImage: isImg,
        width: dims?.width,
        height: dims?.height,
        blob: file,
      };
      await idbPut(rec);
      const { blob: _b, ...entry } = rec;
      void _b;
      saved.push(entry);
    }
    return saved;
  },

  async saveGeneratedEntry(params: {
    name: string;
    mimeType: string;
    blob: Blob;
    source?: 'workspace' | 'ai';
    width?: number;
    height?: number;
  }): Promise<DeviceWorkspaceEntry> {
    const isImg = isImageFile(params.name, params.mimeType);
    let width = params.width;
    let height = params.height;
    if (isImg && (!width || !height)) {
      const url = await blobToDataUrl(params.blob);
      const dims = await loadImageDimensions(url);
      width = dims?.width;
      height = dims?.height;
    }

    // If a real device folder is connected with write permission, save directly there too!
    if (connectedDirHandle) {
      try {
        const fh = await connectedDirHandle.getFileHandle(params.name, { create: true });
        const writable = await fh.createWritable();
        await writable.write(params.blob);
        await writable.close();
        await indexDirectoryHandle(connectedDirHandle);
      } catch {
        // fallback cleanly to IndexedDB workspace
      }
    }

    const rec: StoredRecord = {
      id: `ws:${params.name}`,
      name: params.name,
      path: params.name,
      mimeType: params.mimeType || inferMimeType(params.name),
      sizeBytes: params.blob.size,
      updatedAt: Date.now(),
      source: params.source ?? 'ai',
      isImage: isImg,
      width,
      height,
      blob: params.blob,
    };
    await idbPut(rec);
    const { blob: _b, ...entry } = rec;
    void _b;
    return entry;
  },

  async listEntries(filter?: {
    query?: string;
    kind?: 'all' | 'image' | 'document';
  }): Promise<DeviceWorkspaceEntry[]> {
    const allIdb = await idbGetAll();
    const map = new Map<string, DeviceWorkspaceEntry>();
    folderRecords.forEach((r) => map.set(r.entry.path.toLowerCase(), r.entry));
    allIdb.forEach((rec) => {
      const key = rec.path.toLowerCase();
      if (!map.has(key)) {
        const { blob: _b, ...entry } = rec;
        void _b;
        map.set(key, entry);
      }
    });

    let items = Array.from(map.values()).sort((a, b) => b.updatedAt - a.updatedAt);
    const kind = filter?.kind || 'all';
    if (kind === 'image') items = items.filter((i) => i.isImage);
    else if (kind === 'document') items = items.filter((i) => !i.isImage);

    const q = (filter?.query || '').trim().toLowerCase();
    if (q) {
      items = items.filter(
        (i) => i.name.toLowerCase().includes(q) || i.path.toLowerCase().includes(q),
      );
    }
    return items;
  },

  async getBlobAndEntry(queryName: string): Promise<{
    entry: DeviceWorkspaceEntry;
    blob: Blob;
    folderHandle?: FileSystemFileHandle;
  } | null> {
    const match = await findMatch(queryName);
    if (!match) return null;
    if (match.kind === 'folder' && match.folderRec) {
      const file = await match.folderRec.handle.getFile();
      return {
        entry: { ...match.folderRec.entry, sizeBytes: file.size, updatedAt: file.lastModified },
        blob: file,
        folderHandle: match.folderRec.handle,
      };
    }
    if (match.kind === 'idb' && match.idbRec) {
      const { blob, ...entry } = match.idbRec;
      return { entry, blob };
    }
    return null;
  },

  async readTextFile(queryName: string): Promise<{
    found: boolean;
    entry?: DeviceWorkspaceEntry;
    content?: string;
    dataUrl?: string;
    error?: string;
  }> {
    const res = await DeviceWorkspaceService.getBlobAndEntry(queryName);
    if (!res) return { found: false, error: `"${queryName}" fayli topilmadi.` };
    if (res.entry.isImage) {
      const dataUrl = await blobToDataUrl(res.blob);
      return {
        found: true,
        entry: res.entry,
        dataUrl,
        error: 'Bu rasm fayli. Uni inspect_image yoki edit_device_image bilan ko‘ring.',
      };
    }
    const text = await res.blob.text().catch(() => '');
    const dataUrl = await blobToDataUrl(res.blob);
    return {
      found: true,
      entry: res.entry,
      content: text.slice(0, 32_000),
      dataUrl,
    };
  },

  async readImageData(queryName: string): Promise<{
    found: boolean;
    entry?: DeviceWorkspaceEntry;
    dataUrl?: string;
    base64Data?: string;
    width?: number;
    height?: number;
    error?: string;
  }> {
    const res = await DeviceWorkspaceService.getBlobAndEntry(queryName);
    if (!res) return { found: false, error: `"${queryName}" rasmi topilmadi.` };
    if (!res.entry.isImage) {
      return { found: false, error: `"${res.entry.name}" rasm emas (${res.entry.mimeType}).` };
    }
    const dataUrl = await blobToDataUrl(res.blob);
    const dims = await loadImageDimensions(dataUrl);
    const base64Data = dataUrl.includes(',') ? dataUrl.split(',')[1] : '';
    return {
      found: true,
      entry: {
        ...res.entry,
        width: dims?.width ?? res.entry.width,
        height: dims?.height ?? res.entry.height,
      },
      dataUrl,
      base64Data,
      width: dims?.width,
      height: dims?.height,
    };
  },

  async previewTextEdit(params: {
    filename: string;
    mode: 'overwrite' | 'append' | 'prepend' | 'replace';
    content?: string;
    find?: string;
    replaceWith?: string;
  }): Promise<{
    ok: boolean;
    filename: string;
    oldText: string;
    newText: string;
    exists: boolean;
    summary: string;
  }> {
    const existing = await DeviceWorkspaceService.getBlobAndEntry(params.filename);
    const currText = existing ? await existing.blob.text().catch(() => '') : '';
    let nextText = currText;

    if (params.mode === 'overwrite') {
      nextText = params.content ?? '';
    } else if (params.mode === 'append') {
      const addition = params.content ?? '';
      nextText = currText ? `${currText.replace(/\n+$/, '')}\n${addition}` : addition;
    } else if (params.mode === 'prepend') {
      const prefix = params.content ?? '';
      nextText = currText ? `${prefix}\n${currText}` : prefix;
    } else if (params.mode === 'replace') {
      if (!existing) {
        return {
          ok: false,
          filename: params.filename,
          oldText: '',
          newText: '',
          exists: false,
          summary: `"${params.filename}" fayli topilmadi.`,
        };
      }
      if (!params.find) {
        return {
          ok: false,
          filename: existing.entry.name,
          oldText: currText,
          newText: currText,
          exists: true,
          summary: 'replace rejimi uchun find matni kerak.',
        };
      }
      if (!currText.includes(params.find)) {
        return {
          ok: false,
          filename: existing.entry.name,
          oldText: currText,
          newText: currText,
          exists: true,
          summary: `"${params.find}" matni faylda topilmadi.`,
        };
      }
      nextText = currText.split(params.find).join(params.replaceWith ?? '');
    }

    const finalName = existing?.entry.name || params.filename;
    return {
      ok: true,
      filename: finalName,
      oldText: currText,
      newText: nextText,
      exists: Boolean(existing),
      summary: existing
        ? `"${finalName}" fayli uchun o‘zgarishlar diff ko‘rinishida tayyorlandi.`
        : `"${finalName}" yangi fayli uchun diff tayyorlandi.`,
    };
  },

  async editTextFile(params: {
    filename: string;
    mode: 'overwrite' | 'append' | 'prepend' | 'replace';
    content?: string;
    find?: string;
    replaceWith?: string;
  }): Promise<{
    ok: boolean;
    entry?: DeviceWorkspaceEntry;
    dataUrl?: string;
    summary: string;
  }> {
    const preview = await DeviceWorkspaceService.previewTextEdit(params);
    if (!preview.ok) {
      return { ok: false, summary: preview.summary };
    }
    const existing = await DeviceWorkspaceService.getBlobAndEntry(params.filename);
    const finalName = preview.filename;
    const mime = existing?.entry.mimeType || inferMimeType(finalName, 'text/plain');
    const newBlob = new Blob([preview.newText], { type: `${mime};charset=utf-8` });

    // Write back directly to disk file handle if present
    let wroteToDisk = false;
    if (existing?.folderHandle) {
      try {
        const writable = await existing.folderHandle.createWritable();
        await writable.write(newBlob);
        await writable.close();
        wroteToDisk = true;
        if (connectedDirHandle) await indexDirectoryHandle(connectedDirHandle);
      } catch {
        // fallback to workspace copy
      }
    }

    const entry = await DeviceWorkspaceService.saveGeneratedEntry({
      name: finalName,
      mimeType: mime,
      blob: newBlob,
      source: existing?.entry.source === 'folder' ? 'workspace' : 'ai',
    });
    const dataUrl = await blobToDataUrl(newBlob);
    return {
      ok: true,
      entry,
      dataUrl,
      summary: wroteToDisk
        ? `"${finalName}" fayli to‘g‘ridan-to‘g‘ri qurilma jildida yangilandi (${newBlob.size} bayt).`
        : `"${finalName}" fayli tahrirlandi (${newBlob.size} bayt). Chat kartasidan yuklab olishingiz mumkin.`,
    };
  },

  async editImageFile(params: {
    filename: string;
    operation:
      | 'rotate'
      | 'grayscale'
      | 'invert'
      | 'sepia'
      | 'resize'
      | 'brightness'
      | 'crop_square'
      | 'caption';
    value?: string;
    outputFilename?: string;
  }): Promise<{
    ok: boolean;
    entry?: DeviceWorkspaceEntry;
    dataUrl?: string;
    base64Data?: string;
    width?: number;
    height?: number;
    summary: string;
  }> {
    const imgData = await DeviceWorkspaceService.readImageData(params.filename);
    if (!imgData.found || !imgData.dataUrl || !imgData.entry) {
      return { ok: false, summary: imgData.error || `"${params.filename}" rasmi topilmadi.` };
    }

    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const el = new Image();
      el.onload = () => resolve(el);
      el.onerror = () => reject(new Error('Rasmni yuklab bo‘lmadi'));
      el.src = imgData.dataUrl!;
    });

    const canvas = document.createElement('canvas');
    const ctx = canvas.getContext('2d');
    if (!ctx) return { ok: false, summary: 'Canvas konteksti mavjud emas.' };

    const op = params.operation;
    if (op === 'rotate') {
      const deg = ((Number(params.value) || 90) % 360 + 360) % 360;
      const rad = (deg * Math.PI) / 180;
      if (deg === 90 || deg === 270) {
        canvas.width = img.naturalHeight;
        canvas.height = img.naturalWidth;
      } else {
        canvas.width = img.naturalWidth;
        canvas.height = img.naturalHeight;
      }
      ctx.translate(canvas.width / 2, canvas.height / 2);
      ctx.rotate(rad);
      ctx.drawImage(img, -img.naturalWidth / 2, -img.naturalHeight / 2);
    } else if (op === 'resize') {
      const parts = (params.value || '800').toLowerCase().split('x');
      const targetW = Math.max(32, Math.min(4096, Number(parts[0]) || 800));
      const targetH = parts[1]
        ? Math.max(32, Math.min(4096, Number(parts[1])))
        : Math.round((targetW / img.naturalWidth) * img.naturalHeight);
      canvas.width = targetW;
      canvas.height = targetH;
      ctx.drawImage(img, 0, 0, targetW, targetH);
    } else if (op === 'crop_square') {
      const side = Math.min(img.naturalWidth, img.naturalHeight);
      const sx = Math.floor((img.naturalWidth - side) / 2);
      const sy = Math.floor((img.naturalHeight - side) / 2);
      canvas.width = side;
      canvas.height = side;
      ctx.drawImage(img, sx, sy, side, side, 0, 0, side, side);
    } else {
      canvas.width = img.naturalWidth;
      canvas.height = img.naturalHeight;
      if (op === 'grayscale') ctx.filter = 'grayscale(100%)';
      else if (op === 'invert') ctx.filter = 'invert(100%)';
      else if (op === 'sepia') ctx.filter = 'sepia(100%)';
      else if (op === 'brightness') {
        const pct = Math.max(20, Math.min(300, Number(params.value) || 125));
        ctx.filter = `brightness(${pct}%)`;
      }
      ctx.drawImage(img, 0, 0);
      ctx.filter = 'none';

      if (op === 'caption' && (params.value || '').trim()) {
        const text = params.value!.trim();
        const fontSize = Math.max(18, Math.round(canvas.width * 0.045));
        ctx.font = `700 ${fontSize}px sans-serif`;
        const barH = Math.round(fontSize * 1.9);
        ctx.fillStyle = 'rgba(10, 14, 24, 0.72)';
        ctx.fillRect(0, canvas.height - barH, canvas.width, barH);
        ctx.fillStyle = '#F8FAFC';
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        ctx.fillText(text, canvas.width / 2, canvas.height - barH / 2, canvas.width - 32);
      }
    }

    const outBlob = await new Promise<Blob>((resolve, reject) => {
      canvas.toBlob((b) => (b ? resolve(b) : reject(new Error('Rasm eksport qilinmadi'))), 'image/png');
    });

    const baseName = imgData.entry.name.replace(/\.[^.]+$/, '');
    const outName = (params.outputFilename || `${baseName}_edited.png`).trim();
    const entry = await DeviceWorkspaceService.saveGeneratedEntry({
      name: outName,
      mimeType: 'image/png',
      blob: outBlob,
      source: 'ai',
      width: canvas.width,
      height: canvas.height,
    });
    const outDataUrl = await blobToDataUrl(outBlob);
    const base64Data = outDataUrl.includes(',') ? outDataUrl.split(',')[1] : '';

    return {
      ok: true,
      entry,
      dataUrl: outDataUrl,
      base64Data,
      width: canvas.width,
      height: canvas.height,
      summary: `"${outName}" (${canvas.width}x${canvas.height}) rasmga '${op}' tahriri qo‘llandi va chat hamda Downloads jildi uchun tayyorlandi.`,
    };
  },

  async deleteEntry(idOrName: string): Promise<boolean> {
    const all = await idbGetAll();
    const match = all.find(
      (r) => r.id === idOrName || r.name.toLowerCase() === idOrName.toLowerCase(),
    );
    if (match) {
      await idbDelete(match.id);
      return true;
    }
    return false;
  },
};
