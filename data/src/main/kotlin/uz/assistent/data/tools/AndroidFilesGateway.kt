package uz.assistent.data.tools

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.assistent.domain.ai.FileMatch
import uz.assistent.domain.ai.FileReadResult
import uz.assistent.domain.ai.FilesGateway

@Singleton
class AndroidFilesGateway @Inject constructor(
    @ApplicationContext private val context: Context,
) : FilesGateway {

    override fun hasReadPermission(): Boolean {
        return if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            // Android 13+: MediaStore reads are governed by per-media permissions;
            // generic file listing is attempted best-effort.
            true
        }
    }

    override suspend fun searchByName(query: String, maxResults: Int): List<FileMatch> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.isEmpty()) return@withContext emptyList()
            val limit = maxResults.coerceIn(1, 50)
            val results = mutableListOf<FileMatch>()
            val seen = mutableSetOf<String>()
            // Ilova ish maydonidagi fayllar (Qurilma fayllari ekranidan qo'shilgan yoki AI yaratgan)
            listOf(
                File(context.filesDir, "device_workspace"),
                File(context.filesDir, "generated_files"),
            ).forEach { dir ->
                dir.listFiles()
                    ?.filter { it.isFile && it.name.contains(clean, ignoreCase = true) }
                    ?.sortedByDescending { it.lastModified() }
                    ?.forEach { file ->
                        if (results.size < limit) {
                            val fileUri = Uri.fromFile(file).toString()
                            if (seen.add(fileUri)) {
                                results.add(
                                    FileMatch(
                                        name = file.name,
                                        uri = fileUri,
                                        sizeBytes = file.length(),
                                        mimeType = guessMime(file.name),
                                    ),
                                )
                            }
                        }
                    }
            }
            try {
                val collection = MediaStore.Files.getContentUri("external")
                val projection = arrayOf(
                    MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.DISPLAY_NAME,
                    MediaStore.Files.FileColumns.SIZE,
                    MediaStore.Files.FileColumns.MIME_TYPE,
                    MediaStore.Files.FileColumns.DATA,
                )
                val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
                val selectionArgs = arrayOf("%$clean%")
                context.contentResolver.query(
                    collection,
                    projection,
                    selection,
                    selectionArgs,
                    "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC",
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                    val nameIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                    val mimeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                    while (cursor.moveToNext() && results.size < limit) {
                        val id = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                        if (id < 0) continue
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                        if (name.isBlank()) continue
                        val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                        val contentUri = Uri.withAppendedPath(collection, id.toString())
                        val key = "$name|$id"
                        if (seen.add(key)) {
                            results.add(
                                FileMatch(
                                    name = name,
                                    uri = contentUri.toString(),
                                    sizeBytes = size,
                                    mimeType = mime,
                                ),
                            )
                        }
                    }
                }
            } catch (_: SecurityException) {
                // Permission missing; caller should request.
            } catch (_: Exception) {
                // Ignore and return what we have.
            }
            results
        }

    override suspend fun readFile(uri: String, maxChars: Int): FileReadResult =
        withContext(Dispatchers.IO) {
            val clean = uri.trim()
            if (clean.isEmpty()) return@withContext FileReadResult.Error("Fayl manzili bo'sh.")
            val parsed = runCatching { Uri.parse(clean) }.getOrNull()
                ?: return@withContext FileReadResult.Error("Noto'g'ri manzil.")
            val name = parsed.lastPathSegment?.substringAfterLast('/')?.ifBlank { "fayl" } ?: "fayl"
            try {
                context.contentResolver.openInputStream(parsed)?.use { input ->
                    val bytes = input.readBytes()
                    // Try UTF-8; fall back to ISO-8859-1 if invalid.
                    val text = runCatching { bytes.toString(Charsets.UTF_8) }
                        .getOrElse { bytes.toString(Charsets.ISO_8859_1) }
                    val trimmed = text.take(maxChars.coerceIn(100, 20000))
                    return@withContext FileReadResult.Success(content = trimmed, name = name)
                } ?: return@withContext FileReadResult.Error("Fayl o'qib bo'lmadi.")
            } catch (e: SecurityException) {
                FileReadResult.PermissionRequired("Faylni o'qish uchun xotira ruxsati kerak.")
            } catch (e: Exception) {
                FileReadResult.Error("Fayl o'qishda xato: ${e.message}")
            }
        }
}

private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "webp" -> "image/webp"
    "gif" -> "image/gif"
    "pdf" -> "application/pdf"
    "json" -> "application/json"
    "csv" -> "text/csv"
    "md", "txt" -> "text/plain"
    "html", "htm" -> "text/html"
    else -> ""
}