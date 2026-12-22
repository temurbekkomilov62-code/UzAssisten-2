package uz.assistent.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.ai.ToolLogRepository
import uz.assistent.domain.model.InstalledPhoneApp
import uz.assistent.domain.model.PhoneAppActionPayload
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.DangerousActionPolicy

data class ConnectedAppsUiState(
    val isLoading: Boolean = true,
    val allApps: List<InstalledPhoneApp> = emptyList(),
    val filteredApps: List<InstalledPhoneApp> = emptyList(),
    val connectedCount: Int = 0,
    val totalCount: Int = 0,
    val searchQuery: String = "",
    val onlyConnected: Boolean = false,
    val autoRunAppActions: Boolean = true,
    val isScreenAgentEnabled: Boolean = false,
    val blockedApps: Set<String> = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
)

@HiltViewModel
class ConnectedAppsViewModel @Inject constructor(
    private val phoneAppsGateway: PhoneAppsGateway,
    private val settingsRepository: SettingsRepository,
    private val screenAgentController: ScreenAgentController,
    private val toolLogRepository: ToolLogRepository,
) : ViewModel() {

    private val rawApps = MutableStateFlow<List<InstalledPhoneApp>>(emptyList())
    private val isLoading = MutableStateFlow(true)
    private val searchQuery = MutableStateFlow("")
    private val onlyConnected = MutableStateFlow(false)
    private val screenAgentPoll = MutableStateFlow(screenAgentController.isEnabled())

    val uiState: StateFlow<ConnectedAppsUiState> = combine(
        combine(isLoading, rawApps, settingsRepository.settings) { loading, apps, settings ->
            Triple(loading, apps, settings)
        },
        searchQuery,
        onlyConnected,
        screenAgentController.isActive,
        screenAgentPoll,
    ) { (loading, apps, settings), query, connectedOnly, bridgeActive, settingsActive ->
        val merged = apps
            .map { app -> app.copy(isConnected = app.packageName in settings.connectedApps) }
            .sortedWith(
                compareByDescending<InstalledPhoneApp> { it.isConnected }
                    .thenByDescending { it.supportedActions.size }
                    .thenBy { it.label.lowercase() },
            )
        val q = query.trim().lowercase()
        val filtered = merged.filter { app ->
            val matchesFilter = !connectedOnly || app.isConnected
            val matchesQuery = q.isEmpty() ||
                app.label.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
        ConnectedAppsUiState(
            isLoading = loading,
            allApps = merged,
            filteredApps = filtered,
            connectedCount = merged.count { it.isConnected },
            totalCount = merged.size,
            searchQuery = query,
            onlyConnected = connectedOnly,
            autoRunAppActions = settings.autoRunAppActions,
            isScreenAgentEnabled = bridgeActive || settingsActive,
            blockedApps = settings.blockedApps,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConnectedAppsUiState())

    init {
        refresh()
    }

    fun refresh() {
        screenAgentPoll.value = screenAgentController.isEnabled()
        viewModelScope.launch {
            isLoading.value = true
            rawApps.value = runCatching { phoneAppsGateway.listInstalledApps() }.getOrDefault(emptyList())
            isLoading.value = false
        }
    }

    fun refreshScreenAgentStatus() {
        screenAgentPoll.value = screenAgentController.isEnabled()
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setOnlyConnected(only: Boolean) {
        onlyConnected.value = only
    }

    fun setAppConnected(packageName: String, connected: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAppConnected(packageName, connected)
        }
    }

    fun setAutoRunAppActions(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoRunAppActions(enabled)
        }
    }

    fun logAppAction(payload: PhoneAppActionPayload, status: String) {
        viewModelScope.launch {
            val rawSummary = buildString {
                append(payload.appLabel.ifBlank { payload.packageName })
                append(" · ")
                append(payload.action)
                if (payload.target.isNotBlank()) append(" → ${payload.target}")
            }
            val rawPayload = "{\"packageName\":\"${payload.packageName}\",\"action\":\"${payload.action}\",\"target\":\"${payload.target}\",\"text\":\"${payload.text}\"}"
            toolLogRepository.log(
                toolName = "connected_app_action",
                actionType = if (status == "BLOCKED") BlockedAppsPolicy.ACTION_TYPE_BLOCKED else "APP_ACTION",
                payload = DangerousActionPolicy.redactPayloadForLog(rawPayload),
                summary = DangerousActionPolicy.redactSummaryForLog(rawSummary),
                status = status,
            )
        }
    }
}
