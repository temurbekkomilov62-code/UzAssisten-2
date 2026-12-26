package uz.assistent.feature.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.DeviceWorkspaceEntry
import uz.assistent.core.ui.DeviceWorkspaceStore
import uz.assistent.domain.ai.FileReadResult
import uz.assistent.domain.ai.FilesGateway

data class DeviceFileItem(
    val id: String,
    val name: String,
    val uri: String,
    val mime: String,
    val sizeBytes: Long,
    val source: String,
    val isWorkspace: Boolean,
    val filePath: String? = null,
    val addedAt: Long = 0L,
) {
    val isImage: Boolean
        get() = mime.startsWith("image/") ||
            Regex("(?i)\\.(jpg|jpeg|png|webp|gif|bmp)$").containsMatchIn(name)
}

data class DeviceFilesUiState(
    val query: String = "",
    val kind: String = "all",
    val loading: Boolean = false,
    val items: List<DeviceFileItem> = emptyList(),
    val message: String? = null,
)

@HiltViewModel
class DeviceFilesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val filesGateway: FilesGateway,
) : ViewModel() {

    private val _state = MutableStateFlow(DeviceFilesUiState())
    val state: StateFlow<DeviceFilesUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        refresh()
    }

    fun setKind(kind: String) {
        _state.update { it.copy(kind = kind) }
        refresh()
    }

    fun showMessage(message: String) {
        _state.update { it.copy(message = message) }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    fun refresh() {
        val snapshot = _state.value
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val q = snapshot.query.trim()
            val kind = snapshot.kind
            val workspace = DeviceWorkspaceStore.all(context)
                .filter { File(it.path).exists() }
                .map { e ->
                    DeviceFileItem(
                        id = e.id,
                        name = e.name,
                        uri = Uri.fromFile(File(e.path)).toString(),
                        mime = e.mime,
                        sizeBytes = e.sizeBytes,
                        source = if (e.source == "generated") "generated" else "workspace",
                        isWorkspace = true,
                        filePath = e.path,
                        addedAt = e.addedAt,
                    )
                }
            val workspaceNames = workspace.map { it.name.lowercase() }.toSet()
            val scanned = runCatching {
                filesGateway.searchByName(q.ifBlank { "." }, 50)
            }.getOrDefault(emptyList()).map { m ->
                DeviceFileItem(
                    id = m.uri,
                    name = m.name,
                    uri = m.uri,
                    mime = m.mimeType,
                    sizeBytes = m.sizeBytes,
                    source = "device",
                    isWorkspace = false,
                )
            }
            val items = (workspace + scanned)
                .filter { item ->
                    val matchesQuery = q.isBlank() || item.name.contains(q, ignoreCase = true)
                    val matchesKind = when (kind) {
                        "image" -> item.isImage
                        "document" -> !item.isImage
                        else -> true
                    }
                    matchesQuery && matchesKind
                }
                .filterNot { item -> !item.isWorkspace && item.name.lowercase() in workspaceNames && q.isBlank() }
                .distinctBy { it.uri }
            _state.update { it.copy(loading = false, items = items) }
        }
    }

    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                var count = 0
                uris.forEach { uri ->
                    runCatching {
                        val name = queryDisplayName(uri) ?: "fayl_${System.currentTimeMillis()}"
                        val mime = context.contentResolver.getType(uri).orEmpty()
                        val dir = DeviceWorkspaceStore.workspaceDir(context)
                        val out = DeviceWorkspaceStore.uniqueFile(dir, name)
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            out.outputStream().use { output -> input.copyTo(output) }
                        } ?: return@runCatching
                        DeviceWorkspaceStore.save(
                            context,
                            DeviceWorkspaceEntry(
                                name = out.name,
                                path = out.absolutePath,
                                mime = mime,
                                sizeBytes = out.length(),
                                source = "upload",
                            ),
                        )
                        count++
                    }
                }
                count
            }
            _state.update {
                it.copy(message = context.getString(CoreR.string.device_files_imported, added))
            }
            refresh()
        }
    }

    fun deleteItem(item: DeviceFileItem) {
        if (!item.isWorkspace) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                DeviceWorkspaceStore.delete(context, item.id)
                item.filePath?.let { path -> runCatching { File(path).delete() } }
            }
            _state.update { it.copy(message = context.getString(CoreR.string.device_files_deleted)) }
            refresh()
        }
    }

    suspend fun readText(item: DeviceFileItem): String {
        return withContext(Dispatchers.IO) {
            when (val res = filesGateway.readFile(item.uri, 40000)) {
                is FileReadResult.Success -> res.content
                is FileReadResult.PermissionRequired -> context.getString(CoreR.string.device_files_permission_needed)
                is FileReadResult.NotFound -> context.getString(CoreR.string.device_files_not_found)
                is FileReadResult.Error -> res.message
            }
        }
    }

    suspend fun readBitmap(uri: String, maxSize: Int = 1400): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = Uri.parse(uri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(parsed)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(parsed)?.use { input ->
                BitmapFactory.decodeStream(input, null, opts)
            }
        }.getOrNull()
    }

    fun saveText(item: DeviceFileItem, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val out = if (item.isWorkspace && item.filePath != null) {
                    File(item.filePath)
                } else {
                    DeviceWorkspaceStore.uniqueFile(DeviceWorkspaceStore.generatedFilesDir(context), item.name)
                }
                out.writeText(text, Charsets.UTF_8)
                if (item.isWorkspace && item.filePath != null) {
                    DeviceWorkspaceStore.save(
                        context,
                        DeviceWorkspaceEntry(
                            id = item.id,
                            name = item.name,
                            path = out.absolutePath,
                            mime = item.mime,
                            sizeBytes = out.length(),
                            source = if (item.source == "generated") "generated" else "upload",
                            addedAt = item.addedAt,
                        ),
                    )
                } else {
                    DeviceWorkspaceStore.save(
                        context,
                        DeviceWorkspaceEntry(
                            name = out.name,
                            path = out.absolutePath,
                            mime = item.mime.ifBlank { "text/plain" },
                            sizeBytes = out.length(),
                            source = "generated",
                        ),
                    )
                }
            }
            _state.update { it.copy(message = context.getString(CoreR.string.device_files_saved)) }
            refresh()
        }
    }

    /** Rasmni tahrirlaydi va yangi nusxani ish maydoniga saqlaydi. Yangi uri qaytadi. */
    suspend fun editImage(item: DeviceFileItem, operation: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val source = readBitmap(item.uri, 2400) ?: return@runCatching null
            val result: Bitmap = when (operation) {
                "rotate" -> {
                    val matrix = Matrix().apply { postRotate(90f) }
                    Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
                }
                "grayscale" -> applyMatrix(source, ColorMatrix().apply { setSaturation(0f) })
                "sepia" -> applyMatrix(
                    source,
                    ColorMatrix(
                        floatArrayOf(
                            0.393f, 0.769f, 0.189f, 0f, 0f,
                            0.349f, 0.686f, 0.168f, 0f, 0f,
                            0.272f, 0.534f, 0.131f, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f,
                        ),
                    ),
                )
                "crop_square" -> {
                    val size = minOf(source.width, source.height)
                    Bitmap.createBitmap(
                        source,
                        (source.width - size) / 2,
                        (source.height - size) / 2,
                        size,
                        size,
                    )
                }
                else -> source
            }
            val dir = DeviceWorkspaceStore.generatedImagesDir(context)
            val baseName = item.name.substringBeforeLast('.', item.name).ifBlank { "rasm" }
            val out = DeviceWorkspaceStore.uniqueFile(dir, "edited_${baseName}.png")
            out.outputStream().use { stream -> result.compress(Bitmap.CompressFormat.PNG, 100, stream) }
            DeviceWorkspaceStore.save(
                context,
                DeviceWorkspaceEntry(
                    name = out.name,
                    path = out.absolutePath,
                    mime = "image/png",
                    sizeBytes = out.length(),
                    source = "generated",
                ),
            )
            Uri.fromFile(out).toString()
        }.getOrNull()
    }

    private fun applyMatrix(source: Bitmap, matrix: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else {
                        null
                    }
                }
        }.getOrNull()?.ifBlank { null }
    }
}
