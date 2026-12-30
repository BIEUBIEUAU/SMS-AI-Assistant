package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.domain.PhoneNumberUtils
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Local settings store encrypting the user's Groq API key using Android Keystore AES-256-GCM.
 * Never logs or exposes plaintext keys outside the device.
 */
class SecureSettingsStore(
    context: Context,
    moshi: Moshi
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val listType = Types.newParameterizedType(List::class.java, AllowedNumber::class.java)
    private val allowedListAdapter = moshi.adapter<List<AllowedNumber>>(listType)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun loadSettings(): AppSettings {
        val enabled = prefs.getBoolean(KEY_ENABLED, true)
        val encryptedKey = prefs.getString(KEY_API_KEY_ENC, "").orEmpty()
        val apiKey = if (encryptedKey.isNotEmpty()) decryptSecret(encryptedKey) else ""
        val model = prefs.getString(KEY_MODEL, AppSettings.DEFAULT_GROQ_MODEL)
            ?.takeIf { it.isNotBlank() } ?: AppSettings.DEFAULT_GROQ_MODEL
        val maxChars = prefs.getInt(KEY_MAX_CHARS, AppSettings.DEFAULT_MAX_CHARS)
            .coerceIn(AppSettings.MIN_MAX_CHARS, AppSettings.MAX_ALLOWED_CHARS)
        val cooldown = prefs.getInt(KEY_COOLDOWN_SEC, AppSettings.DEFAULT_COOLDOWN_SECONDS)
            .coerceIn(5, 300)
        val notificationsEnabled = prefs.getBoolean(KEY_NOTIFICATIONS, true)
        val allowedJson = prefs.getString(KEY_ALLOWED_NUMBERS, null)
        val allowedNumbers = runCatching {
            if (allowedJson.isNullOrBlank()) emptyList()
            else allowedListAdapter.fromJson(allowedJson).orEmpty()
        }.getOrDefault(emptyList())

        return AppSettings(
            assistantEnabled = enabled,
            groqApiKey = apiKey,
            groqModel = model,
            maxReplyChars = maxChars,
            loopCooldownSeconds = cooldown,
            notificationsEnabled = notificationsEnabled,
            allowedNumbers = allowedNumbers
        )
    }

    fun setAssistantEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _settings.update { it.copy(assistantEnabled = enabled) }
    }

    fun saveApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_API_KEY_ENC).apply()
        } else {
            val encrypted = encryptSecret(trimmed)
            prefs.edit().putString(KEY_API_KEY_ENC, encrypted).apply()
        }
        _settings.update {
            it.copy(
                groqApiKey = trimmed,
                lastTestStatus = "",
                lastTestSuccess = null,
                lastTestLatencyMs = 0L
            )
        }
    }

    fun clearApiKey() {
        saveApiKey("")
    }

    fun setModel(model: String) {
        val clean = model.trim().ifEmpty { AppSettings.DEFAULT_GROQ_MODEL }
        prefs.edit().putString(KEY_MODEL, clean).apply()
        _settings.update {
            it.copy(
                groqModel = clean,
                lastTestStatus = "",
                lastTestSuccess = null,
                lastTestLatencyMs = 0L
            )
        }
    }

    fun setMaxReplyChars(maxChars: Int) {
        val clamped = maxChars.coerceIn(AppSettings.MIN_MAX_CHARS, AppSettings.MAX_ALLOWED_CHARS)
        prefs.edit().putInt(KEY_MAX_CHARS, clamped).apply()
        _settings.update { it.copy(maxReplyChars = clamped) }
    }

    fun setLoopCooldownSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(5, 300)
        prefs.edit().putInt(KEY_COOLDOWN_SEC, clamped).apply()
        _settings.update { it.copy(loopCooldownSeconds = clamped) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFICATIONS, enabled).apply()
        _settings.update { it.copy(notificationsEnabled = enabled) }
    }

    fun updateTestResult(success: Boolean, message: String, latencyMs: Long) {
        _settings.update {
            it.copy(
                lastTestSuccess = success,
                lastTestStatus = message,
                lastTestLatencyMs = latencyMs
            )
        }
    }

    fun addAllowedNumber(label: String, rawPhone: String, simSlotLabel: String = "SIM 1"): AddNumberResult {
        val normalized = PhoneNumberUtils.normalizeVietnamPhone(rawPhone)
            ?: return AddNumberResult.InvalidPhone

        val current = _settings.value.allowedNumbers
        if (current.any { PhoneNumberUtils.matches(it.normalizedDigits, normalized) }) {
            return AddNumberResult.Duplicate
        }

        val entry = AllowedNumber(
            id = UUID.randomUUID().toString(),
            label = label.trim().ifEmpty { "Số được phép" },
            phoneNumber = PhoneNumberUtils.formatForDisplay(normalized),
            normalizedDigits = normalized,
            simSlotLabel = simSlotLabel.trim().ifEmpty { "SIM 1" }
        )
        val updated = current + entry
        persistAllowedNumbers(updated)
        return AddNumberResult.Added(entry)
    }

    fun removeAllowedNumber(id: String) {
        val updated = _settings.value.allowedNumbers.filterNot { it.id == id }
        persistAllowedNumbers(updated)
    }

    private fun persistAllowedNumbers(list: List<AllowedNumber>) {
        val json = allowedListAdapter.toJson(list)
        prefs.edit().putString(KEY_ALLOWED_NUMBERS, json).apply()
        _settings.update { it.copy(allowedNumbers = list) }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptSecret(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return "$ivB64:$dataB64"
    }

    private fun decryptSecret(stored: String): String {
        return runCatching {
            val parts = stored.split(":", limit = 2)
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.getOrDefault("")
    }

    sealed class AddNumberResult {
        data class Added(val number: AllowedNumber) : AddNumberResult()
        data object InvalidPhone : AddNumberResult()
        data object Duplicate : AddNumberResult()
    }

    companion object {
        private const val PREFS_NAME = "sms_ai_secure_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "sms_ai_groq_key_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        private const val KEY_ENABLED = "assistant_enabled"
        private const val KEY_API_KEY_ENC = "groq_api_key_enc"
        private const val KEY_MODEL = "groq_model"
        private const val KEY_MAX_CHARS = "max_reply_chars"
        private const val KEY_COOLDOWN_SEC = "loop_cooldown_seconds"
        private const val KEY_NOTIFICATIONS = "notifications_enabled"
        private const val KEY_ALLOWED_NUMBERS = "allowed_numbers_json"
    }
}
