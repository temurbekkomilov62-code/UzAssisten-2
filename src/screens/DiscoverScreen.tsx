import React, { useState } from 'react';
import {
  Briefcase,
  Code2,
  FileSpreadsheet,
  Globe,
  GraduationCap,
  Image as ImageIcon,
  Languages,
  Microscope,
  Sparkles,
  TrendingUp,
} from 'lucide-react';
import { SearchFocus, SearchMode } from '../types/models';
import { useApp } from '../services/AppContext';
import { ObsidianCard } from '../components/UzBrandComponents';

interface DiscoverTemplate {
  id: string;
  category: string;
  title: string;
  desc: string;
  prompt: string;
  mode: SearchMode;
  focus: SearchFocus;
  icon: React.ReactNode;
}

const TEMPLATES: DiscoverTemplate[] = [
  {
    id: 'tpl_research',
    category: 'Research',
    title: 'Chuqur Texnologiya Tadqiqoti',
    desc: 'Manbalar va faktlar bilan tizimli tahliliy hisobot tayyorlash.',
    prompt: 'Sun’iy intellekt agentlarining 2026 yildagi asosiy arxitekturalarini chuqur tahlil qilib ber',
    mode: 'DEEP',
    focus: 'ACADEMIC',
    icon: <Microscope className="w-5 h-5 text-[#38D3D8]" />,
  },
  {
    id: 'tpl_code',
    category: 'Code',
    title: 'Full-Stack Arxitektura Rejasi',
    desc: 'SQL/NoSQL sxema, API endpointlar va TypeScript tiplarini loyihalash.',
    prompt: 'SaaS platforma uchun TypeScript API arxitekturasi va ma’lumotlar bazasi sxemasini tuzib ber',
    mode: 'PRO',
    focus: 'ALL',
    icon: <Code2 className="w-5 h-5 text-[#8B7CFF]" />,
  },
  {
    id: 'tpl_image',
    category: 'Creative',
    title: 'AI Rasm Studiyasi',
    desc: 'Yuqori aniqlikdagi illyustratsiya, brend vizual yoki UI konsept yaratish.',
    prompt: 'Zamonaviy minimalist fintech brend uchun 3D shisha va neon uslubidagi hero rasm yaratib ber',
    mode: 'PRO',
    focus: 'ALL',
    icon: <ImageIcon className="w-5 h-5 text-[#E09153]" />,
  },
  {
    id: 'tpl_file',
    category: 'Writing',
    title: 'Yuklab olinadigan Hisobot (.md / .csv)',
    desc: 'Tayyor tuzilgan jadval yoki hujjatni yuklab olish fayli ko‘rinishida yaratish.',
    prompt: '1 oylik marketing KPI va kontent rejasini CSV jadval fayli qilib yaratib ber',
    mode: 'PRO',
    focus: 'ALL',
    icon: <FileSpreadsheet className="w-5 h-5 text-[#2DD4BF]" />,
  },
  {
    id: 'tpl_finance',
    category: 'Finance',
    title: 'Startap Biznes va Moliya Modeli',
    desc: 'Bozor hajmi, monetizatsiya, unit-ekonomika va xavflarni baholash.',
    prompt: 'O‘zbekistonda B2B SaaS startapi uchun unit-ekonomika va monetizatsiya modelini tuzib ber',
    mode: 'DEEP',
    focus: 'FINANCE',
    icon: <TrendingUp className="w-5 h-5 text-[#E09153]" />,
  },
  {
    id: 'tpl_translate',
    category: 'Writing',
    title: 'Professional Tarjimon (UZ · RU · EN)',
    desc: 'Rasmiy, texnik yoki badiiy matnlarni kontekstni saqlab tarjima qilish.',
    prompt: 'Quyidagi matnni o‘zbek, rus va ingliz tillariga professional biznes uslubida tarjima qil: ',
    mode: 'QUICK',
    focus: 'ALL',
    icon: <Languages className="w-5 h-5 text-[#8B7CFF]" />,
  },
  {
    id: 'tpl_study',
    category: 'Study',
    title: 'Interaktiv Repetitor',
    desc: 'Murakkab mavzuni sodda analogiyalar va 5 ta amaliy test bilan o‘rganish.',
    prompt: 'Kvant hisoblash asoslarini sodda tilda tushuntir va oxirida 5 ta test savoli ber',
    mode: 'PRO',
    focus: 'ACADEMIC',
    icon: <GraduationCap className="w-5 h-5 text-[#38D3D8]" />,
  },
  {
    id: 'tpl_news',
    category: 'Agent',
    title: 'Global Yangiliklar Dayjesti',
    desc: 'So‘nggi texnologiya va iqtisodiy yangiliklarni qisqa sharhlash.',
    prompt: 'Bugungi eng muhim global texnologiya va AI yangiliklarini qisqa sharhlab ber',
    mode: 'PRO',
    focus: 'NEWS',
    icon: <Globe className="w-5 h-5 text-[#2DD4BF]" />,
  },
];

const CATEGORIES = ['All', 'Agent', 'Research', 'Code', 'Creative', 'Writing', 'Finance', 'Study'];

export const DiscoverScreen: React.FC = () => {
  const { strings, sendPrompt } = useApp();
  const [category, setCategory] = useState('All');

  const visible = category === 'All' ? TEMPLATES : TEMPLATES.filter((t) => t.category === category);

  return (
    <div className="max-w-5xl mx-auto px-4 py-6 space-y-6">
      <div>
        <h1 className="font-display text-2xl font-bold">{strings.discoverTitle}</h1>
      </div>

      {/* Spotlight Banner */}
      <div className="relative overflow-hidden rounded-3xl border border-[#8B7CFF]/35 bg-[#121722] p-6">
        <img
          src="/assets/img_hero_aurora.jpg"
          alt="Studio Aurora"
          referrerPolicy="no-referrer"
          className="absolute inset-0 w-full h-full object-cover opacity-30 pointer-events-none"
        />
        <div className="relative z-10 max-w-2xl space-y-2">
          <div className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-[#8B7CFF]/20 border border-[#8B7CFF]/45 text-xs font-mono-code text-[#F1F5FF]">
            <Sparkles className="w-3.5 h-3.5 text-[#38D3D8]" />
            <span>STUDIO WORKFLOWS</span>
          </div>
          <h2 className="font-display text-xl md:text-2xl font-bold text-[#F1F5FF]">
            {strings.discoverSpotlight}
          </h2>
          <p className="text-sm text-[#CBD5E1]">{strings.discoverSpotlightDesc}</p>
        </div>
      </div>

      {/* Category Filter Tabs */}
      <div className="flex items-center gap-2 overflow-x-auto pb-1 no-scrollbar">
        {CATEGORIES.map((cat) => (
          <button
            key={cat}
            type="button"
            onClick={() => setCategory(cat)}
            className={`shrink-0 px-3.5 py-1.5 rounded-xl text-xs font-semibold border transition-colors cursor-pointer ${
              category === cat
                ? 'bg-[#8B7CFF] border-[#8B7CFF] text-white'
                : 'bg-[var(--bg-surface-low)] border-[var(--outline-variant)] text-[var(--text-secondary)] hover:text-[var(--text-primary)]'
            }`}
          >
            {cat}
          </button>
        ))}
      </div>

      {/* Template Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        {visible.map((tpl) => (
          <ObsidianCard
            key={tpl.id}
            onClick={() =>
              sendPrompt(tpl.prompt, [], {
                mode: tpl.mode,
                focus: tpl.focus,
                conversationId: null,
              })
            }
            className="p-4 flex items-start gap-3.5"
          >
            <div className="p-2.5 rounded-xl bg-[var(--bg-surface-mid)] border border-[var(--outline-variant)] shrink-0">
              {tpl.icon}
            </div>
            <div className="min-w-0 flex-1 space-y-1">
              <div className="flex items-center justify-between gap-2">
                <h3 className="font-display font-semibold text-sm text-[var(--text-primary)] truncate">
                  {tpl.title}
                </h3>
                <span className="font-mono-code text-[10px] px-2 py-0.5 rounded bg-[var(--bg-surface-mid)] text-[var(--text-secondary)]">
                  {tpl.mode}
                </span>
              </div>
              <p className="text-xs text-[var(--text-secondary)] line-clamp-2">{tpl.desc}</p>
            </div>
          </ObsidianCard>
        ))}
      </div>
    </div>
  );
};
