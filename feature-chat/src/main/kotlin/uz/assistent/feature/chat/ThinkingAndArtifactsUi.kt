package uz.assistent.feature.chat

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.core.ui.theme.UzAccents
import uz.assistent.domain.freebuff.FreeBuffPatchEngine
import uz.assistent.domain.hub.ExtractedArtifact
import uz.assistent.domain.hub.ExtractedArtifactKind
import uz.assistent.domain.hub.ThinkingTraceStep
import uz.assistent.domain.hub.UnifiedCapability
import uz.assistent.domain.skydive.SkydiveMode

/**
 * Claude / Gemini / Perplexity uslubidagi yig'iluvchi "Thinking" (Fikrlash) bloki.
 * Barcha 4 tizimning (JARVIS, ULTRON, SKYDIVE, FREEBUFF) real bosqichlarini ko'rsatadi.
 */
@Composable
fun UnifiedThinkingBlock(
    steps: List<ThinkingTraceStep>,
    isStreaming: Boolean = false,
    initiallyExpanded: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (steps.isEmpty()) return
    var expanded by remember(steps.size) { mutableStateOf(initiallyExpanded) }
    val engines = remember(steps) { steps.map { it.engine }.distinct() }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = JarvisColors.SurfaceLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = UzAccents.Cyan,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (isStreaming) {
                        "Fikrlayapman · ${steps.size} qadam"
                    } else {
                        "Jarayon · ${engines.joinToString(" + ") { it.tag }}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    steps.forEach { step ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            val dotColor = when (step.status) {
                                "blocked" -> JarvisColors.Error
                                "warn" -> UzAccents.Amber
                                else -> JarvisColors.Success
                            }
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            Column(Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = step.engine.tag,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = capabilityColor(step.engine),
                                    )
                                    Text(
                                        text = step.titleUz,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                if (step.detailUz.isNotBlank()) {
                                    Text(
                                        text = step.detailUz,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Gemini / Perplexity uslubidagi ixcham yagona rejim tanlagichi:
 * Kuzatish (Observe), Yo'riqnoma (Guide), Avtopilot va Takeover tiklash.
 */
@Composable
fun UnifiedModeRibbon(
    mode: SkydiveMode,
    takeoverActive: Boolean,
    onSelectMode: (SkydiveMode) -> Unit,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = JarvisColors.Surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ModeSegment(
                label = "Kuzatish",
                selected = mode == SkydiveMode.OBSERVE_ONLY && !takeoverActive,
                onClick = { onSelectMode(SkydiveMode.OBSERVE_ONLY) },
            )
            ModeSegment(
                label = "Yo'riqnoma",
                selected = mode == SkydiveMode.ANNOTATE_GUIDE && !takeoverActive,
                onClick = { onSelectMode(SkydiveMode.ANNOTATE_GUIDE) },
            )
            ModeSegment(
                label = "Avtopilot",
                selected = mode == SkydiveMode.AUTOPILOT && !takeoverActive,
                onClick = { onSelectMode(SkydiveMode.AUTOPILOT) },
            )
            if (takeoverActive) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = UzAccents.Amber.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, UzAccents.Amber.copy(alpha = 0.55f)),
                    modifier = Modifier.clickable(onClick = onResume),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            tint = UzAccents.Amber,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Davom etish",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = UzAccents.Amber,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) UzAccents.Cyan.copy(alpha = 0.16f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, UzAccents.Cyan.copy(alpha = 0.55f)) else null,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) UzAccents.Cyan else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
        )
    }
}

/**
 * Claude Artifacts / Gemini Canvas uslubidagi ixcham artifakt kartasi.
 */
@Composable
fun ArtifactPreviewCard(
    artifact: ExtractedArtifact,
    onOpen: (ExtractedArtifact) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpen(artifact) },
        shape = RoundedCornerShape(14.dp),
        color = JarvisColors.SurfaceMid,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(UzAccents.Violet.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                val icon = when (artifact.kind) {
                    ExtractedArtifactKind.HTML, ExtractedArtifactKind.SVG -> Icons.Outlined.Visibility
                    ExtractedArtifactKind.DIFF -> Icons.Outlined.Security
                    else -> Icons.Outlined.Code
                }
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = UzAccents.Violet,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = artifact.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${artifact.language} · ${artifact.content.lines().size} qator",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Ochish",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = UzAccents.Cyan,
            )
        }
    }
}

/**
 * FreeBuff unified diff ko'ruvchisi: yashil (+), qizil (-), moviy (@@) ranglar bilan.
 */
@Composable
fun UnifiedDiffCanvasViewer(
    diffText: String,
    modifier: Modifier = Modifier,
) {
    val parsed = remember(diffText) { FreeBuffPatchEngine.parseUnifiedDiff(diffText) }
    val lines = remember(diffText) { diffText.lines() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(JarvisColors.CodeBlockBackground)
            .horizontalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (parsed.addedLines > 0 || parsed.removedLines > 0) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 6.dp),
            ) {
                Text(
                    text = "+${parsed.addedLines}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = JarvisColors.Success,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "-${parsed.removedLines}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = JarvisColors.Error,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        lines.forEach { line ->
            val bg = when {
                line.startsWith("+") && !line.startsWith("+++") -> JarvisColors.Success.copy(alpha = 0.14f)
                line.startsWith("-") && !line.startsWith("---") -> JarvisColors.Error.copy(alpha = 0.15f)
                line.startsWith("@@") -> UzAccents.Cyan.copy(alpha = 0.12f)
                else -> Color.Transparent
            }
            val fg = when {
                line.startsWith("+") && !line.startsWith("+++") -> JarvisColors.Success
                line.startsWith("-") && !line.startsWith("---") -> Color(0xFFFF9CA3)
                line.startsWith("@@") -> UzAccents.Cyan
                line.startsWith("---") || line.startsWith("+++") -> UzAccents.Amber
                else -> Color(0xFFD8E1EF)
            }
            Text(
                text = line.ifEmpty { " " },
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = fg,
                modifier = Modifier
                    .background(bg)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

/**
 * Claude Artifacts / Gemini Canvas modal oynasi:
 * HTML/SVG xavfsiz ko'rinishi, Unified Diff va nusxalash tugmasi bilan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedArtifactSheet(
    artifact: ExtractedArtifact,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val supportsPreview = artifact.kind == ExtractedArtifactKind.HTML || artifact.kind == ExtractedArtifactKind.SVG
    var showPreview by remember(artifact) { mutableStateOf(supportsPreview) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = JarvisColors.Surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = artifact.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = artifact.language.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = UzAccents.Cyan,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText(artifact.title, artifact.content))
                            Toast.makeText(context, "Nusxalandi", Toast.LENGTH_SHORT).show()
                        },
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Nusxalash")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Yopish")
                    }
                }
            }

            if (supportsPreview) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showPreview = true }) {
                        Text(
                            text = "Ko'rinish",
                            color = if (showPreview) UzAccents.Cyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (showPreview) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                    TextButton(onClick = { showPreview = false }) {
                        Text(
                            text = "Kod",
                            color = if (!showPreview) UzAccents.Cyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (!showPreview) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 460.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                when {
                    artifact.kind == ExtractedArtifactKind.DIFF -> {
                        UnifiedDiffCanvasViewer(diffText = artifact.content)
                    }
                    supportsPreview && showPreview -> {
                        SafeArtifactWebView(artifact = artifact)
                    }
                    else -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = JarvisColors.CodeBlockBackground,
                        ) {
                            Text(
                                text = artifact.content,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.5.sp,
                                lineHeight = 17.sp,
                                color = Color(0xFFDCE5F4),
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SafeArtifactWebView(artifact: ExtractedArtifact) {
    val htmlPayload = remember(artifact) {
        if (artifact.kind == ExtractedArtifactKind.SVG) {
            "<!doctype html><html><body style='margin:0;padding:12px;background:#0b0e14;display:flex;justify-content:center;'>${artifact.content}</body></html>"
        } else {
            artifact.content
        }
    }
    AndroidView(
        modifier = Modifier
            .fillMaxWidth()
            .height(320.dp)
            .clip(RoundedCornerShape(12.dp)),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                loadDataWithBaseURL(null, htmlPayload, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL(null, htmlPayload, "text/html", "UTF-8", null)
        },
    )
}

private fun capabilityColor(cap: UnifiedCapability): Color = when (cap) {
    UnifiedCapability.JARVIS_CORE -> UzAccents.Cyan
    UnifiedCapability.ULTRON_DEVICE -> UzAccents.Amber
    UnifiedCapability.SKYDIVE_LIVE -> JarvisColors.Success
    UnifiedCapability.FREEBUFF_CODE -> UzAccents.Violet
}
