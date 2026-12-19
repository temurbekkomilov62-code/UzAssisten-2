package uz.assistent.data.memory

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import uz.assistent.data.db.ToolLogDao
import uz.assistent.data.db.ToolLogEntity
import uz.assistent.domain.ai.ToolLog
import uz.assistent.domain.ai.ToolLogRepository

@Singleton
class RoomToolLogRepository @Inject constructor(private val dao: ToolLogDao) : ToolLogRepository {
    override fun logs(): Flow<List<ToolLog>> =
        dao.observeLogs().map { list ->
            list.map { ToolLog(it.id, it.toolName, it.actionType, it.payload, it.summary, it.status, it.timestamp) }
        }

    override suspend fun log(toolName: String, actionType: String, payload: String, summary: String, status: String): Long =
        dao.insertLog(
            ToolLogEntity(
                toolName = toolName,
                actionType = actionType,
                payload = payload,
                summary = summary,
                status = status,
                timestamp = System.currentTimeMillis(),
            ),
        )

    override suspend fun clear() = dao.clearLogs()
}
