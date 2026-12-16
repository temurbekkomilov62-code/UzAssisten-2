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
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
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
) : AiProvider {

    override fun stream(messages: List<ChatMessage>): Flow<String> = flow {
        val call = client.newCall(request(messages, stream = true))
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) throw AiException(resp.code, resp.body?.string().orEmpty().take(500))
                val source = resp.body?.source() ?: throw AiException(resp.code, "empty body")
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    when (val event = OpenAiSse.parseLine(line, json)) {
                        SseEvent.Done -> break
                        is SseEvent.Delta -> emit(event.text)
                        SseEvent.Ignore -> Unit
                    }
                }
            }
        } finally {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun complete(messages: List<ChatMessage>): String = withContext(Dispatchers.IO) {
        client.newCall(request(messages, stream = false)).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw AiException(resp.code, body.take(500))
            OpenAiSse.parseCompletion(body, json)
        }
    }

    private fun request(messages: List<ChatMessage>, stream: Boolean): Request {
        val body = buildJsonObject {
            put("model", config.model)
            put("stream", stream)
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
}
