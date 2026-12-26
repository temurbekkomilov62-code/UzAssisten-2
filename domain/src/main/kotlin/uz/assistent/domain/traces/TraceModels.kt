package uz.assistent.domain.traces

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/**
 * OpenJarvis (`traces/collector.py`) uslubidagi ijro izi (Trace) modellari.
 * Har bir so'rov bo'yicha marshrut, ishlatilgan model, toollar, kechikish va natijani saqlaydi.
 */
@Serializable
data class TraceSpan(
    val name: String,
    val status: String = "OK",
    val durationMs: Long = 0L,
    val detail: String = "",
)

@Serializable
data class ExecutionTrace(
    val id: String,
    val promptSummary: String,
    val domain: String,
    val complexityTier: String,
    val selectedModel: String,
    val usedTools: List<String> = emptyList(),
    val spans: List<TraceSpan> = emptyList(),
    val latencyMs: Long = 0L,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val succeeded: Boolean = true,
    val errorSummary: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)

interface TraceStore {
    fun observeRecent(limit: Int = 50): Flow<List<ExecutionTrace>>
    suspend fun save(trace: ExecutionTrace)
    suspend fun listRecent(limit: Int = 50): List<ExecutionTrace>
    suspend fun clear()
}

class TraceCollector(
    private val id: String,
    private val promptSummary: String,
    private val domain: String,
    private val complexityTier: String,
    private val selectedModel: String,
    private val startedAtMs: Long = System.currentTimeMillis(),
) {
    private val usedTools = mutableListOf<String>()
    private val spans = mutableListOf<TraceSpan>()

    fun recordTool(toolName: String, durationMs: Long = 0L, status: String = "OK", detail: String = "") {
        usedTools += toolName
        spans += TraceSpan(name = "tool:$toolName", status = status, durationMs = durationMs, detail = detail.take(180))
    }

    fun recordSpan(name: String, durationMs: Long = 0L, status: String = "OK", detail: String = "") {
        spans += TraceSpan(name = name, status = status, durationMs = durationMs, detail = detail.take(180))
    }

    fun finish(
        succeeded: Boolean = true,
        errorSummary: String = "",
        promptTokens: Int = 0,
        completionTokens: Int = 0,
        finishedAtMs: Long = System.currentTimeMillis(),
    ): ExecutionTrace = ExecutionTrace(
        id = id,
        promptSummary = promptSummary.take(160),
        domain = domain,
        complexityTier = complexityTier,
        selectedModel = selectedModel,
        usedTools = usedTools.toList(),
        spans = spans.toList(),
        latencyMs = (finishedAtMs - startedAtMs).coerceAtLeast(0L),
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        succeeded = succeeded,
        errorSummary = errorSummary.take(240),
        createdAtMs = startedAtMs,
    )
}
