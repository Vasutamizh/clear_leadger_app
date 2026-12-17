import {
  isLiabilityType,
  type Account,
  type CurrencyCode,
  type LedgerBackupPayload,
  type LedgerTransaction,
  type LoanReceivable,
  type SupportedLocale,
  type TransactionType,
  type TrashEntry,
} from '../types/ledger';
import { appConfig } from '../config/appConfig';
import { LOCALE_OPTIONS } from '../i18n/translations';

const CURRENCY_DECIMALS: Record<CurrencyCode, number> = {
  USD: 2,
  INR: 2,
  EUR: 2,
  GBP: 2,
  JPY: 0,
};

export function formatMoney(
  minorUnits: number,
  currency: CurrencyCode,
  locale: SupportedLocale
): string {
  const bcp47 = LOCALE_OPTIONS.find((l) => l.code === locale)?.bcp47 ?? 'en-US';
  const decimals = CURRENCY_DECIMALS[currency] ?? 2;
  const value = minorUnits / Math.pow(10, decimals);
  return new Intl.NumberFormat(bcp47, {
    style: 'currency',
    currency,
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  }).format(value);
}

export function formatDate(epochMs: number, locale: SupportedLocale): string {
  const bcp47 = LOCALE_OPTIONS.find((l) => l.code === locale)?.bcp47 ?? 'en-US';
  return new Intl.DateTimeFormat(bcp47, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
  }).format(new Date(epochMs));
}

export function formatDateTime(epochMs: number, locale: SupportedLocale): string {
  const bcp47 = LOCALE_OPTIONS.find((l) => l.code === locale)?.bcp47 ?? 'en-US';
  return new Intl.DateTimeFormat(bcp47, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(new Date(epochMs));
}

export function purgeExpiredTrash(trash: TrashEntry[], nowMs: number = Date.now()): TrashEntry[] {
  return trash.filter((item) => item.expiresAtEpochMs > nowMs);
}

export function daysLeftInTrash(expiresAtEpochMs: number, nowMs: number = Date.now()): number {
  const diff = expiresAtEpochMs - nowMs;
  if (diff <= 0) return 0;
  return Math.max(1, Math.ceil(diff / 86_400_000));
}

export function parseMajorToMinor(raw: string, currency: CurrencyCode): number {
  const cleaned = raw.replace(/,/g, '').trim();
  const parsed = Number.parseFloat(cleaned);
  if (!Number.isFinite(parsed) || parsed < 0) return 0;
  const decimals = CURRENCY_DECIMALS[currency] ?? 2;
  return Math.round(parsed * Math.pow(10, decimals));
}

export function applyTransactionToAccounts(
  accounts: Account[],
  tx: Omit<LedgerTransaction, 'id'>
): Account[] {
  return accounts.map((acc) => {
    const liability = isLiabilityType(acc.type);
    if (tx.type === 'EXPENSE' && acc.id === tx.accountId) {
      return {
        ...acc,
        balanceMinorUnits: acc.balanceMinorUnits + (liability ? tx.amountMinorUnits : -tx.amountMinorUnits),
      };
    }
    if (tx.type === 'INCOME' && acc.id === tx.accountId) {
      return {
        ...acc,
        balanceMinorUnits: acc.balanceMinorUnits + (liability ? -tx.amountMinorUnits : tx.amountMinorUnits),
      };
    }
    if (tx.type === 'TRANSFER') {
      if (acc.id === tx.accountId) {
        return {
          ...acc,
          balanceMinorUnits: acc.balanceMinorUnits + (liability ? tx.amountMinorUnits : -tx.amountMinorUnits),
        };
      }
      if (tx.toAccountId !== null && acc.id === tx.toAccountId) {
        return {
          ...acc,
          balanceMinorUnits: acc.balanceMinorUnits + (liability ? -tx.amountMinorUnits : tx.amountMinorUnits),
        };
      }
    }
    return acc;
  });
}

export function reverseTransactionFromAccounts(
  accounts: Account[],
  tx: LedgerTransaction
): Account[] {
  return accounts.map((acc) => {
    const liability = isLiabilityType(acc.type);
    if (tx.type === 'EXPENSE' && acc.id === tx.accountId) {
      return {
        ...acc,
        balanceMinorUnits: acc.balanceMinorUnits + (liability ? -tx.amountMinorUnits : tx.amountMinorUnits),
      };
    }
    if (tx.type === 'INCOME' && acc.id === tx.accountId) {
      return {
        ...acc,
        balanceMinorUnits: acc.balanceMinorUnits + (liability ? tx.amountMinorUnits : -tx.amountMinorUnits),
      };
    }
    if (tx.type === 'TRANSFER') {
      if (acc.id === tx.accountId) {
        return {
          ...acc,
          balanceMinorUnits: acc.balanceMinorUnits + (liability ? -tx.amountMinorUnits : tx.amountMinorUnits),
        };
      }
      if (tx.toAccountId !== null && acc.id === tx.toAccountId) {
        return {
          ...acc,
          balanceMinorUnits: acc.balanceMinorUnits + (liability ? tx.amountMinorUnits : -tx.amountMinorUnits),
        };
      }
    }
    return acc;
  });
}

function escapeCsv(val: string): string {
  if (val.includes(',') || val.includes('"') || val.includes('\n')) {
    return `"${val.replace(/"/g, '""')}"`;
  }
  return val;
}

function splitCsvLine(line: string): string[] {
  const result: string[] = [];
  let current = '';
  let inQuotes = false;
  for (let i = 0; i < line.length; i++) {
    const c = line[i];
    if (c === '"') {
      if (inQuotes && line[i + 1] === '"') {
        current += '"';
        i++;
      } else {
        inQuotes = !inQuotes;
      }
    } else if (c === ',' && !inQuotes) {
      result.push(current);
      current = '';
    } else {
      current += c;
    }
  }
  result.push(current);
  return result;
}

export function exportTransactionsToCsv(
  transactions: LedgerTransaction[],
  accounts: Account[]
): string {
  const byId = new Map(accounts.map((a) => [a.id, a.name]));
  const header = 'id,type,amountMinorUnits,accountName,toAccountName,category,note,occurredAtIso';
  const rows = transactions.map((tx) => {
    const fromName = byId.get(tx.accountId) ?? '';
    const toName = tx.toAccountId !== null ? (byId.get(tx.toAccountId) ?? '') : '';
    return [
      tx.id,
      escapeCsv(tx.type),
      tx.amountMinorUnits,
      escapeCsv(fromName),
      escapeCsv(toName),
      escapeCsv(tx.category),
      escapeCsv(tx.note),
      escapeCsv(new Date(tx.occurredAtEpochMs).toISOString()),
    ].join(',');
  });
  return [header, ...rows].join('\n');
}

export function parseCsvTransactions(
  csvText: string,
  accounts: Account[]
): Omit<LedgerTransaction, 'id'>[] {
  const byName = new Map(accounts.map((a) => [a.name.trim().toLowerCase(), a.id]));
  const fallbackId = accounts[0]?.id;
  if (!fallbackId) return [];

  const lines = csvText.split(/\r?\n/).filter((l) => l.trim().length > 0);
  const parsed: Omit<LedgerTransaction, 'id'>[] = [];
  for (let i = 1; i < lines.length; i++) {
    const cols = splitCsvLine(lines[i]);
    if (cols.length < 7) continue;
    const rawType = cols[1].trim().toUpperCase();
    const type: TransactionType =
      rawType === 'INCOME' || rawType === 'TRANSFER' ? rawType : 'EXPENSE';
    const amountMinorUnits = Number.parseInt(cols[2].trim(), 10);
    if (!Number.isFinite(amountMinorUnits) || amountMinorUnits <= 0) continue;

    const fromId = byName.get(cols[3].trim().toLowerCase()) ?? fallbackId;
    const toName = cols[4].trim().toLowerCase();
    const toAccountId = toName ? (byName.get(toName) ?? null) : null;
    const category = cols[5].trim() || 'Imported';
    const note = cols[6].trim();
    const isoRaw = cols[7]?.trim();
    const occurredAtEpochMs = isoRaw ? Date.parse(isoRaw) || Date.now() : Date.now();

    parsed.push({
      type,
      amountMinorUnits,
      accountId: fromId,
      toAccountId: type === 'TRANSFER' ? toAccountId : null,
      category,
      note,
      occurredAtEpochMs,
    });
  }
  return parsed;
}

export function createInitialLedgerState(): {
  accounts: Account[];
  transactions: LedgerTransaction[];
  loans: LoanReceivable[];
} {
  if (!appConfig.seedDemoData) {
    return { accounts: [], transactions: [], loans: [] };
  }
  const now = Date.now();
  const day = 86_400_000;
  const currency = appConfig.defaultCurrency;
  const accounts: Account[] = [
    {
      id: 1,
      name: 'Primary Checking',
      type: 'ASSET_BANK',
      currencyCode: currency,
      balanceMinorUnits: 485_000,
      institution: 'First National Bank',
      createdAtEpochMs: now - 60 * day,
    },
    {
      id: 2,
      name: 'Wallet Cash',
      type: 'ASSET_CASH',
      currencyCode: currency,
      balanceMinorUnits: 32_500,
      institution: 'Physical Wallet',
      createdAtEpochMs: now - 60 * day,
    },
    {
      id: 3,
      name: 'High-Yield Reserve',
      type: 'ASSET_INVESTMENT',
      currencyCode: currency,
      balanceMinorUnits: 1_650_000,
      institution: 'Treasury Savings',
      createdAtEpochMs: now - 60 * day,
    },
    {
      id: 4,
      name: 'Sapphire Credit Card',
      type: 'LIABILITY_CREDIT_CARD',
      currencyCode: currency,
      balanceMinorUnits: 94_000,
      institution: 'Chase Card',
      createdAtEpochMs: now - 60 * day,
    },
  ];

  const transactions: LedgerTransaction[] = [
    {
      id: 101,
      type: 'TRANSFER',
      amountMinorUnits: 100_000,
      accountId: 1,
      toAccountId: 3,
      category: 'Reserve Transfer',
      note: 'Automated monthly savings allocation',
      occurredAtEpochMs: now,
    },
    {
      id: 102,
      type: 'TRANSFER',
      amountMinorUnits: 60_000,
      accountId: 1,
      toAccountId: 4,
      category: 'Card Payoff',
      note: 'Statement balance payment',
      occurredAtEpochMs: now - 1 * day,
    },
    {
      id: 103,
      type: 'EXPENSE',
      amountMinorUnits: 4_200,
      accountId: 2,
      toAccountId: null,
      category: 'Dining',
      note: 'Client working lunch',
      occurredAtEpochMs: now - 1 * day,
    },
    {
      id: 104,
      type: 'EXPENSE',
      amountMinorUnits: 12_850,
      accountId: 4,
      toAccountId: null,
      category: 'Groceries',
      note: 'Weekly fresh market supply',
      occurredAtEpochMs: now - 2 * day,
    },
    {
      id: 105,
      type: 'INCOME',
      amountMinorUnits: 420_000,
      accountId: 1,
      toAccountId: null,
      category: 'Salary',
      note: 'Monthly payroll deposit',
      occurredAtEpochMs: now - 5 * day,
    },
  ];

  const loans: LoanReceivable[] = [
    {
      id: 201,
      direction: 'RECEIVABLE',
      counterpartyName: 'Arjun Mehta',
      principalMinorUnits: 150_000,
      remainingMinorUnits: 75_000,
      interestRateBps: 0,
      dueAtEpochMs: now + 12 * day,
      linkedAccountId: 1,
      status: 'PARTIAL',
      note: 'Shared studio equipment advance',
      createdAtEpochMs: now - 18 * day,
    },
    {
      id: 202,
      direction: 'LOAN_PAYABLE',
      counterpartyName: 'Civic Credit Auto Loan',
      principalMinorUnits: 1_200_000,
      remainingMinorUnits: 840_000,
      interestRateBps: 525,
      dueAtEpochMs: now + 24 * day,
      linkedAccountId: 1,
      status: 'PARTIAL',
      note: '36-month vehicle financing',
      createdAtEpochMs: now - 90 * day,
    },
    {
      id: 203,
      direction: 'RECEIVABLE',
      counterpartyName: 'Elena Rostova',
      principalMinorUnits: 48_000,
      remainingMinorUnits: 48_000,
      interestRateBps: 0,
      dueAtEpochMs: now - 3 * day,
      linkedAccountId: 1,
      status: 'OVERDUE',
      note: 'Conference travel split',
      createdAtEpochMs: now - 33 * day,
    },
  ];

  return { accounts, transactions, loans };
}

export function buildBackupJson(
  accounts: Account[],
  transactions: LedgerTransaction[],
  loansAndReceivables: LoanReceivable[],
  trash: TrashEntry[] = []
): string {
  const payload: LedgerBackupPayload = {
    schemaVersion: appConfig.backupSchemaVersion,
    exportedAtEpochMs: Date.now(),
    accounts,
    transactions,
    loansAndReceivables,
    trash,
  };
  return JSON.stringify(payload, null, 2);
}
