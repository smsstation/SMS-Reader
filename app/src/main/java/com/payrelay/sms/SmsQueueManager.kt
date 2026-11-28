package com.payrelay.sms

import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object SmsQueueManager {
    const val ACTION_QUEUE_UPDATED = "com.payrelay.sms.ACTION_QUEUE_UPDATED"
    private val executor = Executors.newSingleThreadExecutor()

    fun enqueueAndSend(
        context: Context,
        sender: String,
        text: String,
        match: FilterMatch
    ) {
        val prefs = PrefsManager(context)
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val entry = QueueEntry(
            id = UUID.randomUUID().toString(),
            sender = sender,
            text = text,
            deviceLabel = prefs.deviceLabel.ifBlank { "Android Phone" },
            provider = match.provider,
            trxId = match.trxId,
            amount = match.amount,
            status = "pending_retry",
            attempts = 0,
            httpStatus = 0,
            lastError = "Queued for delivery",
            createdAt = timestamp
        )
        prefs.upsertLog(entry)
        notifyUiUpdated(context)

        executor.execute {
            val endpoint = prefs.normalizedEndpoint()
            val res = WebhookClient.postPaymentSms(
                endpointUrl = endpoint,
                webhookSecret = prefs.webhookSecret,
                sender = entry.sender,
                text = entry.text,
                deviceLabel = entry.deviceLabel
            )

            if (res.success) {
                prefs.upsertLog(
                    entry.copy(
                        status = "sent",
                        attempts = 1,
                        httpStatus = res.httpStatus,
                        lastError = ""
                    )
                )
            } else {
                prefs.upsertLog(
                    entry.copy(
                        status = "pending_retry",
                        attempts = 1,
                        httpStatus = res.httpStatus,
                        lastError = res.error
                    )
                )
                scheduleRetryWorker(context)
            }
            notifyUiUpdated(context)
        }
    }

    fun scheduleRetryWorker(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val workRequest = OneTimeWorkRequestBuilder<RetryWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "payrelay_retry_queue",
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }

    fun notifyUiUpdated(context: Context) {
        context.sendBroadcast(Intent(ACTION_QUEUE_UPDATED).setPackage(context.packageName))
    }
}
