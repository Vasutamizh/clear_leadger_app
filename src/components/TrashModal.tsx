import { RotateCcw, Trash2, X } from 'lucide-react';
import type { TranslationBundle } from '../i18n/translations';
import type { CurrencyCode, SupportedLocale, TrashEntry } from '../types/ledger';
import { daysLeftInTrash, formatDateTime, formatMoney } from '../utils/ledgerEngine';
import { InfoTip } from './InfoTip';

interface TrashModalProps {
  items: TrashEntry[];
  currency: CurrencyCode;
  locale: SupportedLocale;
  t: TranslationBundle;
  onClose: () => void;
  onRestore: (entry: TrashEntry) => void;
  onDeleteForever: (entry: TrashEntry) => void;
  onEmptyTrash: () => void;
}

export function TrashModal({
  items,
  currency,
  locale,
  t,
  onClose,
  onRestore,
  onDeleteForever,
  onEmptyTrash,
}: TrashModalProps) {
  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 backdrop-blur-xs p-4"
      role="dialog"
      aria-modal="true"
    >
      <div className="w-full max-w-2xl rounded-xl bg-white border border-slate-200 shadow-lg overflow-hidden flex flex-col max-h-[85vh]">
        <div className="flex items-center justify-between px-6 py-4 border-b border-slate-200 shrink-0">
          <div className="flex items-center gap-2">
            <Trash2 className="w-4 h-4 text-[#0F4C5C]" />
            <h2 className="text-base font-semibold text-slate-900">{t.trashTitle}</h2>
            <InfoTip text={t.infoTrash} />
          </div>
          <button
            type="button"
            onClick={onClose}
            className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg text-slate-500 hover:text-slate-900 hover:bg-slate-100 transition-colors"
            aria-label={t.cancel}
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="px-6 py-3 bg-slate-50 border-b border-slate-200 flex items-center justify-between gap-4 shrink-0">
          <p className="text-xs text-slate-600">{t.trashSubtitle}</p>
          {items.length > 0 && (
            <button
              type="button"
              onClick={onEmptyTrash}
              className="py-1.5 px-3 rounded-lg border border-slate-200 bg-white text-xs font-medium text-red-600 hover:bg-red-50 transition-colors whitespace-nowrap shrink-0"
            >
              {t.emptyTrashLabel}
            </button>
          )}
        </div>

        <div className="overflow-y-auto divide-y divide-slate-100 flex-1">
          {items.length === 0 ? (
            <div className="p-10 text-center text-sm text-slate-500">{t.trashEmptyMsg}</div>
          ) : (
            items.map((item) => {
              const days = daysLeftInTrash(item.expiresAtEpochMs);
              return (
                <div
                  key={item.id}
                  className="px-6 py-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 hover:bg-slate-50/70 transition-colors"
                >
                  <div className="min-w-0">
                    <p className="text-sm font-semibold text-slate-900 truncate">{item.title}</p>
                    <p className="text-xs text-slate-500 mt-0.5 truncate">
                      {item.subtitle} · {formatDateTime(item.deletedAtEpochMs, locale)} ·{' '}
                      <span className="text-amber-700 font-medium">
                        {days} {t.daysLeftSuffix}
                      </span>
                    </p>
                  </div>

                  <div className="flex items-center gap-2 shrink-0">
                    <span className="text-sm font-mono tabular-nums font-semibold text-slate-900 mr-2">
                      {formatMoney(item.amountMinorUnits, currency, locale)}
                    </span>
                    <button
                      type="button"
                      onClick={() => onRestore(item)}
                      className="inline-flex items-center gap-1.5 py-1.5 px-3 rounded-lg bg-[#E6F0F2] hover:bg-[#D5E6EA] text-xs font-medium text-[#0F4C5C] transition-colors whitespace-nowrap"
                    >
                      <RotateCcw className="w-3.5 h-3.5" />
                      <span>{t.restoreLabel}</span>
                    </button>
                    <button
                      type="button"
                      onClick={() => onDeleteForever(item)}
                      title={t.deleteForeverLabel}
                      aria-label={t.deleteForeverLabel}
                      className="p-1.5 rounded-lg text-slate-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
}
