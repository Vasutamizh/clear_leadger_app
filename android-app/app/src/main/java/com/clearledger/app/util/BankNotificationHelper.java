package com.clearledger.app.util;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import com.clearledger.app.BuildConfig;
import com.clearledger.app.R;
import com.clearledger.app.ui.MainActivity;

public final class BankNotificationHelper {

    public static final String EXTRA_FROM_BANK_SMS = "extra_from_bank_sms";
    public static final String EXTRA_TX_TYPE = "extra_tx_type";
    public static final String EXTRA_AMOUNT_MINOR = "extra_amount_minor";
    public static final String EXTRA_CURRENCY = "extra_currency";
    public static final String EXTRA_BANK_NAME = "extra_bank_name";
    public static final String EXTRA_ACCOUNT_HINT = "extra_account_hint";
    public static final String EXTRA_CATEGORY = "extra_category";
    public static final String EXTRA_NOTE = "extra_note";
    public static final String EXTRA_OCCURRED_AT = "extra_occurred_at";

    private BankNotificationHelper() {}

    public static void ensureChannel(@NonNull Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        if (manager.getNotificationChannel(BuildConfig.BANK_ALERT_CHANNEL_ID) != null) return;

        NotificationChannel channel = new NotificationChannel(
                BuildConfig.BANK_ALERT_CHANNEL_ID,
                context.getString(R.string.notification_channel_bank_alerts),
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription(context.getString(R.string.info_bank_sms));
        manager.createNotificationChannel(channel);
    }

    public static boolean showBankTransactionNotification(
            @NonNull Context context,
            @NonNull BankSmsParser.ParsedBankAlert alert
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }

        ensureChannel(context);

        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra(EXTRA_FROM_BANK_SMS, true);
        intent.putExtra(EXTRA_TX_TYPE, alert.type().name());
        intent.putExtra(EXTRA_AMOUNT_MINOR, alert.amountMinorUnits());
        intent.putExtra(EXTRA_CURRENCY, alert.currencyCode());
        intent.putExtra(EXTRA_BANK_NAME, alert.bankName());
        intent.putExtra(EXTRA_ACCOUNT_HINT, alert.accountHint());
        intent.putExtra(EXTRA_CATEGORY, alert.category());
        intent.putExtra(EXTRA_NOTE, alert.note());
        intent.putExtra(EXTRA_OCCURRED_AT, alert.occurredAtEpochMs());

        int reqCode = (int) (System.currentTimeMillis() & 0x7FFFFFFF);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String formattedAmount = CurrencyFormatter.formatMinorUnits(alert.amountMinorUnits(), alert.currencyCode());
        String title = alert.bankName() + " · " + formattedAmount;
        String body = context.getString(R.string.notification_tap_to_complete, alert.category());

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, BuildConfig.BANK_ALERT_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body + "\n" + alert.note()))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .addAction(
                        android.R.drawable.ic_input_add,
                        context.getString(R.string.action_complete_in_ledger),
                        pendingIntent
                );

        NotificationManagerCompat.from(context).notify(reqCode, builder.build());
        return true;
    }
}
