import React, { useState } from 'react';
import {
  Briefcase,
  Code2,
  GraduationCap,
  Languages,
  Microscope,
  Plus,
  Sparkles,
  Trash2,
  X,
} from 'lucide-react';
import { SearchFocus } from '../types/models';
import { useApp } from '../services/AppContext';
import { GradientPrimaryButton, ObsidianCard } from '../components/UzBrandComponents';

function renderSpaceIcon(iconName: string) {
  switch (iconName) {
    case 'code':
      return <Code2 className="w-5 h-5 text-[#8B7CFF]" />;
    case 'languages':
      return <Languages className="w-5 h-5 text-[#38D3D8]" />;
    case 'microscope':
      return <Microscope className="w-5 h-5 text-[#2DD4BF]" />;
    case 'briefcase':
      return <Briefcase className="w-5 h-5 text-[#E09153]" />;
    case 'graduation':
      return <GraduationCap className="w-5 h-5 text-[#8B7CFF]" />;
    default:
      return <Sparkles className="w-5 h-5 text-[#38D3D8]" />;
  }
}

export const SpacesScreen: React.FC = () => {
  const { state, strings, startNewChat, createSpace, deleteSpace } = useApp();
  const [showCreate, setShowCreate] = useState(false);
  const [name, setName] = useState('');
  const [desc, setDesc] = useState('');
  const [instructions, setInstructions] = useState('');
  const [focus, setFocus] = useState<SearchFocus>('ALL');
  const [iconName, setIconName] = useState('sparkles');

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    createSpace({
      name: name.trim(),
      description: desc.trim() || 'Maxsus AI makon',
      instructions: instructions.trim(),
      defaultFocus: focus,
      iconName,
    });
    setName('');
    setDesc('');
    setInstructions('');
    setShowCreate(false);
  };

  return (
    <div className="max-w-5xl mx-auto px-4 py-6 space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h1 className="font-display text-2xl font-bold">{strings.spacesTitle}</h1>
          <p className="text-sm text-[var(--text-secondary)]">{strings.spacesSubtitle}</p>
        </div>
        <GradientPrimaryButton onClick={() => setShowCreate(true)}>
          <Plus className="w-4 h-4" />
          <span>{strings.createSpace}</span>
        </GradientPrimaryButton>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        {state.spaces.map((sp) => (
          <ObsidianCard
            key={sp.id}
            onClick={() => startNewChat(sp.id)}
            className="p-4 flex items-start justify-between gap-3"
          >
            <div className="flex items-start gap-3.5 min-w-0">
              <div className="p-2.5 rounded-xl bg-[var(--bg-surface-mid)] border border-[var(--outline-variant)] shrink-0">
                {renderSpaceIcon(sp.iconName)}
              </div>
              <div className="min-w-0 space-y-1">
                <div className="flex items-center gap-2">
                  <h3 className="font-display font-semibold text-sm text-[var(--text-primary)] truncate">
                    {sp.name}
                  </h3>
                  {sp.isBuiltin && (
                    <span className="font-mono-code text-[10px] px-1.5 py-0.5 rounded bg-[#8B7CFF]/15 text-[#8B7CFF]">
                      BUILT-IN
                    </span>
                  )}
                </div>
                <p className="text-xs text-[var(--text-secondary)] line-clamp-2">{sp.description}</p>
              </div>
            </div>

            {!sp.isBuiltin && (
              <button
                type="button"
                onClick={(e) => {
                  e.stopPropagation();
                  deleteSpace(sp.id);
                }}
                className="p-1.5 rounded-lg hover:bg-[var(--bg-surface-high)] text-[var(--text-secondary)] hover:text-[#FF5A67] cursor-pointer"
              >
                <Trash2 className="w-4 h-4" />
              </button>
            )}
          </ObsidianCard>
        ))}
      </div>

      {showCreate && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 backdrop-blur-sm p-4">
          <form
            onSubmit={handleCreate}
            className="w-full max-w-md rounded-2xl bg-[var(--bg-surface)] border border-[var(--outline)] p-5 space-y-4"
          >
            <div className="flex items-center justify-between">
              <h2 className="font-display text-lg font-bold">{strings.createSpace}</h2>
              <button
                type="button"
                onClick={() => setShowCreate(false)}
                className="p-1.5 rounded-lg hover:bg-[var(--bg-surface-mid)] cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="space-y-3">
              <div>
                <label className="block text-xs font-medium text-[var(--text-secondary)] mb-1">
                  {strings.spaceName}
                </label>
                <input
                  required
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  className="w-full rounded-xl bg-[var(--bg-surface-low)] border border-[var(--outline)] px-3 py-2 text-sm focus:outline-none focus:border-[#8B7CFF]"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-[var(--text-secondary)] mb-1">
                  {strings.spaceDesc}
                </label>
                <input
                  value={desc}
                  onChange={(e) => setDesc(e.target.value)}
                  className="w-full rounded-xl bg-[var(--bg-surface-low)] border border-[var(--outline)] px-3 py-2 text-sm focus:outline-none focus:border-[#8B7CFF]"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-[var(--text-secondary)] mb-1">
                  {strings.spaceInstructions}
                </label>
                <textarea
                  rows={4}
                  value={instructions}
                  onChange={(e) => setInstructions(e.target.value)}
                  placeholder="Masalan: Har doim o'zbek tilida aniq kod misollari bilan javob ber."
                  className="w-full rounded-xl bg-[var(--bg-surface-low)] border border-[var(--outline)] px-3 py-2 text-sm focus:outline-none focus:border-[#8B7CFF]"
                />
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-[var(--text-secondary)] mb-1">
                    Focus
                  </label>
                  <select
                    value={focus}
                    onChange={(e) => setFocus(e.target.value as SearchFocus)}
                    className="w-full rounded-xl bg-[var(--bg-surface-low)] border border-[var(--outline)] px-3 py-2 text-sm"
                  >
                    <option value="ALL">ALL</option>
                    <option value="ACADEMIC">ACADEMIC</option>
                    <option value="NEWS">NEWS</option>
                    <option value="FINANCE">FINANCE</option>
                    <option value="SOCIAL">SOCIAL</option>
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-medium text-[var(--text-secondary)] mb-1">
                    Icon
                  </label>
                  <select
                    value={iconName}
                    onChange={(e) => setIconName(e.target.value)}
                    className="w-full rounded-xl bg-[var(--bg-surface-low)] border border-[var(--outline)] px-3 py-2 text-sm"
                  >
                    <option value="sparkles">Sparkles</option>
                    <option value="code">Code</option>
                    <option value="languages">Languages</option>
                    <option value="microscope">Research</option>
                    <option value="briefcase">Business</option>
                    <option value="graduation">Tutor</option>
                  </select>
                </div>
              </div>
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setShowCreate(false)}
                className="px-4 py-2 rounded-xl text-sm text-[var(--text-secondary)] cursor-pointer"
              >
                {strings.cancel}
              </button>
              <GradientPrimaryButton type="submit">{strings.create}</GradientPrimaryButton>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
