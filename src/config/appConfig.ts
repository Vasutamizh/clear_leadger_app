import type { CurrencyCode, SupportedLocale } from '../types/ledger';

const VALID_LOCALES: SupportedLocale[] = ['en', 'es', 'ta', 'hi', 'fr'];
const VALID_CURRENCIES: CurrencyCode[] = ['USD', 'INR', 'EUR', 'GBP', 'JPY'];

function readString(key: string, fallback: string): string {
  const raw = import.meta.env[key];
  return typeof raw === 'string' && raw.trim().length > 0 ? raw.trim() : fallback;
}

function readInt(key: string, fallback: number): number {
  const raw = import.meta.env[key];
  const parsed = typeof raw === 'string' ? Number.parseInt(raw, 10) : Number.NaN;
  return Number.isFinite(parsed) && parsed > 0 ? parsed : fallback;
}

function readBool(key: string, fallback: boolean): boolean {
  const raw = import.meta.env[key];
  if (typeof raw !== 'string') return fallback;
  return raw.trim().toLowerCase() === 'true';
}

function parseLocale(raw: string): SupportedLocale {
  return VALID_LOCALES.includes(raw as SupportedLocale) ? (raw as SupportedLocale) : 'en';
}

function parseCurrency(raw: string): CurrencyCode {
  return VALID_CURRENCIES.includes(raw as CurrencyCode) ? (raw as CurrencyCode) : 'USD';
}

function parseCurrencyList(raw: string): CurrencyCode[] {
  const parsed = raw
    .split(',')
    .map((s) => s.trim().toUpperCase())
    .filter((s): s is CurrencyCode => VALID_CURRENCIES.includes(s as CurrencyCode));
  return parsed.length > 0 ? parsed : VALID_CURRENCIES;
}

export const appConfig = {
  appName: readString('VITE_APP_NAME', 'ClearLedger'),
  storageKey: readString('VITE_STORAGE_KEY', 'clearledger_workspace_v1'),
  defaultLocale: parseLocale(readString('VITE_DEFAULT_LOCALE', 'en')),
  defaultCurrency: parseCurrency(readString('VITE_DEFAULT_CURRENCY', 'USD')),
  supportedCurrencies: parseCurrencyList(
    readString('VITE_SUPPORTED_CURRENCIES', 'USD,INR,EUR,GBP,JPY')
  ),
  seedDemoData: readBool('VITE_SEED_DEMO_DATA', true),
  defaultLoanDueDays: readInt('VITE_DEFAULT_LOAN_DUE_DAYS', 30),
  recentTxLimit: readInt('VITE_RECENT_TX_LIMIT', 7),
  backupSchemaVersion: readInt('VITE_BACKUP_SCHEMA_VERSION', 1),
  exportCsvFilename: readString('VITE_EXPORT_CSV_FILENAME', 'clearledger-transactions.csv'),
  exportJsonFilename: readString('VITE_EXPORT_JSON_FILENAME', 'clearledger-backup.json'),
  androidZipFilename: readString('VITE_ANDROID_ZIP_FILENAME', 'ClearLedger-Android-Java17.zip'),
  trashRetentionDays: readInt('VITE_TRASH_RETENTION_DAYS', 30),
  undoTimeoutSeconds: readInt('VITE_UNDO_TIMEOUT_SECONDS', 6),
  supportedBanks: readString(
    'VITE_SUPPORTED_BANKS',
    'HDFC,City Union Bank,CUB,SBI,ICICI,Axis,Kotak'
  )
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean),
};

