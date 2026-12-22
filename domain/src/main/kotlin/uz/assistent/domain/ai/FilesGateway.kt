package uz.assistent.domain.ai

data class FileMatch(
    val name: String,
    val uri: String,
    val sizeBytes: Long = 0L,
    val mimeType: String = "",
)

sealed interface FileReadResult {
    data class Success(val content: String, val name: String) : FileReadResult
    data class PermissionRequired(val message: String) : FileReadResult
    data class NotFound(val message: String) : FileReadResult
    data class Error(val message: String) : FileReadResult
}

/** Telefondagi fayllarni qidirish va matnli faylni o'qish interfeysi. */
interface FilesGateway {
    fun hasReadPermission(): Boolean
    suspend fun searchByName(query: String, maxResults: Int = 20): List<FileMatch>
    suspend fun readFile(uri: String, maxChars: Int = 4000): FileReadResult
}