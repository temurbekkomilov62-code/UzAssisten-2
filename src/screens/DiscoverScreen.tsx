import React, { useState } from 'react';
import {
  AlarmClock,
  ArrowRight,
  BarChart3,
  BellRing,
  Code2,
  FilePlus2,
  Globe,
  GraduationCap,
  Languages,
  Menu,
  Sparkles,
  Subtitles,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import type { Focus, SearchMode } from '../types/models';

type DiscoverCategory =
  | 'ALL'
  | 'AGENT'
  | 'CREATIVE'
  | 'CODE'
  | 'RESEARCH'
  | 'TEXT'
  | 'FINANCE'
  | 'EDU';

interface DiscoverTemplate {
  id: string;
  category: DiscoverCategory;
  titleKey: string;
  descKey: string;
  promptKey: string;
  mode: SearchMode;
  focus: Focus;
  icon: React.ReactNode;
}

const CATEGORIES: Array<{ id: DiscoverCategory; labelKey: string }> = [
  { id: 'ALL', labelKey: 'cat_all' },
  { id: 'AGENT', labelKey: 'cat_agent' },
  { id: 'CREATIVE', labelKey: 'cat_creative' },
  { id: 'CODE', labelKey: 'cat_code' },
  { id: 'RESEARCH', labelKey: 'cat_research' },
  { id: 'TEXT', labelKey: 'cat_text' },
  { id: 'FINANCE', labelKey: 'cat_finance' },
  { id: 'EDU', labelKey: 'cat_edu' },
];

const TEMPLATES: DiscoverTemplate[] = [
  {
    id: 'file_creator',
    category: 'AGENT',
    titleKey: 'tpl_file_title',
    descKey: 'tpl_file_desc',
    promptKey: 'tpl_file_prompt',
    mode: 'QUICK',
    focus: 'ALL',
    icon: <FilePlus2 className="w-5 h-5" />,
  },
  {
    id: 'image_gen',
    category: 'CREATIVE',
    titleKey: 'tpl_img_title',
    descKey: 'tpl_img_desc',
    promptKey: 'tpl_img_prompt',
    mode: 'QUICK',
    focus: 'ALL',
    icon: <Sparkles className="w-5 h-5" />,
  },
  {
    id: 'reminder_planner',
    category: 'AGENT',
    titleKey: 'tpl_rem_title',
    descKey: 'tpl_rem_desc',
    promptKey: 'tpl_rem_prompt',
    mode: 'QUICK',
    focus: 'ALL',
    icon: <BellRing className="w-5 h-5" />,
  },
  {
    id: 'code_arch',
    category: 'CODE',
    titleKey: 'tpl_code_title',
    descKey: 'tpl_code_desc',
    promptKey: 'tpl_code_prompt',
    mode: 'PRO',
    focus: 'ALL',
    icon: <Code2 className="w-5 h-5" />,
  },
  {
    id: 'deep_research',
    category: 'RESEARCH',
    titleKey: 'tpl_deep_title',
    descKey: 'tpl_deep_desc',
    promptKey: 'tpl_deep_prompt',
    mode: 'DEEP',
    focus: 'ACADEMIC',
    icon: <Globe className="w-5 h-5" />,
  },
  {
    id: 'web_reader',
    category: 'RESEARCH',
    titleKey: 'tpl_url_title',
    descKey: 'tpl_url_desc',
    promptKey: 'tpl_url_prompt',
    mode: 'QUICK',
    focus: 'ALL',
    icon: <Subtitles className="w-5 h-5" />,
  },
  {
    id: 'phone_agent',
    category: 'AGENT',
    titleKey: 'tpl_phone_title',
    descKey: 'tpl_phone_desc',
    promptKey: 'tpl_phone_prompt',
    mode: 'QUICK',
    focus: 'ALL',
    icon: <AlarmClock className="w-5 h-5" />,
  },
  {
    id: 'translator',
    category: 'TEXT',
    titleKey: 'tpl_trans_title',
    descKey: 'tpl_trans_desc',
    promptKey: 'tpl_trans_prompt',
    mode: 'QUICK',
    focus: 'ALL',
    icon: <Languages className="w-5 h-5" />,
  },
  {
    id: 'finance',
    category: 'FINANCE',
    titleKey: 'tpl_fin_title',
    descKey: 'tpl_fin_desc',
    promptKey: 'tpl_fin_prompt',
    mode: 'PRO',
    focus: 'FINANCE',
    icon: <BarChart3 className="w-5 h-5" />,
  },
  {
    id: 'study',
    category: 'EDU',
    titleKey: 'tpl_study_title',
    descKey: 'tpl_study_desc',
    promptKey: 'tpl_study_prompt',
    mode: 'PRO',
    focus: 'ACADEMIC',
    icon: <GraduationCap className="w-5 h-5" />,
  },
];

export const DiscoverScreen: React.FC<{ onOpenMenu: () => void }> = ({ onOpenMenu }) => {
  const { t, navigate } = useApp();
  const [selectedCat, setSelectedCat] = useState<DiscoverCategory>('ALL');

  const filtered =
    selectedCat === 'ALL' ? TEMPLATES : TEMPLATES.filter((item) => item.category === selectedCat);
  const spotlight = TEMPLATES[0];

  return (
    <div className="flex flex-col h-full w-full bg-[var(--bg)]">
      <div className="max-w-3xl w-full mx-auto flex flex-col h-full">
        {/* Header */}
        <div className="px-4 pt-3 pb-2 shrink-0">
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={onOpenMenu}
              className="p-2 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer"
            >
              <Menu className="w-5 h-5" />
            </button>
            <h1 className="font-display font-semibold text-2xl">{t('nav_discover')}</h1>
          </div>
          <p className="text-sm text-[var(--text-secondary)] pl-11">{t('discover_subtitle')}</p>
        </div>

        {/* Category Pills */}
        <div className="flex items-center gap-2 overflow-x-auto px-5 py-2 shrink-0">
          {CATEGORIES.map((cat) => {
            const active = selectedCat === cat.id;
            return (
              <button
                key={cat.id}
                type="button"
                onClick={() => setSelectedCat(cat.id)}
                className={`h-9 px-4 rounded-full text-xs font-medium border shrink-0 transition cursor-pointer ${
                  active
                    ? 'bg-[var(--primary)] text-[var(--on-primary)] border-[var(--primary)] font-semibold'
                    : 'bg-[var(--surface)] text-[var(--text-secondary)] border-[var(--outline-variant)] hover:border-[var(--outline)]'
                }`}
              >
                {t(cat.labelKey)}
              </button>
            );
          })}
        </div>

        {/* Grid */}
        <div className="flex-1 overflow-y-auto px-5 pt-2 pb-8 space-y-3">
          {/* Spotlight Card */}
          <button
            type="button"
            onClick={() =>
              navigate('chat', {
                query: t(spotlight.promptKey),
                mode: spotlight.mode,
                focus: spotlight.focus,
              })
            }
            className="w-full rounded-3xl bg-[var(--surface-low)] border border-[var(--outline-variant)] hover:border-[var(--accent)] p-5 text-left space-y-2.5 transition cursor-pointer"
          >
            <div className="flex items-center gap-2 font-mono-code text-[11px] uppercase text-[var(--text-secondary)]">
              <Sparkles className="w-4 h-4 text-[#38D3D8]" />
              <span>{t('hero_badge')}</span>
            </div>
            <h2 className="font-display font-semibold text-xl text-[var(--text-primary)]">
              {t('discover_spotlight_title')}
            </h2>
            <p className="text-sm text-[var(--text-secondary)] line-clamp-2">
              {t('discover_spotlight_desc')}
            </p>
            <div className="inline-flex items-center gap-1.5 text-xs font-semibold text-[var(--text-primary)]">
              <span>{t('discover_try_prompt')}</span>
              <ArrowRight className="w-3.5 h-3.5" />
            </div>
          </button>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            {filtered.map((item) => {
              const catLabel = t(
                CATEGORIES.find((c) => c.id === item.category)?.labelKey || 'cat_all',
              );
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() =>
                    navigate('chat', {
                      query: t(item.promptKey),
                      mode: item.mode,
                      focus: item.focus,
                    })
                  }
                  className="rounded-2xl bg-[var(--surface)] border border-[var(--outline-variant)] hover:border-[var(--accent)] p-4 text-left flex flex-col gap-2.5 min-h-[155px] transition cursor-pointer"
                >
                  <div className="flex items-center justify-between w-full">
                    <div className="w-9 h-9 rounded-xl bg-[var(--surface-low)] flex items-center justify-center text-[var(--text-primary)]">
                      {item.icon}
                    </div>
                    <span className="font-mono-code text-[10px] uppercase text-[var(--text-secondary)]">
                      {catLabel}
                    </span>
                  </div>
                  <div className="font-display font-semibold text-base text-[var(--text-primary)]">
                    {t(item.titleKey)}
                  </div>
                  <p className="text-xs text-[var(--text-secondary)] line-clamp-3">
                    {t(item.descKey)}
                  </p>
                </button>
              );
            })}
          </div>
        </div>
      </div>
    </div>
  );
};
