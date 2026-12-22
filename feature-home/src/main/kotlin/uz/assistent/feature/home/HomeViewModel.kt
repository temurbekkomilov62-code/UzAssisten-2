package uz.assistent.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.DraftPromptRepository
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.ai.WakeWordController
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.ApiConfigPolicy

enum class JarvisWakeStatus {
    ACTIVE,
    NEEDS_KEY,
    MISSING_MODEL,
    DISABLED,
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val config: ConfigRepository,
    private val draftPrompt: DraftPromptRepository,
    settingsRepository: SettingsRepository,
    private val inspector: ProviderInspector,
    private val screenAgentController: ScreenAgentController,
    private val wakeWordController: WakeWordController,
) : ViewModel() {

    val providerModel: StateFlow<String?> = config.ai
        .map { if (it.isUsable) it.model else null }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            config.ai.value.let { if (it.isUsable) it.model else null },
        )

    val providerName: StateFlow<String> = config.ai
        .map { ai ->
            if (!ai.isUsable) "" else inspector.displayNameForUrl(ai.baseUrl)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val capabilities: StateFlow<ProviderCapabilities> = inspector.capabilities

    val tokenUsage: StateFlow<TokenUsageStats> = settingsRepository.tokenUsage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TokenUsageStats())

    private val screenAgentPoll = MutableStateFlow(screenAgentController.isEnabled())
    private val keywordAssetPoll = MutableStateFlow(wakeWordController.isKeywordAssetPresent())

    val isScreenAgentEnabled: StateFlow<Boolean> = combine(
        screenAgentController.isActive,
        screenAgentPoll,
    ) { active, enabled -> active || enabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), screenAgentController.isEnabled())

    val jarvisWakeStatus: StateFlow<JarvisWakeStatus> = combine(
        config.wakeWord,
        settingsRepository.settings.map { it.wakeWordEnabled },
        wakeWordController.isListening,
        keywordAssetPoll,
    ) { wakeCfg, settingOn, listening, _ ->
        val modelPresent = wakeWordController.isModelPresent(wakeCfg.engineType)
        when {
            wakeCfg.engineType == uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE && !wakeCfg.isConfigured ->
                JarvisWakeStatus.NEEDS_KEY
            !modelPresent -> JarvisWakeStatus.MISSING_MODEL
            listening || settingOn -> JarvisWakeStatus.ACTIVE
            else -> JarvisWakeStatus.DISABLED
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        run {
            val initialCfg = config.wakeWord.value
            val initialModelPresent = wakeWordController.isModelPresent(initialCfg.engineType)
            when {
                initialCfg.engineType == uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE && !initialCfg.isConfigured ->
                    JarvisWakeStatus.NEEDS_KEY
                !initialModelPresent -> JarvisWakeStatus.MISSING_MODEL
                wakeWordController.isListening.value -> JarvisWakeStatus.ACTIVE
                else -> JarvisWakeStatus.DISABLED
            }
        },
    )

    val isWakeWordEnabled: StateFlow<Boolean> = jarvisWakeStatus
        .map { it == JarvisWakeStatus.ACTIVE }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val isRealtimeVoice: StateFlow<Boolean> = config.ai
        .map { ApiConfigPolicy.supportsRealtimeVoice(it.model, it.baseUrl) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        if (config.ai.value.isUsable && !inspector.capabilities.value.tested) {
            viewModelScope.launch { inspector.inspect(config.ai.value) }
        }
    }

    fun refreshSystemStatus() {
        screenAgentPoll.value = screenAgentController.isEnabled()
        keywordAssetPoll.value = wakeWordController.isKeywordAssetPresent()
    }

    fun selectModel(modelId: String) {
        val clean = modelId.trim()
        if (clean.isEmpty()) return
        val next = config.ai.value.copy(model = clean)
        config.saveAi(next)
        if (next.isUsable) {
            viewModelScope.launch { inspector.inspect(next) }
        }
    }

    fun prepareLaunch(attachments: List<Attachment>, focus: Focus) {
        draftPrompt.setPending(attachments = attachments, focus = focus, spaceId = null)
    }
}
