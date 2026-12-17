import { useState, type FormEvent } from 'react';
import { Trash2, X } from 'lucide-react';
import { appConfig } from '../config/appConfig';
import type { TranslationBundle } from '../i18n/translations';
import type {
  Account,
  AccountType,
  CurrencyCode,
  DebtDirection,
  LedgerTransaction,
  LoanReceivable,
  TransactionType,
} from '../types/ledger';
import { parseMajorToMinor } from '../utils/ledgerEngine';
import { InfoTip } from './InfoTip';

export interface TransactionPrefill {
  type?: TransactionType;
  amountMinorUnits?: number;
  accountId?: number;
  toAccountId?: number | null;
  category?: string;
  note?: string;
  occurredAtEpochMs?: number;
  pendingAlertId?: string;
}

export type ModalMode =
  | { kind: 'transaction'; existing?: LedgerTransaction; prefill?: TransactionPrefill }
  | { kind: 'account'; existing?: Account }
  | { kind: 'loan'; existing?: LoanReceivable }
  | { kind: 'repayment'; loan: LoanReceivable };

interface EntryModalProps {
  mode: ModalMode;
  accounts: Account[];
  currency: CurrencyCode;
  t: TranslationBundle;
  onClose: () => void;
  onSubmitTransaction: (
    payload: {
      type: TransactionType;
      amountMinorUnits: number;
      accountId: number;
      toAccountId: number | null;
      category: string;
      note: string;
      occurredAtEpochMs: number;
    },
    existing?: LedgerTransaction
  ) => void;
  onDeleteTransaction?: (tx: LedgerTransaction) => void;
  onSubmitAccount: (
    payload: {
      name: string;
      type: AccountType;
      institution: string;
      balanceMinorUnits: number;
    },
    existing?: Account
  ) => void;
  onDeleteAccount?: (account: Account) => void;
  onSubmitLoan: (
    payload: {
      direction: DebtDirection;
      counterpartyName: string;
      principalMinorUnits: number;
      interestRateBps: number;
      dueAtEpochMs: number;
      linkedAccountId: number;
      note: string;
    },
    existing?: LoanReceivable
  ) => void;
  onDeleteLoan?: (loan: LoanReceivable) => void;
  onSubmitRepayment: (payload: {
    loanId: number;
    amountMinorUnits: number;
    accountId: number;
    note: string;
  }) => void;
}

function minorToPlainString(minor: number, currency: CurrencyCode): string {
  const decimals = currency === 'JPY' ? 0 : 2;
  return (minor / Math.pow(10, decimals)).toFixed(decimals);
}

function toLocalDateInput(epochMs: number): string {
  const d = new Date(epochMs);
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

function toLocalTimeInput(epochMs: number): string {
  const d = new Date(epochMs);
  const h = String(d.getHours()).padStart(2, '0');
  const min = String(d.getMinutes()).padStart(2, '0');
  return `${h}:${min}`;
}

function combineLocalDateTime(dateStr: string, timeStr: string): number {
  const [y, m, d] = dateStr.split('-').map((n) => Number.parseInt(n, 10));
  const [hh, mm] = timeStr.split(':').map((n) => Number.parseInt(n, 10));
  if (!y || !m || !d) return Date.now();
  const parsed = new Date(
    y,
    m - 1,
    d,
    Number.isFinite(hh) ? hh : 12,
    Number.isFinite(mm) ? mm : 0,
    0,
    0
  );
  return Number.isNaN(parsed.getTime()) ? Date.now() : parsed.getTime();
}

export function EntryModal({
  mode,
  accounts,
  currency,
  t,
  onClose,
  onSubmitTransaction,
  onDeleteTransaction,
  onSubmitAccount,
  onDeleteAccount,
  onSubmitLoan,
  onDeleteLoan,
  onSubmitRepayment,
}: EntryModalProps) {
  const nowMs = Date.now();

  const existingTx = mode.kind === 'transaction' ? mode.existing : undefined;
  const prefillTx = mode.kind === 'transaction' ? mode.prefill : undefined;
  const existingAcc = mode.kind === 'account' ? mode.existing : undefined;
  const existingLoan = mode.kind === 'loan' ? mode.existing : undefined;

  const initialTxTimestamp = existingTx?.occurredAtEpochMs ?? prefillTx?.occurredAtEpochMs ?? nowMs;

  // Transaction state
  const [txType, setTxType] = useState<TransactionType>(existingTx?.type ?? prefillTx?.type ?? 'EXPENSE');
  const [amountStr, setAmountStr] = useState(() => {
    if (existingTx) return minorToPlainString(existingTx.amountMinorUnits, currency);
    if (prefillTx?.amountMinorUnits) return minorToPlainString(prefillTx.amountMinorUnits, currency);
    if (existingAcc) return minorToPlainString(existingAcc.balanceMinorUnits, currency);
    if (existingLoan) return minorToPlainString(existingLoan.principalMinorUnits, currency);
    return '';
  });
  const [fromAccountId, setFromAccountId] = useState<number>(
    existingTx?.accountId ?? prefillTx?.accountId ?? existingLoan?.linkedAccountId ?? accounts[0]?.id ?? 0
  );
  const [toAccountId, setToAccountId] = useState<number>(
    existingTx?.toAccountId ?? prefillTx?.toAccountId ?? accounts[1]?.id ?? accounts[0]?.id ?? 0
  );
  const [category, setCategory] = useState(existingTx?.category ?? prefillTx?.category ?? '');
  const [note, setNote] = useState(existingTx?.note ?? prefillTx?.note ?? existingLoan?.note ?? '');
  const [dateStr, setDateStr] = useState(() => toLocalDateInput(initialTxTimestamp));
  const [timeStr, setTimeStr] = useState(() => toLocalTimeInput(initialTxTimestamp));

  // Account state
  const [accName, setAccName] = useState(existingAcc?.name ?? '');
  const [accType, setAccType] = useState<AccountType>(existingAcc?.type ?? 'ASSET_BANK');
  const [institution, setInstitution] = useState(existingAcc?.institution ?? '');

  // Loan state
  const [direction, setDirection] = useState<DebtDirection>(existingLoan?.direction ?? 'RECEIVABLE');
  const [counterparty, setCounterparty] = useState(existingLoan?.counterpartyName ?? '');
  const [aprStr, setAprStr] = useState(
    existingLoan ? (existingLoan.interestRateBps / 100).toFixed(2) : '0'
  );
  const [dueDateStr, setDueDateStr] = useState(
    existingLoan
      ? toLocalDateInput(existingLoan.dueAtEpochMs)
      : toLocalDateInput(nowMs + appConfig.defaultLoanDueDays * 86_400_000)
  );

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (mode.kind === 'transaction') {
      const minor = parseMajorToMinor(amountStr, currency);
      if (minor <= 0 || !fromAccountId) return;
      if (txType === 'TRANSFER' && (!toAccountId || toAccountId === fromAccountId)) return;
      onSubmitTransaction(
        {
          type: txType,
          amountMinorUnits: minor,
          accountId: fromAccountId,
          toAccountId: txType === 'TRANSFER' ? toAccountId : null,
          category:
            category.trim() ||
            (txType === 'EXPENSE' ? t.expense : txType === 'INCOME' ? t.income : t.transfer),
          note: note.trim(),
          occurredAtEpochMs: combineLocalDateTime(dateStr, timeStr),
        },
        existingTx
      );
      onClose();
      return;
    }

    if (mode.kind === 'account') {
      if (!accName.trim()) return;
      const minor = amountStr.trim() ? parseMajorToMinor(amountStr, currency) : 0;
      onSubmitAccount(
        {
          name: accName.trim(),
          type: accType,
          institution: institution.trim(),
          balanceMinorUnits: minor,
        },
        existingAcc
      );
      onClose();
      return;
    }

    if (mode.kind === 'loan') {
      const minor = parseMajorToMinor(amountStr, currency);
      if (!counterparty.trim() || minor <= 0) return;
      const aprBps = Math.round((Number.parseFloat(aprStr) || 0) * 100);
      onSubmitLoan(
        {
          direction,
          counterpartyName: counterparty.trim(),
          principalMinorUnits: minor,
          interestRateBps: aprBps,
          dueAtEpochMs:
            new Date(dueDateStr + 'T12:00:00').getTime() || Date.now() + appConfig.defaultLoanDueDays * 86_400_000,
          linkedAccountId: fromAccountId,
          note: note.trim(),
        },
        existingLoan
      );
      onClose();
      return;
    }

    if (mode.kind === 'repayment') {
      const minor = parseMajorToMinor(amountStr, currency);
      if (minor <= 0 || !fromAccountId) return;
      onSubmitRepayment({
        loanId: mode.loan.id,
        amountMinorUnits: minor,
        accountId: fromAccountId,
        note: note.trim(),
      });
      onClose();
    }
  };

  const modalTitle =
    mode.kind === 'transaction'
      ? existingTx
        ? t.editEntry
        : t.newEntry
      : mode.kind === 'account'
        ? existingAcc
          ? t.editAccount
          : t.addAccount
        : mode.kind === 'loan'
          ? existingLoan
            ? t.editLoan
            : t.addLoan
          : `${t.recordPayment} — ${mode.loan.counterpartyName}`;

  const handleDelete = () => {
    if (existingTx && onDeleteTransaction) {
      onDeleteTransaction(existingTx);
      onClose();
    } else if (existingAcc && onDeleteAccount) {
      onDeleteAccount(existingAcc);
      onClose();
    } else if (existingLoan && onDeleteLoan) {
      onDeleteLoan(existingLoan);
      onClose();
    }
  };

  const hasDelete = Boolean(
    (existingTx && onDeleteTransaction) ||
      (existingAcc && onDeleteAccount) ||
      (existingLoan && onDeleteLoan)
  );

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 backdrop-blur-xs p-4"
      role="dialog"
      aria-modal="true"
    >
      <div className="w-full max-w-lg rounded-xl bg-white border border-slate-200 shadow-lg overflow-hidden">
        <div className="flex items-center justify-between px-6 py-4 border-b border-slate-200">
          <h2 className="text-base font-semibold text-slate-900">{modalTitle}</h2>
          <button
            type="button"
            onClick={onClose}
            className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg text-slate-500 hover:text-slate-900 hover:bg-slate-100 transition-colors"
            aria-label={t.cancel}
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-6 space-y-4">
          {mode.kind === 'transaction' && (
            <>
              <div className="grid grid-cols-3 gap-1 p-1 bg-slate-100 rounded-lg">
                {(['EXPENSE', 'INCOME', 'TRANSFER'] as TransactionType[]).map((kind) => (
                  <button
                    key={kind}
                    type="button"
                    onClick={() => setTxType(kind)}
                    className={`py-2 px-3 text-xs font-medium rounded-md transition-colors whitespace-nowrap ${
                      txType === kind
                        ? 'bg-white text-slate-900 shadow-xs'
                        : 'text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    {kind === 'EXPENSE' ? t.expense : kind === 'INCOME' ? t.income : t.transfer}
                  </button>
                ))}
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    {t.amountLabel} ({currency})
                  </label>
                  <input
                    type="number"
                    step={currency === 'JPY' ? '1' : '0.01'}
                    min="0"
                    required
                    value={amountStr}
                    onChange={(e) => setAmountStr(e.target.value)}
                    placeholder="0.00"
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  />
                </div>
                <div>
                  <label className="flex items-center gap-1 text-xs font-medium text-slate-600 mb-1.5">
                    <span>{t.dateLabel}</span>
                    <InfoTip text={t.infoDateTime} label={t.pastPaymentHint} />
                  </label>
                  <input
                    type="date"
                    value={dateStr}
                    onChange={(e) => setDateStr(e.target.value)}
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    {t.timeLabel}
                  </label>
                  <input
                    type="time"
                    value={timeStr}
                    onChange={(e) => setTimeStr(e.target.value)}
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  />
                </div>
              </div>

              <div className={`grid grid-cols-1 ${txType === 'TRANSFER' ? 'sm:grid-cols-2' : ''} gap-4`}>
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    {txType === 'TRANSFER' ? t.fromAccountLabel : t.accountLabel}
                  </label>
                  <select
                    value={fromAccountId}
                    onChange={(e) => setFromAccountId(Number(e.target.value))}
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm bg-white focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  >
                    {accounts.map((a) => (
                      <option key={a.id} value={a.id}>
                        {a.name}
                      </option>
                    ))}
                  </select>
                </div>

                {txType === 'TRANSFER' && (
                  <div>
                    <label className="block text-xs font-medium text-slate-600 mb-1.5">
                      {t.toAccountLabel}
                    </label>
                    <select
                      value={toAccountId}
                      onChange={(e) => setToAccountId(Number(e.target.value))}
                      className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm bg-white focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                    >
                      {accounts.map((a) => (
                        <option key={a.id} value={a.id}>
                          {a.name}
                        </option>
                      ))}
                    </select>
                  </div>
                )}
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    {t.categoryLabel}
                  </label>
                  <input
                    type="text"
                    value={category}
                    onChange={(e) => setCategory(e.target.value)}
                    placeholder="Groceries, Salary, Card Payoff"
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    {t.noteLabel}
                  </label>
                  <input
                    type="text"
                    value={note}
                    onChange={(e) => setNote(e.target.value)}
                    placeholder="Optional memo"
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  />
                </div>
              </div>
            </>
          )}

          {mode.kind === 'account' && (
            <>
              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1.5">
                  {t.accountLabel}
                </label>
                <input
                  type="text"
                  required
                  value={accName}
                  onChange={(e) => setAccName(e.target.value)}
                  placeholder="e.g. Emergency Savings or Visa Platinum"
                  className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                />
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    {t.accountTypeLabel}
                  </label>
                  <select
                    value={accType}
                    onChange={(e) => setAccType(e.target.value as AccountType)}
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm bg-white focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  >
                    <option value="ASSET_BANK">Asset — Bank</option>
                    <option value="ASSET_CASH">Asset — Cash</option>
                    <option value="ASSET_INVESTMENT">Asset — Investment</option>
                    <option value="LIABILITY_CREDIT_CARD">Liability — Credit Card</option>
                    <option value="LIABILITY_LOAN">Liability — Loan</option>
                  </select>
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    {t.amountLabel} ({currency})
                  </label>
                  <input
                    type="number"
                    step={currency === 'JPY' ? '1' : '0.01'}
                    min="0"
                    value={amountStr}
                    onChange={(e) => setAmountStr(e.target.value)}
                    placeholder="0.00"
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1.5">
                  {t.institutionLabel}
                </label>
                <input
                  type="text"
                  value={institution}
                  onChange={(e) => setInstitution(e.target.value)}
                  placeholder="Bank or issuer name"
                  className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                />
              </div>
            </>
          )}

          {mode.kind === 'loan' && (
            <>
              <div className="grid grid-cols-2 gap-1 p-1 bg-slate-100 rounded-lg">
                <button
                  type="button"
                  onClick={() => setDirection('RECEIVABLE')}
                  className={`py-2 px-3 text-xs font-medium rounded-md transition-colors ${
                    direction === 'RECEIVABLE'
                      ? 'bg-white text-slate-900 shadow-xs'
                      : 'text-slate-600 hover:text-slate-900'
                  }`}
                >
                  {t.receivableLabel}
                </button>
                <button
                  type="button"
                  onClick={() => setDirection('LOAN_PAYABLE')}
                  className={`py-2 px-3 text-xs font-medium rounded-md transition-colors ${
                    direction === 'LOAN_PAYABLE'
                      ? 'bg-white text-slate-900 shadow-xs'
                      : 'text-slate-600 hover:text-slate-900'
                  }`}
                >
                  {t.loanPayableLabel}
                </button>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1.5">
                  {t.counterpartyLabel}
                </label>
                <input
                  type="text"
                  required
                  value={counterparty}
                  onChange={(e) => setCounterparty(e.target.value)}
                  placeholder="Person or lender"
                  className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                />
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    {t.amountLabel} ({currency})
                  </label>
                  <input
                    type="number"
                    step={currency === 'JPY' ? '1' : '0.01'}
                    min="0"
                    required
                    value={amountStr}
                    onChange={(e) => setAmountStr(e.target.value)}
                    placeholder="0.00"
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    {t.aprLabel}
                  </label>
                  <input
                    type="number"
                    step="0.01"
                    min="0"
                    value={aprStr}
                    onChange={(e) => setAprStr(e.target.value)}
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    {t.dueDateLabel}
                  </label>
                  <input
                    type="date"
                    value={dueDateStr}
                    onChange={(e) => setDueDateStr(e.target.value)}
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1.5">
                  {t.noteLabel}
                </label>
                <input
                  type="text"
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder="Agreement terms or context"
                  className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                />
              </div>
            </>
          )}

          {mode.kind === 'repayment' && (
            <>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    {t.amountLabel} ({currency})
                  </label>
                  <input
                    type="number"
                    step={currency === 'JPY' ? '1' : '0.01'}
                    min="0"
                    required
                    value={amountStr}
                    onChange={(e) => setAmountStr(e.target.value)}
                    placeholder="0.00"
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  />
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-600 mb-1.5">
                    {t.accountLabel}
                  </label>
                  <select
                    value={fromAccountId}
                    onChange={(e) => setFromAccountId(Number(e.target.value))}
                    className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm bg-white focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                  >
                    {accounts.map((a) => (
                      <option key={a.id} value={a.id}>
                        {a.name}
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1.5">
                  {t.noteLabel}
                </label>
                <input
                  type="text"
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder="Installment note"
                  className="w-full h-10 px-3 rounded-lg border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                />
              </div>
            </>
          )}

          <div className="flex items-center justify-between gap-3 pt-2 border-t border-slate-100">
            <div>
              {hasDelete && (
                <button
                  type="button"
                  onClick={handleDelete}
                  className="inline-flex items-center gap-1.5 py-2 px-3 text-sm font-medium text-red-600 hover:bg-red-50 rounded-lg transition-colors"
                >
                  <Trash2 className="w-4 h-4" />
                  <span>{t.deleteLabel}</span>
                </button>
              )}
            </div>
            <div className="flex items-center gap-3">
              <button
                type="button"
                onClick={onClose}
                className="py-2 px-4 text-sm font-medium text-slate-600 hover:text-slate-900 rounded-lg hover:bg-slate-100 transition-colors"
              >
                {t.cancel}
              </button>
              <button
                type="submit"
                className="py-2 px-4 text-sm font-medium text-white bg-[#0F4C5C] hover:bg-[#0B3945] rounded-lg transition-colors"
              >
                {t.save}
              </button>
            </div>
          </div>
        </form>
      </div>
    </div>
  );
}
