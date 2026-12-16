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
import uz.assistent.domain.ai.VoiceSynthesisEngine
import uz.assistent.domain.model.TtsProviderType

/**
 * Neyro va klon ovoz sintezi:
 * - ElevenLabs (o'zbek tilini multilingual v2/flash orqali qo'llab-quvvatlaydi + Instant Voice Cloning)
 * - OpenAI-mos /audio/speech (OpenAI TTS yoki lokal XTTS-v2 / Fish Speech / Kokoro serveri)
 */
@Singleton
class HttpVoiceSynthesisEngine @Inject constructor(
    private val config: ConfigRepository,
    private val client: OkHttpClient,
) : VoiceSynthesisEngine {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun synthesize(text: String): ByteArray? = withContext(Dispatchers.IO) {
        val cfg = config.voice.value
        if (!cfg.isCloudReady || text.isBlank()) return@withContext null

        val cleanText = text
            .replace(Regex("```[\\s\\S]*?```"), " kod bloki ")
            .replace(Regex("[#*`\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(2500)
        if (cleanText.isBlank()) return@withContext null

        val base = cfg.baseUrl.trimEnd('/')
        val request = when (cfg.provider) {
            TtsProviderType.ELEVENLABS -> {
                val payload = buildJsonObject {
                    put("text", cleanText)
                    put("model_id", cfg.modelId.ifBlank { "eleven_multilingual_v2" })
                }.toString()
                Request.Builder()
                    .url("$base/text-to-speech/${cfg.voiceId.ifBlank { "JBFqnCBsd6RMkjVDRZzb" }}")
                    .header("xi-api-key", cfg.apiKey)
                    .header("Accept", "audio/mpeg")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
            }
            TtsProviderType.OPENAI_COMPAT -> {
                val payload = buildJsonObject {
                    put("model", cfg.modelId.ifBlank { "tts-1" })
                    put("input", cleanText)
                    put("voice", cfg.voiceId.ifBlank { "alloy" })
                    put("response_format", "mp3")
                }.toString()
                Request.Builder()
                    .url("$base/audio/speech")
                    .apply { if (cfg.apiKey.isNotBlank()) header("Authorization", "Bearer ${cfg.apiKey}") }
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
            }
            TtsProviderType.SYSTEM -> return@withContext null
        }

        runCatching {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.bytes()?.takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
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
