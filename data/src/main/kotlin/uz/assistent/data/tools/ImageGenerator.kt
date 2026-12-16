package uz.assistent.data.tools

import android.content.Context
import android.util.Base64
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uz.assistent.domain.ai.ConfigRepository

/**
 * OpenAI-mos /images/generations endpointlari (OpenAI DALL-E/GPT-Image, Together FLUX,
 * SiliconFlow, Fireworks yoki lokal SD/ComfyUI OpenAI proksisi) orqali rasm yaratadi.
 */
class ImageGenerator(
    private val context: Context,
    private val client: OkHttpClient,
    private val config: ConfigRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }

    private data class Endpoint(val baseUrl: String, val apiKey: String, val model: String, val size: String)

    fun generate(prompt: String, requestedSize: String = ""): Result<File> {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Rasm tavsifi bo'sh"))
        }
        val endpoint = resolveEndpoint()
            ?: return Result.failure(
                IllegalStateException(
                    "Rasm yaratish uchun Sozlamalarda OpenAI, Together yoki lokal /images/generations API kiriting",
                ),
            )

        val size = requestedSize.trim().ifBlank { endpoint.size }
        val payload = buildJsonObject {
            put("model", endpoint.model)
            put("prompt", cleanPrompt)
            put("n", 1)
            put("size", size)
            if (endpoint.model.contains("dall-e", ignoreCase = true) || endpoint.baseUrl.contains("together", ignoreCase = true)) {
                put("response_format", "b64_json")
            }
        }.toString()

        val req = Request.Builder()
            .url("${endpoint.baseUrl.trimEnd('/')}/images/generations")
            .apply {
                if (endpoint.apiKey.isNotBlank()) header("Authorization", "Bearer ${endpoint.apiKey}")
            }
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            val bytes: ByteArray = client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Rasm API HTTP ${resp.code}: ${raw.take(220)}")
                }
                val item = json.parseToJsonElement(raw).jsonObject["data"]
                    ?.jsonArray?.firstOrNull()?.jsonObject
                    ?: throw IllegalStateException("API rasm ma'lumotini qaytarmadi")

                val b64 = item["b64_json"]?.jsonPrimitive?.contentOrNull
                val imageUrl = item["url"]?.jsonPrimitive?.contentOrNull
                when {
                    !b64.isNullOrBlank() -> Base64.decode(b64, Base64.DEFAULT)
                    !imageUrl.isNullOrBlank() -> downloadBytes(imageUrl)
                    else -> throw IllegalStateException("b64_json yoki url topilmadi")
                }
            }
            if (bytes.isEmpty()) throw IllegalStateException("Bo'sh rasm fayli")
            val dir = File(context.filesDir, "generated_images").apply { mkdirs() }
            val out = File(dir, "uzimg_${System.currentTimeMillis()}.png")
            out.writeBytes(bytes)
            out
        }
    }

    private fun downloadBytes(url: String): ByteArray {
        val req = Request.Builder().url(url).build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Rasm yuklanmadi HTTP ${resp.code}")
            resp.body?.bytes() ?: ByteArray(0)
        }
    }

    private fun resolveEndpoint(): Endpoint? {
        val img = config.imageGen.value
        if (img.hasExplicitEndpoint) {
            return Endpoint(
                baseUrl = img.baseUrl.trimEnd('/'),
                apiKey = img.apiKey.trim(),
                model = img.model.ifBlank { defaultModelFor(img.baseUrl) },
                size = img.size.ifBlank { "1024x1024" },
            )
        }

        val candidates = buildList {
            add(config.ai.value)
            config.modelProfiles.value.forEach { add(it.toAiConfig()) }
        }
        val matched = candidates.firstOrNull { cfg ->
            cfg.isUsable && isImageHost(cfg.baseUrl)
        } ?: return null

        return Endpoint(
            baseUrl = matched.baseUrl.trimEnd('/'),
            apiKey = matched.apiKey.trim(),
            model = defaultModelFor(matched.baseUrl),
            size = "1024x1024",
        )
    }

    private fun isImageHost(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("api.openai.com") ||
            lower.contains("api.together.xyz") ||
            lower.contains("api.fireworks.ai") ||
            lower.contains("api.siliconflow.cn") ||
            lower.contains("api.x.ai")
    }

    private fun defaultModelFor(url: String): String {
        val lower = url.lowercase()
        return when {
            lower.contains("together") -> "black-forest-labs/FLUX.1-schnell"
            lower.contains("siliconflow") -> "black-forest-labs/FLUX.1-schnell"
            else -> "dall-e-3"
        }
    }
}
