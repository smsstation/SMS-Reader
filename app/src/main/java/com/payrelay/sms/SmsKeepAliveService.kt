package com.payrelay.sms

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class SmsKeepAliveService : Service() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = PrefsManager(this)
        val channelId = "payrelay_sms_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Payment SMS Relay",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }

        val label = prefs.deviceLabel.ifBlank { "Payment Phone" }
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("PayRelay Active ($label)")
            .setContentText("Listening for bKash and Nagad payment SMS alerts")
            .setSmallIcon(R.drawable.ic_launcher_vector)
            .setOngoing(true)
            .build()

        startForeground(101, notification)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
