package uz.assistent.domain.pipeline

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import uz.assistent.domain.ai.ToolCall

@Serializable
data class Reformulation(
    val queries: List<String> = emptyList(),
    @SerialName("needs_search") val needsSearch: Boolean = true,
    val language: String = "",
)

@Serializable
private data class RelatedReply(val related: List<String> = emptyList())

sealed interface AgentPlanDecision {
    data object Final : AgentPlanDecision
    data class UseTool(val call: ToolCall) : AgentPlanDecision
}

/** LLM'dan kelgan JSON buzuq bo'lsa ham xavfsiz fallback beradi. */
object JsonReplies {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun extract(raw: String): String? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        return if (start in 0 until end) raw.substring(start, end + 1) else null
    }

    fun reformulation(raw: String, fallbackQuestion: String, maxQueries: Int = 3): Reformulation {
        val fallback = Reformulation(listOf(fallbackQuestion), needsSearch = true)
        val body = extract(raw) ?: return fallback
        val parsed = try {
            json.decodeFromString(Reformulation.serializer(), body)
        } catch (e: Exception) {
            return fallback
        }
        val queries = parsed.queries.map { it.trim() }.filter { it.isNotEmpty() }.take(maxQueries)
        return when {
            !parsed.needsSearch -> parsed.copy(queries = emptyList())
            queries.isEmpty() -> fallback
            else -> parsed.copy(queries = queries)
        }
    }

    fun related(raw: String): List<String> {
        val body = extract(raw) ?: return emptyList()
        return try {
            json.decodeFromString(RelatedReply.serializer(), body).related
                .map { it.trim() }.filter { it.isNotEmpty() }.take(3)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun agentDecision(raw: String): AgentPlanDecision {
        val body = extract(raw) ?: return AgentPlanDecision.Final
        return try {
            val obj = json.parseToJsonElement(body).jsonObject
            val action = obj["action"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            val toolName = obj["tool"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (action == "tool" && toolName.isNotEmpty()) {
                val argsObj: JsonObject? = obj["args"] as? JsonObject
                val args = argsObj?.entries?.associate { (k, v) ->
                    k to ((v as? JsonPrimitive)?.contentOrNull ?: v.toString())
                }.orEmpty()
                AgentPlanDecision.UseTool(ToolCall(name = toolName, arguments = args))
            } else {
                AgentPlanDecision.Final
            }
        } catch (e: Exception) {
            AgentPlanDecision.Final
        }
    }
}
