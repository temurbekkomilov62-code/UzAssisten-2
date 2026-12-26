package uz.assistent.feature.chat

import java.io.File
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.components.UzTopBar
import uz.assistent.core.ui.AttachmentReader
import uz.assistent.core.ui.CanvasArtifact
import uz.assistent.core.ui.CanvasArtifactSheet
import uz.assistent.core.ui.ConversationExporter
import uz.assistent.core.ui.DangerousActionSheetCard
import uz.assistent.core.ui.GoogleSpeechHelper
import uz.assistent.core.ui.HybridSpeechPlayer
import uz.assistent.core.ui.JarvisStopButton
import uz.assistent.core.ui.VoiceAudioRecorder
import uz.assistent.core.ui.copyToClipboard
import uz.assistent.core.ui.shareText
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.core.ui.theme.UzAccents
import uz.assistent.domain.hub.ArtifactExtractor
import uz.assistent.domain.hub.ExtractedArtifact
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.Role
import uz.assistent.domain.pipeline.PipelineEvent
import uz.assistent.domain.skydive.SkydiveRuntime
import uz.assistent.domain.tools.DangerousActionPolicy
import uz.assistent.domain.tools.GoogleSpeechPolicy

@Composable
fun ChatScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenVoiceCall: () -> Unit = {},
    onMicActiveChanged: (Boolean) -> Unit = {},
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activeModel by viewModel.activeModel.collectAsStateWithLifecycle()
    val modelProfiles by viewModel.modelProfiles.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val tokenUsage by viewModel.tokenUsage.collectAsStateWithLifecycle()
    val sessionTokens by viewModel.sessionTokens.collectAsStateWithLifecycle()
    val isCloudSttAvailable by viewModel.isCloudSttAvailable.collectAsStateWithLifecycle()
    val isTranscribing by viewModel.isTranscribing.collectAsStateWithLifecycle()
    val autoRunAppActions by viewModel.autoRunAppActions.collectAsStateWithLifecycle()
    val autoSpeakReplies by viewModel.autoSpeakReplies.collectAsStateWithLifecycle()
    val latestThinkingSteps by viewModel.latestThinkingSteps.collectAsStateWithLifecycle()
    val skydiveMode by SkydiveRuntime.coordinator.mode.collectAsStateWithLifecycle()
    val takeoverActive by SkydiveRuntime.coordinator.takeoverGuard.takeoverActive.collectAsStateWithLifecycle()
    val latestAutoRun by rememberUpdatedState(autoRunAppActions)
    var input by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf(viewModel.initialMode) }
    val attachments = remember { mutableStateListOf<Attachment>() }
    var canvasArtifact by remember { mutableStateOf<CanvasArtifact?>(null) }
    var extractedArtifact by remember { mutableStateOf<ExtractedArtifact?>(null) }
    var speakingMessageId by remember { mutableStateOf<Long?>(null) }
    var showModelSheet by remember { mutableStateOf(false) }
    var showModeSheet by remember { mutableStateOf(false) }
    var showTokenSheet by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var isListeningSystemSpeech by remember { mutableStateOf(false) }
    var voicePartialText by remember { mutableStateOf("") }
    var showMicRationale by remember { mutableStateOf(false) }
    var startVoiceAfterPerm by remember { mutableStateOf(false) }
    val copiedToast = stringResource(CoreR.string.copied_toast)
    val listState = rememberLazyListState()

    val cancelledToast = stringResource(CoreR.string.action_cancelled_toast)

    LaunchedEffect(Unit) {
        viewModel.liveAppActionStep.collect { step ->
            viewModel.requestPhoneAction(step)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.executeApprovedAction.collect { step ->
            executePhoneAction(context, step)
        }
    }

    val speechPlayer = remember {
        HybridSpeechPlayer(context, scope, viewModel.voiceEngine)
    }

    var wasStreaming by remember { mutableStateOf(false) }
    LaunchedEffect(state.streaming) {
        val streamingNow = state.streaming != null
        if (wasStreaming && !streamingNow && autoSpeakReplies) {
            val last = state.messages.lastOrNull { it.role == Role.ASSISTANT }
            if (last != null && last.content.isNotBlank()) {
                speakingMessageId = last.id
                speechPlayer.speak(
                    text = last.content,
                    onStart = { speakingMessageId = last.id },
                    onComplete = { if (speakingMessageId == last.id) speakingMessageId = null },
                )
            }
        }
        wasStreaming = streamingNow
    }
    val audioRecorder = remember { VoiceAudioRecorder(context) }
    val recognizer = remember {
        GoogleSpeechHelper.createSpeechRecognizer(context)
    }

    val isMicActive = isRecordingVoice || isListeningSystemSpeech
    LaunchedEffect(isMicActive) {
        onMicActiveChanged(isMicActive)
    }

    DisposableEffect(Unit) {
        onDispose {
            onMicActiveChanged(false)
            runCatching { recognizer?.destroy() }
            speechPlayer.release()
            audioRecorder.stopAndDelete()
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            startVoiceAfterPerm = true
        } else {
            startVoiceAfterPerm = false
            Toast.makeText(context, context.getString(CoreR.string.voice_mic_rationale), Toast.LENGTH_SHORT).show()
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

    fun submitSpokenTranscript(spoken: String) {
        val clean = spoken.trim()
        if (clean.isEmpty()) return
        val combined = if (input.isBlank()) clean else "$input $clean"
        viewModel.submitVoiceCommand(combined, mode, attachments.toList())
        input = ""
        attachments.clear()
    }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                submitSpokenTranscript(spoken)
            }
        }
    }

    fun startHttpSttRecording() {
        isListeningSystemSpeech = false
        voicePartialText = ""
        runCatching { recognizer?.cancel() }
        if (audioRecorder.start("chat_voice.m4a").isSuccess) {
            isRecordingVoice = true
        } else {
            scope.launch {
                delay(260L)
                if (audioRecorder.start("chat_voice.m4a").isSuccess) {
                    isRecordingVoice = true
                } else {
                    Toast.makeText(context, context.getString(CoreR.string.voice_mic_error), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun stopHttpSttAndSubmit() {
        isRecordingVoice = false
        val bytes = audioRecorder.stopAndReadBytes()
        if (bytes != null) {
            viewModel.transcribeAudio(
                audioBytes = bytes,
                onResult = { text -> submitSpokenTranscript(text) },
                onError = { err -> Toast.makeText(context, err, Toast.LENGTH_SHORT).show() },
            )
        }
    }

    fun startSystemSpeechRecognition(
        localeTag: String = GoogleSpeechPolicy.PRIMARY_STT_LOCALE,
        attemptedLocales: Set<String> = emptySet(),
    ) {
        val sr = recognizer
        if (sr == null) {
            if (isCloudSttAvailable) {
                Toast.makeText(context, context.getString(CoreR.string.voice_stt_fallback_notice), Toast.LENGTH_SHORT).show()
                startHttpSttRecording()
            } else {
                val intent = GoogleSpeechHelper.buildRecognitionIntent(localeTag = localeTag)
                runCatching { voiceLauncher.launch(intent) }.onFailure {
                    Toast.makeText(context, context.getString(CoreR.string.voice_unavailable), Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
        runCatching { sr.cancel() }
        voicePartialText = ""
        isListeningSystemSpeech = true
        val nextAttempted = attemptedLocales + localeTag
        val intent = GoogleSpeechHelper.buildRecognitionIntent(
            localeTag = localeTag,
            completeSilenceMs = 1_600L,
        )
        sr.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!text.isNullOrBlank()) voicePartialText = text
                }

                override fun onError(error: Int) {
                    isListeningSystemSpeech = false
                    voicePartialText = ""
                    when (error) {
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                            val fallbackLocale = GoogleSpeechPolicy.nextSttLocale(
                                currentLocale = localeTag,
                                attemptedLocales = nextAttempted,
                            )
                            if (fallbackLocale != null) {
                                startSystemSpeechRecognition(
                                    localeTag = fallbackLocale,
                                    attemptedLocales = nextAttempted,
                                )
                            } else if (isCloudSttAvailable) {
                                Toast.makeText(context, context.getString(CoreR.string.voice_stt_fallback_notice), Toast.LENGTH_SHORT).show()
                                scope.launch {
                                    delay(180L)
                                    startHttpSttRecording()
                                }
                            } else {
                                Toast.makeText(context, context.getString(CoreR.string.voice_unavailable), Toast.LENGTH_SHORT).show()
                            }
                        }
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> showMicRationale = true
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            Toast.makeText(context, context.getString(CoreR.string.voice_no_speech_detected), Toast.LENGTH_SHORT).show()
                        }
                        else -> {
                            if (isCloudSttAvailable) {
                                Toast.makeText(context, context.getString(CoreR.string.voice_stt_fallback_notice), Toast.LENGTH_SHORT).show()
                                scope.launch {
                                    delay(180L)
                                    startHttpSttRecording()
                                }
                            } else {
                                Toast.makeText(context, context.getString(CoreR.string.voice_unavailable), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    isListeningSystemSpeech = false
                    voicePartialText = ""
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                    if (spoken.isBlank()) {
                        Toast.makeText(context, context.getString(CoreR.string.voice_no_speech_detected), Toast.LENGTH_SHORT).show()
                    } else {
                        submitSpokenTranscript(spoken)
                    }
                }
            },
        )
        runCatching { sr.startListening(intent) }.onFailure {
            isListeningSystemSpeech = false
            voicePartialText = ""
            if (isCloudSttAvailable) {
                Toast.makeText(context, context.getString(CoreR.string.voice_stt_fallback_notice), Toast.LENGTH_SHORT).show()
                startHttpSttRecording()
            } else {
                Toast.makeText(context, context.getString(CoreR.string.voice_unavailable), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launchChatMicCapture() {
        if (isRecordingVoice) {
            stopHttpSttAndSubmit()
            return
        }
        if (isListeningSystemSpeech) {
            runCatching { recognizer?.stopListening() }
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            showMicRationale = true
            return
        }
        startSystemSpeechRecognition()
    }

    LaunchedEffect(startVoiceAfterPerm) {
        if (startVoiceAfterPerm) {
            startVoiceAfterPerm = false
            delay(220L)
            startSystemSpeechRecognition()
        }
    }

    val exportTitle = state.activeSpace?.name
        ?: state.messages.firstOrNull { it.role == Role.USER }?.content?.take(48)
        ?: stringResource(CoreR.string.chat_title)
    val exportSuccessText = stringResource(CoreR.string.export_success)
    val summaryPrompt = stringResource(CoreR.string.chat_summary_prompt)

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
        UzTopBar(
            title = state.activeSpace?.name ?: stringResource(CoreR.string.chat_title),
            onBack = onBack,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(34.dp)
                    .widthIn(max = 128.dp)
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
                        activeModel.model.substringAfterLast('/').ifBlank { stringResource(CoreR.string.model_switch_title) },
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
            Surface(
                shape = CircleShape,
                color = if (tokenUsage.isBudgetExceeded) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(34.dp)
                    .padding(end = 2.dp)
                    .clip(CircleShape)
                    .testTag("chat_token_pill")
                    .clickable { showTokenSheet = true },
            ) {
                Row(
                    Modifier.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        Icons.Default.DataUsage,
                        contentDescription = stringResource(CoreR.string.token_section_title),
                        modifier = Modifier.size(13.dp),
                        tint = if (tokenUsage.isBudgetExceeded) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        formatChatTokens(if (sessionTokens > 0L) sessionTokens else tokenUsage.totalTokens),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = if (tokenUsage.isBudgetExceeded) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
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
                    DropdownMenuItem(
                        text = { Text(stringResource(CoreR.string.chat_summary_action)) },
                        onClick = {
                            showExportMenu = false
                            viewModel.send(summaryPrompt, mode)
                        },
                        modifier = Modifier.testTag("chat_summary_item"),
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
            }
        )

        UnifiedModeRibbon(
            mode = skydiveMode,
            takeoverActive = takeoverActive,
            onSelectMode = { SkydiveRuntime.coordinator.setMode(it) },
            onResume = { SkydiveRuntime.coordinator.takeoverGuard.resumeControl() },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )

        val lastAssistantId = state.messages.lastOrNull { it.role == Role.ASSISTANT }?.id
        if (state.messages.isEmpty() && state.streaming == null && state.error == null) {
            ChatEmptyState(
                activeSpace = state.activeSpace,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                items(state.messages, key = { it.id }) { msg ->
                    if (msg.role == Role.USER) {
                        UserBubble(
                            text = msg.content,
                            attachments = msg.attachments,
                            onCopy = {
                                copyToClipboard(context, msg.content)
                                Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                            },
                            onEdit = { editingMessage = msg.id to msg.content },
                            onDelete = { viewModel.deleteMessage(msg.id) },
                        )
                    } else {
                        val messageArtifacts = remember(msg.id, msg.content) {
                            ArtifactExtractor.extract(msg.content)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (msg.id == lastAssistantId && state.streaming == null && latestThinkingSteps.isNotEmpty()) {
                                UnifiedThinkingBlock(
                                    steps = latestThinkingSteps,
                                    isStreaming = false,
                                )
                            }
                            if (msg.taskSteps.isNotEmpty()) {
                                TaskProgressCard(steps = msg.taskSteps)
                            }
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
                                onCopy = {
                                    copyToClipboard(context, msg.content)
                                    Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                                },
                                onShare = { shareText(context, "UzAssistent", msg.content) },
                                onOpenCanvas = { canvasArtifact = it },
                                onRunPhoneAction = { step -> viewModel.requestPhoneAction(step) },
                                onApplyDiff = { step, diff ->
                                    val dir = File(context.filesDir, "generated_files").apply { mkdirs() }
                                    val safeName = diff.filename.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "fayl.txt" }
                                    val outFile = File(dir, "${System.currentTimeMillis()}_$safeName")
                                    outFile.writeText(diff.newText, Charsets.UTF_8)
                                    val summary = "\"${diff.filename}\" fayli tahrirlandi (${outFile.length()} bayt)."
                                    viewModel.applyDiffStep(msg.id, step, diff, summary)
                                },
                                onRejectDiff = { step, diff ->
                                    viewModel.rejectDiffStep(msg.id, step, diff)
                                },
                                onRelated = { viewModel.send(it, mode) },
                                onRegenerate = { viewModel.regenerateFromAssistant(msg.id, mode) },
                                onDelete = { viewModel.deleteMessage(msg.id) },
                            )
                            messageArtifacts.forEach { artifact ->
                                ArtifactPreviewCard(
                                    artifact = artifact,
                                    onOpen = { extractedArtifact = it },
                                )
                            }
                        }
                    }
                }
                state.streaming?.let { s ->
                    item(key = "streaming") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (s.thinkingSteps.isNotEmpty()) {
                                UnifiedThinkingBlock(
                                    steps = s.thinkingSteps,
                                    isStreaming = true,
                                    initiallyExpanded = true,
                                )
                            }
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
                                onRunPhoneAction = { viewModel.requestPhoneAction(it) },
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

        if (isMicActive || isTranscribing) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .testTag("chat_voice_status_banner"),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isTranscribing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(stringResource(CoreR.string.stt_transcribing), style = MaterialTheme.typography.labelMedium)
                    } else if (isRecordingVoice) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "${stringResource(CoreR.string.voice_state_listening)} (${stringResource(CoreR.string.stt_tap_finish)})",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            if (voicePartialText.isBlank()) {
                                stringResource(CoreR.string.voice_state_listening)
                            } else {
                                "${stringResource(CoreR.string.voice_state_listening)} $voicePartialText"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (state.streaming != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                JarvisStopButton(
                    label = stringResource(CoreR.string.jarvis_stop_label),
                    onClick = viewModel::stop,
                    testTag = "chat_floating_stop_button",
                )
            }
        }

        // Mini app'dagi uch rangli (tri-border) kiritish kapsulasi
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.25.dp, UzAccents.triBorderBrush()),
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
                        Box {
                            IconButton(
                                onClick = { showAttachMenu = true },
                                modifier = Modifier.testTag("chat_attach_menu_button"),
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = stringResource(CoreR.string.action_attach_menu),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = showAttachMenu,
                                onDismissRequest = { showAttachMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(CoreR.string.action_attach_image)) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Image,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        showAttachMenu = false
                                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    modifier = Modifier.testTag("chat_attach_image"),
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(CoreR.string.action_attach_file)) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.AttachFile,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        showAttachMenu = false
                                        filePicker.launch(arrayOf("*/*"))
                                    },
                                    modifier = Modifier.testTag("chat_attach_file"),
                                )
                            }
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
                                    stringResource(mode.labelRes()),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { launchChatMicCapture() },
                            enabled = !isTranscribing,
                            modifier = Modifier.testTag("chat_voice_button"),
                        ) {
                            Icon(
                                if (isMicActive) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = stringResource(CoreR.string.action_voice_input),
                                tint = if (isMicActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (state.streaming != null) {
                            Surface(
                                shape = CircleShape,
                                color = JarvisColors.StopMuted,
                                border = BorderStroke(1.dp, JarvisColors.StopMutedBorder),
                                modifier = Modifier.size(48.dp),
                            ) {
                                IconButton(
                                    onClick = viewModel::stop,
                                    modifier = Modifier.size(48.dp).testTag("chat_stop_button"),
                                ) {
                                    Icon(
                                        Icons.Default.Stop,
                                        contentDescription = stringResource(CoreR.string.chat_stop),
                                        tint = JarvisColors.StopMutedText,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        } else {
                            val canSend = input.isNotBlank() || attachments.isNotEmpty()
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (canSend) {
                                            Modifier
                                                .background(
                                                    Brush.linearGradient(listOf(UzAccents.Copper, UzAccents.Violet)),
                                                    CircleShape,
                                                )
                                                .border(1.dp, UzAccents.triBorderBrush(), CircleShape)
                                        } else {
                                            Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                IconButton(
                                    onClick = {
                                        viewModel.send(input, mode, attachments.toList())
                                        input = ""
                                        attachments.clear()
                                    },
                                    enabled = canSend,
                                    modifier = Modifier.size(38.dp).testTag("chat_send_button"),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Send,
                                        contentDescription = stringResource(CoreR.string.home_send),
                                        tint = if (canSend) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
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

    extractedArtifact?.let { artifact ->
        UnifiedArtifactSheet(artifact = artifact, onDismiss = { extractedArtifact = null })
    }

    if (showModelSheet) {
        ModelSwitcherSheet(
            modelProfiles = modelProfiles,
            discoveredModels = capabilities.models,
            activeModel = activeModel,
            onSelectProfile = {
                viewModel.selectModelProfile(it)
                showModelSheet = false
            },
            onSelectDiscoveredModel = {
                viewModel.selectDiscoveredModel(it)
                showModelSheet = false
            },
            onOpenSettings = {
                showModelSheet = false
                onOpenSettings()
            },
            onDismiss = { showModelSheet = false },
        )
    }

    if (showTokenSheet) {
        TokenUsageSheet(
            usage = tokenUsage,
            sessionTokens = sessionTokens,
            onOpenSettings = {
                showTokenSheet = false
                onOpenSettings()
            },
            onDismiss = { showTokenSheet = false },
        )
    }

    if (showModeSheet) {
        ModeAndFocusSheet(
            mode = mode,
            focus = state.focus,
            onSelectMode = { mode = it },
            onSelectFocus = viewModel::setFocus,
            onDismiss = { showModeSheet = false },
        )
    }

    editingMessage?.let { (msgId, oldText) ->
        EditMessageDialog(
            initialText = oldText,
            onDismiss = { editingMessage = null },
            onConfirm = { updated ->
                editingMessage = null
                viewModel.editUserMessageAndResend(msgId, updated, mode)
            },
        )
    }

    state.pendingDangerousAction?.let { step ->
        val promptDetails = DangerousActionPolicy.formatConfirmationPrompt(step)
        val promptTitle = stringResource(
            if (DangerousActionPolicy.isCallAction(step)) {
                CoreR.string.confirm_call_title
            } else {
                CoreR.string.confirm_dangerous_title
            },
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            DangerousActionSheetCard(
                title = promptTitle,
                message = promptDetails,
                yesLabel = stringResource(CoreR.string.confirm_yes),
                noLabel = stringResource(CoreR.string.confirm_no),
                timeoutSeconds = (DangerousActionPolicy.CONFIRM_TIMEOUT_MS / 1_000L).toInt(),
                yesTestTag = "confirm_dangerous_yes",
                noTestTag = "confirm_dangerous_no",
                onConfirm = { viewModel.confirmDangerousAction(step) },
                onDismiss = {
                    viewModel.dismissDangerousAction(step)
                    Toast.makeText(context, cancelledToast, Toast.LENGTH_SHORT).show()
                },
            )
        }
    }

    if (showMicRationale) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showMicRationale = false },
            title = { Text(stringResource(CoreR.string.action_voice_input)) },
            text = { Text(stringResource(CoreR.string.voice_mic_rationale)) },
            confirmButton = {
                Button(
                    onClick = {
                        showMicRationale = false
                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("chat_mic_rationale_allow"),
                ) {
                    Text(stringResource(CoreR.string.voice_perm_grant))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showMicRationale = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }
}

private fun formatChatTokens(tokens: Long): String = when {
    tokens >= 1_000_000L -> String.format(java.util.Locale.US, "%.1fM", tokens / 1_000_000f)
    tokens >= 1_000L -> String.format(java.util.Locale.US, "%.1fK", tokens / 1_000f)
    else -> tokens.toString()
}
