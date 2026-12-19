package uz.assistent.domain.ai

import kotlinx.coroutines.flow.Flow

data class ToolLog(
    val id: Long = 0,
    val toolName: String,
    val actionType: String,
    val payload: String,
    val summary: String,
    val status: String,
    val timestamp: Long,
)

interface ToolLogRepository {
    fun logs(): Flow<List<ToolLog>>
    suspend fun log(toolName: String, actionType: String, payload: String, summary: String, status: String): Long
    suspend fun clear()
}
