package uz.assistent.data.tools

import android.content.Context
import android.util.Base64
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ProviderInspector

/**
 * OpenAI-mos /images/generations (OpenAI DALL-E/GPT-Image, Together FLUX, SiliconFlow, Fireworks, xAI,
 * lokal SD) hamda OpenRouter /chat/completions (`modalities: ["image", "text"]`) orqali rasm yaratadi.
 */
class ImageGenerator private constructor(
    private val outputDirProvider: () -> File,
    private val client: OkHttpClient,
    private val config: ConfigRepository,
    private val inspector: ProviderInspector? = null,
) {
    constructor(
        context: Context,
        client: OkHttpClient,
        config: ConfigRepository,
        inspector: ProviderInspector? = null,
    ) : this({ File(context.filesDir, "generated_images") }, client, config, inspector)

    internal constructor(
        outputDir: File,
        client: OkHttpClient,
        config: ConfigRepository,
        inspector: ProviderInspector? = null,
    ) : this({ outputDir }, client, config, inspector)
    private val json = Json { ignoreUnknownKeys = true }

    private data class Endpoint(
        val baseUrl: String,
        val apiKey: String,
        val model: String,
        val size: String,
        val useOpenRouterChat: Boolean,
        val useGemini: Boolean = false,
    )

    suspend fun generate(prompt: String, requestedSize: String = ""): Result<File> {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Rasm tavsifi bo'sh"))
        }
        val endpoint = resolveEndpoint()
            ?: return Result.failure(
                IllegalStateException(
                    "Rasm yaratish uchun OpenRouter, OpenAI, Together yoki rasm qo'llovchi AI API kiriting",
                ),
            )

        return when {
            endpoint.useGemini -> generateViaGemini(endpoint, cleanPrompt)
            endpoint.useOpenRouterChat -> generateViaChatModalities(endpoint, cleanPrompt)
            else -> generateViaImagesEndpoint(endpoint, cleanPrompt, requestedSize)
        }
    }

    private fun generateViaGemini(endpoint: Endpoint, cleanPrompt: String): Result<File> {
        val base = endpoint.baseUrl.trimEnd('/').removeSuffix("/openai").removeSuffix("/openai/")
        val model = endpoint.model.trim().substringAfterLast('/')
        val url = "$base/models/$model:generateContent"
        val payload = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    putJsonArray("parts") {
                        addJsonObject { put("text", cleanPrompt) }
                    }
                }
            }
            put(
                "generationConfig",
                buildJsonObject {
                    putJsonArray("responseModalities") {
                        add("TEXT")
                        add("IMAGE")
                    }
                },
            )
        }.toString()

        val req = Request.Builder()
            .url(url)
            .header("x-goog-api-key", endpoint.apiKey)
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            var mime = "image/png"
            val bytes: ByteArray = client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Gemini rasm HTTP ${resp.code}: ${raw.take(220)}")
                }
                val root = json.parseToJsonElement(raw).jsonObject
                val parts = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject?.get("parts")?.jsonArray
                    ?: throw IllegalStateException("Gemini javobida rasm topilmadi")
                var found: String? = null
                for (part in parts) {
                    val obj = runCatching { part.jsonObject }.getOrNull() ?: continue
                    val inline = obj["inlineData"]?.jsonObject ?: obj["inline_data"]?.jsonObject ?: continue
                    val data = inline["data"]?.jsonPrimitive?.contentOrNull
                    if (!data.isNullOrBlank()) {
                        found = data
                        mime = inline["mimeType"]?.jsonPrimitive?.contentOrNull
                            ?: inline["mime_type"]?.jsonPrimitive?.contentOrNull
                            ?: mime
                        break
                    }
                }
                val b64 = found ?: throw IllegalStateException("Model (${endpoint.model}) rasm qaytarmadi")
                decodeBase64(b64)
            }
            saveImageBytes(bytes, mime)
        }
    }

    private fun generateViaImagesEndpoint(
        endpoint: Endpoint,
        cleanPrompt: String,
        requestedSize: String,
    ): Result<File> {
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
                    !b64.isNullOrBlank() -> decodeBase64(b64)
                    !imageUrl.isNullOrBlank() -> decodeOrDownloadImage(imageUrl)
                    else -> throw IllegalStateException("b64_json yoki url topilmadi")
                }
            }
            saveImageBytes(bytes)
        }
    }

    private fun generateViaChatModalities(
        endpoint: Endpoint,
        cleanPrompt: String,
    ): Result<File> {
        val payload = buildJsonObject {
            put("model", endpoint.model)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    put("content", cleanPrompt)
                }
            }
            putJsonArray("modalities") {
                add("image")
                add("text")
            }
            put("stream", false)
        }.toString()

        val req = Request.Builder()
            .url("${endpoint.baseUrl.trimEnd('/')}/chat/completions")
            .apply {
                if (endpoint.apiKey.isNotBlank()) header("Authorization", "Bearer ${endpoint.apiKey}")
                header("X-Title", "UzAssistent")
            }
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            val bytes: ByteArray = client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("OpenRouter rasm HTTP ${resp.code}: ${raw.take(240)}")
                }
                val root = json.parseToJsonElement(raw).jsonObject
                val message = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message")?.jsonObject
                    ?: throw IllegalStateException("Model javobida rasm topilmadi")
                val imageRef = extractOpenRouterImageUrl(message)
                    ?: throw IllegalStateException("Model (${endpoint.model}) rasm qaytarmadi")
                decodeOrDownloadImage(imageRef)
            }
            saveImageBytes(bytes)
        }
    }

    private fun extractOpenRouterImageUrl(message: JsonObject): String? {
        val imagesArr = runCatching { message["images"]?.jsonArray }.getOrNull()
        if (imagesArr != null && imagesArr.isNotEmpty()) {
            for (el in imagesArr) {
                val obj = runCatching { el.jsonObject }.getOrNull() ?: continue
                val nestedUrl = obj["image_url"]?.let { runCatching { it.jsonObject["url"]?.jsonPrimitive?.contentOrNull }.getOrNull() }
                val directUrl = obj["url"]?.jsonPrimitive?.contentOrNull
                val found = nestedUrl ?: directUrl
                if (!found.isNullOrBlank()) return found
            }
        }
        val contentEl = message["content"]
        if (contentEl is JsonArray) {
            for (part in contentEl) {
                val obj = runCatching { part.jsonObject }.getOrNull() ?: continue
                val url = obj["image_url"]?.let { runCatching { it.jsonObject["url"]?.jsonPrimitive?.contentOrNull }.getOrNull() }
                if (!url.isNullOrBlank()) return url
            }
        }
        val text = runCatching { contentEl?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
        val dataMatch = Regex("data:image/[a-zA-Z0-9+.-]+;base64,[A-Za-z0-9+/=\\r\\n]+").find(text)
        if (dataMatch != null) return dataMatch.value.replace("\n", "").replace("\r", "")
        return null
    }

    private fun decodeOrDownloadImage(urlOrDataUri: String): ByteArray {
        val trimmed = urlOrDataUri.trim()
        if (trimmed.startsWith("data:", ignoreCase = true) && trimmed.contains(";base64,", ignoreCase = true)) {
            val b64 = trimmed.substringAfter(";base64,").replace("\n", "").replace("\r", "")
            return decodeBase64(b64)
        }
        return downloadBytes(trimmed)
    }

    private fun decodeBase64(b64: String): ByteArray = try {
        Base64.decode(b64, Base64.DEFAULT)
    } catch (_: RuntimeException) {
        decodeBase64Fallback(b64)
    }

    private fun decodeBase64Fallback(input: String): ByteArray {
        val clean = input.filter { !it.isWhitespace() && it != '=' }
        val out = java.io.ByteArrayOutputStream((clean.length * 3) / 4)
        var buffer = 0
        var bits = 0
        for (ch in clean) {
            val v = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> ch - 'a' + 26
                in '0'..'9' -> ch - '0' + 52
                '+', '-' -> 62
                '/', '_' -> 63
                else -> continue
            }
            buffer = (buffer shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    private fun saveImageBytes(bytes: ByteArray, mime: String = "image/png"): File {
        if (bytes.isEmpty()) throw IllegalStateException("Bo'sh rasm fayli")
        val dir = outputDirProvider().apply { mkdirs() }
        val ext = when {
            mime.contains("jpeg", ignoreCase = true) || mime.contains("jpg", ignoreCase = true) -> "jpg"
            mime.contains("webp", ignoreCase = true) -> "webp"
            else -> "png"
        }
        val out = File(dir, "uzimg_${System.currentTimeMillis()}.$ext")
        out.writeBytes(bytes)
        return out
    }

    private fun downloadBytes(url: String): ByteArray {
        val req = Request.Builder().url(url).build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Rasm yuklanmadi HTTP ${resp.code}")
            resp.body?.bytes() ?: ByteArray(0)
        }
    }

    private suspend fun resolveEndpoint(): Endpoint? {
        val img = config.imageGen.value
        if (img.hasExplicitEndpoint) {
            val url = img.baseUrl.trimEnd('/')
            val isGemini = url.lowercase().contains("generativelanguage.googleapis.com")
            val explicitModel = img.model.trim().let { m ->
                if (isGemini && (m.isBlank() || m.startsWith("dall-e", ignoreCase = true))) {
                    defaultModelFor(url)
                } else {
                    m
                }
            }
            return Endpoint(
                baseUrl = url,
                apiKey = img.apiKey.trim(),
                model = explicitModel.ifBlank { defaultModelFor(url) },
                size = img.size.ifBlank { "1024x1024" },
                useOpenRouterChat = url.lowercase().contains("openrouter.ai"),
                useGemini = isGemini,
            )
        }

        val candidates = buildList {
            add(config.ai.value)
            config.modelProfiles.value.forEach { add(it.toAiConfig()) }
        }.filter { it.isUsable }

        if (candidates.isEmpty()) return null

        val cached = inspector?.capabilities?.value
        if (cached != null && !cached.imageGenModel.isNullOrBlank()) {
            val matchedCached = candidates.firstOrNull {
                it.baseUrl.trim().trimEnd('/').equals(cached.baseUrl, ignoreCase = true)
            }
            if (matchedCached != null) {
                val url = matchedCached.baseUrl.trim().trimEnd('/')
                return Endpoint(
                    baseUrl = url,
                    apiKey = matchedCached.apiKey.trim(),
                    model = cached.imageGenModel!!,
                    size = "1024x1024",
                    useOpenRouterChat = url.lowercase().contains("openrouter.ai"),
                    useGemini = url.lowercase().contains("generativelanguage.googleapis.com"),
                )
            }
        }

        val hostMatched = candidates.firstOrNull { isImageHost(it.baseUrl) }
        if (hostMatched != null) {
            val url = hostMatched.baseUrl.trim().trimEnd('/')
            val discoveredModel = if (inspector != null && url.lowercase().contains("openrouter.ai")) {
                inspector.inspect(hostMatched).imageGenModel
            } else {
                null
            }
            return Endpoint(
                baseUrl = url,
                apiKey = hostMatched.apiKey.trim(),
                model = discoveredModel ?: defaultModelFor(url),
                size = "1024x1024",
                useOpenRouterChat = url.lowercase().contains("openrouter.ai"),
                useGemini = url.lowercase().contains("generativelanguage.googleapis.com"),
            )
        }

        if (inspector != null) {
            for (candidate in candidates) {
                val url = candidate.baseUrl.trim().trimEnd('/')
                val inspected = inspector.inspect(candidate)
                val modelId = inspected.imageGenModel
                if (!modelId.isNullOrBlank()) {
                    return Endpoint(
                        baseUrl = url,
                        apiKey = candidate.apiKey.trim(),
                        model = modelId,
                        size = "1024x1024",
                        useOpenRouterChat = url.lowercase().contains("openrouter.ai"),
                        useGemini = url.lowercase().contains("generativelanguage.googleapis.com"),
                    )
                }
            }
        }

        return null
    }

    private fun isImageHost(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("openrouter.ai") ||
            lower.contains("api.openai.com") ||
            lower.contains("api.together.xyz") ||
            lower.contains("api.fireworks.ai") ||
            lower.contains("api.siliconflow.cn") ||
            lower.contains("api.x.ai") ||
            lower.contains("generativelanguage.googleapis.com")
    }

    private fun defaultModelFor(url: String): String {
        val lower = url.lowercase()
        return when {
            lower.contains("openrouter.ai") -> "google/gemini-2.5-flash-image"
            lower.contains("generativelanguage.googleapis.com") -> "gemini-2.5-flash-image"
            lower.contains("together") -> "black-forest-labs/FLUX.1-schnell"
            lower.contains("siliconflow") -> "black-forest-labs/FLUX.1-schnell"
            lower.contains("fireworks") -> "accounts/fireworks/models/flux-1-schnell-fp8"
            lower.contains("x.ai") -> "grok-2-image"
            else -> "dall-e-3"
        }
    }
}
