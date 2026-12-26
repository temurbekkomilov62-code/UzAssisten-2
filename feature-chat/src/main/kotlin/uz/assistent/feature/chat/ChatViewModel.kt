package uz.assistent.feature.chat

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.assistent.domain.ai.AiException
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ConversationRepository
import uz.assistent.domain.ai.DraftPromptRepository
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.ai.PipelineFactory
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.ai.SpaceRepository
import uz.assistent.domain.ai.SpeechTranscriptionEngine
import uz.assistent.domain.ai.ToolLogRepository
import uz.assistent.domain.ai.VoiceSynthesisEngine
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.AttachmentKind
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.PromptContext
import uz.assistent.domain.model.PromptLang
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.Source
import uz.assistent.domain.model.Space
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.model.FileDiffPayload
import kotlinx.serialization.json.Json
import uz.assistent.domain.hub.ThinkingTraceStep
import uz.assistent.domain.pipeline.PipelineEvent
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.DangerousActionPolicy
import uz.assistent.domain.tools.DocumentRag
import uz.assistent.domain.tools.SharedAgentLoop

enum class ChatError { NOT_CONFIGURED, AUTH, RATE_LIMIT, NETWORK, BUDGET_EXCEEDED, UNKNOWN }

data class StreamingState(
    val text: String = "",
    val sources: List<Source> = emptyList(),
    val toolSteps: List<ToolStep> = emptyList(),
    val thinkingSteps: List<ThinkingTraceStep> = emptyList(),
    val step: PipelineEvent.Step? = null,
)

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val streaming: StreamingState? = null,
    val error: ChatError? = null,
    val errorDetail: String = "",
    val activeSpace: Space? = null,
    val focus: Focus = Focus.ALL,
    val pendingDangerousAction: ToolStep? = null,
)

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val conversations: ConversationRepository,
    private val spaces: SpaceRepository,
    private val memory: MemoryRepository,
    private val toolLogRepository: ToolLogRepository,
    private val draftPrompt: DraftPromptRepository,
    private val factory: PipelineFactory,
    private val config: ConfigRepository,
    private val speechEngine: SpeechTranscriptionEngine,
    private val settingsRepository: SettingsRepository,
    private val inspector: ProviderInspector,
    private val phoneAppsGateway: PhoneAppsGateway,
    private val screenAgentController: ScreenAgentController,
    val voiceEngine: VoiceSynthesisEngine,
) : ViewModel() {

    val initialMode: SearchMode = runCatching {
        SearchMode.valueOf(savedState.get<String>("mode") ?: "QUICK")
    }.getOrDefault(SearchMode.QUICK)

    val activeModel: StateFlow<AiConfig> = config.ai
    val modelProfiles: StateFlow<List<ModelProfile>> = config.modelProfiles
    val capabilities: StateFlow<ProviderCapabilities> = inspector.capabilities
    val tokenUsage: StateFlow<TokenUsageStats> = settingsRepository.tokenUsage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TokenUsageStats())
    private val sessionBaselineTokens = MutableStateFlow<Long?>(null)
    val sessionTokens: StateFlow<Long> = combine(tokenUsage, sessionBaselineTokens) { usage, base ->
        if (base == null) 0L else (usage.totalTokens - base).coerceAtLeast(0L)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val isCloudSttAvailable: StateFlow<Boolean> = combine(
        config.stt,
        config.ai,
        config.modelProfiles,
    ) { _, _, _ -> speechEngine.isCloudAvailable() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), speechEngine.isCloudAvailable())

    private val _isTranscribing = MutableStateFlow(false)
    val isTranscribing: StateFlow<Boolean> = _isTranscribing.asStateFlow()

    val autoRunAppActions: StateFlow<Boolean> = settingsRepository.settings
        .map { it.autoRunAppActions }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val autoSpeakReplies: StateFlow<Boolean> = settingsRepository.settings
        .map { it.autoSpeakReplies }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _liveAppActionStep = MutableSharedFlow<ToolStep>(extraBufferCapacity = 8)
    val liveAppActionStep: SharedFlow<ToolStep> = _liveAppActionStep.asSharedFlow()

    private val _executeApprovedAction = MutableSharedFlow<ToolStep>(extraBufferCapacity = 8)
    val executeApprovedAction: SharedFlow<ToolStep> = _executeApprovedAction.asSharedFlow()

    private val conversationId = MutableStateFlow(savedState.get<Long>("id") ?: -1L)
    private val streaming = MutableStateFlow<StreamingState?>(null)
    private val _latestThinkingSteps = MutableStateFlow<List<ThinkingTraceStep>>(emptyList())
    val latestThinkingSteps: StateFlow<List<ThinkingTraceStep>> = _latestThinkingSteps.asStateFlow()
    private val error = MutableStateFlow<Pair<ChatError, String>?>(null)
    private val activeSpace = MutableStateFlow<Space?>(null)
    private val focusState = MutableStateFlow(Focus.ALL)
    private val pendingDangerousAction = MutableStateFlow<ToolStep?>(null)
    private var confirmTimeoutJob: Job? = null
    private var job: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ChatUiState> = combine(
        conversationId.flatMapLatest { if (it < 0) flowOf(emptyList()) else conversations.messages(it) },
        streaming,
        error,
        activeSpace,
        focusState,
    ) { messages, stream, err, space, focus ->
        ChatUiState(
            messages = messages,
            streaming = stream,
            error = err?.first,
            errorDetail = err?.second.orEmpty(),
            activeSpace = space,
            focus = focus,
        )
    }.combine(pendingDangerousAction) { ui, pending ->
        ui.copy(pendingDangerousAction = pending)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChatUiState())

    init {
        val pending = draftPrompt.consumePending()
        val routeSpaceId = savedState.get<Long>("spaceId")?.takeIf { it > 0L } ?: pending.spaceId
        val routeFocus = savedState.get<String>("focus")?.let { name -> Focus.entries.firstOrNull { it.name == name } }
        focusState.value = when {
            pending.focus != Focus.ALL -> pending.focus
            routeFocus != null && routeFocus != Focus.ALL -> routeFocus
            else -> Focus.ALL
        }

        if (routeSpaceId != null) {
            viewModelScope.launch {
                val sp = spaces.get(routeSpaceId)
                activeSpace.value = sp
                if (sp != null && focusState.value == Focus.ALL) {
                    focusState.value = sp.defaultFocus
                }
            }
        }

        viewModelScope.launch {
            val initial = settingsRepository.tokenUsage.first().totalTokens
            sessionBaselineTokens.value = initial
        }

        val q = savedState.get<String>("q")
        val started = savedState.get<Boolean>("started") ?: false
        if (!q.isNullOrBlank() && !started) {
            savedState["started"] = true
            val mode = runCatching { SearchMode.valueOf(savedState.get<String>("mode") ?: "QUICK") }
                .getOrDefault(SearchMode.QUICK)
            send(q, mode, pending.attachments)
        }
    }

    fun setFocus(focus: Focus) {
        focusState.value = focus
    }

    fun selectModelProfile(id: String) {
        config.activateModelProfile(id)
    }

    fun selectDiscoveredModel(modelId: String) {
        val clean = modelId.trim()
        if (clean.isEmpty()) return
        val next = config.ai.value.copy(model = clean)
        config.saveAi(next)
        if (next.isUsable) {
            viewModelScope.launch { inspector.inspect(next) }
        }
    }

    fun transcribeAudio(
        audioBytes: ByteArray,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (_isTranscribing.value) return
        viewModelScope.launch {
            _isTranscribing.value = true
            try {
                val res = speechEngine.transcribe(audioBytes, "chat_voice.m4a")
                res.fold(
                    onSuccess = { text -> onResult(text) },
                    onFailure = { err -> onError(err.message ?: "STT xatosi") },
                )
            } finally {
                _isTranscribing.value = false
            }
        }
    }

    fun submitVoiceCommand(
        transcript: String,
        mode: SearchMode,
        attachments: List<Attachment> = emptyList(),
    ) {
        val clean = transcript.trim()
        if (clean.isEmpty() && attachments.isEmpty()) return
        val pending = pendingDangerousAction.value
        if (pending != null && clean.isNotEmpty() && attachments.isEmpty()) {
            if (DangerousActionPolicy.isExplicitApproval(clean)) {
                confirmDangerousAction(pending)
            } else {
                dismissDangerousAction(pending)
            }
            return
        }
        send(clean, mode, attachments)
    }

    fun send(
        text: String,
        mode: SearchMode,
        attachments: List<Attachment> = emptyList(),
    ) {
        val question = text.trim()
        if (question.isEmpty() && attachments.isEmpty()) return
        job?.cancel()
        error.value = null
        job = viewModelScope.launch {
            val lang = promptLang()
            val effectiveQuestion = question.ifEmpty {
                when (lang) {
                    PromptLang.RU -> "Проанализируй прикреплённый файл или изображение"
                    PromptLang.EN -> "Analyze the attached file or image"
                    PromptLang.UZ -> "Biriktirilgan fayl yoki rasmni tahlil qil"
                }
            }
            if (settingsRepository.tokenUsage.first().isBudgetExceeded) {
                error.value = ChatError.BUDGET_EXCEEDED to ""
                return@launch
            }
            val pipeline = factory.create()
            if (pipeline == null) {
                error.value = ChatError.NOT_CONFIGURED to ""
                return@launch
            }

            val memoryText = memory.snapshot().joinToString("\n") { "- ${it.fact}" }
            val docAttachments = attachments.filter { it.kind == AttachmentKind.DOCUMENT && it.textContent.isNotBlank() }
            val perDocBudget = if (docAttachments.size > 1) 6_000 else 12_000
            val fileText = docAttachments.joinToString("\n\n") {
                val excerpt = DocumentRag.selectRelevantContext(it.textContent, effectiveQuestion, maxChars = perDocBudget)
                "### ${it.name}\n$excerpt"
            }
            val space = activeSpace.value
            val currentSettings = settingsRepository.settings.first()
            val accountSummary = settingsRepository.accountProfile.first().toPromptSummary()
            val installedApps = runCatching { phoneAppsGateway.listInstalledApps() }.getOrDefault(emptyList())
            val connectedList = installedApps.filter { it.packageName in currentSettings.connectedApps }
            val appsSummary = buildString {
                if (connectedList.isNotEmpty()) {
                    appendLine("Ulangan ilovalar (${connectedList.size}):")
                    connectedList.take(20).forEach { app ->
                        appendLine("- ${app.label} (${app.packageName}) [${app.supportedActions.joinToString(",") { it.wireName }}]")
                    }
                } else if (installedApps.isNotEmpty()) {
                    appendLine("Qurilmadagi asosiy ilovalar:")
                    installedApps.take(15).forEach { app ->
                        appendLine("- ${app.label} (${app.packageName}) [${app.supportedActions.joinToString(",") { it.wireName }}]")
                    }
                }
            }.trim()
            val screenSummary = if (screenAgentController.isEnabled()) {
                "FAOL — ilova ochilgandan so'ng screen_read, screen_look, screen_tap, screen_type, screen_scroll, screen_navigate vositalari bilan ekran ichida harakat qilish mumkin."
            } else {
                "YOQILMAGAN — tizim ilova harakatlari (run_app_action) ishlaydi; ekran ichini ko'rish va yozish uchun Maxsus imkoniyatlar ruxsati kerak."
            }
            val ctx = PromptContext(
                date = today(),
                language = lang,
                memory = memoryText,
                spaceInstructions = space?.instructions.orEmpty(),
                fileContext = fileText,
                focus = focusState.value,
                connectedAppsSummary = appsSummary,
                screenAgentSummary = screenSummary,
                accountSummary = accountSummary,
            )

            var id = conversationId.value
            val isNew = id < 0
            val history = if (isNew) emptyList() else conversations.history(id)
            if (isNew) {
                id = conversations.create(effectiveQuestion.take(40), spaceId = space?.id)
                conversationId.value = id
                savedState["id"] = id
            }
            conversations.addMessage(
                id,
                ChatMessage(role = Role.USER, content = effectiveQuestion, attachments = attachments),
            )

            val answer = StringBuilder()
            var sources = emptyList<Source>()
            var related = emptyList<String>()
            val toolSteps = ArrayList<ToolStep>()
            _latestThinkingSteps.value = emptyList()
            streaming.value = StreamingState()
            try {
                pipeline.run(history, effectiveQuestion, mode, ctx, attachments).collect { event ->
                    when (event) {
                        is PipelineEvent.Thinking -> {
                            _latestThinkingSteps.value = event.steps
                            streaming.update { it?.copy(thinkingSteps = event.steps) }
                        }
                        is PipelineEvent.Status -> streaming.update { it?.copy(step = event.step) }
                        is PipelineEvent.ToolExecuted -> {
                            toolSteps += event.step
                            streaming.update { it?.copy(toolSteps = toolSteps.toList()) }
                            if (event.step.actionType in LIVE_APP_ACTION_TYPES) {
                                _liveAppActionStep.tryEmit(event.step)
                            } else {
                                val logStatus = if (event.step.actionType == BlockedAppsPolicy.ACTION_TYPE_BLOCKED) {
                                    "BLOCKED"
                                } else {
                                    "EXECUTED"
                                }
                                logToolAction(event.step, logStatus)
                            }
                        }
                        is PipelineEvent.SourcesFound -> {
                            sources = event.sources
                            streaming.update { it?.copy(sources = event.sources) }
                        }
                        is PipelineEvent.Token -> {
                            answer.append(event.text)
                            streaming.update { it?.copy(text = answer.toString()) }
                        }
                        is PipelineEvent.Related -> {
                            related = event.questions
                        }
                    }
                }
                conversations.addMessage(
                    id,
                    ChatMessage(
                        role = Role.ASSISTANT,
                        content = answer.toString(),
                        sources = sources,
                        related = related,
                        toolSteps = toolSteps,
                    ),
                )
                if (isNew) {
                    val convId = id
                    launch {
                        val title = pipeline.title(effectiveQuestion, ctx)
                        if (title.isNotBlank()) conversations.rename(convId, title)
                    }
                }
            } catch (e: CancellationException) {
                if (answer.isNotEmpty()) {
                    withContext(NonCancellable) {
                        conversations.addMessage(
                            id,
                            ChatMessage(
                                role = Role.ASSISTANT,
                                content = answer.toString(),
                                sources = sources,
                                toolSteps = toolSteps,
                            ),
                        )
                    }
                }
                throw e
            } catch (e: AiException) {
                error.value = mapHttp(e.httpCode) to e.message.orEmpty()
            } catch (e: IOException) {
                error.value = ChatError.NETWORK to e.message.orEmpty()
            } catch (e: Exception) {
                error.value = ChatError.UNKNOWN to e.message.orEmpty()
            } finally {
                streaming.value = null
            }
        }
    }

    fun stop() {
        SharedAgentLoop.guard.stop()
        uz.assistent.domain.ai.ScreenAgentBridge.hideHighlight()
        job?.cancel()
        job = null
        streaming.value = null
    }

    fun deleteMessage(messageId: Long) {
        viewModelScope.launch {
            conversations.deleteMessage(messageId)
        }
    }

    fun applyDiffStep(messageId: Long, step: ToolStep, diff: FileDiffPayload, summary: String) {
        viewModelScope.launch {
            val msg = state.value.messages.firstOrNull { it.id == messageId } ?: return@launch
            val updated = msg.toolSteps.map { s ->
                if (s === step || (s.id.isNotBlank() && s.id == step.id) || (s.id.isBlank() && s.actionPayload == step.actionPayload)) {
                    s.copy(
                        outputSummary = "Qo'llandi",
                        actionPayload = Json.encodeToString(FileDiffPayload.serializer(), diff.copy(status = "applied", summary = summary)),
                    )
                } else s
            }
            conversations.updateMessageToolSteps(messageId, updated)
        }
    }

    fun rejectDiffStep(messageId: Long, step: ToolStep, diff: FileDiffPayload) {
        viewModelScope.launch {
            val msg = state.value.messages.firstOrNull { it.id == messageId } ?: return@launch
            val updated = msg.toolSteps.map { s ->
                if (s === step || (s.id.isNotBlank() && s.id == step.id) || (s.id.isBlank() && s.actionPayload == step.actionPayload)) {
                    s.copy(
                        outputSummary = "Bekor qilindi",
                        actionPayload = Json.encodeToString(FileDiffPayload.serializer(), diff.copy(status = "rejected", summary = "O'zgarishlar bekor qilindi - fayl o'zgartirilmadi.")),
                    )
                } else s
            }
            conversations.updateMessageToolSteps(messageId, updated)
        }
    }

    fun editUserMessageAndResend(messageId: Long, newText: String, mode: SearchMode) {
        val clean = newText.trim()
        if (clean.isEmpty()) return
        val convId = conversationId.value
        if (convId < 0) return
        val target = state.value.messages.firstOrNull { it.id == messageId } ?: return
        viewModelScope.launch {
            job?.cancel()
            job = null
            streaming.value = null
            conversations.deleteMessagesFrom(convId, messageId)
            send(clean, mode, target.attachments)
        }
    }

    fun regenerateFromAssistant(assistantMessageId: Long, mode: SearchMode) {
        val convId = conversationId.value
        if (convId < 0) return
        val msgs = state.value.messages
        val idx = msgs.indexOfFirst { it.id == assistantMessageId }
        if (idx < 0) return
        val userMsg = msgs.subList(0, idx).lastOrNull { it.role == Role.USER } ?: return
        viewModelScope.launch {
            job?.cancel()
            job = null
            streaming.value = null
            conversations.deleteMessagesFrom(convId, userMsg.id)
            send(userMsg.content, mode, userMsg.attachments)
        }
    }

    fun dismissError() {
        error.value = null
    }

    fun requestPhoneAction(step: ToolStep) {
        if (DangerousActionPolicy.isDangerous(step)) {
            confirmTimeoutJob?.cancel()
            pendingDangerousAction.value = step
            confirmTimeoutJob = viewModelScope.launch {
                delay(DangerousActionPolicy.CONFIRM_TIMEOUT_MS)
                if (pendingDangerousAction.value == step) {
                    dismissDangerousAction(step)
                }
            }
        } else {
            logToolAction(step, "EXECUTED")
            _executeApprovedAction.tryEmit(step)
        }
    }

    fun confirmDangerousAction(step: ToolStep) {
        confirmTimeoutJob?.cancel()
        confirmTimeoutJob = null
        pendingDangerousAction.value = null
        logToolAction(step, "EXECUTED")
        _executeApprovedAction.tryEmit(step)
    }

    fun dismissDangerousAction(step: ToolStep) {
        confirmTimeoutJob?.cancel()
        confirmTimeoutJob = null
        pendingDangerousAction.value = null
        logToolAction(step, "CANCELLED")
    }

    private fun logToolAction(step: ToolStep, status: String) {
        viewModelScope.launch {
            runCatching {
                toolLogRepository.log(
                    toolName = step.toolName,
                    actionType = step.actionType,
                    payload = DangerousActionPolicy.redactPayloadForLog(step.actionPayload),
                    summary = DangerousActionPolicy.redactSummaryForLog(step.inputSummary),
                    status = status,
                )
            }
        }
    }

    companion object {
        private val LIVE_APP_ACTION_TYPES = setOf(
            "APP_ACTION",
            "OPEN_APP",
            "SET_ALARM",
            "SET_TIMER",
            "OPEN_URL",
            "COMPOSE_EMAIL",
            "SHARE_TEXT",
            "SMS",
            "CALL",
        )
    }

    private fun mapHttp(code: Int) = when (code) {
        401, 403 -> ChatError.AUTH
        402, 429 -> ChatError.RATE_LIMIT
        else -> ChatError.UNKNOWN
    }

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private suspend fun promptLang(): PromptLang {
        val appSettings = runCatching { settingsRepository.settings.first() }.getOrNull()
        val selected = appSettings?.responseLanguage
            ?.takeIf { it != AppLanguage.SYSTEM }
            ?: appSettings?.language
            ?: AppLanguage.SYSTEM
        return when (selected) {
            AppLanguage.UZ -> PromptLang.UZ
            AppLanguage.RU -> PromptLang.RU
            AppLanguage.EN -> PromptLang.EN
            AppLanguage.SYSTEM -> when (Locale.getDefault().language) {
                "ru" -> PromptLang.RU
                "en" -> PromptLang.EN
                else -> PromptLang.UZ
            }
        }
    }
}
