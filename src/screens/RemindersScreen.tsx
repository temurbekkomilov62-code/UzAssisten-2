import React, { useState } from 'react';
import { ArrowLeft, BellRing, Trash2 } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { cancelAppReminder } from '../services/nativeBridge';
import { StorageService, type StoredReminder } from '../services/storage';

export const RemindersScreen: React.FC = () => {
  const { t, goBack } = useApp();
  const [reminders, setReminders] = useState<StoredReminder[]>(() => StorageService.getReminders());

  const remove = (id: number) => {
    void cancelAppReminder(id);
    StorageService.deleteReminder(id);
    setReminders(StorageService.getReminders());
  };

  return (
    <div className="flex flex-col h-full w-full bg-[var(--bg)]">
      <header className="flex items-center justify-between px-4 py-3 border-b border-[var(--outline-variant)] bg-[var(--surface)]/80 backdrop-blur-md shrink-0">
        <div className="flex items-center gap-2 max-w-2xl mx-auto w-full">
          <button
            type="button"
            onClick={goBack}
            className="p-2 rounded-xl hover:bg-[var(--surface-mid)] cursor-pointer"
            aria-label={t('back')}
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <h1 className="font-display font-semibold text-xl">{t('reminders_title')}</h1>
        </div>
      </header>

      <div className="flex-1 overflow-y-auto px-4 py-4">
        <div className="max-w-2xl mx-auto space-y-3 pb-12">
          {reminders.length === 0 ? (
            <p className="text-sm text-[var(--text-secondary)] py-6 text-center">
              {t('reminders_empty')}
            </p>
          ) : (
            reminders.map((r) => (
              <div
                key={r.id}
                className="rounded-2xl uz-soft-border p-3.5 flex items-center gap-3"
              >
                <div className="w-10 h-10 rounded-xl bg-[#38D3D8]/15 border border-[#38D3D8]/40 flex items-center justify-center text-[#38D3D8] shrink-0">
                  <BellRing className="w-5 h-5" />
                </div>
                <div className="min-w-0 flex-1">
                  <div className="font-semibold text-sm truncate">{r.title}</div>
                  {r.message && r.message !== r.title && (
                    <div className="text-xs text-[var(--text-secondary)] truncate">{r.message}</div>
                  )}
                  <div className="text-[11px] text-[var(--text-secondary)] font-mono-code">
                    {new Date(r.triggerAt).toLocaleString([], {
                      day: '2-digit',
                      month: '2-digit',
                      hour: '2-digit',
                      minute: '2-digit',
                    })}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => remove(r.id)}
                  aria-label={t('delete')}
                  className="p-2 rounded-xl hover:bg-[var(--surface-mid)] text-red-400 cursor-pointer"
                >
                  <Trash2 className="w-4 h-4" />
                </button>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
};
