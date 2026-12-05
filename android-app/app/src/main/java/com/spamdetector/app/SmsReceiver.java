package com.spamdetector.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/**
 * Listens for incoming SMS messages when Auto SMS Shield is enabled and checks them offline.
 */
public class SmsReceiver extends BroadcastReceiver {

    public static final String PREFS_NAME = "spam_detector_prefs";
    public static final String KEY_AUTO_SHIELD = "auto_sms_shield_enabled";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) {
            return;
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_AUTO_SHIELD, false)) {
            return;
        }

        Bundle extras = intent.getExtras();
        if (extras == null) {
            return;
        }

        SmsMessage[] messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (messages == null || messages.length == 0) {
            return;
        }

        StringBuilder fullBody = new StringBuilder();
        String sender = "Unknown";
        for (SmsMessage sms : messages) {
            if (sms.getDisplayOriginatingAddress() != null) {
                sender = sms.getDisplayOriginatingAddress();
            }
            if (sms.getMessageBody() != null) {
                fullBody.append(sms.getMessageBody());
            }
        }

        String text = fullBody.toString().trim();
        if (text.isEmpty()) {
            return;
        }

        try {
            Context appCtx = context.getApplicationContext();
            AndroidRuleAndHistoryStore store = new AndroidRuleAndHistoryStore(appCtx);
            OfflineSpamEngine engine = OfflineSpamEngine.fromAssets(appCtx);
            OfflineSpamEngine.PredictionResult result = engine.predict(text, sender, store);
            store.addHistory(result, sender);
            if (result.isSpam) {
                SpamAlertNotifier.notifySpamDetected(context, sender, text, result);
            }
        } catch (Exception ignored) {
            // Avoid crashing background receiver if assets fail to load.
        }
    }
}
