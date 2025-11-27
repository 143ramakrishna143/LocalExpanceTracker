package com.example.localexpancetracker.ai.parsers

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.localexpancetracker.ai.SmsParserInterface
import com.example.localexpancetracker.ai.model.*
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Parser using Google AICore / Gemini Nano (when available)
 * This is the highest priority parser for supported devices
 */
class AICoreParser @Inject constructor(
    private val context: Context,
    private val gson: Gson
) : SmsParserInterface {

    companion object {
        private const val TAG = "AICoreParser"
    }

    private var isAICoreAvailable: Boolean? = null

    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        if (isAICoreAvailable != null) return@withContext isAICoreAvailable!!

        try {
            // Check if Google Play Services is available
            val googleApiAvailability = GoogleApiAvailability.getInstance()
            val resultCode = googleApiAvailability.isGooglePlayServicesAvailable(context)

            if (resultCode != ConnectionResult.SUCCESS) {
                Log.d(TAG, "Google Play Services not available")
                isAICoreAvailable = false
                return@withContext false
            }

            // Check for AICore availability
            // Note: This is a placeholder - actual AICore API may vary
            // You would use the official AICore SDK when available
            isAICoreAvailable = checkAICoreCapability()

            Log.d(TAG, "AICore available: $isAICoreAvailable")
            return@withContext isAICoreAvailable!!
        } catch (e: Exception) {
            Log.e(TAG, "Error checking AICore availability", e)
            isAICoreAvailable = false
            return@withContext false
        }
    }

    override suspend fun parse(smsData: SmsData): SmsParseResult? = withContext(Dispatchers.IO) {
        if (!isAvailable()) return@withContext null

        try {
            Log.d(TAG, "Parsing SMS with AICore: ${smsData.message}")

            val prompt = buildPrompt(smsData)
            val aiResponse = callAICore(prompt)

            if (aiResponse != null) {
                return@withContext parseAIResponse(aiResponse, smsData)
            }

            return@withContext null
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing with AICore", e)
            return@withContext null
        }
    }

    override fun getPriority(): Int = 100 // Highest priority

    override fun getName(): String = "AICore/Gemini Nano"

    private fun checkAICoreCapability(): Boolean {
        // Check device capabilities for AICore/Gemini Nano
        // This would use official AICore SDK methods when available

        // For now, check for Pixel 8+ or recent flagship devices
        val deviceModel = Build.MODEL.lowercase()
        val isPixel8Plus = deviceModel.contains("pixel") &&
                (deviceModel.contains("8") || deviceModel.contains("9"))

        return isPixel8Plus || checkForGeminiNanoSupport()
    }

    private fun checkForGeminiNanoSupport(): Boolean {
        // Future: Check for Gemini Nano support through official API
        // For now, return false as fallback
        return false
    }

    private fun buildPrompt(smsData: SmsData): String {
        return """
            Parse this bank transaction SMS message and extract the following information in JSON format:
            
            SMS Message: "${smsData.message}"
            Sender: ${smsData.sender}
            
            Extract and return ONLY a valid JSON object with these exact fields:
            {
              "transaction_type": "CREDIT" or "DEBIT",
              "amount": numeric value,
              "merchant": merchant/payee name or null,
              "bank_name": bank name,
              "account_number": last 4 digits or null,
              "date": transaction date or null,
              "category": one of [FOOD_DINING, SHOPPING, TRANSPORTATION, BILLS_UTILITIES, ENTERTAINMENT, HEALTHCARE, SALARY, TRANSFER, ATM_WITHDRAWAL, OTHER],
              "description": brief description
            }
            
            Return ONLY the JSON, no additional text.
        """.trimIndent()
    }

    private suspend fun callAICore(prompt: String): String? {
        // This is a placeholder for actual AICore API call
        // When AICore SDK is available, implement the actual API call here

        // Example pseudo-code:
        // val aiCore = AICore.getInstance(context)
        // val response = aiCore.generateText(prompt)
        // return response.text

        Log.d(TAG, "AICore API call - awaiting official SDK")
        return null // Fallback to other parsers
    }

    private fun parseAIResponse(response: String, smsData: SmsData): SmsParseResult? {
        try {
            // Extract JSON from response (might be wrapped in markdown)
            val jsonString = response
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            val result = gson.fromJson(jsonString, SmsParseResult::class.java)

            return result.copy(
                parsingMethod = ParsingMethod.AI_CORE,
                confidence = 0.95f
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing AI response", e)
            return null
        }
    }
}