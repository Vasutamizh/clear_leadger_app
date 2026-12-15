package com.clearledger.app.util;

import androidx.annotation.NonNull;
import java.text.NumberFormat;
import java.util.Currency;
import java.util.Locale;

public final class CurrencyFormatter {
    private CurrencyFormatter() {}

    @NonNull
    public static String formatMinorUnits(long minorUnits, @NonNull String currencyCode) {
        return formatMinorUnits(minorUnits, currencyCode, Locale.getDefault());
    }

    @NonNull
    public static String formatMinorUnits(long minorUnits, @NonNull String currencyCode, @NonNull Locale locale) {
        NumberFormat nf = NumberFormat.getCurrencyInstance(locale);
        Currency currency = Currency.getInstance(currencyCode);
        nf.setCurrency(currency);
        int fractionDigits = Math.max(0, currency.getDefaultFractionDigits());
        double divisor = Math.pow(10, fractionDigits);
        return nf.format(minorUnits / divisor);
    }

    @NonNull
    public static String formatPlainMajorUnits(long minorUnits, @NonNull String currencyCode) {
        int fractionDigits = Math.max(0, Currency.getInstance(currencyCode).getDefaultFractionDigits());
        double divisor = Math.pow(10, fractionDigits);
        return String.format(Locale.US, "%." + fractionDigits + "f", minorUnits / divisor);
    }

    public static long parseMajorToMinorUnits(@NonNull String rawAmount, @NonNull String currencyCode) {
        String sanitized = rawAmount.trim().replace(",", "");
        double major = Double.parseDouble(sanitized);
        int fractionDigits = Math.max(0, Currency.getInstance(currencyCode).getDefaultFractionDigits());
        return Math.round(major * Math.pow(10, fractionDigits));
    }
}
