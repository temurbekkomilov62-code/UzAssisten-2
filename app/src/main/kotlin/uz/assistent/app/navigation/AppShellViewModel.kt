package uz.assistent.app.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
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
import uz.assistent.domain.model.Conversation
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.repository.SettingsRepository

@HiltViewModel
class AppShellViewModel @Inject constructor(
    conversations: ConversationRepository,
    private val settingsRepository: SettingsRepository,
    private val config: ConfigRepository,
    inspector: ProviderInspector,
    private val wakeWordController: WakeWordController,
) : ViewModel() {

    val recentConversations: StateFlow<List<Conversation>> = conversations.conversations()
        .map { list -> list.take(12) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tokenUsage: StateFlow<TokenUsageStats> = settingsRepository.tokenUsage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TokenUsageStats())

    val activeProviderLabel: StateFlow<String> = config.ai
        .map { ai ->
            if (!ai.isUsable) "" else inspector.displayNameForUrl(ai.baseUrl).ifBlank { ai.model }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    private var wasVoiceCallOpen = false

    fun onVoiceCallVisibilityChanged(isOpen: Boolean) {
        if (isOpen == wasVoiceCallOpen) return
        wasVoiceCallOpen = isOpen
        if (isOpen) {
            wakeWordController.pauseForVoiceCall()
        } else {
            viewModelScope.launch {
                val enabled = settingsRepository.settings.first().wakeWordEnabled
                if (enabled && config.wakeWord.value.isConfigured && wakeWordController.isKeywordAssetPresent()) {
                    wakeWordController.resumeAfterVoiceCall()
                }
            }
        }
    }
}
