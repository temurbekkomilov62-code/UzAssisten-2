package uz.assistent.feature.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.ai.ScreenSnapshot
import uz.assistent.domain.ai.WakeWordController
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.DetectedProvider
import uz.assistent.domain.model.DiscoveredModel
import uz.assistent.domain.model.GitHubConfig
import uz.assistent.domain.model.ImageGenConfig
import uz.assistent.domain.model.MemoryFact
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.SearchConfig
import uz.assistent.domain.model.SttConfig
import uz.assistent.domain.model.SttMode
import uz.assistent.domain.model.ThemeStyle
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.TtsProviderType
import uz.assistent.domain.model.UserAccountProfile
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.model.WakeWordConfig
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.ActiveProviderTracker
import uz.assistent.domain.tools.BlockedAppsPolicy

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        ActiveProviderTracker.clear()
    }

    @After
    fun tearDown() {
        ActiveProviderTracker.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun autoConnectKey_detectsProviderConfiguresAutoVoiceAndSelectsRecommendedModel() = runTest(testDispatcher) {
        val cfg = FakeConfigRepository()
        val inspector = FakeProviderInspector(
            nextCapabilities = ProviderCapabilities(
                tested = true,
                reachable = true,
                recommendedChatModel = "openai/gpt-4o",
                models = listOf(DiscoveredModel(id = "openai/gpt-4o", name = "GPT-4o")),
            ),
        )
        val vm = createViewModel(config = cfg, inspector = inspector)

        vm.autoConnectKey("sk-or-v1-test-key-12345")

        assertEquals("https://openrouter.ai/api/v1", cfg.ai.value.baseUrl)
        assertEquals("openai/gpt-4o", cfg.ai.value.model)
        assertEquals(TtsProviderType.AUTO, cfg.voice.value.provider)
        assertEquals(SttMode.AUTO, cfg.stt.value.mode)
        assertTrue(inspector.inspectedConfigs.isNotEmpty())
    }

    @Test
    fun clearApiKey_removesSecretAndClearsActiveProviderTrackerWhileKeepingUrl() = runTest(testDispatcher) {
        val cfg = FakeConfigRepository(
            initialAi = AiConfig(
                baseUrl = "https://api.openai.com/v1",
                apiKey = "sk-secret-keep-safe",
                model = "gpt-4o",
            ),
        )
        ActiveProviderTracker.setActive("OpenAI", isFallback = false)
        val vm = createViewModel(config = cfg)

        vm.clearApiKey()

        assertEquals("", cfg.ai.value.apiKey)
        assertEquals("https://api.openai.com/v1", cfg.ai.value.baseUrl)
        assertEquals("gpt-4o", cfg.ai.value.model)
        assertEquals("", ActiveProviderTracker.activeProviderName.value)
    }

    @Test
    fun wakeWord_requiresKeyBeforeStartingAndStopsWhenKeyCleared() = runTest(testDispatcher) {
        val settings = FakeSettingsRepository()
        val cfg = FakeConfigRepository()
        cfg.saveWakeWord(WakeWordConfig(engineType = uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE))
        val wakeWord = FakeWakeWordController()
        val vm = createViewModel(settings = settings, config = cfg, wakeWordController = wakeWord)

        // Enabling without key is refused and ensures controller stops
        vm.setWakeWordEnabled(true)
        assertFalse(settings.settings.value.wakeWordEnabled)
        assertEquals(0, wakeWord.startCalls)
        assertEquals(1, wakeWord.stopCalls)

        // Save key, enable wake word -> starts service
        vm.saveWakeWordKey("pv-access-key-valid")
        vm.setWakeWordEnabled(true)
        assertTrue(settings.settings.value.wakeWordEnabled)
        assertEquals(1, wakeWord.startCalls)

        // Clearing key disables and stops service
        vm.saveWakeWordKey("")
        assertFalse(settings.settings.value.wakeWordEnabled)
        assertEquals(2, wakeWord.stopCalls)
    }

    @Test
    fun wakeWord_voskEngine_startsWhenModelPresentWithoutPicovoiceKey() = runTest(testDispatcher) {
        val settings = FakeSettingsRepository()
        val cfg = FakeConfigRepository()
        val wakeWord = FakeWakeWordController(assetPresent = true)
        val vm = createViewModel(settings = settings, config = cfg, wakeWordController = wakeWord)

        // Select Vosk engine
        vm.saveWakeWordEngine(uz.assistent.domain.ai.WakeWordEngineType.VOSK)
        assertEquals(uz.assistent.domain.ai.WakeWordEngineType.VOSK, cfg.wakeWord.value.engineType)

        // Enables even without key because model is present
        vm.setWakeWordEnabled(true)
        assertTrue(settings.settings.value.wakeWordEnabled)
        assertEquals(1, wakeWord.startCalls)

        // When model missing, cannot enable
        wakeWord.assetPresent = false
        vm.refreshWakeWordStatus()
        assertFalse(settings.settings.value.wakeWordEnabled)
    }

    @Test
    fun wakeWord_missingVoskModel_refusesEnableAndStopsController() = runTest(testDispatcher) {
        val settings = FakeSettingsRepository()
        val cfg = FakeConfigRepository() // defaults to VOSK
        val wakeWord = FakeWakeWordController(assetPresent = false)
        val vm = createViewModel(settings = settings, config = cfg, wakeWordController = wakeWord)

        assertEquals(uz.assistent.domain.ai.WakeWordEngineType.VOSK, cfg.wakeWord.value.engineType)
        vm.setWakeWordEnabled(true)

        assertFalse(vm.wakeWordAssetPresent.value)
        assertFalse(settings.settings.value.wakeWordEnabled)
        assertEquals(0, wakeWord.startCalls)
        assertEquals(1, wakeWord.stopCalls)
    }

    @Test
    fun wakeWord_sensitivity_isClampedAndPersisted() = runTest(testDispatcher) {
        val cfg = FakeConfigRepository()
        val vm = createViewModel(config = cfg)

        vm.saveWakeWordSensitivity(0.85f)
        assertEquals(0.85f, cfg.wakeWord.value.sensitivity, 0.001f)

        vm.saveWakeWordSensitivity(2.5f)
        assertEquals(WakeWordConfig.MAX_SENSITIVITY, cfg.wakeWord.value.sensitivity, 0.001f)

        vm.saveWakeWordSensitivity(-0.5f)
        assertEquals(WakeWordConfig.MIN_SENSITIVITY, cfg.wakeWord.value.sensitivity, 0.001f)
    }

    @Test
    fun blockedApps_addRemoveAndResetDelegatesToSettingsRepository() = runTest(testDispatcher) {
        val settings = FakeSettingsRepository()
        val vm = createViewModel(settings = settings)
        val job = backgroundScope.launch(testDispatcher) { vm.settings.collect {} }

        vm.setBlockedApp("uz.custom.bank", blocked = true)
        assertTrue("uz.custom.bank" in vm.settings.value.blockedApps)

        vm.setBlockedApp("uz.dida.payme", blocked = false)
        assertFalse("uz.dida.payme" in vm.settings.value.blockedApps)

        vm.resetBlockedApps()
        assertEquals(BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES, vm.settings.value.blockedApps)
        job.cancel()
    }

    @Test
    fun externalTts_savedAndPreservedAcrossAiAutoConnect() = runTest(testDispatcher) {
        val cfg = FakeConfigRepository()
        val vm = createViewModel(config = cfg)

        vm.saveVoiceConfig(
            provider = TtsProviderType.ELEVENLABS,
            baseUrl = "",
            apiKey = "el-secret-1234",
            voiceId = "",
            modelId = "",
        )
        assertEquals(TtsProviderType.ELEVENLABS, cfg.voice.value.provider)
        assertEquals("https://api.elevenlabs.io/v1", cfg.voice.value.baseUrl)
        assertEquals("el-secret-1234", cfg.voice.value.apiKey)

        // Updating chat AI key must preserve user's configured external TTS
        vm.autoConnectKey("sk-or-v1-test-key-9999")
        assertEquals(TtsProviderType.ELEVENLABS, cfg.voice.value.provider)
        assertEquals("el-secret-1234", cfg.voice.value.apiKey)

        vm.clearVoiceApiKey()
        assertEquals("", cfg.voice.value.apiKey)
    }

    @Test
    fun wakeWord_missingPpnAsset_refusesEnableAndStopsController() = runTest(testDispatcher) {
        val settings = FakeSettingsRepository()
        val cfg = FakeConfigRepository()
        cfg.saveWakeWord(WakeWordConfig(engineType = uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE))
        val wakeWord = FakeWakeWordController().apply { assetPresent = false }
        val vm = createViewModel(settings = settings, config = cfg, wakeWordController = wakeWord)

        vm.saveWakeWordKey("pv-access-key-valid")
        vm.setWakeWordEnabled(true)

        assertFalse(vm.wakeWordAssetPresent.value)
        assertFalse(settings.settings.value.wakeWordEnabled)
        assertEquals(0, wakeWord.startCalls)
        assertEquals(1, wakeWord.stopCalls)
    }

    private fun createViewModel(
        settings: FakeSettingsRepository = FakeSettingsRepository(),
        config: FakeConfigRepository = FakeConfigRepository(),
        inspector: FakeProviderInspector = FakeProviderInspector(),
        wakeWordController: FakeWakeWordController = FakeWakeWordController(),
    ): SettingsViewModel = SettingsViewModel(
        repository = settings,
        config = config,
        memoryRepository = FakeMemoryRepository(),
        inspector = inspector,
        screenAgentController = object : ScreenAgentController {
            override val isActive = MutableStateFlow(false)
            override fun isEnabled(): Boolean = false
            override fun readScreen(): ScreenSnapshot? = null
            override fun tap(query: String): Boolean = false
            override fun typeText(text: String, targetFieldQuery: String, submitAfter: Boolean): Boolean = false
            override fun scroll(forward: Boolean): Boolean = false
            override fun pressBack(): Boolean = false
            override fun pressHome(): Boolean = false
        },
        wakeWordController = wakeWordController,
        backupRepository = object : uz.assistent.domain.repository.BackupRepository {
            override suspend fun exportJson(): String = "{}"
            override suspend fun importJson(raw: String): Int = 0
        },
    )

    private class FakeWakeWordController(
        var assetPresent: Boolean = true,
    ) : WakeWordController {
        override val isListening = MutableStateFlow(false)
        override val lastError = MutableStateFlow<String?>(null)
        var startCalls = 0
        var stopCalls = 0
        override fun isKeywordAssetPresent(): Boolean = assetPresent
        override fun isBatteryOptimizationIgnored(): Boolean = true
        override fun start() {
            startCalls++
            isListening.value = true
        }
        override fun stop() {
            stopCalls++
            isListening.value = false
        }
        override fun pauseForVoiceCall() = Unit
        override fun resumeAfterVoiceCall() = Unit
    }

    private class FakeProviderInspector(
        private val nextCapabilities: ProviderCapabilities = ProviderCapabilities(tested = true),
    ) : ProviderInspector {
        override val capabilities = MutableStateFlow(ProviderCapabilities())
        val inspectedConfigs = mutableListOf<AiConfig>()

        override suspend fun inspect(config: AiConfig): ProviderCapabilities {
            inspectedConfigs += config
            capabilities.value = nextCapabilities
            return nextCapabilities
        }

        override fun detectByKey(apiKey: String): DetectedProvider? = when {
            apiKey.startsWith("sk-or-") -> DetectedProvider("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini")
            apiKey.startsWith("sk-") -> DetectedProvider("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini")
            else -> null
        }

        override fun displayNameForUrl(baseUrl: String): String =
            if (baseUrl.contains("openrouter")) "OpenRouter" else "OpenAI"
    }

    private class FakeMemoryRepository : MemoryRepository {
        override fun facts(): Flow<List<MemoryFact>> = emptyFlow()
        override suspend fun snapshot(): List<MemoryFact> = emptyList()
        override suspend fun add(fact: String): Long = 1L
        override suspend fun delete(id: Long) = Unit
        override suspend fun clear() = Unit
    }

    private class FakeConfigRepository(
        initialAi: AiConfig = AiConfig(),
    ) : ConfigRepository {
        override val ai = MutableStateFlow(initialAi)
        override val search = MutableStateFlow(SearchConfig())
        override val voice = MutableStateFlow(VoiceConfig())
        override val stt = MutableStateFlow(SttConfig())
        override val imageGen = MutableStateFlow(ImageGenConfig())
        override val github = MutableStateFlow(GitHubConfig())
        override val wakeWord = MutableStateFlow(WakeWordConfig())
        override val modelProfiles = MutableStateFlow<List<ModelProfile>>(emptyList())
        override fun saveAi(config: AiConfig) { ai.value = config }
        override fun saveSearch(config: SearchConfig) { search.value = config }
        override fun saveVoice(config: VoiceConfig) { voice.value = config }
        override fun saveStt(config: SttConfig) { stt.value = config }
        override fun saveImageGen(config: ImageGenConfig) { imageGen.value = config }
        override fun saveGitHub(config: GitHubConfig) { github.value = config }
        override fun saveWakeWord(config: WakeWordConfig) { wakeWord.value = config }
        override fun saveModelProfile(profile: ModelProfile) = Unit
        override fun deleteModelProfile(id: String) = Unit
        override fun activateModelProfile(id: String) = Unit
    }

    private class FakeSettingsRepository : SettingsRepository {
        override val settings = MutableStateFlow(AppSettings())
        override val tokenUsage = MutableStateFlow(TokenUsageStats())
        override val accountProfile = MutableStateFlow(UserAccountProfile())
        override suspend fun setThemeStyle(value: ThemeStyle) = Unit
        override suspend fun setDarkMode(value: DarkMode) = Unit
        override suspend fun setLanguage(value: AppLanguage) = Unit
        override suspend fun setAgentToolsEnabled(enabled: Boolean) = Unit
        override suspend fun setWebSearchFallbackEnabled(enabled: Boolean) = Unit
        override suspend fun setStreamAnimationsEnabled(enabled: Boolean) = Unit
        override suspend fun setAppConnected(packageName: String, connected: Boolean) = Unit
        override suspend fun setAutoRunAppActions(enabled: Boolean) = Unit
        override suspend fun setWakeWordEnabled(enabled: Boolean) {
            settings.value = settings.value.copy(wakeWordEnabled = enabled)
        }
        override suspend fun setBlockedApp(packageName: String, blocked: Boolean) {
            val cur = settings.value.blockedApps
            val next = if (blocked) cur + packageName else cur - packageName
            settings.value = settings.value.copy(blockedApps = next)
        }
        override suspend fun resetBlockedApps() {
            settings.value = settings.value.copy(blockedApps = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES)
        }
        override suspend fun saveAccountProfile(profile: UserAccountProfile) = Unit
        override suspend fun recordTokenUsage(promptTokens: Long, completionTokens: Long) = Unit
        override suspend fun setTokenBudget(limit: Long) = Unit
        override suspend fun resetTokenUsage() = Unit
    }
}
