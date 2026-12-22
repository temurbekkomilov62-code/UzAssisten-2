package uz.assistent.feature.home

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
import org.junit.Before
import org.junit.Test
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.DraftPromptRepository
import uz.assistent.domain.ai.PendingDraft
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.ai.ScreenSnapshot
import uz.assistent.domain.ai.WakeWordController
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.GitHubConfig
import uz.assistent.domain.model.ImageGenConfig
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.SearchConfig
import uz.assistent.domain.model.SttConfig
import uz.assistent.domain.model.ThemeStyle
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.UserAccountProfile
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.model.WakeWordConfig
import uz.assistent.domain.repository.SettingsRepository

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun jarvisWakeStatus_reflectsMissingKeyMissingModelDisabledAndActive() = runTest(testDispatcher) {
        val cfg = FakeConfigRepository()
        cfg.saveWakeWord(WakeWordConfig(engineType = uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE))
        val settings = FakeSettingsRepository()
        val wake = FakeWakeWordController(assetPresent = false)
        val vm = HomeViewModel(
            config = cfg,
            draftPrompt = FakeDraftPromptRepository(),
            settingsRepository = settings,
            inspector = FakeProviderInspector(),
            screenAgentController = FakeScreenAgentController(),
            wakeWordController = wake,
        )
        val collectJob = backgroundScope.launch(testDispatcher) { vm.jarvisWakeStatus.collect {} }

        // 1. Missing Picovoice key -> NEEDS_KEY
        assertEquals(JarvisWakeStatus.NEEDS_KEY, vm.jarvisWakeStatus.value)

        // 2. Key set, .ppn missing -> MISSING_MODEL
        cfg.saveWakeWord(
            WakeWordConfig(
                engineType = uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE,
                accessKey = "pv-valid-key",
            ),
        )
        assertEquals(JarvisWakeStatus.MISSING_MODEL, vm.jarvisWakeStatus.value)

        // 3. Key set + .ppn present, toggle off -> DISABLED
        wake.assetPresent = true
        vm.refreshSystemStatus()
        assertEquals(JarvisWakeStatus.DISABLED, vm.jarvisWakeStatus.value)

        // 4. Key set + .ppn present + active -> ACTIVE
        settings.setWakeWordEnabled(true)
        assertEquals(JarvisWakeStatus.ACTIVE, vm.jarvisWakeStatus.value)

        collectJob.cancel()
    }

    @Test
    fun jarvisWakeStatus_voskEngine_doesNotRequireKey() = runTest(testDispatcher) {
        val cfg = FakeConfigRepository()
        val settings = FakeSettingsRepository()
        val wake = FakeWakeWordController(assetPresent = false)
        val vm = HomeViewModel(
            config = cfg,
            draftPrompt = FakeDraftPromptRepository(),
            settingsRepository = settings,
            inspector = FakeProviderInspector(),
            screenAgentController = FakeScreenAgentController(),
            wakeWordController = wake,
        )
        val collectJob = backgroundScope.launch(testDispatcher) { vm.jarvisWakeStatus.collect {} }

        // Switch to Vosk engine without key
        cfg.saveWakeWord(WakeWordConfig(engineType = uz.assistent.domain.ai.WakeWordEngineType.VOSK, accessKey = ""))

        // Model missing -> MISSING_MODEL (NOT NEEDS_KEY)
        assertEquals(JarvisWakeStatus.MISSING_MODEL, vm.jarvisWakeStatus.value)

        // Model present, toggle off -> DISABLED
        wake.assetPresent = true
        vm.refreshSystemStatus()
        assertEquals(JarvisWakeStatus.DISABLED, vm.jarvisWakeStatus.value)

        // Model present, toggle on -> ACTIVE
        settings.setWakeWordEnabled(true)
        assertEquals(JarvisWakeStatus.ACTIVE, vm.jarvisWakeStatus.value)

        collectJob.cancel()
    }

    private class FakeWakeWordController(
        var assetPresent: Boolean,
    ) : WakeWordController {
        override val isListening = MutableStateFlow(false)
        override val lastError = MutableStateFlow<String?>(null)
        override fun isKeywordAssetPresent(): Boolean = assetPresent
        override fun isBatteryOptimizationIgnored(): Boolean = true
        override fun start() { isListening.value = true }
        override fun stop() { isListening.value = false }
        override fun pauseForVoiceCall() { isListening.value = false }
        override fun resumeAfterVoiceCall() { isListening.value = true }
    }

    private class FakeConfigRepository : ConfigRepository {
        override val ai = MutableStateFlow(AiConfig())
        override val search = MutableStateFlow(SearchConfig())
        override val voice = MutableStateFlow(VoiceConfig())
        override val stt = MutableStateFlow(SttConfig())
        override val imageGen = MutableStateFlow(ImageGenConfig())
        override val github = MutableStateFlow(GitHubConfig())
        override val wakeWord = MutableStateFlow(WakeWordConfig())
        override val modelProfiles = MutableStateFlow<List<ModelProfile>>(emptyList())
        override fun saveAi(config: AiConfig) { ai.value = config }
        override fun saveSearch(config: SearchConfig) = Unit
        override fun saveVoice(config: VoiceConfig) = Unit
        override fun saveStt(config: SttConfig) = Unit
        override fun saveImageGen(config: ImageGenConfig) = Unit
        override fun saveGitHub(config: GitHubConfig) = Unit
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
        override suspend fun setBlockedApp(packageName: String, blocked: Boolean) = Unit
        override suspend fun resetBlockedApps() = Unit
        override suspend fun saveAccountProfile(profile: UserAccountProfile) = Unit
        override suspend fun recordTokenUsage(promptTokens: Long, completionTokens: Long) = Unit
        override suspend fun setTokenBudget(limit: Long) = Unit
        override suspend fun resetTokenUsage() = Unit
    }

    private class FakeDraftPromptRepository : DraftPromptRepository {
        override fun setPending(attachments: List<Attachment>, focus: Focus, spaceId: Long?) = Unit
        override fun consumePending(): PendingDraft = PendingDraft()
    }

    private class FakeProviderInspector : ProviderInspector {
        override val capabilities = MutableStateFlow(ProviderCapabilities())
        override suspend fun inspect(config: AiConfig): ProviderCapabilities = capabilities.value
    }

    private class FakeScreenAgentController : ScreenAgentController {
        override val isActive = MutableStateFlow(false)
        override fun isEnabled(): Boolean = false
        override fun readScreen(): ScreenSnapshot? = null
        override fun tap(query: String): Boolean = false
        override fun typeText(text: String, targetFieldQuery: String, submitAfter: Boolean): Boolean = false
        override fun scroll(forward: Boolean): Boolean = false
        override fun pressBack(): Boolean = false
        override fun pressHome(): Boolean = false
    }
}
