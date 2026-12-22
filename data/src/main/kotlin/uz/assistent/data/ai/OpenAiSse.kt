package uz.assistent.data.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

sealed interface SseEvent {
    data object Done : SseEvent
    data class Delta(val text: String) : SseEvent
    data object Ignore : SseEvent
}

data class TokenCount(
    val promptTokens: Long,
    val completionTokens: Long,
    val totalTokens: Long,
)

/** OpenAI-mos SSE qatorini (`data: {...}`) o'qiydi. Buzuq qator e'tiborsiz qoldiriladi. */
object OpenAiSse {
    fun parseLine(line: String, json: Json): SseEvent {
        if (!line.startsWith("data:")) return SseEvent.Ignore
        val payload = line.removePrefix("data:").trim()
        if (payload == "[DONE]") return SseEvent.Done
        if (payload.isEmpty()) return SseEvent.Ignore
        return try {
            val text = json.parseToJsonElement(payload).jsonObject["choices"]
                ?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("delta")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
            if (text.isNullOrEmpty()) SseEvent.Ignore else SseEvent.Delta(text)
        } catch (e: Exception) {
            SseEvent.Ignore
        }
    }

    fun parseUsageFromLine(line: String, json: Json): TokenCount? {
        if (!line.startsWith("data:")) return null
        val payload = line.removePrefix("data:").trim()
        if (payload.isEmpty() || payload == "[DONE]") return null
        return parseUsage(payload, json)
    }

    fun parseUsage(body: String, json: Json): TokenCount? = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val usage = obj["usage"] as? JsonObject ?: return null
        val prompt = usage["prompt_tokens"]?.jsonPrimitive?.longOrNull
            ?: usage["input_tokens"]?.jsonPrimitive?.longOrNull
            ?: 0L
        val completion = usage["completion_tokens"]?.jsonPrimitive?.longOrNull
            ?: usage["output_tokens"]?.jsonPrimitive?.longOrNull
            ?: 0L
        val total = usage["total_tokens"]?.jsonPrimitive?.longOrNull ?: (prompt + completion)
        if (prompt == 0L && completion == 0L && total == 0L) null else TokenCount(prompt, completion, total)
    } catch (e: Exception) {
        null
    }

    /** Streamsiz javob: choices[0].message.content */
    fun parseCompletion(body: String, json: Json): String = try {
        json.parseToJsonElement(body).jsonObject["choices"]
            ?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("message")?.jsonObject
            ?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
    } catch (e: Exception) {
        ""
    }
}
