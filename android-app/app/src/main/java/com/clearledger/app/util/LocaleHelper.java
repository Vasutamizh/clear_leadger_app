package com.clearledger.app.util;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import com.clearledger.app.BuildConfig;

public final class LocaleHelper {
    private static final String KEY_CURRENCY = "display_currency";

    private LocaleHelper() {}

    public static void setAppLanguage(@NonNull String languageTag) {
        LocaleListCompat locales = languageTag.isBlank()
                ? LocaleListCompat.getEmptyLocaleList()
                : LocaleListCompat.forLanguageTags(languageTag);
        AppCompatDelegate.setApplicationLocales(locales);
    }

    @NonNull
    public static String getCurrentLanguageTag() {
        LocaleListCompat current = AppCompatDelegate.getApplicationLocales();
        if (current.isEmpty()) {
            return BuildConfig.DEFAULT_LOCALE;
        }
        String tags = current.toLanguageTags();
        return tags.isBlank() ? BuildConfig.DEFAULT_LOCALE : tags;
    }

    public static void setPreferredCurrency(@NonNull Context context, @NonNull String currencyCode) {
        SharedPreferences prefs = context.getSharedPreferences(BuildConfig.PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_CURRENCY, currencyCode).apply();
    }

    @NonNull
    public static String getPreferredCurrency(@NonNull Context context) {
        SharedPreferences prefs = context.getSharedPreferences(BuildConfig.PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_CURRENCY, BuildConfig.DEFAULT_CURRENCY);
    }
}
