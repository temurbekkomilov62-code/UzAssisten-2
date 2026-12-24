package uz.assistent.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ConversationRepository
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.ai.PipelineFactory
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.RealtimeAudioFormat
import uz.assistent.domain.ai.RealtimeEndpointResolver
import uz.assistent.domain.ai.RealtimeEvent
import uz.assistent.domain.ai.RealtimeProvider
import uz.assistent.domain.ai.RealtimeToolExecutor
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.ai.SpeechTranscriptionEngine
import uz.assistent.domain.ai.ToolLogRepository
import uz.assistent.domain.ai.VoiceSynthesisEngine
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.PromptContext
import uz.assistent.domain.model.PromptLang
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.pipeline.PipelineEvent
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.DangerousActionPolicy
import uz.assistent.domain.tools.SharedAgentLoop

enum class VoicePhase { IDLE, LISTENING, THINKING, SPEAKING }

data class VoiceCallUiState(
    val phase: VoicePhase = VoicePhase.IDLE,
    val userTranscript: String = "",
    val assistantReply: String = "",
    val speechLocaleTag: String = "uz-UZ",
    val handsFree: Boolean = true,
    val isCameraEnabled: Boolean = false,
    val useFrontCamera: Boolean = false,
    val isVisionSupported: Boolean = true,
    val error: String? = null,
    val activeVoice: VoiceConfig = VoiceConfig(),
    val isCloudSttAvailable: Boolean = false,
    val useCloudStt: Boolean = false,
    val isTranscribing: Boolean = false,
    val isBudgetExceeded: Boolean = false,
    val lastTools: List<ToolStep> = emptyList(),
    val pendingDangerousAction: ToolStep? = null,
    val isRealtimeMode: Boolean = false,
    val isRealtimeConnecting: Boolean = false,
    val realtimeStatus: String? = null,
    val realtimeInputSampleRateHz: Int = RealtimeAudioFormat.SAMPLE_RATE_HZ,
    val firstChunkLatencyMs: Long? = null,
)

@HiltViewModel
class VoiceCallViewModel @Inject constructor(
    private val factory: PipelineFactory,
    private val conversations: ConversationRepository,
    private val memory: MemoryRepository,
    private val toolLogRepository: ToolLogRepository,
    val voiceEngine: VoiceSynthesisEngine,
    private val speechEngine: SpeechTranscriptionEngine,
    private val config: ConfigRepository,
    private val inspector: ProviderInspector,
    private val settingsRepository: SettingsRepository,
    private val phoneAppsGateway: PhoneAppsGateway,
    private val screenAgentController: ScreenAgentController,
    private val realtimeProvider: RealtimeProvider,
    private val realtimeToolExecutor: RealtimeToolExecutor,
) : ViewModel() {

    private val _liveAppActionStep = MutableSharedFlow<ToolStep>(extraBufferCapacity = 8)
    val liveAppActionStep: SharedFlow<ToolStep> = _liveAppActionStep.asSharedFlow()

    private val _executeApprovedAction = MutableSharedFlow<ToolStep>(extraBufferCapacity = 8)
    val executeApprovedAction: SharedFlow<ToolStep> = _executeApprovedAction.asSharedFlow()

    private val _bargeInEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val bargeInEvent: SharedFlow<Unit> = _bargeInEvent.asSharedFlow()

    private val _realtimeAudioChunk = MutableSharedFlow<RealtimeEvent.ResponseAudioChunk>(extraBufferCapacity = 64)
    val realtimeAudioChunk: SharedFlow<RealtimeEvent.ResponseAudioChunk> = _realtimeAudioChunk.asSharedFlow()

    private val _speakNotice = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val speakNotice: SharedFlow<String> = _speakNotice.asSharedFlow()

    private val _state = MutableStateFlow(
        VoiceCallUiState(
            activeVoice = config.voice.value,
            isCloudSttAvailable = speechEngine.isCloudAvailable(),
            useCloudStt = speechEngine.isCloudAvailable(),
        ),
    )
    val state: StateFlow<VoiceCallUiState> = _state.asStateFlow()

    private var conversationId: Long = -1L
    private var pipelineJob: Job? = null
    private var confirmTimeoutJob: Job? = null
    private var realtimeReplyBuffer = StringBuilder()
    private var speechStoppedAtMs: Long = 0L
    private var awaitingFirstChunk: Boolean = false
    private var hadRealtimeAudioInTurn: Boolean = false
    private var hasConnectedRealtimeOnce: Boolean = false
    private var isRealtimeRequested: Boolean = false

    init {
        viewModelScope.launch {
            combine(
                config.voice,
                config.stt,
                config.ai,
                inspector.capabilities,
                settingsRepository.tokenUsage,
            ) { v, _, _, caps, usage ->
                arrayOf(v, speechEngine.isCloudAvailable(), !caps.tested || caps.visionSupported, usage.isBudgetExceeded)
            }.collect { values ->
                val v = values[0] as VoiceConfig
                val cloudReady = values[1] as Boolean
                val visionOk = values[2] as Boolean
                val budgetOver = values[3] as Boolean
                _state.update { cur ->
                    val switchedOn = if (!cur.isCloudSttAvailable && cloudReady) true else cur.useCloudStt
                    cur.copy(
                        activeVoice = v,
                        isCloudSttAvailable = cloudReady,
                        useCloudStt = cloudReady && switchedOn,
                        isVisionSupported = visionOk,
                        isBudgetExceeded = budgetOver,
                    )
                }
            }
        }
        viewModelScope.launch {
            realtimeProvider.events.collect { event ->
                handleRealtimeEvent(event)
            }
        }
    }

    fun startRealtimeIfSupported() {
        if (isRealtimeRequested && (_state.value.isRealtimeMode || _state.value.isRealtimeConnecting)) return
        viewModelScope.launch {
            val aiConfig = config.ai.value
            val caps = inspector.capabilities.value
            val history = if (conversationId >= 0) {
                runCatching {
                    conversations.history(conversationId).takeLast(RealtimeAudioFormat.MAX_RECONNECT_CONTEXT_MESSAGES)
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val instructions = buildRealtimeInstructions()
            val tools = runCatching { realtimeToolExecutor.listTools() }.getOrDefault(emptyList())
            val session = realtimeProvider.resolveConfig(
                aiConfig = aiConfig,
                capabilities = caps,
                instructions = instructions,
                history = history,
                tools = tools,
            )
            if (session == null) {
                isRealtimeRequested = false
                _state.update {
                    it.copy(
                        isRealtimeMode = false,
                        isRealtimeConnecting = false,
                        realtimeStatus = "Oddiy (HTTP)",
                    )
                }
                return@launch
            }
            isRealtimeRequested = true
            hasConnectedRealtimeOnce = false
            realtimeReplyBuffer.clear()
            _state.update {
                it.copy(
                    isRealtimeConnecting = true,
                    realtimeInputSampleRateHz = RealtimeEndpointResolver.inputSampleRateFor(session.protocol),
                    realtimeStatus = "Ulanmoqda…",
                    error = null,
                )
            }
            realtimeProvider.connect(session)
        }
    }

    fun sendRealtimeAudio(pcmBytes: ByteArray) {
        if (!_state.value.isRealtimeMode || pcmBytes.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            realtimeProvider.sendAudio(pcmBytes)
        }
    }

    fun sendRealtimeImageFrame(base64Jpeg: String) {
        val current = _state.value
        if (!current.isRealtimeMode || !current.isCameraEnabled || current.isBudgetExceeded || base64Jpeg.isBlank()) {
            return
        }
        viewModelScope.launch {
            realtimeProvider.sendImageFrame(base64Jpeg)
        }
    }

    fun onRealtimePlaybackIdle() {
        _state.update { cur ->
            if (cur.isRealtimeMode && cur.phase == VoicePhase.SPEAKING) {
                cur.copy(phase = VoicePhase.LISTENING)
            } else {
                cur
            }
        }
    }

    fun stopRealtime() {
        isRealtimeRequested = false
        hasConnectedRealtimeOnce = false
        awaitingFirstChunk = false
        hadRealtimeAudioInTurn = false
        speechStoppedAtMs = 0L
        realtimeReplyBuffer.clear()
        realtimeProvider.disconnect()
        _state.update {
            it.copy(
                isRealtimeMode = false,
                isRealtimeConnecting = false,
            )
        }
    }

    private suspend fun buildRealtimeInstructions(): String {
        val memText = runCatching { memory.snapshot().joinToString("\n") { "- ${it.fact}" } }.getOrDefault("")
        val langHint = when {
            _state.value.speechLocaleTag.startsWith("ru") -> "Javoblarni rus tilida qisqa va tabiiy qilib ber."
            _state.value.speechLocaleTag.startsWith("en") -> "Answer briefly and naturally in English."
            else -> "Javoblarni o'zbek tilida qisqa va tabiiy (2-4 gap) qilib ber."
        }
        return buildString {
            appendLine("Sen UzAssistent — JARVIS uslubidagi shaxsiy ovozli yordamchisan.")
            appendLine(langHint)
            appendLine("XAVFSIZLIK QOIDASI: SMS yuborish, qo'ng'iroq qilish, ma'lumot o'chirish, to'lov yoki sozlamalarni o'zgartirish kabi xavfli amallarni hech qachon tasdiqsiz bajarma. Har doim 'Yuboraymi, janob?' yoki 'Qo'ng'iroq qilaymi, janob?' deb so'ra va faqat foydalanuvchi aniq 'ha' desa bajar.")
            if (memText.isNotBlank()) {
                appendLine("Xotira:")
                appendLine(memText)
            }
        }.trim()
    }

    private fun handleRealtimeEvent(event: RealtimeEvent) {
        when (event) {
            is RealtimeEvent.Connected -> {
                val isReconnect = hasConnectedRealtimeOnce
                hasConnectedRealtimeOnce = true
                hadRealtimeAudioInTurn = false
                _state.update {
                    it.copy(
                        isRealtimeMode = true,
                        isRealtimeConnecting = false,
                        realtimeStatus = "Realtime",
                        error = null,
                    )
                }
                if (isReconnect && conversationId >= 0) {
                    viewModelScope.launch {
                        val recent = runCatching {
                            conversations.history(conversationId)
                                .takeLast(RealtimeAudioFormat.MAX_RECONNECT_CONTEXT_MESSAGES)
                        }.getOrDefault(emptyList())
                        if (recent.isNotEmpty()) {
                            realtimeProvider.sendContext(recent)
                        }
                    }
                }
            }
            RealtimeEvent.SpeechStarted -> {
                awaitingFirstChunk = false
                hadRealtimeAudioInTurn = false
                speechStoppedAtMs = 0L
                realtimeReplyBuffer.clear()
                _bargeInEvent.tryEmit(Unit)
                viewModelScope.launch { realtimeProvider.cancelResponse() }
                _state.update { it.copy(phase = VoicePhase.LISTENING) }
            }
            RealtimeEvent.SpeechStopped -> {
                speechStoppedAtMs = System.currentTimeMillis()
                awaitingFirstChunk = true
                hadRealtimeAudioInTurn = false
                _state.update { it.copy(phase = VoicePhase.THINKING) }
            }
            is RealtimeEvent.PartialTranscript -> {
                _state.update { cur ->
                    val next = if (cur.phase == VoicePhase.LISTENING) {
                        (cur.userTranscript + event.text).takeLast(300)
                    } else {
                        event.text
                    }
                    cur.copy(userTranscript = next, error = null)
                }
            }
            is RealtimeEvent.FinalTranscript -> {
                val transcript = event.text.trim()
                if (transcript.isEmpty()) return
                val pending = _state.value.pendingDangerousAction
                if (pending != null) {
                    if (DangerousActionPolicy.isExplicitApproval(transcript)) {
                        confirmDangerousAction(pending)
                        val reply = "Bajarilmoqda."
                        _state.update {
                            it.copy(userTranscript = transcript, assistantReply = reply, phase = VoicePhase.SPEAKING)
                        }
                        _speakNotice.tryEmit(reply)
                    } else {
                        dismissDangerousAction(pending)
                        val reply = "Amal bekor qilindi."
                        _state.update {
                            it.copy(userTranscript = transcript, assistantReply = reply, phase = VoicePhase.SPEAKING)
                        }
                        _speakNotice.tryEmit(reply)
                    }
                    return
                }
                _state.update { it.copy(userTranscript = transcript, error = null) }
                viewModelScope.launch {
                    runCatching {
                        if (conversationId < 0) {
                            conversationId = conversations.create("Realtime ovoz: ${transcript.take(26)}")
                        }
                        conversations.addMessage(
                            conversationId,
                            ChatMessage(role = Role.USER, content = transcript),
                        )
                    }
                }
            }
            is RealtimeEvent.ResponseAudioChunk -> {
                recordFirstChunkLatencyIfNeeded()
                hadRealtimeAudioInTurn = true
                _realtimeAudioChunk.tryEmit(event)
                _state.update { it.copy(phase = VoicePhase.SPEAKING) }
            }
            is RealtimeEvent.ResponseText -> {
                recordFirstChunkLatencyIfNeeded()
                if (event.isFinal) {
                    val finalReply = event.text.ifBlank { realtimeReplyBuffer.toString() }.trim()
                    realtimeReplyBuffer.clear()
                    val wasAudioTurn = hadRealtimeAudioInTurn
                    hadRealtimeAudioInTurn = false
                    _state.update { cur ->
                        val nextPhase = if (!wasAudioTurn && cur.isRealtimeMode && cur.phase != VoicePhase.IDLE) {
                            VoicePhase.LISTENING
                        } else {
                            cur.phase
                        }
                        cur.copy(
                            assistantReply = finalReply.ifBlank { cur.assistantReply },
                            phase = nextPhase,
                        )
                    }
                    if (finalReply.isNotEmpty()) {
                        viewModelScope.launch {
                            runCatching {
                                if (conversationId >= 0) {
                                    conversations.addMessage(
                                        conversationId,
                                        ChatMessage(role = Role.ASSISTANT, content = finalReply),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    realtimeReplyBuffer.append(event.text)
                    _state.update { it.copy(assistantReply = realtimeReplyBuffer.toString()) }
                }
            }
            is RealtimeEvent.ToolCallRequest -> {
                handleRealtimeToolCall(event)
            }
            is RealtimeEvent.Reconnecting -> {
                _state.update {
                    it.copy(
                        isRealtimeConnecting = true,
                        isRealtimeMode = false,
                        realtimeStatus = "Qayta ulanilmoqda (${event.attempt}/${event.maxAttempts})…",
                    )
                }
            }
            is RealtimeEvent.FallbackToHttp -> {
                isRealtimeRequested = false
                hasConnectedRealtimeOnce = false
                awaitingFirstChunk = false
                _bargeInEvent.tryEmit(Unit)
                _state.update {
                    it.copy(
                        isRealtimeMode = false,
                        isRealtimeConnecting = false,
                        realtimeStatus = "Oddiy (HTTP)",
                        phase = VoicePhase.IDLE,
                        error = event.reason,
                    )
                }
            }
            is RealtimeEvent.Error -> {
                _state.update { it.copy(error = event.message) }
            }
            RealtimeEvent.Disconnected -> {
                awaitingFirstChunk = false
                _state.update {
                    it.copy(
                        isRealtimeMode = false,
                        isRealtimeConnecting = false,
                        phase = if (it.phase == VoicePhase.SPEAKING || it.phase == VoicePhase.THINKING) VoicePhase.IDLE else it.phase,
                    )
                }
            }
        }
    }

    private fun handleRealtimeToolCall(req: RealtimeEvent.ToolCallRequest) {
        viewModelScope.launch {
            val lowerTool = req.toolName.trim().lowercase()
            val mutatingDangerousTools = setOf("delete_file", "delete_memory", "clear_memory", "make_payment", "change_settings")
            if (lowerTool in mutatingDangerousTools) {
                val pendingActionType = when (lowerTool) {
                    "delete_file", "delete_memory", "clear_memory" -> "DELETE"
                    "make_payment" -> "PAYMENT"
                    "change_settings" -> "SETTINGS"
                    else -> "APP_ACTION"
                }
                val summaryName = Regex(""""(?:name|target|to|recipient|number)"\s*:\s*"([^"]+)"""")
                    .find(req.argumentsJson)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.trim()
                    .orEmpty()
                    .ifBlank { req.toolName }
                val pendingStep = ToolStep(
                    toolName = req.toolName,
                    inputSummary = summaryName,
                    outputSummary = "Tasdiq kutilmoqda",
                    actionType = pendingActionType,
                    actionPayload = req.argumentsJson,
                )
                _state.update { cur ->
                    cur.copy(lastTools = (cur.lastTools + pendingStep).takeLast(12))
                }
                requestPhoneAction(pendingStep)
                val prompt = DangerousActionPolicy.formatConfirmationPrompt(pendingStep)
                realtimeProvider.sendToolResult(
                    req.callId,
                    req.toolName,
                    "Tasdiq kutilmoqda: $prompt Foydalanuvchi aniq 'ha' desa bajariladi.",
                )
                return@launch
            }
            val execution = runCatching {
                realtimeToolExecutor.executeTool(req.toolName, req.argumentsJson)
            }.getOrNull()
            if (execution == null) {
                realtimeProvider.sendToolResult(req.callId, req.toolName, "Vosita topilmadi.")
                return@launch
            }
            val step = execution.step
            _state.update { cur ->
                cur.copy(lastTools = (cur.lastTools + step).takeLast(12))
            }
            when {
                step.actionType == BlockedAppsPolicy.ACTION_TYPE_BLOCKED -> {
                    logToolAction(step, "BLOCKED")
                    _state.update { it.copy(error = BlockedAppsPolicy.BLOCKED_MESSAGE_UZ) }
                    realtimeProvider.sendToolResult(req.callId, req.toolName, execution.modelOutput)
                }
                DangerousActionPolicy.isDangerous(step) -> {
                    requestPhoneAction(step)
                    val prompt = DangerousActionPolicy.formatConfirmationPrompt(step)
                    realtimeProvider.sendToolResult(
                        req.callId,
                        req.toolName,
                        "Tasdiq kutilmoqda: $prompt Foydalanuvchi aniq 'ha' desa bajariladi.",
                    )
                }
                step.actionType in LIVE_APP_ACTION_TYPES -> {
                    requestPhoneAction(step)
                    realtimeProvider.sendToolResult(req.callId, req.toolName, execution.modelOutput)
                }
                else -> {
                    logToolAction(step, "EXECUTED")
                    realtimeProvider.sendToolResult(req.callId, req.toolName, execution.modelOutput)
                }
            }
        }
    }

    private fun recordFirstChunkLatencyIfNeeded() {
        if (awaitingFirstChunk && speechStoppedAtMs > 0L) {
            awaitingFirstChunk = false
            val latencyMs = (System.currentTimeMillis() - speechStoppedAtMs).coerceAtLeast(0L)
            _state.update { it.copy(firstChunkLatencyMs = latencyMs) }
        }
    }

    fun setPhase(phase: VoicePhase) {
        _state.update { it.copy(phase = phase) }
    }

    fun setUseCloudStt(enabled: Boolean) {
        _state.update { it.copy(useCloudStt = enabled && it.isCloudSttAvailable) }
    }

    fun setPartialTranscript(text: String) {
        _state.update { it.copy(userTranscript = text, error = null) }
    }

    fun setSpeechLocale(tag: String) {
        _state.update { it.copy(speechLocaleTag = tag) }
    }

    fun setHandsFree(enabled: Boolean) {
        _state.update { it.copy(handsFree = enabled) }
    }

    fun setCameraEnabled(enabled: Boolean) {
        _state.update { it.copy(isCameraEnabled = enabled, error = null) }
    }

    fun flipCamera() {
        _state.update { it.copy(useFrontCamera = !it.useFrontCamera) }
    }

    fun setError(message: String?) {
        _state.update { it.copy(error = message) }
    }

    fun transcribeAndSubmit(
        audioBytes: ByteArray,
        frameAttachment: Attachment? = null,
        onSpeakReply: (String) -> Unit,
    ) {
        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch {
            if (settingsRepository.tokenUsage.first().isBudgetExceeded) {
                _state.update { it.copy(phase = VoicePhase.IDLE, isBudgetExceeded = true) }
                return@launch
            }
            _state.update { it.copy(phase = VoicePhase.THINKING, isTranscribing = true, error = null) }
            val res = speechEngine.transcribe(audioBytes, "call_voice.m4a", _state.value.speechLocaleTag)
            _state.update { it.copy(isTranscribing = false) }
            res.fold(
                onSuccess = { text ->
                    submitSpokenQuery(text, frameAttachment, onSpeakReply)
                },
                onFailure = { err ->
                    _state.update { it.copy(phase = VoicePhase.IDLE, error = err.message ?: "Ovoz tanilmadi") }
                },
            )
        }
    }

    fun submitSpokenQuery(
        text: String,
        frameAttachment: Attachment? = null,
        onSpeakReply: (String) -> Unit,
    ) {
        val question = text.trim()
        if (question.isEmpty()) {
            _state.update { it.copy(phase = VoicePhase.IDLE) }
            return
        }
        val pending = _state.value.pendingDangerousAction
        if (pending != null) {
            if (DangerousActionPolicy.isExplicitApproval(question)) {
                confirmDangerousAction(pending)
                val reply = "Bajarilmoqda."
                _state.update { it.copy(userTranscript = question, assistantReply = reply, phase = VoicePhase.SPEAKING) }
                onSpeakReply(reply)
            } else {
                dismissDangerousAction(pending)
                val reply = "Amal bekor qilindi."
                _state.update { it.copy(userTranscript = question, assistantReply = reply, phase = VoicePhase.SPEAKING) }
                onSpeakReply(reply)
            }
            return
        }
        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch {
            if (settingsRepository.tokenUsage.first().isBudgetExceeded) {
                _state.update { it.copy(phase = VoicePhase.IDLE, isBudgetExceeded = true) }
                return@launch
            }
            _state.update {
                it.copy(
                    phase = VoicePhase.THINKING,
                    userTranscript = question,
                    assistantReply = "",
                    lastTools = emptyList(),
                    error = null,
                )
            }
            val pipeline = factory.create()
            if (pipeline == null) {
                _state.update { it.copy(phase = VoicePhase.IDLE, error = "AI API kaliti Sozlamalarda kiritilmagan") }
                return@launch
            }

            val attachments = listOfNotNull(frameAttachment)
            val isNew = conversationId < 0
            val history = if (isNew) emptyList() else conversations.history(conversationId)
            if (isNew) {
                val prefix = if (attachments.isNotEmpty()) "Jonli ko'rish" else "Jonli ovoz"
                conversationId = conversations.create("$prefix: ${question.take(26)}")
            }
            conversations.addMessage(
                conversationId,
                ChatMessage(role = Role.USER, content = question, attachments = attachments),
            )

            val memText = memory.snapshot().joinToString("\n") { "- ${it.fact}" }
            val currentSettings = settingsRepository.settings.first()
            val accountSummary = settingsRepository.accountProfile.first().toPromptSummary()
            val installedApps = runCatching { phoneAppsGateway.listInstalledApps() }.getOrDefault(emptyList())
            // Telefondagi ilovalar avtomatik ulangan hisoblanadi (bloklanganlaridan tashqari).
            val connectedList = installedApps.filter { it.packageName !in currentSettings.blockedApps }
                .ifEmpty { installedApps }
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
                "FAOL — ilovaga kirib ekranni o'qish, bosish va yozish mumkin."
            } else {
                "YOQILMAGAN — tizim ilova harakatlari ishlaydi."
            }
            val promptLang = when {
                _state.value.speechLocaleTag.startsWith("ru") -> PromptLang.RU
                _state.value.speechLocaleTag.startsWith("en") -> PromptLang.EN
                else -> PromptLang.UZ
            }
            val livePrompt = if (attachments.isNotEmpty()) {
                "Bu jonli ovoz va kamera ko'rish suhbati. Kameradagi tasvirni tahlil qilib, kerak bo'lsa telefon/ilova amallarini bajar va qisqa, og'zaki nutqqa qulay (2-4 gap) javob ber."
            } else {
                "Bu jonli ovozli suhbat. Foydalanuvchi telefon yoki ilova amallarini (ilovaga kirish, xabar, qo'ng'iroq, budilnik, qidiruv, ekran boshqaruvi) so'rasa darhol vositalardan foydalanib bajar va natijani qisqa, tabiiy (2-4 gap) qilib ayt."
            }
            val ctx = PromptContext(
                date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
                language = promptLang,
                memory = memText,
                spaceInstructions = livePrompt,
                connectedAppsSummary = appsSummary,
                screenAgentSummary = screenSummary,
                accountSummary = accountSummary,
            )

            val answer = StringBuilder()
            val tools = ArrayList<ToolStep>()
            try {
                pipeline.run(history, question, SearchMode.QUICK, ctx, attachments).collect { event ->
                    when (event) {
                        is PipelineEvent.ToolExecuted -> {
                            tools += event.step
                            _state.update { it.copy(lastTools = tools.toList()) }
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
                        is PipelineEvent.Token -> {
                            answer.append(event.text)
                            _state.update { it.copy(assistantReply = answer.toString()) }
                        }
                        else -> Unit
                    }
                }
                val finalAnswer = answer.toString().trim()
                conversations.addMessage(
                    conversationId,
                    ChatMessage(role = Role.ASSISTANT, content = finalAnswer, toolSteps = tools),
                )
                val dangerousStep = _state.value.pendingDangerousAction
                    ?: tools.lastOrNull { DangerousActionPolicy.isDangerous(it) }
                if (dangerousStep != null) {
                    val prompt = DangerousActionPolicy.formatConfirmationPrompt(dangerousStep)
                    _state.update {
                        it.copy(
                            assistantReply = prompt.ifBlank { finalAnswer },
                            phase = VoicePhase.SPEAKING,
                        )
                    }
                } else if (finalAnswer.isNotEmpty()) {
                    _state.update { it.copy(phase = VoicePhase.SPEAKING) }
                    onSpeakReply(finalAnswer)
                } else {
                    _state.update { it.copy(phase = VoicePhase.IDLE) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(phase = VoicePhase.IDLE, error = e.message ?: "Xatolik") }
            }
        }
    }

    fun stopGeneration() {
        SharedAgentLoop.guard.stop()
        uz.assistent.domain.ai.ScreenAgentBridge.hideHighlight()
        pipelineJob?.cancel()
        if (_state.value.isRealtimeMode) {
            _bargeInEvent.tryEmit(Unit)
            viewModelScope.launch { realtimeProvider.cancelResponse() }
        }
        _state.update { it.copy(phase = VoicePhase.IDLE) }
    }

    override fun onCleared() {
        realtimeProvider.disconnect()
        super.onCleared()
    }

    fun requestPhoneAction(step: ToolStep) {
        if (DangerousActionPolicy.isDangerous(step)) {
            confirmTimeoutJob?.cancel()
            _state.update { it.copy(pendingDangerousAction = step) }
            confirmTimeoutJob = viewModelScope.launch {
                delay(DangerousActionPolicy.CONFIRM_TIMEOUT_MS)
                if (_state.value.pendingDangerousAction == step) {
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
        _state.update { it.copy(pendingDangerousAction = null) }
        logToolAction(step, "EXECUTED")
        _executeApprovedAction.tryEmit(step)
    }

    fun dismissDangerousAction(step: ToolStep) {
        confirmTimeoutJob?.cancel()
        confirmTimeoutJob = null
        _state.update { it.copy(pendingDangerousAction = null) }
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
}
