export type AccountType =
  | 'ASSET_CASH'
  | 'ASSET_BANK'
  | 'ASSET_INVESTMENT'
  | 'LIABILITY_CREDIT_CARD'
  | 'LIABILITY_LOAN';

export type TransactionType = 'EXPENSE' | 'INCOME' | 'TRANSFER';

export type DebtDirection = 'RECEIVABLE' | 'LOAN_PAYABLE';

export type DebtStatus = 'OPEN' | 'PARTIAL' | 'SETTLED' | 'OVERDUE';

export type SupportedLocale = 'en' | 'es' | 'ta' | 'hi' | 'fr';

export type CurrencyCode = 'USD' | 'INR' | 'EUR' | 'GBP' | 'JPY';

export interface Account {
  id: number;
  name: string;
  type: AccountType;
  currencyCode: CurrencyCode;
  balanceMinorUnits: number;
  institution: string;
  createdAtEpochMs: number;
}

export interface LedgerTransaction {
  id: number;
  type: TransactionType;
  amountMinorUnits: number;
  accountId: number;
  toAccountId: number | null;
  category: string;
  note: string;
  occurredAtEpochMs: number;
}

export interface LoanReceivable {
  id: number;
  direction: DebtDirection;
  counterpartyName: string;
  principalMinorUnits: number;
  remainingMinorUnits: number;
  interestRateBps: number;
  dueAtEpochMs: number;
  linkedAccountId: number;
  status: DebtStatus;
  note: string;
  createdAtEpochMs: number;
}

export type TrashEntityType = 'TRANSACTION' | 'ACCOUNT' | 'LOAN';

export type TrashEntry =
  | {
      id: string;
      entityType: 'TRANSACTION';
      title: string;
      subtitle: string;
      amountMinorUnits: number;
      deletedAtEpochMs: number;
      expiresAtEpochMs: number;
      payload: LedgerTransaction;
    }
  | {
      id: string;
      entityType: 'ACCOUNT';
      title: string;
      subtitle: string;
      amountMinorUnits: number;
      deletedAtEpochMs: number;
      expiresAtEpochMs: number;
      payload: {
        account: Account;
        linkedTransactions: LedgerTransaction[];
      };
    }
  | {
      id: string;
      entityType: 'LOAN';
      title: string;
      subtitle: string;
      amountMinorUnits: number;
      deletedAtEpochMs: number;
      expiresAtEpochMs: number;
      payload: LoanReceivable;
    };

export interface ParsedBankMessage {
  id: string;
  sender: string;
  rawText: string;
  bankName: string;
  type: TransactionType;
  amountMinorUnits: number;
  currencyCode: CurrencyCode;
  accountHint: string;
  toAccountHint: string;
  matchedAccountId: number | null;
  matchedToAccountId: number | null;
  counterparty: string;
  reference: string;
  category: string;
  occurredAtEpochMs: number;
  receivedAtEpochMs: number;
}

export interface LedgerBackupPayload {
  schemaVersion: number;
  exportedAtEpochMs: number;
  accounts: Account[];
  transactions: LedgerTransaction[];
  loansAndReceivables: LoanReceivable[];
  trash?: TrashEntry[];
}

export function isLiabilityType(type: AccountType): boolean {
  return type === 'LIABILITY_CREDIT_CARD' || type === 'LIABILITY_LOAN';
}

