package uz.assistent.data.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.FileMatch
import uz.assistent.domain.ai.FileReadResult
import uz.assistent.domain.ai.FilesGateway
import uz.assistent.domain.ai.ToolResult

private suspend fun resolveLocalFile(filesGateway: FilesGateway, query: String): FileMatch? {
    val clean = query.trim()
    if (clean.isBlank()) return null
    if (clean.startsWith("content://") || clean.startsWith("file://")) {
        val name = clean.substringAfterLast('/').ifBlank { "fayl" }
        return FileMatch(name = name, uri = clean)
    }
    return filesGateway.searchByName(clean, 5).firstOrNull()
}

class SmartFilePickerTool(
    private val filesGateway: FilesGateway,
) : AgentTool {
    override val name = "smart_file_picker"
    override val description = "Telefondagi fayl va rasmlar orasidan so'rovga mos fayllarni topib saralash (token tejash uchun)"
    override val parametersHint = "{\"query\": \"hisobot yoki rasm nomi\", \"max\": \"5\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val query = (args["query"] ?: args["topic"] ?: args["filename"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (query.isBlank()) return@withContext ToolResult("query kiritilishi kerak.", "", "Xato")
        val max = (args["max"]?.toIntOrNull() ?: args["maxFiles"]?.toIntOrNull() ?: 5).coerceIn(1, 10)
        val matches = runCatching { filesGateway.searchByName(query, max) }.getOrDefault(emptyList())
        if (matches.isEmpty()) {
            return@withContext ToolResult(
                "\"$query\" bo'yicha fayl topilmadi. Xotira ruxsatini tekshiring yoki boshqa nom bilan qidiring.",
                query,
                "0 ta fayl",
            )
        }
        val lines = matches.joinToString("\n") { f ->
            "- ${f.name} (${(f.sizeBytes / 1024).coerceAtLeast(1)} KB${if (f.mimeType.isNotBlank()) ", ${f.mimeType}" else ""}) [uri: ${f.uri}]"
        }
        ToolResult("${matches.size} ta mos fayl topildi:\n$lines", query, "${matches.size} ta fayl")
    }
}

class ListDeviceFilesTool(
    private val filesGateway: FilesGateway,
) : AgentTool {
    override val name = "list_device_files"
    override val description = "Telefondagi fayl va rasmlar ro'yxatini ko'rish yoki nom bo'yicha qidirish"
    override val parametersHint = "{\"query\": \"ixtiyoriy qidiruv\", \"kind\": \"all|image|document\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val query = (args["query"] ?: args["name"] ?: "").trim()
        val kind = (args["kind"] ?: "all").trim().lowercase()
        val searchTerm = query.ifBlank { "." }
        val found = runCatching { filesGateway.searchByName(searchTerm, 30) }.getOrDefault(emptyList())
        val filtered = found.filter { f ->
            when (kind) {
                "image" -> f.mimeType.startsWith("image/") || Regex("(?i)\\.(jpg|jpeg|png|webp|gif)$").containsMatchIn(f.name)
                "document" -> !f.mimeType.startsWith("image/") && !f.mimeType.startsWith("video/")
                else -> true
            }
        }
        if (filtered.isEmpty()) {
            return@withContext ToolResult(
                "Telefonda mos fayl topilmadi. Xotira ruxsatini tekshiring yoki boshqa nom bilan qidiring.",
                query.ifBlank { kind },
                "Bo'sh",
            )
        }
        val lines = filtered.take(30).joinToString("\n") { f ->
            "- ${f.name} [${(f.sizeBytes / 1024).coerceAtLeast(1)} KB, ${f.mimeType.ifBlank { "?" }}]"
        }
        ToolResult("Fayl va rasmlar (${filtered.size} ta):\n$lines", query.ifBlank { kind }, "${filtered.size} ta")
    }
}

class ReadDeviceFileTool(
    private val context: Context,
    private val filesGateway: FilesGateway,
) : AgentTool {
    override val name = "read_device_file"
    override val description = "Telefondagi matn/kod/JSON/CSV/MD faylini o'qish va mazmunini ko'rish"
    override val parametersHint = "{\"filename\": \"notes.txt\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val query = (args["filename"] ?: args["name"] ?: args["path"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (query.isBlank()) return@withContext ToolResult("Fayl nomi kiritilmagan.", "", "Xato")
        val match = resolveLocalFile(filesGateway, query)
            ?: return@withContext ToolResult("\"$query\" fayli topilmadi. Xotira ruxsatini tekshiring.", query, "Topilmadi")
        when (val read = filesGateway.readFile(match.uri, 8000)) {
            is FileReadResult.Success -> ToolResult(
                "Fayl: ${match.name} (${(match.sizeBytes / 1024).coerceAtLeast(1)} KB)\n\n${read.content.ifBlank { "(bo'sh)" }}",
                match.name,
                "${read.content.length} belgi",
            )
            is FileReadResult.PermissionRequired -> ToolResult(read.message, match.name, "Ruxsat yo'q")
            is FileReadResult.NotFound -> ToolResult(read.message, match.name, "Topilmadi")
            is FileReadResult.Error -> ToolResult(read.message, match.name, "Xato")
        }
    }
}

class OpenDeviceFileTool(
    private val context: Context,
    private val filesGateway: FilesGateway,
) : AgentTool {
    override val name = "open_device_file"
    override val description = "Telefondagi fayl yoki rasmni chatda ochish (ko'rish yoki ulashish kartasi chiqadi)"
    override val parametersHint = "{\"filename\": \"hisobot.pdf\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val query = (args["filename"] ?: args["name"] ?: args["path"] ?: "").trim()
        if (query.isBlank()) return@withContext ToolResult("Fayl nomi kerak.", "", "Xato")
        val match = resolveLocalFile(filesGateway, query)
            ?: return@withContext ToolResult("\"$query\" topilmadi.", query, "Topilmadi")
        runCatching {
            val bytes = context.contentResolver.openInputStream(Uri.parse(match.uri))?.use { it.readBytes() }
                ?: return@withContext ToolResult("Faylni ochib bo'lmadi.", match.name, "Xato")
            val isImage = match.mimeType.startsWith("image/") ||
                Regex("(?i)\\.(jpg|jpeg|png|webp|gif)$").containsMatchIn(match.name)
            val dirName = if (isImage) "generated_images" else "generated_files"
            val dir = File(context.filesDir, dirName).apply { mkdirs() }
            val safeName = match.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "fayl" }
            val outFile = File(dir, "${System.currentTimeMillis()}_$safeName")
            outFile.writeBytes(bytes)
            val kb = (bytes.size / 1024).coerceAtLeast(1)
            if (isImage) {
                ToolResult(
                    "Rasm ochildi: ${match.name} ($kb KB).",
                    match.name,
                    "$kb KB",
                    actionType = "GENERATED_IMAGE",
                    actionPayload = "${outFile.absolutePath}|${match.name}",
                )
            } else {
                val mime = match.mimeType.ifBlank {
                    when (safeName.substringAfterLast('.', "").lowercase()) {
                        "pdf" -> "application/pdf"
                        "json" -> "application/json"
                        "csv" -> "text/csv"
                        "md", "txt" -> "text/plain"
                        "html", "htm" -> "text/html"
                        else -> "*/*"
                    }
                }
                ToolResult(
                    "Fayl ochildi: ${match.name} ($kb KB).",
                    match.name,
                    "$kb KB",
                    actionType = "OPEN_FILE",
                    actionPayload = "${outFile.absolutePath}|$mime",
                )
            }
        }.getOrElse { e -> ToolResult("Faylni ochish xatosi: ${e.message}", match.name, "Xato") }
    }
}

class InspectImageTool(
    private val context: Context,
    private val filesGateway: FilesGateway,
) : AgentTool {
    override val name = "inspect_image"
    override val description = "Telefondagi rasmni ochish, o'lchamlarini olish va ko'rish uchun chatga chiqarish"
    override val parametersHint = "{\"filename\": \"photo.jpg\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val query = (args["filename"] ?: args["name"] ?: args["path"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (query.isBlank()) return@withContext ToolResult("Rasm nomi kiritilmagan.", "", "Xato")
        val match = resolveLocalFile(filesGateway, query)
            ?: return@withContext ToolResult("\"$query\" rasm topilmadi. Ruxsatni tekshiring yoki rasm nomini aniq yozing.", query, "Topilmadi")
        runCatching {
            val bytes = context.contentResolver.openInputStream(Uri.parse(match.uri))?.use { it.readBytes() }
                ?: return@withContext ToolResult("Rasmni o'qib bo'lmadi.", match.name, "Xato")
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            val width = opts.outWidth
            val height = opts.outHeight
            val ext = when {
                match.mimeType.contains("png") -> "png"
                match.mimeType.contains("webp") -> "webp"
                else -> "jpg"
            }
            val dir = File(context.filesDir, "generated_images").apply { mkdirs() }
            val file = File(dir, "image_${System.currentTimeMillis()}.$ext")
            file.writeBytes(bytes)
            val kb = (bytes.size / 1024).coerceAtLeast(1)
            ToolResult(
                output = "Rasm ochildi: ${match.name} (${if (width > 0) "${width}x$height" else "?"}, $kb KB). Foydalanuvchi rasmni chatda ko'rib, galereyaga saqlashi mumkin.",
                displayInput = match.name,
                displayOutput = "${if (width > 0) "${width}x$height" else "?"} • $kb KB",
                actionType = "GENERATED_IMAGE",
                actionPayload = "${file.absolutePath}|${match.name}",
            )
        }.getOrElse { e -> ToolResult("Rasmni ko'rish xatosi: ${e.message}", match.name, "Xato") }
    }
}

class EditDeviceFileTool(
    private val context: Context,
    private val filesGateway: FilesGateway,
) : AgentTool {
    override val name = "edit_device_file"
    override val description = "Telefondagi matn/kod/MD/JSON/CSV faylni o'zgartirish va yangi nusxasini saqlash (overwrite, append, prepend, replace)"
    override val parametersHint = "{\"filename\": \"notes.txt\", \"mode\": \"replace|append|prepend|overwrite\", \"find\": \"eski\", \"replaceWith\": \"yangi\", \"content\": \"matn\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val query = (args["filename"] ?: args["name"] ?: args["path"] ?: "").trim()
        if (query.isBlank()) return@withContext ToolResult("filename kerak.", "", "Xato")
        val modeRaw = (args["mode"] ?: if (args["find"] != null) "replace" else "overwrite").lowercase()
        val mode = when (modeRaw) {
            "append", "prepend", "replace", "overwrite" -> modeRaw
            else -> "overwrite"
        }
        val content = args["content"] ?: args["text"] ?: args["body"] ?: ""
        val find = args["find"] ?: ""
        val replaceWith = args["replaceWith"] ?: args["replace_with"] ?: ""
        if (mode != "overwrite" && (args["filename"].isNullOrBlank())) {
            return@withContext ToolResult("filename kerak.", query, "Xato")
        }
        try {
            val match = resolveLocalFile(filesGateway, query)
            var oldText = ""
            val targetName = match?.name ?: query.substringAfterLast('/').ifBlank { "fayl.txt" }
            if (mode != "overwrite" || match != null) {
                if (match == null) return@withContext ToolResult("\"$query\" fayli topilmadi.", query, "Topilmadi")
                when (val read = filesGateway.readFile(match.uri, 40000)) {
                    is FileReadResult.Success -> oldText = read.content
                    is FileReadResult.PermissionRequired -> return@withContext ToolResult(read.message, targetName, "Ruxsat yo'q")
                    is FileReadResult.NotFound -> return@withContext ToolResult(read.message, targetName, "Topilmadi")
                    is FileReadResult.Error -> return@withContext ToolResult(read.message, targetName, "Xato")
                }
            }
            val newText = when (mode) {
                "append" -> oldText + content
                "prepend" -> content + oldText
                "replace" -> {
                    if (find.isBlank()) return@withContext ToolResult("replace uchun 'find' matni kerak.", targetName, "Xato")
                    if (!oldText.contains(find)) return@withContext ToolResult("'$find' matni faylda topilmadi.", targetName, "Topilmadi")
                    oldText.replace(find, replaceWith)
                }
                else -> content
            }
            if (newText.isBlank()) return@withContext ToolResult("Yangi matn bo'sh.", targetName, "Xato")
            val payload = uz.assistent.domain.model.FileDiffPayload(
                filename = targetName,
                mode = mode,
                oldText = oldText,
                newText = newText,
                content = content,
                find = find.ifBlank { null },
                replaceWith = replaceWith.ifBlank { null },
                status = "pending",
                summary = "\"$targetName\" fayli uchun o'zgarishlar diff ko'rinishida tayyorlandi.",
            )
            val payloadJson = kotlinx.serialization.json.Json.encodeToString(uz.assistent.domain.model.FileDiffPayload.serializer(), payload)
            val diffStats = uz.assistent.core.ui.DiffUtils.countDiffStats(uz.assistent.core.ui.DiffUtils.computeLineDiff(oldText, newText))
            ToolResult(
                output = "\"$targetName\" uchun o'zgarishlar tayyorlandi (+${diffStats.added} / -${diffStats.removed} qator). O'zgarishlar foydalanuvchi \"Qo'llash\" tugmasini bosgandan so'ng saqlanadi.",
                displayInput = "$targetName ($mode)",
                displayOutput = "+${diffStats.added} -${diffStats.removed}",
                actionType = "APPLY_FILE_DIFF",
                actionPayload = payloadJson,
            )
        } catch (e: Exception) {
            ToolResult("Fayl tahrirlash xatosi: ${e.message}", query, "Xato")
        }
    }
}

class EditDeviceImageTool(
    private val context: Context,
    private val filesGateway: FilesGateway,
) : AgentTool {
    override val name = "edit_device_image"
    override val description = "Telefondagi rasmni tahrirlash: rotate, resize, grayscale, invert, sepia, brightness, crop_square, caption"
    override val parametersHint = "{\"filename\": \"photo.jpg\", \"operation\": \"rotate|resize|grayscale|sepia|invert|brightness|crop_square|caption\", \"value\": \"90|800x600|130|Matn\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val query = (args["filename"] ?: args["name"] ?: "").trim()
        if (query.isBlank()) return@withContext ToolResult("Rasm filename kerak.", "", "Xato")
        val operation = (args["operation"] ?: "rotate").lowercase()
        val value = (args["value"] ?: args["text"] ?: "").trim()
        val match = resolveLocalFile(filesGateway, query)
            ?: return@withContext ToolResult("\"$query\" rasm topilmadi.", query, "Topilmadi")
        runCatching {
            val source = context.contentResolver.openInputStream(Uri.parse(match.uri))?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return@withContext ToolResult("Rasmni o'qib bo'lmadi.", match.name, "Xato")
            val result: Bitmap = when (operation) {
                "rotate", "aylantirish" -> {
                    val deg = value.toFloatOrNull() ?: 90f
                    val matrix = Matrix().apply { postRotate(deg) }
                    Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
                }
                "resize", "o'lcham" -> {
                    val parts = value.lowercase().split("x").mapNotNull { it.trim().toIntOrNull() }
                    val w = parts.getOrNull(0)?.coerceIn(16, 4096) ?: (source.width / 2).coerceAtLeast(16)
                    val h = parts.getOrNull(1)?.coerceIn(16, 4096) ?: (source.height * w / source.width.coerceAtLeast(1)).coerceAtLeast(16)
                    Bitmap.createScaledBitmap(source, w, h, true)
                }
                "grayscale", "kulrang" -> applyColorMatrix(source, ColorMatrix().apply { setSaturation(0f) })
                "invert", "teskari" -> applyColorMatrix(source, ColorMatrix(floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f,
                )))
                "sepia" -> applyColorMatrix(source, ColorMatrix(floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                )))
                "brightness", "yoruglik", "yorug'lik" -> {
                    val factor = ((value.toFloatOrNull() ?: 130f) / 100f).coerceIn(0.1f, 3f)
                    applyColorMatrix(source, ColorMatrix(floatArrayOf(
                        factor, 0f, 0f, 0f, 0f,
                        0f, factor, 0f, 0f, 0f,
                        0f, 0f, factor, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    )))
                }
                "crop_square", "qirqish" -> {
                    val size = minOf(source.width, source.height)
                    Bitmap.createBitmap(source, (source.width - size) / 2, (source.height - size) / 2, size, size)
                }
                "caption", "matn" -> {
                    val copy = source.copy(Bitmap.Config.ARGB_8888, true)
                    val canvas = Canvas(copy)
                    val text = value.ifBlank { "UzAssistent" }
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        textSize = (copy.width / 18f).coerceAtLeast(20f)
                        isFakeBoldText = true
                    }
                    val bg = Paint().apply { color = Color.argb(150, 0, 0, 0) }
                    val y = copy.height - paint.textSize * 0.6f
                    canvas.drawRect(0f, y - paint.textSize * 1.3f, copy.width.toFloat(), copy.height.toFloat(), bg)
                    canvas.drawText(text.take(60), paint.textSize * 0.4f, y, paint)
                    copy
                }
                else -> return@withContext ToolResult("Noma'lum amal: $operation. rotate, resize, grayscale, invert, sepia, brightness, crop_square yoki caption ishlatilsin.", match.name, "Xato")
            }
            val dir = File(context.filesDir, "generated_images").apply { mkdirs() }
            val outFile = File(dir, "edited_${System.currentTimeMillis()}.png")
            outFile.outputStream().use { out -> result.compress(Bitmap.CompressFormat.PNG, 100, out) }
            val kb = (outFile.length() / 1024).coerceAtLeast(1)
            ToolResult(
                output = "Rasm tahrirlandi ($operation): ${result.width}x${result.height} • $kb KB. Chatda ko'rib, galereyaga saqlash mumkin.",
                displayInput = "${match.name} ($operation)",
                displayOutput = "${result.width}x${result.height}",
                actionType = "GENERATED_IMAGE",
                actionPayload = "${outFile.absolutePath}|${match.name} ($operation)",
            )
        }.getOrElse { e -> ToolResult("Rasm tahrirlash xatosi: ${e.message}", match.name, "Xato") }
    }

    private fun applyColorMatrix(source: Bitmap, matrix: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }
}
