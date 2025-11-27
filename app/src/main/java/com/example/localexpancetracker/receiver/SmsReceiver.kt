package com.example.localexpancetracker.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.example.localexpancetracker.ai.HybridSmsParserManager
import com.example.localexpancetracker.ai.model.SmsData
import com.example.localexpancetracker.data.Transaction
import com.example.localexpancetracker.data.TransactionRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SmsReceiver : BroadcastReceiver() {

    @Inject
    lateinit var repository: TransactionRepository

    @Inject
    lateinit var hybridParser: HybridSmsParserManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        try {
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)

            for (smsMessage in messages) {
                val sender = smsMessage.originatingAddress ?: continue
                val messageBody = smsMessage.messageBody ?: continue
                val timestamp = smsMessage.timestampMillis

                Log.d(TAG, "Received SMS from: $sender")

                // Use AI-powered hybrid parsing
                scope.launch {
                    try {
                        val smsData = SmsData(
                            sender = sender,
                            message = messageBody,
                            timestamp = timestamp
                        )

                        Log.d(TAG, "Parsing SMS with AI engine...")
                        val parseResult = hybridParser.parseSms(smsData)

                        if (parseResult != null) {
                            Log.d(TAG, "Successfully parsed: ${parseResult.amount} ${parseResult.transactionType}")
                            Log.d(TAG, "Parsing method: ${parseResult.parsingMethod}")
                            Log.d(TAG, "Confidence: ${parseResult.confidence}")
                            Log.d(TAG, "Category: ${parseResult.category}")

                            // Convert to Transaction entity
                            val transaction = Transaction(
                                amount = parseResult.amount,
                                description = parseResult.description,
                                category = parseResult.category.toDisplayString(),
                                date = timestamp,
                                type = parseResult.transactionType.name,
                                bankName = parseResult.bankName
                            )

                            // Save to database
                            repository.insertTransaction(transaction)

                            Log.d(TAG, "Transaction saved successfully!")

                            // Optional: Send notification to user
                            sendTransactionNotification(context, parseResult)

                        } else {
                            Log.d(TAG, "Not a valid transaction SMS or parsing failed")
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error processing SMS with AI parser", e)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error receiving SMS", e)
        }
    }

    private fun sendTransactionNotification(
        context: Context?,
        parseResult: com.example.localexpancetracker.ai.model.SmsParseResult
    ) {
        // Optional: Implement notification for new transactions
        // This provides immediate feedback to users
        Log.d(TAG, "Transaction notification: ${parseResult.amount} ${parseResult.transactionType}")
    }

    companion object {
        private const val TAG = "SmsReceiver"
    }
}