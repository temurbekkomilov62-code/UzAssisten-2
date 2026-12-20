package uz.assistent.data.config

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.GitHubConfig
import uz.assistent.domain.model.ImageGenConfig
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.SearchConfig
import uz.assistent.domain.model.SttConfig
import uz.assistent.domain.model.SttMode
import uz.assistent.domain.model.TtsProviderType
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.model.WakeWordConfig

/** API kalitlar va qo'shimcha model profillari EncryptedSharedPreferences da saqlanadi. */
@Singleton
class SecureConfigRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : ConfigRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val profilesSerializer = ListSerializer(ModelProfile.serializer())

    private val prefs: SharedPreferences? by lazy {
        runCatching {
            val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                context,
                "uz_secure_config",
                key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrNull()
    }

    private val _ai = MutableStateFlow(loadAi())
    private val _search = MutableStateFlow(loadSearch())
    private val _voice = MutableStateFlow(loadVoice())
    private val _stt = MutableStateFlow(loadStt())
    private val _imageGen = MutableStateFlow(loadImageGen())
    private val _github = MutableStateFlow(loadGitHub())
    private val _wakeWord = MutableStateFlow(loadWakeWord())
    private val _profiles = MutableStateFlow(loadProfiles())

    override val ai: StateFlow<AiConfig> = _ai
    override val search: StateFlow<SearchConfig> = _search
    override val voice: StateFlow<VoiceConfig> = _voice
    override val stt: StateFlow<SttConfig> = _stt
    override val imageGen: StateFlow<ImageGenConfig> = _imageGen
    override val github: StateFlow<GitHubConfig> = _github
    override val wakeWord: StateFlow<WakeWordConfig> = _wakeWord
    override val modelProfiles: StateFlow<List<ModelProfile>> = _profiles

    override fun saveAi(config: AiConfig) {
        _ai.value = config
        prefs?.edit()
            ?.putString("ai_base_url", config.baseUrl)
            ?.putString("ai_api_key", config.apiKey)
            ?.putString("ai_model", config.model)
            ?.apply()
    }

    override fun saveSearch(config: SearchConfig) {
        _search.value = config
        prefs?.edit()?.putString("tavily_key", config.tavilyKey)?.apply()
    }

    override fun saveVoice(config: VoiceConfig) {
        _voice.value = config
        prefs?.edit()
            ?.putString("voice_provider", config.provider.name)
            ?.putString("voice_base_url", config.baseUrl)
            ?.putString("voice_api_key", config.apiKey)
            ?.putString("voice_id", config.voiceId)
            ?.putString("voice_model_id", config.modelId)
            ?.putString("voice_cloned_name", config.clonedVoiceName)
            ?.putString("voice_local_sample", config.localSamplePath)
            ?.apply()
    }

    override fun saveStt(config: SttConfig) {
        _stt.value = config
        prefs?.edit()
            ?.putString("stt_mode", config.mode.name)
            ?.putString("stt_base_url", config.baseUrl)
            ?.putString("stt_api_key", config.apiKey)
            ?.putString("stt_model", config.model)
            ?.putString("stt_language", config.language)
            ?.apply()
    }

    override fun saveImageGen(config: ImageGenConfig) {
        _imageGen.value = config
        prefs?.edit()
            ?.putString("img_base_url", config.baseUrl)
            ?.putString("img_api_key", config.apiKey)
            ?.putString("img_model", config.model)
            ?.putString("img_size", config.size)
            ?.apply()
    }

    override fun saveGitHub(config: GitHubConfig) {
        _github.value = config
        prefs?.edit()
            ?.putString("github_token", config.token)
            ?.putString("github_username", config.defaultUsername)
            ?.apply()
    }

    override fun saveWakeWord(config: WakeWordConfig) {
        val clean = config.copy(
            accessKey = config.accessKey.trim(),
            sensitivity = config.sensitivity.coerceIn(WakeWordConfig.MIN_SENSITIVITY, WakeWordConfig.MAX_SENSITIVITY),
        )
        _wakeWord.value = clean
        prefs?.edit()
            ?.putString("wake_word_engine_type", clean.engineType.name)
            ?.putString("picovoice_access_key", clean.accessKey)
            ?.putFloat("wake_word_sensitivity", clean.sensitivity)
            ?.apply()
    }

    override fun saveModelProfile(profile: ModelProfile) {
        val current = _profiles.value.toMutableList()
        val idx = current.indexOfFirst { it.id == profile.id }
        if (idx >= 0) current[idx] = profile else current.add(0, profile)
        persistProfiles(current)
    }

    override fun deleteModelProfile(id: String) {
        val updated = _profiles.value.filterNot { it.id == id }
        persistProfiles(updated)
    }

    override fun activateModelProfile(id: String) {
        val target = _profiles.value.firstOrNull { it.id == id } ?: return
        saveAi(target.toAiConfig())
    }

    private fun persistProfiles(list: List<ModelProfile>) {
        _profiles.value = list
        prefs?.edit()?.putString("model_profiles_json", json.encodeToString(profilesSerializer, list))?.apply()
    }

    private fun loadAi(): AiConfig {
        val p = prefs ?: return AiConfig()
        val d = AiConfig()
        return AiConfig(
            baseUrl = p.getString("ai_base_url", d.baseUrl) ?: d.baseUrl,
            apiKey = p.getString("ai_api_key", "") ?: "",
            model = p.getString("ai_model", d.model) ?: d.model,
        )
    }

    private fun loadSearch(): SearchConfig =
        SearchConfig(tavilyKey = prefs?.getString("tavily_key", "") ?: "")

    private fun loadVoice(): VoiceConfig {
        val p = prefs ?: return VoiceConfig()
        val d = VoiceConfig()
        val provider = TtsProviderType.entries.firstOrNull {
            it.name == p.getString("voice_provider", d.provider.name)
        } ?: d.provider
        return VoiceConfig(
            provider = provider,
            baseUrl = p.getString("voice_base_url", d.baseUrl) ?: d.baseUrl,
            apiKey = p.getString("voice_api_key", "") ?: "",
            voiceId = p.getString("voice_id", d.voiceId) ?: d.voiceId,
            modelId = p.getString("voice_model_id", d.modelId) ?: d.modelId,
            clonedVoiceName = p.getString("voice_cloned_name", "") ?: "",
            localSamplePath = p.getString("voice_local_sample", "") ?: "",
        )
    }

    private fun loadStt(): SttConfig {
        val p = prefs ?: return SttConfig()
        val d = SttConfig()
        val mode = SttMode.entries.firstOrNull { it.name == p.getString("stt_mode", d.mode.name) } ?: d.mode
        return SttConfig(
            mode = mode,
            baseUrl = p.getString("stt_base_url", d.baseUrl) ?: d.baseUrl,
            apiKey = p.getString("stt_api_key", "") ?: "",
            model = p.getString("stt_model", d.model) ?: d.model,
            language = p.getString("stt_language", d.language) ?: d.language,
        )
    }

    private fun loadImageGen(): ImageGenConfig {
        val p = prefs ?: return ImageGenConfig()
        val d = ImageGenConfig()
        return ImageGenConfig(
            baseUrl = p.getString("img_base_url", d.baseUrl) ?: d.baseUrl,
            apiKey = p.getString("img_api_key", "") ?: "",
            model = p.getString("img_model", d.model) ?: d.model,
            size = p.getString("img_size", d.size) ?: d.size,
        )
    }

    private fun loadGitHub(): GitHubConfig {
        val p = prefs ?: return GitHubConfig()
        return GitHubConfig(
            token = p.getString("github_token", "") ?: "",
            defaultUsername = p.getString("github_username", "") ?: "",
        )
    }

    private fun loadWakeWord(): WakeWordConfig {
        val p = prefs ?: return WakeWordConfig()
        val defaultEngine = uz.assistent.domain.ai.WakeWordEngineType.VOSK
        val engineType = uz.assistent.domain.ai.WakeWordEngineType.entries.firstOrNull {
            it.name == p.getString("wake_word_engine_type", defaultEngine.name)
        } ?: defaultEngine
        val sensitivity = p.getFloat("wake_word_sensitivity", WakeWordConfig.DEFAULT_SENSITIVITY)
            .coerceIn(WakeWordConfig.MIN_SENSITIVITY, WakeWordConfig.MAX_SENSITIVITY)
        return WakeWordConfig(
            engineType = engineType,
            accessKey = p.getString("picovoice_access_key", "") ?: "",
            sensitivity = sensitivity,
        )
    }

    private fun loadProfiles(): List<ModelProfile> {
        val raw = prefs?.getString("model_profiles_json", null) ?: return emptyList()
        return runCatching { json.decodeFromString(profilesSerializer, raw) }.getOrDefault(emptyList())
    }
}
