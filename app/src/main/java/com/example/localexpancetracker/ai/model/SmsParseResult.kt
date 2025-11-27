package com.example.localexpancetracker.ai.model

import com.google.gson.annotations.SerializedName

/**
 * Structured result from AI SMS parsing
 */
data class SmsParseResult(
    @SerializedName("transaction_type")
    val transactionType: TransactionType,

    @SerializedName("amount")
    val amount: Double,

    @SerializedName("merchant")
    val merchant: String? = null,

    @SerializedName("bank_name")
    val bankName: String,

    @SerializedName("account_number")
    val accountNumber: String? = null,

    @SerializedName("date")
    val date: String? = null,

    @SerializedName("category")
    val category: TransactionCategory,

    @SerializedName("description")
    val description: String,

    @SerializedName("confidence")
    val confidence: Float = 1.0f,

    @SerializedName("parsing_method")
    val parsingMethod: ParsingMethod = ParsingMethod.RULE_BASED
)

enum class TransactionType {
    @SerializedName("CREDIT")
    CREDIT,

    @SerializedName("DEBIT")
    DEBIT,

    @SerializedName("UNKNOWN")
    UNKNOWN
}

enum class TransactionCategory {
    @SerializedName("FOOD_DINING")
    FOOD_DINING,

    @SerializedName("SHOPPING")
    SHOPPING,

    @SerializedName("TRANSPORTATION")
    TRANSPORTATION,

    @SerializedName("BILLS_UTILITIES")
    BILLS_UTILITIES,

    @SerializedName("ENTERTAINMENT")
    ENTERTAINMENT,

    @SerializedName("HEALTHCARE")
    HEALTHCARE,

    @SerializedName("SALARY")
    SALARY,

    @SerializedName("TRANSFER")
    TRANSFER,

    @SerializedName("ATM_WITHDRAWAL")
    ATM_WITHDRAWAL,

    @SerializedName("OTHER")
    OTHER;

    fun toDisplayString(): String {
        return when (this) {
            FOOD_DINING -> "Food & Dining"
            BILLS_UTILITIES -> "Bills & Utilities"
            ATM_WITHDRAWAL -> "ATM Withdrawal"
            else -> name.replace("_", " ").lowercase()
                .split(" ")
                .joinToString(" ") { it.replaceFirstChar { char -> char.uppercase() } }
        }
    }
}

enum class ParsingMethod {
    AI_CORE,           // Google AICore/Gemini Nano
    TENSORFLOW_LITE,   // Local TFLite model
    RULE_BASED,        // Enhanced regex rules
    HYBRID             // Combination of methods
}

/**
 * Raw SMS data for parsing
 */
data class SmsData(
    val sender: String,
    val message: String,
    val timestamp: Long
)