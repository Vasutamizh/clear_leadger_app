package com.clearledger.app.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import com.clearledger.app.util.BankNotificationHelper;
import com.clearledger.app.util.BankSmsParser;
import com.clearledger.app.util.LocaleHelper;

public class BankSmsReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;

        SmsMessage[] messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (messages == null || messages.length == 0) return;

        String sender = messages[0].getDisplayOriginatingAddress();
        StringBuilder fullBody = new StringBuilder();
        long timestamp = messages[0].getTimestampMillis();
        for (SmsMessage msg : messages) {
            if (msg.getMessageBody() != null) {
                fullBody.append(msg.getMessageBody());
            }
        }

        String fallbackCurrency = LocaleHelper.getPreferredCurrency(context);
        BankSmsParser.ParsedBankAlert alert = BankSmsParser.parse(
                sender,
                fullBody.toString(),
                timestamp > 0 ? timestamp : System.currentTimeMillis(),
                fallbackCurrency
        );
        if (alert != null) {
            BankNotificationHelper.showBankTransactionNotification(context, alert);
        }
    }
}
