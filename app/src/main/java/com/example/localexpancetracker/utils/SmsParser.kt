package com.example.localexpancetracker.utils

import com.example.localexpancetracker.data.Transaction

object SmsParser {

    private val KNOWN_SENDER_IDS = listOf(
        "VM-HDFCBK", "HDFCBK", "AXISBK", "ICICIB", "SBIIN", "PNBSMS",
        "BOISMS", "CITIBK", "SCBANK", "KOTAKB", "YESBNK", "IDEABN",
        "PAYTM", "GOOGLEPAY", "PHONEPE", "AMAZONPAY", "BHIM", "UPI",
        "HDFC"
    )

    private val debitPatterns = listOf(
        Regex("(?:debited|withdrawn|spent|paid).*?Rs\\.?\\s*([\\d,]+\\.?\\d*)", RegexOption.IGNORE_CASE),
        Regex("INR\\s*([\\d,]+\\.?\\d*).*?(?:debited|withdrawn|deducted)", RegexOption.IGNORE_CASE),
        Regex("(?:debit|deducted).*?([\\d,]+\\.?\\d*)", RegexOption.IGNORE_CASE),
        Regex("(?:purchase|payment).*?(?:of|for)\\s*Rs\\.?\\s*([\\d,]+\\.?\\d*)", RegexOption.IGNORE_CASE),
        Regex("Sent\\s+Rs\\.?\\s*([\\d,]+\\.?\\d*)", RegexOption.IGNORE_CASE),
        Regex("(?:transferred|transfer).*?Rs\\.?\\s*([\\d,]+\\.?\\d*)", RegexOption.IGNORE_CASE)
    )

    private val creditPatterns = listOf(
        Regex("(?:credited|deposited|received).*?Rs\\.?\\s*([\\d,]+\\.?\\d*)", RegexOption.IGNORE_CASE),
        Regex("INR\\s*([\\d,]+\\.?\\d*).*?(?:credited|deposited|received)", RegexOption.IGNORE_CASE),
        Regex("(?:credit|received).*?([\\d,]+\\.?\\d*)", RegexOption.IGNORE_CASE),
        Regex("Received\\s+Rs\\.?\\s*([\\d,]+\\.?\\d*)", RegexOption.IGNORE_CASE)
    )

    private val bankPatterns = mapOf(
        "HDFC" to listOf("HDFCBK", "HDFC", "VM-HDFCBK"),
        "AXIS" to listOf("AXISBK", "AXIS"),
        "ICICI" to listOf("ICICIB", "ICICI"),
        "SBI" to listOf("SBIIN", "SBI"),
        "PNB" to listOf("PNBSMS", "PNB"),
        "BOI" to listOf("BOISMS", "BOI"),
        "CITI" to listOf("CITIBK", "CITI"),
        "STANDARD CHARTERED" to listOf("SCBANK", "SC"),
        "KOTAK" to listOf("KOTAKB", "KOTAK"),
        "YES BANK" to listOf("YESBNK", "YES"),
        "IDBI" to listOf("IDEABN", "IDBI"),
        "UPI" to listOf("PAYTM", "GOOGLEPAY", "PHONEPE", "AMAZONPAY", "BHIM", "UPI")
    )

    fun isTransactionMessage(sender: String, message: String): Boolean {
        val normalizedSender = sender.replace("-", "").replace(" ", "").uppercase()
        val normalizedMessage = message.uppercase()

        val matchesSender = KNOWN_SENDER_IDS.any {
            normalizedSender.contains(it.replace("-", ""))
        }

        val mentionsBank = bankPatterns.values.flatten().any {
            normalizedMessage.contains(it)
        }

        if (!matchesSender && !mentionsBank) {
            return false
        }

        val hasAmount = debitPatterns.any { it.containsMatchIn(message) } ||
                creditPatterns.any { it.containsMatchIn(message) }

        return hasAmount
    }

    fun parseTransaction(sender: String, message: String, timestamp: Long): Transaction? {
        if (!isTransactionMessage(sender, message)) return null

        val type = determineTransactionType(message)
        val amount = extractAmount(message, type) ?: return null
        val bankName = extractBankName(sender, message)
        val description = extractDescription(message)
        val category = categorizeTransaction(description, type)

        return Transaction(
            amount = amount,
            description = description,
            category = category,
            date = timestamp,
            type = type,
            bankName = bankName
        )
    }

    private fun determineTransactionType(message: String): String {
        val normalizedMessage = message.lowercase()

        val debitKeywords = listOf(
            "debited", "withdrawn", "spent", "paid", "debit",
            "purchase", "deducted", "sent", "transferred", "transfer"
        )

        val creditKeywords = listOf(
            "credited", "deposited", "received", "credit"
        )

        val hasDebit = debitKeywords.any { normalizedMessage.contains(it) }
        val hasCredit = creditKeywords.any { normalizedMessage.contains(it) }

        return when {
            hasCredit -> "CREDIT"
            hasDebit -> "DEBIT"
            else -> "DEBIT"
        }
    }

    private fun extractAmount(message: String, type: String): Double? {
        val patterns = if (type == "DEBIT") debitPatterns else creditPatterns

        for (pattern in patterns) {
            val match = pattern.find(message)
            if (match != null && match.groupValues.size > 1) {
                val amountStr = match.groupValues[1].replace(",", "")
                return amountStr.toDoubleOrNull()
            }
        }

        return null
    }

    private fun extractBankName(sender: String, message: String): String {
        val normalizedSender = sender.replace("-", "").replace(" ", "").uppercase()
        val normalizedMessage = message.uppercase()

        for ((bankName, identifiers) in bankPatterns) {
            if (identifiers.any {
                    normalizedSender.contains(it.replace("-", "")) ||
                            normalizedMessage.contains(it)
                }) {
                return bankName
            }
        }

        return "Unknown"
    }

    private fun extractDescription(message: String): String {
        val toMatch = Regex("To\\s+([A-Z\\s]+)", RegexOption.IGNORE_CASE).find(message)
        val fromMatch = Regex("From\\s+([A-Z\\s]+)", RegexOption.IGNORE_CASE).find(message)

        val description = when {
            toMatch != null -> "To ${toMatch.groupValues[1].trim()}"
            fromMatch != null -> "From ${fromMatch.groupValues[1].trim()}"
            else -> cleanDescription(message)
        }

        return description.take(100)
    }

    private fun cleanDescription(message: String): String {
        var cleaned = message
            .replace(Regex("Rs\\.?\\s*[\\d,]+\\.?\\d*"), "")
            .replace(Regex("INR\\s*[\\d,]+\\.?\\d*"), "")
            .replace(Regex("Available\\s+(?:balance|bal).*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("Not You\\?.*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("Ref\\s+\\d+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("On\\s+\\d{2}/\\d{2}/\\d{2}", RegexOption.IGNORE_CASE), "")
            .replace(Regex("A/C\\s+\\*\\d+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("Call\\s+\\d+.*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("SMS\\s+BLOCK.*", RegexOption.IGNORE_CASE), "")
            .trim()

        if (cleaned.length > 100) {
            cleaned = cleaned.substring(0, 100) + "..."
        }

        return cleaned.ifBlank { "UPI Transaction" }
    }

    private fun categorizeTransaction(description: String, type: String): String {
        if (type == "CREDIT") {
            return when {
                description.contains("salary", ignoreCase = true) -> "Salary"
                else -> "Other Income"
            }
        }

        val lowerDesc = description.lowercase()

        return when {
            lowerDesc.contains("swiggy") || lowerDesc.contains("zomato") ||
                    lowerDesc.contains("restaurant") || lowerDesc.contains("food") ||
                    lowerDesc.contains("cafe") -> "Food & Dining"

            lowerDesc.contains("amazon") || lowerDesc.contains("flipkart") ||
                    lowerDesc.contains("shopping") || lowerDesc.contains("mall") -> "Shopping"

            lowerDesc.contains("uber") || lowerDesc.contains("ola") ||
                    lowerDesc.contains("petrol") || lowerDesc.contains("fuel") ||
                    lowerDesc.contains("metro") || lowerDesc.contains("taxi") -> "Transportation"

            lowerDesc.contains("electricity") || lowerDesc.contains("water") ||
                    lowerDesc.contains("gas") || lowerDesc.contains("bill") ||
                    lowerDesc.contains("recharge") -> "Bills & Utilities"

            lowerDesc.contains("movie") || lowerDesc.contains("netflix") ||
                    lowerDesc.contains("prime") || lowerDesc.contains("hotstar") ||
                    lowerDesc.contains("spotify") -> "Entertainment"

            lowerDesc.contains("hospital") || lowerDesc.contains("pharmacy") ||
                    lowerDesc.contains("doctor") || lowerDesc.contains("medicine") -> "Healthcare"

            else -> "Other"
        }
    }
}