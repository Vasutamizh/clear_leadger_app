import { useState } from 'react';
import {
  Compass,
  Landmark,
  Plus,
  ReceiptText,
  Wallet,
} from 'lucide-react';
import { appConfig } from '../config/appConfig';
import type { TranslationBundle } from '../i18n/translations';
import {
  isLiabilityType,
  type Account,
  type CurrencyCode,
  type LedgerTransaction,
  type LoanReceivable,
  type SupportedLocale,
} from '../types/ledger';
import { formatDate, formatMoney } from '../utils/ledgerEngine';

interface MobilePreviewProps {
  accounts: Account[];
  transactions: LedgerTransaction[];
  loans: LoanReceivable[];
  currency: CurrencyCode;
  locale: SupportedLocale;
  t: TranslationBundle;
  onAddEntry: (tab: PhoneTab) => void;
  onEditTransaction: (tx: LedgerTransaction) => void;
  onEditAccount: (acc: Account) => void;
  onEditLoan: (loan: LoanReceivable) => void;
  onRecordPayment: (loan: LoanReceivable) => void;
}

export type PhoneTab = 'overview' | 'ledger' | 'accounts' | 'loans';

export function MobilePreview({
  accounts,
  transactions,
  loans,
  currency,
  locale,
  t,
  onAddEntry,
  onEditTransaction,
  onEditAccount,
  onEditLoan,
  onRecordPayment,
}: MobilePreviewProps) {
  const [tab, setTab] = useState<PhoneTab>('overview');

  const accountById = new Map(accounts.map((a) => [a.id, a]));
  const totalAssets = accounts
    .filter((a) => !isLiabilityType(a.type))
    .reduce((sum, a) => sum + a.balanceMinorUnits, 0);
  const totalLiabilities = accounts
    .filter((a) => isLiabilityType(a.type))
    .reduce((sum, a) => sum + a.balanceMinorUnits, 0);
  const netWorth = totalAssets - totalLiabilities;

  return (
    <div className="flex justify-center py-4">
      <div className="w-[390px] max-w-full rounded-[36px] border-[10px] border-slate-900 bg-[#F8FAFC] shadow-xl overflow-hidden flex flex-col h-[760px]">
        {/* Android Status & App Bar */}
        <div className="bg-white border-b border-slate-200 px-5 pt-3 pb-3 flex items-center justify-between">
          <div>
            <p className="text-base font-semibold text-slate-900 font-display">{appConfig.appName}</p>
            <p className="text-[11px] text-slate-500">
              {tab === 'overview'
                ? t.navOverview
                : tab === 'ledger'
                  ? t.navTransactions
                  : tab === 'accounts'
                    ? t.navAccounts
                    : t.navLoans}
            </p>
          </div>
          <button
            type="button"
            onClick={() => onAddEntry(tab)}
            className="min-h-[40px] min-w-[40px] px-3 rounded-lg bg-[#0F4C5C] text-white text-xs font-medium inline-flex items-center gap-1.5"
          >
            <Plus className="w-3.5 h-3.5" />
            <span>
              {tab === 'accounts'
                ? t.addAccount
                : tab === 'loans'
                  ? t.addLoan.split(' ')[0]
                  : t.newEntry}
            </span>
          </button>
        </div>

        {/* Scrollable Android Fragment Content */}
        <div className="flex-1 overflow-y-auto p-4 space-y-3">
          {tab === 'overview' && (
            <>
              <div className="rounded-2xl bg-white border border-slate-200 p-4">
                <p className="text-xs text-slate-500">{t.netWorth}</p>
                <p className="text-2xl font-bold text-slate-900 font-mono tabular-nums mt-1">
                  {formatMoney(netWorth, currency, locale)}
                </p>
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div className="rounded-2xl bg-white border border-slate-200 p-3.5">
                  <p className="text-xs text-slate-500">{t.totalAssets}</p>
                  <p className="text-base font-semibold text-emerald-700 font-mono tabular-nums mt-1">
                    {formatMoney(totalAssets, currency, locale)}
                  </p>
                </div>
                <div className="rounded-2xl bg-white border border-slate-200 p-3.5">
                  <p className="text-xs text-slate-500">{t.totalLiabilities}</p>
                  <p className="text-base font-semibold text-red-600 font-mono tabular-nums mt-1">
                    {formatMoney(totalLiabilities, currency, locale)}
                  </p>
                </div>
              </div>

              <div className="pt-2">
                <p className="text-xs font-semibold text-slate-700 mb-2">{t.recentActivity}</p>
                <div className="space-y-2">
                  {transactions.slice(0, appConfig.recentTxLimit).map((tx) => {
                    const fromAcc = accountById.get(tx.accountId)?.name ?? '';
                    const toAcc = tx.toAccountId ? accountById.get(tx.toAccountId)?.name ?? '' : '';
                    return (
                      <button
                        key={tx.id}
                        type="button"
                        onClick={() => onEditTransaction(tx)}
                        className="w-full text-left rounded-xl bg-white border border-slate-200 px-3.5 py-2.5 flex items-center justify-between gap-2 hover:bg-slate-50 transition-colors"
                      >
                        <div className="min-w-0">
                          <p className="text-sm font-medium text-slate-900 truncate">{tx.category}</p>
                          <p className="text-[11px] text-slate-500 truncate">
                            {tx.type === 'TRANSFER' ? `${fromAcc} → ${toAcc}` : fromAcc} ·{' '}
                            {formatDate(tx.occurredAtEpochMs, locale)}
                          </p>
                        </div>
                        <span
                          className={`text-sm font-mono tabular-nums font-medium shrink-0 ${
                            tx.type === 'INCOME'
                              ? 'text-emerald-700'
                              : tx.type === 'EXPENSE'
                                ? 'text-red-600'
                                : 'text-sky-700'
                          }`}
                        >
                          {tx.type === 'INCOME' ? '+' : tx.type === 'EXPENSE' ? '-' : ''}
                          {formatMoney(tx.amountMinorUnits, currency, locale)}
                        </span>
                      </button>
                    );
                  })}
                </div>
              </div>
            </>
          )}

          {tab === 'ledger' && (
            <div className="space-y-2">
              {transactions.length === 0 ? (
                <p className="text-xs text-slate-500 text-center py-8">{t.emptyTransactions}</p>
              ) : (
                transactions.map((tx) => {
                  const fromAcc = accountById.get(tx.accountId)?.name ?? '';
                  const toAcc = tx.toAccountId ? accountById.get(tx.toAccountId)?.name ?? '' : '';
                  return (
                    <button
                      key={tx.id}
                      type="button"
                      onClick={() => onEditTransaction(tx)}
                      className="w-full text-left rounded-xl bg-white border border-slate-200 px-3.5 py-3 flex items-center justify-between gap-2 hover:bg-slate-50 transition-colors"
                    >
                      <div className="min-w-0">
                        <p className="text-sm font-medium text-slate-900 truncate">{tx.category}</p>
                        <p className="text-[11px] text-slate-500 truncate">
                          {tx.type === 'TRANSFER' ? `${fromAcc} → ${toAcc}` : fromAcc}
                          {tx.note ? ` · ${tx.note}` : ''}
                        </p>
                      </div>
                      <span
                        className={`text-sm font-mono tabular-nums font-medium shrink-0 ${
                          tx.type === 'INCOME'
                            ? 'text-emerald-700'
                            : tx.type === 'EXPENSE'
                              ? 'text-red-600'
                              : 'text-sky-700'
                        }`}
                      >
                        {tx.type === 'INCOME' ? '+' : tx.type === 'EXPENSE' ? '-' : ''}
                        {formatMoney(tx.amountMinorUnits, currency, locale)}
                      </span>
                    </button>
                  );
                })
              )}
            </div>
          )}

          {tab === 'accounts' && (
            <div className="space-y-2">
              {accounts.length === 0 ? (
                <p className="text-xs text-slate-500 text-center py-8">{t.emptyAccounts}</p>
              ) : (
                accounts.map((acc) => {
                  const liab = isLiabilityType(acc.type);
                  return (
                    <button
                      key={acc.id}
                      type="button"
                      onClick={() => onEditAccount(acc)}
                      className="w-full text-left rounded-xl bg-white border border-slate-200 px-3.5 py-3 flex items-center justify-between gap-2 hover:bg-slate-50 transition-colors"
                    >
                      <div className="min-w-0">
                        <p className="text-sm font-medium text-slate-900 truncate">{acc.name}</p>
                        <p className="text-[11px] text-slate-500 truncate">
                          {liab ? t.liabilitiesSection : t.assetsSection} · {acc.institution || acc.type}
                        </p>
                      </div>
                      <span
                        className={`text-sm font-mono tabular-nums font-semibold shrink-0 ${
                          liab ? 'text-red-600' : 'text-emerald-700'
                        }`}
                      >
                        {formatMoney(acc.balanceMinorUnits, currency, locale)}
                      </span>
                    </button>
                  );
                })
              )}
            </div>
          )}

          {tab === 'loans' && (
            <div className="space-y-2.5">
              {loans.length === 0 ? (
                <p className="text-xs text-slate-500 text-center py-8">{t.emptyLoans}</p>
              ) : (
                loans.map((loan) => (
                  <div key={loan.id} className="rounded-xl bg-white border border-slate-200 p-3.5 space-y-2">
                    <button
                      type="button"
                      onClick={() => onEditLoan(loan)}
                      className="w-full text-left flex items-start justify-between gap-2"
                    >
                      <div className="min-w-0">
                        <p className="text-sm font-semibold text-slate-900 truncate">
                          {loan.counterpartyName}
                        </p>
                        <p className="text-[11px] text-slate-500">
                          {loan.direction === 'RECEIVABLE' ? t.receivableLabel : t.loanPayableLabel} ·{' '}
                          {loan.status}
                        </p>
                      </div>
                      <span className="text-sm font-mono tabular-nums font-semibold text-slate-900 shrink-0">
                        {formatMoney(loan.remainingMinorUnits, currency, locale)}
                      </span>
                    </button>
                    {loan.remainingMinorUnits > 0 && (
                      <button
                        type="button"
                        onClick={() => onRecordPayment(loan)}
                        className="w-full py-2 px-3 rounded-lg bg-[#E6F0F2] hover:bg-[#D5E6EA] text-xs font-medium text-[#0F4C5C] transition-colors"
                      >
                        {t.recordPayment}
                      </button>
                    )}
                  </div>
                ))
              )}
            </div>
          )}
        </div>

        {/* Material 3 Bottom Navigation */}
        <nav className="bg-white border-t border-slate-200 grid grid-cols-4 h-[72px] px-2">
          {[
            { id: 'overview' as PhoneTab, label: t.navOverview, icon: Compass },
            { id: 'ledger' as PhoneTab, label: t.navTransactions, icon: ReceiptText },
            { id: 'accounts' as PhoneTab, label: t.navAccounts, icon: Landmark },
            { id: 'loans' as PhoneTab, label: t.navLoans.split(' ')[0], icon: Wallet },
          ].map((item) => {
            const Icon = item.icon;
            const active = tab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setTab(item.id)}
                className={`flex flex-col items-center justify-center gap-1 text-[11px] font-medium transition-colors ${
                  active ? 'text-[#0F4C5C]' : 'text-[#64748B] hover:text-slate-900'
                }`}
              >
                <span
                  className={`px-4 py-1 rounded-full transition-colors ${
                    active ? 'bg-[#E6F0F2]' : 'bg-transparent'
                  }`}
                >
                  <Icon className="w-4 h-4" />
                </span>
                <span className="truncate max-w-full px-1">{item.label}</span>
              </button>
            );
          })}
        </nav>
      </div>
    </div>
  );
}
