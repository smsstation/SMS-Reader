package com.payrelay.sms

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class QueueEntry(
    val id: String,
    val sender: String,
    val text: String,
    val deviceLabel: String,
    val provider: String,
    val trxId: String?,
    val amount: String?,
    val status: String, // "sent", "pending_retry", "failed"
    val attempts: Int,
    val httpStatus: Int,
    val lastError: String,
    val createdAt: String
)

class PrefsManager(context: Context) {
    private val prefs = context.getSharedPreferences("payrelay_prefs", Context.MODE_PRIVATE)

    var webhookBaseUrl: String
        get() = prefs.getString("webhook_base_url", "") ?: ""
        set(value) = prefs.edit().putString("webhook_base_url", value.trim()).apply()

    var webhookSecret: String
        get() = prefs.getString("webhook_secret", "") ?: ""
        set(value) = prefs.edit().putString("webhook_secret", value.trim()).apply()

    var deviceLabel: String
        get() = prefs.getString("device_label", "bKash Phone") ?: "bKash Phone"
        set(value) = prefs.edit().putString("device_label", value.trim()).apply()

    var personalBkash: String
        get() = prefs.getString("personal_bkash", "") ?: ""
        set(value) = prefs.edit().putString("personal_bkash", value.trim()).apply()

    var personalNagad: String
        get() = prefs.getString("personal_nagad", "") ?: ""
        set(value) = prefs.edit().putString("personal_nagad", value.trim()).apply()

    var enableBkashFilter: Boolean
        get() = prefs.getBoolean("enable_bkash", true)
        set(value) = prefs.edit().putBoolean("enable_bkash", value).apply()

    var enableNagadFilter: Boolean
        get() = prefs.getBoolean("enable_nagad", true)
        set(value) = prefs.edit().putBoolean("enable_nagad", value).apply()

    var forwardUnknownSenders: Boolean
        get() = prefs.getBoolean("forward_unknown", false)
        set(value) = prefs.edit().putBoolean("forward_unknown", value).apply()

    var keepAliveEnabled: Boolean
        get() = prefs.getBoolean("keep_alive", true)
        set(value) = prefs.edit().putBoolean("keep_alive", value).apply()

    fun normalizedEndpoint(): String {
        val clean = webhookBaseUrl.trim().trimEnd('/')
        if (clean.isEmpty()) return ""
        return if (clean.endsWith("/api/payment-webhook")) clean else "$clean/api/payment-webhook"
    }

    @Synchronized
    fun getLogs(): MutableList<QueueEntry> {
        val raw = prefs.getString("queue_logs", "[]") ?: "[]"
        val arr = JSONArray(raw)
        val list = mutableListOf<QueueEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                QueueEntry(
                    id = obj.optString("id"),
                    sender = obj.optString("sender"),
                    text = obj.optString("text"),
                    deviceLabel = obj.optString("deviceLabel"),
                    provider = obj.optString("provider", "other"),
                    trxId = obj.optString("trxId").takeIf { it.isNotEmpty() && it != "null" },
                    amount = obj.optString("amount").takeIf { it.isNotEmpty() && it != "null" },
                    status = obj.optString("status", "pending_retry"),
                    attempts = obj.optInt("attempts", 0),
                    httpStatus = obj.optInt("httpStatus", 0),
                    lastError = obj.optString("lastError", ""),
                    createdAt = obj.optString("createdAt", "")
                )
            )
        }
        return list
    }

    @Synchronized
    fun saveLogs(entries: List<QueueEntry>) {
        val trimmed = entries.take(150)
        val arr = JSONArray()
        for (entry in trimmed) {
            val obj = JSONObject()
            obj.put("id", entry.id)
            obj.put("sender", entry.sender)
            obj.put("text", entry.text)
            obj.put("deviceLabel", entry.deviceLabel)
            obj.put("provider", entry.provider)
            obj.put("trxId", entry.trxId ?: JSONObject.NULL)
            obj.put("amount", entry.amount ?: JSONObject.NULL)
            obj.put("status", entry.status)
            obj.put("attempts", entry.attempts)
            obj.put("httpStatus", entry.httpStatus)
            obj.put("lastError", entry.lastError)
            obj.put("createdAt", entry.createdAt)
            arr.put(obj)
        }
        prefs.edit().putString("queue_logs", arr.toString()).apply()
    }

    @Synchronized
    fun upsertLog(entry: QueueEntry) {
        val current = getLogs()
        val idx = current.indexOfFirst { it.id == entry.id }
        if (idx >= 0) {
            current[idx] = entry
        } else {
            current.add(0, entry)
        }
        saveLogs(current)
    }

    @Synchronized
    fun clearLogs() {
        prefs.edit().putString("queue_logs", "[]").apply()
    }
}
