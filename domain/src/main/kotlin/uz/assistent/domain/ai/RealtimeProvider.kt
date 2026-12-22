package uz.assistent.domain.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.ToolStep

/**
 * Real-time ovozli audio format va qayta ulanish konstantalari (yagona manba).
 */
object RealtimeAudioFormat {
    const val SAMPLE_RATE_HZ = 24_000
    const val GEMINI_INPUT_SAMPLE_RATE_HZ = 16_000
    const val GEMINI_OUTPUT_SAMPLE_RATE_HZ = 24_000
    const val CHANNELS = 1
    const val BYTES_PER_SAMPLE = 2 // PCM16
    const val CHUNK_DURATION_MS = 100
    const val MAX_RECONNECT_CONTEXT_MESSAGES = 20
    const val BARGE_IN_TARGET_MS = 300L
    const val FIRST_CHUNK_TARGET_MS = 1_000L

    /** Eksponensial backoff: 1, 2, 4, 8, 8 soniya (jami 5 urinish). */
    val RECONNECT_BACKOFF_MS: List<Long> = listOf(1_000L, 2_000L, 4_000L, 8_000L, 8_000L)
}

enum class RealtimeProtocol {
    OPENAI_REALTIME,
    GEMINI_LIVE,
}

data class RealtimeToolSpec(
    val name: String,
    val description: String,
    val parametersJsonSchema: String,
)

data class RealtimeSessionConfig(
    val protocol: RealtimeProtocol,
    val endpointUrl: String,
    val model: String,
    val apiKey: String,
    val instructions: String,
    val voice: String = "",
    val initialHistory: List<ChatMessage> = emptyList(),
    val tools: List<RealtimeToolSpec> = emptyList(),
)

sealed interface RealtimeEvent {
    data class Connected(val latencyMs: Long) : RealtimeEvent
    data class PartialTranscript(val text: String) : RealtimeEvent
    data class FinalTranscript(val text: String) : RealtimeEvent
    data class ResponseAudioChunk(
        val pcmBytes: ByteArray,
        val sampleRateHz: Int = RealtimeAudioFormat.SAMPLE_RATE_HZ,
    ) : RealtimeEvent {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ResponseAudioChunk) return false
            return sampleRateHz == other.sampleRateHz && pcmBytes.contentEquals(other.pcmBytes)
        }

        override fun hashCode(): Int = 31 * pcmBytes.contentHashCode() + sampleRateHz
    }

    data class ResponseText(val text: String, val isFinal: Boolean) : RealtimeEvent
    data class ToolCallRequest(
        val callId: String,
        val toolName: String,
        val argumentsJson: String,
    ) : RealtimeEvent
    data object SpeechStarted : RealtimeEvent
    data object SpeechStopped : RealtimeEvent
    data class Reconnecting(val attempt: Int, val maxAttempts: Int, val delayMs: Long) : RealtimeEvent
    data class FallbackToHttp(val reason: String) : RealtimeEvent
    data class Error(val message: String, val recoverable: Boolean = true) : RealtimeEvent
    data object Disconnected : RealtimeEvent
}

data class RealtimeToolExecution(
    val step: ToolStep,
    val modelOutput: String,
)

interface RealtimeToolExecutor {
    suspend fun listTools(): List<RealtimeToolSpec>
    suspend fun executeTool(name: String, argumentsJson: String): RealtimeToolExecution?
}

/**
 * Provayderdan mustaqil real-time ovozli WebSocket interfeysi.
 * OpenAI Realtime, Gemini Live yoki boshqa WebSocket provayderlarni almashtirib ishlatish mumkin.
 */
interface RealtimeProvider {
    val events: Flow<RealtimeEvent>
    val isConnected: StateFlow<Boolean>
    val activeProtocol: StateFlow<RealtimeProtocol?>

    fun resolveConfig(
        aiConfig: AiConfig,
        capabilities: ProviderCapabilities,
        instructions: String,
        history: List<ChatMessage> = emptyList(),
        tools: List<RealtimeToolSpec> = emptyList(),
    ): RealtimeSessionConfig?

    suspend fun connect(sessionConfig: RealtimeSessionConfig)
    suspend fun sendAudio(pcmBytes: ByteArray)
    suspend fun sendImageFrame(base64Jpeg: String) {}
    suspend fun sendText(text: String)
    suspend fun sendContext(messages: List<ChatMessage>)
    suspend fun sendToolResult(callId: String, toolName: String, outputText: String) {}
    suspend fun cancelResponse()
    fun disconnect()
}

/**
 * Model nomi va endpointni taxmin qilmasdan, mavjud AiConfig va ProviderCapabilities'dan oladi.
 */
object RealtimeEndpointResolver {
    private const val OPENAI_WS_BASE = "wss://api.openai.com/v1/realtime"
    private const val GEMINI_WS_URI =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    fun resolveProtocol(baseUrl: String, modelId: String): RealtimeProtocol? {
        val u = baseUrl.trim().lowercase()
        val m = modelId.trim().lowercase()
        if (m.isBlank()) return null
        return when {
            u.contains("api.openai.com") && m.contains("realtime") -> RealtimeProtocol.OPENAI_REALTIME
            u.contains("generativelanguage.googleapis.com") &&
                (m.contains("live") || m.contains("native-audio") || m.contains("flash-exp")) ->
                RealtimeProtocol.GEMINI_LIVE
            else -> null
        }
    }

    fun resolveSession(
        aiConfig: AiConfig,
        capabilities: ProviderCapabilities,
        instructions: String,
        history: List<ChatMessage> = emptyList(),
        tools: List<RealtimeToolSpec> = emptyList(),
    ): RealtimeSessionConfig? {
        if (aiConfig.apiKey.isBlank()) return null
        val configuredModel = aiConfig.model.trim()
        val directProtocol = resolveProtocol(aiConfig.baseUrl, configuredModel)
        val discoveredModel = if (directProtocol == null) {
            capabilities.models.firstOrNull { resolveProtocol(aiConfig.baseUrl, it.id) != null }?.id
        } else {
            null
        }
        val selectedModel = if (directProtocol != null) configuredModel else discoveredModel ?: return null
        val protocol = directProtocol ?: resolveProtocol(aiConfig.baseUrl, selectedModel) ?: return null

        val endpoint = when (protocol) {
            RealtimeProtocol.OPENAI_REALTIME -> "$OPENAI_WS_BASE?model=$selectedModel"
            RealtimeProtocol.GEMINI_LIVE -> GEMINI_WS_URI
        }
        return RealtimeSessionConfig(
            protocol = protocol,
            endpointUrl = endpoint,
            model = selectedModel,
            apiKey = aiConfig.apiKey.trim(),
            instructions = instructions,
            initialHistory = history.takeLast(RealtimeAudioFormat.MAX_RECONNECT_CONTEXT_MESSAGES),
            tools = tools,
        )
    }

    fun inputSampleRateFor(protocol: RealtimeProtocol): Int = when (protocol) {
        RealtimeProtocol.OPENAI_REALTIME -> RealtimeAudioFormat.SAMPLE_RATE_HZ
        RealtimeProtocol.GEMINI_LIVE -> RealtimeAudioFormat.GEMINI_INPUT_SAMPLE_RATE_HZ
    }

    fun outputSampleRateFor(protocol: RealtimeProtocol): Int = when (protocol) {
        RealtimeProtocol.OPENAI_REALTIME -> RealtimeAudioFormat.SAMPLE_RATE_HZ
        RealtimeProtocol.GEMINI_LIVE -> RealtimeAudioFormat.GEMINI_OUTPUT_SAMPLE_RATE_HZ
    }
}
