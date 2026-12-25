package uz.assistent.app.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ConversationRepository
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.WakeWordController
import uz.assistent.domain.auth.AuthRepository
import uz.assistent.domain.auth.AuthSessionState
import uz.assistent.domain.auth.UserAccount
import uz.assistent.domain.model.Conversation
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.repository.SettingsRepository

@HiltViewModel
class AppShellViewModel @Inject constructor(
    private val conversations: ConversationRepository,
    private val settingsRepository: SettingsRepository,
    private val config: ConfigRepository,
    inspector: ProviderInspector,
    private val wakeWordController: WakeWordController,
    private val authRepository: AuthRepository,
) : ViewModel() {

    val authState: StateFlow<AuthSessionState> = authRepository.authState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AuthSessionState.Loading)

    val currentUser: StateFlow<UserAccount?> = authRepository.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
        }
    }

    fun updateProfile(
        name: String,
        avatarPath: String?,
        onResult: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val user = currentUser.value
                ?: authRepository.currentUser.first()
                ?: run {
                    onResult(false)
                    return@launch
                }
            val res = authRepository.updateProfile(
                userId = user.id,
                name = name,
                avatarPath = avatarPath,
            )
            onResult(res is uz.assistent.domain.auth.AuthResult.Success)
        }
    }

    val recentConversations: StateFlow<List<Conversation>> = conversations.conversations()
        .map { list ->
            list.sortedWith(
                compareByDescending<Conversation> { it.pinned }.thenByDescending { it.updatedAt },
            ).take(12)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setConversationPinned(id: Long, pinned: Boolean) {
        viewModelScope.launch { conversations.setPinned(id, pinned) }
    }

    fun renameConversation(id: Long, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { conversations.rename(id, clean) }
    }

    fun deleteConversation(id: Long) {
        viewModelScope.launch { conversations.delete(id) }
    }

    val tokenUsage: StateFlow<TokenUsageStats> = settingsRepository.tokenUsage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TokenUsageStats())

    val activeProviderLabel: StateFlow<String> = config.ai
        .map { ai ->
            if (!ai.isUsable) "" else inspector.displayNameForUrl(ai.baseUrl).ifBlank { ai.model }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    private var isVoiceCallOpen = false
    private var isInlineMicActive = false
    private var resumeJob: Job? = null

    fun syncWakeWordOnStart() {
        viewModelScope.launch {
            val enabled = settingsRepository.settings.first().wakeWordEnabled
            val cfg = config.wakeWord.value
            val modelPresent = wakeWordController.isModelPresent(cfg.engineType)
            val ready = when (cfg.engineType) {
                uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE -> cfg.isConfigured && modelPresent
                uz.assistent.domain.ai.WakeWordEngineType.VOSK -> modelPresent
            }
            if (enabled && !ready) {
                settingsRepository.setWakeWordEnabled(false)
                wakeWordController.stop()
            } else if (enabled && !isVoiceCallOpen && !isInlineMicActive &&
                !wakeWordController.isListening.value && !wakeWordController.isLoading.value
            ) {
                wakeWordController.start()
            }
        }
    }

    fun onVoiceCallVisibilityChanged(isOpen: Boolean) {
        if (isOpen == isVoiceCallOpen) return
        isVoiceCallOpen = isOpen
        syncWakeWordMicOwnership()
    }

    fun onInlineMicActiveChanged(isActive: Boolean) {
        if (isActive == isInlineMicActive) return
        isInlineMicActive = isActive
        syncWakeWordMicOwnership()
    }

    private fun syncWakeWordMicOwnership() {
        resumeJob?.cancel()
        if (isVoiceCallOpen || isInlineMicActive) {
            wakeWordController.pauseForVoiceCall()
        } else {
            resumeJob = viewModelScope.launch {
                delay(MIC_RELEASE_HANDOFF_DELAY_MS)
                if (isVoiceCallOpen || isInlineMicActive) return@launch
                val enabled = settingsRepository.settings.first().wakeWordEnabled
                val cfg = config.wakeWord.value
                val modelPresent = wakeWordController.isModelPresent(cfg.engineType)
                val canRun = when (cfg.engineType) {
                    uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE -> cfg.isConfigured && modelPresent
                    uz.assistent.domain.ai.WakeWordEngineType.VOSK -> modelPresent
                }
                if (enabled && canRun) {
                    wakeWordController.resumeAfterVoiceCall()
                }
            }
        }
    }

    companion object {
        const val MIC_RELEASE_HANDOFF_DELAY_MS = 250L
    }
}
