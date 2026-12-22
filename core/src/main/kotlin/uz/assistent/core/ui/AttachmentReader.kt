package uz.assistent.core.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.Inflater
import java.util.zip.ZipInputStream
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.AttachmentKind

/** Photo Picker va SAF fayllarini xavfsiz o'qib Attachment ga aylantiradi. */
object AttachmentReader {

    private const val MAX_DOC_BYTES = 2 * 1024 * 1024
    private const val MAX_TEXT_CHARS = 120_000

    fun fromImageUri(context: Context, uri: Uri): Attachment? = runCatching {
        val name = queryName(context, uri) ?: "image.jpg"
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
        val scaled = downscale(bitmap, maxDim = 1024)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        Attachment(
            id = UUID.randomUUID().toString(),
            name = name,
            mimeType = if (mime.startsWith("image/")) "image/jpeg" else mime,
            kind = AttachmentKind.IMAGE,
            uri = uri.toString(),
            base64Data = b64,
        )
    }.getOrNull()

    fun fromDocumentUri(context: Context, uri: Uri): Attachment? = runCatching {
        val name = queryName(context, uri) ?: "document.txt"
        val mime = context.contentResolver.getType(uri) ?: "text/plain"
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            readUpTo(input, MAX_DOC_BYTES)
        } ?: return null

        val ext = name.substringAfterLast('.', "").lowercase()
        val isPlainText = mime.startsWith("text/") ||
            mime.contains("json") ||
            mime.contains("xml") ||
            mime.contains("javascript") ||
            mime.contains("csv") ||
            ext in setOf(
                "txt", "md", "json", "csv", "kt", "java", "py", "js", "ts",
                "html", "htm", "xml", "yaml", "yml", "sql", "sh", "gradle", "kts", "log",
            )

        val extracted = when {
            ext == "pdf" || mime == "application/pdf" -> extractPdfText(bytes)
            ext in setOf("docx", "xlsx", "odt", "ods", "odp", "epub") -> extractZipDocumentText(bytes, ext)
            ext in setOf("rtf", "doc") && bytes.take(6).toByteArray().toString(Charsets.US_ASCII).startsWith("{\\rtf") ->
                extractRtfText(bytes.toString(Charsets.UTF_8))
            isPlainText -> bytes.toString(Charsets.UTF_8)
            else -> extractReadableStrings(bytes)
        }.trim().take(MAX_TEXT_CHARS)

        val textContent = if (extracted.isNotBlank()) {
            extracted
        } else {
            "Fayl nomi: $name ($mime, ${bytes.size} bayt)"
        }

        Attachment(
            id = UUID.randomUUID().toString(),
            name = name,
            mimeType = mime,
            kind = AttachmentKind.DOCUMENT,
            uri = uri.toString(),
            textContent = textContent,
        )
    }.getOrNull()

    fun decodeThumbnail(context: Context, uriString: String, base64Data: String = ""): Bitmap? = runCatching {
        if (uriString.isNotBlank()) {
            val uri = Uri.parse(uriString)
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val fromUri = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            if (fromUri != null) return@runCatching fromUri
        }
        if (base64Data.isNotBlank()) {
            val bytes = Base64.decode(base64Data, Base64.DEFAULT)
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            return@runCatching BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }
        null
    }.getOrNull()

    private fun readUpTo(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun extractPdfText(bytes: ByteArray): String {
        val raw = String(bytes, Charsets.ISO_8859_1)
        val sb = StringBuilder()
        var idx = 0
        val streamMarker = "stream"
        val endMarker = "endstream"
        while (idx < raw.length && sb.length < MAX_TEXT_CHARS) {
            val sStart = raw.indexOf(streamMarker, idx)
            if (sStart < 0) break
            var dataStart = sStart + streamMarker.length
            if (dataStart < raw.length && raw[dataStart] == '\r') dataStart++
            if (dataStart < raw.length && raw[dataStart] == '\n') dataStart++
            val sEnd = raw.indexOf(endMarker, dataStart)
            if (sEnd < 0) break

            val slice = bytes.copyOfRange(dataStart, sEnd)
            val decoded = inflateBytes(slice) ?: slice
            val textContent = String(decoded, Charsets.ISO_8859_1)
            val ops = extractPdfTextOperators(textContent)
            if (ops.isNotBlank()) {
                sb.appendLine(ops)
            }
            idx = sEnd + endMarker.length
        }
        if (sb.length < 40) {
            val ops = extractPdfTextOperators(raw)
            if (ops.isNotBlank()) sb.appendLine(ops)
        }
        if (sb.length < 40) {
            val fallback = extractReadableStrings(bytes)
            if (fallback.isNotBlank()) sb.append(fallback)
        }
        return sb.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun inflateBytes(data: ByteArray): ByteArray? {
        for (nowrap in listOf(false, true)) {
            val inflater = Inflater(nowrap)
            try {
                inflater.setInput(data)
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var guard = 0
                while (!inflater.finished() && guard < 256) {
                    val count = inflater.inflate(buf)
                    if (count == 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) break
                    } else {
                        out.write(buf, 0, count)
                    }
                    guard++
                }
                if (out.size() > 0) return out.toByteArray()
            } catch (_: Exception) {
            } finally {
                inflater.end()
            }
        }
        return null
    }

    private fun extractPdfTextOperators(stream: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < stream.length) {
            if (stream[i] == '(') {
                val lit = StringBuilder()
                i++
                var depth = 1
                while (i < stream.length && depth > 0) {
                    val c = stream[i]
                    when {
                        c == '\\' && i + 1 < stream.length -> {
                            i++
                            when (val esc = stream[i]) {
                                'n' -> lit.append('\n')
                                'r' -> lit.append('\r')
                                't' -> lit.append('\t')
                                '\\', '(', ')' -> lit.append(esc)
                                in '0'..'7' -> {
                                    val oct = StringBuilder().append(esc)
                                    repeat(2) {
                                        if (i + 1 < stream.length && stream[i + 1] in '0'..'7') {
                                            i++
                                            oct.append(stream[i])
                                        }
                                    }
                                    oct.toString().toIntOrNull(8)?.let { lit.append(it.toChar()) }
                                }
                                else -> lit.append(esc)
                            }
                        }
                        c == '(' -> {
                            depth++
                            lit.append(c)
                        }
                        c == ')' -> depth--
                        else -> lit.append(c)
                    }
                    i++
                }
                val lookAhead = stream.substring(i, minOf(stream.length, i + 24)).trimStart()
                if (lookAhead.startsWith("Tj") || lookAhead.startsWith("'") || lookAhead.startsWith("\"") || lookAhead.contains("TJ")) {
                    val clean = lit.toString()
                    if (clean.any { !it.isISOControl() }) {
                        out.append(clean).append(' ')
                    }
                }
            } else {
                if (i + 2 <= stream.length && stream.substring(i, i + 2) in setOf("T*", "TD", "Td")) {
                    out.append('\n')
                }
                i++
            }
        }
        return out.toString().replace(Regex(" {2,}"), " ").trim()
    }

    private fun extractZipDocumentText(bytes: ByteArray, ext: String): String {
        val sb = StringBuilder()
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (sb.length < MAX_TEXT_CHARS) {
                    val entry = zis.nextEntry ?: break
                    val entryName = entry.name.lowercase()
                    val want = when (ext) {
                        "docx" -> entryName == "word/document.xml" ||
                            entryName.startsWith("word/header") ||
                            entryName.startsWith("word/footer")
                        "xlsx" -> entryName == "xl/sharedstrings.xml"
                        "odt", "ods", "odp" -> entryName == "content.xml"
                        "epub" -> entryName.endsWith(".xhtml") || entryName.endsWith(".html")
                        else -> false
                    }
                    if (want) {
                        val xml = readUpTo(zis, 1024 * 1024).toString(Charsets.UTF_8)
                        val text = xml
                            .replace(Regex("</(w:p|text:p|text:h|si|p|tr|div|h[1-6]|li)>", RegexOption.IGNORE_CASE), "\n")
                            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                            .replace(Regex("<[^>]+>"), " ")
                            .replace("&amp;", "&")
                            .replace("&lt;", "<")
                            .replace("&gt;", ">")
                            .replace("&quot;", "\"")
                            .replace("&apos;", "'")
                            .replace("&#10;", "\n")
                            .replace(Regex("[ \\t]+"), " ")
                            .replace(Regex("\n[ \\t]+"), "\n")
                            .replace(Regex("\n{3,}"), "\n\n")
                            .trim()
                        if (text.isNotEmpty()) sb.appendLine(text)
                    }
                    zis.closeEntry()
                }
            }
        }
        return sb.toString().trim()
    }

    private fun extractRtfText(rtf: String): String = rtf
        .replace(Regex("\\\\par\\b"), "\n")
        .replace(Regex("\\\\'[0-9a-fA-F]{2}"), " ")
        .replace(Regex("\\\\u(-?\\d+)\\??")) { m ->
            m.groupValues[1].toIntOrNull()?.let { code ->
                val unsigned = if (code < 0) code + 65536 else code
                unsigned.toChar().toString()
            } ?: ""
        }
        .replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
        .replace("{", "")
        .replace("}", "")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()

    private fun downscale(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(src, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
    }

    private fun queryName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun extractReadableStrings(bytes: ByteArray): String {
        val sb = StringBuilder()
        val run = StringBuilder()
        for (b in bytes) {
            val ch = b.toInt() and 0xFF
            if (ch in 32..126 || ch == 10 || ch == 13 || ch == 9) {
                run.append(ch.toChar())
            } else {
                if (run.length >= 6) {
                    sb.append(run).append('\n')
                }
                run.clear()
            }
        }
        if (run.length >= 6) sb.append(run)
        return sb.toString().trim()
    }
}
