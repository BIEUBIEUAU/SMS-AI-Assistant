package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.AppSettings
import com.example.data.local.SecureSettingsStore
import com.example.data.local.SmsHistoryEntity
import com.example.data.local.SmsHistoryStatus
import com.example.data.remote.GroqResult
import com.example.domain.PhoneNumberUtils
import com.example.domain.ProcessOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HistoryFilter(val label: String) {
    ALL("Tất cả"),
    SUCCESS("Thành công"),
    BLOCKED("Chặn số lạ"),
    LOOP("Tránh lặp"),
    ERROR("Lỗi")
}

data class ComposerUiState(
    val senderInput: String = "",
    val messageInput: String = "",
    val isProcessing: Boolean = false,
    val lastResultEntry: SmsHistoryEntity? = null,
    val wasAutoShortened: Boolean = false,
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false
)

data class MainUiState(
    val settings: AppSettings = AppSettings(),
    val isOnline: Boolean = true,
    val isTestingConnection: Boolean = false,
    val historyCount: Int = 0,
    val successCount: Int = 0,
    val blockedCount: Int = 0
)

class MainViewModel(
    private val container: AppContainer
) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsStore.settings

    val allHistory: StateFlow<List<SmsHistoryEntity>> = container.historyRepository.allHistory
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(HistoryFilter.ALL)
    val selectedFilter: StateFlow<HistoryFilter> = _selectedFilter.asStateFlow()

    val filteredHistory: StateFlow<List<SmsHistoryEntity>> = combine(
        allHistory,
        _searchQuery,
        _selectedFilter
    ) { items, query, filter ->
        val q = query.trim().lowercase()
        items.filter { entry ->
            val matchFilter = when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.SUCCESS -> entry.statusEnum == SmsHistoryStatus.READY_TO_SEND ||
                    entry.statusEnum == SmsHistoryStatus.OPENED_SMS ||
                    entry.statusEnum == SmsHistoryStatus.SENT_SMS
                HistoryFilter.BLOCKED -> entry.statusEnum == SmsHistoryStatus.BLOCKED_UNKNOWN
                HistoryFilter.LOOP -> entry.statusEnum == SmsHistoryStatus.SKIPPED_LOOP
                HistoryFilter.ERROR -> entry.statusEnum == SmsHistoryStatus.ERROR_API ||
                    entry.statusEnum == SmsHistoryStatus.ERROR_NETWORK ||
                    entry.statusEnum == SmsHistoryStatus.ERROR_NO_KEY
            }
            val matchQuery = q.isEmpty() ||
                entry.senderNumber.lowercase().contains(q) ||
                entry.senderLabel.lowercase().contains(q) ||
                entry.question.lowercase().contains(q) ||
                entry.reply.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _composer = MutableStateFlow(ComposerUiState())
    val composer: StateFlow<ComposerUiState> = _composer.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _isOnline = MutableStateFlow(container.smsAssistantEngine.isNetworkAvailable())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _feedbackEvent = MutableStateFlow<String?>(null)
    val feedbackEvent: StateFlow<String?> = _feedbackEvent.asStateFlow()

    val summaryState: StateFlow<MainUiState> = combine(
        settings,
        allHistory,
        _isTestingConnection,
        _isOnline
    ) { s, list, testing, online ->
        MainUiState(
            settings = s,
            isOnline = online,
            isTestingConnection = testing,
            historyCount = list.size,
            successCount = list.count {
                it.statusEnum == SmsHistoryStatus.READY_TO_SEND ||
                    it.statusEnum == SmsHistoryStatus.OPENED_SMS ||
                    it.statusEnum == SmsHistoryStatus.SENT_SMS
            },
            blockedCount = list.count { it.statusEnum == SmsHistoryStatus.BLOCKED_UNKNOWN }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    fun refreshConnectivity() {
        _isOnline.value = container.smsAssistantEngine.isNetworkAvailable()
    }

    fun consumeFeedback() {
        _feedbackEvent.value = null
    }

    fun onSharedSmsReceived(sharedText: String) {
        val trimmed = sharedText.trim()
        if (trimmed.isEmpty()) return
        val defaultAllowed = settings.value.allowedNumbers.firstOrNull()?.phoneNumber.orEmpty()
        _composer.update {
            it.copy(
                senderInput = it.senderInput.ifBlank { defaultAllowed },
                messageInput = trimmed,
                bannerMessage = "Đã nhận nội dung SMS được chia sẻ. Hãy kiểm tra số gửi và bấm Tạo trả lời AI.",
                bannerIsError = false
            )
        }
    }

    fun updateComposerSender(value: String) {
        _composer.update { it.copy(senderInput = value, bannerMessage = null) }
    }

    fun updateComposerMessage(value: String) {
        _composer.update { it.copy(messageInput = value, bannerMessage = null) }
    }

    fun pickAllowedSenderForComposer(phoneNumber: String) {
        _composer.update { it.copy(senderInput = phoneNumber, bannerMessage = null) }
    }

    fun clearComposer() {
        _composer.value = ComposerUiState()
    }

    fun processComposerMessage(bypassLoopGuard: Boolean = false) {
        val state = _composer.value
        if (state.isProcessing) return

        if (state.senderInput.isBlank()) {
            _composer.update {
                it.copy(bannerMessage = "Vui lòng nhập hoặc chọn số điện thoại gửi.", bannerIsError = true)
            }
            return
        }
        if (state.messageInput.isBlank()) {
            _composer.update {
                it.copy(bannerMessage = "Vui lòng nhập nội dung câu hỏi SMS.", bannerIsError = true)
            }
            return
        }

        viewModelScope.launch {
            refreshConnectivity()
            _composer.update { it.copy(isProcessing = true, bannerMessage = null, wasAutoShortened = false) }
            val outcome = container.smsAssistantEngine.processIncomingMessage(
                rawSender = state.senderInput,
                question = state.messageInput,
                bypassLoopGuard = bypassLoopGuard
            )
            when (outcome) {
                is ProcessOutcome.Success -> _composer.update {
                    it.copy(
                        isProcessing = false,
                        lastResultEntry = outcome.historyEntry,
                        wasAutoShortened = outcome.wasAutoShortened,
                        bannerMessage = if (outcome.wasAutoShortened) {
                            "Đã tự rút gọn xuống ${outcome.historyEntry.charCount}/${settings.value.maxReplyChars} ký tự."
                        } else {
                            "Đã tạo trả lời AI (${outcome.historyEntry.charCount}/${settings.value.maxReplyChars} ký tự)."
                        },
                        bannerIsError = false
                    )
                }

                is ProcessOutcome.Blocked -> _composer.update {
                    it.copy(
                        isProcessing = false,
                        lastResultEntry = outcome.historyEntry,
                        bannerMessage = outcome.reason,
                        bannerIsError = true
                    )
                }

                is ProcessOutcome.SkippedLoop -> _composer.update {
                    it.copy(
                        isProcessing = false,
                        lastResultEntry = outcome.historyEntry,
                        bannerMessage = outcome.reason,
                        bannerIsError = true
                    )
                }

                is ProcessOutcome.Disabled -> _composer.update {
                    it.copy(
                        isProcessing = false,
                        bannerMessage = outcome.reason,
                        bannerIsError = true
                    )
                }

                is ProcessOutcome.Error -> _composer.update {
                    it.copy(
                        isProcessing = false,
                        lastResultEntry = outcome.historyEntry,
                        bannerMessage = outcome.message,
                        bannerIsError = true
                    )
                }
            }
        }
    }

    fun retryHistoryEntry(entry: SmsHistoryEntity) {
        viewModelScope.launch {
            refreshConnectivity()
            val outcome = container.smsAssistantEngine.processIncomingMessage(
                rawSender = entry.senderNumber,
                question = entry.question,
                bypassLoopGuard = true
            )
            _feedbackEvent.value = when (outcome) {
                is ProcessOutcome.Success -> "Đã tạo lại trả lời AI (${outcome.historyEntry.charCount} ký tự)."
                is ProcessOutcome.Error -> outcome.message
                is ProcessOutcome.Blocked -> outcome.reason
                is ProcessOutcome.Disabled -> outcome.reason
                is ProcessOutcome.SkippedLoop -> outcome.reason
            }
        }
    }

    fun markHistoryOpenedSms(entryId: Long) {
        viewModelScope.launch {
            container.smsAssistantEngine.markOpenedInSmsApp(entryId)
            val current = _composer.value.lastResultEntry
            if (current != null && current.id == entryId) {
                _composer.update {
                    it.copy(lastResultEntry = current.copy(status = SmsHistoryStatus.OPENED_SMS.name))
                }
            }
        }
    }

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch {
            container.historyRepository.deleteById(id)
            if (_composer.value.lastResultEntry?.id == id) {
                _composer.update { it.copy(lastResultEntry = null) }
            }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            container.historyRepository.clearAll()
            container.loopGuard.clear()
            _composer.update { it.copy(lastResultEntry = null) }
            _feedbackEvent.value = "Đã xóa toàn bộ lịch sử hỏi đáp."
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateFilter(filter: HistoryFilter) {
        _selectedFilter.value = filter
    }

    fun setAssistantEnabled(enabled: Boolean) {
        container.settingsStore.setAssistantEnabled(enabled)
        syncStatusNotification()
    }

    fun saveApiKey(rawKey: String) {
        container.settingsStore.saveApiKey(rawKey)
        _feedbackEvent.value = if (rawKey.isBlank()) {
            "Đã xóa Groq API Key khỏi bộ nhớ mã hóa."
        } else {
            "Đã mã hóa và lưu Groq API Key an toàn."
        }
        syncStatusNotification()
    }

    fun setGroqModel(model: String) {
        container.settingsStore.setModel(model)
        _feedbackEvent.value = "Đã chuyển model sang: ${model.trim()}"
    }

    fun setMaxReplyChars(maxChars: Int) {
        container.settingsStore.setMaxReplyChars(maxChars)
    }

    fun setLoopCooldownSeconds(seconds: Int) {
        container.settingsStore.setLoopCooldownSeconds(seconds)
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        container.settingsStore.setNotificationsEnabled(enabled)
        syncStatusNotification()
    }

    fun syncStatusNotification() {
        val s = settings.value
        if (s.notificationsEnabled && s.assistantEnabled) {
            container.notificationHelper.showAssistantStatus(
                enabled = true,
                allowedCount = s.allowedNumbers.size,
                hasApiKey = s.hasApiKey
            )
        } else {
            container.notificationHelper.cancelStatus()
        }
    }

    fun testGroqConnection() {
        if (_isTestingConnection.value) return
        viewModelScope.launch {
            refreshConnectivity()
            if (!_isOnline.value) {
                container.settingsStore.updateTestResult(
                    success = false,
                    message = "Không có kết nối Internet. Vui lòng kiểm tra Wi-Fi hoặc 4G.",
                    latencyMs = 0L
                )
                return@launch
            }
            _isTestingConnection.value = true
            val current = settings.value
            when (val res = container.groqRepository.testConnection(current.groqApiKey, current.groqModel)) {
                is GroqResult.Success -> {
                    container.settingsStore.updateTestResult(
                        success = true,
                        message = "Kết nối thành công! AI phản hồi: \"${res.reply}\" (${res.latencyMs} ms)",
                        latencyMs = res.latencyMs
                    )
                }

                is GroqResult.Failure -> {
                    container.settingsStore.updateTestResult(
                        success = false,
                        message = res.errorMessage,
                        latencyMs = res.latencyMs
                    )
                }
            }
            _isTestingConnection.value = false
        }
    }

    fun addAllowedNumber(label: String, phone: String, simSlotLabel: String): String? {
        return when (val result = container.settingsStore.addAllowedNumber(label, phone, simSlotLabel)) {
            is SecureSettingsStore.AddNumberResult.Added -> {
                syncStatusNotification()
                _feedbackEvent.value = "Đã thêm ${result.number.label} (${result.number.phoneNumber})."
                null
            }
            SecureSettingsStore.AddNumberResult.Duplicate -> "Số điện thoại này đã có trong danh sách cho phép."
            SecureSettingsStore.AddNumberResult.InvalidPhone -> "Số điện thoại không hợp lệ. Ví dụ: 0912345678 hoặc +84912345678."
        }
    }

    fun removeAllowedNumber(id: String) {
        container.settingsStore.removeAllowedNumber(id)
        syncStatusNotification()
        _feedbackEvent.value = "Đã xóa số khỏi danh sách cho phép."
    }

    fun buildMaskedApiKey(): String {
        val key = settings.value.groqApiKey
        if (key.isBlank()) return "Chưa thiết lập"
        if (key.length <= 10) return "••••••••"
        return "${key.take(6)}••••${key.takeLast(4)}"
    }

    fun isSenderAllowed(phoneInput: String): Boolean {
        if (phoneInput.isBlank()) return false
        return settings.value.allowedNumbers.any {
            PhoneNumberUtils.matches(it.normalizedDigits, phoneInput)
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}
