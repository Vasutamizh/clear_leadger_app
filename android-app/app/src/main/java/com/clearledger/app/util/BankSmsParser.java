package com.clearledger.app.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.clearledger.app.model.TransactionType;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses Indian bank transaction SMS messages (HDFC Bank, City Union Bank / CUB,
 * SBI, ICICI, Axis, Kotak, and UPI alerts) locally on-device.
 */
public final class BankSmsParser {

    public record ParsedBankAlert(
            @NonNull TransactionType type,
            long amountMinorUnits,
            @NonNull String currencyCode,
            @NonNull String bankName,
            @NonNull String accountHint,
            @NonNull String counterparty,
            @NonNull String reference,
            @NonNull String category,
            @NonNull String note,
            long occurredAtEpochMs
    ) {}

    private static final Pattern AMOUNT_PATTERN = Pattern.compile(
            "(?i)(?:rs\\.?|inr|₹|\\$|€|£)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)"
    );
    private static final Pattern ACC_HINT_PATTERN = Pattern.compile(
            "(?i)(?:a/c|ac|acct|card)[\\s:#*]*(?:x+|\\*+)?(\\d{3,6})|(?:xx|\\*\\*)(\\d{3,6})"
    );
    private static final Pattern REF_PATTERN = Pattern.compile(
            "(?i)(?:ref(?:\\s*no)?|utr)[:\\s.#-]*([A-Za-z0-9]+)"
    );
    private static final Pattern COUNTERPARTY_PATTERN = Pattern.compile(
            "(?i)(?:to|at|towards)\\s+([A-Za-z0-9@._\\-\\s]{2,32}?)(?=\\s+(?:on|via|ref|bal|avl|info|upi)\\b|$|\\.)"
    );
    private static final Pattern ISO_DATE_PATTERN = Pattern.compile("\\b(20\\d{2})[-/](\\d{1,2})[-/](\\d{1,2})\\b");
    private static final Pattern DMY_DATE_PATTERN = Pattern.compile("\\b(\\d{1,2})[-/](\\d{1,2})[-/](\\d{2,4})\\b");
    private static final Pattern D_MON_Y_PATTERN = Pattern.compile("(?i)\\b(\\d{1,2})[-\\s](jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[-\\s](\\d{2,4})\\b");
    private static final Pattern TIME_PATTERN = Pattern.compile("(?i)\\b(\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\s*(AM|PM)?\\b");

    private static final Map<String, Integer> MONTHS = new HashMap<>();

    static {
        MONTHS.put("jan", Calendar.JANUARY);
        MONTHS.put("feb", Calendar.FEBRUARY);
        MONTHS.put("mar", Calendar.MARCH);
        MONTHS.put("apr", Calendar.APRIL);
        MONTHS.put("may", Calendar.MAY);
        MONTHS.put("jun", Calendar.JUNE);
        MONTHS.put("jul", Calendar.JULY);
        MONTHS.put("aug", Calendar.AUGUST);
        MONTHS.put("sep", Calendar.SEPTEMBER);
        MONTHS.put("oct", Calendar.OCTOBER);
        MONTHS.put("nov", Calendar.NOVEMBER);
        MONTHS.put("dec", Calendar.DECEMBER);
    }

    private BankSmsParser() {}

    @Nullable
    public static ParsedBankAlert parse(
            @Nullable String sender,
            @Nullable String body,
            long receivedAtEpochMs,
            @NonNull String fallbackCurrency
    ) {
        if (body == null || body.isBlank()) return null;
        String trimmed = body.trim();

        Matcher amtMatcher = AMOUNT_PATTERN.matcher(trimmed);
        if (!amtMatcher.find()) return null;

        String rawMatch = amtMatcher.group(0).toLowerCase(Locale.ROOT);
        String numStr = amtMatcher.group(1);
        if (numStr == null) return null;

        double major;
        try {
            major = Double.parseDouble(numStr.replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
        if (major <= 0) return null;

        String currency = fallbackCurrency;
        if (rawMatch.contains("rs") || rawMatch.contains("inr") || rawMatch.contains("₹")) {
            currency = "INR";
        } else if (rawMatch.contains("$")) {
            currency = "USD";
        } else if (rawMatch.contains("€")) {
            currency = "EUR";
        } else if (rawMatch.contains("£")) {
            currency = "GBP";
        }

        long amountMinor = "JPY".equals(currency)
                ? Math.round(major)
                : Math.round(major * 100.0);

        String lower = trimmed.toLowerCase(Locale.ROOT);
        TransactionType type = TransactionType.EXPENSE;
        if (lower.contains("fund transfer")
                || lower.contains("self transfer")
                || lower.contains("transferred to a/c")
                || lower.contains("card payment")
                || lower.contains("imps transfer")
                || lower.contains("neft transfer")) {
            type = TransactionType.TRANSFER;
        } else if (lower.contains("credited")
                || lower.contains("credit alert")
                || lower.contains("deposited")
                || lower.contains("received")
                || lower.contains("refund")) {
            type = TransactionType.INCOME;
        }

        String safeSender = sender == null ? "" : sender.trim();
        String bankName = detectBankName(safeSender, lower);

        String accountHint = "";
        Matcher accMatcher = ACC_HINT_PATTERN.matcher(trimmed);
        if (accMatcher.find()) {
            String digits = accMatcher.group(1) != null ? accMatcher.group(1) : accMatcher.group(2);
            if (digits != null) accountHint = digits;
        }

        String reference = "";
        Matcher refMatcher = REF_PATTERN.matcher(trimmed);
        if (refMatcher.find() && refMatcher.group(1) != null) {
            reference = refMatcher.group(1).trim();
        }

        String counterparty = "";
        Matcher cpMatcher = COUNTERPARTY_PATTERN.matcher(trimmed);
        if (cpMatcher.find() && cpMatcher.group(1) != null) {
            counterparty = cpMatcher.group(1).trim();
        }

        String category = switch (type) {
            case TRANSFER -> "Bank Transfer";
            case INCOME -> "Bank Credit";
            case EXPENSE -> counterparty.isEmpty()
                    ? "Bank Expense"
                    : counterparty.split("[/@]")[0].trim();
        };

        StringBuilder noteSb = new StringBuilder(bankName);
        if (!accountHint.isEmpty()) noteSb.append(" **").append(accountHint);
        if (!counterparty.isEmpty()) noteSb.append(" · ").append(counterparty);
        if (!reference.isEmpty()) noteSb.append(" · Ref ").append(reference);

        long occurredAt = parseTimestamp(trimmed, receivedAtEpochMs);

        return new ParsedBankAlert(
                type,
                amountMinor,
                currency,
                bankName,
                accountHint,
                counterparty,
                reference,
                category,
                noteSb.toString(),
                occurredAt
        );
    }

    @NonNull
    private static String detectBankName(@NonNull String sender, @NonNull String lowerBody) {
        String combined = (sender + " " + lowerBody).toLowerCase(Locale.ROOT);
        if (combined.contains("hdfc")) return "HDFC Bank";
        if (combined.contains("city union")
                || combined.contains("cubank")
                || combined.contains("cubsms")
                || combined.matches(".*\\bcub\\b.*")) {
            return "City Union Bank";
        }
        if (combined.contains("icici")) return "ICICI Bank";
        if (combined.contains("sbi") || combined.contains("state bank")) return "SBI";
        if (combined.contains("axis")) return "Axis Bank";
        if (combined.contains("kotak")) return "Kotak Mahindra Bank";
        if (combined.contains("upi")) return "UPI Alert";
        return sender.isEmpty() ? "Bank Alert" : sender;
    }

    private static long parseTimestamp(@NonNull String body, long fallbackMs) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(fallbackMs);

        Matcher iso = ISO_DATE_PATTERN.matcher(body);
        Matcher dMonY = D_MON_Y_PATTERN.matcher(body);
        Matcher dmy = DMY_DATE_PATTERN.matcher(body);

        if (iso.find()) {
            cal.set(Calendar.YEAR, Integer.parseInt(iso.group(1)));
            cal.set(Calendar.MONTH, Integer.parseInt(iso.group(2)) - 1);
            cal.set(Calendar.DAY_OF_MONTH, Integer.parseInt(iso.group(3)));
        } else if (dMonY.find()) {
            cal.set(Calendar.DAY_OF_MONTH, Integer.parseInt(dMonY.group(1)));
            Integer m = MONTHS.get(dMonY.group(2).toLowerCase(Locale.ROOT));
            if (m != null) cal.set(Calendar.MONTH, m);
            int y = Integer.parseInt(dMonY.group(3));
            cal.set(Calendar.YEAR, y < 100 ? 2000 + y : y);
        } else if (dmy.find()) {
            cal.set(Calendar.DAY_OF_MONTH, Integer.parseInt(dmy.group(1)));
            cal.set(Calendar.MONTH, Integer.parseInt(dmy.group(2)) - 1);
            int y = Integer.parseInt(dmy.group(3));
            cal.set(Calendar.YEAR, y < 100 ? 2000 + y : y);
        }

        Matcher tm = TIME_PATTERN.matcher(body);
        if (tm.find()) {
            int hour = Integer.parseInt(tm.group(1));
            int minute = Integer.parseInt(tm.group(2));
            String ampm = tm.group(4);
            if (ampm != null) {
                if ("PM".equalsIgnoreCase(ampm) && hour < 12) hour += 12;
                if ("AM".equalsIgnoreCase(ampm) && hour == 12) hour = 0;
            }
            cal.set(Calendar.HOUR_OF_DAY, hour);
            cal.set(Calendar.MINUTE, minute);
            cal.set(Calendar.SECOND, 0);
        }
        return cal.getTimeInMillis();
    }
}
