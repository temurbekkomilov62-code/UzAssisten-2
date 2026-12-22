package uz.assistent.data.voice

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.SpeechToTextEngine
import uz.assistent.domain.ai.SpeechTranscriptionEngine
import uz.assistent.domain.ai.SttEngineStatus
import uz.assistent.domain.ai.SttEngineType
import uz.assistent.domain.model.SttMode

/**
 * OpenAI-mos /audio/transcriptions (Groq Whisper, OpenAI Whisper yoki lokal Whisper serveri)
 * orqali o'zbek, rus va ingliz nutqini yuqori aniqlikda matnga aylantiradi.
 */
@Singleton
class HttpSpeechTranscriptionEngine @Inject constructor(
    private val config: ConfigRepository,
    private val client: OkHttpClient,
    private val inspector: ProviderInspector? = null,
) : SpeechTranscriptionEngine, SpeechToTextEngine {

    override val type: SttEngineType = SttEngineType.CLOUD_WHISPER
    override val displayName: String = "Cloud Whisper (OpenAI / Groq)"

    override fun checkStatus(): SttEngineStatus = SttEngineStatus(
        isAvailable = isCloudAvailable(),
        missingReason = if (isCloudAvailable()) null else "Whisper STT sozlanmagan (Sozlamalarda Groq/OpenAI kalit kiriting)",
    )

    constructor(config: ConfigRepository, client: OkHttpClient) : this(config, client, null)

    private val json = Json { ignoreUnknownKeys = true }

    private data class ResolvedEndpoint(
        val baseUrl: String,
        val apiKey: String,
        val model: String,
    )

    override fun isCloudAvailable(): Boolean = resolveEndpoint() != null

    override suspend fun transcribe(
        audioBytes: ByteArray,
        fileName: String,
        languageHint: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (audioBytes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Bo'sh audio"))
        }
        val endpoint = resolveEndpoint()
            ?: return@withContext Result.failure(
                IllegalStateException("Whisper STT sozlanmagan (Sozlamalarda Groq/OpenAI yoki STT URL kiriting)"),
            )

        val stt = config.stt.value
        val lang = languageHint.trim()
            .substringBefore('-')
            .lowercase()
            .ifBlank { stt.language.trim().substringBefore('-').lowercase() }

        val mediaType = when {
            fileName.endsWith(".wav", ignoreCase = true) -> "audio/wav"
            fileName.endsWith(".mp3", ignoreCase = true) -> "audio/mpeg"
            else -> "audio/mp4"
        }.toMediaType()

        val bodyBuilder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName, audioBytes.toRequestBody(mediaType))
            .addFormDataPart("model", endpoint.model)
            .addFormDataPart("response_format", "json")

        if (lang.isNotBlank() && lang != "auto") {
            bodyBuilder.addFormDataPart("language", lang)
        }
        if (lang == "uz") {
            bodyBuilder.addFormDataPart(
                "prompt",
                "O'zbek tilida lotin alifbosida aniq yozing. Masalan: Assalomu alaykum, bugun ob-havo qanday?",
            )
        }

        val url = "${endpoint.baseUrl.trimEnd('/')}/audio/transcriptions"
        val request = Request.Builder()
            .url(url)
            .apply {
                if (endpoint.apiKey.isNotBlank()) {
                    header("Authorization", "Bearer ${endpoint.apiKey}")
                }
            }
            .post(bodyBuilder.build())
            .build()

        runCatching {
            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("STT HTTP ${resp.code}: ${raw.take(220)}")
                }
                val text = json.parseToJsonElement(raw).jsonObject["text"]
                    ?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (text.isEmpty()) {
                    throw IllegalStateException("Nutq aniqlanmadi")
                }
                text
            }
        }
    }

    private fun resolveEndpoint(): ResolvedEndpoint? {
        val stt = config.stt.value
        if (stt.mode == SttMode.SYSTEM) return null

        if (stt.hasExplicitEndpoint) {
            return ResolvedEndpoint(
                baseUrl = stt.baseUrl.trimEnd('/'),
                apiKey = stt.apiKey.trim(),
                model = stt.model.ifBlank { defaultModelFor(stt.baseUrl) },
            )
        }

        if (stt.mode == SttMode.CLOUD_WHISPER) {
            return autoFromAiOrProfiles()
        }

        return autoFromAiOrProfiles()
    }

    private fun autoFromAiOrProfiles(): ResolvedEndpoint? {
        val candidates = buildList {
            add(config.ai.value)
            config.modelProfiles.value.forEach { add(it.toAiConfig()) }
        }.filter { it.isUsable }

        val cached = inspector?.capabilities?.value
        if (cached != null && !cached.sttModel.isNullOrBlank()) {
            val matchedCached = candidates.firstOrNull {
                it.baseUrl.trim().trimEnd('/').equals(cached.baseUrl, ignoreCase = true)
            }
            if (matchedCached != null) {
                return ResolvedEndpoint(
                    baseUrl = matchedCached.baseUrl.trimEnd('/'),
                    apiKey = matchedCached.apiKey.trim(),
                    model = cached.sttModel!!,
                )
            }
        }

        val matched = candidates.firstOrNull { cfg ->
            isWhisperHost(cfg.baseUrl)
        } ?: return null

        return ResolvedEndpoint(
            baseUrl = matched.baseUrl.trimEnd('/'),
            apiKey = matched.apiKey.trim(),
            model = defaultModelFor(matched.baseUrl),
        )
    }

    private fun isWhisperHost(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("api.groq.com") || lower.contains("api.openai.com")
    }

    private fun defaultModelFor(url: String): String =
        if (url.lowercase().contains("api.groq.com")) "whisper-large-v3-turbo" else "whisper-1"
}
