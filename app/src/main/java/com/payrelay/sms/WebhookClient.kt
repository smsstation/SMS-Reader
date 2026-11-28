package com.payrelay.sms

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class WebhookResponse(
    val success: Boolean,
    val httpStatus: Int,
    val body: String,
    val error: String
)

object WebhookClient {
    fun postPaymentSms(
        endpointUrl: String,
        webhookSecret: String,
        sender: String,
        text: String,
        deviceLabel: String
    ): WebhookResponse {
        if (endpointUrl.isBlank()) {
            return WebhookResponse(false, 0, "", "Webhook URL is not configured")
        }

        var conn: HttpURLConnection? = null
        return try {
            val url = URL(endpointUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10000
                readTimeout = 10000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-webhook-secret", webhookSecret)
            }

            val json = JSONObject().apply {
                put("sender", sender)
                put("text", text)
                put("deviceLabel", deviceLabel)
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(json.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bodyText = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { reader ->
                    reader.readText()
                }
            } ?: ""

            val ok = code in 200..299
            WebhookResponse(
                success = ok,
                httpStatus = code,
                body = bodyText,
                error = if (ok) "" else "HTTP $code: $bodyText"
            )
        } catch (e: Exception) {
            WebhookResponse(
                success = false,
                httpStatus = 0,
                body = "",
                error = e.message ?: "Network error"
            )
        } finally {
            conn?.disconnect()
        }
    }
}
