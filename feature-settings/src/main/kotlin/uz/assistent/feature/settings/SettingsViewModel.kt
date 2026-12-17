package uz.assistent.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.assistent.domain.ai.CloudAccountState
import uz.assistent.domain.ai.CloudSyncManager
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.DetectedProvider
import uz.assistent.domain.model.ImageGenConfig
import uz.assistent.domain.model.MemoryFact
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.SttConfig
import uz.assistent.domain.model.SttMode
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.TtsProviderType
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.ScreenAgentBridge

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val config: ConfigRepository,
    private val memoryRepository: MemoryRepository,
    private val inspector: ProviderInspector,
    private val cloudSyncManager: CloudSyncManager,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val tokenUsage: StateFlow<TokenUsageStats> = repository.tokenUsage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TokenUsageStats())

    val ai: StateFlow<AiConfig> = config.ai
    val imageGen: StateFlow<ImageGenConfig> = config.imageGen
    val stt: StateFlow<SttConfig> = config.stt
    val voice: StateFlow<VoiceConfig> = config.voice
    val capabilities: StateFlow<ProviderCapabilities> = inspector.capabilities
    val isScreenAgentEnabled: StateFlow<Boolean> = ScreenAgentBridge.isServiceEnabled
    val modelProfiles: StateFlow<List<ModelProfile>> = config.modelProfiles
    val cloudAccount: StateFlow<CloudAccountState> = cloudSyncManager.accountState

    val memoryFacts: StateFlow<List<MemoryFact>> = memoryRepository.facts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var inspectJob: Job? = null

    init {
        if (config.ai.value.isUsable && !inspector.capabilities.value.tested) {
            inspectJob = viewModelScope.launch { inspector.inspect(config.ai.value) }
        }
    }

    fun detectProviderForKey(apiKey: String): DetectedProvider? = inspector.detectByKey(apiKey)

    fun providerDisplayName(baseUrl: String): String = inspector.displayNameForUrl(baseUrl)

    fun autoConnectKey(apiKey: String, customBaseUrl: String? = null, customModel: String? = null) {
        val cleanKey = apiKey.trim()
        val detected = inspector.detectByKey(cleanKey)
        val cleanCustomUrl = customBaseUrl?.trim().orEmpty()
        val resolvedUrl = when {
            detected != null && cleanCustomUrl.isBlank() -> detected.baseUrl
            cleanCustomUrl.isNotBlank() -> cleanCustomUrl
            detected != null -> detected.baseUrl
            else -> config.ai.value.baseUrl
        }
        val cleanCustomModel = customModel?.trim().orEmpty()
        val resolvedModel = when {
            cleanCustomModel.isNotBlank() && (detected == null || resolvedUrl == config.ai.value.baseUrl) -> cleanCustomModel
            detected != null -> detected.defaultModel
            else -> config.ai.value.model
        }
        if (resolvedUrl.isBlank()) return
        if (cleanKey.isBlank() && !VoiceConfig.isLocalUrl(resolvedUrl)) return

        val initialConfig = AiConfig(baseUrl = resolvedUrl, apiKey = cleanKey, model = resolvedModel)
        config.saveAi(initialConfig)
        // Unify voice, STT, and image generation in full Auto mode so 1 key powers everything
        config.saveVoice(VoiceConfig(provider = TtsProviderType.AUTO))
        config.saveStt(SttConfig(mode = SttMode.AUTO))
        config.saveImageGen(ImageGenConfig())

        inspectJob?.cancel()
        inspectJob = viewModelScope.launch {
            val caps = inspector.inspect(initialConfig)
            val bestModel = caps.recommendedChatModel
            val currentExists = caps.models.any { it.id.equals(initialConfig.model, ignoreCase = true) }
            if (caps.reachable && bestModel.isNotBlank() && (!currentExists || initialConfig.model.isBlank())) {
                val updated = initialConfig.copy(model = bestModel)
                config.saveAi(updated)
                inspector.inspect(updated)
            }
        }
    }

    fun saveAi(baseUrl: String, model: String, apiKey: String) {
        val next = AiConfig(baseUrl.trim(), apiKey.trim(), model.trim())
        config.saveAi(next)
        if (next.isUsable) {
            inspectJob?.cancel()
            inspectJob = viewModelScope.launch { inspector.inspect(next) }
        }
    }

    fun detectCapabilities(baseUrl: String, model: String, apiKey: String) {
        val target = AiConfig(baseUrl.trim(), apiKey.trim(), model.trim())
        inspectJob?.cancel()
        inspectJob = viewModelScope.launch { inspector.inspect(target) }
    }

    fun selectModel(modelId: String) {
        val cleanId = modelId.trim()
        if (cleanId.isEmpty()) return
        val current = config.ai.value
        val updated = current.copy(model = cleanId)
        config.saveAi(updated)
        if (updated.isUsable) {
            inspectJob?.cancel()
            inspectJob = viewModelScope.launch { inspector.inspect(updated) }
        }
    }

    fun selectImageModel(modelId: String) {
        val cleanId = modelId.trim()
        if (cleanId.isEmpty() || cleanId == "AUTO") {
            config.saveImageGen(ImageGenConfig())
        } else {
            val cur = config.ai.value
            config.saveImageGen(
                ImageGenConfig(
                    baseUrl = cur.baseUrl,
                    apiKey = cur.apiKey,
                    model = cleanId,
                ),
            )
        }
    }

    fun selectSttModel(modelId: String) {
        val cleanId = modelId.trim()
        when {
            cleanId == "SYSTEM" -> config.saveStt(SttConfig(mode = SttMode.SYSTEM))
            cleanId.isEmpty() || cleanId == "AUTO" -> config.saveStt(SttConfig(mode = SttMode.AUTO))
            else -> {
                val cur = config.ai.value
                config.saveStt(
                    SttConfig(
                        mode = SttMode.CLOUD_WHISPER,
                        baseUrl = cur.baseUrl,
                        apiKey = cur.apiKey,
                        model = cleanId,
                    ),
                )
            }
        }
    }

    fun selectTtsModel(modelId: String) {
        val cleanId = modelId.trim()
        when {
            cleanId == "SYSTEM" -> config.saveVoice(VoiceConfig(provider = TtsProviderType.SYSTEM))
            cleanId.isEmpty() || cleanId == "AUTO" -> config.saveVoice(VoiceConfig(provider = TtsProviderType.AUTO))
            else -> {
                val cur = config.ai.value
                config.saveVoice(
                    VoiceConfig(
                        provider = TtsProviderType.OPENAI_COMPAT,
                        baseUrl = cur.baseUrl,
                        apiKey = cur.apiKey,
                        modelId = cleanId,
                    ),
                )
            }
        }
    }

    fun saveModelProfile(
        name: String,
        baseUrl: String,
        model: String,
        apiKey: String,
        isFallback: Boolean,
    ) {
        val cleanModel = model.trim()
        val cleanUrl = baseUrl.trim()
        if (cleanModel.isEmpty() || cleanUrl.isEmpty()) return
        val cleanName = name.trim().ifEmpty { cleanModel }
        config.saveModelProfile(
            ModelProfile(
                id = UUID.randomUUID().toString(),
                name = cleanName,
                baseUrl = cleanUrl,
                model = cleanModel,
                apiKey = apiKey.trim(),
                isFallback = isFallback,
            ),
        )
    }

    fun toggleProfileFallback(profile: ModelProfile) {
        config.saveModelProfile(profile.copy(isFallback = !profile.isFallback))
    }

    fun activateModelProfile(id: String) {
        config.activateModelProfile(id)
        val active = config.ai.value
        if (active.isUsable) {
            inspectJob?.cancel()
            inspectJob = viewModelScope.launch { inspector.inspect(active) }
        }
    }

    fun deleteModelProfile(id: String) {
        config.deleteModelProfile(id)
    }

    fun setTokenBudget(limit: Long) {
        viewModelScope.launch { repository.setTokenBudget(limit) }
    }

    fun resetTokenUsage() {
        viewModelScope.launch { repository.resetTokenUsage() }
    }

    fun setLanguage(value: AppLanguage) {
        viewModelScope.launch { repository.setLanguage(value) }
        val locales = if (value.tag.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(value.tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun setAgentToolsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setAgentToolsEnabled(enabled) }
    }

    fun setWebSearchFallbackEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setWebSearchFallbackEnabled(enabled) }
    }

    fun setStreamAnimationsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setStreamAnimationsEnabled(enabled) }
    }

    fun addMemory(fact: String) {
        if (fact.isBlank()) return
        viewModelScope.launch { memoryRepository.add(fact) }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { memoryRepository.delete(id) }
    }

    fun syncCloudNow() {
        viewModelScope.launch { cloudSyncManager.syncAllNow() }
    }

    fun clearCloudError() {
        viewModelScope.launch { cloudSyncManager.clearCloudError() }
    }
}
