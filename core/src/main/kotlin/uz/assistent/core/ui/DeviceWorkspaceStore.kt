package uz.assistent.core.ui

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Foydalanuvchi qurilma fayllari ekranidan qo'shgan fayl/rasm yozuvi. */
data class DeviceWorkspaceEntry(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val path: String = "",
    val mime: String = "",
    val sizeBytes: Long = 0L,
    val source: String = "upload",
    val addedAt: Long = System.currentTimeMillis(),
)

/** Qurilma fayllari ish maydoni yozuvlarini SharedPreferences'da saqlaydi. */
object DeviceWorkspaceStore {
    private const val PREFS = "device_workspace"
    private const val KEY = "entries"

    fun workspaceDir(context: Context): File = File(context.filesDir, "device_workspace").apply { mkdirs() }

    fun generatedFilesDir(context: Context): File = File(context.filesDir, "generated_files").apply { mkdirs() }

    fun generatedImagesDir(context: Context): File = File(context.filesDir, "generated_images").apply { mkdirs() }

    fun all(context: Context): List<DeviceWorkspaceEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "[]").orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                DeviceWorkspaceEntry(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    name = o.optString("name"),
                    path = o.optString("path"),
                    mime = o.optString("mime"),
                    sizeBytes = o.optLong("sizeBytes", 0L),
                    source = o.optString("source", "upload").ifBlank { "upload" },
                    addedAt = o.optLong("addedAt", 0L),
                )
            }
        }.getOrDefault(emptyList()).sortedByDescending { it.addedAt }
    }

    fun save(context: Context, entry: DeviceWorkspaceEntry) {
        write(context, all(context).filterNot { it.id == entry.id } + entry)
    }

    fun delete(context: Context, id: String) {
        write(context, all(context).filterNot { it.id == id })
    }

    private fun write(context: Context, list: List<DeviceWorkspaceEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("name", e.name)
                    put("path", e.path)
                    put("mime", e.mime)
                    put("sizeBytes", e.sizeBytes)
                    put("source", e.source)
                    put("addedAt", e.addedAt)
                },
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    /** Jildda xavfsiz va takrorlanmas fayl nomini beradi. */
    fun uniqueFile(dir: File, rawName: String): File {
        val safe = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "fayl" }
        var candidate = File(dir, safe)
        if (!candidate.exists()) return candidate
        val base = safe.substringBeforeLast('.', safe)
        val ext = safe.substringAfterLast('.', "").let { if (it == safe) "" else ".$it" }
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$index$ext")
            index++
        }
        return candidate
    }
}
