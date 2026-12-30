package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

/**
 * Enqueues incoming SMS for reliable background processing.
 * The worker validates the sender against the app's allow-list before replying.
 */
class IncomingSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isEmpty()) return
        val sender = messages.firstNotNullOfOrNull { it.originatingAddress } ?: return
        val body = messages.joinToString(separator = "") { it.messageBody.orEmpty() }.trim()
        if (body.isBlank()) return

        val request = OneTimeWorkRequestBuilder<SmsReplyWorker>()
            .setInputData(workDataOf(
                SmsReplyWorker.KEY_SENDER to sender,
                SmsReplyWorker.KEY_BODY to body
            ))
            .build()
        WorkManager.getInstance(context.applicationContext).enqueue(request)
    }
}
