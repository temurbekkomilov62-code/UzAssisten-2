package uz.assistent.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.ai.WakeWordController
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.DetectedProvider
import uz.assistent.domain.model.GitHubConfig
import uz.assistent.domain.model.SearchConfig
import uz.assistent.domain.model.ThemeStyle
import uz.assistent.domain.model.ImageGenConfig
import uz.assistent.domain.model.MemoryFact
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.SttConfig
import uz.assistent.domain.model.SttMode
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.TtsProviderType
import uz.assistent.domain.model.UserAccountProfile
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.model.WakeWordConfig
import uz.assistent.domain.repository.BackupRepository
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.ActiveProviderTracker

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val config: ConfigRepository,
    private val memoryRepository: MemoryRepository,
    private val inspector: ProviderInspector,
    private val screenAgentController: ScreenAgentController,
    private val wakeWordController: WakeWordController,
    private val backupRepository: BackupRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val accountProfile: StateFlow<UserAccountProfile> = repository.accountProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserAccountProfile())

    val tokenUsage: StateFlow<TokenUsageStats> = repository.tokenUsage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TokenUsageStats())

    private val screenAgentPoll = MutableStateFlow(screenAgentController.isEnabled())
    val isScreenAgentEnabled: StateFlow<Boolean> = combine(
        screenAgentController.isActive,
        screenAgentPoll,
    ) { active, enabled -> active || enabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), screenAgentController.isEnabled())

    val ai: StateFlow<AiConfig> = config.ai
    val voice: StateFlow<VoiceConfig> = config.voice
    val stt: StateFlow<SttConfig> = config.stt
    val activeProviderName: StateFlow<String> = ActiveProviderTracker.activeProviderName
    val isUsingFallback: StateFlow<Boolean> = ActiveProviderTracker.usingFallback
    val wakeWordConfig: StateFlow<WakeWordConfig> = config.wakeWord
    val isWakeWordListening: StateFlow<Boolean> = wakeWordController.isListening
    val isWakeWordLoading: StateFlow<Boolean> = wakeWordController.isLoading
    val wakeWordError: StateFlow<String?> = wakeWordController.lastError
    val capabilities: StateFlow<ProviderCapabilities> = inspector.capabilities
    val modelProfiles: StateFlow<List<ModelProfile>> = config.modelProfiles
    val search: StateFlow<SearchConfig> = config.search
    val github: StateFlow<GitHubConfig> = config.github

    private val _wakeWordAssetPresent = MutableStateFlow(wakeWordController.isKeywordAssetPresent())
    val wakeWordAssetPresent: StateFlow<Boolean> = _wakeWordAssetPresent

    private val _batteryOptimizationIgnored = MutableStateFlow(wakeWordController.isBatteryOptimizationIgnored())
    val batteryOptimizationIgnored: StateFlow<Boolean> = _batteryOptimizationIgnored

    val memoryFacts: StateFlow<List<MemoryFact>> = memoryRepository.facts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var inspectJob: Job? = null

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
        // Preserve explicitly configured external TTS/STT endpoints; default clean configs to Auto mode
        val currentVoice = config.voice.value
        if (currentVoice.provider == TtsProviderType.AUTO &&
            currentVoice.baseUrl.isBlank() &&
            currentVoice.apiKey.isBlank()
        ) {
            config.saveVoice(VoiceConfig(provider = TtsProviderType.AUTO))
        }
        val currentStt = config.stt.value
        if (currentStt.mode == SttMode.AUTO &&
            currentStt.baseUrl.isBlank() &&
            currentStt.apiKey.isBlank()
        ) {
            config.saveStt(SttConfig(mode = SttMode.AUTO))
        }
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
    }

    fun detectCapabilities(baseUrl: String, model: String, apiKey: String) {
        val target = AiConfig(baseUrl.trim(), apiKey.trim(), model.trim())
        inspectJob?.cancel()
        inspectJob = viewModelScope.launch {
            val caps = inspector.inspect(target)
            if (!caps.reachable) return@launch
            val bestModel = caps.recommendedChatModel.trim()
            if (bestModel.isBlank()) return@launch
            val currentModel = target.model
            val modelExists = caps.models.any { it.id.equals(currentModel, ignoreCase = true) }
            if (currentModel.isBlank() || !modelExists) {
                val updated = target.copy(model = bestModel)
                config.saveAi(updated)
                inspector.inspect(updated)
            } else if (caps.activeModel != currentModel) {
                config.saveAi(target.copy(model = caps.activeModel))
            }
        }
    }

    fun clearApiKey() {
        inspectJob?.cancel()
        val current = config.ai.value
        config.saveAi(current.copy(apiKey = ""))
        ActiveProviderTracker.clear()
        viewModelScope.launch { inspector.inspect(current.copy(apiKey = "")) }
    }

    fun selectModel(modelId: String) {
        val cleanId = modelId.trim()
        if (cleanId.isEmpty()) return
        val current = config.ai.value
        config.saveAi(current.copy(model = cleanId))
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

    fun setResponseLanguage(value: AppLanguage) {
        viewModelScope.launch { repository.setResponseLanguage(value) }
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

    fun setAutoSpeakReplies(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoSpeakReplies(enabled) }
    }

    fun setMultiAgentEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setMultiAgentEnabled(enabled) }
    }

    fun setScreenIndicatorEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setScreenIndicatorEnabled(enabled) }
    }

    fun setDarkMode(value: DarkMode) {
        viewModelScope.launch { repository.setDarkMode(value) }
    }

    fun setThemeStyle(value: ThemeStyle) {
        viewModelScope.launch { repository.setThemeStyle(value) }
    }

    fun saveSearchKey(tavilyKey: String) {
        val current = config.search.value
        config.saveSearch(SearchConfig(tavilyKey = tavilyKey.trim().ifBlank { current.tavilyKey }))
    }

    fun saveGitHub(token: String, username: String) {
        val current = config.github.value
        config.saveGitHub(
            GitHubConfig(
                token = token.trim().ifBlank { current.token },
                defaultUsername = username.trim(),
            ),
        )
    }

    fun addMemory(fact: String) {
        if (fact.isBlank()) return
        viewModelScope.launch { memoryRepository.add(fact) }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { memoryRepository.delete(id) }
    }

    fun saveAccountProfile(
        displayName: String,
        email: String,
        phone: String,
        roleOrBio: String,
    ) {
        viewModelScope.launch {
            repository.saveAccountProfile(
                UserAccountProfile(
                    displayName = displayName.trim(),
                    email = email.trim(),
                    phone = phone.trim(),
                    roleOrBio = roleOrBio.trim(),
                ),
            )
        }
    }

    fun refreshScreenAgentStatus() {
        screenAgentPoll.value = screenAgentController.isEnabled()
    }

    fun saveWakeWordKey(accessKey: String) {
        val clean = accessKey.trim()
        val current = config.wakeWord.value
        config.saveWakeWord(current.copy(accessKey = clean))
        if (clean.isEmpty() && current.engineType == uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE) {
            viewModelScope.launch { repository.setWakeWordEnabled(false) }
            wakeWordController.stop()
        }
    }

    fun saveWakeWordEngine(type: uz.assistent.domain.ai.WakeWordEngineType) {
        val current = config.wakeWord.value
        config.saveWakeWord(current.copy(engineType = type))
        refreshWakeWordStatus()
    }

    fun saveWakeWordSensitivity(sensitivity: Float) {
        val clamped = sensitivity.coerceIn(WakeWordConfig.MIN_SENSITIVITY, WakeWordConfig.MAX_SENSITIVITY)
        val current = config.wakeWord.value
        config.saveWakeWord(current.copy(sensitivity = clamped))
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        val cfg = config.wakeWord.value
        val modelPresent = wakeWordController.isModelPresent(cfg.engineType)
        _wakeWordAssetPresent.value = modelPresent
        val canEnable = when (cfg.engineType) {
            uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE -> cfg.isConfigured && modelPresent
            uz.assistent.domain.ai.WakeWordEngineType.VOSK -> modelPresent
        }
        if (enabled && !canEnable) {
            viewModelScope.launch { repository.setWakeWordEnabled(false) }
            wakeWordController.stop()
            return
        }
        viewModelScope.launch { repository.setWakeWordEnabled(enabled) }
        if (enabled) {
            wakeWordController.start()
        } else {
            wakeWordController.stop()
        }
    }

    fun refreshWakeWordStatus() {
        val cfg = config.wakeWord.value
        val modelPresent = wakeWordController.isModelPresent(cfg.engineType)
        _wakeWordAssetPresent.value = modelPresent
        _batteryOptimizationIgnored.value = wakeWordController.isBatteryOptimizationIgnored()
        val canRun = when (cfg.engineType) {
            uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE -> cfg.isConfigured && modelPresent
            uz.assistent.domain.ai.WakeWordEngineType.VOSK -> modelPresent
        }
        if (!canRun) {
            viewModelScope.launch { repository.setWakeWordEnabled(false) }
            wakeWordController.stop()
        }
    }

    fun setBlockedApp(packageName: String, blocked: Boolean) {
        viewModelScope.launch { repository.setBlockedApp(packageName, blocked) }
    }

    fun resetBlockedApps() {
        viewModelScope.launch { repository.resetBlockedApps() }
    }

    fun saveVoiceConfig(
        provider: TtsProviderType,
        baseUrl: String,
        apiKey: String,
        voiceId: String,
        modelId: String,
    ) {
        val current = config.voice.value
        val cleanKey = apiKey.trim().ifBlank { current.apiKey }
        val defaultUrl = when (provider) {
            TtsProviderType.ELEVENLABS -> "https://api.elevenlabs.io/v1"
            TtsProviderType.OPENAI_COMPAT -> config.ai.value.baseUrl.ifBlank { "https://api.openai.com/v1" }
            else -> ""
        }
        val cleanUrl = if (provider == TtsProviderType.SYSTEM) "" else baseUrl.trim().ifBlank { defaultUrl }
        config.saveVoice(
            current.copy(
                provider = provider,
                baseUrl = cleanUrl,
                apiKey = cleanKey,
                voiceId = voiceId.trim().ifBlank {
                    if (provider == TtsProviderType.ELEVENLABS) "JBFqnCBsd6RMkjVDRZzb" else "alloy"
                },
                modelId = modelId.trim().ifBlank {
                    if (provider == TtsProviderType.ELEVENLABS) "eleven_multilingual_v2" else "tts-1"
                },
            ),
        )
    }

    fun clearVoiceApiKey() {
        config.saveVoice(config.voice.value.copy(apiKey = ""))
    }

    fun saveSttConfig(
        mode: SttMode,
        baseUrl: String,
        apiKey: String,
        model: String,
    ) {
        val current = config.stt.value
        val cleanKey = apiKey.trim().ifBlank { current.apiKey }
        config.saveStt(
            current.copy(
                mode = mode,
                baseUrl = if (mode == SttMode.SYSTEM) "" else baseUrl.trim(),
                apiKey = cleanKey,
                model = model.trim().ifBlank { "whisper-large-v3-turbo" },
            ),
        )
    }

    fun clearSttApiKey() {
        config.saveStt(config.stt.value.copy(apiKey = ""))
    }

    suspend fun exportBackupJson(): String = backupRepository.exportJson()

    suspend fun importBackupJson(raw: String): Result<Int> = runCatching { backupRepository.importJson(raw) }
}
