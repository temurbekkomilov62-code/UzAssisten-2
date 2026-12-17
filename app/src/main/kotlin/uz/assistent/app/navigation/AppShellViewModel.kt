package uz.assistent.app.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.assistent.domain.ai.CloudAccountState
import uz.assistent.domain.ai.CloudSyncManager
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ConversationRepository
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.model.Conversation
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.repository.SettingsRepository

@HiltViewModel
class AppShellViewModel @Inject constructor(
    conversations: ConversationRepository,
    settingsRepository: SettingsRepository,
    config: ConfigRepository,
    inspector: ProviderInspector,
    private val cloudSyncManager: CloudSyncManager,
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

    val cloudAccount: StateFlow<CloudAccountState> = cloudSyncManager.accountState

    fun syncCloudNow() {
        viewModelScope.launch { cloudSyncManager.syncAllNow() }
    }
}
