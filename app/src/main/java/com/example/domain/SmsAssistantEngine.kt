package com.example.domain

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.SecureSettingsStore
import com.example.data.local.SmsHistoryEntity
import com.example.data.local.SmsHistoryRepository
import com.example.data.local.SmsHistoryStatus
import com.example.data.remote.GroqRepository
import com.example.data.remote.GroqResult

sealed class ProcessOutcome {
    data class Success(
        val historyEntry: SmsHistoryEntity,
        val wasAutoShortened: Boolean
    ) : ProcessOutcome()

    data class Blocked(
        val historyEntry: SmsHistoryEntity,
        val reason: String
    ) : ProcessOutcome()

    data class SkippedLoop(
        val historyEntry: SmsHistoryEntity,
        val reason: String
    ) : ProcessOutcome()

    data class Disabled(val reason: String) : ProcessOutcome()

    data class Error(
        val historyEntry: SmsHistoryEntity,
        val message: String
    ) : ProcessOutcome()
}

class SmsAssistantEngine(
    private val context: Context,
    private val settingsStore: SecureSettingsStore,
    private val historyRepository: SmsHistoryRepository,
    private val groqRepository: GroqRepository,
    private val loopGuard: ReplyLoopGuard,
    private val notificationHelper: StatusNotificationHelper
) {

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun processIncomingMessage(
        rawSender: String,
        question: String,
        bypassLoopGuard: Boolean = false
    ): ProcessOutcome {
        val settings = settingsStore.settings.value
        val cleanQuestion = question.trim()
        val normalizedSender = PhoneNumberUtils.normalizeVietnamPhone(rawSender)
            ?: rawSender.trim()
        val displaySender = PhoneNumberUtils.formatForDisplay(normalizedSender)

        if (!settings.assistantEnabled) {
            return ProcessOutcome.Disabled(
                "Trợ lý đang tắt. Hãy bật lại công tắc trạng thái để xử lý tin nhắn."
            )
        }

        val matchedAllowed = settings.allowedNumbers.firstOrNull {
            PhoneNumberUtils.matches(it.normalizedDigits, normalizedSender)
        }

        if (matchedAllowed == null) {
            val reason = "Số $displaySender chưa có trong danh sách SIM 1 được phép. Đã chặn để bảo mật."
            val blocked = SmsHistoryEntity(
                senderNumber = displaySender,
                senderLabel = "Số lạ",
                question = cleanQuestion,
                reply = "",
                modelUsed = settings.groqModel,
                status = SmsHistoryStatus.BLOCKED_UNKNOWN.name,
                errorMessage = reason
            )
            val id = historyRepository.insert(blocked)
            return ProcessOutcome.Blocked(blocked.copy(id = id), reason)
        }

        if (!bypassLoopGuard) {
            val skipReason = loopGuard.shouldSkip(
                normalizedSender = matchedAllowed.normalizedDigits,
                question = cleanQuestion,
                cooldownSeconds = settings.loopCooldownSeconds
            )
            if (skipReason != null) {
                val skipped = SmsHistoryEntity(
                    senderNumber = matchedAllowed.phoneNumber,
                    senderLabel = matchedAllowed.label,
                    question = cleanQuestion,
                    reply = "",
                    modelUsed = settings.groqModel,
                    status = SmsHistoryStatus.SKIPPED_LOOP.name,
                    errorMessage = skipReason.message
                )
                val id = historyRepository.insert(skipped)
                return ProcessOutcome.SkippedLoop(skipped.copy(id = id), skipReason.message)
            }
        }

        if (!settings.hasApiKey) {
            val msg = "Chưa nhập Groq API Key. Vào Cài đặt để lưu khóa API trước khi gọi AI."
            val entry = SmsHistoryEntity(
                senderNumber = matchedAllowed.phoneNumber,
                senderLabel = matchedAllowed.label,
                question = cleanQuestion,
                reply = "",
                modelUsed = settings.groqModel,
                status = SmsHistoryStatus.ERROR_NO_KEY.name,
                errorMessage = msg
            )
            val id = historyRepository.insert(entry)
            return ProcessOutcome.Error(entry.copy(id = id), msg)
        }

        if (!isNetworkAvailable()) {
            val msg = "Thiết bị không có kết nối Internet. Vui lòng bật Wi-Fi/4G rồi thử lại."
            val entry = SmsHistoryEntity(
                senderNumber = matchedAllowed.phoneNumber,
                senderLabel = matchedAllowed.label,
                question = cleanQuestion,
                reply = "",
                modelUsed = settings.groqModel,
                status = SmsHistoryStatus.ERROR_NETWORK.name,
                errorMessage = msg
            )
            val id = historyRepository.insert(entry)
            return ProcessOutcome.Error(entry.copy(id = id), msg)
        }

        val pending = SmsHistoryEntity(
            senderNumber = matchedAllowed.phoneNumber,
            senderLabel = matchedAllowed.label,
            question = cleanQuestion,
            reply = "",
            modelUsed = settings.groqModel,
            status = SmsHistoryStatus.COMPOSING.name
        )
        val pendingId = historyRepository.insert(pending)

        return when (
            val result = groqRepository.generateConciseSmsReply(
                apiKey = settings.groqApiKey,
                model = settings.groqModel,
                question = cleanQuestion,
                maxChars = settings.maxReplyChars
            )
        ) {
            is GroqResult.Success -> {
                loopGuard.recordProcessed(
                    normalizedSender = matchedAllowed.normalizedDigits,
                    question = cleanQuestion,
                    reply = result.reply
                )
                val updated = pending.copy(
                    id = pendingId,
                    reply = result.reply,
                    modelUsed = result.modelUsed,
                    status = SmsHistoryStatus.READY_TO_SEND.name,
                    charCount = result.reply.length,
                    latencyMs = result.latencyMs,
                    errorMessage = ""
                )
                historyRepository.update(updated)
                if (settings.notificationsEnabled) {
                    notificationHelper.showReplyReady(matchedAllowed.label, result.reply)
                }
                ProcessOutcome.Success(updated, result.wasAutoShortened)
            }

            is GroqResult.Failure -> {
                val status = when {
                    result.isMissingKey -> SmsHistoryStatus.ERROR_NO_KEY
                    result.isNetworkError -> SmsHistoryStatus.ERROR_NETWORK
                    else -> SmsHistoryStatus.ERROR_API
                }
                val updated = pending.copy(
                    id = pendingId,
                    status = status.name,
                    errorMessage = result.errorMessage,
                    latencyMs = result.latencyMs
                )
                historyRepository.update(updated)
                ProcessOutcome.Error(updated, result.errorMessage)
            }
        }
    }

    suspend fun markOpenedInSmsApp(entryId: Long) {
        historyRepository.updateStatus(entryId, SmsHistoryStatus.OPENED_SMS)
    }

    suspend fun markSmsSent(entryId: Long) {
        historyRepository.updateStatus(entryId, SmsHistoryStatus.SENT_SMS)
    }
}
