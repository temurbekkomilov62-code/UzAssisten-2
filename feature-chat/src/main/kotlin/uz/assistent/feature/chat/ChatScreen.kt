package uz.assistent.feature.chat

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.AlarmClock
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.AttachmentReader
import uz.assistent.core.ui.CanvasArtifact
import uz.assistent.core.ui.CanvasArtifactSheet
import uz.assistent.core.ui.ConversationExporter
import uz.assistent.core.ui.HybridSpeechPlayer
import uz.assistent.core.ui.MarkdownText
import uz.assistent.core.ui.ReminderScheduler
import uz.assistent.core.ui.VoiceAudioRecorder
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.core.ui.copyToClipboard
import uz.assistent.core.ui.shareText
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.AttachmentKind
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.Source
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.pipeline.PipelineEvent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenVoiceCall: () -> Unit = {},
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activeModel by viewModel.activeModel.collectAsStateWithLifecycle()
    val modelProfiles by viewModel.modelProfiles.collectAsStateWithLifecycle()
    val isCloudSttAvailable by viewModel.isCloudSttAvailable.collectAsStateWithLifecycle()
    val isTranscribing by viewModel.isTranscribing.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf(SearchMode.QUICK) }
    val attachments = remember { mutableStateListOf<Attachment>() }
    var canvasArtifact by remember { mutableStateOf<CanvasArtifact?>(null) }
    var speakingMessageId by remember { mutableStateOf<Long?>(null) }
    var showModelSheet by remember { mutableStateOf(false) }
    var showModeSheet by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val speechPlayer = remember {
        HybridSpeechPlayer(context, scope, viewModel.voiceEngine)
    }
    val audioRecorder = remember { VoiceAudioRecorder(context) }

    DisposableEffect(Unit) {
        onDispose {
            speechPlayer.release()
            audioRecorder.stopAndDelete()
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && isCloudSttAvailable && !isRecordingVoice) {
            if (audioRecorder.start("chat_voice.m4a").isSuccess) {
                isRecordingVoice = true
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val item = withContext(Dispatchers.IO) { AttachmentReader.fromImageUri(context, uri) }
                if (item != null) attachments += item
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val item = withContext(Dispatchers.IO) { AttachmentReader.fromDocumentUri(context, uri) }
                if (item != null) attachments += item
            }
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                input = if (input.isBlank()) spoken else "$input $spoken"
            }
        }
    }

    val exportTitle = state.activeSpace?.name
        ?: state.messages.firstOrNull { it.role == Role.USER }?.content?.take(48)
        ?: stringResource(CoreR.string.chat_title)
    val exportSuccessText = stringResource(CoreR.string.export_success)

    val exportMdLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(ConversationExporter.toMarkdown(exportTitle, state.messages).toByteArray(Charsets.UTF_8))
                        } ?: error("OutputStream null")
                    }.isSuccess
                }
                if (ok) {
                    Toast.makeText(context, exportSuccessText, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            ConversationExporter.writePdf(out, exportTitle, state.messages)
                        } ?: error("OutputStream null")
                    }.isSuccess
                }
                if (ok) {
                    Toast.makeText(context, exportSuccessText, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val itemCount = state.messages.size + (if (state.streaming != null) 1 else 0) + (if (state.error != null) 1 else 0)
    LaunchedEffect(itemCount, state.streaming?.text) {
        if (itemCount > 0) listState.animateScrollToItem(itemCount - 1)
    }

    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Minimalist Translucent Header
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(CoreR.string.back))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    state.activeSpace?.name ?: stringResource(CoreR.string.chat_title),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(34.dp)
                    .widthIn(max = 152.dp)
                    .padding(end = 4.dp)
                    .clip(CircleShape)
                    .testTag("chat_model_switcher")
                    .clickable { showModelSheet = true },
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        activeModel.model.ifBlank { stringResource(CoreR.string.model_switch_title) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        Icons.Default.ExpandMore,
                        contentDescription = stringResource(CoreR.string.model_switch_title),
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { showExportMenu = true },
                    enabled = state.messages.isNotEmpty(),
                    modifier = Modifier.testTag("chat_export_button"),
                ) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = stringResource(CoreR.string.export_chat),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = showExportMenu,
                    onDismissRequest = { showExportMenu = false },
                ) {
                    val safeSlug = exportTitle
                        .lowercase()
                        .replace(Regex("[^a-z0-9]+"), "_")
                        .trim('_')
                        .take(32)
                        .ifBlank { "uzassistent_chat" }
                    DropdownMenuItem(
                        text = { Text(stringResource(CoreR.string.export_markdown)) },
                        onClick = {
                            showExportMenu = false
                            exportMdLauncher.launch("$safeSlug.md")
                        },
                        modifier = Modifier.testTag("export_markdown_item"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(CoreR.string.export_pdf)) },
                        onClick = {
                            showExportMenu = false
                            exportPdfLauncher.launch("$safeSlug.pdf")
                        },
                        modifier = Modifier.testTag("export_pdf_item"),
                    )
                }
            }
            IconButton(onClick = onOpenVoiceCall, modifier = Modifier.testTag("chat_live_voice_button")) {
                Icon(
                    Icons.Default.GraphicEq,
                    contentDescription = stringResource(CoreR.string.voice_call_button),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        val lastAssistantId = state.messages.lastOrNull { it.role == Role.ASSISTANT }?.id
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(state.messages, key = { it.id }) { msg ->
                if (msg.role == Role.USER) {
                    UserBubble(msg.content, msg.attachments)
                } else {
                    AssistantMessage(
                        text = msg.content,
                        sources = msg.sources,
                        toolSteps = msg.toolSteps,
                        related = if (msg.id == lastAssistantId && state.streaming == null) msg.related else emptyList(),
                        isSpeaking = speakingMessageId == msg.id,
                        onSpeakToggle = {
                            if (speakingMessageId == msg.id) {
                                speechPlayer.stop()
                                speakingMessageId = null
                            } else {
                                speechPlayer.speak(
                                    text = msg.content,
                                    onStart = { speakingMessageId = msg.id },
                                    onComplete = {
                                        if (speakingMessageId == msg.id) speakingMessageId = null
                                    },
                                )
                            }
                        },
                        onCopy = { copyToClipboard(context, msg.content) },
                        onShare = { shareText(context, "UzAssistent", msg.content) },
                        onOpenCanvas = { canvasArtifact = it },
                        onRunPhoneAction = { step -> executePhoneAction(context, step) },
                        onRelated = { viewModel.send(it, mode) },
                    )
                }
            }
            state.streaming?.let { s ->
                item(key = "streaming") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val stepRes = when (s.step) {
                            PipelineEvent.Step.USING_TOOLS -> CoreR.string.step_using_tools
                            PipelineEvent.Step.REFORMULATING -> CoreR.string.step_reformulating
                            PipelineEvent.Step.SEARCHING -> CoreR.string.step_searching
                            PipelineEvent.Step.ANSWERING -> CoreR.string.step_answering
                            null -> null
                        }
                        if (s.text.isEmpty() && stepRes != null) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Text(
                                        stringResource(stepRes),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        AssistantMessage(
                            text = s.text,
                            sources = s.sources,
                            toolSteps = s.toolSteps,
                            related = emptyList(),
                            isSpeaking = false,
                            onSpeakToggle = {},
                            onCopy = {},
                            onShare = {},
                            onOpenCanvas = { canvasArtifact = it },
                            onRunPhoneAction = { executePhoneAction(context, it) },
                            onRelated = {},
                            showFooterActions = false,
                        )
                    }
                }
            }
            state.error?.let { err ->
                item(key = "error") {
                    ErrorCard(err, state.errorDetail, onOpenSettings, viewModel::dismissError)
                }
            }
        }

        if (attachments.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                attachments.forEach { att ->
                    InputChip(
                        selected = true,
                        onClick = { attachments.remove(att) },
                        label = { Text(att.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = { Icon(Icons.Default.Close, contentDescription = stringResource(CoreR.string.delete), modifier = Modifier.size(16.dp)) },
                    )
                }
            }
        }

        if (isRecordingVoice || isTranscribing) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isTranscribing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(stringResource(CoreR.string.stt_transcribing), style = MaterialTheme.typography.labelMedium)
                    } else {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(CoreR.string.stt_recording), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Single-Piece Floating Capsule Input Bar
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                ) {
                    if (input.isEmpty()) {
                        Text(
                            stringResource(CoreR.string.chat_input_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        )
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_input_field"),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.testTag("chat_attach_image"),
                        ) {
                            Icon(
                                Icons.Default.Image,
                                contentDescription = stringResource(CoreR.string.action_attach_image),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.testTag("chat_attach_file"),
                        ) {
                            Icon(
                                Icons.Default.AttachFile,
                                contentDescription = stringResource(CoreR.string.action_attach_file),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(34.dp)
                                .clip(CircleShape)
                                .clickable { showModeSheet = true },
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    stringResource(
                                        when (mode) {
                                            SearchMode.QUICK -> CoreR.string.mode_quick
                                            SearchMode.PRO -> CoreR.string.mode_pro
                                            SearchMode.DEEP -> CoreR.string.mode_deep
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (isCloudSttAvailable) {
                                    if (isRecordingVoice) {
                                        isRecordingVoice = false
                                        val bytes = audioRecorder.stopAndReadBytes()
                                        if (bytes != null) {
                                            viewModel.transcribeAudio(
                                                audioBytes = bytes,
                                                onResult = { text ->
                                                    input = if (input.isBlank()) text else "$input $text"
                                                },
                                                onError = { err ->
                                                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                                },
                                            )
                                        }
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO,
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        } else if (audioRecorder.start("chat_voice.m4a").isSuccess) {
                                            isRecordingVoice = true
                                        }
                                    }
                                } else {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    }
                                    runCatching { voiceLauncher.launch(intent) }.onFailure {
                                        Toast.makeText(context, context.getString(CoreR.string.voice_unavailable), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isTranscribing,
                            modifier = Modifier.testTag("chat_voice_button"),
                        ) {
                            Icon(
                                if (isRecordingVoice) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = stringResource(CoreR.string.action_voice_input),
                                tint = if (isRecordingVoice) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (state.streaming != null) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer,
                            ) {
                                IconButton(onClick = viewModel::stop, modifier = Modifier.testTag("chat_stop_button")) {
                                    Icon(
                                        Icons.Default.Stop,
                                        contentDescription = stringResource(CoreR.string.chat_stop),
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                        } else {
                            val canSend = input.isNotBlank() || attachments.isNotEmpty()
                            Surface(
                                shape = CircleShape,
                                color = if (canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                            ) {
                                IconButton(
                                    onClick = {
                                        viewModel.send(input, mode, attachments.toList())
                                        input = ""
                                        attachments.clear()
                                    },
                                    enabled = canSend,
                                    modifier = Modifier.testTag("chat_send_button"),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Send,
                                        contentDescription = stringResource(CoreR.string.home_send),
                                        tint = if (canSend) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    canvasArtifact?.let { artifact ->
        CanvasArtifactSheet(artifact = artifact, onDismiss = { canvasArtifact = null })
    }

    if (showModelSheet) {
        ModalBottomSheet(onDismissRequest = { showModelSheet = false }) {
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
                )
                if (modelProfiles.isEmpty()) {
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
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.selectModelProfile(profile.id)
                                    showModelSheet = false
                                }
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
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        profile.model,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (profile.isFallback) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                    ) {
                                        Text(
                                            stringResource(CoreR.string.model_fallback_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                if (isActive) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = stringResource(CoreR.string.model_active),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        showModelSheet = false
                        onOpenSettings()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("sheet_open_settings_button"),
                ) {
                    Text(stringResource(CoreR.string.open_settings))
                }
            }
        }
    }

    if (showModeSheet) {
        ModalBottomSheet(onDismissRequest = { showModeSheet = false }) {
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
                            onClick = { mode = m },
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
                            selected = state.focus == f,
                            onClick = { viewModel.setFocus(f) },
                            label = { Text(stringResource(f.labelRes())) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UserBubble(text: String, attachments: List<Attachment>) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (attachments.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                attachments.forEach { att ->
                    if (att.kind == AttachmentKind.IMAGE) {
                        val bmp = remember(att.uri) { AttachmentReader.decodeThumbnail(context, att.uri) }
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
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 4.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
            modifier = Modifier.widthIn(max = 560.dp),
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
            )
        }
    }
}

@Composable
private fun AttachmentBadge(name: String) {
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
private fun AssistantMessage(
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
    showFooterActions: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painter = painterResource(CoreR.drawable.img_ai_emblem),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape),
            )
            Text(
                stringResource(CoreR.string.assistant_name_badge),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (toolSteps.isNotEmpty()) ToolStepsSection(toolSteps, onRunPhoneAction)
        if (sources.isNotEmpty()) SourcesRow(sources)
        if (text.isNotEmpty()) MarkdownText(text, onOpenCanvas = onOpenCanvas)
        if (showFooterActions && text.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onSpeakToggle) {
                    Icon(
                        if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(if (isSpeaking) CoreR.string.action_stop_speak else CoreR.string.action_speak),
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Default.ContentCopy, contentDescription = stringResource(CoreR.string.action_copy), modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Default.Share, contentDescription = stringResource(CoreR.string.action_share), modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { onOpenCanvas(CanvasArtifact("UzAssistent Canvas", "markdown", text)) }) {
                    Icon(Icons.Default.OpenInFull, contentDescription = stringResource(CoreR.string.action_canvas), modifier = Modifier.size(20.dp))
                }
            }
        }
        related.forEach { q ->
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable { onRelated(q) },
            ) {
                Text(
                    q,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun ToolStepsSection(
    steps: List<ToolStep>,
    onRunPhoneAction: (ToolStep) -> Unit,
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
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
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
                                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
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
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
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
                else -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${step.toolName}: ${step.inputSummary}",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (step.outputSummary.isNotBlank()) {
                                    Text(
                                        step.outputSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (step.actionType.isNotEmpty()) {
                                TextButton(onClick = { onRunPhoneAction(step) }) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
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

private fun fileProviderUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

private fun openLocalFile(context: Context, file: File, mimeType: String) {
    runCatching {
        val uri = fileProviderUri(context, file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, file.name))
    }.onFailure {
        Toast.makeText(context, context.getString(CoreR.string.file_open_error), Toast.LENGTH_SHORT).show()
    }
}

private fun shareLocalFile(context: Context, file: File, mimeType: String) {
    runCatching {
        val uri = fileProviderUri(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, file.name))
    }
}

private fun saveImageToGallery(context: Context, file: File): Boolean = runCatching {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/UzAssistent")
        }
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    context.contentResolver.openOutputStream(uri)?.use { out ->
        file.inputStream().use { input -> input.copyTo(out) }
    }
    true
}.getOrDefault(false)

@Composable
private fun SourcesRow(sources: List<Source>) {
    val uriHandler = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(CoreR.string.sources_title),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sources, key = { it.index }) { s ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .width(188.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { runCatching { uriHandler.openUri(s.url) } },
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "[${s.index}] ${s.domain}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            s.title,
                            style = MaterialTheme.typography.bodySmall,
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
private fun ErrorCard(error: ChatError, detail: String, onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    val message = stringResource(
        when (error) {
            ChatError.NOT_CONFIGURED -> CoreR.string.err_not_configured
            ChatError.AUTH -> CoreR.string.err_auth
            ChatError.RATE_LIMIT -> CoreR.string.err_rate
            ChatError.NETWORK -> CoreR.string.err_network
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
            if (error == ChatError.NOT_CONFIGURED || error == ChatError.AUTH) {
                TextButton(onClick = onOpenSettings) { Text(stringResource(CoreR.string.open_settings)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(CoreR.string.cancel)) }
            }
        }
    }
}

private fun executePhoneAction(context: Context, step: ToolStep) {
    runCatching {
        when (step.actionType) {
            "SET_ALARM" -> {
                val (hm, label) = step.actionPayload.split("|", limit = 2).let {
                    it.getOrElse(0) { "7:0" } to it.getOrElse(1) { "UzAssistent" }
                }
                val parts = hm.split(":")
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, parts.getOrNull(0)?.toIntOrNull() ?: 7)
                    putExtra(AlarmClock.EXTRA_MINUTES, parts.getOrNull(1)?.toIntOrNull() ?: 0)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                }
                context.startActivity(intent)
            }
            "SET_TIMER" -> {
                val parts = step.actionPayload.split("|", limit = 2)
                val seconds = parts.getOrNull(0)?.toIntOrNull() ?: 60
                val label = parts.getOrNull(1) ?: "UzAssistent"
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                }
                context.startActivity(intent)
            }
            "OPEN_URL" -> {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(step.actionPayload)))
            }
            "COMPOSE_EMAIL" -> {
                val parts = step.actionPayload.split("|", limit = 3)
                val intent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:")
                    if (!parts.getOrNull(0).isNullOrBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(parts[0]))
                    if (!parts.getOrNull(1).isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, parts[1])
                    if (!parts.getOrNull(2).isNullOrBlank()) putExtra(Intent.EXTRA_TEXT, parts[2])
                }
                context.startActivity(intent)
            }
            "OPEN_APP" -> {
                val launch = context.packageManager.getLaunchIntentForPackage(step.actionPayload)
                if (launch != null) context.startActivity(launch)
            }
            "SHARE_TEXT" -> {
                shareText(context, "UzAssistent", step.actionPayload)
            }
        }
    }
}

private fun SearchMode.labelRes(): Int = when (this) {
    SearchMode.QUICK -> CoreR.string.mode_quick
    SearchMode.PRO -> CoreR.string.mode_pro
    SearchMode.DEEP -> CoreR.string.mode_deep
}

private fun Focus.labelRes(): Int = when (this) {
    Focus.ALL -> CoreR.string.focus_all
    Focus.ACADEMIC -> CoreR.string.focus_academic
    Focus.NEWS -> CoreR.string.focus_news
    Focus.FINANCE -> CoreR.string.focus_finance
    Focus.VIDEO -> CoreR.string.focus_video
    Focus.SOCIAL -> CoreR.string.focus_social
}
