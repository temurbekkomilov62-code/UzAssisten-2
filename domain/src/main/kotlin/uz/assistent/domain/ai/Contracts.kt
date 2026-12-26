package uz.assistent.domain.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.model.Conversation
import uz.assistent.domain.model.DetectedProvider
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.GitHubConfig
import uz.assistent.domain.model.ImageGenConfig
import uz.assistent.domain.model.MemoryFact
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.SearchConfig
import uz.assistent.domain.model.Source
import uz.assistent.domain.model.Space
import uz.assistent.domain.model.SttConfig
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.model.WakeWordConfig
import uz.assistent.domain.pipeline.AskPipeline

/** HTTP xatosi (429, 401...). [message] javob tanasining boshi. */
class AiException(val httpCode: Int, message: String) : Exception(message)

@Serializable
data class ToolCall(
    val name: String,
    val arguments: Map<String, String> = emptyMap(),
)

data class ToolResult(
    val output: String,
    val displayInput: String = "",
    val displayOutput: String = "",
    val actionType: String = "",
    val actionPayload: String = "",
)

interface AgentTool {
    val name: String
    val description: String
    val parametersHint: String
    suspend fun execute(args: Map<String, String>): ToolResult
}

interface AiProvider {
    /** Token-token oqim. Xatoda [AiException] yoki IOException tashlaydi. */
    fun stream(messages: List<ChatMessage>): Flow<String>
    suspend fun complete(messages: List<ChatMessage>): String
}

/** Kalitsiz oddiy rejim provayderi: bitta so'rov, vositalar va qidiruvsiz. */
interface FreeAiProvider : AiProvider

/** Native function calling (masalan Gemini API) qo'llab-quvvatlaydigan provayderlar uchun. */
interface NativeToolCallingProvider : AiProvider {
    fun streamWithTools(
        messages: List<ChatMessage>,
        onToolStep: suspend (uz.assistent.domain.model.ToolStep) -> Unit,
    ): Flow<String>
}

interface SearchProvider {
    suspend fun search(query: String, limit: Int = 6): List<Source>
}

interface ProviderInspector {
    val capabilities: StateFlow<ProviderCapabilities>
    suspend fun inspect(config: AiConfig): ProviderCapabilities
    fun detectByKey(apiKey: String): DetectedProvider? = null
    fun displayNameForUrl(baseUrl: String): String = ""
}

interface PipelineFactory {
    /** Sozlamalar to'liq bo'lmasa null. */
    suspend fun create(): AskPipeline?
}

interface ConfigRepository {
    val ai: StateFlow<AiConfig>
    val search: StateFlow<SearchConfig>
    val voice: StateFlow<VoiceConfig>
    val stt: StateFlow<SttConfig>
    val imageGen: StateFlow<ImageGenConfig>
    val github: StateFlow<GitHubConfig>
    val wakeWord: StateFlow<WakeWordConfig>
    val modelProfiles: StateFlow<List<ModelProfile>>
    fun saveAi(config: AiConfig)
    fun saveSearch(config: SearchConfig)
    fun saveVoice(config: VoiceConfig)
    fun saveStt(config: SttConfig)
    fun saveImageGen(config: ImageGenConfig)
    fun saveGitHub(config: GitHubConfig)
    fun saveWakeWord(config: WakeWordConfig)
    fun saveModelProfile(profile: ModelProfile)
    fun deleteModelProfile(id: String)
    fun activateModelProfile(id: String)
}

interface VoiceSynthesisEngine {
    /** Matnni neyro/klon ovozda MP3/WAV baytlariga aylantiradi (cloud/lokal server tayyor bo'lmasa null). */
    suspend fun synthesize(text: String): ByteArray?

    /** ElevenLabs Instant Voice Cloning API orqali audio namunadan yangi klon ovoz ID yaratadi. */
    suspend fun cloneVoice(name: String, audioBytes: ByteArray, fileName: String = "sample.m4a"): Result<String>
}

interface SpeechTranscriptionEngine {
    /** Bulut/lokal Whisper STT tayyor yoki yo'qligini tekshiradi. */
    fun isCloudAvailable(): Boolean

    /** Audio baytlarni (m4a/mp3/wav) matnga aylantiradi. */
    suspend fun transcribe(
        audioBytes: ByteArray,
        fileName: String = "voice.m4a",
        languageHint: String = "",
    ): Result<String>
}

interface ConversationRepository {
    fun conversations(): Flow<List<Conversation>>
    fun messages(conversationId: Long): Flow<List<ChatMessage>>
    suspend fun history(conversationId: Long): List<ChatMessage>
    suspend fun create(title: String, spaceId: Long? = null): Long
    suspend fun addMessage(conversationId: Long, message: ChatMessage): Long
    suspend fun rename(id: Long, title: String)
    suspend fun setPinned(id: Long, pinned: Boolean)
    suspend fun delete(id: Long)
    suspend fun deleteMessage(messageId: Long)
    suspend fun updateMessageToolSteps(messageId: Long, toolSteps: List<ToolStep>)
    suspend fun deleteMessagesFrom(conversationId: Long, fromId: Long)
}

interface SpaceRepository {
    fun spaces(): Flow<List<Space>>
    suspend fun get(id: Long): Space?
    suspend fun save(space: Space): Long
    suspend fun delete(id: Long)
    suspend fun ensureBuiltins()
}

interface MemoryRepository {
    fun facts(): Flow<List<MemoryFact>>
    suspend fun snapshot(): List<MemoryFact>
    suspend fun add(fact: String): Long
    suspend fun delete(id: Long)
    suspend fun clear()
}

/** Ekranlar orasida biriktirilgan fayl/rasm va rejimni uzatish uchun vaqtinchalik bufer. */
interface DraftPromptRepository {
    fun setPending(
        attachments: List<Attachment> = emptyList(),
        focus: Focus = Focus.ALL,
        spaceId: Long? = null,
    )
    fun consumePending(): PendingDraft
}

data class PendingDraft(
    val attachments: List<Attachment> = emptyList(),
    val focus: Focus = Focus.ALL,
    val spaceId: Long? = null,
)
