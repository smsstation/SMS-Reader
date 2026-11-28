package com.payrelay.sms

data class FilterMatch(
    val matched: Boolean,
    val provider: String,
    val trxId: String?,
    val amount: String?,
    val reason: String
)

object PaymentSmsFilter {
    private val trxRegex = Regex(
        "\\b(?:TrxID|TxnID|TxID|Transaction\\s*ID)\\s*[:#-]?\\s*([A-Z0-9]{6,20})\\b",
        RegexOption.IGNORE_CASE
    )
    private val amountRegex = Regex(
        "\\b(?:Tk\\.?|BDT)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
        RegexOption.IGNORE_CASE
    )
    private val otpRegex = Regex(
        "\\b(otp|verification code|one time password|pin reset|do not share)\\b",
        RegexOption.IGNORE_CASE
    )
    private val paymentKeywordRegex = Regex(
        "\\b(received|cash in|payment received|money received|you have received)\\b",
        RegexOption.IGNORE_CASE
    )

    fun extractTrxId(text: String): String? =
        trxRegex.find(text)?.groupValues?.getOrNull(1)?.uppercase()

    fun extractAmount(text: String): String? =
        amountRegex.find(text)?.groupValues?.getOrNull(1)?.let { "Tk $it" }

    fun evaluate(sender: String, body: String, prefs: PrefsManager): FilterMatch {
        val cleanSender = sender.trim()
        val cleanBody = body.trim()
        val lowerSender = cleanSender.lowercase()

        val trxId = extractTrxId(cleanBody)
        val amount = extractAmount(cleanBody)

        if (otpRegex.containsMatchIn(cleanBody) && trxId == null) {
            val provider = when {
                lowerSender.contains("bkash") -> "bkash"
                lowerSender.contains("nagad") -> "nagad"
                else -> "other"
            }
            return FilterMatch(false, provider, null, amount, "Ignored OTP or security alert")
        }

        val isBkash = lowerSender.contains("bkash") || cleanSender == "16247" ||
            cleanBody.contains("TrxID", ignoreCase = true)
        val isNagad = lowerSender.contains("nagad") || cleanSender == "16167" ||
            cleanBody.contains("TxnID", ignoreCase = true)

        val hasIncomingKeywords = paymentKeywordRegex.containsMatchIn(cleanBody)

        if (isBkash && !lowerSender.contains("nagad")) {
            if (!prefs.enableBkashFilter) {
                return FilterMatch(false, "bkash", trxId, amount, "bKash filter disabled")
            }
            if (hasIncomingKeywords && trxId != null) {
                return FilterMatch(true, "bkash", trxId, amount, "Matched bKash incoming payment")
            }
            return FilterMatch(false, "bkash", trxId, amount, "bKash SMS missing payment keywords or TrxID")
        }

        if (isNagad) {
            if (!prefs.enableNagadFilter) {
                return FilterMatch(false, "nagad", trxId, amount, "Nagad filter disabled")
            }
            if (hasIncomingKeywords && trxId != null) {
                return FilterMatch(true, "nagad", trxId, amount, "Matched Nagad incoming payment")
            }
            return FilterMatch(false, "nagad", trxId, amount, "Nagad SMS missing payment keywords or TxnID")
        }

        if (prefs.forwardUnknownSenders && hasIncomingKeywords && trxId != null) {
            return FilterMatch(true, "other", trxId, amount, "Matched catch-all payment rule")
        }

        return FilterMatch(false, "other", trxId, amount, "Ignored non-payment SMS")
    }
}
