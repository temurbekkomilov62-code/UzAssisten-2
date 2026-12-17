package uz.assistent.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
import uz.assistent.domain.ai.PipelineFactory
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.SpeechTranscriptionEngine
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
import uz.assistent.domain.tools.ScreenAgentBridge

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
)

@HiltViewModel
class VoiceCallViewModel @Inject constructor(
    private val factory: PipelineFactory,
    private val conversations: ConversationRepository,
    private val memory: MemoryRepository,
    val voiceEngine: VoiceSynthesisEngine,
    private val speechEngine: SpeechTranscriptionEngine,
    private val config: ConfigRepository,
    private val inspector: ProviderInspector,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(
        VoiceCallUiState(
            activeVoice = config.voice.value,
            isCloudSttAvailable = speechEngine.isCloudAvailable(),
            useCloudStt = speechEngine.isCloudAvailable(),
        ),
    )
    val state: StateFlow<VoiceCallUiState> = _state.asStateFlow()
    val isScreenAgentEnabled: StateFlow<Boolean> = ScreenAgentBridge.isServiceEnabled

    private val _pendingActions = MutableSharedFlow<ToolStep>(extraBufferCapacity = 8)
    val pendingActions: SharedFlow<ToolStep> = _pendingActions.asSharedFlow()

    private var conversationId: Long = -1L
    private var pipelineJob: Job? = null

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

            val screenEnabled = ScreenAgentBridge.isServiceEnabled.value
            val qLower = question.lowercase()
            val wantsScreenVisual = screenEnabled &&
                frameAttachment == null &&
                _state.value.isVisionSupported &&
                (qLower.contains("ekran") || qLower.contains("screen") || qLower.contains("экран") || qLower.contains("ko'r"))
            val screenShot = if (wantsScreenVisual) ScreenAgentBridge.captureScreenshot() else null
            val screenSummary = if (screenEnabled && (wantsScreenVisual || qLower.contains("bos") || qLower.contains("yoz") || qLower.contains("ilova"))) {
                ScreenAgentBridge.readScreen().summary
            } else {
                ""
            }

            val attachments = listOfNotNull(frameAttachment ?: screenShot)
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
            val promptLang = when {
                _state.value.speechLocaleTag.startsWith("ru") -> PromptLang.RU
                _state.value.speechLocaleTag.startsWith("en") -> PromptLang.EN
                else -> PromptLang.UZ
            }
            val livePrompt = if (attachments.isNotEmpty()) {
                "Bu Gemini Live uslubidagi jonli ovoz va ko'rish suhbati. Tasvir yoki ekranni tahlil qilib, qisqa, aniq va og'zaki nutqqa qulay (2-4 gap) javob ber."
            } else {
                "Bu jonli ovozli suhbat. Javobni qisqa, tabiiy va og'zaki nutqqa qulay (2-4 gap) qilib ber."
            }
            val ctx = PromptContext(
                date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
                language = promptLang,
                memory = memText,
                spaceInstructions = livePrompt,
                screenContext = screenSummary,
            )

            val answer = StringBuilder()
            val tools = ArrayList<ToolStep>()
            try {
                pipeline.run(
                    history = history,
                    question = question,
                    mode = SearchMode.QUICK,
                    ctx = ctx,
                    attachments = attachments,
                    includeRelated = false,
                    isVoiceLive = true,
                ).collect { event ->
                    when (event) {
                        is PipelineEvent.ToolExecuted -> {
                            tools += event.step
                            _state.update { it.copy(lastTools = tools.toList()) }
                            if (event.step.actionType.isNotBlank()) {
                                _pendingActions.tryEmit(event.step)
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
                if (finalAnswer.isNotEmpty()) {
                    _state.update { it.copy(phase = VoicePhase.SPEAKING) }
                    onSpeakReply(finalAnswer)
                } else {
                    _state.update { it.copy(phase = VoicePhase.IDLE) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: uz.assistent.domain.ai.AiException) {
                val detailLower = e.message.orEmpty().lowercase()
                val msg = when {
                    e.httpCode == 401 || e.httpCode == 403 ->
                        "API kaliti noto'g'ri yoki ruxsat yo'q (${e.httpCode}). ${e.message.orEmpty()}"
                    e.httpCode == 402 || detailLower.contains("insufficient_quota") || detailLower.contains("insufficient credit") ->
                        "API hisobingizda balans yoki oylik kvota tugagan (402). Provayder kabinetini tekshiring."
                    e.httpCode == 429 ->
                        "So'rovlar juda tez yuborildi (429). Bir necha soniya kutib qayta gapiring."
                    e.httpCode == 404 ->
                        "Tanlangan model topilmadi (404). ${e.message.orEmpty()}"
                    e.httpCode in 500..599 ->
                        "Serverda vaqtinchalik uzilish (${e.httpCode}). ${e.message.orEmpty()}"
                    else -> e.message?.takeIf { it.isNotBlank() } ?: "AI xatosi (${e.httpCode})"
                }.trim()
                _state.update { it.copy(phase = VoicePhase.IDLE, error = msg) }
            } catch (e: java.io.IOException) {
                val msg = when (e) {
                    is java.net.UnknownHostException -> "Server manzili topilmadi. Internetni tekshiring."
                    is java.net.SocketTimeoutException -> "Server javob berish vaqti tugadi (Timeout)."
                    else -> "Tarmoq xatosi: ${e.message ?: "ulanish uzildi"}"
                }
                _state.update { it.copy(phase = VoicePhase.IDLE, error = msg) }
            } catch (e: Exception) {
                _state.update { it.copy(phase = VoicePhase.IDLE, error = e.message ?: "Kutilmagan xatolik yuz berdi") }
            }
        }
    }

    fun stopGeneration() {
        pipelineJob?.cancel()
        _state.update { it.copy(phase = VoicePhase.IDLE) }
    }
}
