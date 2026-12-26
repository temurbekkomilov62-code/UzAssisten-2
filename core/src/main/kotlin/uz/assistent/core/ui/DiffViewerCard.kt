package uz.assistent.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DiffViewerCard(
    filename: String,
    oldText: String,
    newText: String,
    modeLabel: String? = null,
    status: String = "pending",
    summary: String? = null,
    onApply: (() -> Unit)? = null,
    onReject: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val lines = remember(oldText, newText) { DiffUtils.computeLineDiff(oldText, newText) }
    val stats = remember(lines) { DiffUtils.countDiffStats(lines) }
    var showAll by remember { mutableStateOf(false) }
    val displayRows = remember(lines, showAll) {
        if (showAll) lines.map { DiffRow.Line(it) } else DiffUtils.collapseDiffContext(lines, 3)
    }
    val canToggleAll = lines.size > displayRows.size || showAll

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0C1118),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141C27))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(filename, fontWeight = FontWeight.SemiBold, color = Color(0xFFE2E8F0), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    if (!modeLabel.isNullOrBlank()) {
                        Surface(shape = RoundedCornerShape(6.dp), color = Color.White.copy(alpha = 0.1f)) {
                            Text(modeLabel, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = Color(0xFFCBD5E1), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF10B981).copy(alpha = 0.2f)) {
                        Text("+${stats.added}", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF34D399), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFEF4444).copy(alpha = 0.2f)) {
                        Text("-${stats.removed}", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = Color(0xFFF87171), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    if (status == "applied") {
                        Text("Qo‘llandi", fontSize = 10.sp, color = Color(0xFF2DD4BF), fontWeight = FontWeight.SemiBold)
                    } else if (status == "rejected") {
                        Text("Bekor qilindi", fontSize = 10.sp, color = Color(0xFFFCA5A5), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (!summary.isNullOrBlank()) {
                Text(summary, fontSize = 11.sp, color = Color(0xFF94A3B8), modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF101722))
                    .padding(horizontal = 12.dp, vertical = 6.dp))
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 288.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(4.dp),
            ) {
                if (displayRows.isEmpty()) {
                    Text("Hech qanday farq topilmadi.", fontSize = 11.sp, color = Color(0xFF94A3B8), modifier = Modifier.padding(12.dp))
                } else {
                    displayRows.forEach { row ->
                        when (row) {
                            is DiffRow.Hunk -> Text(row.label, fontSize = 10.sp, color = Color(0xFF64748B), modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF162030))
                                .padding(horizontal = 12.dp, vertical = 4.dp))
                            is DiffRow.Line -> {
                                val l = row.line
                                val bg = when (l.kind) {
                                    "add" -> Color(0xFF10B981).copy(alpha = 0.15f)
                                    "remove" -> Color(0xFFEF4444).copy(alpha = 0.15f)
                                    else -> Color.Transparent
                                }
                                val fg = when (l.kind) {
                                    "add" -> Color(0xFFA7F3D0)
                                    "remove" -> Color(0xFFFECACA)
                                    else -> Color(0xFFCBD5E1)
                                }
                                val prefix = when (l.kind) { "add" -> "+"; "remove" -> "-"; else -> " " }
                                val num = if (l.kind == "add") l.newLine else l.oldLine
                                Row(Modifier.background(bg).fillMaxWidth()) {
                                    Text((num?.toString() ?: ""), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF64748B), modifier = Modifier.width(36.dp).padding(end = 8.dp))
                                    Text(prefix, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = fg, modifier = Modifier.width(20.dp))
                                    Text(l.text.ifEmpty { " " }, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = fg)
                                }
                            }
                        }
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141C27))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (canToggleAll) {
                    TextButton(onClick = { showAll = !showAll }) {
                        Text(if (showAll) "Faqat o‘zgarishlarni ko‘rsatish" else "Barcha ${lines.size} qatorni ko‘rish", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    }
                } else {
                    Text("${lines.size} qator", fontSize = 11.sp, color = Color(0xFF64748B))
                }
                if (status == "pending" && (onApply != null || onReject != null)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onReject != null) {
                            TextButton(onClick = onReject) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color(0xFFE2E8F0))
                                Spacer(Modifier.width(4.dp))
                                Text("Bekor qilish", fontSize = 11.sp, color = Color(0xFFE2E8F0))
                            }
                        }
                        if (onApply != null) {
                            Button(onClick = onApply) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color(0xFF04211E))
                                Spacer(Modifier.width(4.dp))
                                Text("Qo‘llash", fontSize = 11.sp, color = Color(0xFF04211E))
                            }
                        }
                    }
                }
            }
        }
    }
}
