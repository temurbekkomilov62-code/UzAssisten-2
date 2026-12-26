package uz.assistent.app.navigation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ConversationRepository
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.WakeWordController
import uz.assistent.domain.auth.AuthRepository
import uz.assistent.domain.auth.AuthResult
import uz.assistent.domain.auth.AuthSessionState
import uz.assistent.domain.auth.UserAccount
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.model.Conversation
import uz.assistent.domain.model.DarkMode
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
class AppShellViewModelTest {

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
    fun micOwnership_pausesWakeWordWhenVoiceOrInlineMicOpensAndResumesAfterLastCloses() = runTest(testDispatcher) {
        val settings = FakeSettingsRepository(AppSettings(wakeWordEnabled = true))
        val cfg = FakeConfigRepository(
            WakeWordConfig(
                engineType = uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE,
                accessKey = "pv-valid-key",
            ),
        )
        val wakeWord = FakeWakeWordController(assetPresent = true)
        val vm = AppShellViewModel(
            conversations = FakeConversationRepository(),
            settingsRepository = settings,
            config = cfg,
            inspector = FakeProviderInspector(),
            wakeWordController = wakeWord,
            authRepository = FakeAuthRepository(),
        )

        // Start wakes word when enabled + key + .ppn exist
        vm.syncWakeWordOnStart()
        assertEquals(1, wakeWord.startCalls)

        // Opening VoiceCall pauses WakeWordService immediately
        vm.onVoiceCallVisibilityChanged(true)
        assertEquals(1, wakeWord.pauseCalls)
        assertEquals(0, wakeWord.resumeCalls)

        // Inline mic opening while VoiceCall open keeps paused
        vm.onInlineMicActiveChanged(true)
        vm.onVoiceCallVisibilityChanged(false)
        advanceTimeBy(AppShellViewModel.MIC_RELEASE_HANDOFF_DELAY_MS + 100L)
        runCurrent()
        assertEquals(0, wakeWord.resumeCalls)

        // Closing inline mic triggers delayed resume after 250ms hardware release
        vm.onInlineMicActiveChanged(false)
        advanceTimeBy(AppShellViewModel.MIC_RELEASE_HANDOFF_DELAY_MS - 1L)
        runCurrent()
        assertEquals(0, wakeWord.resumeCalls)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals(1, wakeWord.resumeCalls)
    }

    @Test
    fun syncWakeWordOnStart_missingKeyOrPpn_disablesSettingAndStopsController() = runTest(testDispatcher) {
        val settings = FakeSettingsRepository(AppSettings(wakeWordEnabled = true))
        val cfg = FakeConfigRepository(
            WakeWordConfig(
                engineType = uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE,
                accessKey = "",
            ),
        )
        val wakeWord = FakeWakeWordController(assetPresent = true)
        val vm = AppShellViewModel(
            conversations = FakeConversationRepository(),
            settingsRepository = settings,
            config = cfg,
            inspector = FakeProviderInspector(),
            wakeWordController = wakeWord,
            authRepository = FakeAuthRepository(),
        )

        vm.syncWakeWordOnStart()

        assertFalse(settings.settings.value.wakeWordEnabled)
        assertEquals(0, wakeWord.startCalls)
        assertEquals(1, wakeWord.stopCalls)
    }

    @Test
    fun micOwnership_voskEngine_resumesWithoutPicovoiceKey() = runTest(testDispatcher) {
        val settings = FakeSettingsRepository(AppSettings(wakeWordEnabled = true))
        val cfg = FakeConfigRepository(WakeWordConfig(engineType = uz.assistent.domain.ai.WakeWordEngineType.VOSK, accessKey = ""))
        val wakeWord = FakeWakeWordController(assetPresent = true)
        val vm = AppShellViewModel(
            conversations = FakeConversationRepository(),
            settingsRepository = settings,
            config = cfg,
            inspector = FakeProviderInspector(),
            wakeWordController = wakeWord,
            authRepository = FakeAuthRepository(),
        )

        vm.onVoiceCallVisibilityChanged(true)
        assertEquals(1, wakeWord.pauseCalls)

        vm.onVoiceCallVisibilityChanged(false)
        advanceTimeBy(AppShellViewModel.MIC_RELEASE_HANDOFF_DELAY_MS + 50L)
        runCurrent()
        assertEquals(1, wakeWord.resumeCalls)
    }

    @Test
    fun syncWakeWordOnStart_voskEngine_startsWhenModelPresentAndDisablesWhenMissing() = runTest(testDispatcher) {
        val settingsOk = FakeSettingsRepository(AppSettings(wakeWordEnabled = true))
        val cfgVosk = FakeConfigRepository(WakeWordConfig(engineType = uz.assistent.domain.ai.WakeWordEngineType.VOSK))
        val wakePresent = FakeWakeWordController(assetPresent = true)
        val vmOk = AppShellViewModel(
            conversations = FakeConversationRepository(),
            settingsRepository = settingsOk,
            config = cfgVosk,
            inspector = FakeProviderInspector(),
            wakeWordController = wakePresent,
            authRepository = FakeAuthRepository(),
        )
        vmOk.syncWakeWordOnStart()
        assertEquals(1, wakePresent.startCalls)

        // When Vosk model is missing -> disable cleanly without crash
        val settingsMissing = FakeSettingsRepository(AppSettings(wakeWordEnabled = true))
        val wakeMissing = FakeWakeWordController(assetPresent = false)
        val vmMissing = AppShellViewModel(
            conversations = FakeConversationRepository(),
            settingsRepository = settingsMissing,
            config = cfgVosk,
            inspector = FakeProviderInspector(),
            wakeWordController = wakeMissing,
            authRepository = FakeAuthRepository(),
        )
        vmMissing.syncWakeWordOnStart()
        assertFalse(settingsMissing.settings.value.wakeWordEnabled)
        assertEquals(0, wakeMissing.startCalls)
        assertEquals(1, wakeMissing.stopCalls)
    }

    @Test
    fun logout_clearsActiveSession() = runTest(testDispatcher) {
        val auth = FakeAuthRepository()
        val vm = AppShellViewModel(
            conversations = FakeConversationRepository(),
            settingsRepository = FakeSettingsRepository(AppSettings()),
            config = FakeConfigRepository(WakeWordConfig()),
            inspector = FakeProviderInspector(),
            wakeWordController = FakeWakeWordController(assetPresent = false),
            authRepository = auth,
        )

        vm.logout()
        runCurrent()
        assertEquals(1, auth.logoutCalls)
    }

    @Test
    fun updateProfile_updatesActiveUserNameAndAvatarPath() = runTest(testDispatcher) {
        val initial = UserAccount(id = 42L, name = "Old Name", email = "user@test.uz", avatarPath = null)
        val auth = FakeAuthRepository(initialUser = initial)
        val vm = AppShellViewModel(
            conversations = FakeConversationRepository(),
            settingsRepository = FakeSettingsRepository(AppSettings()),
            config = FakeConfigRepository(WakeWordConfig()),
            inspector = FakeProviderInspector(),
            wakeWordController = FakeWakeWordController(assetPresent = false),
            authRepository = auth,
        )

        var ok = false
        vm.updateProfile("New Name", "/data/files/avatars/avatar_42.jpg") { ok = it }
        runCurrent()

        assertEquals(true, ok)
        assertEquals("New Name", auth.currentUser.value?.name)
        assertEquals("/data/files/avatars/avatar_42.jpg", auth.currentUser.value?.avatarPath)
    }

    private class FakeAuthRepository(
        initialUser: UserAccount? = null,
    ) : AuthRepository {
        var logoutCalls = 0
        override val currentUser = MutableStateFlow(initialUser)
        override val authState = MutableStateFlow<AuthSessionState>(
            if (initialUser != null) AuthSessionState.Authenticated(initialUser) else AuthSessionState.Unauthenticated,
        )
        override suspend fun register(
            name: String,
            email: String,
            password: String,
            confirmPassword: String,
        ): AuthResult = AuthResult.Error("stub")
        override suspend fun login(email: String, password: String): AuthResult = AuthResult.InvalidCredentials
        override suspend fun logout() {
            logoutCalls++
            currentUser.value = null
            authState.value = AuthSessionState.Unauthenticated
        }
        override suspend fun updateProfile(userId: Long, name: String, avatarPath: String?): AuthResult {
            val base = currentUser.value ?: return AuthResult.Error("stub")
            val updated = base.copy(id = userId, name = name, avatarPath = avatarPath)
            currentUser.value = updated
            authState.value = AuthSessionState.Authenticated(updated)
            return AuthResult.Success(updated)
        }
    }

    private class FakeWakeWordController(
        private val assetPresent: Boolean,
    ) : WakeWordController {
        override val isListening = MutableStateFlow(false)
        override val lastError = MutableStateFlow<String?>(null)
        var startCalls = 0
        var stopCalls = 0
        var pauseCalls = 0
        var resumeCalls = 0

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
        override fun pauseForVoiceCall() {
            pauseCalls++
            isListening.value = false
        }
        override fun resumeAfterVoiceCall() {
            resumeCalls++
            isListening.value = true
        }
    }

    private class FakeConversationRepository : ConversationRepository {
        override fun conversations(): Flow<List<Conversation>> = emptyFlow()
        override fun messages(conversationId: Long): Flow<List<ChatMessage>> = emptyFlow()
        override suspend fun history(conversationId: Long): List<ChatMessage> = emptyList()
        override suspend fun create(title: String, spaceId: Long?): Long = 1L
        override suspend fun addMessage(conversationId: Long, message: ChatMessage): Long = 1L
        override suspend fun rename(id: Long, title: String) = Unit
        override suspend fun setPinned(id: Long, pinned: Boolean) = Unit
        override suspend fun delete(id: Long) = Unit
        override suspend fun deleteMessage(messageId: Long) = Unit
        override suspend fun deleteMessagesFrom(conversationId: Long, fromId: Long) = Unit
        override suspend fun updateMessageToolSteps(messageId: Long, toolSteps: List<ToolStep>) = Unit
    }

    private class FakeConfigRepository(
        initialWakeWord: WakeWordConfig,
    ) : ConfigRepository {
        override val ai = MutableStateFlow(AiConfig())
        override val search = MutableStateFlow(SearchConfig())
        override val voice = MutableStateFlow(VoiceConfig())
        override val stt = MutableStateFlow(SttConfig())
        override val imageGen = MutableStateFlow(ImageGenConfig())
        override val github = MutableStateFlow(GitHubConfig())
        override val wakeWord = MutableStateFlow(initialWakeWord)
        override val modelProfiles = MutableStateFlow<List<ModelProfile>>(emptyList())
        override fun saveAi(config: AiConfig) = Unit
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

    private class FakeProviderInspector : ProviderInspector {
        override val capabilities = MutableStateFlow(ProviderCapabilities())
        override suspend fun inspect(config: AiConfig): ProviderCapabilities = capabilities.value
    }

    private class FakeSettingsRepository(
        initialSettings: AppSettings,
    ) : SettingsRepository {
        override val settings = MutableStateFlow(initialSettings)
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
}
