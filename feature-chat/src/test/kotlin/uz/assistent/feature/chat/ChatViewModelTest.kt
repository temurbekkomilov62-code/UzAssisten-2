package uz.assistent.feature.chat

import androidx.lifecycle.SavedStateHandle
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import uz.assistent.domain.ai.AiException
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ConversationRepository
import uz.assistent.domain.ai.DraftPromptRepository
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.PendingDraft
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.ai.PipelineFactory
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.ai.ScreenSnapshot
import uz.assistent.domain.ai.SpaceRepository
import uz.assistent.domain.ai.SpeechTranscriptionEngine
import uz.assistent.domain.ai.ToolLog
import uz.assistent.domain.ai.ToolLogRepository
import uz.assistent.domain.ai.VoiceSynthesisEngine
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.Conversation
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.GitHubConfig
import uz.assistent.domain.model.ImageGenConfig
import uz.assistent.domain.model.InstalledPhoneApp
import uz.assistent.domain.model.MemoryFact
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.SearchConfig
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.Space
import uz.assistent.domain.model.SttConfig
import uz.assistent.domain.model.ThemeStyle
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.model.UserAccountProfile
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.model.WakeWordConfig
import uz.assistent.domain.pipeline.AskPipeline
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.DangerousActionPolicy

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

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
    fun send_mapsBudgetUnconfiguredRateLimitAndNetworkErrors() = runTest(testDispatcher) {
        val settingsRepo = FakeSettingsRepository()
        val conversations = FakeConversationRepository()
        var currentPipeline: AskPipeline? = null
        val vm = createViewModel(
            settingsRepository = settingsRepo,
            conversations = conversations,
            pipelineProvider = { currentPipeline },
        )
        val collectJob = backgroundScope.launch(testDispatcher) { vm.state.collect {} }

        // 1. Budget exceeded
        settingsRepo.tokenUsage.value = TokenUsageStats(totalTokens = 1000L, tokenBudget = 500L)
        vm.send("Salom", SearchMode.QUICK)
        assertEquals(ChatError.BUDGET_EXCEEDED, vm.state.value.error)

        // 2. Unconfigured pipeline (null)
        settingsRepo.tokenUsage.value = TokenUsageStats()
        currentPipeline = null
        vm.send("Salom", SearchMode.QUICK)
        assertEquals(ChatError.NOT_CONFIGURED, vm.state.value.error)

        // 3. HTTP 429 -> RATE_LIMIT
        currentPipeline = AskPipeline(
            ai = object : AiProvider {
                override fun stream(messages: List<ChatMessage>): Flow<String> = flow {
                    throw AiException(429, "Too many requests")
                }
                override suspend fun complete(messages: List<ChatMessage>): String = ""
            },
            search = null,
        )
        vm.send("Ob-havo qanday?", SearchMode.QUICK)
        assertEquals(ChatError.RATE_LIMIT, vm.state.value.error)

        // 4. IOException -> NETWORK
        currentPipeline = AskPipeline(
            ai = object : AiProvider {
                override fun stream(messages: List<ChatMessage>): Flow<String> = flow {
                    throw IOException("Timeout")
                }
                override suspend fun complete(messages: List<ChatMessage>): String = ""
            },
            search = null,
        )
        vm.send("Yana urinib ko'r", SearchMode.QUICK)
        assertEquals(ChatError.NETWORK, vm.state.value.error)

        // 5. Success streams reply into persisted messages
        currentPipeline = AskPipeline(
            ai = object : AiProvider {
                override fun stream(messages: List<ChatMessage>): Flow<String> = flow {
                    emit("Assalomu ")
                    emit("alaykum!")
                }
                override suspend fun complete(messages: List<ChatMessage>): String = "Salomlashish"
            },
            search = null,
        )
        vm.send("Salom", SearchMode.QUICK)
        assertNull(vm.state.value.error)
        assertEquals("Assalomu alaykum!", vm.state.value.messages.last().content)
        assertEquals(Role.ASSISTANT, vm.state.value.messages.last().role)
        collectJob.cancel()
    }

    @Test
    fun requestPhoneAction_gatesDangerousActionWith60sTimeoutAndLogsRedactedConfirm() = runTest(testDispatcher) {
        val logs = FakeToolLogRepository()
        val vm = createViewModel(toolLogRepository = logs)
        val stateJob = backgroundScope.launch(testDispatcher) { vm.state.collect {} }
        val approved = mutableListOf<ToolStep>()
        val approveJob = backgroundScope.launch(testDispatcher) { vm.executeApprovedAction.collect { approved += it } }

        val smsStep = ToolStep(
            toolName = "send_sms",
            inputSummary = "Ali (+998901234567)",
            outputSummary = "Tayyor",
            actionType = "SMS",
            actionPayload = """{"number":"+998901234567","text":"Salom"}""",
        )

        // Safe action executes immediately without confirmation
        val alarmStep = ToolStep(toolName = "set_alarm", inputSummary = "07:00", outputSummary = "OK", actionType = "SET_ALARM")
        vm.requestPhoneAction(alarmStep)
        assertNull(vm.state.value.pendingDangerousAction)
        assertEquals(listOf(alarmStep), approved)
        assertEquals("EXECUTED", logs.entries.last().status)

        // Dangerous action auto-cancels after 60s virtual time
        vm.requestPhoneAction(smsStep)
        assertEquals(smsStep, vm.state.value.pendingDangerousAction)
        advanceTimeBy(DangerousActionPolicy.CONFIRM_TIMEOUT_MS - 1L)
        runCurrent()
        assertEquals(smsStep, vm.state.value.pendingDangerousAction)
        advanceTimeBy(1L)
        runCurrent()
        assertNull(vm.state.value.pendingDangerousAction)
        assertEquals("CANCELLED", logs.entries.last().status)
        assertEquals(1, approved.size)

        // Explicit confirm executes and redacts phone number from logs
        vm.requestPhoneAction(smsStep)
        vm.confirmDangerousAction(smsStep)
        assertNull(vm.state.value.pendingDangerousAction)
        assertEquals(2, approved.size)
        val logEntry = logs.entries.last()
        assertEquals("EXECUTED", logEntry.status)
        assertFalse(logEntry.payload.contains("+998901234567"))
        assertFalse(logEntry.summary.contains("+998901234567"))

        approveJob.cancel()
        stateJob.cancel()
    }

    @Test
    fun submitVoiceCommand_handlesDangerousConfirmationIdenticallyToVoiceMode() = runTest(testDispatcher) {
        val logs = FakeToolLogRepository()
        val vm = createViewModel(toolLogRepository = logs)
        val stateJob = backgroundScope.launch(testDispatcher) { vm.state.collect {} }
        val approved = mutableListOf<ToolStep>()
        val approveJob = backgroundScope.launch(testDispatcher) { vm.executeApprovedAction.collect { approved += it } }

        val smsStep = ToolStep(
            toolName = "send_sms",
            inputSummary = "Ali (+998901234567)",
            outputSummary = "Tayyor",
            actionType = "SMS",
            actionPayload = """{"number":"+998901234567","text":"Salom"}""",
        )

        // "yo'q" cancels via inline mic transcript
        vm.requestPhoneAction(smsStep)
        vm.submitVoiceCommand("yo'q", SearchMode.QUICK)
        assertNull(vm.state.value.pendingDangerousAction)
        assertTrue(approved.isEmpty())
        assertEquals("CANCELLED", logs.entries.last().status)

        // Unclear phrase also cancels
        vm.requestPhoneAction(smsStep)
        vm.submitVoiceCommand("bilmadim", SearchMode.QUICK)
        assertNull(vm.state.value.pendingDangerousAction)
        assertTrue(approved.isEmpty())
        assertEquals("CANCELLED", logs.entries.last().status)

        // Explicit "ha" executes
        vm.requestPhoneAction(smsStep)
        vm.submitVoiceCommand("ha", SearchMode.QUICK)
        assertNull(vm.state.value.pendingDangerousAction)
        assertEquals(listOf(smsStep), approved)
        assertEquals("EXECUTED", logs.entries.last().status)

        approveJob.cancel()
        stateJob.cancel()
    }

    @Test
    fun requestPhoneAction_openAppRunsImmediatelyWhileSmsWaitsAndDismissCancels() = runTest(testDispatcher) {
        val logs = FakeToolLogRepository()
        val vm = createViewModel(toolLogRepository = logs)
        val stateJob = backgroundScope.launch(testDispatcher) { vm.state.collect {} }
        val approved = mutableListOf<ToolStep>()
        val approveJob = backgroundScope.launch(testDispatcher) { vm.executeApprovedAction.collect { approved += it } }

        val openTelegram = ToolStep(
            toolName = "open_app",
            inputSummary = "Telegram",
            outputSummary = "Ochildi",
            actionType = "OPEN_APP",
            actionPayload = "org.telegram.messenger",
        )
        vm.requestPhoneAction(openTelegram)
        assertNull(vm.state.value.pendingDangerousAction)
        assertEquals(listOf(openTelegram), approved)
        assertEquals("EXECUTED", logs.entries.last().status)

        val smsStep = ToolStep(
            toolName = "send_sms",
            inputSummary = "Ali (+998901234567)",
            outputSummary = "Tayyor",
            actionType = "SMS",
            actionPayload = """{"name":"Ali","number":"+998901234567","text":"Salom"}""",
        )
        vm.requestPhoneAction(smsStep)
        assertEquals(smsStep, vm.state.value.pendingDangerousAction)
        vm.dismissDangerousAction(smsStep)
        assertNull(vm.state.value.pendingDangerousAction)
        assertEquals(listOf(openTelegram), approved)
        assertEquals("CANCELLED", logs.entries.last().status)

        approveJob.cancel()
        stateJob.cancel()
    }

    private fun createViewModel(
        settingsRepository: FakeSettingsRepository = FakeSettingsRepository(),
        conversations: FakeConversationRepository = FakeConversationRepository(),
        toolLogRepository: FakeToolLogRepository = FakeToolLogRepository(),
        pipelineProvider: () -> AskPipeline? = { null },
    ): ChatViewModel = ChatViewModel(
        savedState = SavedStateHandle(),
        conversations = conversations,
        spaces = FakeSpaceRepository(),
        memory = FakeMemoryRepository(),
        toolLogRepository = toolLogRepository,
        draftPrompt = FakeDraftPromptRepository(),
        factory = object : PipelineFactory {
            override suspend fun create(): AskPipeline? = pipelineProvider()
        },
        config = FakeConfigRepository(),
        speechEngine = object : SpeechTranscriptionEngine {
            override fun isCloudAvailable(): Boolean = false
            override suspend fun transcribe(audioBytes: ByteArray, fileName: String, languageHint: String) =
                Result.failure<String>(UnsupportedOperationException())
        },
        settingsRepository = settingsRepository,
        inspector = object : ProviderInspector {
            override val capabilities = MutableStateFlow(ProviderCapabilities())
            override suspend fun inspect(config: AiConfig) = capabilities.value
        },
        phoneAppsGateway = object : PhoneAppsGateway {
            override suspend fun listInstalledApps(): List<InstalledPhoneApp> = emptyList()
            override suspend fun resolveApp(query: String): InstalledPhoneApp? = null
        },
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
        voiceEngine = object : VoiceSynthesisEngine {
            override suspend fun synthesize(text: String): ByteArray? = null
            override suspend fun cloneVoice(name: String, audioBytes: ByteArray, fileName: String) =
                Result.failure<String>(UnsupportedOperationException())
        },
    )

    private class FakeConversationRepository : ConversationRepository {
        private val msgs = MutableStateFlow<List<ChatMessage>>(emptyList())
        override fun conversations(): Flow<List<Conversation>> = emptyFlow()
        override fun messages(conversationId: Long): Flow<List<ChatMessage>> = msgs
        override suspend fun history(conversationId: Long): List<ChatMessage> = msgs.value
        override suspend fun create(title: String, spaceId: Long?): Long = 1L
        override suspend fun addMessage(conversationId: Long, message: ChatMessage): Long {
            val nextId = msgs.value.size + 1L
            msgs.value = msgs.value + message.copy(id = nextId)
            return nextId
        }
        override suspend fun rename(id: Long, title: String) = Unit
        override suspend fun setPinned(id: Long, pinned: Boolean) = Unit
        override suspend fun delete(id: Long) = Unit
        override suspend fun deleteMessage(messageId: Long) = Unit
        override suspend fun updateMessageToolSteps(messageId: Long, toolSteps: List<ToolStep>) = Unit
        override suspend fun deleteMessagesFrom(conversationId: Long, fromId: Long) = Unit
    }

    private class FakeSpaceRepository : SpaceRepository {
        override fun spaces(): Flow<List<Space>> = emptyFlow()
        override suspend fun get(id: Long): Space? = null
        override suspend fun save(space: Space): Long = 1L
        override suspend fun delete(id: Long) = Unit
        override suspend fun ensureBuiltins() = Unit
    }

    private class FakeMemoryRepository : MemoryRepository {
        override fun facts(): Flow<List<MemoryFact>> = emptyFlow()
        override suspend fun snapshot(): List<MemoryFact> = emptyList()
        override suspend fun add(fact: String): Long = 1L
        override suspend fun delete(id: Long) = Unit
        override suspend fun clear() = Unit
    }

    private class FakeToolLogRepository : ToolLogRepository {
        val entries = mutableListOf<ToolLog>()
        override fun logs(): Flow<List<ToolLog>> = emptyFlow()
        override suspend fun log(toolName: String, actionType: String, payload: String, summary: String, status: String): Long {
            val id = entries.size + 1L
            entries += ToolLog(id, toolName, actionType, payload, summary, status, 0L)
            return id
        }
        override suspend fun clear() {
            entries.clear()
        }
    }

    private class FakeDraftPromptRepository : DraftPromptRepository {
        override fun setPending(attachments: List<Attachment>, focus: Focus, spaceId: Long?) = Unit
        override fun consumePending(): PendingDraft = PendingDraft()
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
        override fun saveWakeWord(config: WakeWordConfig) = Unit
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
        override suspend fun setWakeWordEnabled(enabled: Boolean) = Unit
        override suspend fun setBlockedApp(packageName: String, blocked: Boolean) = Unit
        override suspend fun resetBlockedApps() = Unit
        override suspend fun saveAccountProfile(profile: UserAccountProfile) = Unit
        override suspend fun recordTokenUsage(promptTokens: Long, completionTokens: Long) = Unit
        override suspend fun setTokenBudget(limit: Long) = Unit
        override suspend fun resetTokenUsage() = Unit
    }
}
