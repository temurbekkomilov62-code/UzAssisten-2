package uz.assistent.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uz.assistent.domain.ai.AiException
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.AttachmentKind
import uz.assistent.domain.model.ChatMessage

/** OpenAI-mos /chat/completions (OpenAI, Gemini, Groq, Perplexity, Ollama, LM Studio...). */
class OpenAiCompatProvider(
    private val config: AiConfig,
    private val client: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val onUsage: (promptTokens: Long, completionTokens: Long) -> Unit = { _, _ -> },
) : AiProvider {

    override fun stream(messages: List<ChatMessage>): Flow<String> = flow {
        var reportedUsage: TokenCount? = null
        var outputChars = 0
        var streamStarted = false
        var attempt = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val call = client.newCall(request(messages, stream = true))
            var shouldRetry429 = false
            var retryWaitMs = 0L
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val raw = resp.body?.string().orEmpty()
                        if (resp.code == 429 && attempt < 2) {
                            shouldRetry429 = true
                            retryWaitMs = retryDelayMs(resp.header("Retry-After"), attempt)
                        } else {
                            throw AiException(resp.code, extractErrorMessage(raw))
                        }
                    } else {
                        val source = resp.body?.source() ?: throw AiException(resp.code, "empty body")
                        streamStarted = true
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val line = source.readUtf8Line() ?: break
                            OpenAiSse.parseUsageFromLine(line, json)?.let { reportedUsage = it }
                            when (val event = OpenAiSse.parseLine(line, json)) {
                                SseEvent.Done -> break
                                is SseEvent.Delta -> {
                                    outputChars += event.text.length
                                    emit(event.text)
                                }
                                SseEvent.Ignore -> Unit
                            }
                        }
                    }
                }
            } finally {
                call.cancel()
            }
            if (shouldRetry429) {
                attempt++
                kotlinx.coroutines.delay(retryWaitMs)
                continue
            }
            break
        }
        if (streamStarted && (reportedUsage != null || outputChars > 0)) {
            val usage = reportedUsage
            val promptTok = usage?.promptTokens ?: estimatePromptTokens(messages)
            val compTok = usage?.completionTokens ?: estimateTextTokens(outputChars)
            if (promptTok > 0L || compTok > 0L) {
                onUsage(promptTok, compTok)
            }
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun complete(messages: List<ChatMessage>): String = withContext(Dispatchers.IO) {
        var attempt = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val call = client.newCall(request(messages, stream = false))
            var waitMs = -1L
            val result = call.execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (resp.code == 429 && attempt < 2) {
                        waitMs = retryDelayMs(resp.header("Retry-After"), attempt)
                        null
                    } else {
                        throw AiException(resp.code, extractErrorMessage(body))
                    }
                } else {
                    val answer = OpenAiSse.parseCompletion(body, json)
                    val usage = OpenAiSse.parseUsage(body, json)
                    val promptTok = usage?.promptTokens ?: estimatePromptTokens(messages)
                    val compTok = usage?.completionTokens ?: estimateTextTokens(answer.length)
                    if (promptTok > 0L || compTok > 0L) {
                        onUsage(promptTok, compTok)
                    }
                    answer
                }
            }
            if (result != null) return@withContext result
            attempt++
            kotlinx.coroutines.delay(waitMs)
        }
        @Suppress("UNREACHABLE_CODE")
        ""
    }

    private fun retryDelayMs(retryAfterHeader: String?, attempt: Int): Long {
        val headerSec = retryAfterHeader?.trim()?.toLongOrNull()
        if (headerSec != null && headerSec > 0L) {
            return (headerSec * 1000L).coerceIn(500L, 3500L)
        }
        return if (attempt == 0) 1100L else 2200L
    }

    private fun request(messages: List<ChatMessage>, stream: Boolean): Request {
        val body = buildJsonObject {
            put("model", config.model)
            put("stream", stream)
            if (stream && supportsStreamUsage(config.baseUrl)) {
                putJsonObject("stream_options") {
                    put("include_usage", true)
                }
            }
            putJsonArray("messages") {
                messages.forEach { m ->
                    val images = m.attachments.filter { it.kind == AttachmentKind.IMAGE && it.base64Data.isNotEmpty() }
                    addJsonObject {
                        put("role", m.role.name.lowercase())
                        if (images.isEmpty()) {
                            put("content", m.content)
                        } else {
                            putJsonArray("content") {
                                addJsonObject {
                                    put("type", "text")
                                    put("text", m.content)
                                }
                                images.forEach { img ->
                                    addJsonObject {
                                        put("type", "image_url")
                                        put(
                                            "image_url",
                                            buildJsonObject {
                                                put("url", "data:${img.mimeType};base64,${img.base64Data}")
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }.toString()
        return Request.Builder()
            .url(config.baseUrl.trimEnd('/') + "/chat/completions")
            .apply { if (config.apiKey.isNotBlank()) header("Authorization", "Bearer ${config.apiKey}") }
            .header("Accept", if (stream) "text/event-stream" else "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
    }

    private fun supportsStreamUsage(baseUrl: String): Boolean {
        val lower = baseUrl.lowercase()
        return lower.contains("api.openai.com") ||
            lower.contains("openrouter.ai") ||
            lower.contains("api.groq.com") ||
            lower.contains("generativelanguage.googleapis.com") ||
            lower.contains("api.together.xyz") ||
            lower.contains("api.x.ai")
    }

    private fun estimatePromptTokens(messages: List<ChatMessage>): Long {
        val chars = messages.sumOf { it.content.length + 12 }
        return ((chars + 3) / 4).toLong().coerceAtLeast(1L)
    }

    private fun estimateTextTokens(chars: Int): Long =
        if (chars <= 0) 0L else ((chars + 3) / 4).toLong().coerceAtLeast(1L)

    private fun extractErrorMessage(body: String): String {
        if (body.isBlank()) return ""
        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                ?: root["message"]?.jsonPrimitive?.contentOrNull
                ?: root["detail"]?.jsonPrimitive?.contentOrNull
                ?: body.take(400)
        }.getOrDefault(body.take(400))
    }
}
