package uz.assistent.data.voice

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.VoiceSynthesisEngine
import uz.assistent.domain.model.TtsProviderType
import uz.assistent.domain.model.VoiceConfig

/**
 * Neyro va klon ovoz sintezi:
 * - AUTO: Asosiy AI API kalitidan (OpenAI yoki TTS qo'llovchi server) avtomatik foydalanadi, bo'lmasa tizim TTS ishlaydi
 * - ElevenLabs (o'zbek tilini multilingual v2/flash orqali qo'llab-quvvatlaydi + Instant Voice Cloning)
 * - OpenAI-mos /audio/speech (OpenAI TTS yoki lokal XTTS-v2 / Fish Speech / Kokoro serveri)
 */
@Singleton
class HttpVoiceSynthesisEngine @Inject constructor(
    private val config: ConfigRepository,
    private val client: OkHttpClient,
    private val inspector: ProviderInspector? = null,
) : VoiceSynthesisEngine {

    constructor(config: ConfigRepository, client: OkHttpClient) : this(config, client, null)

    private val json = Json { ignoreUnknownKeys = true }

    private sealed interface ResolvedTts {
        data class ElevenLabs(val baseUrl: String, val apiKey: String, val voiceId: String, val modelId: String) : ResolvedTts
        data class OpenAiCompat(val baseUrl: String, val apiKey: String, val voiceId: String, val modelId: String) : ResolvedTts
    }

    override suspend fun synthesize(text: String): ByteArray? = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext null
        val resolved = resolveTts(config.voice.value) ?: return@withContext null

        val cleanText = text
            .replace(Regex("```[\\s\\S]*?```"), " kod bloki ")
            .replace(Regex("[#*`\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(2500)
        if (cleanText.isBlank()) return@withContext null

        val request = when (resolved) {
            is ResolvedTts.ElevenLabs -> {
                val payload = buildJsonObject {
                    put("text", cleanText)
                    put("model_id", resolved.modelId)
                }.toString()
                Request.Builder()
                    .url("${resolved.baseUrl}/text-to-speech/${resolved.voiceId}")
                    .header("xi-api-key", resolved.apiKey)
                    .header("Accept", "audio/mpeg")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
            }
            is ResolvedTts.OpenAiCompat -> {
                val payload = buildJsonObject {
                    put("model", resolved.modelId)
                    put("input", cleanText)
                    put("voice", resolved.voiceId)
                    put("response_format", "mp3")
                }.toString()
                Request.Builder()
                    .url("${resolved.baseUrl}/audio/speech")
                    .apply { if (resolved.apiKey.isNotBlank()) header("Authorization", "Bearer ${resolved.apiKey}") }
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
            }
        }

        runCatching {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.bytes()?.takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
    }

    private fun resolveTts(cfg: VoiceConfig): ResolvedTts? = when (cfg.provider) {
        TtsProviderType.SYSTEM -> null
        TtsProviderType.ELEVENLABS -> {
            val key = cfg.apiKey.trim()
            val base = cfg.baseUrl.trimEnd('/').ifBlank { "https://api.elevenlabs.io/v1" }
            if (key.isBlank()) null
            else ResolvedTts.ElevenLabs(
                baseUrl = base,
                apiKey = key,
                voiceId = cfg.voiceId.ifBlank { "JBFqnCBsd6RMkjVDRZzb" },
                modelId = cfg.modelId.ifBlank { "eleven_multilingual_v2" },
            )
        }
        TtsProviderType.OPENAI_COMPAT -> {
            val explicitBase = cfg.baseUrl.trimEnd('/')
            val explicitKey = cfg.apiKey.trim()
            val fallbackAi = config.ai.value
            val base = explicitBase.ifBlank { fallbackAi.baseUrl.trimEnd('/') }
            val key = explicitKey.ifBlank { fallbackAi.apiKey.trim() }
            if (base.isBlank() || (key.isBlank() && !VoiceConfig.isLocalUrl(base))) null
            else ResolvedTts.OpenAiCompat(
                baseUrl = base,
                apiKey = key,
                voiceId = cfg.voiceId.ifBlank { "alloy" },
                modelId = cfg.modelId.ifBlank { "tts-1" },
            )
        }
        TtsProviderType.AUTO -> resolveAutoTts(cfg)
    }

    private fun resolveAutoTts(cfg: VoiceConfig): ResolvedTts? {
        if (cfg.baseUrl.isNotBlank() && (cfg.apiKey.isNotBlank() || VoiceConfig.isLocalUrl(cfg.baseUrl))) {
            val base = cfg.baseUrl.trimEnd('/')
            return if (base.lowercase().contains("elevenlabs.io")) {
                ResolvedTts.ElevenLabs(
                    baseUrl = base,
                    apiKey = cfg.apiKey.trim(),
                    voiceId = cfg.voiceId.ifBlank { "JBFqnCBsd6RMkjVDRZzb" },
                    modelId = cfg.modelId.ifBlank { "eleven_multilingual_v2" },
                )
            } else {
                ResolvedTts.OpenAiCompat(
                    baseUrl = base,
                    apiKey = cfg.apiKey.trim(),
                    voiceId = cfg.voiceId.ifBlank { "alloy" },
                    modelId = cfg.modelId.ifBlank { "tts-1" },
                )
            }
        }

        val candidates = buildList {
            add(config.ai.value)
            config.modelProfiles.value.forEach { add(it.toAiConfig()) }
        }.filter { it.isUsable }

        val cached = inspector?.capabilities?.value
        if (cached != null && !cached.ttsModel.isNullOrBlank()) {
            val matched = candidates.firstOrNull {
                it.baseUrl.trim().trimEnd('/').equals(cached.baseUrl, ignoreCase = true)
            }
            if (matched != null) {
                return ResolvedTts.OpenAiCompat(
                    baseUrl = matched.baseUrl.trimEnd('/'),
                    apiKey = matched.apiKey.trim(),
                    voiceId = cfg.voiceId.ifBlank { "alloy" },
                    modelId = cached.ttsModel!!,
                )
            }
        }

        val openAiCandidate = candidates.firstOrNull {
            it.baseUrl.lowercase().contains("api.openai.com")
        } ?: return null

        return ResolvedTts.OpenAiCompat(
            baseUrl = openAiCandidate.baseUrl.trimEnd('/'),
            apiKey = openAiCandidate.apiKey.trim(),
            voiceId = cfg.voiceId.ifBlank { "alloy" },
            modelId = "tts-1",
        )
    }

    override suspend fun cloneVoice(
        name: String,
        audioBytes: ByteArray,
        fileName: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val cfg = config.voice.value
        if (cfg.apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("ElevenLabs API kaliti kiritilmagan"))
        }
        val base = cfg.baseUrl.trimEnd('/')
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("name", name.ifBlank { "UzAssistent Clone" })
            .addFormDataPart("description", "UzAssistent mobile custom cloned voice")
            .addFormDataPart(
                "files",
                fileName,
                audioBytes.toRequestBody("audio/mp4".toMediaType()),
            )
            .build()

        val request = Request.Builder()
            .url("$base/voices/add")
            .header("xi-api-key", cfg.apiKey)
            .post(body)
            .build()

        runCatching {
            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}: ${raw.take(240)}")
                }
                val voiceId = json.parseToJsonElement(raw).jsonObject["voice_id"]?.jsonPrimitive?.contentOrNull
                    ?: throw IllegalStateException("voice_id topilmadi")
                config.saveVoice(
                    cfg.copy(
                        provider = TtsProviderType.ELEVENLABS,
                        voiceId = voiceId,
                        clonedVoiceName = name.ifBlank { "UzAssistent Clone" },
                    ),
                )
                voiceId
            }
        }
    }
}
