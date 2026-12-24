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
import {
  DISCOVER_CATEGORIES,
  DISCOVER_TEMPLATES,
  type DiscoverCategory,
} from '../domain/discoverTemplates';

const TEMPLATE_ICONS: Record<string, React.ReactNode> = {
  file_creator: <FilePlus2 className="w-5 h-5" />,
  image_gen: <Sparkles className="w-5 h-5" />,
  reminder_planner: <BellRing className="w-5 h-5" />,
  code_arch: <Code2 className="w-5 h-5" />,
  deep_research: <Globe className="w-5 h-5" />,
  web_reader: <Subtitles className="w-5 h-5" />,
  phone_agent: <AlarmClock className="w-5 h-5" />,
  translator: <Languages className="w-5 h-5" />,
  finance: <BarChart3 className="w-5 h-5" />,
  study: <GraduationCap className="w-5 h-5" />,
};

export const DiscoverScreen: React.FC<{ onOpenMenu: () => void }> = ({ onOpenMenu }) => {
  const { t, navigate } = useApp();
  const [selectedCat, setSelectedCat] = useState<DiscoverCategory>('ALL');

  const filtered =
    selectedCat === 'ALL'
      ? DISCOVER_TEMPLATES
      : DISCOVER_TEMPLATES.filter((item) => item.category === selectedCat);
  const spotlight = DISCOVER_TEMPLATES[0];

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
          {DISCOVER_CATEGORIES.map((cat) => {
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
                DISCOVER_CATEGORIES.find((c) => c.id === item.category)?.labelKey || 'cat_all',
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
                      {TEMPLATE_ICONS[item.id] ?? <Sparkles className="w-5 h-5" />}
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
