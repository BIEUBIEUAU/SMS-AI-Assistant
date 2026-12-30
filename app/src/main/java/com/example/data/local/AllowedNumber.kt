package com.example.data.local

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AllowedNumber(
    val id: String,
    val label: String,
    val phoneNumber: String,
    val normalizedDigits: String,
    val simSlotLabel: String = "SIM 1"
)

data class AppSettings(
    val assistantEnabled: Boolean = true,
    val groqApiKey: String = "",
    val groqModel: String = DEFAULT_GROQ_MODEL,
    val maxReplyChars: Int = DEFAULT_MAX_CHARS,
    val loopCooldownSeconds: Int = DEFAULT_COOLDOWN_SECONDS,
    val notificationsEnabled: Boolean = true,
    val allowedNumbers: List<AllowedNumber> = emptyList(),
    val lastTestStatus: String = "",
    val lastTestSuccess: Boolean? = null,
    val lastTestLatencyMs: Long = 0L
) {
    val hasApiKey: Boolean get() = groqApiKey.isNotBlank()

    companion object {
        const val DEFAULT_GROQ_MODEL = "llama-3.3-70b-versatile"
        const val DEFAULT_MAX_CHARS = 170
        const val MIN_MAX_CHARS = 70
        const val MAX_ALLOWED_CHARS = 170
        const val DEFAULT_COOLDOWN_SECONDS = 30

        val SUGGESTED_MODELS: List<Pair<String, String>> = listOf(
            "llama-3.3-70b-versatile" to "Llama 3.3 70B (Tiếng Việt rất tốt, miễn phí)",
            "llama-3.1-8b-instant" to "Llama 3.1 8B Instant (Siêu nhanh, tiết kiệm hạn mức)",
            "meta-llama/llama-4-scout-17b-16e-instruct" to "Llama 4 Scout 17B (Thế hệ mới, phản hồi nhanh)",
            "gemma2-9b-it" to "Gemma 2 9B (Ngắn gọn, ổn định)"
        )
    }
}
