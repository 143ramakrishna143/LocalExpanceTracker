package com.example.localexpancetracker.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.example.localexpancetracker.data.TransactionRepository
import com.example.localexpancetracker.utils.SmsParser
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        try {
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)

            for (smsMessage in messages) {
                val sender = smsMessage.originatingAddress ?: continue
                val messageBody = smsMessage.messageBody ?: continue
                val timestamp = smsMessage.timestampMillis

                Log.d("SmsReceiver", "Received SMS from: $sender")
                Log.d("SmsReceiver", "Message: $messageBody")

                if (SmsParser.isTransactionMessage(sender, messageBody)) {
                    val transaction = SmsParser.parseTransaction(sender, messageBody, timestamp)

                    if (transaction != null) {
                        scope.launch {
                            try {
                                repository.insertTransaction(transaction)
                                Log.d("SmsReceiver", "Transaction saved: ${transaction.amount} ${transaction.type}")
                            } catch (e: Exception) {
                                Log.e("SmsReceiver", "Error saving transaction", e)
                            }
                        }
                    } else {
                        Log.w("SmsReceiver", "Could not parse transaction from message")
                    }
                } else {
                    Log.d("SmsReceiver", "Not a transaction message")
                }
            }
        } catch (e: Exception) {
            Log.e("SmsReceiver", "Error processing SMS", e)
        }
    }
}