package uz.assistent.core.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import uz.assistent.core.R
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily

data class CanvasArtifact(
    val title: String,
    val language: String,
    val content: String,
)

private sealed interface Block {
    data class Heading(val level: Int, val text: String) : Block
    data class Bullet(val text: String) : Block
    data class Numbered(val number: String, val text: String) : Block
    data class Quote(val text: String) : Block
    data object Divider : Block
    data class Code(val language: String, val text: String) : Block
    data class Table(val headers: List<String>, val rows: List<List<String>>) : Block
    data class Para(val text: String) : Block
}

private val HeadingRegex = Regex("^(#{1,6})\\s+(.*)$")
private val BulletRegex = Regex("^\\s*[-*•]\\s+(.*)$")
private val NumberedRegex = Regex("^\\s*(\\d+)[.)]\\s+(.*)$")
private val QuoteRegex = Regex("^\\s*>\\s?(.*)$")
private val DividerRegex = Regex("^\\s*(---+|\\*\\*\\*+)\\s*$")
private val InlineRegex = Regex("\\*\\*(.+?)\\*\\*|\\*(.+?)\\*|`([^`]+)`|\\[(\\d+)]")

private fun parseBlocks(text: String): List<Block> {
    val blocks = ArrayList<Block>()
    val code = StringBuilder()
    var codeLang = ""
    var inCode = false
    val lines = text.lines()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmedStart = line.trimStart()
        if (trimmedStart.startsWith("```")) {
            if (inCode) {
                blocks += Block.Code(codeLang, code.toString().trimEnd())
                code.clear()
                codeLang = ""
            } else {
                codeLang = trimmedStart.removePrefix("```").trim()
            }
            inCode = !inCode
            i++
            continue
        }
        if (inCode) {
            code.appendLine(line)
            i++
            continue
        }

        // Markdown jadvalini aniqlash
        if (line.trim().startsWith("|") && i + 1 < lines.size && lines[i + 1].trim().matches(Regex("^\\|[\\s:|-]+\\|?$"))) {
            val headers = splitTableRow(line)
            i += 2
            val rows = ArrayList<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                rows += splitTableRow(lines[i])
                i++
            }
            blocks += Block.Table(headers, rows)
            continue
        }

        val h = HeadingRegex.find(line)
        val b = BulletRegex.find(line)
        val n = NumberedRegex.find(line)
        val q = QuoteRegex.find(line)
        when {
            line.isBlank() -> Unit
            DividerRegex.matches(line) -> blocks += Block.Divider
            h != null -> blocks += Block.Heading(h.groupValues[1].length, h.groupValues[2])
            b != null -> blocks += Block.Bullet(b.groupValues[1])
            n != null -> blocks += Block.Numbered(n.groupValues[1], n.groupValues[2])
            q != null -> blocks += Block.Quote(q.groupValues[1])
            else -> blocks += Block.Para(line.trim())
        }
        i++
    }
    if (inCode && code.isNotEmpty()) blocks += Block.Code(codeLang, code.toString().trimEnd())
    return blocks
}

private fun splitTableRow(line: String): List<String> =
    line.trim().trim('|').split('|').map { it.trim() }

private fun styled(s: String, citeColor: Color, codeBg: Color): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in InlineRegex.findAll(s)) {
        append(s.substring(last, m.range.first))
        when {
            m.groups[1] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
            m.groups[2] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(m.groupValues[2]) }
            m.groups[3] != null -> withStyle(SpanStyle(fontFamily = JetBrainsMonoFontFamily, background = codeBg)) { append(m.groupValues[3]) }
            else -> withStyle(
                SpanStyle(color = citeColor, fontWeight = FontWeight.SemiBold, baselineShift = BaselineShift.Superscript),
            ) { append("[" + m.groupValues[4] + "]") }
        }
        last = m.range.last + 1
    }
    append(s.substring(last))
}

/** Kengaytirilgan Markdown: sarlavha, ro'yxat, iqtibos, jadval, til tegli kod bloki + Canvas ko'ruvchi. */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    onOpenCanvas: ((CanvasArtifact) -> Unit)? = null,
) {
    val cite = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val context = LocalContext.current
    var localArtifact by remember { mutableStateOf<CanvasArtifact?>(null) }
    val openArtifact = onOpenCanvas ?: { localArtifact = it }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        parseBlocks(text).forEach { block ->
            when (block) {
                is Block.Heading -> Text(
                    styled(block.text, cite, codeBg),
                    style = if (block.level <= 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                is Block.Bullet -> Row {
                    Text("•  ", style = style)
                    Text(styled(block.text, cite, codeBg), style = style)
                }
                is Block.Numbered -> Row {
                    Text("${block.number}. ", style = style, fontWeight = FontWeight.Medium)
                    Text(styled(block.text, cite, codeBg), style = style)
                }
                is Block.Quote -> Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Row(Modifier.padding(10.dp)) {
                        Text(
                            styled(block.text, cite, codeBg),
                            style = style.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Block.Divider -> HorizontalDivider(Modifier.padding(vertical = 4.dp))
                is Block.Table -> TableBlock(block.headers, block.rows, cite, codeBg)
                is Block.Code -> CodeBlockCard(
                    language = block.language,
                    code = block.text,
                    onCopy = { copyToClipboard(context, block.text) },
                    onCanvas = {
                        openArtifact(
                            CanvasArtifact(
                                title = block.language.ifBlank { "Code" }.uppercase(),
                                language = block.language.ifBlank { "text" },
                                content = block.text,
                            ),
                        )
                    },
                )
                is Block.Para -> Text(styled(block.text, cite, codeBg), style = style)
            }
        }
    }

    localArtifact?.let { artifact ->
        CanvasArtifactSheet(artifact = artifact, onDismiss = { localArtifact = null })
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    onCopy: () -> Unit,
    onCanvas: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(
                    language.ifBlank { "code" },
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onCopy) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = stringResource(R.string.action_copy),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onCanvas) {
                    Icon(
                        Icons.Default.OpenInFull,
                        contentDescription = stringResource(R.string.action_canvas),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            SelectionContainer {
                Column(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                ) {
                    Text(
                        code,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    )
                }
            }
        }
    }
}

@Composable
private fun TableBlock(
    headers: List<String>,
    rows: List<List<String>>,
    citeColor: Color,
    codeBg: Color,
) {
    val border = MaterialTheme.colorScheme.outlineVariant
    Column(
        Modifier
            .horizontalScroll(rememberScrollState())
            .border(1.dp, border, RoundedCornerShape(8.dp)),
    ) {
        Row(Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            headers.forEach { cell ->
                Text(
                    styled(cell, citeColor, codeBg),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .width(140.dp)
                        .padding(8.dp),
                )
            }
        }
        rows.forEach { row ->
            HorizontalDivider(color = border)
            Row {
                headers.indices.forEach { col ->
                    val cell = row.getOrNull(col).orEmpty()
                    Text(
                        styled(cell, citeColor, codeBg),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .width(140.dp)
                            .padding(8.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CanvasArtifactSheet(
    artifact: CanvasArtifact,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    artifact.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { copyToClipboard(context, artifact.content) }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_copy))
                }
                IconButton(onClick = { shareText(context, artifact.title, artifact.content) }) {
                    Icon(Icons.Default.Share, contentDescription = stringResource(R.string.action_share))
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SelectionContainer {
                    Column(
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(14.dp),
                    ) {
                        Text(
                            artifact.content,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        )
                    }
                }
            }
        }
    }
}

fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("UzAssistent", text))
}

fun shareText(context: Context, title: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, title))
}
