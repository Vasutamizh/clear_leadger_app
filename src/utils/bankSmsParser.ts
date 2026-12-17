import type { Account, CurrencyCode, ParsedBankMessage, TransactionType } from '../types/ledger';

export interface BankSmsSample {
  id: string;
  label: string;
  sender: string;
  body: string;
}

export const INDIAN_BANK_SMS_SAMPLES: BankSmsSample[] = [
  {
    id: 'hdfc_upi_debit',
    label: 'HDFC UPI Debit',
    sender: 'AD-HDFCBK',
    body: 'Amt Sent Rs.1,450.00 From HDFC Bank A/C *4821 To Swiggy Instamart On 17-12-2026 08:15 Ref 634120984512',
  },
  {
    id: 'cub_imps_transfer',
    label: 'City Union Bank Transfer',
    sender: 'VK-CUBANK',
    body: 'CUB: Your A/c XXXXXX3109 debited by Rs.5,000.00 on 17/12/2026 09:20:10 towards Fund Transfer IMPS Ref 88214011. Bal Rs.62,150.00',
  },
  {
    id: 'hdfc_credit',
    label: 'HDFC NEFT Credit',
    sender: 'VM-HDFCBK',
    body: 'HDFC Bank: Credit Alert! INR 45,000.00 credited to A/c XX4821 on 15-12-2026 10:05 via NEFT Ref HDFCN092184.',
  },
  {
    id: 'cub_debit_upi',
    label: 'City Union Bank UPI Spend',
    sender: 'JD-CUBSMS',
    body: 'City Union Bank: Rs.840.00 debited from A/c **3109 on 16-12-2026 19:42 at Apollo Pharmacy UPI Ref 41928374.',
  },
];

const MONTHS: Record<string, number> = {
  jan: 0,
  feb: 1,
  mar: 2,
  apr: 3,
  may: 4,
  jun: 5,
  jul: 6,
  aug: 7,
  sep: 8,
  oct: 9,
  nov: 10,
  dec: 11,
};

function detectBankName(sender: string, body: string): string {
  const combined = `${sender} ${body}`.toLowerCase();
  if (combined.includes('hdfc')) return 'HDFC Bank';
  if (combined.includes('city union') || combined.includes('cubank') || combined.includes('cubsms') || /\bcub\b/.test(combined)) {
    return 'City Union Bank';
  }
  if (combined.includes('icici')) return 'ICICI Bank';
  if (combined.includes('sbi') || combined.includes('state bank')) return 'SBI';
  if (combined.includes('axis')) return 'Axis Bank';
  if (combined.includes('kotak')) return 'Kotak Mahindra Bank';
  if (combined.includes('upi')) return 'UPI Alert';
  return sender.trim() || 'Bank Alert';
}

function parseTimestamp(body: string): number {
  const now = new Date();
  let year = now.getFullYear();
  let month = now.getMonth();
  let day = now.getDate();
  let hour = now.getHours();
  let minute = now.getMinutes();

  // YYYY-MM-DD
  const isoDate = body.match(/\b(20\d{2})[-/](\d{1,2})[-/](\d{1,2})\b/);
  // DD-MM-YYYY or DD/MM/YY
  const dmyDate = body.match(/\b(\d{1,2})[-/](\d{1,2})[-/](\d{2,4})\b/);
  // DD-MMM-YY or DD-MMM-YYYY
  const dMonY = body.match(/\b(\d{1,2})[-\s](Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[-\s](\d{2,4})\b/i);

  if (isoDate) {
    year = Number.parseInt(isoDate[1], 10);
    month = Number.parseInt(isoDate[2], 10) - 1;
    day = Number.parseInt(isoDate[3], 10);
  } else if (dMonY) {
    day = Number.parseInt(dMonY[1], 10);
    month = MONTHS[dMonY[2].toLowerCase()] ?? month;
    const rawY = Number.parseInt(dMonY[3], 10);
    year = rawY < 100 ? 2000 + rawY : rawY;
  } else if (dmyDate) {
    day = Number.parseInt(dmyDate[1], 10);
    month = Number.parseInt(dmyDate[2], 10) - 1;
    const rawY = Number.parseInt(dmyDate[3], 10);
    year = rawY < 100 ? 2000 + rawY : rawY;
  }

  const timeMatch = body.match(/\b(\d{1,2}):(\d{2})(?::(\d{2}))?\s*(AM|PM)?\b/i);
  if (timeMatch) {
    hour = Number.parseInt(timeMatch[1], 10);
    minute = Number.parseInt(timeMatch[2], 10);
    const ampm = timeMatch[4]?.toUpperCase();
    if (ampm === 'PM' && hour < 12) hour += 12;
    if (ampm === 'AM' && hour === 12) hour = 0;
  }

  const parsed = new Date(year, Math.max(0, Math.min(11, month)), Math.max(1, Math.min(31, day)), hour, minute, 0, 0);
  return Number.isNaN(parsed.getTime()) ? Date.now() : parsed.getTime();
}

export function parseIndianBankSms(
  sender: string,
  rawText: string,
  accounts: Account[],
  fallbackCurrency: CurrencyCode = 'INR'
): ParsedBankMessage | null {
  const body = rawText.trim();
  if (!body) return null;

  // Match currency prefix and numeric value (ignoring trailing Avl Bal if primary debit/credit comes first)
  const amountRegex = /(?:rs\.?|inr|₹|\$|€|£)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)/i;
  const amountMatch = body.match(amountRegex);
  if (!amountMatch) return null;

  const numericStr = amountMatch[1].replace(/,/g, '');
  const major = Number.parseFloat(numericStr);
  if (!Number.isFinite(major) || major <= 0) return null;

  const prefix = amountMatch[0].toLowerCase();
  let detectedCurrency: CurrencyCode = fallbackCurrency;
  if (prefix.includes('rs') || prefix.includes('inr') || prefix.includes('₹')) {
    detectedCurrency = 'INR';
  } else if (prefix.includes('$')) {
    detectedCurrency = 'USD';
  } else if (prefix.includes('€')) {
    detectedCurrency = 'EUR';
  } else if (prefix.includes('£')) {
    detectedCurrency = 'GBP';
  }

  const decimals = detectedCurrency === 'JPY' ? 0 : 2;
  const amountMinorUnits = Math.round(major * Math.pow(10, decimals));

  const lower = body.toLowerCase();
  let type: TransactionType = 'EXPENSE';
  if (
    lower.includes('fund transfer') ||
    lower.includes('self transfer') ||
    lower.includes('transferred to a/c') ||
    lower.includes('card payment') ||
    lower.includes('imps transfer') ||
    lower.includes('neft transfer')
  ) {
    type = accounts.length >= 2 ? 'TRANSFER' : 'EXPENSE';
  } else if (
    lower.includes('credited') ||
    lower.includes('credit alert') ||
    lower.includes('deposited') ||
    lower.includes('received') ||
    lower.includes('refund')
  ) {
    type = 'INCOME';
  } else if (
    lower.includes('debited') ||
    lower.includes('amt sent') ||
    lower.includes('spent') ||
    lower.includes('paid') ||
    lower.includes('withdrawn') ||
    lower.includes('purchase')
  ) {
    type = 'EXPENSE';
  }

  const bankName = detectBankName(sender, body);
  const accHintMatch = body.match(/(?:a\/c|ac|acct|card)[\s:#*]*(?:x+|\*+)?(\d{3,6})/i) ?? body.match(/(?:xx|\*\*)(\d{3,6})/i);
  const accountHint = accHintMatch ? accHintMatch[1] : '';

  const refMatch = body.match(/(?:ref(?:\s*no)?|utr)[:\s.#-]*([A-Za-z0-9]+)/i);
  const reference = refMatch ? refMatch[1] : '';

  const counterpartyMatch =
    body.match(/(?:to|at|towards)\s+([A-Za-z0-9@._\-\s]{2,32}?)(?=\s+(?:on|via|ref|bal|avl|info|upi)\b|$|\.)/i) ??
    body.match(/info:\s*([^.\n]+)/i);
  const counterparty = counterpartyMatch ? counterpartyMatch[1].trim() : '';

  // Match user accounts by masked digits or bank institution/name
  const bankKeyword = bankName.split(' ')[0].toLowerCase();
  const matchedFrom =
    accounts.find((a) => accountHint && (a.name.includes(accountHint) || a.institution.includes(accountHint))) ??
    accounts.find((a) => a.institution.toLowerCase().includes(bankKeyword) || a.name.toLowerCase().includes(bankKeyword)) ??
    accounts[0] ??
    null;

  const matchedTo =
    type === 'TRANSFER'
      ? accounts.find((a) => a.id !== matchedFrom?.id) ?? null
      : null;

  const category =
    type === 'TRANSFER'
      ? 'Bank Transfer'
      : type === 'INCOME'
        ? 'Bank Credit'
        : counterparty
          ? counterparty.split(/[/@]/)[0].trim()
          : 'Bank Expense';

  return {
    id: `sms_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
    sender: sender.trim() || bankName,
    rawText: body,
    bankName,
    type,
    amountMinorUnits,
    currencyCode: detectedCurrency,
    accountHint: accountHint ? `**${accountHint}` : '',
    toAccountHint: matchedTo?.name ?? '',
    matchedAccountId: matchedFrom?.id ?? null,
    matchedToAccountId: matchedTo?.id ?? null,
    counterparty,
    reference,
    category,
    occurredAtEpochMs: parseTimestamp(body),
    receivedAtEpochMs: Date.now(),
  };
}
