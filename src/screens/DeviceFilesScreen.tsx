import React, { useEffect, useRef, useState } from 'react';
import {
  Download,
  Edit3,
  FileText,
  FolderOpen,
  FolderPlus,
  Image as ImageIcon,
  Menu,
  RefreshCw,
  RotateCw,
  Search,
  Sparkles,
  Trash2,
  Upload,
  X,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  DeviceWorkspaceEntry,
  DeviceWorkspaceService,
  subscribeDeviceWorkspace,
} from '../services/deviceWorkspace';

export const DeviceFilesScreen: React.FC<{ onOpenMenu: () => void }> = ({ onOpenMenu }) => {
  const { navigate } = useApp();
  const [entries, setEntries] = useState<DeviceWorkspaceEntry[]>([]);
  const [search, setSearch] = useState('');
  const [kind, setKind] = useState<'all' | 'image' | 'document'>('all');
  const [statusMsg, setStatusMsg] = useState('');
  const [previewMap, setPreviewMap] = useState<Record<string, string>>({});

  // Inspector / Editor modal state
  const [activeEntry, setActiveEntry] = useState<DeviceWorkspaceEntry | null>(null);
  const [activeImageUrl, setActiveImageUrl] = useState('');
  const [activeText, setActiveText] = useState('');
  const [isSaving, setIsSaving] = useState(false);

  const filesInputRef = useRef<HTMLInputElement | null>(null);
  const folderInputRef = useRef<HTMLInputElement | null>(null);
  const connectedFolder = DeviceWorkspaceService.getConnectedFolderName();
  const folderApiSupported = DeviceWorkspaceService.isFolderPickerSupported();

  const flash = (msg: string) => {
    setStatusMsg(msg);
    window.setTimeout(() => setStatusMsg(''), 3200);
  };

  const loadList = async () => {
    const list = await DeviceWorkspaceService.listEntries({ query: search, kind });
    setEntries(list);
    // Load lightweight previews for images
    const nextThumbs: Record<string, string> = {};
    for (const item of list.filter((e) => e.isImage).slice(0, 24)) {
      const img = await DeviceWorkspaceService.readImageData(item.path);
      if (img.dataUrl) nextThumbs[item.id] = img.dataUrl;
    }
    setPreviewMap(nextThumbs);
  };

  useEffect(() => {
    void loadList();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [search, kind]);

  useEffect(() => subscribeDeviceWorkspace(() => void loadList()), []);

  const handleConnectFolder = async () => {
    if (folderApiSupported) {
      const res = await DeviceWorkspaceService.connectDeviceFolder();
      flash(res.message);
      await loadList();
    } else {
      folderInputRef.current?.click();
    }
  };

  const handleOpenEntry = async (entry: DeviceWorkspaceEntry) => {
    setActiveEntry(entry);
    setActiveImageUrl('');
    setActiveText('');
    if (entry.isImage) {
      const img = await DeviceWorkspaceService.readImageData(entry.path);
      if (img.dataUrl) setActiveImageUrl(img.dataUrl);
    } else {
      const txt = await DeviceWorkspaceService.readTextFile(entry.path);
      setActiveText(txt.content || '');
    }
  };

  const handleSaveText = async () => {
    if (!activeEntry) return;
    setIsSaving(true);
    const res = await DeviceWorkspaceService.editTextFile({
      filename: activeEntry.path,
      mode: 'overwrite',
      content: activeText,
    });
    setIsSaving(false);
    flash(res.summary);
    await loadList();
  };

  const handleQuickImageEdit = async (
    op: 'rotate' | 'grayscale' | 'sepia' | 'crop_square',
    val?: string,
  ) => {
    if (!activeEntry) return;
    setIsSaving(true);
    const res = await DeviceWorkspaceService.editImageFile({
      filename: activeEntry.path,
      operation: op,
      value: val,
      outputFilename: activeEntry.name,
    });
    setIsSaving(false);
    if (res.ok && res.dataUrl) {
      setActiveImageUrl(res.dataUrl);
      flash(res.summary);
      await loadList();
    } else {
      flash(res.summary);
    }
  };

  const handleDownload = async (entry: DeviceWorkspaceEntry) => {
    const found = await DeviceWorkspaceService.getBlobAndEntry(entry.path);
    if (!found) return;
    const url = URL.createObjectURL(found.blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = entry.name;
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="flex flex-col h-full w-full bg-[var(--bg)]">
      <div className="max-w-3xl w-full mx-auto flex flex-col h-full px-4">
        {/* Header */}
        <div className="flex items-center justify-between pt-3 pb-2 shrink-0 gap-2">
          <div className="flex items-center gap-2 min-w-0">
            <button
              type="button"
              onClick={onOpenMenu}
              className="p-2 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer"
            >
              <Menu className="w-5 h-5" />
            </button>
            <div className="min-w-0">
              <h1 className="font-display font-semibold text-xl truncate">
                Qurilma fayllari va rasmlar
              </h1>
              <p className="text-xs text-[var(--text-secondary)] truncate">
                {connectedFolder
                  ? `Ulangan jild: ${connectedFolder} (${entries.length} ta)`
                  : `AI ko‘rishi, ochishi va tahrirlashi mumkin bo‘lgan fayllar (${entries.length} ta)`}
              </p>
            </div>
          </div>
        </div>

        {/* Connect / Import Controls */}
        <div className="flex flex-wrap gap-2 pb-3 shrink-0">
          <input
            ref={filesInputRef}
            type="file"
            multiple
            className="hidden"
            onChange={async (e) => {
              if (!e.target.files?.length) return;
              const added = await DeviceWorkspaceService.importFileList(e.target.files);
              flash(`${added.length} ta fayl/rasm ish maydoniga qo‘shildi.`);
              e.target.value = '';
            }}
          />
          <input
            ref={folderInputRef}
            type="file"
            multiple
            webkitdirectory=""
            className="hidden"
            onChange={async (e) => {
              if (!e.target.files?.length) return;
              const added = await DeviceWorkspaceService.importFileList(e.target.files);
              flash(`Jilddan ${added.length} ta fayl/rasm yuklandi.`);
              e.target.value = '';
            }}
          />

          <button
            type="button"
            onClick={handleConnectFolder}
            className="h-9 px-3.5 rounded-full uz-primary-cta text-xs font-semibold inline-flex items-center gap-1.5 cursor-pointer"
          >
            <FolderPlus className="w-3.5 h-3.5" />
            <span>{connectedFolder ? `Jild: ${connectedFolder}` : 'Jild ulash'}</span>
          </button>

          <button
            type="button"
            onClick={() => filesInputRef.current?.click()}
            className="h-9 px-3.5 rounded-full border border-[var(--outline)] bg-[var(--surface-low)] text-xs font-medium inline-flex items-center gap-1.5 hover:border-[var(--accent)] cursor-pointer"
          >
            <Upload className="w-3.5 h-3.5 text-[#38D3D8]" />
            <span>Fayl / Rasm tanlash</span>
          </button>

          {connectedFolder && (
            <button
              type="button"
              onClick={() => DeviceWorkspaceService.refreshFolder()}
              className="h-9 px-3 rounded-full border border-[var(--outline-variant)] text-xs inline-flex items-center gap-1 hover:bg-[var(--surface-mid)] cursor-pointer"
            >
              <RefreshCw className="w-3.5 h-3.5" />
              <span>Yangilash</span>
            </button>
          )}
        </div>

        {/* Search & Filter */}
        <div className="space-y-2 pb-3 shrink-0">
          <div className="relative">
            <Search className="w-4 h-4 text-[var(--text-secondary)] absolute left-3.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Fayl yoki rasm qidirish..."
              className="w-full h-10 pl-10 pr-4 rounded-2xl bg-[var(--surface)] border border-[var(--outline-variant)] text-sm focus:outline-none"
            />
          </div>
          <div className="flex gap-2">
            {(
              [
                ['all', 'Barchasi'],
                ['image', 'Rasmlar'],
                ['document', 'Fayllar'],
              ] as const
            ).map(([val, label]) => (
              <button
                key={val}
                type="button"
                onClick={() => setKind(val)}
                className={`px-3.5 py-1 rounded-full text-xs font-medium border cursor-pointer ${
                  kind === val
                    ? 'bg-[var(--primary)] text-[var(--on-primary)] border-[var(--primary)]'
                    : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                }`}
              >
                {label}
              </button>
            ))}
          </div>
        </div>

        {statusMsg && (
          <div className="mb-3 px-4 py-2 rounded-2xl bg-[#38D3D8]/10 border border-[#38D3D8]/35 text-xs text-[#38D3D8]">
            {statusMsg}
          </div>
        )}

        {/* List */}
        <div className="flex-1 overflow-y-auto pb-6">
          {entries.length === 0 ? (
            <div className="py-14 text-center space-y-2 rounded-3xl border border-dashed border-[var(--outline-variant)] p-6">
              <FolderOpen className="w-8 h-8 mx-auto text-[#8B7CFF]" />
              <p className="text-sm font-medium">Hali fayl yoki rasm qo‘shilmagan</p>
              <p className="text-xs text-[var(--text-secondary)] max-w-sm mx-auto">
                Yuqoridagi &ldquo;Jild ulash&rdquo; yoki &ldquo;Fayl / Rasm tanlash&rdquo; tugmasi orqali
                telefoningizdagi fayl va rasmlarni ulang — shunda AI ularni ko‘ra oladi, ochadi va tahrirlaydi.
              </p>
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
              {entries.map((entry) => (
                <div
                  key={entry.id}
                  className="rounded-2xl bg-[var(--surface)] border border-[var(--outline-variant)] hover:border-[var(--outline)] p-3 flex items-center gap-3"
                >
                  <button
                    type="button"
                    onClick={() => handleOpenEntry(entry)}
                    className="w-12 h-12 rounded-xl bg-[var(--surface-low)] border border-[var(--outline-variant)] overflow-hidden flex items-center justify-center shrink-0 cursor-pointer"
                  >
                    {entry.isImage && previewMap[entry.id] ? (
                      <img
                        src={previewMap[entry.id]}
                        alt={entry.name}
                        className="w-full h-full object-cover"
                      />
                    ) : entry.isImage ? (
                      <ImageIcon className="w-5 h-5 text-[#38D3D8]" />
                    ) : (
                      <FileText className="w-5 h-5 text-[#E09153]" />
                    )}
                  </button>

                  <button
                    type="button"
                    onClick={() => handleOpenEntry(entry)}
                    className="flex-1 min-w-0 text-left cursor-pointer"
                  >
                    <div className="text-sm font-medium truncate">{entry.name}</div>
                    <div className="text-[11px] text-[var(--text-secondary)] font-mono-code truncate">
                      {Math.max(1, Math.round(entry.sizeBytes / 1024))} KB • {entry.source.toUpperCase()}
                    </div>
                  </button>

                  <div className="flex items-center gap-1 shrink-0">
                    <button
                      type="button"
                      onClick={() => handleOpenEntry(entry)}
                      className="p-2 rounded-lg hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] cursor-pointer"
                      title="Ochish / Tahrirlash"
                    >
                      <Edit3 className="w-3.5 h-3.5" />
                    </button>
                    <button
                      type="button"
                      onClick={() => handleDownload(entry)}
                      className="p-2 rounded-lg hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] cursor-pointer"
                      title="Yuklab olish"
                    >
                      <Download className="w-3.5 h-3.5" />
                    </button>
                    {entry.source !== 'folder' && (
                      <button
                        type="button"
                        onClick={() => DeviceWorkspaceService.deleteEntry(entry.id)}
                        className="p-2 rounded-lg hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] hover:text-[#FF5A67] cursor-pointer"
                        title="O'chirish"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      {/* Preview / Edit Modal */}
      {activeEntry && (
        <div
          className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4"
          onClick={() => setActiveEntry(null)}
        >
          <div
            className="w-full max-w-2xl rounded-3xl bg-[var(--surface)] border border-[var(--outline)] p-5 space-y-4 max-h-[90vh] flex flex-col"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between gap-2">
              <div className="min-w-0">
                <h3 className="font-display font-semibold text-base truncate">{activeEntry.name}</h3>
                <p className="text-[11px] font-mono-code text-[var(--text-secondary)] truncate">
                  {activeEntry.path}
                </p>
              </div>
              <button
                type="button"
                onClick={() => setActiveEntry(null)}
                className="p-1.5 rounded-lg hover:bg-[var(--surface-mid)] cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="flex-1 overflow-y-auto space-y-3">
              {activeEntry.isImage ? (
                <>
                  {activeImageUrl && (
                    <img
                      src={activeImageUrl}
                      alt={activeEntry.name}
                      className="max-h-72 mx-auto rounded-2xl border border-[var(--outline-variant)]"
                    />
                  )}
                  <div className="flex flex-wrap gap-2 justify-center">
                    <button
                      type="button"
                      disabled={isSaving}
                      onClick={() => handleQuickImageEdit('rotate', '90')}
                      className="h-8 px-3 rounded-full border border-[var(--outline)] text-xs inline-flex items-center gap-1 cursor-pointer"
                    >
                      <RotateCw className="w-3.5 h-3.5" />
                      <span>90° aylantirish</span>
                    </button>
                    <button
                      type="button"
                      disabled={isSaving}
                      onClick={() => handleQuickImageEdit('grayscale')}
                      className="h-8 px-3 rounded-full border border-[var(--outline)] text-xs cursor-pointer"
                    >
                      Kulrang
                    </button>
                    <button
                      type="button"
                      disabled={isSaving}
                      onClick={() => handleQuickImageEdit('sepia')}
                      className="h-8 px-3 rounded-full border border-[var(--outline)] text-xs cursor-pointer"
                    >
                      Sepia
                    </button>
                    <button
                      type="button"
                      disabled={isSaving}
                      onClick={() => handleQuickImageEdit('crop_square')}
                      className="h-8 px-3 rounded-full border border-[var(--outline)] text-xs cursor-pointer"
                    >
                      Kvadrat kesish
                    </button>
                  </div>
                </>
              ) : (
                <textarea
                  value={activeText}
                  onChange={(e) => setActiveText(e.target.value)}
                  rows={12}
                  className="w-full rounded-2xl bg-[var(--surface-low)] border border-[var(--outline)] p-3 font-mono-code text-xs focus:outline-none"
                />
              )}
            </div>

            <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
              <button
                type="button"
                onClick={() => {
                  const prompt = activeEntry.isImage
                    ? `"${activeEntry.path}" rasmini ko‘r, tahlil qil va kerak bo‘lsa tahrirla.`
                    : `"${activeEntry.path}" faylini o‘qi, tahlil qil va nima vazifa bajarishim mumkinligini ko‘rsat.`;
                  setActiveEntry(null);
                  navigate('chat', { query: prompt, mode: 'QUICK' });
                }}
                className="h-9 px-4 rounded-full border border-[#38D3D8]/50 bg-[#38D3D8]/10 text-[#38D3D8] text-xs font-semibold inline-flex items-center gap-1.5 cursor-pointer"
              >
                <Sparkles className="w-3.5 h-3.5" />
                <span>AI bilan ko‘rish / tahrirlash</span>
              </button>

              <div className="flex gap-2">
                {!activeEntry.isImage && (
                  <button
                    type="button"
                    disabled={isSaving}
                    onClick={handleSaveText}
                    className="h-9 px-4 rounded-full uz-primary-cta text-xs font-semibold cursor-pointer"
                  >
                    {isSaving ? 'Saqlanmoqda...' : 'Saqlash'}
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => handleDownload(activeEntry)}
                  className="h-9 px-4 rounded-full border border-[var(--outline)] text-xs font-medium inline-flex items-center gap-1 cursor-pointer"
                >
                  <Download className="w-3.5 h-3.5" />
                  <span>Yuklab olish</span>
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
