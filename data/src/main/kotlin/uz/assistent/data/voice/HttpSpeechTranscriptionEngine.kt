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
import uz.assistent.domain.ai.SpeechTranscriptionEngine
import uz.assistent.domain.model.SttMode
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.model.VoiceConfig

/**
 * OpenAI-mos /audio/transcriptions (Groq Whisper, OpenAI Whisper yoki lokal Whisper serveri)
 * orqali o'zbek, rus va ingliz nutqini yuqori aniqlikda matnga aylantiradi.
 */
@Singleton
class HttpSpeechTranscriptionEngine @Inject constructor(
    private val config: ConfigRepository,
    private val client: OkHttpClient,
    private val inspector: ProviderInspector? = null,
) : SpeechTranscriptionEngine {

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
        val stt = config.stt.value
        val effectiveBaseUrl = stt.baseUrl.ifBlank { config.ai.value.baseUrl }.trimEnd('/')
        val effectiveApiKey = stt.apiKey.ifBlank { config.ai.value.apiKey }.trim()

        if (effectiveBaseUrl.isNotBlank() && (effectiveApiKey.isNotBlank() || VoiceConfig.isLocalUrl(effectiveBaseUrl))) {
            val cached = inspector?.capabilities?.value
            val modelToUse = stt.model.takeIf { it.isNotBlank() }
                ?: cached?.sttModel
                ?: defaultModelFor(effectiveBaseUrl)
            return ResolvedEndpoint(
                baseUrl = effectiveBaseUrl,
                apiKey = effectiveApiKey,
                model = modelToUse,
            )
        }

        val candidates = buildList {
            add(config.ai.value)
            config.modelProfiles.value.forEach { add(it.toAiConfig()) }
        }.filter { it.isUsable }

        val best = candidates.firstOrNull() ?: return null
        val cached = inspector?.capabilities?.value
        val modelToUse = stt.model.takeIf { it.isNotBlank() }
            ?: cached?.sttModel
            ?: defaultModelFor(best.baseUrl)

        return ResolvedEndpoint(
            baseUrl = best.baseUrl.trimEnd('/'),
            apiKey = best.apiKey.trim(),
            model = modelToUse,
        )
    }

    private fun isWhisperHost(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("api.groq.com") || lower.contains("api.openai.com")
    }

    private fun defaultModelFor(url: String): String =
        if (url.lowercase().contains("api.groq.com")) "whisper-large-v3-turbo" else "whisper-1"
}
