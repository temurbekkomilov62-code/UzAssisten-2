package uz.assistent.data.traces

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import uz.assistent.data.db.ExecutionTraceEntity
import uz.assistent.data.db.TraceDao
import uz.assistent.domain.core.JarvisEventType
import uz.assistent.domain.core.SharedEventBus
import uz.assistent.domain.security.SecurityGuardrails
import uz.assistent.domain.traces.ExecutionTrace
import uz.assistent.domain.traces.TraceSpan
import uz.assistent.domain.traces.TraceStore

@Singleton
class RoomTraceStore @Inject constructor(
    private val dao: TraceDao,
) : TraceStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val stringListSer = ListSerializer(String.serializer())
    private val spanListSer = ListSerializer(TraceSpan.serializer())

    override fun observeRecent(limit: Int): Flow<List<ExecutionTrace>> =
        dao.observeRecent(limit).map { rows -> rows.map(::toDomain) }

    override suspend fun save(trace: ExecutionTrace) {
        val safeTrace = trace.copy(
            promptSummary = SecurityGuardrails.redactSecrets(trace.promptSummary),
            errorSummary = SecurityGuardrails.redactSecrets(trace.errorSummary),
        )
        dao.upsert(toEntity(safeTrace))
        SharedEventBus.instance.publish(
            type = JarvisEventType.TRACE_RECORDED,
            source = "trace_store",
            payload = mapOf(
                "traceId" to safeTrace.id,
                "model" to safeTrace.selectedModel,
                "domain" to safeTrace.domain,
                "succeeded" to safeTrace.succeeded.toString(),
            ),
        )
    }

    override suspend fun listRecent(limit: Int): List<ExecutionTrace> =
        dao.listRecent(limit).map(::toDomain)

    override suspend fun clear() {
        dao.clear()
    }

    private fun toEntity(trace: ExecutionTrace): ExecutionTraceEntity = ExecutionTraceEntity(
        id = trace.id,
        promptSummary = trace.promptSummary,
        domain = trace.domain,
        complexityTier = trace.complexityTier,
        selectedModel = trace.selectedModel,
        usedToolsJson = json.encodeToString(stringListSer, trace.usedTools),
        spansJson = json.encodeToString(spanListSer, trace.spans),
        latencyMs = trace.latencyMs,
        promptTokens = trace.promptTokens,
        completionTokens = trace.completionTokens,
        succeeded = trace.succeeded,
        errorSummary = trace.errorSummary,
        createdAtMs = trace.createdAtMs,
    )

    private fun toDomain(entity: ExecutionTraceEntity): ExecutionTrace = ExecutionTrace(
        id = entity.id,
        promptSummary = entity.promptSummary,
        domain = entity.domain,
        complexityTier = entity.complexityTier,
        selectedModel = entity.selectedModel,
        usedTools = runCatching { json.decodeFromString(stringListSer, entity.usedToolsJson) }.getOrDefault(emptyList()),
        spans = runCatching { json.decodeFromString(spanListSer, entity.spansJson) }.getOrDefault(emptyList()),
        latencyMs = entity.latencyMs,
        promptTokens = entity.promptTokens,
        completionTokens = entity.completionTokens,
        succeeded = entity.succeeded,
        errorSummary = entity.errorSummary,
        createdAtMs = entity.createdAtMs,
    )
}
