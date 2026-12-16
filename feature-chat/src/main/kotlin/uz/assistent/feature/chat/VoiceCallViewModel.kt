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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ConversationRepository
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.PipelineFactory
import uz.assistent.domain.ai.SpeechTranscriptionEngine
import uz.assistent.domain.ai.VoiceSynthesisEngine
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.PromptContext
import uz.assistent.domain.model.PromptLang
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.pipeline.PipelineEvent

enum class VoicePhase { IDLE, LISTENING, THINKING, SPEAKING }

data class VoiceCallUiState(
    val phase: VoicePhase = VoicePhase.IDLE,
    val userTranscript: String = "",
    val assistantReply: String = "",
    val speechLocaleTag: String = "uz-UZ",
    val handsFree: Boolean = true,
    val error: String? = null,
    val activeVoice: VoiceConfig = VoiceConfig(),
    val isCloudSttAvailable: Boolean = false,
    val useCloudStt: Boolean = false,
    val isTranscribing: Boolean = false,
    val isCloning: Boolean = false,
    val cloneMessage: String? = null,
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
) : ViewModel() {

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

    init {
        viewModelScope.launch {
            combine(config.voice, config.stt, config.ai, config.modelProfiles) { v, _, _, _ ->
                v to speechEngine.isCloudAvailable()
            }.collect { (v, cloudReady) ->
                _state.update { cur ->
                    val switchedOn = if (!cur.isCloudSttAvailable && cloudReady) true else cur.useCloudStt
                    cur.copy(
                        activeVoice = v,
                        isCloudSttAvailable = cloudReady,
                        useCloudStt = cloudReady && switchedOn,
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

    fun setError(message: String?) {
        _state.update { it.copy(error = message) }
    }

    fun transcribeAndSubmit(audioBytes: ByteArray, onSpeakReply: (String) -> Unit) {
        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch {
            _state.update { it.copy(phase = VoicePhase.THINKING, isTranscribing = true, error = null) }
            val res = speechEngine.transcribe(audioBytes, "call_voice.m4a", _state.value.speechLocaleTag)
            _state.update { it.copy(isTranscribing = false) }
            res.fold(
                onSuccess = { text ->
                    submitSpokenQuery(text, onSpeakReply)
                },
                onFailure = { err ->
                    _state.update { it.copy(phase = VoicePhase.IDLE, error = err.message ?: "Ovoz tanilmadi") }
                },
            )
        }
    }

    fun submitSpokenQuery(text: String, onSpeakReply: (String) -> Unit) {
        val question = text.trim()
        if (question.isEmpty()) {
            _state.update { it.copy(phase = VoicePhase.IDLE) }
            return
        }
        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch {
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

            val isNew = conversationId < 0
            val history = if (isNew) emptyList() else conversations.history(conversationId)
            if (isNew) {
                conversationId = conversations.create("Ovozli: ${question.take(28)}")
            }
            conversations.addMessage(conversationId, ChatMessage(role = Role.USER, content = question))

            val memText = memory.snapshot().joinToString("\n") { "- ${it.fact}" }
            val promptLang = when {
                _state.value.speechLocaleTag.startsWith("ru") -> PromptLang.RU
                _state.value.speechLocaleTag.startsWith("en") -> PromptLang.EN
                else -> PromptLang.UZ
            }
            val ctx = PromptContext(
                date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
                language = promptLang,
                memory = memText,
                spaceInstructions = "Bu jonli ovozli suhbat. Javobni qisqa, tabiiy va og'zaki nutqqa qulay (2-4 gap) qilib ber.",
            )

            val answer = StringBuilder()
            val tools = ArrayList<ToolStep>()
            try {
                pipeline.run(history, question, SearchMode.QUICK, ctx).collect { event ->
                    when (event) {
                        is PipelineEvent.ToolExecuted -> {
                            tools += event.step
                            _state.update { it.copy(lastTools = tools.toList()) }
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
            } catch (e: Exception) {
                _state.update { it.copy(phase = VoicePhase.IDLE, error = e.message ?: "Xatolik") }
            }
        }
    }

    fun stopGeneration() {
        pipelineJob?.cancel()
        _state.update { it.copy(phase = VoicePhase.IDLE) }
    }

    fun cloneVoice(name: String, audioBytes: ByteArray, fileName: String) {
        viewModelScope.launch {
            _state.update { it.copy(isCloning = true, cloneMessage = null) }
            val res = voiceEngine.cloneVoice(name, audioBytes, fileName)
            _state.update {
                res.fold(
                    onSuccess = { id -> it.copy(isCloning = false, cloneMessage = "Klon ovoz faollashtirildi (ID: $id)") },
                    onFailure = { err -> it.copy(isCloning = false, cloneMessage = err.message ?: "Klonlash xatosi") },
                )
            }
        }
    }
}
