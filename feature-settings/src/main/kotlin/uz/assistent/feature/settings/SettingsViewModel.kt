package uz.assistent.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.GitHubConfig
import uz.assistent.domain.model.ImageGenConfig
import uz.assistent.domain.model.MemoryFact
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.SearchConfig
import uz.assistent.domain.model.SttConfig
import uz.assistent.domain.model.SttMode
import uz.assistent.domain.model.ThemeStyle
import uz.assistent.domain.model.TtsProviderType
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.repository.SettingsRepository

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val config: ConfigRepository,
    private val memoryRepository: MemoryRepository,
    private val inspector: ProviderInspector,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val ai: StateFlow<AiConfig> = config.ai
    val capabilities: StateFlow<ProviderCapabilities> = inspector.capabilities
    val modelProfiles: StateFlow<List<ModelProfile>> = config.modelProfiles
    val search: StateFlow<SearchConfig> = config.search
    val voice: StateFlow<VoiceConfig> = config.voice
    val stt: StateFlow<SttConfig> = config.stt
    val imageGen: StateFlow<ImageGenConfig> = config.imageGen
    val github: StateFlow<GitHubConfig> = config.github

    val memoryFacts: StateFlow<List<MemoryFact>> = memoryRepository.facts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        if (config.ai.value.isUsable && !inspector.capabilities.value.tested) {
            viewModelScope.launch { inspector.inspect(config.ai.value) }
        }
    }

    fun saveAi(baseUrl: String, model: String, apiKey: String) {
        val next = AiConfig(baseUrl.trim(), apiKey.trim(), model.trim())
        config.saveAi(next)
        if (next.isUsable) {
            viewModelScope.launch { inspector.inspect(next) }
        }
    }

    fun detectCapabilities(baseUrl: String, model: String, apiKey: String) {
        val target = AiConfig(baseUrl.trim(), apiKey.trim(), model.trim())
        viewModelScope.launch { inspector.inspect(target) }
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
            viewModelScope.launch { inspector.inspect(active) }
        }
    }

    fun deleteModelProfile(id: String) {
        config.deleteModelProfile(id)
    }

    fun saveSearch(tavilyKey: String) {
        config.saveSearch(SearchConfig(tavilyKey.trim()))
    }

    fun saveVoice(
        provider: TtsProviderType,
        baseUrl: String,
        apiKey: String,
        voiceId: String,
        modelId: String,
    ) {
        val current = config.voice.value
        config.saveVoice(
            current.copy(
                provider = provider,
                baseUrl = baseUrl.trim(),
                apiKey = apiKey.trim(),
                voiceId = voiceId.trim(),
                modelId = modelId.trim(),
            ),
        )
    }

    fun saveGitHub(token: String, username: String) {
        config.saveGitHub(GitHubConfig(token.trim(), username.trim()))
    }

    fun saveStt(
        mode: SttMode,
        baseUrl: String,
        apiKey: String,
        model: String,
        language: String,
    ) {
        config.saveStt(
            SttConfig(
                mode = mode,
                baseUrl = baseUrl.trim(),
                apiKey = apiKey.trim(),
                model = model.trim().ifEmpty { "whisper-large-v3-turbo" },
                language = language.trim().ifEmpty { "uz" },
            ),
        )
    }

    fun saveImageGen(
        baseUrl: String,
        apiKey: String,
        model: String,
        size: String,
    ) {
        config.saveImageGen(
            ImageGenConfig(
                baseUrl = baseUrl.trim(),
                apiKey = apiKey.trim(),
                model = model.trim().ifEmpty { "dall-e-3" },
                size = size.trim().ifEmpty { "1024x1024" },
            ),
        )
    }

    fun setThemeStyle(value: ThemeStyle) {
        viewModelScope.launch { repository.setThemeStyle(value) }
    }

    fun setDarkMode(value: DarkMode) {
        viewModelScope.launch { repository.setDarkMode(value) }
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
}
