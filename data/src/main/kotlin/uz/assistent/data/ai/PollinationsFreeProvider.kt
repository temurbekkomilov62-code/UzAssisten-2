package uz.assistent.data.ai

import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import uz.assistent.domain.ai.AiException
import uz.assistent.domain.ai.FreeAiProvider
import uz.assistent.domain.ai.NativeToolCallingProvider
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.tools.ApiConfigPolicy

/**
 * Kalitsiz "Bepul rejim": Pollinations Classic API orqali oddiy matnli javob.
 * Bir so'rovda faqat prompt yuboriladi, shuning uchun vositalar, qidiruv va
 * qo'shimcha savollar ishlatilmaydi. Limit: 45 soniyada 1 javob, kuniga 100 ta.
 */
class PollinationsFreeProvider(
    private val client: OkHttpClient,
    private val config: AiConfig = AiConfig.Free,
    private val onUsage: (promptTokens: Long, completionTokens: Long) -> Unit = { _, _ -> },
) : NativeToolCallingProvider, FreeAiProvider {

    override fun streamWithTools(
        messages: List<ChatMessage>,
        onToolStep: suspend (ToolStep) -> Unit,
    ): Flow<String> = stream(messages)

    override fun stream(messages: List<ChatMessage>): Flow<String> = flow {
        val text = withContext(Dispatchers.IO) { fetch(messages) }
        currentCoroutineContext().ensureActive()
        if (text.isNotBlank()) emit(text)
    }.flowOn(Dispatchers.IO)

    override suspend fun complete(messages: List<ChatMessage>): String =
        withContext(Dispatchers.IO) { fetch(messages) }

    private fun fetch(messages: List<ChatMessage>): String {
        val prompt = buildPrompt(messages)
        val base = config.baseUrl.trim().trimEnd('/').ifBlank { AiConfig.FREE_MODE_BASE_URL }
        val encoded = URLEncoder.encode(prompt, "UTF-8").replace("+", "%20")
        val request = Request.Builder()
            .url("$base/$encoded")
            .header("Accept", "text/plain")
            .get()
            .build()
        val call = client.newCall(request)
        try {
            call.execute().use { resp ->
                val body = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful) {
                    if (resp.code == 402 || resp.code == 429) {
                        throw AiException(429, ApiConfigPolicy.ERROR_FREE_LIMIT)
                    }
                    throw AiException(resp.code, ApiConfigPolicy.friendlyHttpError(resp.code, body.take(300)))
                }
                if (body.isBlank()) throw AiException(resp.code, ApiConfigPolicy.ERROR_PROVIDER_SERVER)
                val promptTokens = estimateTokens(prompt)
                val completionTokens = estimateTokens(body)
                if (promptTokens > 0L || completionTokens > 0L) {
                    onUsage(promptTokens, completionTokens)
                }
                return body
            }
        } catch (e: AiException) {
            throw e
        } catch (e: IOException) {
            throw AiException(0, ApiConfigPolicy.friendlyNetworkError(ApiConfigPolicy.classifyThrowable(e)))
        } finally {
            call.cancel()
        }
    }

    private fun buildPrompt(messages: List<ChatMessage>): String {
        val system = messages
            .filter { it.role == Role.SYSTEM }
            .map { it.content.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")
        val dialog = messages
            .filter { it.role != Role.SYSTEM }
            .takeLast(8)
            .map { m ->
                val who = when (m.role) {
                    Role.USER -> "Foydalanuvchi"
                    Role.ASSISTANT -> "Assistent"
                    else -> "Xizmat"
                }
                "$who: ${m.content.trim()}"
            }
            .filter { it.length > 6 }
            .joinToString("\n\n")
        val full = listOf(system, dialog, "Assistent:").filter { it.isNotBlank() }.joinToString("\n\n")
        return if (full.length > 2000) full.take(500) + "\n\n" + full.takeLast(1400) else full
    }

    private fun estimateTokens(text: String): Long = maxOf(1L, (text.length / 4L))
}
