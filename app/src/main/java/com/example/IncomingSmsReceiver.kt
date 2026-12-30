package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import android.telephony.Telephony
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives incoming SMS and asks the configured Groq assistant to reply.
 * The app only processes senders explicitly allow-listed in Settings.
 */
class IncomingSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isEmpty()) return
        val sender = messages.firstNotNullOfOrNull { it.originatingAddress } ?: return
        val body = messages.joinToString(separator = "") { it.messageBody.orEmpty() }.trim()
        if (body.isBlank()) return

        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as SmsAiApplication
                when (val outcome = app.container.smsAssistantEngine.processIncomingMessage(sender, body)) {
                    is com.example.domain.ProcessOutcome.Success -> {
                        val smsManager = SmsManager.getDefault()
                        val parts = smsManager.divideMessage(outcome.historyEntry.reply)
                        if (parts.size > 1) {
                            smsManager.sendMultipartTextMessage(sender, null, parts, null, null)
                        } else {
                            smsManager.sendTextMessage(sender, null, outcome.historyEntry.reply, null, null)
                        }
                        app.container.smsAssistantEngine.markSmsSent(outcome.historyEntry.id)
                    }
                    else -> Unit
                }
            } catch (_: SecurityException) {
                // Missing SEND_SMS permission: leave the generated reply in history for manual recovery.
            } catch (_: Exception) {
                // Keep the receiver resilient; never crash the phone's SMS application.
            } finally {
                pending.finish()
            }
        }
    }
}
