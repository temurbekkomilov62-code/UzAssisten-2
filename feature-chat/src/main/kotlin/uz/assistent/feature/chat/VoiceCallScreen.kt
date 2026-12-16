package uz.assistent.feature.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.HybridSpeechPlayer
import uz.assistent.core.ui.VoiceAudioRecorder
import uz.assistent.domain.model.TtsProviderType

@Composable
fun VoiceCallScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VoiceCallViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showCloneStudio by remember { mutableStateOf(false) }
    var showLangMenu by remember { mutableStateOf(false) }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted
    }

    val speechPlayer = remember {
        HybridSpeechPlayer(context, scope, viewModel.voiceEngine)
    }
    val audioRecorder = remember { VoiceAudioRecorder(context) }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }

    fun startListening() {
        if (!hasMicPermission) {
            permLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        speechPlayer.stop()
        val currentState = viewModel.state.value
        if (currentState.useCloudStt && currentState.isCloudSttAvailable) {
            if (audioRecorder.start("call_voice.m4a").isSuccess) {
                viewModel.setError(null)
                viewModel.setPhase(VoicePhase.LISTENING)
            } else {
                viewModel.setError(context.getString(CoreR.string.voice_mic_error))
            }
            return
        }
        val sr = recognizer
        if (sr == null) {
            viewModel.setError(context.getString(CoreR.string.voice_unavailable))
            return
        }
        viewModel.setPhase(VoicePhase.LISTENING)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, state.speechLocaleTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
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
                    if (!text.isNullOrBlank()) viewModel.setPartialTranscript(text)
                }

                override fun onError(error: Int) {
                    if (state.phase == VoicePhase.LISTENING) {
                        viewModel.setPhase(VoicePhase.IDLE)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (spoken.isBlank()) {
                        viewModel.setPhase(VoicePhase.IDLE)
                        return
                    }
                    viewModel.submitSpokenQuery(spoken) { reply ->
                        speechPlayer.speak(
                            text = reply,
                            onStart = { viewModel.setPhase(VoicePhase.SPEAKING) },
                            onComplete = {
                                if (viewModel.state.value.handsFree) {
                                    startListening()
                                } else {
                                    viewModel.setPhase(VoicePhase.IDLE)
                                }
                            },
                        )
                    }
                }
            },
        )
        runCatching { sr.startListening(intent) }.onFailure {
            viewModel.setPhase(VoicePhase.IDLE)
            viewModel.setError(it.message)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recognizer?.destroy() }
            audioRecorder.stopAndDelete()
            speechPlayer.release()
        }
    }

    val primaryGlow = MaterialTheme.colorScheme.primary
    val tertiaryGlow = MaterialTheme.colorScheme.tertiary

    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .drawBehind {
                val glowAlpha = if (state.phase == VoicePhase.IDLE) 0.16f else 0.28f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryGlow.copy(alpha = glowAlpha), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.44f),
                        radius = size.maxDimension * 0.50f,
                    ),
                    radius = size.maxDimension * 0.50f,
                    center = Offset(size.width * 0.5f, size.height * 0.44f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tertiaryGlow.copy(alpha = 0.08f), Color.Transparent),
                        center = Offset(size.width * 0.2f, size.height * 0.18f),
                        radius = size.maxDimension * 0.32f,
                    ),
                    radius = size.maxDimension * 0.32f,
                    center = Offset(size.width * 0.2f, size.height * 0.18f),
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Minimalist Header
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("voice_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(CoreR.string.back))
                }
                Text(
                    stringResource(CoreR.string.voice_call_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Row {
                    IconButton(onClick = { showCloneStudio = true }, modifier = Modifier.testTag("voice_clone_studio_button")) {
                        Icon(
                            Icons.Default.RecordVoiceOver,
                            contentDescription = stringResource(CoreR.string.voice_clone_studio),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = stringResource(CoreR.string.settings),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Single Sleek Control Strip (Language Dropdown Pill + Whisper/System Segmented Toggle)
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val locales = listOf("uz-UZ" to "O'zbek", "ru-RU" to "Русский", "en-US" to "English")
                val activeLocaleLabel = locales.firstOrNull { it.first == state.speechLocaleTag }?.second ?: "O'zbek"
                Box {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
                            .clip(CircleShape)
                            .clickable { showLangMenu = true },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                Icons.Default.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(activeLocaleLabel, style = MaterialTheme.typography.labelMedium)
                            Icon(Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                    }
                    DropdownMenu(expanded = showLangMenu, onDismissRequest = { showLangMenu = false }) {
                        locales.forEach { (tag, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    viewModel.setSpeechLocale(tag)
                                    showLangMenu = false
                                },
                            )
                        }
                    }
                }

                if (state.isCloudSttAvailable) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            Modifier.padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (state.useCloudStt) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .testTag("voice_stt_whisper_chip")
                                    .clickable { viewModel.setUseCloudStt(true) },
                            ) {
                                Box(Modifier.padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        stringResource(CoreR.string.stt_chip_whisper),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (state.useCloudStt) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (!state.useCloudStt) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .testTag("voice_stt_system_chip")
                                    .clickable { viewModel.setUseCloudStt(false) },
                            ) {
                                Box(Modifier.padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        stringResource(CoreR.string.stt_chip_system),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (!state.useCloudStt) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            val voiceBadge = when {
                state.activeVoice.provider == TtsProviderType.ELEVENLABS && state.activeVoice.clonedVoiceName.isNotBlank() ->
                    stringResource(CoreR.string.voice_badge_cloned, state.activeVoice.clonedVoiceName)
                state.activeVoice.isCloudReady ->
                    stringResource(CoreR.string.voice_badge_neural, state.activeVoice.provider.name)
                state.activeVoice.provider == TtsProviderType.AUTO ->
                    stringResource(CoreR.string.voice_badge_auto)
                else -> stringResource(CoreR.string.voice_badge_system)
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.8f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(32.dp)
                    .clip(CircleShape)
                    .clickable { showCloneStudio = true },
            ) {
                Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text(
                        voiceBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            VoiceOrb(
                phase = state.phase,
                onClick = {
                    when (state.phase) {
                        VoicePhase.IDLE -> startListening()
                        VoicePhase.LISTENING -> {
                            if (state.useCloudStt && state.isCloudSttAvailable) {
                                val bytes = audioRecorder.stopAndReadBytes()
                                if (bytes != null) {
                                    viewModel.transcribeAndSubmit(bytes) { reply ->
                                        speechPlayer.speak(
                                            text = reply,
                                            onStart = { viewModel.setPhase(VoicePhase.SPEAKING) },
                                            onComplete = {
                                                if (viewModel.state.value.handsFree) {
                                                    startListening()
                                                } else {
                                                    viewModel.setPhase(VoicePhase.IDLE)
                                                }
                                            },
                                        )
                                    }
                                } else {
                                    viewModel.setPhase(VoicePhase.IDLE)
                                }
                            } else {
                                runCatching { recognizer?.stopListening() }
                            }
                        }
                        VoicePhase.THINKING -> viewModel.stopGeneration()
                        VoicePhase.SPEAKING -> {
                            speechPlayer.stop()
                            startListening()
                        }
                    }
                },
            )

            Spacer(Modifier.height(16.dp))
            val statusText = when {
                state.isTranscribing -> stringResource(CoreR.string.stt_transcribing)
                state.phase == VoicePhase.LISTENING && state.useCloudStt -> stringResource(CoreR.string.stt_tap_finish)
                state.phase == VoicePhase.IDLE -> stringResource(CoreR.string.voice_state_idle)
                state.phase == VoicePhase.LISTENING -> stringResource(CoreR.string.voice_state_listening)
                state.phase == VoicePhase.THINKING -> stringResource(CoreR.string.voice_state_thinking)
                else -> stringResource(CoreR.string.voice_state_speaking)
            }
            Text(
                statusText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )

            if (!hasMicPermission) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(CoreR.string.voice_perm_needed), textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { permLauncher.launch(Manifest.permission.RECORD_AUDIO) }) {
                            Text(stringResource(CoreR.string.voice_perm_grant))
                        }
                    }
                }
            }

            state.error?.let { err ->
                Spacer(Modifier.height(8.dp))
                Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }

            Spacer(Modifier.height(16.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.userTranscript.isNotBlank()) {
                    Text(
                        state.userTranscript,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.assistantReply.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            state.assistantReply,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.weight(0.4f))

            // Minimalist Bottom Capsule Bar
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Switch(checked = state.handsFree, onCheckedChange = viewModel::setHandsFree)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(CoreR.string.voice_handsfree),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(38.dp)
                            .clip(CircleShape)
                            .clickable { showCloneStudio = true },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Default.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                stringResource(CoreR.string.voice_clone_chip),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCloneStudio) {
        VoiceCloneStudioSheet(
            hasMicPermission = hasMicPermission,
            isCloning = state.isCloning,
            cloneMessage = state.cloneMessage,
            onRequestMic = { permLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            onClone = { name, bytes, fileName -> viewModel.cloneVoice(name, bytes, fileName) },
            onOpenSettings = {
                showCloneStudio = false
                onOpenSettings()
            },
            onDismiss = { showCloneStudio = false },
        )
    }
}

@Composable
private fun VoiceOrb(
    phase: VoicePhase,
    onClick: () -> Unit,
) {
    val inf = rememberInfiniteTransition(label = "orb")
    val pulse by inf.animateFloat(
        initialValue = 1f,
        targetValue = if (phase == VoicePhase.IDLE) 1.05f else 1.24f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse",
    )
    val scale by animateFloatAsState(if (phase == VoicePhase.IDLE) 1f else pulse, label = "scale")
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(204.dp)
            .clip(CircleShape)
            .testTag("voice_orb_button")
            .clickable(onClick = onClick),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val baseR = size.minDimension / 3.2f
            drawCircle(
                color = primary.copy(alpha = 0.08f),
                radius = baseR * scale * 1.56f,
            )
            drawCircle(
                color = primary.copy(alpha = 0.20f),
                radius = baseR * scale * 1.26f,
            )
            drawCircle(
                color = tertiary.copy(alpha = 0.42f),
                radius = baseR * scale * 1.08f,
                style = Stroke(width = 2.5.dp.toPx()),
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(tertiary.copy(alpha = 0.78f), primary)),
                radius = baseR * scale,
            )
        }
        Icon(
            imageVector = when (phase) {
                VoicePhase.IDLE -> Icons.Default.Mic
                VoicePhase.LISTENING -> Icons.Default.GraphicEq
                VoicePhase.THINKING -> Icons.Default.Stop
                VoicePhase.SPEAKING -> Icons.Default.Stop
            },
            contentDescription = stringResource(CoreR.string.voice_tap_interrupt),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(44.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoiceCloneStudioSheet(
    hasMicPermission: Boolean,
    isCloning: Boolean,
    cloneMessage: String?,
    onRequestMic: () -> Unit,
    onClone: (name: String, bytes: ByteArray, fileName: String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var voiceName by remember { mutableStateOf("Mening ovozim") }
    var isRecording by remember { mutableStateOf(false) }
    var sampleFile by remember { mutableStateOf<File?>(null) }
    var sampleName by remember { mutableStateOf("") }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
                val out = File(context.cacheDir, "picked_clone_sample.m4a").apply { writeBytes(bytes) }
                sampleFile = out
                sampleName = "picked_audio.m4a (${bytes.size / 1024} KB)"
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                recorder?.stop()
                recorder?.release()
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(CoreR.string.voice_clone_studio), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(CoreR.string.voice_clone_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = voiceName,
                onValueChange = { voiceName = it },
                label = { Text(stringResource(CoreR.string.voice_clone_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        if (!hasMicPermission) {
                            onRequestMic()
                            return@Button
                        }
                        if (!isRecording) {
                            val out = File(context.cacheDir, "clone_sample.m4a")
                            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                MediaRecorder(context)
                            } else {
                                @Suppress("DEPRECATION")
                                MediaRecorder()
                            }
                            runCatching {
                                mr.setAudioSource(MediaRecorder.AudioSource.MIC)
                                mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                                mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                                mr.setAudioSamplingRate(44100)
                                mr.setAudioEncodingBitRate(128000)
                                mr.setOutputFile(out.absolutePath)
                                mr.prepare()
                                mr.start()
                                recorder = mr
                                sampleFile = out
                                isRecording = true
                            }
                        } else {
                            runCatching {
                                recorder?.stop()
                                recorder?.release()
                            }
                            recorder = null
                            isRecording = false
                            sampleFile?.let { sampleName = "${it.name} (${it.length() / 1024} KB)" }
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(if (isRecording) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (isRecording) CoreR.string.voice_clone_stop_record else CoreR.string.voice_clone_record))
                }
                OutlinedButton(
                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(CoreR.string.voice_clone_pick))
                }
            }
            if (sampleName.isNotBlank()) {
                Text("Tayyor namuna: $sampleName", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Button(
                onClick = {
                    val file = sampleFile ?: return@Button
                    if (file.exists()) {
                        onClone(voiceName, file.readBytes(), file.name)
                    }
                },
                enabled = !isCloning && !isRecording && sampleFile?.exists() == true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isCloning) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(CoreR.string.voice_clone_upload))
            }
            cloneMessage?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(CoreR.string.open_settings))
            }
        }
    }
}
