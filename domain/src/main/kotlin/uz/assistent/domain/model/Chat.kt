package uz.assistent.domain.model

import kotlinx.serialization.Serializable

enum class Role { SYSTEM, USER, ASSISTANT }

enum class AttachmentKind { IMAGE, DOCUMENT }

enum class AgentTaskRole { PICKER, PLANNER, BUILDER }

enum class AgentTaskStatus { PENDING, IN_PROGRESS, DONE, FAILED }

@Serializable
data class AgentTaskStep(
    val id: String,
    val role: AgentTaskRole,
    val title: String,
    val status: AgentTaskStatus,
    val note: String = "",
)

@Serializable
data class Attachment(
    val id: String,
    val name: String,
    val mimeType: String,
    val kind: AttachmentKind,
    val uri: String = "",
    val textContent: String = "",
    val base64Data: String = "",
)

@Serializable
data class ToolStep(
    val toolName: String,
    val inputSummary: String,
    val outputSummary: String,
    val actionType: String = "",
    val actionPayload: String = "",
    val id: String = "",
)

/** Qidiruv manbasi. [index] javobdagi [n] havolaga mos (1 dan boshlanadi). */
@Serializable
data class Source(
    val index: Int,
    val title: String,
    val url: String,
    val snippet: String = "",
    val domain: String = "",
    val date: String = "",
)

data class ChatMessage(
    val id: Long = 0,
    val role: Role,
    val content: String,
    val sources: List<Source> = emptyList(),
    val related: List<String> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val toolSteps: List<ToolStep> = emptyList(),
    val taskSteps: List<AgentTaskStep> = emptyList(),
)

data class Conversation(
    val id: Long,
    val title: String,
    val pinned: Boolean,
    val updatedAt: Long,
    val spaceId: Long? = null,
)

data class Space(
    val id: Long = 0,
    val name: String,
    val description: String,
    val instructions: String,
    val defaultFocus: Focus = Focus.ALL,
    val iconKey: String = "spark",
    val isBuiltin: Boolean = false,
    val updatedAt: Long = 0L,
)

data class MemoryFact(
    val id: Long = 0,
    val fact: String,
    val createdAt: Long = 0L,
)

enum class Focus { ALL, ACADEMIC, NEWS, VIDEO, SOCIAL, FINANCE }

enum class PromptLang { UZ, RU, EN }

/** System prompt shablonidagi o'zgaruvchilar (3.4-bo'lim). */
data class PromptContext(
    val date: String,
    val location: String = "noma'lum",
    val language: PromptLang = PromptLang.UZ,
    val memory: String = "",
    val spaceInstructions: String = "",
    val fileContext: String = "",
    val focus: Focus = Focus.ALL,
    val connectedAppsSummary: String = "",
    val screenAgentSummary: String = "",
    val accountSummary: String = "",
)

/** OpenAI-mos API sozlamasi (Perplexity Sonar, lokal serverlar ham shu orqali). */
data class AiConfig(
    val baseUrl: String = "https://api.openai.com/v1",
    val apiKey: String = "",
    val model: String = "gpt-4o-mini",
) {
    val isLocal: Boolean
        get() = VoiceConfig.isLocalUrl(baseUrl)

    val isFreeMode: Boolean
        get() = baseUrl.trim().lowercase().contains("text.pollinations.ai")

    /** Kalit bor yoki manzil lokal bo'lsa (kalit shart emas), so'rov yuborish mumkin. */
    val isUsable: Boolean get() = baseUrl.isNotBlank() && (apiKey.isNotBlank() || isLocal || isFreeMode)

    companion object {
        const val FREE_MODE_BASE_URL = "https://text.pollinations.ai"
        const val FREE_MODE_MODEL = "openai-fast"
        val Free = AiConfig(baseUrl = FREE_MODE_BASE_URL, apiKey = "", model = FREE_MODE_MODEL)
    }
}

data class SearchConfig(val tavilyKey: String = "")

enum class TtsProviderType { AUTO, SYSTEM, ELEVENLABS, OPENAI_COMPAT }

data class VoiceConfig(
    val provider: TtsProviderType = TtsProviderType.AUTO,
    val baseUrl: String = "",
    val apiKey: String = "",
    val voiceId: String = "alloy",
    val modelId: String = "tts-1",
    val clonedVoiceName: String = "",
    val localSamplePath: String = "",
) {
    val isCloudReady: Boolean
        get() = provider != TtsProviderType.SYSTEM &&
            baseUrl.isNotBlank() &&
            (apiKey.isNotBlank() || isLocalUrl(baseUrl))

    companion object {
        fun isLocalUrl(url: String): Boolean {
            val host = runCatching { java.net.URI(url).host?.lowercase() }.getOrNull() ?: return false
            if (host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2" || host.endsWith(".local")) {
                return true
            }
            if (host.startsWith("192.168.") || host.startsWith("10.")) return true
            val match172 = Regex("^172\\.(\\d+)\\..*").find(host)?.groupValues?.getOrNull(1)?.toIntOrNull()
            return match172 != null && match172 in 16..31
        }
    }
}

data class GitHubConfig(
    val token: String = "",
    val defaultUsername: String = "",
)

data class WakeWordConfig(
    val engineType: uz.assistent.domain.ai.WakeWordEngineType = uz.assistent.domain.ai.WakeWordEngineType.VOSK,
    val accessKey: String = "",
    val sensitivity: Float = DEFAULT_SENSITIVITY,
) {
    val isConfigured: Boolean get() = when (engineType) {
        uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE -> accessKey.isNotBlank()
        uz.assistent.domain.ai.WakeWordEngineType.VOSK -> true
    }

    companion object {
        const val KEYWORD_ASSET_FILE = "jarvis_android.ppn"
        const val KEYWORD_LABEL = "Jarvis"
        const val VOSK_WAKE_MODEL_DIR = "vosk-model"
        const val VOSK_STT_MODEL_DIR = "vosk-model-uz"
        const val DEFAULT_SENSITIVITY = 0.6f
        const val MIN_SENSITIVITY = 0.1f
        const val MAX_SENSITIVITY = 1.0f
    }
}

@Serializable
data class ModelProfile(
    val id: String,
    val name: String,
    val baseUrl: String,
    val model: String,
    val apiKey: String = "",
    val isFallback: Boolean = false,
) {
    fun toAiConfig(): AiConfig = AiConfig(baseUrl = baseUrl, apiKey = apiKey, model = model)
    val isUsable: Boolean get() = toAiConfig().isUsable
}

enum class SttMode { AUTO, CLOUD_WHISPER, SYSTEM, VOSK }

data class SttConfig(
    val mode: SttMode = SttMode.AUTO,
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "whisper-large-v3-turbo",
    val language: String = "uz",
) {
    val hasExplicitEndpoint: Boolean
        get() = baseUrl.isNotBlank() && (apiKey.isNotBlank() || VoiceConfig.isLocalUrl(baseUrl))
}

data class ImageGenConfig(
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "dall-e-3",
    val size: String = "1024x1024",
) {
    val hasExplicitEndpoint: Boolean
        get() = baseUrl.isNotBlank() && (apiKey.isNotBlank() || VoiceConfig.isLocalUrl(baseUrl))
}

data class DiscoveredModel(
    val id: String,
    val name: String = id,
    val supportsVision: Boolean = false,
    val supportsImageOutput: Boolean = false,
    val isAudioStt: Boolean = false,
    val isAudioTts: Boolean = false,
    val supportsFileInput: Boolean = false,
    val supportsToolCalling: Boolean = false,
    val supportsRealtime: Boolean = false,
)

data class DetectedProvider(
    val name: String,
    val baseUrl: String,
    val defaultModel: String,
)

data class ProviderCapabilities(
    val tested: Boolean = false,
    val isLoading: Boolean = false,
    val reachable: Boolean = false,
    val providerName: String = "",
    val baseUrl: String = "",
    val activeModel: String = "",
    val recommendedChatModel: String = "",
    val visionSupported: Boolean = false,
    val fileReadingSupported: Boolean = true,
    val toolCallingSupported: Boolean = false,
    val realtimeSupported: Boolean = false,
    val imageGenModel: String? = null,
    val sttModel: String? = null,
    val ttsModel: String? = null,
    val models: List<DiscoveredModel> = emptyList(),
    val errorMessage: String = "",
)

@Serializable
data class FileDiffPayload(
    val filename: String,
    val mode: String = "overwrite",
    val oldText: String = "",
    val newText: String = "",
    val content: String? = null,
    val find: String? = null,
    val replaceWith: String? = null,
    val status: String = "pending",
    val summary: String? = null,
)
