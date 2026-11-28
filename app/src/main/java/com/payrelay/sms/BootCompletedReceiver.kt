package com.payrelay.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = PrefsManager(context)
        if (prefs.keepAliveEnabled) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, SmsKeepAliveService::class.java)
            )
        }
        SmsQueueManager.scheduleRetryWorker(context)
    }
}
