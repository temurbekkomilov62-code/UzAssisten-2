package uz.assistent.data.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface SseEvent {
    data object Done : SseEvent
    data class Delta(val text: String) : SseEvent
    data object Ignore : SseEvent
}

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
