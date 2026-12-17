import { useEffect, useMemo, useRef, useState, type ChangeEvent } from 'react';
import {
  ArrowDownLeft,
  ArrowLeftRight,
  ArrowUpRight,
  BellRing,
  Download,
  Monitor,
  Pencil,
  Plus,
  RotateCcw,
  Search,
  Smartphone,
  Trash2,
  Upload,
  X,
} from 'lucide-react';
import { AndroidSourceExplorer } from './components/AndroidSourceExplorer';
import { BankSmsModal } from './components/BankSmsModal';
import { EntryModal, type ModalMode } from './components/EntryModal';
import { InfoTip } from './components/InfoTip';
import { MobilePreview } from './components/MobilePreview';
import { TrashModal } from './components/TrashModal';
import { appConfig } from './config/appConfig';
import { LOCALE_OPTIONS, TRANSLATIONS } from './i18n/translations';
import {
  isLiabilityType,
  type Account,
  type AccountType,
  type CurrencyCode,
  type DebtDirection,
  type LedgerBackupPayload,
  type LedgerTransaction,
  type LoanReceivable,
  type ParsedBankMessage,
  type SupportedLocale,
  type TransactionType,
  type TrashEntry,
} from './types/ledger';
import {
  applyTransactionToAccounts,
  buildBackupJson,
  createInitialLedgerState,
  exportTransactionsToCsv,
  formatDate,
  formatDateTime,
  formatMoney,
  parseCsvTransactions,
  purgeExpiredTrash,
  reverseTransactionFromAccounts,
} from './utils/ledgerEngine';

type WorkspaceTab = 'overview' | 'transactions' | 'accounts' | 'loans' | 'android';

interface StoredWorkspace {
  accounts: Account[];
  transactions: LedgerTransaction[];
  loans: LoanReceivable[];
  trash?: TrashEntry[];
  locale: SupportedLocale;
  currency: CurrencyCode;
}

interface UndoToastState {
  trashId: string;
  label: string;
  secondsLeft: number;
}

function loadInitialWorkspace(): Required<StoredWorkspace> {
  try {
    const raw = localStorage.getItem(appConfig.storageKey);
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<StoredWorkspace>;
      if (Array.isArray(parsed.accounts) && Array.isArray(parsed.transactions) && Array.isArray(parsed.loans)) {
        return {
          accounts: parsed.accounts,
          transactions: parsed.transactions,
          loans: parsed.loans,
          trash: Array.isArray(parsed.trash) ? purgeExpiredTrash(parsed.trash) : [],
          locale: parsed.locale ?? appConfig.defaultLocale,
          currency: parsed.currency ?? appConfig.defaultCurrency,
        };
      }
    }
  } catch {
    // Fall back to fresh seed data
  }
  const seed = createInitialLedgerState();
  return {
    ...seed,
    trash: [],
    locale: appConfig.defaultLocale,
    currency: appConfig.defaultCurrency,
  };
}

export default function App() {
  const initial = useMemo(() => loadInitialWorkspace(), []);
  const [accounts, setAccounts] = useState<Account[]>(initial.accounts);
  const [transactions, setTransactions] = useState<LedgerTransaction[]>(initial.transactions);
  const [loans, setLoans] = useState<LoanReceivable[]>(initial.loans);
  const [trash, setTrash] = useState<TrashEntry[]>(initial.trash);
  const [locale, setLocale] = useState<SupportedLocale>(initial.locale);
  const [currency, setCurrency] = useState<CurrencyCode>(initial.currency);

  const [activeTab, setActiveTab] = useState<WorkspaceTab>('overview');
  const [phonePreview, setPhonePreview] = useState(false);
  const [modalMode, setModalMode] = useState<ModalMode | null>(null);
  const [showBankSmsModal, setShowBankSmsModal] = useState(false);
  const [showTrashModal, setShowTrashModal] = useState(false);

  const [pendingAlerts, setPendingAlerts] = useState<ParsedBankMessage[]>([]);
  const [undoToast, setUndoToast] = useState<UndoToastState | null>(null);

  const [txFilter, setTxFilter] = useState<'ALL' | TransactionType>('ALL');
  const [searchQuery, setSearchQuery] = useState('');
  const [debtFilter, setDebtFilter] = useState<'ALL' | DebtDirection>('ALL');
  const [exchangeFeedback, setExchangeFeedback] = useState<string | null>(null);

  const csvInputRef = useRef<HTMLInputElement>(null);
  const jsonInputRef = useRef<HTMLInputElement>(null);

  const t = TRANSLATIONS[locale];

  useEffect(() => {
    const cleanTrash = purgeExpiredTrash(trash);
    const payload: StoredWorkspace = { accounts, transactions, loans, trash: cleanTrash, locale, currency };
    localStorage.setItem(appConfig.storageKey, JSON.stringify(payload));
  }, [accounts, transactions, loans, trash, locale, currency]);

  // Countdown timer for Undo bar (few seconds after deleting)
  useEffect(() => {
    if (!undoToast) return;
    if (undoToast.secondsLeft <= 0) {
      setUndoToast(null);
      return;
    }
    const timer = window.setTimeout(() => {
      setUndoToast((prev) => (prev ? { ...prev, secondsLeft: prev.secondsLeft - 1 } : null));
    }, 1000);
    return () => window.clearTimeout(timer);
  }, [undoToast]);

  const accountById = useMemo(() => new Map(accounts.map((a) => [a.id, a])), [accounts]);

  const metrics = useMemo(() => {
    const totalAssets = accounts
      .filter((a) => !isLiabilityType(a.type))
      .reduce((sum, a) => sum + a.balanceMinorUnits, 0);
    const totalLiabilities = accounts
      .filter((a) => isLiabilityType(a.type))
      .reduce((sum, a) => sum + a.balanceMinorUnits, 0);
    const totalReceivables = loans
      .filter((l) => l.direction === 'RECEIVABLE')
      .reduce((sum, l) => sum + l.remainingMinorUnits, 0);
    const totalPayables = loans
      .filter((l) => l.direction === 'LOAN_PAYABLE')
      .reduce((sum, l) => sum + l.remainingMinorUnits, 0);
    const totalIncome = transactions
      .filter((tx) => tx.type === 'INCOME')
      .reduce((sum, tx) => sum + tx.amountMinorUnits, 0);
    const totalExpense = transactions
      .filter((tx) => tx.type === 'EXPENSE')
      .reduce((sum, tx) => sum + tx.amountMinorUnits, 0);

    return {
      totalAssets,
      totalLiabilities,
      netWorth: totalAssets - totalLiabilities,
      totalReceivables,
      totalPayables,
      netDebt: totalReceivables - totalPayables,
      totalIncome,
      totalExpense,
    };
  }, [accounts, loans, transactions]);

  const filteredTransactions = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return transactions.filter((tx) => {
      if (txFilter !== 'ALL' && tx.type !== txFilter) return false;
      if (!q) return true;
      const fromName = accountById.get(tx.accountId)?.name.toLowerCase() ?? '';
      const toName = tx.toAccountId ? accountById.get(tx.toAccountId)?.name.toLowerCase() ?? '' : '';
      return (
        tx.category.toLowerCase().includes(q) ||
        tx.note.toLowerCase().includes(q) ||
        fromName.includes(q) ||
        toName.includes(q)
      );
    });
  }, [transactions, txFilter, searchQuery, accountById]);

  const filteredLoans = useMemo(() => {
    if (debtFilter === 'ALL') return loans;
    return loans.filter((l) => l.direction === debtFilter);
  }, [loans, debtFilter]);

  const handleSaveTransaction = (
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
  ) => {
    if (existing) {
      setAccounts((prev) =>
        applyTransactionToAccounts(reverseTransactionFromAccounts(prev, existing), payload)
      );
      setTransactions((prev) =>
        prev
          .map((item) => (item.id === existing.id ? { id: existing.id, ...payload } : item))
          .sort((a, b) => b.occurredAtEpochMs - a.occurredAtEpochMs)
      );
      return;
    }
    const nextId = (transactions.reduce((max, item) => Math.max(max, item.id), 100) || 100) + 1;
    const newTx: LedgerTransaction = { id: nextId, ...payload };
    setAccounts((prev) => applyTransactionToAccounts(prev, payload));
    setTransactions((prev) => [newTx, ...prev].sort((a, b) => b.occurredAtEpochMs - a.occurredAtEpochMs));

    const pendingAlertId = modalMode?.kind === 'transaction' ? modalMode.prefill?.pendingAlertId : undefined;
    if (pendingAlertId) {
      setPendingAlerts((prev) => prev.filter((a) => a.id !== pendingAlertId));
    }
  };

  const triggerUndoToast = (trashId: string, label: string) => {
    setUndoToast({
      trashId,
      label,
      secondsLeft: appConfig.undoTimeoutSeconds,
    });
  };

  const handleDeleteTransaction = (tx: LedgerTransaction) => {
    const now = Date.now();
    const retentionMs = appConfig.trashRetentionDays * 86_400_000;
    const trashId = `tr_tx_${tx.id}_${now}`;
    const fromAcc = accountById.get(tx.accountId)?.name ?? '';
    const entry: TrashEntry = {
      id: trashId,
      entityType: 'TRANSACTION',
      title: tx.category || t.expense,
      subtitle: `${tx.type}${fromAcc ? ` · ${fromAcc}` : ''}`,
      amountMinorUnits: tx.amountMinorUnits,
      deletedAtEpochMs: now,
      expiresAtEpochMs: now + retentionMs,
      payload: tx,
    };

    setAccounts((prev) => reverseTransactionFromAccounts(prev, tx));
    setTransactions((prev) => prev.filter((item) => item.id !== tx.id));
    setTrash((prev) => [entry, ...purgeExpiredTrash(prev, now)]);
    triggerUndoToast(trashId, `${tx.category || t.expense} · ${t.deletedMovedToTrash}`);
  };

  const handleSaveAccount = (
    payload: {
      name: string;
      type: AccountType;
      institution: string;
      balanceMinorUnits: number;
    },
    existing?: Account
  ) => {
    if (existing) {
      setAccounts((prev) =>
        prev.map((acc) =>
          acc.id === existing.id
            ? {
                ...acc,
                name: payload.name,
                type: payload.type,
                institution: payload.institution,
                balanceMinorUnits: payload.balanceMinorUnits,
                currencyCode: currency,
              }
            : acc
        )
      );
      return;
    }
    const nextId = (accounts.reduce((max, item) => Math.max(max, item.id), 0) || 0) + 1;
    setAccounts((prev) => [
      ...prev,
      {
        id: nextId,
        name: payload.name,
        type: payload.type,
        currencyCode: currency,
        balanceMinorUnits: payload.balanceMinorUnits,
        institution: payload.institution,
        createdAtEpochMs: Date.now(),
      },
    ]);
  };

  const handleDeleteAccount = (account: Account) => {
    const now = Date.now();
    const retentionMs = appConfig.trashRetentionDays * 86_400_000;
    const trashId = `tr_acc_${account.id}_${now}`;
    const linkedTransactions = transactions.filter(
      (tx) => tx.accountId === account.id || tx.toAccountId === account.id
    );
    const entry: TrashEntry = {
      id: trashId,
      entityType: 'ACCOUNT',
      title: account.name,
      subtitle: `${account.type.replace('_', ' ')}${account.institution ? ` · ${account.institution}` : ''}`,
      amountMinorUnits: account.balanceMinorUnits,
      deletedAtEpochMs: now,
      expiresAtEpochMs: now + retentionMs,
      payload: { account, linkedTransactions },
    };

    setAccounts((prev) => prev.filter((acc) => acc.id !== account.id));
    setTransactions((prev) =>
      prev.filter((tx) => tx.accountId !== account.id && tx.toAccountId !== account.id)
    );
    setTrash((prev) => [entry, ...purgeExpiredTrash(prev, now)]);
    triggerUndoToast(trashId, `${account.name} · ${t.deletedMovedToTrash}`);
  };

  const handleSaveLoan = (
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
  ) => {
    if (existing) {
      const paidSoFar = Math.max(0, existing.principalMinorUnits - existing.remainingMinorUnits);
      const remainingMinorUnits = Math.max(0, payload.principalMinorUnits - paidSoFar);
      const status =
        remainingMinorUnits === 0
          ? 'SETTLED'
          : paidSoFar > 0
            ? 'PARTIAL'
            : payload.dueAtEpochMs < Date.now()
              ? 'OVERDUE'
              : 'OPEN';

      setLoans((prev) =>
        prev.map((item) =>
          item.id === existing.id
            ? {
                ...item,
                direction: payload.direction,
                counterpartyName: payload.counterpartyName,
                principalMinorUnits: payload.principalMinorUnits,
                remainingMinorUnits,
                interestRateBps: payload.interestRateBps,
                dueAtEpochMs: payload.dueAtEpochMs,
                linkedAccountId: payload.linkedAccountId,
                status,
                note: payload.note,
              }
            : item
        )
      );
      return;
    }

    const nextId = (loans.reduce((max, item) => Math.max(max, item.id), 200) || 200) + 1;
    setLoans((prev) => [
      {
        id: nextId,
        direction: payload.direction,
        counterpartyName: payload.counterpartyName,
        principalMinorUnits: payload.principalMinorUnits,
        remainingMinorUnits: payload.principalMinorUnits,
        interestRateBps: payload.interestRateBps,
        dueAtEpochMs: payload.dueAtEpochMs,
        linkedAccountId: payload.linkedAccountId,
        status: payload.dueAtEpochMs < Date.now() ? 'OVERDUE' : 'OPEN',
        note: payload.note,
        createdAtEpochMs: Date.now(),
      },
      ...prev,
    ]);
  };

  const handleDeleteLoan = (loan: LoanReceivable) => {
    const now = Date.now();
    const retentionMs = appConfig.trashRetentionDays * 86_400_000;
    const trashId = `tr_loan_${loan.id}_${now}`;
    const entry: TrashEntry = {
      id: trashId,
      entityType: 'LOAN',
      title: loan.counterpartyName,
      subtitle: loan.direction === 'RECEIVABLE' ? t.receivableLabel : t.loanPayableLabel,
      amountMinorUnits: loan.remainingMinorUnits,
      deletedAtEpochMs: now,
      expiresAtEpochMs: now + retentionMs,
      payload: loan,
    };

    setLoans((prev) => prev.filter((item) => item.id !== loan.id));
    setTrash((prev) => [entry, ...purgeExpiredTrash(prev, now)]);
    triggerUndoToast(trashId, `${loan.counterpartyName} · ${t.deletedMovedToTrash}`);
  };

  const handleRestoreFromTrash = (entry: TrashEntry) => {
    if (entry.entityType === 'TRANSACTION') {
      const tx = entry.payload;
      const hasFrom = accounts.some((a) => a.id === tx.accountId);
      const hasTo = tx.toAccountId === null || accounts.some((a) => a.id === tx.toAccountId);
      if (!hasFrom || !hasTo) {
        setExchangeFeedback(t.restoreAccountFirstMsg);
        return;
      }
      setAccounts((prev) => applyTransactionToAccounts(prev, tx));
      setTransactions((prev) => {
        if (prev.some((existing) => existing.id === tx.id)) return prev;
        return [tx, ...prev].sort((a, b) => b.occurredAtEpochMs - a.occurredAtEpochMs);
      });
    } else if (entry.entityType === 'ACCOUNT') {
      const { account, linkedTransactions } = entry.payload;
      setAccounts((prev) => (prev.some((a) => a.id === account.id) ? prev : [...prev, account]));
      if (linkedTransactions.length > 0) {
        setTransactions((prev) => {
          const existingIds = new Set(prev.map((x) => x.id));
          const merged = [...prev, ...linkedTransactions.filter((x) => !existingIds.has(x.id))];
          return merged.sort((a, b) => b.occurredAtEpochMs - a.occurredAtEpochMs);
        });
      }
    } else if (entry.entityType === 'LOAN') {
      const loan = entry.payload;
      setLoans((prev) => (prev.some((l) => l.id === loan.id) ? prev : [loan, ...prev]));
    }

    setTrash((prev) => prev.filter((item) => item.id !== entry.id));
    setUndoToast((prev) => (prev?.trashId === entry.id ? null : prev));
    setExchangeFeedback(null);
  };

  const handleTriggerUndo = () => {
    if (!undoToast) return;
    const match = trash.find((item) => item.id === undoToast.trashId);
    if (match) {
      handleRestoreFromTrash(match);
    }
    setUndoToast(null);
  };

  const handleDeleteForever = (entry: TrashEntry) => {
    setTrash((prev) => prev.filter((item) => item.id !== entry.id));
    setUndoToast((prev) => (prev?.trashId === entry.id ? null : prev));
  };

  const handleEmptyTrash = () => {
    setTrash([]);
    setUndoToast(null);
  };

  const handleClearAllData = () => {
    const now = Date.now();
    const retentionMs = appConfig.trashRetentionDays * 86_400_000;
    const newTrashItems: TrashEntry[] = [
      ...transactions.map(
        (tx): TrashEntry => ({
          id: `tr_tx_${tx.id}_${now}`,
          entityType: 'TRANSACTION',
          title: tx.category || t.expense,
          subtitle: tx.type,
          amountMinorUnits: tx.amountMinorUnits,
          deletedAtEpochMs: now,
          expiresAtEpochMs: now + retentionMs,
          payload: tx,
        })
      ),
      ...loans.map(
        (loan): TrashEntry => ({
          id: `tr_loan_${loan.id}_${now}`,
          entityType: 'LOAN',
          title: loan.counterpartyName,
          subtitle: loan.direction === 'RECEIVABLE' ? t.receivableLabel : t.loanPayableLabel,
          amountMinorUnits: loan.remainingMinorUnits,
          deletedAtEpochMs: now,
          expiresAtEpochMs: now + retentionMs,
          payload: loan,
        })
      ),
      ...accounts.map(
        (acc): TrashEntry => ({
          id: `tr_acc_${acc.id}_${now}`,
          entityType: 'ACCOUNT',
          title: acc.name,
          subtitle: acc.type.replace('_', ' '),
          amountMinorUnits: acc.balanceMinorUnits,
          deletedAtEpochMs: now,
          expiresAtEpochMs: now + retentionMs,
          payload: { account: acc, linkedTransactions: [] },
        })
      ),
    ];

    setAccounts([]);
    setTransactions([]);
    setLoans([]);
    setTrash((prev) => [...newTrashItems, ...purgeExpiredTrash(prev, now)]);
    setExchangeFeedback(t.deletedMovedToTrash);
  };

  const handleResetDemoData = () => {
    const seed = createInitialLedgerState();
    setAccounts(seed.accounts);
    setTransactions(seed.transactions);
    setLoans(seed.loans);
    setExchangeFeedback(null);
  };

  const handleNotifyParsed = (parsed: ParsedBankMessage) => {
    setPendingAlerts((prev) => [parsed, ...prev]);

    if (typeof window !== 'undefined' && 'Notification' in window) {
      const fireDesktopNotification = () => {
        try {
          const notif = new Notification(`${parsed.bankName} · ${t.pendingSmsNotificationTitle}`, {
            body: `${formatMoney(parsed.amountMinorUnits, parsed.currencyCode, locale)} · ${parsed.category} — ${t.completeInLedger}`,
          });
          notif.onclick = () => {
            window.focus();
            handleCompleteBankAlert(parsed);
          };
        } catch {
          // Ignore browser environments restricting Notification constructor
        }
      };

      if (Notification.permission === 'granted') {
        fireDesktopNotification();
      } else if (Notification.permission === 'default') {
        Notification.requestPermission()
          .then((perm) => {
            if (perm === 'granted') fireDesktopNotification();
          })
          .catch(() => {});
      }
    }
  };

  const handleCompleteBankAlert = (alert: ParsedBankMessage) => {
    if (accounts.length === 0) {
      setExchangeFeedback(t.needAccountMsg);
      setModalMode({ kind: 'account' });
      return;
    }
    const noteParts = [alert.bankName];
    if (alert.accountHint) noteParts.push(alert.accountHint);
    if (alert.counterparty) noteParts.push(alert.counterparty);
    if (alert.reference) noteParts.push(`Ref ${alert.reference}`);

    setModalMode({
      kind: 'transaction',
      prefill: {
        type: alert.type,
        amountMinorUnits: alert.amountMinorUnits,
        accountId: alert.matchedAccountId ?? accounts[0]?.id,
        toAccountId: alert.matchedToAccountId,
        category: alert.category,
        note: noteParts.join(' · '),
        occurredAtEpochMs: alert.occurredAtEpochMs,
        pendingAlertId: alert.id,
      },
    });
  };

  const openTransactionCreateModal = () => {
    if (accounts.length === 0) {
      setExchangeFeedback(t.needAccountMsg);
      setModalMode({ kind: 'account' });
      return;
    }
    setExchangeFeedback(null);
    setModalMode({ kind: 'transaction' });
  };

  const handleRecordRepayment = (payload: {
    loanId: number;
    amountMinorUnits: number;
    accountId: number;
    note: string;
  }) => {
    const target = loans.find((l) => l.id === payload.loanId);
    if (!target) return;
    const applied = Math.min(payload.amountMinorUnits, target.remainingMinorUnits);
    if (applied <= 0) return;

    setLoans((prev) =>
      prev.map((item) => {
        if (item.id !== payload.loanId) return item;
        const remaining = Math.max(0, item.remainingMinorUnits - applied);
        return {
          ...item,
          remainingMinorUnits: remaining,
          status: remaining === 0 ? 'SETTLED' : 'PARTIAL',
        };
      })
    );

    const txType: TransactionType = target.direction === 'RECEIVABLE' ? 'INCOME' : 'EXPENSE';
    handleSaveTransaction({
      type: txType,
      amountMinorUnits: applied,
      accountId: payload.accountId,
      toAccountId: null,
      category: target.direction === 'RECEIVABLE' ? t.receivableLabel : t.loanPayableLabel,
      note: `${target.counterpartyName}${payload.note ? ` · ${payload.note}` : ''}`,
      occurredAtEpochMs: Date.now(),
    });
  };

  const triggerDownload = (filename: string, content: string, mime: string) => {
    const blob = new Blob([content], { type: mime });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  };

  const handleImportCsv = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    try {
      const text = await file.text();
      const imported = parseCsvTransactions(text, accounts);
      if (imported.length === 0) {
        setExchangeFeedback(t.importErrorMsg);
        return;
      }
      let nextAccounts = [...accounts];
      let nextId = (transactions.reduce((max, item) => Math.max(max, item.id), 100) || 100) + 1;
      const newRows: LedgerTransaction[] = [];
      for (const tx of imported) {
        nextAccounts = applyTransactionToAccounts(nextAccounts, tx);
        newRows.push({ id: nextId++, ...tx });
      }
      setAccounts(nextAccounts);
      setTransactions((prev) =>
        [...newRows, ...prev].sort((a, b) => b.occurredAtEpochMs - a.occurredAtEpochMs)
      );
      setExchangeFeedback(`${t.importSuccessMsg} (${newRows.length})`);
    } catch {
      setExchangeFeedback(t.importErrorMsg);
    }
  };

  const handleImportJson = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    try {
      const text = await file.text();
      const backup = JSON.parse(text) as Partial<LedgerBackupPayload>;
      if (!Array.isArray(backup.accounts) || !Array.isArray(backup.transactions)) {
        setExchangeFeedback(t.importErrorMsg);
        return;
      }
      setAccounts(backup.accounts);
      setTransactions(backup.transactions);
      setLoans(Array.isArray(backup.loansAndReceivables) ? backup.loansAndReceivables : []);
      setTrash(Array.isArray(backup.trash) ? purgeExpiredTrash(backup.trash) : []);
      setExchangeFeedback(t.importSuccessMsg);
    } catch {
      setExchangeFeedback(t.importErrorMsg);
    }
  };

  const navItems: { id: WorkspaceTab; label: string }[] = [
    { id: 'overview', label: t.navOverview },
    { id: 'transactions', label: t.navTransactions },
    { id: 'accounts', label: t.navAccounts },
    { id: 'loans', label: t.navLoans },
    { id: 'android', label: t.navAndroid },
  ];

  const assetAccounts = accounts.filter((a) => !isLiabilityType(a.type));
  const liabilityAccounts = accounts.filter((a) => isLiabilityType(a.type));

  const flowTotal = Math.max(1, metrics.totalIncome + metrics.totalExpense);
  const incomePct = Math.round((metrics.totalIncome / flowTotal) * 100);

  return (
    <div className="min-h-screen bg-[#F8FAFC] text-slate-900 flex flex-col">
      {/* Top Bar Contract: 3 zones separated by gap-8 */}
      <header className="bg-white border-b border-slate-200 sticky top-0 z-30">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-8">
          <button
            type="button"
            onClick={() => setActiveTab('overview')}
            className="text-lg font-bold tracking-tight text-slate-900 font-display whitespace-nowrap shrink-0"
          >
            {appConfig.appName}
          </button>

          <nav className="hidden md:flex items-center gap-6 overflow-x-auto">
            {navItems.map((item) => {
              const active = activeTab === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setActiveTab(item.id)}
                  className={`py-2 text-sm font-medium whitespace-nowrap shrink-0 border-b-2 transition-colors ${
                    active
                      ? 'border-[#0F4C5C] text-slate-900'
                      : 'border-transparent text-slate-600 hover:text-slate-900'
                  }`}
                >
                  {item.label}
                </button>
              );
            })}
          </nav>

          <div className="shrink-0">
            <button
              type="button"
              onClick={() => {
                if (activeTab === 'accounts') {
                  setModalMode({ kind: 'account' });
                } else if (activeTab === 'loans') {
                  setModalMode({ kind: 'loan' });
                } else {
                  openTransactionCreateModal();
                }
              }}
              className="inline-flex items-center gap-2 py-2 px-4 rounded-lg bg-[#0F4C5C] text-white text-sm font-medium hover:bg-[#0B3945] transition-colors whitespace-nowrap shrink-0"
            >
              <Plus className="w-4 h-4" />
              <span>{t.newEntry}</span>
            </button>
          </div>
        </div>
      </header>

      {/* Mobile Nav Strip */}
      <div className="md:hidden bg-white border-b border-slate-200 px-4 py-2 flex items-center gap-2 overflow-x-auto">
        {navItems.map((item) => (
          <button
            key={item.id}
            type="button"
            onClick={() => setActiveTab(item.id)}
            className={`px-3 py-1.5 rounded-md text-xs font-medium whitespace-nowrap shrink-0 ${
              activeTab === item.id
                ? 'bg-[#0F4C5C] text-white'
                : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            {item.label}
          </button>
        ))}
      </div>

      {/* Workspace Controls Toolbar: i18n, Currency, Import/Export, Phone Preview */}
      <div className="bg-white border-b border-slate-200">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 py-3 flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-3">
            <label className="inline-flex items-center gap-2 text-xs text-slate-600">
              <span>{t.languageLabel}</span>
              <select
                value={locale}
                onChange={(e) => setLocale(e.target.value as SupportedLocale)}
                className="h-9 px-2.5 rounded-lg border border-slate-200 bg-white text-xs font-medium text-slate-900 focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
              >
                {LOCALE_OPTIONS.map((opt) => (
                  <option key={opt.code} value={opt.code}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </label>

            <label className="inline-flex items-center gap-2 text-xs text-slate-600">
              <span>{t.currencyLabel}</span>
              <select
                value={currency}
                onChange={(e) => setCurrency(e.target.value as CurrencyCode)}
                className="h-9 px-2.5 rounded-lg border border-slate-200 bg-white text-xs font-mono font-medium text-slate-900 focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
              >
                {appConfig.supportedCurrencies.map((c) => (
                  <option key={c} value={c}>
                    {c}
                  </option>
                ))}
              </select>
            </label>

            {exchangeFeedback && (
              <span className="text-xs text-[#0F4C5C] font-medium">{exchangeFeedback}</span>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <input
              ref={csvInputRef}
              type="file"
              accept=".csv,text/csv"
              onChange={handleImportCsv}
              className="hidden"
            />
            <input
              ref={jsonInputRef}
              type="file"
              accept=".json,application/json"
              onChange={handleImportJson}
              className="hidden"
            />

            <button
              type="button"
              onClick={() => csvInputRef.current?.click()}
              className="inline-flex items-center gap-1.5 h-9 px-3 rounded-lg border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 transition-colors whitespace-nowrap"
            >
              <Upload className="w-3.5 h-3.5" />
              <span>{t.importCsv}</span>
            </button>
            <button
              type="button"
              onClick={() =>
                triggerDownload(
                  appConfig.exportCsvFilename,
                  exportTransactionsToCsv(transactions, accounts),
                  'text/csv;charset=utf-8'
                )
              }
              className="inline-flex items-center gap-1.5 h-9 px-3 rounded-lg border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 transition-colors whitespace-nowrap"
            >
              <Download className="w-3.5 h-3.5" />
              <span>{t.exportCsv}</span>
            </button>
            <button
              type="button"
              onClick={() => jsonInputRef.current?.click()}
              className="inline-flex items-center gap-1.5 h-9 px-3 rounded-lg border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 transition-colors whitespace-nowrap"
            >
              <Upload className="w-3.5 h-3.5" />
              <span>{t.importJson}</span>
            </button>
            <button
              type="button"
              onClick={() =>
                triggerDownload(
                  appConfig.exportJsonFilename,
                  buildBackupJson(accounts, transactions, loans, trash),
                  'application/json'
                )
              }
              className="inline-flex items-center gap-1.5 h-9 px-3 rounded-lg border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 transition-colors whitespace-nowrap"
            >
              <Download className="w-3.5 h-3.5" />
              <span>{t.exportJson}</span>
            </button>

            <button
              type="button"
              onClick={() => setShowBankSmsModal(true)}
              className="inline-flex items-center gap-1.5 h-9 px-3 rounded-lg border border-[#0F4C5C]/25 bg-[#E6F0F2] text-xs font-medium text-[#0F4C5C] hover:bg-[#D5E6EA] transition-colors whitespace-nowrap"
            >
              <BellRing className="w-3.5 h-3.5" />
              <span>
                {t.bankSmsLabel}
                {pendingAlerts.length > 0 ? ` (${pendingAlerts.length})` : ''}
              </span>
            </button>

            <button
              type="button"
              onClick={() => setShowTrashModal(true)}
              className="inline-flex items-center gap-1.5 h-9 px-3 rounded-lg border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 transition-colors whitespace-nowrap"
            >
              <Trash2 className="w-3.5 h-3.5" />
              <span>
                {t.trashLabel} ({trash.length})
              </span>
            </button>

            <button
              type="button"
              onClick={handleResetDemoData}
              className="inline-flex items-center gap-1.5 h-9 px-3 rounded-lg border border-slate-200 bg-white text-xs font-medium text-slate-700 hover:bg-slate-50 transition-colors whitespace-nowrap"
            >
              <RotateCcw className="w-3.5 h-3.5" />
              <span>{t.resetDemoData}</span>
            </button>

            <button
              type="button"
              onClick={handleClearAllData}
              className="inline-flex items-center gap-1.5 h-9 px-3 rounded-lg border border-slate-200 bg-white text-xs font-medium text-red-600 hover:bg-red-50 transition-colors whitespace-nowrap"
            >
              <Trash2 className="w-3.5 h-3.5" />
              <span>{t.clearAllData}</span>
            </button>

            {activeTab !== 'android' && (
              <button
                type="button"
                onClick={() => setPhonePreview((v) => !v)}
                className={`inline-flex items-center gap-1.5 h-9 px-3 rounded-lg border text-xs font-medium transition-colors whitespace-nowrap ${
                  phonePreview
                    ? 'border-[#0F4C5C] bg-[#0F4C5C] text-white'
                    : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
                }`}
              >
                {phonePreview ? <Monitor className="w-3.5 h-3.5" /> : <Smartphone className="w-3.5 h-3.5" />}
                <span>{phonePreview ? t.desktopView : t.mobilePreview}</span>
              </button>
            )}
          </div>
        </div>
      </div>

      {/* Interactive Bank SMS Alert Notification Banner (Desktop Mode) */}
      {!phonePreview && pendingAlerts.length > 0 && (
        <div className="bg-[#E6F0F2] border-b border-[#0F4C5C]/20">
          <div className="max-w-7xl mx-auto px-4 sm:px-6 py-3 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-start sm:items-center gap-3 min-w-0">
              <BellRing className="w-4 h-4 text-[#0F4C5C] shrink-0 mt-0.5 sm:mt-0" />
              <div className="min-w-0">
                <p className="text-sm font-semibold text-[#0F4C5C]">
                  {pendingAlerts[0].bankName} · {t.pendingSmsNotificationTitle} ·{' '}
                  <span className="font-mono tabular-nums">
                    {formatMoney(pendingAlerts[0].amountMinorUnits, pendingAlerts[0].currencyCode, locale)}
                  </span>
                </p>
                <p className="text-xs text-slate-700 truncate">
                  {pendingAlerts[0].category}
                  {pendingAlerts[0].accountHint ? ` · ${pendingAlerts[0].accountHint}` : ''}
                  {pendingAlerts[0].reference ? ` · Ref ${pendingAlerts[0].reference}` : ''} ·{' '}
                  {formatDateTime(pendingAlerts[0].occurredAtEpochMs, locale)}
                </p>
              </div>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={() => handleCompleteBankAlert(pendingAlerts[0])}
                className="py-1.5 px-3.5 rounded-lg bg-[#0F4C5C] text-white text-xs font-medium hover:bg-[#0B3945] transition-colors whitespace-nowrap"
              >
                {t.completeInLedger}
              </button>
              <button
                type="button"
                onClick={() =>
                  setPendingAlerts((prev) => prev.filter((item) => item.id !== pendingAlerts[0].id))
                }
                className="p-1.5 rounded-lg text-slate-600 hover:bg-white/70 transition-colors"
                aria-label={t.dismissLabel}
                title={t.dismissLabel}
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Main Content */}
      <main className="max-w-7xl w-full mx-auto px-4 sm:px-6 py-8 flex-1">
        {phonePreview && activeTab !== 'android' ? (
          <MobilePreview
            accounts={accounts}
            transactions={transactions}
            loans={loans}
            pendingAlerts={pendingAlerts}
            trashCount={trash.length}
            undoLabel={
              undoToast ? `${undoToast.label} (${undoToast.secondsLeft}s)` : null
            }
            currency={currency}
            locale={locale}
            t={t}
            onAddEntry={(phoneTab) => {
              if (phoneTab === 'accounts') {
                setModalMode({ kind: 'account' });
              } else if (phoneTab === 'loans') {
                setModalMode({ kind: 'loan' });
              } else {
                openTransactionCreateModal();
              }
            }}
            onEditTransaction={(tx) => setModalMode({ kind: 'transaction', existing: tx })}
            onEditAccount={(acc) => setModalMode({ kind: 'account', existing: acc })}
            onEditLoan={(loan) => setModalMode({ kind: 'loan', existing: loan })}
            onRecordPayment={(loan) => setModalMode({ kind: 'repayment', loan })}
            onOpenBankSms={() => setShowBankSmsModal(true)}
            onOpenTrash={() => setShowTrashModal(true)}
            onCompleteAlert={handleCompleteBankAlert}
            onDismissAlert={(alertId) =>
              setPendingAlerts((prev) => prev.filter((item) => item.id !== alertId))
            }
            onTriggerUndo={handleTriggerUndo}
          />
        ) : (
          <>
            {activeTab === 'overview' && (
              <div className="space-y-8">
                {/* 4-column KPI strip */}
                <section className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
                  <div className="rounded-xl bg-white border border-slate-200 p-5">
                    <div className="flex items-center justify-between gap-2">
                      <p className="text-xs font-medium text-slate-500">{t.netWorth}</p>
                      <InfoTip text={t.infoNetWorth} />
                    </div>
                    <p className="text-2xl font-bold text-slate-900 font-mono tabular-nums mt-2">
                      {formatMoney(metrics.netWorth, currency, locale)}
                    </p>
                    <p className="text-xs text-slate-500 mt-1">
                      {t.totalAssets} − {t.totalLiabilities}
                    </p>
                  </div>

                  <div className="rounded-xl bg-white border border-slate-200 p-5">
                    <p className="text-xs font-medium text-slate-500">{t.totalAssets}</p>
                    <p className="text-2xl font-bold text-emerald-700 font-mono tabular-nums mt-2">
                      {formatMoney(metrics.totalAssets, currency, locale)}
                    </p>
                    <p className="text-xs text-slate-500 mt-1">
                      {assetAccounts.length} {t.assetsSection}
                    </p>
                  </div>

                  <div className="rounded-xl bg-white border border-slate-200 p-5">
                    <p className="text-xs font-medium text-slate-500">{t.totalLiabilities}</p>
                    <p className="text-2xl font-bold text-red-600 font-mono tabular-nums mt-2">
                      {formatMoney(metrics.totalLiabilities, currency, locale)}
                    </p>
                    <p className="text-xs text-slate-500 mt-1">
                      {liabilityAccounts.length} {t.liabilitiesSection}
                    </p>
                  </div>

                  <div className="rounded-xl bg-white border border-slate-200 p-5">
                    <div className="flex items-center justify-between gap-2">
                      <p className="text-xs font-medium text-slate-500">{t.netDebtPosition}</p>
                      <InfoTip text={t.infoLoans} />
                    </div>
                    <p className="text-2xl font-bold text-[#0F4C5C] font-mono tabular-nums mt-2">
                      {formatMoney(metrics.netDebt, currency, locale)}
                    </p>
                    <p className="text-xs text-slate-500 mt-1 font-mono tabular-nums">
                      {t.receivables}: {formatMoney(metrics.totalReceivables, currency, locale)} · {t.loansPayable}:{' '}
                      {formatMoney(metrics.totalPayables, currency, locale)}
                    </p>
                  </div>
                </section>

                {/* Cashflow + Recent Ledger Split */}
                <section className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
                  <div className="lg:col-span-5 space-y-6">
                    <div className="rounded-xl bg-white border border-slate-200 p-6">
                      <div className="flex items-center justify-between gap-2">
                        <h2 className="text-base font-semibold text-slate-900">{t.cashflowBreakdown}</h2>
                        <InfoTip text={t.infoCashflow} />
                      </div>
                      <div className="mt-4 space-y-3">
                        <div className="flex items-center justify-between text-sm">
                          <span className="text-slate-600">{t.income}</span>
                          <span className="font-mono tabular-nums font-semibold text-emerald-700">
                            {formatMoney(metrics.totalIncome, currency, locale)}
                          </span>
                        </div>
                        <div className="flex items-center justify-between text-sm">
                          <span className="text-slate-600">{t.expense}</span>
                          <span className="font-mono tabular-nums font-semibold text-red-600">
                            {formatMoney(metrics.totalExpense, currency, locale)}
                          </span>
                        </div>
                        <div className="h-2.5 w-full rounded-full bg-red-100 overflow-hidden mt-2">
                          <div
                            className="h-full bg-emerald-600 transition-all duration-300"
                            style={{ width: `${incomePct}%` }}
                          />
                        </div>
                      </div>
                    </div>

                    <div className="rounded-xl bg-white border border-slate-200 overflow-hidden">
                      <div className="px-6 py-4 border-b border-slate-200 flex items-center justify-between">
                        <h2 className="text-base font-semibold text-slate-900">{t.navAccounts}</h2>
                        <button
                          type="button"
                          onClick={() => setActiveTab('accounts')}
                          className="text-xs font-medium text-[#0F4C5C] hover:underline"
                        >
                          {t.all}
                        </button>
                      </div>
                      <div className="divide-y divide-slate-100">
                        {accounts.length === 0 ? (
                          <div className="px-6 py-6 text-xs text-slate-500">{t.emptyAccounts}</div>
                        ) : (
                          accounts.map((acc) => {
                            const liab = isLiabilityType(acc.type);
                            return (
                              <button
                                key={acc.id}
                                type="button"
                                onClick={() => setModalMode({ kind: 'account', existing: acc })}
                                className="w-full text-left px-6 py-3.5 flex items-center justify-between gap-4 hover:bg-slate-50/70 transition-colors"
                              >
                                <div className="min-w-0">
                                  <p className="text-sm font-medium text-slate-900 truncate">{acc.name}</p>
                                  <p className="text-xs text-slate-500 truncate">
                                    {liab ? t.liabilitiesSection : t.assetsSection}
                                    {acc.institution ? ` · ${acc.institution}` : ''}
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
                    </div>
                  </div>

                  <div className="lg:col-span-7 rounded-xl bg-white border border-slate-200 overflow-hidden">
                    <div className="px-6 py-4 border-b border-slate-200 flex items-center justify-between">
                      <h2 className="text-base font-semibold text-slate-900">{t.recentActivity}</h2>
                      <button
                        type="button"
                        onClick={() => setActiveTab('transactions')}
                        className="text-xs font-medium text-[#0F4C5C] hover:underline"
                      >
                        {t.all}
                      </button>
                    </div>
                    <div className="divide-y divide-slate-100">
                      {transactions.length === 0 ? (
                        <div className="px-6 py-8 text-center text-xs text-slate-500">
                          {t.emptyTransactions}
                        </div>
                      ) : (
                        transactions.slice(0, appConfig.recentTxLimit).map((tx) => {
                          const fromAcc = accountById.get(tx.accountId)?.name ?? '';
                          const toAcc = tx.toAccountId
                            ? accountById.get(tx.toAccountId)?.name ?? ''
                            : '';
                          return (
                            <div
                              key={tx.id}
                              className="px-6 py-3.5 flex items-center justify-between gap-4 hover:bg-slate-50/70 transition-colors"
                            >
                              <button
                                type="button"
                                onClick={() => setModalMode({ kind: 'transaction', existing: tx })}
                                className="flex items-center gap-3 min-w-0 flex-1 text-left"
                              >
                                <span className="w-8 h-8 rounded-lg bg-slate-100 flex items-center justify-center shrink-0 text-slate-700">
                                  {tx.type === 'INCOME' ? (
                                    <ArrowDownLeft className="w-4 h-4 text-emerald-700" />
                                  ) : tx.type === 'EXPENSE' ? (
                                    <ArrowUpRight className="w-4 h-4 text-red-600" />
                                  ) : (
                                    <ArrowLeftRight className="w-4 h-4 text-sky-700" />
                                  )}
                                </span>
                                <div className="min-w-0">
                                  <p className="text-sm font-medium text-slate-900 truncate">
                                    {tx.category}
                                  </p>
                                  <p className="text-xs text-slate-500 truncate">
                                    {tx.type === 'INCOME'
                                      ? t.income
                                      : tx.type === 'EXPENSE'
                                        ? t.expense
                                        : t.transfer}{' '}
                                    · {tx.type === 'TRANSFER' ? `${fromAcc} → ${toAcc}` : fromAcc} ·{' '}
                                    {formatDateTime(tx.occurredAtEpochMs, locale)}
                                  </p>
                                </div>
                              </button>
                              <div className="flex items-center gap-2 shrink-0">
                                <span
                                  className={`text-sm font-mono tabular-nums font-semibold ${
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
                                <button
                                  type="button"
                                  onClick={() => setModalMode({ kind: 'transaction', existing: tx })}
                                  title={t.editLabel}
                                  aria-label={t.editLabel}
                                  className="p-1.5 rounded-md text-slate-400 hover:text-[#0F4C5C] hover:bg-slate-100 transition-colors"
                                >
                                  <Pencil className="w-3.5 h-3.5" />
                                </button>
                              </div>
                            </div>
                          );
                        })
                      )}
                    </div>
                  </div>
                </section>
              </div>
            )}

            {activeTab === 'transactions' && (
              <div className="space-y-4">
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                  <div className="inline-flex items-center gap-1 p-1 bg-slate-200/70 rounded-lg self-start">
                    {(['ALL', 'EXPENSE', 'INCOME', 'TRANSFER'] as const).map((kind) => (
                      <button
                        key={kind}
                        type="button"
                        onClick={() => setTxFilter(kind)}
                        className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap ${
                          txFilter === kind
                            ? 'bg-white text-slate-900 shadow-xs'
                            : 'text-slate-600 hover:text-slate-900'
                        }`}
                      >
                        {kind === 'ALL'
                          ? t.all
                          : kind === 'EXPENSE'
                            ? t.expense
                            : kind === 'INCOME'
                              ? t.income
                              : t.transfer}
                      </button>
                    ))}
                  </div>

                  <div className="relative w-full sm:w-72">
                    <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                    <input
                      type="text"
                      value={searchQuery}
                      onChange={(e) => setSearchQuery(e.target.value)}
                      placeholder={t.searchPlaceholder}
                      className="w-full h-10 pl-9 pr-3 rounded-lg border border-slate-200 bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[#0F4C5C]"
                    />
                  </div>
                </div>

                <div className="rounded-xl bg-white border border-slate-200 overflow-hidden">
                  {filteredTransactions.length === 0 ? (
                    <div className="p-10 text-center space-y-3">
                      <p className="text-sm text-slate-600">{t.emptyTransactions}</p>
                      <button
                        type="button"
                        onClick={openTransactionCreateModal}
                        className="py-2 px-4 rounded-lg bg-[#0F4C5C] text-white text-sm font-medium hover:bg-[#0B3945]"
                      >
                        {t.newEntry}
                      </button>
                    </div>
                  ) : (
                    <div className="overflow-x-auto">
                      <table className="w-full text-left border-collapse">
                        <thead>
                          <tr className="border-b border-slate-200 bg-slate-50 text-xs font-medium text-slate-500">
                            <th className="py-3 px-4">{t.dateLabel}</th>
                            <th className="py-3 px-4">{t.categoryLabel}</th>
                            <th className="py-3 px-4">{t.accountLabel}</th>
                            <th className="py-3 px-4">{t.noteLabel}</th>
                            <th className="py-3 px-4 text-right">{t.amountLabel}</th>
                            <th className="py-3 px-4 w-24 text-right" />
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-slate-100 text-sm">
                          {filteredTransactions.map((tx) => {
                            const fromAcc = accountById.get(tx.accountId)?.name ?? '';
                            const toAcc = tx.toAccountId
                              ? accountById.get(tx.toAccountId)?.name ?? ''
                              : '';
                            return (
                              <tr key={tx.id} className="hover:bg-slate-50/70 transition-colors">
                                <td className="py-3 px-4 text-xs text-slate-500 whitespace-nowrap font-mono tabular-nums">
                                  {formatDateTime(tx.occurredAtEpochMs, locale)}
                                </td>
                                <td className="py-3 px-4 font-medium text-slate-900">
                                  <span>{tx.category}</span>
                                  <span className="text-xs text-slate-500 font-normal ml-2">
                                    ·{' '}
                                    {tx.type === 'INCOME'
                                      ? t.income
                                      : tx.type === 'EXPENSE'
                                        ? t.expense
                                        : t.transfer}
                                  </span>
                                </td>
                                <td className="py-3 px-4 text-slate-600 whitespace-nowrap">
                                  {tx.type === 'TRANSFER' ? `${fromAcc} → ${toAcc}` : fromAcc}
                                </td>
                                <td className="py-3 px-4 text-slate-500 max-w-xs truncate">
                                  {tx.note || '—'}
                                </td>
                                <td
                                  className={`py-3 px-4 text-right font-mono tabular-nums font-semibold whitespace-nowrap ${
                                    tx.type === 'INCOME'
                                      ? 'text-emerald-700'
                                      : tx.type === 'EXPENSE'
                                        ? 'text-red-600'
                                        : 'text-sky-700'
                                  }`}
                                >
                                  {tx.type === 'INCOME' ? '+' : tx.type === 'EXPENSE' ? '-' : ''}
                                  {formatMoney(tx.amountMinorUnits, currency, locale)}
                                </td>
                                <td className="py-3 px-2 text-right whitespace-nowrap">
                                  <button
                                    type="button"
                                    onClick={() => setModalMode({ kind: 'transaction', existing: tx })}
                                    title={t.editLabel}
                                    aria-label={t.editLabel}
                                    className="p-2 rounded-md text-slate-400 hover:text-[#0F4C5C] hover:bg-slate-100 transition-colors"
                                  >
                                    <Pencil className="w-4 h-4" />
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => handleDeleteTransaction(tx)}
                                    title={t.deleteLabel}
                                    aria-label={t.deleteLabel}
                                    className="p-2 rounded-md text-slate-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                                  >
                                    <Trash2 className="w-4 h-4" />
                                  </button>
                                </td>
                              </tr>
                            );
                          })}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>
              </div>
            )}

            {activeTab === 'accounts' && (
              <div className="space-y-6">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-4 text-sm text-slate-600">
                    <span>
                      {t.totalAssets}:{' '}
                      <strong className="font-mono tabular-nums text-emerald-700">
                        {formatMoney(metrics.totalAssets, currency, locale)}
                      </strong>
                    </span>
                    <span aria-hidden="true">·</span>
                    <span>
                      {t.totalLiabilities}:{' '}
                      <strong className="font-mono tabular-nums text-red-600">
                        {formatMoney(metrics.totalLiabilities, currency, locale)}
                      </strong>
                    </span>
                  </div>
                  <button
                    type="button"
                    onClick={() => setModalMode({ kind: 'account' })}
                    className="inline-flex items-center gap-1.5 py-2 px-4 rounded-lg border border-slate-200 bg-white text-sm font-medium text-slate-900 hover:bg-slate-50"
                  >
                    <Plus className="w-4 h-4" />
                    <span>{t.addAccount}</span>
                  </button>
                </div>

                <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
                  <div className="rounded-xl bg-white border border-slate-200 overflow-hidden">
                    <div className="px-6 py-4 border-b border-slate-200 flex items-center justify-between">
                      <h2 className="text-base font-semibold text-slate-900">{t.assetsSection}</h2>
                      <span className="text-sm font-mono tabular-nums font-semibold text-emerald-700">
                        {formatMoney(metrics.totalAssets, currency, locale)}
                      </span>
                    </div>
                    <div className="divide-y divide-slate-100">
                      {assetAccounts.length === 0 ? (
                        <div className="px-6 py-8 text-center text-xs text-slate-500">
                          {t.emptyAccounts}
                        </div>
                      ) : (
                        assetAccounts.map((acc) => (
                          <div key={acc.id} className="px-6 py-4 flex items-center justify-between gap-4">
                            <div className="min-w-0">
                              <p className="text-sm font-semibold text-slate-900">{acc.name}</p>
                              <p className="text-xs text-slate-500 mt-0.5">
                                {acc.type.replace('ASSET_', '')}
                                {acc.institution ? ` · ${acc.institution}` : ''}
                              </p>
                            </div>
                            <div className="flex items-center gap-2 shrink-0">
                              <span className="text-base font-mono tabular-nums font-semibold text-emerald-700 mr-1">
                                {formatMoney(acc.balanceMinorUnits, currency, locale)}
                              </span>
                              <button
                                type="button"
                                onClick={() => setModalMode({ kind: 'account', existing: acc })}
                                title={t.editLabel}
                                aria-label={t.editLabel}
                                className="p-1.5 rounded-md text-slate-400 hover:text-[#0F4C5C] hover:bg-slate-100 transition-colors"
                              >
                                <Pencil className="w-4 h-4" />
                              </button>
                              <button
                                type="button"
                                onClick={() => handleDeleteAccount(acc)}
                                title={t.deleteLabel}
                                aria-label={t.deleteLabel}
                                className="p-1.5 rounded-md text-slate-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                              >
                                <Trash2 className="w-4 h-4" />
                              </button>
                            </div>
                          </div>
                        ))
                      )}
                    </div>
                  </div>

                  <div className="rounded-xl bg-white border border-slate-200 overflow-hidden">
                    <div className="px-6 py-4 border-b border-slate-200 flex items-center justify-between">
                      <h2 className="text-base font-semibold text-slate-900">
                        {t.liabilitiesSection}
                      </h2>
                      <span className="text-sm font-mono tabular-nums font-semibold text-red-600">
                        {formatMoney(metrics.totalLiabilities, currency, locale)}
                      </span>
                    </div>
                    <div className="divide-y divide-slate-100">
                      {liabilityAccounts.length === 0 ? (
                        <div className="px-6 py-8 text-center text-xs text-slate-500">
                          {t.emptyAccounts}
                        </div>
                      ) : (
                        liabilityAccounts.map((acc) => (
                          <div key={acc.id} className="px-6 py-4 flex items-center justify-between gap-4">
                            <div className="min-w-0">
                              <p className="text-sm font-semibold text-slate-900">{acc.name}</p>
                              <p className="text-xs text-slate-500 mt-0.5">
                                {acc.type.replace('LIABILITY_', '').replace('_', ' ')}
                                {acc.institution ? ` · ${acc.institution}` : ''}
                              </p>
                            </div>
                            <div className="flex items-center gap-2 shrink-0">
                              <span className="text-base font-mono tabular-nums font-semibold text-red-600 mr-1">
                                {formatMoney(acc.balanceMinorUnits, currency, locale)}
                              </span>
                              <button
                                type="button"
                                onClick={() => setModalMode({ kind: 'account', existing: acc })}
                                title={t.editLabel}
                                aria-label={t.editLabel}
                                className="p-1.5 rounded-md text-slate-400 hover:text-[#0F4C5C] hover:bg-slate-100 transition-colors"
                              >
                                <Pencil className="w-4 h-4" />
                              </button>
                              <button
                                type="button"
                                onClick={() => handleDeleteAccount(acc)}
                                title={t.deleteLabel}
                                aria-label={t.deleteLabel}
                                className="p-1.5 rounded-md text-slate-400 hover:text-red-600 hover:bg-red-50 transition-colors"
                              >
                                <Trash2 className="w-4 h-4" />
                              </button>
                            </div>
                          </div>
                        ))
                      )}
                    </div>
                  </div>
                </div>
              </div>
            )}

            {activeTab === 'loans' && (
              <div className="space-y-5">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div className="inline-flex items-center gap-1 p-1 bg-slate-200/70 rounded-lg">
                    {(['ALL', 'RECEIVABLE', 'LOAN_PAYABLE'] as const).map((dir) => (
                      <button
                        key={dir}
                        type="button"
                        onClick={() => setDebtFilter(dir)}
                        className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap ${
                          debtFilter === dir
                            ? 'bg-white text-slate-900 shadow-xs'
                            : 'text-slate-600 hover:text-slate-900'
                        }`}
                      >
                        {dir === 'ALL'
                          ? t.all
                          : dir === 'RECEIVABLE'
                            ? t.receivables
                            : t.loansPayable}
                      </button>
                    ))}
                  </div>

                  <button
                    type="button"
                    onClick={() => setModalMode({ kind: 'loan' })}
                    className="inline-flex items-center gap-1.5 py-2 px-4 rounded-lg border border-slate-200 bg-white text-sm font-medium text-slate-900 hover:bg-slate-50"
                  >
                    <Plus className="w-4 h-4" />
                    <span>{t.addLoan}</span>
                  </button>
                </div>

                {filteredLoans.length === 0 ? (
                  <div className="rounded-xl bg-white border border-slate-200 p-10 text-center">
                    <p className="text-sm text-slate-600">{t.emptyLoans}</p>
                  </div>
                ) : (
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    {filteredLoans.map((loan) => {
                      const settled = loan.remainingMinorUnits <= 0 || loan.status === 'SETTLED';
                      const paidPct =
                        loan.principalMinorUnits > 0
                          ? Math.round(
                              ((loan.principalMinorUnits - loan.remainingMinorUnits) /
                                loan.principalMinorUnits) *
                                100
                            )
                          : 100;
                      const statusText =
                        loan.status === 'SETTLED'
                          ? t.settled
                          : loan.status === 'PARTIAL'
                            ? t.partial
                            : loan.status === 'OVERDUE'
                              ? t.overdue
                              : t.open;

                      return (
                        <div
                          key={loan.id}
                          className="rounded-xl bg-white border border-slate-200 p-5 flex flex-col justify-between gap-4"
                        >
                          <div className="space-y-2">
                            <div className="flex items-start justify-between gap-3">
                              <div>
                                <h3 className="text-base font-semibold text-slate-900">
                                  {loan.counterpartyName}
                                </h3>
                                <p className="text-xs text-slate-500 mt-0.5">
                                  {loan.direction === 'RECEIVABLE'
                                    ? t.receivableLabel
                                    : t.loanPayableLabel}{' '}
                                  · {statusText} · {(loan.interestRateBps / 100).toFixed(2)}% APR ·{' '}
                                  {t.duePrefix} {formatDate(loan.dueAtEpochMs, locale)}
                                </p>
                              </div>
                              <div className="text-right shrink-0">
                                <p
                                  className={`text-lg font-mono tabular-nums font-bold ${
                                    loan.direction === 'RECEIVABLE'
                                      ? 'text-[#0F4C5C]'
                                      : 'text-amber-700'
                                  }`}
                                >
                                  {formatMoney(loan.remainingMinorUnits, currency, locale)}
                                </p>
                                <p className="text-xs text-slate-500 font-mono tabular-nums">
                                  {t.remainingOf}{' '}
                                  {formatMoney(loan.principalMinorUnits, currency, locale)}
                                </p>
                              </div>
                            </div>

                            {loan.note && <p className="text-xs text-slate-600">{loan.note}</p>}

                            <div className="h-2 w-full rounded-full bg-slate-100 overflow-hidden">
                              <div
                                className={`h-full transition-all duration-300 ${
                                  settled ? 'bg-emerald-600' : 'bg-[#0F4C5C]'
                                }`}
                                style={{ width: `${paidPct}%` }}
                              />
                            </div>
                          </div>

                          <div className="pt-2 border-t border-slate-100 flex items-center justify-between gap-2">
                            <div className="flex items-center gap-1">
                              <button
                                type="button"
                                onClick={() => setModalMode({ kind: 'loan', existing: loan })}
                                title={t.editLabel}
                                aria-label={t.editLabel}
                                className="inline-flex items-center gap-1 py-1.5 px-2.5 rounded-md text-xs font-medium text-slate-600 hover:text-[#0F4C5C] hover:bg-slate-100 transition-colors"
                              >
                                <Pencil className="w-3.5 h-3.5" />
                                <span>{t.editLabel}</span>
                              </button>
                              <button
                                type="button"
                                onClick={() => handleDeleteLoan(loan)}
                                title={t.deleteLabel}
                                aria-label={t.deleteLabel}
                                className="inline-flex items-center gap-1 py-1.5 px-2.5 rounded-md text-xs font-medium text-slate-500 hover:text-red-600 hover:bg-red-50 transition-colors"
                              >
                                <Trash2 className="w-3.5 h-3.5" />
                                <span>{t.deleteLabel}</span>
                              </button>
                            </div>
                            {!settled && (
                              <button
                                type="button"
                                onClick={() => setModalMode({ kind: 'repayment', loan })}
                                className="py-2 px-4 rounded-lg bg-[#E6F0F2] hover:bg-[#D5E6EA] text-xs font-medium text-[#0F4C5C] transition-colors whitespace-nowrap"
                              >
                                {t.recordPayment}
                              </button>
                            )}
                          </div>
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            )}

            {activeTab === 'android' && <AndroidSourceExplorer t={t} />}
          </>
        )}
      </main>

      {modalMode && (
        <EntryModal
          mode={modalMode}
          accounts={accounts}
          currency={currency}
          t={t}
          onClose={() => setModalMode(null)}
          onSubmitTransaction={handleSaveTransaction}
          onDeleteTransaction={handleDeleteTransaction}
          onSubmitAccount={handleSaveAccount}
          onDeleteAccount={handleDeleteAccount}
          onSubmitLoan={handleSaveLoan}
          onDeleteLoan={handleDeleteLoan}
          onSubmitRepayment={handleRecordRepayment}
        />
      )}

      {showBankSmsModal && (
        <BankSmsModal
          accounts={accounts}
          currency={currency}
          t={t}
          onClose={() => setShowBankSmsModal(false)}
          onNotifyParsed={handleNotifyParsed}
        />
      )}

      {showTrashModal && (
        <TrashModal
          items={trash}
          currency={currency}
          locale={locale}
          t={t}
          onClose={() => setShowTrashModal(false)}
          onRestore={handleRestoreFromTrash}
          onDeleteForever={handleDeleteForever}
          onEmptyTrash={handleEmptyTrash}
        />
      )}

      {!phonePreview && undoToast && (
        <div
          role="status"
          aria-live="polite"
          className="fixed bottom-6 left-1/2 -translate-x-1/2 z-50 flex items-center gap-4 px-4 py-3 rounded-xl bg-slate-900 text-white shadow-xl border border-slate-700 max-w-md w-[calc(100%-2rem)] justify-between"
        >
          <span className="text-xs font-medium truncate">
            {undoToast.label} ({undoToast.secondsLeft}s)
          </span>
          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={handleTriggerUndo}
              className="py-1 px-2.5 rounded-md bg-[#0F4C5C] hover:bg-[#136073] text-xs font-semibold text-white transition-colors whitespace-nowrap"
            >
              {t.undoLabel}
            </button>
            <button
              type="button"
              onClick={() => setUndoToast(null)}
              aria-label={t.dismissLabel}
              className="p-1 rounded text-slate-400 hover:text-white"
            >
              <X className="w-3.5 h-3.5" />
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

