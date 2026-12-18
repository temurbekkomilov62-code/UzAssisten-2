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
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.ai.PipelineFactory
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.ScreenAgentController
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
    private val phoneAppsGateway: PhoneAppsGateway,
    private val screenAgentController: ScreenAgentController,
) : ViewModel() {

    private val _liveAppActionStep = MutableSharedFlow<ToolStep>(extraBufferCapacity = 8)
    val liveAppActionStep: SharedFlow<ToolStep> = _liveAppActionStep.asSharedFlow()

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
            } catch (e: Exception) {
                _state.update { it.copy(phase = VoicePhase.IDLE, error = e.message ?: "Xatolik") }
            }
        }
    }

    fun stopGeneration() {
        pipelineJob?.cancel()
        _state.update { it.copy(phase = VoicePhase.IDLE) }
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
        )
    }
}
