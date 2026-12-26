package uz.assistent.feature.chat

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ConversationRepository
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.ai.PipelineFactory
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.RealtimeEndpointResolver
import uz.assistent.domain.ai.RealtimeEvent
import uz.assistent.domain.ai.RealtimeProtocol
import uz.assistent.domain.ai.RealtimeProvider
import uz.assistent.domain.ai.RealtimeSessionConfig
import uz.assistent.domain.ai.RealtimeToolExecution
import uz.assistent.domain.ai.RealtimeToolExecutor
import uz.assistent.domain.ai.RealtimeToolSpec
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.ai.ScreenSnapshot
import uz.assistent.domain.ai.SpeechTranscriptionEngine
import uz.assistent.domain.ai.ToolLog
import uz.assistent.domain.ai.ToolLogRepository
import uz.assistent.domain.ai.VoiceSynthesisEngine
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.Conversation
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.GitHubConfig
import uz.assistent.domain.model.ImageGenConfig
import uz.assistent.domain.model.InstalledPhoneApp
import uz.assistent.domain.model.MemoryFact
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.SearchConfig
import uz.assistent.domain.model.SttConfig
import uz.assistent.domain.model.ThemeStyle
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.model.UserAccountProfile
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.model.WakeWordConfig
import uz.assistent.domain.pipeline.AskPipeline
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.DangerousActionPolicy

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceCallViewModelTest {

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
    fun startRealtimeIfSupported_passesToolsAndTransitionsToRealtimeMode() = runTest(testDispatcher) {
        val fakeRealtime = FakeRealtimeProvider()
        val fakeExecutor = FakeRealtimeToolExecutor(
            tools = listOf(
                RealtimeToolSpec("calculate", "Hisoblash", """{"type":"object","properties":{}}"""),
                RealtimeToolSpec("open_app", "Ilovani ochish", """{"type":"object","properties":{}}"""),
            ),
        )
        val vm = createViewModel(realtimeProvider = fakeRealtime, realtimeToolExecutor = fakeExecutor)

        vm.startRealtimeIfSupported()

        val connectedCfg = fakeRealtime.lastConnectedConfig
        assertNotNull(connectedCfg)
        assertEquals(2, connectedCfg!!.tools.size)
        assertEquals(RealtimeProtocol.OPENAI_REALTIME, connectedCfg.protocol)
        assertTrue(vm.state.value.isRealtimeConnecting)

        fakeRealtime.emit(RealtimeEvent.Connected(latencyMs = 120L))

        assertTrue(vm.state.value.isRealtimeMode)
        assertFalse(vm.state.value.isRealtimeConnecting)
        assertEquals("Realtime", vm.state.value.realtimeStatus)
    }

    @Test
    fun bargeIn_emitsStopEventCancelsResponseAndEntersListening() = runTest(testDispatcher) {
        val fakeRealtime = FakeRealtimeProvider()
        val vm = createViewModel(realtimeProvider = fakeRealtime)
        var bargeInCount = 0
        val job = launch(testDispatcher) {
            vm.bargeInEvent.collect { bargeInCount++ }
        }

        vm.startRealtimeIfSupported()
        fakeRealtime.emit(RealtimeEvent.Connected(latencyMs = 90L))
        fakeRealtime.emit(RealtimeEvent.ResponseAudioChunk(byteArrayOf(1, 2, 3, 4)))
        assertEquals(VoicePhase.SPEAKING, vm.state.value.phase)

        fakeRealtime.emit(RealtimeEvent.SpeechStarted)

        assertEquals(1, bargeInCount)
        assertEquals(1, fakeRealtime.cancelCount)
        assertEquals(VoicePhase.LISTENING, vm.state.value.phase)
        job.cancel()
    }

    @Test
    fun reconnectExhaustion_fallsBackToHttpModePreservingStatusAndError() = runTest(testDispatcher) {
        val fakeRealtime = FakeRealtimeProvider()
        val vm = createViewModel(realtimeProvider = fakeRealtime)

        vm.startRealtimeIfSupported()
        fakeRealtime.emit(RealtimeEvent.Connected(latencyMs = 100L))
        fakeRealtime.emit(RealtimeEvent.Reconnecting(attempt = 3, maxAttempts = 5, delayMs = 4_000L))
        assertTrue(vm.state.value.isRealtimeConnecting)
        assertFalse(vm.state.value.isRealtimeMode)

        fakeRealtime.emit(RealtimeEvent.FallbackToHttp("Realtime aloqasi uzildi, oddiy ovozli rejimga o'tildi."))

        assertFalse(vm.state.value.isRealtimeMode)
        assertFalse(vm.state.value.isRealtimeConnecting)
        assertEquals("Oddiy (HTTP)", vm.state.value.realtimeStatus)
        assertEquals(VoicePhase.IDLE, vm.state.value.phase)
        assertTrue(vm.state.value.error?.contains("oddiy ovozli rejimga", ignoreCase = true) == true)
    }

    @Test
    fun voiceConfirmation_strictlyRequiresExplicitHa() = runTest(testDispatcher) {
        val fakeRealtime = FakeRealtimeProvider()
        val fakeLogs = FakeToolLogRepository()
        val vm = createViewModel(realtimeProvider = fakeRealtime, toolLogRepository = fakeLogs)
        val approvedSteps = mutableListOf<ToolStep>()
        val job = launch(testDispatcher) {
            vm.executeApprovedAction.collect { approvedSteps += it }
        }

        val smsStep = ToolStep(
            toolName = "send_sms",
            inputSummary = "Ali (+998901234567)",
            outputSummary = "SMS tayyorlandi",
            actionType = "SMS",
            actionPayload = """{"number":"+998901234567","name":"Ali","text":"Salom"}""",
        )

        // 1. "yo'q" bekor qiladi va logga CANCELLED yozadi
        vm.requestPhoneAction(smsStep)
        assertEquals(smsStep, vm.state.value.pendingDangerousAction)
        fakeRealtime.emit(RealtimeEvent.FinalTranscript("yo'q"))
        assertNull(vm.state.value.pendingDangerousAction)
        assertTrue(approvedSteps.isEmpty())
        assertEquals("CANCELLED", fakeLogs.entries.last().status)

        // 2. Noaniq javob ("balki") ham bekor qiladi
        vm.requestPhoneAction(smsStep)
        fakeRealtime.emit(RealtimeEvent.FinalTranscript("balki keyinroq"))
        assertNull(vm.state.value.pendingDangerousAction)
        assertTrue(approvedSteps.isEmpty())
        assertEquals("CANCELLED", fakeLogs.entries.last().status)

        // 3. Faqat aniq "ha" tasdiqlaydi va maxfiy ma'lumot logda maskalanadi
        vm.requestPhoneAction(smsStep)
        fakeRealtime.emit(RealtimeEvent.FinalTranscript("ha"))
        assertNull(vm.state.value.pendingDangerousAction)
        assertEquals(listOf(smsStep), approvedSteps)
        val lastLog = fakeLogs.entries.last()
        assertEquals("EXECUTED", lastLog.status)
        assertFalse(lastLog.payload.contains("+998901234567"))
        assertFalse(lastLog.summary.contains("+998901234567"))
        job.cancel()
    }

    @Test
    fun voiceConfirmation_autoCancelsAfter60sVirtualTime() = runTest(testDispatcher) {
        val fakeLogs = FakeToolLogRepository()
        val vm = createViewModel(toolLogRepository = fakeLogs)
        val approvedSteps = mutableListOf<ToolStep>()
        val job = launch(testDispatcher) {
            vm.executeApprovedAction.collect { approvedSteps += it }
        }
        val smsStep = ToolStep(
            toolName = "send_sms",
            inputSummary = "Ali (+998901234567)",
            outputSummary = "SMS tayyorlandi",
            actionType = "SMS",
            actionPayload = """{"number":"+998901234567","name":"Ali","text":"Salom"}""",
        )

        vm.requestPhoneAction(smsStep)
        assertEquals(smsStep, vm.state.value.pendingDangerousAction)

        advanceTimeBy(DangerousActionPolicy.CONFIRM_TIMEOUT_MS - 1L)
        runCurrent()
        assertEquals(smsStep, vm.state.value.pendingDangerousAction)

        advanceTimeBy(1L)
        runCurrent()
        assertNull(vm.state.value.pendingDangerousAction)
        assertEquals("CANCELLED", fakeLogs.entries.last().status)
        job.cancel()
    }

    @Test
    fun voiceConfirmation_explicitApprovalExecutesAndRejectionCancels() = runTest(testDispatcher) {
        val fakeLogs = FakeToolLogRepository()
        val vm = createViewModel(toolLogRepository = fakeLogs)
        val approvedSteps = mutableListOf<ToolStep>()
        val job = launch(testDispatcher) {
            vm.executeApprovedAction.collect { approvedSteps += it }
        }
        val smsStep = ToolStep(
            toolName = "send_sms",
            inputSummary = "Ali (+998901234567)",
            outputSummary = "SMS tayyorlandi",
            actionType = "SMS",
            actionPayload = """{"number":"+998901234567","name":"Ali","text":"Salom"}""",
        )

        // 1. Rejection cancels action
        vm.requestPhoneAction(smsStep)
        assertEquals(smsStep, vm.state.value.pendingDangerousAction)
        vm.dismissDangerousAction(smsStep)
        assertNull(vm.state.value.pendingDangerousAction)
        assertTrue(approvedSteps.isEmpty())

        // 2. Explicit voice approval with "ha" executes action
        vm.requestPhoneAction(smsStep)
        assertEquals(smsStep, vm.state.value.pendingDangerousAction)
        vm.submitSpokenQuery("ha, yubor") { }
        assertNull(vm.state.value.pendingDangerousAction)
        assertEquals(listOf(smsStep), approvedSteps)

        job.cancel()
    }

    @Test
    fun realtimeToolCall_safeExecutesDangerousGatesAndBlockedRejects() = runTest(testDispatcher) {
        val fakeRealtime = FakeRealtimeProvider()
        val fakeLogs = FakeToolLogRepository()
        val calcStep = ToolStep("calculate", "2 + 2", "4")
        val smsStep = ToolStep(
            toolName = "send_sms",
            inputSummary = "Ali (+998901234567)",
            outputSummary = "SMS tayyorlandi",
            actionType = "SMS",
            actionPayload = """{"number":"+998901234567","name":"Ali","text":"Salom"}""",
        )
        val blockedStep = ToolStep(
            toolName = "open_app",
            inputSummary = "Click Up",
            outputSummary = "Bloklangan",
            actionType = BlockedAppsPolicy.ACTION_TYPE_BLOCKED,
            actionPayload = "air.com.ssdsoftwaresolutions.clickuz",
        )
        val fakeExecutor = FakeRealtimeToolExecutor(
            tools = emptyList(),
            results = mapOf(
                "calculate" to RealtimeToolExecution(calcStep, "2 + 2 = 4"),
                "send_sms" to RealtimeToolExecution(smsStep, "SMS tayyorlandi"),
                "open_app" to RealtimeToolExecution(blockedStep, BlockedAppsPolicy.BLOCKED_MESSAGE_UZ),
            ),
        )
        val vm = createViewModel(
            realtimeProvider = fakeRealtime,
            realtimeToolExecutor = fakeExecutor,
            toolLogRepository = fakeLogs,
        )
        val approvedSteps = mutableListOf<ToolStep>()
        val job = launch(testDispatcher) {
            vm.executeApprovedAction.collect { approvedSteps += it }
        }

        // Safe tool executes & returns full result to Realtime model
        fakeRealtime.emit(RealtimeEvent.ToolCallRequest("call_1", "calculate", """{"expression":"2+2"}"""))
        assertEquals("call_1", fakeRealtime.toolResults.last().first)
        assertEquals("2 + 2 = 4", fakeRealtime.toolResults.last().third)
        assertEquals("EXECUTED", fakeLogs.entries.last().status)

        // Dangerous tool NEVER auto-executes; sets pendingDangerousAction & tells model confirmation is awaited
        fakeRealtime.emit(RealtimeEvent.ToolCallRequest("call_2", "send_sms", """{}"""))
        assertEquals(smsStep, vm.state.value.pendingDangerousAction)
        assertTrue(approvedSteps.isEmpty())
        assertTrue(fakeRealtime.toolResults.last().third.contains("Tasdiq kutilmoqda"))

        // Blocked banking app logs BLOCKED, sets Uzbek error, and never opens app
        fakeRealtime.emit(RealtimeEvent.ToolCallRequest("call_3", "open_app", """{"app":"Click"}"""))
        assertEquals(BlockedAppsPolicy.ACTION_TYPE_BLOCKED, vm.state.value.lastTools.last().actionType)
        assertEquals(BlockedAppsPolicy.BLOCKED_MESSAGE_UZ, vm.state.value.error)
        assertEquals("BLOCKED", fakeLogs.entries.last().status)
        assertEquals(BlockedAppsPolicy.BLOCKED_MESSAGE_UZ, fakeRealtime.toolResults.last().third)
        assertTrue(approvedSteps.isEmpty())
        job.cancel()
    }

    @Test
    fun sendRealtimeImageFrame_onlyStreamsWhenRealtimeAndCameraEnabled() = runTest(testDispatcher) {
        val fakeRealtime = FakeRealtimeProvider()
        val vm = createViewModel(realtimeProvider = fakeRealtime)

        // Not connected & camera disabled -> ignored
        vm.sendRealtimeImageFrame("frame0")
        assertTrue(fakeRealtime.imageFrames.isEmpty())

        // Connected, camera disabled -> ignored
        vm.startRealtimeIfSupported()
        fakeRealtime.emit(RealtimeEvent.Connected(latencyMs = 50L))
        vm.sendRealtimeImageFrame("frame1")
        assertTrue(fakeRealtime.imageFrames.isEmpty())

        // Camera enabled -> streamed
        vm.setCameraEnabled(true)
        vm.sendRealtimeImageFrame("frame2")
        assertEquals(listOf("frame2"), fakeRealtime.imageFrames)

        // Blank ignored, camera off stops streaming
        vm.sendRealtimeImageFrame("   ")
        vm.setCameraEnabled(false)
        vm.sendRealtimeImageFrame("frame3")
        assertEquals(listOf("frame2"), fakeRealtime.imageFrames)
    }

    @Test
    fun onRealtimePlaybackIdle_transitionsSpeakingBackToListening() = runTest(testDispatcher) {
        val fakeRealtime = FakeRealtimeProvider()
        val vm = createViewModel(realtimeProvider = fakeRealtime)

        vm.startRealtimeIfSupported()
        fakeRealtime.emit(RealtimeEvent.Connected(latencyMs = 50L))
        fakeRealtime.emit(RealtimeEvent.ResponseAudioChunk(byteArrayOf(1, 2, 3, 4)))
        assertEquals(VoicePhase.SPEAKING, vm.state.value.phase)

        vm.onRealtimePlaybackIdle()
        assertEquals(VoicePhase.LISTENING, vm.state.value.phase)
    }

    @Test
    fun httpVoiceConfirmation_strictlyRequiresExplicitHa() = runTest(testDispatcher) {
        val fakeLogs = FakeToolLogRepository()
        val vm = createViewModel(toolLogRepository = fakeLogs)
        val approvedSteps = mutableListOf<ToolStep>()
        val spokenReplies = mutableListOf<String>()
        val job = launch(testDispatcher) {
            vm.executeApprovedAction.collect { approvedSteps += it }
        }

        val smsStep = ToolStep(
            toolName = "send_sms",
            inputSummary = "Ali (+998901234567)",
            outputSummary = "SMS tayyorlandi",
            actionType = "SMS",
            actionPayload = """{"number":"+998901234567","name":"Ali","text":"Salom"}""",
        )

        // 1. "yo'q" cancels via HTTP submitSpokenQuery
        vm.requestPhoneAction(smsStep)
        assertEquals(smsStep, vm.state.value.pendingDangerousAction)
        vm.submitSpokenQuery("yo'q") { spokenReplies += it }
        assertNull(vm.state.value.pendingDangerousAction)
        assertTrue(approvedSteps.isEmpty())
        assertEquals("CANCELLED", fakeLogs.entries.last().status)
        assertEquals("Amal bekor qilindi.", spokenReplies.last())

        // 2. Ambiguous answer also cancels
        vm.requestPhoneAction(smsStep)
        vm.submitSpokenQuery("balki keyin") { spokenReplies += it }
        assertNull(vm.state.value.pendingDangerousAction)
        assertTrue(approvedSteps.isEmpty())
        assertEquals("CANCELLED", fakeLogs.entries.last().status)

        // 3. Explicit "ha" executes
        vm.requestPhoneAction(smsStep)
        vm.submitSpokenQuery("ha") { spokenReplies += it }
        assertNull(vm.state.value.pendingDangerousAction)
        assertEquals(listOf(smsStep), approvedSteps)
        assertEquals("EXECUTED", fakeLogs.entries.last().status)
        assertEquals("Bajarilmoqda.", spokenReplies.last())
        job.cancel()
    }

    private fun createViewModel(
        realtimeProvider: FakeRealtimeProvider = FakeRealtimeProvider(),
        realtimeToolExecutor: FakeRealtimeToolExecutor = FakeRealtimeToolExecutor(),
        toolLogRepository: FakeToolLogRepository = FakeToolLogRepository(),
    ): VoiceCallViewModel = VoiceCallViewModel(
        factory = object : PipelineFactory {
            override suspend fun create(): AskPipeline? = null
        },
        conversations = FakeConversationRepository(),
        memory = FakeMemoryRepository(),
        toolLogRepository = toolLogRepository,
        voiceEngine = object : VoiceSynthesisEngine {
            override suspend fun synthesize(text: String): ByteArray? = null
            override suspend fun cloneVoice(name: String, audioBytes: ByteArray, fileName: String): Result<String> =
                Result.failure(UnsupportedOperationException())
        },
        speechEngine = object : SpeechTranscriptionEngine {
            override fun isCloudAvailable(): Boolean = false
            override suspend fun transcribe(audioBytes: ByteArray, fileName: String, languageHint: String): Result<String> =
                Result.failure(UnsupportedOperationException())
        },
        config = FakeConfigRepository(),
        inspector = FakeProviderInspector(),
        settingsRepository = FakeSettingsRepository(),
        phoneAppsGateway = object : PhoneAppsGateway {
            override suspend fun listInstalledApps(): List<InstalledPhoneApp> = emptyList()
            override suspend fun resolveApp(query: String): InstalledPhoneApp? = null
        },
        screenAgentController = FakeScreenAgentController(),
        realtimeProvider = realtimeProvider,
        realtimeToolExecutor = realtimeToolExecutor,
    )

    private class FakeRealtimeProvider : RealtimeProvider {
        private val _events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 32)
        override val events: Flow<RealtimeEvent> = _events.asSharedFlow()
        private val _connected = MutableStateFlow(false)
        override val isConnected: StateFlow<Boolean> = _connected.asStateFlow()
        private val _protocol = MutableStateFlow<RealtimeProtocol?>(null)
        override val activeProtocol: StateFlow<RealtimeProtocol?> = _protocol.asStateFlow()

        var lastConnectedConfig: RealtimeSessionConfig? = null
        var cancelCount: Int = 0
        val toolResults = mutableListOf<Triple<String, String, String>>()
        val imageFrames = mutableListOf<String>()

        suspend fun emit(event: RealtimeEvent) {
            _events.emit(event)
        }

        override fun resolveConfig(
            aiConfig: AiConfig,
            capabilities: ProviderCapabilities,
            instructions: String,
            history: List<ChatMessage>,
            tools: List<RealtimeToolSpec>,
        ): RealtimeSessionConfig? = RealtimeEndpointResolver.resolveSession(aiConfig, capabilities, instructions, history, tools)

        override suspend fun connect(sessionConfig: RealtimeSessionConfig) {
            lastConnectedConfig = sessionConfig
            _protocol.value = sessionConfig.protocol
        }

        override suspend fun sendAudio(pcmBytes: ByteArray) = Unit
        override suspend fun sendImageFrame(base64Jpeg: String) {
            imageFrames += base64Jpeg
        }
        override suspend fun sendText(text: String) = Unit
        override suspend fun sendContext(messages: List<ChatMessage>) = Unit

        override suspend fun sendToolResult(callId: String, toolName: String, outputText: String) {
            toolResults += Triple(callId, toolName, outputText)
        }

        override suspend fun cancelResponse() {
            cancelCount++
        }

        override fun disconnect() {
            _connected.value = false
        }
    }

    private class FakeRealtimeToolExecutor(
        private val tools: List<RealtimeToolSpec> = emptyList(),
        private val results: Map<String, RealtimeToolExecution> = emptyMap(),
    ) : RealtimeToolExecutor {
        override suspend fun listTools(): List<RealtimeToolSpec> = tools
        override suspend fun executeTool(name: String, argumentsJson: String): RealtimeToolExecution? = results[name]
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
        override suspend fun updateMessageToolSteps(messageId: Long, toolSteps: List<ToolStep>) = Unit
        override suspend fun deleteMessagesFrom(conversationId: Long, fromId: Long) = Unit
    }

    private class FakeMemoryRepository : MemoryRepository {
        override fun facts(): Flow<List<MemoryFact>> = emptyFlow()
        override suspend fun snapshot(): List<MemoryFact> = emptyList()
        override suspend fun add(fact: String): Long = 1L
        override suspend fun delete(id: Long) = Unit
        override suspend fun clear() = Unit
    }

    private class FakeConfigRepository : ConfigRepository {
        override val ai = MutableStateFlow(
            AiConfig(
                baseUrl = "https://api.openai.com/v1",
                apiKey = "sk-test-1234",
                model = "gpt-4o-realtime-preview",
            ),
        )
        override val search = MutableStateFlow(SearchConfig())
        override val voice = MutableStateFlow(VoiceConfig())
        override val stt = MutableStateFlow(SttConfig())
        override val imageGen = MutableStateFlow(ImageGenConfig())
        override val github = MutableStateFlow(GitHubConfig())
        override val wakeWord = MutableStateFlow(WakeWordConfig())
        override val modelProfiles = MutableStateFlow<List<ModelProfile>>(emptyList())
        override fun saveAi(config: AiConfig) = Unit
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

    private class FakeProviderInspector : ProviderInspector {
        override val capabilities = MutableStateFlow(ProviderCapabilities())
        override suspend fun inspect(config: AiConfig): ProviderCapabilities = capabilities.value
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
