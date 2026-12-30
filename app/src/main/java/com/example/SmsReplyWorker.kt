package com.example

import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.domain.ProcessOutcome

class SmsReplyWorker(
    appContext: android.content.Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val sender = inputData.getString(KEY_SENDER)?.trim().orEmpty()
        val body = inputData.getString(KEY_BODY)?.trim().orEmpty()
        if (sender.isBlank() || body.isBlank()) return Result.failure()

        val app = applicationContext as SmsAiApplication
        return when (val outcome = app.container.smsAssistantEngine.processIncomingMessage(sender, body)) {
            is ProcessOutcome.Success -> {
                try {
                    val subscriptionId = SubscriptionManager.getDefaultSmsSubscriptionId()
                    val manager = if (subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                        SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
                    } else {
                        SmsManager.getDefault()
                    }
                    val parts = manager.divideMessage(outcome.historyEntry.reply)
                    if (parts.size > 1) {
                        manager.sendMultipartTextMessage(sender, null, parts, null, null)
                    } else {
                        manager.sendTextMessage(sender, null, outcome.historyEntry.reply, null, null)
                    }
                    app.container.smsAssistantEngine.markSmsSent(outcome.historyEntry.id)
                    Result.success()
                } catch (e: Exception) {
                    Result.failure()
                }
            }
            is ProcessOutcome.Error -> Result.failure()
            else -> Result.success()
        }
    }

    companion object {
        const val KEY_SENDER = "sender"
        const val KEY_BODY = "body"
    }
}
