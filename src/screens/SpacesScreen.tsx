import React, { useState } from 'react';
import {
  Briefcase,
  Code2,
  FlaskConical,
  GraduationCap,
  Languages,
  Layers,
  Menu,
  Plus,
  Trash2,
  X,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { StorageService } from '../services/storage';
import type { Focus } from '../types/models';

const SPACE_ICONS: Array<{ key: string; icon: React.ReactNode }> = [
  { key: 'code', icon: <Code2 className="w-5 h-5 text-[#38D3D8]" /> },
  { key: 'translate', icon: <Languages className="w-5 h-5 text-[#8B7CFF]" /> },
  { key: 'science', icon: <FlaskConical className="w-5 h-5 text-[#2DD4BF]" /> },
  { key: 'business', icon: <Briefcase className="w-5 h-5 text-[#E09153]" /> },
  { key: 'school', icon: <GraduationCap className="w-5 h-5 text-[#38D3D8]" /> },
  { key: 'layers', icon: <Layers className="w-5 h-5 text-[#8B7CFF]" /> },
];

export const SpacesScreen: React.FC<{ onOpenMenu: () => void }> = ({ onOpenMenu }) => {
  const { t, navigate, spaces } = useApp();
  const [showCreate, setShowCreate] = useState(false);
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [instructions, setInstructions] = useState('');
  const [iconName, setIconName] = useState('layers');
  const [defaultFocus, setDefaultFocus] = useState<Focus>('ALL');

  const handleCreate = () => {
    if (!name.trim()) return;
    StorageService.saveSpace({
      name: name.trim(),
      description: description.trim(),
      systemInstructions: instructions.trim(),
      iconName,
      defaultFocus,
    });
    setName('');
    setDescription('');
    setInstructions('');
    setShowCreate(false);
  };

  return (
    <div className="flex flex-col h-full w-full bg-[var(--bg)]">
      <div className="max-w-2xl w-full mx-auto flex flex-col h-full px-4">
        <div className="flex items-center justify-between pt-3 pb-2 shrink-0">
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={onOpenMenu}
              className="p-2 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer"
            >
              <Menu className="w-5 h-5" />
            </button>
            <h1 className="font-display font-semibold text-2xl">{t('nav_spaces')}</h1>
          </div>
          <button
            type="button"
            onClick={() => setShowCreate(true)}
            className="h-9 px-3.5 rounded-full uz-primary-cta text-xs font-semibold inline-flex items-center gap-1.5 cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            <span>{t('new_space')}</span>
          </button>
        </div>

        <p className="text-sm text-[var(--text-secondary)] px-1 pb-3 shrink-0">
          {t('spaces_subtitle')}
        </p>

        <div className="flex-1 overflow-y-auto space-y-2.5 pb-6">
          {spaces.map((sp) => {
            const iconObj = SPACE_ICONS.find((i) => i.key === sp.iconName) || SPACE_ICONS[5];
            return (
              <div
                key={sp.id}
                className="rounded-2xl bg-[var(--surface)] border border-[var(--outline-variant)] hover:border-[var(--accent)] p-4 flex items-center gap-3.5 transition"
              >
                <button
                  type="button"
                  onClick={() => navigate('chat', { spaceId: sp.id, focus: sp.defaultFocus })}
                  className="flex-1 min-w-0 flex items-start gap-3.5 text-left cursor-pointer"
                >
                  <div className="w-11 h-11 rounded-2xl bg-[var(--surface-low)] border border-[var(--outline-variant)] flex items-center justify-center shrink-0">
                    {iconObj.icon}
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2">
                      <span className="font-display font-semibold text-base truncate">{sp.name}</span>
                      <span className="font-mono-code text-[10px] px-2 py-0.5 rounded-full bg-[var(--surface-mid)] text-[var(--text-secondary)]">
                        {sp.defaultFocus}
                      </span>
                    </div>
                    <p className="text-xs text-[var(--text-secondary)] mt-0.5 line-clamp-2">
                      {sp.description}
                    </p>
                  </div>
                </button>
                {!sp.isBuiltIn && (
                  <button
                    type="button"
                    onClick={() => StorageService.deleteSpace(sp.id)}
                    className="p-2 rounded-xl hover:bg-[var(--surface-mid)] text-[var(--text-secondary)] hover:text-[#FF5A67] cursor-pointer"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                )}
              </div>
            );
          })}
        </div>
      </div>

      {showCreate && (
        <div
          className="fixed inset-0 z-50 bg-black/60 flex items-center justify-center p-4"
          onClick={() => setShowCreate(false)}
        >
          <div
            className="w-full max-w-md rounded-3xl bg-[var(--surface)] border border-[var(--outline)] p-5 space-y-3"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between">
              <h3 className="font-display font-semibold text-base">{t('new_space')}</h3>
              <button
                type="button"
                onClick={() => setShowCreate(false)}
                className="p-1 rounded-lg hover:bg-[var(--surface-mid)] cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <input
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder={t('space_name')}
              className="w-full h-11 px-3.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] text-sm focus:outline-none"
            />
            <input
              type="text"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder={t('space_description')}
              className="w-full h-11 px-3.5 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] text-sm focus:outline-none"
            />
            <textarea
              value={instructions}
              onChange={(e) => setInstructions(e.target.value)}
              rows={3}
              placeholder={t('space_instructions')}
              className="w-full p-3 rounded-xl bg-[var(--surface-low)] border border-[var(--outline)] text-sm focus:outline-none"
            />

            <div className="flex items-center gap-2">
              {SPACE_ICONS.map((ic) => (
                <button
                  key={ic.key}
                  type="button"
                  onClick={() => setIconName(ic.key)}
                  className={`w-9 h-9 rounded-xl border flex items-center justify-center cursor-pointer ${
                    iconName === ic.key
                      ? 'border-[var(--accent)] bg-[var(--surface-mid)]'
                      : 'border-[var(--outline-variant)]'
                  }`}
                >
                  {ic.icon}
                </button>
              ))}
            </div>

            <div className="flex flex-wrap gap-1.5">
              {(['ALL', 'ACADEMIC', 'NEWS', 'VIDEO', 'SOCIAL', 'FINANCE'] as Focus[]).map((f) => (
                <button
                  key={f}
                  type="button"
                  onClick={() => setDefaultFocus(f)}
                  className={`px-2.5 py-1 rounded-full text-xs border cursor-pointer ${
                    defaultFocus === f
                      ? 'bg-[var(--primary)] text-[var(--on-primary)] border-[var(--primary)]'
                      : 'bg-[var(--surface-low)] border-[var(--outline-variant)]'
                  }`}
                >
                  {f}
                </button>
              ))}
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setShowCreate(false)}
                className="px-4 py-2 rounded-full text-sm cursor-pointer"
              >
                {t('cancel')}
              </button>
              <button
                type="button"
                disabled={!name.trim()}
                onClick={handleCreate}
                className="px-5 py-2 rounded-full uz-primary-cta text-sm font-semibold cursor-pointer"
              >
                {t('save')}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
