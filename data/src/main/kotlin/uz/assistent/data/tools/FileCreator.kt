package uz.assistent.data.tools

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

data class CreatedFileResult(
    val file: File,
    val mimeType: String,
)

/**
 * Qurilmaning o'zida haqiqiy PDF, CSV, HTML, DOC/RTF, Markdown, TXT va kod fayllarini yaratadi.
 */
object FileCreator {

    fun create(
        context: Context,
        rawFilename: String,
        content: String,
        title: String = "",
    ): CreatedFileResult {
        val safeName = sanitizeFilename(rawFilename)
        val dir = File(context.filesDir, "created_files").apply { mkdirs() }
        val target = resolveUniqueFile(dir, safeName)
        val ext = target.extension.lowercase()

        when (ext) {
            "pdf" -> writePdf(target, title.ifBlank { target.nameWithoutExtension }, content)
            "csv" -> writeCsv(target, content)
            "html", "htm" -> writeHtml(target, title.ifBlank { target.nameWithoutExtension }, content)
            "doc", "rtf" -> writeRtf(target, title.ifBlank { target.nameWithoutExtension }, content)
            else -> target.writeText(content, StandardCharsets.UTF_8)
        }

        return CreatedFileResult(file = target, mimeType = mimeForExtension(ext))
    }

    private fun sanitizeFilename(raw: String): String {
        val trimmed = raw.trim().substringAfterLast('/').substringAfterLast('\\')
        val cleaned = trimmed.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val base = cleaned.trim('.').ifBlank { "uzassistent_${System.currentTimeMillis()}.txt" }
        return if ('.' in base) base else "$base.txt"
    }

    private fun resolveUniqueFile(dir: File, name: String): File {
        val candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val stem = candidate.nameWithoutExtension
        val ext = candidate.extension
        val ts = System.currentTimeMillis() % 100_000
        return File(dir, if (ext.isNotEmpty()) "${stem}_$ts.$ext" else "${stem}_$ts")
    }

    private fun writeCsv(target: File, content: String) {
        val utf8Bom = "\uFEFF"
        val normalized = if (content.startsWith(utf8Bom)) content else utf8Bom + content
        target.writeText(normalized, StandardCharsets.UTF_8)
    }

    private fun writeHtml(target: File, title: String, content: String) {
        val html = if (content.contains("<html", ignoreCase = true)) {
            content
        } else {
            val escaped = content
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\n", "<br/>\n")
            """
            <!DOCTYPE html>
            <html lang="uz">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>$title</title>
              <style>
                body { font-family: system-ui, -apple-system, sans-serif; max-width: 760px; margin: 32px auto; padding: 0 20px; line-height: 1.6; color: #1a1c1e; }
                h1 { border-bottom: 2px solid #0d7377; padding-bottom: 8px; }
              </style>
            </head>
            <body>
              <h1>$title</h1>
              <div>$escaped</div>
            </body>
            </html>
            """.trimIndent()
        }
        target.writeText(html, StandardCharsets.UTF_8)
    }

    private fun writeRtf(target: File, title: String, content: String) {
        fun escapeRtf(input: String): String = buildString {
            for (ch in input) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '{' -> append("\\{")
                    '}' -> append("\\}")
                    '\n' -> append("\\par\n")
                    else -> if (ch.code < 128) append(ch) else append("\\u${ch.code}?")
                }
            }
        }
        val rtf = buildString {
            append("{\\rtf1\\ansi\\ansicpg65001\\deff0\n")
            append("{\\fonttbl{\\f0\\fswiss Helvetica;}}\n")
            append("\\fs32\\b ").append(escapeRtf(title)).append("\\b0\\par\\par\n")
            append("\\fs22 ").append(escapeRtf(content)).append("\\par\n}")
        }
        target.writeText(rtf, StandardCharsets.UTF_8)
    }

    private fun writePdf(target: File, title: String, content: String) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 44f
        val maxWidth = pageWidth - margin * 2

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(13, 115, 119)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val h2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(25, 28, 30)
            textSize = 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(34, 38, 42)
            textSize = 11f
            typeface = Typeface.DEFAULT
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.GRAY
            textSize = 9f
        }

        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = margin + 12f

        fun finishCurrentPage() {
            canvas.drawText("UzAssistent • $pageNum", margin, pageHeight - 22f, footerPaint)
            doc.finishPage(page)
        }

        fun nextPage() {
            finishCurrentPage()
            pageNum += 1
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            y = margin + 10f
        }

        fun drawWrapped(text: String, paint: Paint, lineHeight: Float, xOffset: Float = 0f) {
            val words = text.split(Regex("\\s+"))
            val line = StringBuilder()
            val avail = maxWidth - xOffset
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) > avail && line.isNotEmpty()) {
                    if (y + lineHeight > pageHeight - margin) nextPage()
                    canvas.drawText(line.toString(), margin + xOffset, y, paint)
                    y += lineHeight
                    line.clear().append(word)
                } else {
                    line.clear().append(candidate)
                }
            }
            if (line.isNotEmpty()) {
                if (y + lineHeight > pageHeight - margin) nextPage()
                canvas.drawText(line.toString(), margin + xOffset, y, paint)
                y += lineHeight
            }
        }

        drawWrapped(title, titlePaint, 24f)
        y += 8f

        for (rawLine in content.lines()) {
            val trimmed = rawLine.trimEnd()
            when {
                trimmed.isBlank() -> y += 8f
                trimmed.startsWith("# ") -> {
                    y += 4f
                    drawWrapped(trimmed.removePrefix("# "), titlePaint, 22f)
                }
                trimmed.startsWith("## ") || trimmed.startsWith("### ") -> {
                    y += 3f
                    drawWrapped(trimmed.trimStart('#', ' '), h2Paint, 18f)
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    drawWrapped("• ${trimmed.drop(2)}", bodyPaint, 15.5f, xOffset = 10f)
                }
                else -> drawWrapped(trimmed.replace("**", ""), bodyPaint, 15.5f)
            }
        }

        finishCurrentPage()
        FileOutputStream(target).use { out -> doc.writeTo(out) }
        doc.close()
    }

    fun mimeForExtension(ext: String): String = when (ext.lowercase()) {
        "pdf" -> "application/pdf"
        "csv" -> "text/csv"
        "html", "htm" -> "text/html"
        "json" -> "application/json"
        "md" -> "text/markdown"
        "doc", "rtf" -> "application/rtf"
        "xml" -> "application/xml"
        else -> "text/plain"
    }
}
