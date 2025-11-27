package com.example.localexpancetracker.ai.parsers

import android.util.Log
import com.example.localexpancetracker.ai.SmsParserInterface
import com.example.localexpancetracker.ai.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import kotlin.collections.iterator

/**
 * Enhanced rule-based parser with comprehensive regex patterns
 * This is the universal fallback that works on ALL devices
 */
class EnhancedRuleBasedParser @Inject constructor() : SmsParserInterface {

    companion object {
        private const val TAG = "EnhancedRuleParser"

        // Known bank sender IDs
        private val KNOWN_SENDERS = setOf(
            "VM-HDFCBK", "HDFCBK", "AXISBK", "ICICIB", "SBIIN", "PNBSMS",
            "BOISMS", "CITIBK", "SCBANK", "KOTAKB", "YESBNK", "IDEABN",
            "PAYTM", "GOOGLEPAY", "PHONEPE", "AMAZONPAY", "BHIM", "UPI",
            "FEDRL", "INDUSIND", "RBLBNK", "SCBANK", "UNIONBK", "CBSSBI"
        )
    }

    private val amountPatterns = listOf(
        // Rs 1,234.56 or Rs1234.56 or Rs.1234.56
        Regex("""Rs\.?\s*([0-9,]+\.?\d*)""", RegexOption.IGNORE_CASE),
        // INR 1234.56
        Regex("""INR\s*([0-9,]+\.?\d*)""", RegexOption.IGNORE_CASE),
        // ₹1234.56
        Regex("""₹\s*([0-9,]+\.?\d*)"""),
        // Amount: 1234.56
        Regex("""(?:amount|amt)[:=\s]+([0-9,]+\.?\d*)""", RegexOption.IGNORE_CASE),
        // 1234.56 INR/Rs/₹
        Regex("""([0-9,]+\.?\d*)\s*(?:INR|Rs|₹)""", RegexOption.IGNORE_CASE)
    )

    private val debitPatterns = listOf(
        Regex("""debited|withdrawn|spent|paid|debit|deducted|purchase|payment""", RegexOption.IGNORE_CASE),
        Regex("""ATM\s+(?:withdrawal|WD)""", RegexOption.IGNORE_CASE),
        Regex("""transaction\s+(?:at|on)""", RegexOption.IGNORE_CASE)
    )

    private val creditPatterns = listOf(
        Regex("""credited|deposited|received|credit|refund""", RegexOption.IGNORE_CASE),
        Regex("""salary\s+credited""", RegexOption.IGNORE_CASE),
        Regex("""amount\s+credited""", RegexOption.IGNORE_CASE)
    )

    private val accountPatterns = listOf(
        Regex("""(?:A/c|account|acc).*?(\d{4})""", RegexOption.IGNORE_CASE),
        Regex("""XX+(\d{4})"""),
        Regex("""ending\s+(\d{4})""", RegexOption.IGNORE_CASE)
    )

    private val datePatterns = listOf(
        SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()),
        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()),
        SimpleDateFormat("dd-MMM-yyyy", Locale.getDefault()),
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    )

    override suspend fun isAvailable(): Boolean = true // Always available

    override suspend fun parse(smsData: SmsData): SmsParseResult? = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Parsing SMS with enhanced rules: ${smsData.message}")

            if (!isTransactionMessage(smsData.sender, smsData.message)) {
                Log.d(TAG, "Not a transaction message")
                return@withContext null
            }

            val amount = extractAmount(smsData.message) ?: run {
                Log.w(TAG, "Could not extract amount")
                return@withContext null
            }

            val transactionType = extractTransactionType(smsData.message)
            val merchant = extractMerchant(smsData.message, transactionType)
            val bankName = extractBankName(smsData.sender, smsData.message)
            val accountNumber = extractAccountNumber(smsData.message)
            val date = extractDate(smsData.message)
            val category = categorizeTransaction(smsData.message, merchant, transactionType)
            val description = buildDescription(smsData.message, merchant, transactionType)

            return@withContext SmsParseResult(
                transactionType = transactionType,
                amount = amount,
                merchant = merchant,
                bankName = bankName,
                accountNumber = accountNumber,
                date = date,
                category = category,
                description = description,
                confidence = calculateConfidence(smsData.message),
                parsingMethod = ParsingMethod.RULE_BASED
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing SMS", e)
            return@withContext null
        }
    }

    override fun getPriority(): Int = 10 // Lowest priority (fallback)

    override fun getName(): String = "Enhanced Rule-Based"

    private fun isTransactionMessage(sender: String, message: String): Boolean {
        val normalizedSender = sender.replace("-", "").uppercase()
        val matchesSender = KNOWN_SENDERS.any { normalizedSender.contains(it) }

        if (!matchesSender) return false

        // Must contain amount
        val hasAmount = amountPatterns.any { it.containsMatchIn(message) }

        // Must have transaction keyword
        val hasTransactionKeyword = (debitPatterns + creditPatterns)
            .any { it.containsMatchIn(message) }

        return hasAmount && hasTransactionKeyword
    }

    private fun extractAmount(message: String): Double? {
        for (pattern in amountPatterns) {
            val match = pattern.find(message)
            if (match != null && match.groupValues.size > 1) {
                val amountStr = match.groupValues[1]
                    .replace(",", "")
                    .replace(" ", "")

                return amountStr.toDoubleOrNull()
            }
        }
        return null
    }

    private fun extractTransactionType(message: String): TransactionType {
        val hasCredit = creditPatterns.any { it.containsMatchIn(message) }
        val hasDebit = debitPatterns.any { it.containsMatchIn(message) }

        return when {
            hasCredit && !hasDebit -> TransactionType.CREDIT
            hasDebit && !hasCredit -> TransactionType.DEBIT
            hasCredit && hasDebit -> {
                // If both, look at position in message
                val creditPos = creditPatterns.firstNotNullOfOrNull {
                    it.find(message)?.range?.first
                } ?: Int.MAX_VALUE
                val debitPos = debitPatterns.firstNotNullOfOrNull {
                    it.find(message)?.range?.first
                } ?: Int.MAX_VALUE
                if (creditPos < debitPos) TransactionType.CREDIT else TransactionType.DEBIT
            }
            else -> TransactionType.DEBIT // Default to debit
        }
    }

    private fun extractMerchant(message: String, type: TransactionType): String? {
        val patterns = listOf(
            Regex("""(?:at|to|from)\s+([A-Z][A-Za-z0-9\s&.-]{2,30})"""),
            Regex("""(?:merchant|store)[:=\s]+([A-Za-z0-9\s&.-]{2,30})""", RegexOption.IGNORE_CASE),
            Regex("""UPI-([A-Za-z0-9\s@.-]{3,30})"""),
            Regex("""(?:paid to|sent to)\s+([A-Z][A-Za-z0-9\s&.-]{2,30})""", RegexOption.IGNORE_CASE)
        )

        for (pattern in patterns) {
            val match = pattern.find(message)
            if (match != null && match.groupValues.size > 1) {
                var merchant = match.groupValues[1].trim()

                // Clean up merchant name
                merchant = merchant
                    .replace(Regex("""\s+"""), " ")
                    .replace(Regex("""[^A-Za-z0-9\s&@.-]"""), "")
                    .trim()

                if (merchant.length >= 3) {
                    return merchant
                }
            }
        }

        return null
    }

    private fun extractBankName(sender: String, message: String): String {
        val normalizedSender = sender.replace("-", "").uppercase()
        val normalizedMessage = message.uppercase()

        val bankMappings = mapOf(
            "HDFC" to listOf("HDFCBK", "HDFC"),
            "AXIS" to listOf("AXISBK", "AXIS"),
            "ICICI" to listOf("ICICIB", "ICICI"),
            "SBI" to listOf("SBIIN", "SBI", "STATE BANK"),
            "PNB" to listOf("PNBSMS", "PNB", "PUNJAB NATIONAL"),
            "BOI" to listOf("BOISMS", "BOI", "BANK OF INDIA"),
            "CITI" to listOf("CITIBK", "CITI", "CITIBANK"),
            "STANDARD CHARTERED" to listOf("SCBANK", "SC", "STANDARD CHARTERED"),
            "KOTAK" to listOf("KOTAKB", "KOTAK"),
            "YES BANK" to listOf("YESBNK", "YES BANK", "YES"),
            "IDBI" to listOf("IDEABN", "IDBI"),
            "FEDERAL" to listOf("FEDRL", "FEDERAL"),
            "INDUSIND" to listOf("INDUSIND"),
            "RBL" to listOf("RBLBNK", "RBL"),
            "UNION BANK" to listOf("UNIONBK", "UNION BANK"),
            "UPI" to listOf("PAYTM", "GOOGLEPAY", "PHONEPE", "AMAZONPAY", "BHIM", "UPI")
        )

        for ((bankName, identifiers) in bankMappings) {
            if (identifiers.any { normalizedSender.contains(it) || normalizedMessage.contains(it) }) {
                return bankName
            }
        }

        return "Unknown"
    }

    private fun extractAccountNumber(message: String): String? {
        for (pattern in accountPatterns) {
            val match = pattern.find(message)
            if (match != null && match.groupValues.size > 1) {
                return match.groupValues[1]
            }
        }
        return null
    }

    private fun extractDate(message: String): String? {
        for (format in datePatterns) {
            try {
                val dateRegex = when (format.toPattern()) {
                    "dd-MM-yyyy" -> Regex("""\d{2}-\d{2}-\d{4}""")
                    "dd/MM/yyyy" -> Regex("""\d{2}/\d{2}/\d{4}""")
                    "dd-MMM-yyyy" -> Regex("""\d{2}-[A-Za-z]{3}-\d{4}""")
                    "dd MMM yyyy" -> Regex("""\d{2}\s+[A-Za-z]{3}\s+\d{4}""")
                    else -> continue
                }

                val match = dateRegex.find(message)
                if (match != null) {
                    return match.value
                }
            } catch (e: Exception) {
                continue
            }
        }
        return null
    }

    private fun categorizeTransaction(
        message: String,
        merchant: String?,
        type: TransactionType
    ): TransactionCategory {
        if (type == TransactionType.CREDIT) {
            return when {
                message.contains("salary", ignoreCase = true) -> TransactionCategory.SALARY
                message.contains("refund", ignoreCase = true) -> TransactionCategory.OTHER
                message.contains("transfer", ignoreCase = true) -> TransactionCategory.TRANSFER
                else -> TransactionCategory.OTHER
            }
        }

        val lowerMsg = message.lowercase()
        val lowerMerchant = merchant?.lowercase() ?: ""

        return when {
            // ATM
            lowerMsg.contains("atm") -> TransactionCategory.ATM_WITHDRAWAL

            // Food & Dining
            listOf("swiggy", "zomato", "restaurant", "food", "cafe", "starbucks", "dominos", "kfc", "mcdonalds")
                .any { lowerMsg.contains(it) || lowerMerchant.contains(it) }
                -> TransactionCategory.FOOD_DINING

            // Shopping
            listOf("amazon", "flipkart", "shopping", "mall", "store", "myntra", "ajio")
                .any { lowerMsg.contains(it) || lowerMerchant.contains(it) }
                -> TransactionCategory.SHOPPING

            // Transportation
            listOf("uber", "ola", "rapido", "petrol", "fuel", "metro", "taxi", "parking")
                .any { lowerMsg.contains(it) || lowerMerchant.contains(it) }
                -> TransactionCategory.TRANSPORTATION

            // Bills & Utilities
            listOf("electricity", "water", "gas", "bill", "recharge", "mobile", "broadband", "internet")
                .any { lowerMsg.contains(it) }
                -> TransactionCategory.BILLS_UTILITIES

            // Entertainment
            listOf("movie", "netflix", "prime", "hotstar", "spotify", "youtube", "cinema", "ticket")
                .any { lowerMsg.contains(it) || lowerMerchant.contains(it) }
                -> TransactionCategory.ENTERTAINMENT

            // Healthcare
            listOf("hospital", "pharmacy", "doctor", "medicine", "clinic", "apollo", "medplus")
                .any { lowerMsg.contains(it) || lowerMerchant.contains(it) }
                -> TransactionCategory.HEALTHCARE

            // Transfer
            lowerMsg.contains("transfer") || lowerMsg.contains("upi")
                -> TransactionCategory.TRANSFER

            else -> TransactionCategory.OTHER
        }
    }

    private fun buildDescription(
        message: String,
        merchant: String?,
        type: TransactionType
    ): String {
        val typeStr = if (type == TransactionType.CREDIT) "Credit" else "Debit"

        return when {
            merchant != null -> "$typeStr at $merchant"
            message.contains("ATM", ignoreCase = true) -> "ATM Withdrawal"
            message.contains("UPI", ignoreCase = true) -> "UPI Transaction"
            else -> {
                // Extract a clean snippet
                var snippet = message
                    .replace(Regex("""Rs\.?\s*[0-9,]+\.?\d*"""), "")
                    .replace(Regex("""INR\s*[0-9,]+\.?\d*"""), "")
                    .replace(Regex("""Available.*""", RegexOption.IGNORE_CASE), "")
                    .trim()

                if (snippet.length > 50) {
                    snippet = snippet.substring(0, 50) + "..."
                }

                snippet.ifBlank { "$typeStr Transaction" }
            }
        }
    }

    private fun calculateConfidence(message: String): Float {
        var confidence = 0.7f

        // Has clear transaction type
        if (debitPatterns.any { it.containsMatchIn(message) } ||
            creditPatterns.any { it.containsMatchIn(message) }) {
            confidence += 0.1f
        }

        // Has account number
        if (accountPatterns.any { it.containsMatchIn(message) }) {
            confidence += 0.1f
        }

        // Has merchant/payee
        if (extractMerchant(message, TransactionType.DEBIT) != null) {
            confidence += 0.1f
        }

        return confidence.coerceIn(0.6f, 0.9f)
    }
}