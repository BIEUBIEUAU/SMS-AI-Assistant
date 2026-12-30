package com.example.data.remote

import com.example.domain.SmsLengthGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed class GroqResult {
    data class Success(
        val reply: String,
        val modelUsed: String,
        val latencyMs: Long,
        val wasAutoShortened: Boolean
    ) : GroqResult()

    data class Failure(
        val errorMessage: String,
        val isNetworkError: Boolean,
        val isMissingKey: Boolean = false,
        val latencyMs: Long = 0L
    ) : GroqResult()
}

class GroqRepository(private val apiService: GroqApiService) {

    suspend fun generateConciseSmsReply(
        apiKey: String,
        model: String,
        question: String,
        maxChars: Int
    ): GroqResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext GroqResult.Failure(
                errorMessage = "Chưa nhập Groq API Key. Hãy vào mục Cài đặt để thêm khóa.",
                isNetworkError = false,
                isMissingKey = true
            )
        }

        val cleanModel = model.trim()
        val systemPrompt = """
            Bạn là trợ lý SMS tiếng Việt chạy trên điện thoại.
            QUY TẮC BẮT BUỘC:
            - Trả lời bằng tiếng Việt tự nhiên, ngắn gọn, dễ hiểu.
            - Tối đa $maxChars ký tự (tính cả dấu cách và dấu câu).
            - Chỉ trả về nội dung tin nhắn, không dùng markdown, không xuống dòng thừa, không tiền tố như "Trả lời:".
            - Ưu tiên câu trả lời súc tích để gửi gói gọn trong 1 tin SMS.
        """.trimIndent()

        val startTime = System.currentTimeMillis()
        val firstAttempt = callGroq(
            apiKey = cleanKey,
            model = cleanModel,
            messages = listOf(
                GroqChatMessage("system", systemPrompt),
                GroqChatMessage("user", question.trim())
            ),
            maxTokens = 140
        )

        val firstText = when (firstAttempt) {
            is InternalCallResult.Error -> {
                return@withContext GroqResult.Failure(
                    errorMessage = firstAttempt.message,
                    isNetworkError = firstAttempt.isNetworkError,
                    latencyMs = System.currentTimeMillis() - startTime
                )
            }
            is InternalCallResult.Ok -> SmsLengthGuard.cleanWhitespace(firstAttempt.text)
        }

        if (firstText.length <= maxChars) {
            return@withContext GroqResult.Success(
                reply = firstText,
                modelUsed = cleanModel,
                latencyMs = System.currentTimeMillis() - startTime,
                wasAutoShortened = false
            )
        }

        // Auto-shorten via AI when the initial answer exceeds the SMS character limit
        val shortenPrompt = """
            Rút gọn câu trả lời sau xuống dưới ${maxChars - 10} ký tự tiếng Việt, giữ đúng ý chính, không markdown, chỉ trả về nội dung ngắn gọn:
            "$firstText"
        """.trimIndent()

        val shortenAttempt = callGroq(
            apiKey = cleanKey,
            model = cleanModel,
            messages = listOf(
                GroqChatMessage(
                    "system",
                    "Bạn chuyên rút gọn câu trả lời SMS tiếng Việt dưới $maxChars ký tự."
                ),
                GroqChatMessage("user", shortenPrompt)
            ),
            maxTokens = 110
        )

        val finalCandidate = when (shortenAttempt) {
            is InternalCallResult.Ok -> SmsLengthGuard.cleanWhitespace(shortenAttempt.text)
            is InternalCallResult.Error -> firstText
        }

        val safeReply = SmsLengthGuard.enforceMaxLength(finalCandidate, maxChars)
        GroqResult.Success(
            reply = safeReply,
            modelUsed = cleanModel,
            latencyMs = System.currentTimeMillis() - startTime,
            wasAutoShortened = true
        )
    }

    suspend fun testConnection(apiKey: String, model: String): GroqResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext GroqResult.Failure(
                errorMessage = "Vui lòng nhập Groq API Key trước khi kiểm tra kết nối.",
                isNetworkError = false,
                isMissingKey = true
            )
        }
        val start = System.currentTimeMillis()
        when (
            val res = callGroq(
                apiKey = cleanKey,
                model = model.trim(),
                messages = listOf(
                    GroqChatMessage("system", "Chỉ trả lời đúng 2 từ tiếng Việt: Sẵn sàng."),
                    GroqChatMessage("user", "Kiểm tra kết nối")
                ),
                maxTokens = 20
            )
        ) {
            is InternalCallResult.Ok -> GroqResult.Success(
                reply = SmsLengthGuard.cleanWhitespace(res.text),
                modelUsed = model.trim(),
                latencyMs = System.currentTimeMillis() - start,
                wasAutoShortened = false
            )
            is InternalCallResult.Error -> GroqResult.Failure(
                errorMessage = res.message,
                isNetworkError = res.isNetworkError,
                latencyMs = System.currentTimeMillis() - start
            )
        }
    }

    private suspend fun callGroq(
        apiKey: String,
        model: String,
        messages: List<GroqChatMessage>,
        maxTokens: Int
    ): InternalCallResult {
        return try {
            val response = apiService.createChatCompletion(
                authorization = "Bearer $apiKey",
                request = GroqChatRequest(
                    model = model,
                    messages = messages,
                    temperature = 0.35,
                    maxTokens = maxTokens
                )
            )
            if (response.isSuccessful) {
                val content = response.body()
                    ?.choices
                    ?.firstOrNull()
                    ?.message
                    ?.content
                    ?.trim()
                if (!content.isNullOrEmpty()) {
                    InternalCallResult.Ok(content)
                } else {
                    InternalCallResult.Error("Groq AI không trả về nội dung.", false)
                }
            } else {
                val errorDetail = extractErrorDetail(response.errorBody()?.string())
                InternalCallResult.Error(mapHttpError(response.code(), errorDetail), false)
            }
        } catch (_: UnknownHostException) {
            InternalCallResult.Error("Không có kết nối Internet hoặc không tìm thấy máy chủ Groq.", true)
        } catch (_: SocketTimeoutException) {
            InternalCallResult.Error("Hết thời gian chờ phản hồi từ Groq API. Hãy thử lại.", true)
        } catch (_: IOException) {
            InternalCallResult.Error("Lỗi kết nối mạng khi gọi Groq API.", true)
        } catch (e: Exception) {
            InternalCallResult.Error("Lỗi không xác định: ${e.localizedMessage ?: "Thử lại sau."}", false)
        }
    }

    private fun extractErrorDetail(rawBody: String?): String {
        if (rawBody.isNullOrBlank()) return ""
        return runCatching {
            val json = JSONObject(rawBody)
            json.optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
    }

    private fun mapHttpError(code: Int, detail: String): String {
        return when (code) {
            401 -> "API Key không hợp lệ hoặc đã bị thu hồi (HTTP 401)."
            403 -> "Không có quyền truy cập model này (HTTP 403)."
            404 -> "Không tìm thấy model Groq đã chọn (HTTP 404). Hãy đổi model trong Cài đặt."
            429 -> "Đã chạm giới hạn gói miễn phí Groq (HTTP 429). Vui lòng đợi ít phút rồi thử lại."
            in 500..599 -> "Máy chủ Groq đang bận (HTTP $code). Vui lòng thử lại sau."
            else -> if (detail.isNotBlank()) "Lỗi Groq API ($code): $detail" else "Lỗi Groq API (HTTP $code)."
        }
    }

    private sealed class InternalCallResult {
        data class Ok(val text: String) : InternalCallResult()
        data class Error(val message: String, val isNetworkError: Boolean) : InternalCallResult()
    }
}
