package com.payrelay.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

class SmsBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val grouped = linkedMapOf<String, StringBuilder>()
        for (sms in messages) {
            val sender = sms.displayOriginatingAddress ?: sms.originatingAddress ?: "Unknown"
            val body = sms.displayMessageBody ?: sms.messageBody ?: ""
            grouped.getOrPut(sender) { StringBuilder() }.append(body)
        }

        val prefs = PrefsManager(context)
        for ((sender, bodyBuilder) in grouped) {
            val fullText = bodyBuilder.toString().trim()
            if (fullText.isEmpty()) continue

            val match = PaymentSmsFilter.evaluate(sender, fullText, prefs)
            if (match.matched) {
                SmsQueueManager.enqueueAndSend(context, sender, fullText, match)
            }
        }
    }
}
