import React, { useState } from 'react';
import { ExternalLink, Search, Smartphone } from 'lucide-react';
import { useApp } from '../services/AppContext';
import { ObsidianCard } from '../components/UzBrandComponents';

export const ConnectedAppsScreen: React.FC = () => {
  const { state, strings, toggleConnectedApp } = useApp();
  const [query, setQuery] = useState('');

  const filtered = state.connectedApps.filter((a) =>
    a.label.toLowerCase().includes(query.trim().toLowerCase()),
  );

  return (
    <div className="max-w-4xl mx-auto px-4 py-6 space-y-5">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h1 className="font-display text-2xl font-bold">{strings.connectedAppsTitle}</h1>
          <p className="text-sm text-[var(--text-secondary)]">{strings.connectedAppsSubtitle}</p>
        </div>

        <div className="relative w-full sm:w-64">
          <Search className="w-4 h-4 text-[var(--text-secondary)] absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Ilova qidirish..."
            className="w-full rounded-xl bg-[var(--bg-surface)] border border-[var(--outline)] pl-9 pr-3 py-2 text-sm focus:outline-none"
          />
        </div>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-3.5">
        {filtered.map((app) => (
          <ObsidianCard key={app.id} className="p-4 flex items-center justify-between gap-3">
            <div className="flex items-center gap-3 min-w-0">
              <div className="p-2.5 rounded-xl bg-[var(--bg-surface-mid)] border border-[var(--outline-variant)] shrink-0">
                <Smartphone className={`w-5 h-5 ${app.isConnected ? 'text-[#2DD4BF]' : 'text-[var(--text-secondary)]'}`} />
              </div>
              <div className="min-w-0">
                <div className="font-display font-semibold text-sm truncate">{app.label}</div>
                <div className="text-[11px] font-mono-code text-[var(--text-secondary)] truncate">
                  {app.supportedActions.join(' · ')}
                </div>
              </div>
            </div>

            <div className="flex items-center gap-2 shrink-0">
              <a
                href={app.webUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="p-2 rounded-xl bg-[var(--bg-surface)] border border-[var(--outline-variant)] hover:border-[#38D3D8] text-[var(--text-secondary)] hover:text-[#38D3D8]"
                title="Ochish"
              >
                <ExternalLink className="w-4 h-4" />
              </a>
              <button
                type="button"
                onClick={() => toggleConnectedApp(app.id)}
                className={`px-3 py-1.5 rounded-xl text-xs font-semibold border cursor-pointer ${
                  app.isConnected
                    ? 'bg-[#2DD4BF]/15 border-[#2DD4BF]/40 text-[#2DD4BF]'
                    : 'bg-[var(--bg-surface)] border-[var(--outline-variant)] text-[var(--text-secondary)]'
                }`}
              >
                {app.isConnected ? 'Ulangan' : 'Ulash'}
              </button>
            </div>
          </ObsidianCard>
        ))}
      </div>
    </div>
  );
};
