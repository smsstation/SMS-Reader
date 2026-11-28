package com.payrelay.sms

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class RetryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = PrefsManager(applicationContext)
        val endpoint = prefs.normalizedEndpoint()
        if (endpoint.isBlank()) {
            return Result.failure()
        }

        val logs = prefs.getLogs()
        val pending = logs.filter { it.status == "pending_retry" }
        if (pending.isEmpty()) {
            return Result.success()
        }

        var anyStillPending = false

        for (item in pending) {
            val res = WebhookClient.postPaymentSms(
                endpointUrl = endpoint,
                webhookSecret = prefs.webhookSecret,
                sender = item.sender,
                text = item.text,
                deviceLabel = item.deviceLabel
            )

            val nextAttempts = item.attempts + 1
            if (res.success) {
                prefs.upsertLog(
                    item.copy(
                        status = "sent",
                        attempts = nextAttempts,
                        httpStatus = res.httpStatus,
                        lastError = ""
                    )
                )
            } else {
                val exhausted = nextAttempts >= 8
                if (!exhausted) {
                    anyStillPending = true
                }
                prefs.upsertLog(
                    item.copy(
                        status = if (exhausted) "failed" else "pending_retry",
                        attempts = nextAttempts,
                        httpStatus = res.httpStatus,
                        lastError = res.error
                    )
                )
            }
        }

        SmsQueueManager.notifyUiUpdated(applicationContext)
        return if (anyStillPending) Result.retry() else Result.success()
    }
}
