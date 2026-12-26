package uz.assistent.feature.chat

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.AttachmentReader
import uz.assistent.core.ui.CanvasArtifact
import uz.assistent.core.ui.DiffViewerCard
import uz.assistent.domain.model.FileDiffPayload
import kotlinx.serialization.json.Json
import uz.assistent.core.ui.MarkdownText
import uz.assistent.core.ui.PhoneAppActionExecutor
import uz.assistent.core.ui.ReminderScheduler
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.AttachmentKind
import uz.assistent.domain.model.DiscoveredModel
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.PhoneAppActionKind
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.Source
import uz.assistent.domain.model.Space
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.ToolStep

@Composable
internal fun ChatEmptyState(
    activeSpace: Space?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .padding(horizontal = 28.dp)
            .testTag("chat_empty_state"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(56.dp),
            ) {
                Image(
                    painter = painterResource(CoreR.drawable.img_ai_emblem),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                )
            }
            Text(
                activeSpace?.name ?: stringResource(CoreR.string.chat_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                activeSpace?.description?.takeIf { it.isNotBlank() }
                    ?: stringResource(CoreR.string.chat_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun UserBubble(
    text: String,
    attachments: List<Attachment>,
    onCopy: () -> Unit = {},
    onEdit: () -> Unit = {},
    onDelete: () -> Unit = {},
) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (attachments.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                attachments.forEach { att ->
                    if (att.kind == AttachmentKind.IMAGE) {
                        val bmp = remember(att.uri, att.base64Data) {
                            AttachmentReader.decodeThumbnail(context, att.uri, att.base64Data)
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = att.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)),
                            )
                        } else {
                            AttachmentBadge(att.name)
                        }
                    } else {
                        AttachmentBadge(att.name)
                    }
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(max = 560.dp),
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
        ) {
            IconButton(
                onClick = onCopy,
                modifier = Modifier.testTag("user_msg_copy_button"),
            ) {
                Icon(
                    Icons.Default.ContentCopy,
                    contentDescription = stringResource(CoreR.string.action_copy),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("user_msg_edit_button"),
            ) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = stringResource(CoreR.string.action_edit),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("user_msg_delete_button"),
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = stringResource(CoreR.string.delete),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
internal fun AttachmentBadge(name: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun AssistantMessage(
    text: String,
    sources: List<Source>,
    toolSteps: List<ToolStep>,
    related: List<String>,
    isSpeaking: Boolean,
    onSpeakToggle: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onOpenCanvas: (CanvasArtifact) -> Unit,
    onRunPhoneAction: (ToolStep) -> Unit,
    onRelated: (String) -> Unit,
    onApplyDiff: ((ToolStep, FileDiffPayload) -> Unit)? = null,
    onRejectDiff: ((ToolStep, FileDiffPayload) -> Unit)? = null,
    onRegenerate: () -> Unit = {},
    onDelete: () -> Unit = {},
    showFooterActions: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painter = painterResource(CoreR.drawable.img_ai_emblem),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape),
            )
            Text(
                stringResource(CoreR.string.assistant_name_badge),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (sources.isNotEmpty()) SourcesRow(sources)
        if (toolSteps.isNotEmpty()) ToolStepsSection(toolSteps, onRunPhoneAction, onApplyDiff, onRejectDiff)
        if (text.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.widthIn(max = 600.dp),
            ) {
                Box(Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
                    MarkdownText(text, onOpenCanvas = onOpenCanvas)
                }
            }
        }
        if (showFooterActions && (text.isNotEmpty() || toolSteps.isNotEmpty())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (text.isNotEmpty()) {
                    IconButton(onClick = onSpeakToggle) {
                        Icon(
                            if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = stringResource(if (isSpeaking) CoreR.string.action_stop_speak else CoreR.string.action_speak),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onCopy, modifier = Modifier.testTag("assistant_copy_button")) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = stringResource(CoreR.string.action_copy),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onShare, modifier = Modifier.testTag("assistant_share_button")) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = stringResource(CoreR.string.action_share),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = { onOpenCanvas(CanvasArtifact("UzAssistent Canvas", "markdown", text)) }) {
                        Icon(
                            Icons.Default.OpenInFull,
                            contentDescription = stringResource(CoreR.string.action_canvas),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                IconButton(onClick = onRegenerate, modifier = Modifier.testTag("assistant_regenerate_button")) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = stringResource(CoreR.string.action_regenerate),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("assistant_delete_button")) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(CoreR.string.delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
        if (related.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(
                    stringResource(CoreR.string.chat_related_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                related.forEachIndexed { idx, q ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { onRelated(q) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            q,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ToolStepsSection(
    steps: List<ToolStep>,
    onRunPhoneAction: (ToolStep) -> Unit,
    onApplyDiff: ((ToolStep, FileDiffPayload) -> Unit)? = null,
    onRejectDiff: ((ToolStep, FileDiffPayload) -> Unit)? = null,
) {
    val context = LocalContext.current
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }
    var pendingReminder by remember { mutableStateOf<Triple<Long, String, String>?>(null) }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val rem = pendingReminder
        pendingReminder = null
        if (granted && rem != null) {
            ReminderScheduler.ensureChannel(
                context,
                context.getString(CoreR.string.reminder_channel_name),
                context.getString(CoreR.string.reminder_channel_desc),
            )
            ReminderScheduler.schedule(context, rem.first, rem.second, rem.third)
            Toast.makeText(context, context.getString(CoreR.string.reminder_scheduled_toast), Toast.LENGTH_SHORT).show()
        } else if (!granted) {
            Toast.makeText(context, context.getString(CoreR.string.reminder_perm_denied), Toast.LENGTH_SHORT).show()
        }
    }

    val saveFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val src = pendingSaveFile
        pendingSaveFile = null
        if (uri != null && src != null && src.exists()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    src.inputStream().use { input -> input.copyTo(out) }
                }
                Toast.makeText(context, context.getString(CoreR.string.saved_file_toast), Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(CoreR.string.tools_used_title),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        steps.forEach { step ->
            when (step.actionType) {
                "GENERATED_IMAGE" -> {
                    val path = step.actionPayload.substringBefore('|')
                    val file = remember(path) { File(path) }
                    val bmp = remember(path) {
                        if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = step.inputSummary,
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                            }
                            Text(
                                step.inputSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (file.exists()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                                val ok = saveImageToGallery(context, file)
                                                if (ok) {
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(CoreR.string.saved_to_gallery),
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            } else {
                                                pendingSaveFile = file
                                                saveFileLauncher.launch(file.name)
                                            }
                                        },
                                        modifier = Modifier.testTag("save_generated_image_button"),
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(CoreR.string.action_save_gallery))
                                    }
                                    TextButton(
                                        onClick = { shareLocalFile(context, file, "image/png") },
                                        modifier = Modifier.testTag("share_generated_image_button"),
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(CoreR.string.action_share))
                                    }
                                }
                            }
                        }
                    }
                }
                "OPEN_FILE" -> {
                    val parts = step.actionPayload.split("|", limit = 2)
                    val file = remember(parts[0]) { File(parts[0]) }
                    val mime = parts.getOrElse(1) { "*/*" }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        file.name.ifBlank { step.inputSummary },
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (step.outputSummary.isNotBlank()) {
                                        Text(
                                            step.outputSummary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            if (file.exists()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(
                                        onClick = { openLocalFile(context, file, mime) },
                                        modifier = Modifier.testTag("open_created_file_button"),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(CoreR.string.action_open_file))
                                    }
                                    TextButton(
                                        onClick = {
                                            pendingSaveFile = file
                                            saveFileLauncher.launch(file.name)
                                        },
                                        modifier = Modifier.testTag("save_created_file_button"),
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(CoreR.string.action_save_file))
                                    }
                                    TextButton(
                                        onClick = { shareLocalFile(context, file, mime) },
                                        modifier = Modifier.testTag("share_created_file_button"),
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(CoreR.string.action_share))
                                    }
                                }
                            }
                        }
                    }
                }
                "SET_REMINDER" -> {
                    val parts = step.actionPayload.split("|", limit = 3)
                    val triggerAt = parts.getOrNull(0)?.toLongOrNull() ?: (System.currentTimeMillis() + 600_000L)
                    val title = parts.getOrNull(1).orEmpty().ifBlank { step.inputSummary }
                    val msg = parts.getOrElse(2) { title }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (step.outputSummary.isNotBlank()) {
                                    Text(
                                        step.outputSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        pendingReminder = Triple(triggerAt, title, msg)
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        ReminderScheduler.ensureChannel(
                                            context,
                                            context.getString(CoreR.string.reminder_channel_name),
                                            context.getString(CoreR.string.reminder_channel_desc),
                                        )
                                        ReminderScheduler.schedule(context, triggerAt, title, msg)
                                        Toast.makeText(context, context.getString(CoreR.string.reminder_scheduled_toast), Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.testTag("activate_reminder_button"),
                            ) {
                                Text(stringResource(CoreR.string.reminder_action_activate))
                            }
                        }
                    }
                }
                "APP_ACTION" -> {
                    val payload = remember(step.actionPayload) {
                        PhoneAppActionExecutor.parsePayload(step.actionPayload)
                    }
                    val appPkg = payload?.packageName.orEmpty()
                    var iconBmp by remember(appPkg) { mutableStateOf<Bitmap?>(null) }
                    LaunchedEffect(appPkg) {
                        iconBmp = if (appPkg.isNotBlank()) {
                            withContext(Dispatchers.IO) { PhoneAppActionExecutor.loadAppIcon(context, appPkg) }
                        } else {
                            null
                        }
                    }
                    val actionKind = PhoneAppActionKind.fromWire(payload?.action.orEmpty())
                    val actionLabel = stringResource(
                        when (actionKind) {
                            PhoneAppActionKind.OPEN -> CoreR.string.app_action_open
                            PhoneAppActionKind.MESSAGE -> CoreR.string.app_action_message
                            PhoneAppActionKind.SEARCH -> CoreR.string.app_action_search
                            PhoneAppActionKind.NAVIGATE -> CoreR.string.app_action_navigate
                            PhoneAppActionKind.CALL -> CoreR.string.app_action_call
                            PhoneAppActionKind.SMS -> CoreR.string.app_action_sms
                            PhoneAppActionKind.EMAIL -> CoreR.string.app_action_email
                            PhoneAppActionKind.CALENDAR -> CoreR.string.app_action_calendar
                            PhoneAppActionKind.SHARE -> CoreR.string.app_action_share
                            PhoneAppActionKind.SETTINGS -> CoreR.string.app_action_settings
                        },
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    val bmp = iconBmp
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = payload?.appLabel,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
                                        )
                                    } else {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.Apps,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${payload?.appLabel?.ifBlank { step.inputSummary } ?: step.inputSummary} • $actionLabel",
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val detail = step.outputSummary.ifBlank {
                                        listOfNotNull(
                                            payload?.target?.takeIf { it.isNotBlank() },
                                            payload?.title?.takeIf { it.isNotBlank() },
                                            payload?.text?.takeIf { it.isNotBlank() },
                                        ).joinToString(" • ")
                                    }
                                    if (detail.isNotBlank()) {
                                        Text(
                                            detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = { onRunPhoneAction(step) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("run_app_action_button"),
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(CoreR.string.app_action_run_cta))
                            }
                        }
                    }
                }
                "APPLY_FILE_DIFF" -> {
                    val parsed: FileDiffPayload? = runCatching {
                        Json.decodeFromString(FileDiffPayload.serializer(), step.actionPayload)
                    }.getOrNull()
                    if (parsed != null) {
                        DiffViewerCard(
                            filename = parsed.filename,
                            oldText = parsed.oldText,
                            newText = parsed.newText,
                            modeLabel = parsed.mode,
                            status = parsed.status ?: "pending",
                            summary = parsed.summary,
                            onApply = if (onApplyDiff != null && (parsed.status ?: "pending") == "pending") {
                                { onApplyDiff!!(step, parsed) }
                            } else null,
                            onReject = if (onRejectDiff != null && (parsed.status ?: "pending") == "pending") {
                                { onRejectDiff!!(step, parsed) }
                            } else null,
                        )
                    } else {
                        Text(step.outputSummary, style = MaterialTheme.typography.bodySmall)
                    }
                }
                else -> {
                    val isBlocked = step.actionType.equals("BLOCKED_APP", ignoreCase = true) ||
                        step.outputSummary.contains("bloklangan", ignoreCase = true)
                    val isCancelled = step.outputSummary.contains("bekor", ignoreCase = true) ||
                        step.actionType.equals("CANCELLED", ignoreCase = true)
                    val statusLabel = when {
                        isBlocked -> "bloklandi"
                        isCancelled -> "bekor qilindi"
                        else -> "bajarildi"
                    }
                    val statusColor = when {
                        isBlocked -> JarvisColors.Error
                        isCancelled -> JarvisColors.Warning
                        else -> JarvisColors.Success
                    }
                    val actionTime = remember(step) {
                        SimpleDateFormat("HH:mm", Locale.US).format(Date())
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Default.Build,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = statusColor,
                                )
                                Text(
                                    step.toolName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = statusColor.copy(alpha = 0.14f),
                                ) {
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                Text(
                                    text = actionTime,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (step.inputSummary.isNotBlank()) {
                                Text(
                                    step.inputSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (step.outputSummary.isNotBlank()) {
                                Text(
                                    step.outputSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (step.actionType.isNotEmpty() && !isBlocked) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { onRunPhoneAction(step) }) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(CoreR.string.action_run_phone))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SourcesRow(sources: List<Source>) {
    val uriHandler = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(CoreR.string.sources_title),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sources, key = { it.index }) { s ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .width(184.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { runCatching { uriHandler.openUri(s.url) } },
                ) {
                    Column(Modifier.padding(11.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    "${s.index}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                            Text(
                                s.domain,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            s.title,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ErrorCard(
    error: ChatError,
    detail: String,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val message = stringResource(
        when (error) {
            ChatError.NOT_CONFIGURED -> CoreR.string.err_not_configured
            ChatError.AUTH -> CoreR.string.err_auth
            ChatError.RATE_LIMIT -> CoreR.string.err_rate
            ChatError.NETWORK -> CoreR.string.err_network
            ChatError.BUDGET_EXCEEDED -> CoreR.string.token_budget_exceeded
            ChatError.UNKNOWN -> CoreR.string.err_unknown
        },
    )
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium)
            if (detail.isNotBlank() && error == ChatError.UNKNOWN) {
                Text(detail.take(200), style = MaterialTheme.typography.bodySmall)
            }
            if (error == ChatError.NOT_CONFIGURED || error == ChatError.AUTH || error == ChatError.RATE_LIMIT || error == ChatError.BUDGET_EXCEEDED) {
                TextButton(onClick = onOpenSettings) { Text(stringResource(CoreR.string.open_settings)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(CoreR.string.cancel)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelSwitcherSheet(
    modelProfiles: List<ModelProfile>,
    discoveredModels: List<DiscoveredModel>,
    activeModel: AiConfig,
    onSelectProfile: (String) -> Unit,
    onSelectDiscoveredModel: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(CoreR.string.model_switch_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            val chatDiscovered = remember(discoveredModels) {
                discoveredModels
                    .filter { !it.isAudioStt && !it.isAudioTts && !it.supportsImageOutput }
                    .take(12)
            }
            if (modelProfiles.isEmpty() && chatDiscovered.isEmpty()) {
                Text(
                    stringResource(CoreR.string.extra_models_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                modelProfiles.forEach { profile ->
                    val isActive = profile.baseUrl == activeModel.baseUrl && profile.model == activeModel.model
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectProfile(profile.id) }
                            .testTag("sheet_model_${profile.id}"),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    profile.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    profile.model,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (isActive) {
                                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isActive) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = stringResource(CoreR.string.model_active),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                    }
                }
                chatDiscovered.forEach { m ->
                    val isActive = m.id.equals(activeModel.model, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectDiscoveredModel(m.id) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                m.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (isActive) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = stringResource(CoreR.string.model_active),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onOpenSettings,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().testTag("sheet_open_settings_button"),
            ) {
                Text(stringResource(CoreR.string.open_settings))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TokenUsageSheet(
    usage: TokenUsageStats,
    sessionTokens: Long,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val formatter = remember { NumberFormat.getIntegerInstance(Locale.US) }
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(CoreR.string.token_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetTokenCell(
                    label = stringResource(CoreR.string.token_session_label),
                    value = formatter.format(sessionTokens),
                    modifier = Modifier.weight(1f),
                )
                SheetTokenCell(
                    label = stringResource(CoreR.string.token_last_label),
                    value = "${formatter.format(usage.lastPromptTokens)} / ${formatter.format(usage.lastCompletionTokens)}",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetTokenCell(
                    label = stringResource(CoreR.string.token_total_label),
                    value = formatter.format(usage.totalTokens),
                    modifier = Modifier.weight(1f),
                )
                SheetTokenCell(
                    label = stringResource(CoreR.string.token_requests_label),
                    value = formatter.format(usage.requestCount),
                    modifier = Modifier.weight(1f),
                )
            }
            if (usage.tokenBudget > 0L) {
                val progress = (usage.totalTokens.toFloat() / usage.tokenBudget.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                    color = if (usage.isBudgetExceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
            }
            OutlinedButton(
                onClick = onOpenSettings,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(CoreR.string.drawer_api_settings))
            }
        }
    }
}

@Composable
private fun SheetTokenCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModeAndFocusSheet(
    mode: SearchMode,
    focus: Focus,
    onSelectMode: (SearchMode) -> Unit,
    onSelectFocus: (Focus) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(CoreR.string.mode_and_focus), style = MaterialTheme.typography.titleLarge)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { onSelectMode(m) },
                        label = { Text(stringResource(m.labelRes())) },
                    )
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Focus.entries.forEach { f ->
                    FilterChip(
                        selected = focus == f,
                        onClick = { onSelectFocus(f) },
                        label = { Text(stringResource(f.labelRes())) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun EditMessageDialog(
    initialText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var draft by remember(initialText) { mutableStateOf(initialText) }
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreR.string.edit_message_title)) },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                maxLines = 6,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_message_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(draft) },
                enabled = draft.isNotBlank(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("edit_message_confirm_button"),
            ) {
                Text(stringResource(CoreR.string.edit_resend_cta))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(CoreR.string.cancel))
            }
        },
    )
}
