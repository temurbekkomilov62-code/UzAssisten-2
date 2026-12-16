package uz.assistent.core.ui

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.Role

object ConversationExporter {

    fun toMarkdown(title: String, messages: List<ChatMessage>): String = buildString {
        appendLine("# ${title.ifBlank { "UzAssistent" }}")
        appendLine()
        messages.forEach { msg ->
            val speaker = if (msg.role == Role.USER) "## Foydalanuvchi" else "## UzAssistent"
            appendLine(speaker)
            appendLine()
            appendLine(msg.content.trim())
            if (msg.sources.isNotEmpty()) {
                appendLine()
                appendLine("**Manbalar:**")
                msg.sources.forEach { s ->
                    appendLine("- [${s.index}] ${s.title} (${s.url})")
                }
            }
            appendLine()
            appendLine("---")
            appendLine()
        }
    }.trim()

    fun writePdf(
        outputStream: OutputStream,
        title: String,
        messages: List<ChatMessage>,
    ) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 44f
        val maxWidth = pageWidth - margin * 2

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(13, 115, 119)
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rolePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(25, 28, 30)
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(42, 46, 50)
            textSize = 10.5f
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
        var y = margin + 10f

        fun finishPage() {
            canvas.drawText("UzAssistent • $pageNum", margin, pageHeight - 22f, footerPaint)
            doc.finishPage(page)
        }

        fun nextPage() {
            finishPage()
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            y = margin + 10f
        }

        fun drawWrapped(text: String, paint: Paint, lineHeight: Float) {
            for (rawLine in text.lines()) {
                val trimmed = rawLine.trimEnd()
                if (trimmed.isBlank()) {
                    y += lineHeight * 0.5f
                    continue
                }
                val words = trimmed.split(Regex("\\s+"))
                val line = StringBuilder()
                for (w in words) {
                    val candidate = if (line.isEmpty()) w else "$line $w"
                    if (paint.measureText(candidate) > maxWidth && line.isNotEmpty()) {
                        if (y + lineHeight > pageHeight - margin) nextPage()
                        canvas.drawText(line.toString(), margin, y, paint)
                        y += lineHeight
                        line.clear().append(w)
                    } else {
                        line.clear().append(candidate)
                    }
                }
                if (line.isNotEmpty()) {
                    if (y + lineHeight > pageHeight - margin) nextPage()
                    canvas.drawText(line.toString(), margin, y, paint)
                    y += lineHeight
                }
            }
        }

        drawWrapped(title.ifBlank { "UzAssistent Suhbat" }, titlePaint, 22f)
        y += 10f

        messages.forEach { msg ->
            val header = if (msg.role == Role.USER) "Siz:" else "UzAssistent:"
            drawWrapped(header, rolePaint, 18f)
            drawWrapped(msg.content.replace("**", ""), bodyPaint, 15f)
            if (msg.sources.isNotEmpty()) {
                val srcText = msg.sources.joinToString("\n") { "[${it.index}] ${it.title} - ${it.url}" }
                drawWrapped(srcText, footerPaint, 13f)
            }
            y += 10f
        }

        finishPage()
        outputStream.use { doc.writeTo(it) }
        doc.close()
    }
}
