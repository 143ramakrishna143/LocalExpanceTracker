package com.example.localexpancetracker.ai

import android.util.Log
import com.example.localexpancetracker.ai.model.ParsingMethod
import com.example.localexpancetracker.ai.model.SmsData
import com.example.localexpancetracker.ai.model.SmsParseResult
import com.example.localexpancetracker.ai.parsers.AICoreParser
import com.example.localexpancetracker.ai.parsers.EnhancedRuleBasedParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.compareTo

/**
 * Hybrid SMS parser that intelligently selects and combines parsing strategies
 * Ensures parsing works on ALL devices by cascading through available methods
 */
@Singleton
class HybridSmsParserManager @Inject constructor(
    private val aiCoreParser: AICoreParser,
    private val enhancedRuleParser: EnhancedRuleBasedParser
) {
    companion object {
        private const val TAG = "HybridSmsParser"
        private const val MIN_CONFIDENCE_THRESHOLD = 0.6f
    }

    private val parsers: List<SmsParserInterface> = listOf(
        aiCoreParser,      // Priority 100 - try first if available
        enhancedRuleParser // Priority 10  - always available fallback
    )

    private var availableParsers: List<SmsParserInterface>? = null

    /**
     * Initialize and detect available parsers on this device
     */
    suspend fun initialize() = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Initializing hybrid parser manager...")

            val available = parsers.filter { parser ->
                try {
                    val isAvailable = parser.isAvailable()
                    Log.d(TAG, "${parser.getName()}: ${if (isAvailable) "AVAILABLE" else "NOT AVAILABLE"}")
                    isAvailable
                } catch (e: Exception) {
                    Log.e(TAG, "Error checking ${parser.getName()}", e)
                    false
                }
            }.sortedByDescending { it.getPriority() }

            availableParsers = available

            Log.d(TAG, "Available parsers: ${available.joinToString { it.getName() }}")

            if (available.isEmpty()) {
                Log.e(TAG, "No parsers available! This should never happen.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error during initialization", e)
            // Fallback to rule-based parser
            availableParsers = listOf(enhancedRuleParser)
        }
    }

    /**
     * Parse SMS using the best available method(s)
     * Cascades through parsers until successful result
     */
    suspend fun parseSms(smsData: SmsData): SmsParseResult? = withContext(Dispatchers.IO) {
        // Ensure initialized
        if (availableParsers == null) {
            initialize()
        }

        val parsers = availableParsers ?: return@withContext null

        Log.d(TAG, "Parsing SMS from ${smsData.sender}")

        // Try parsers in priority order
        for (parser in parsers) {
            try {
                Log.d(TAG, "Trying ${parser.getName()}...")

                val result = parser.parse(smsData)

                if (result != null && result.confidence > MIN_CONFIDENCE_THRESHOLD) {
                    Log.d(TAG, "Successfully parsed with ${parser.getName()} " +
                            "(confidence: ${result.confidence})")
                    return@withContext result
                } else if (result != null) {
                    Log.d(TAG, "${parser.getName()} returned low confidence result: ${result.confidence}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error with ${parser.getName()}", e)
                continue
            }
        }

        Log.w(TAG, "All parsers failed or returned low confidence")
        return@withContext null
    }

    /**
     * Parse using multiple parsers in parallel and combine results
     * Useful for improving accuracy by consensus
     */
    suspend fun parseWithConsensus(smsData: SmsData): SmsParseResult? = withContext(Dispatchers.IO) {
        if (availableParsers == null) {
            initialize()
        }

        val parsers = availableParsers ?: return@withContext null

        if (parsers.size < 2) {
            // Not enough parsers for consensus, use standard method
            return@withContext parseSms(smsData)
        }

        Log.d(TAG, "Parsing with consensus using ${parsers.size} parsers")

        try {
            // Parse with all available parsers in parallel
            val results = parsers.map { parser ->
                async {
                    try {
                        parser.parse(smsData)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error in consensus parsing with ${parser.getName()}", e)
                        null
                    }
                }
            }.mapNotNull { it.await() }

            if (results.isEmpty()) {
                Log.w(TAG, "No parsers returned results")
                return@withContext null
            }

            // Find consensus result
            val consensusResult = findConsensus(results)

            if (consensusResult != null) {
                Log.d(TAG, "Consensus reached with confidence: ${consensusResult.confidence}")
                return@withContext consensusResult.copy(parsingMethod = ParsingMethod.HYBRID)
            }

            // No consensus, return highest confidence result
            val bestResult = results.maxByOrNull { it.confidence }
            Log.d(TAG, "No consensus, using best result from ${bestResult?.parsingMethod}")
            return@withContext bestResult
        } catch (e: Exception) {
            Log.e(TAG, "Error during consensus parsing", e)
            return@withContext null
        }
    }

    private fun findConsensus(results: List<SmsParseResult>): SmsParseResult? {
        if (results.size < 2) return results.firstOrNull()

        // Check if amount matches across parsers
        val amounts = results.map { it.amount }.distinct()
        if (amounts.size > 1) {
            Log.d(TAG, "Amount mismatch in consensus: $amounts")
            // If amounts don't match, no consensus
            return null
        }

        // Check transaction type consensus
        val types = results.map { it.transactionType }.distinct()
        if (types.size > 1) {
            Log.d(TAG, "Transaction type mismatch in consensus: $types")
            return null
        }

        // Build consensus result from most common/confident values
        val consensusResult = results.maxByOrNull { it.confidence }?.copy(
            // Use most confident merchant
            merchant = results.mapNotNull { it.merchant }.firstOrNull(),
            // Use most confident category
            category = results.groupBy { it.category }
                .maxByOrNull { it.value.size }?.key
                ?: results.first().category,
            // Average confidence
            confidence = results.map { it.confidence }.average().toFloat()
        )

        return consensusResult
    }

    /**
     * Get information about available parsing methods on this device
     */
    suspend fun getAvailableParsingMethods(): List<String> = withContext(Dispatchers.IO) {
        if (availableParsers == null) {
            initialize()
        }
        availableParsers?.map { it.getName() } ?: emptyList()
    }

    /**
     * Check if AI parsing is available (AICore or TFLite)
     */
    suspend fun isAIParsingAvailable(): Boolean = withContext(Dispatchers.IO) {
        if (availableParsers == null) {
            initialize()
        }
        availableParsers?.any {
            it.getName().contains("AI", ignoreCase = true)
        } ?: false
    }
}