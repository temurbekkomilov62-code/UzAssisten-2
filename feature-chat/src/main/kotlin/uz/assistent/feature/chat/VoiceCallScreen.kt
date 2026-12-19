package uz.assistent.feature.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import android.widget.Toast
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.DangerousActionSheetCard
import uz.assistent.core.ui.HybridSpeechPlayer
import uz.assistent.core.ui.JarvisOrb
import uz.assistent.core.ui.JarvisOrbState
import uz.assistent.core.ui.JarvisStatusPill
import uz.assistent.core.ui.JarvisStopButton
import uz.assistent.core.ui.PhoneAppActionExecutor
import uz.assistent.core.ui.RealtimePcmAudioEngine
import uz.assistent.core.ui.VoiceAudioRecorder
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.domain.tools.DangerousActionPolicy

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
    var showLangMenu by remember { mutableStateOf(false) }
    var liveAmplitude by remember { mutableFloatStateOf(0f) }

    val cancelledToast = stringResource(CoreR.string.action_cancelled_toast)
    val confirmTitle = stringResource(CoreR.string.confirm_dangerous_title)
    val confirmCallTitle = stringResource(CoreR.string.confirm_call_title)

    LaunchedEffect(Unit) {
        viewModel.liveAppActionStep.collect { step ->
            viewModel.requestPhoneAction(step)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.executeApprovedAction.collect { step ->
            PhoneAppActionExecutor.executeStep(context, step)
        }
    }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted
    }
    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
        if (granted) {
            viewModel.setCameraEnabled(true)
        } else {
            viewModel.setError(context.getString(CoreR.string.voice_camera_perm_needed))
        }
    }

    val frameHolder = remember { LiveFrameHolder() }
    val speechPlayer = remember { HybridSpeechPlayer(context, scope, viewModel.voiceEngine) }
    val audioRecorder = remember { VoiceAudioRecorder(context) }
    val pcmEngine = remember(context) { RealtimePcmAudioEngine(context.applicationContext) }
    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }

    LaunchedEffect(Unit) {
        viewModel.startRealtimeIfSupported()
    }

    LaunchedEffect(Unit) {
        viewModel.bargeInEvent.collect {
            pcmEngine.stopPlaybackImmediate()
            speechPlayer.stop()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.realtimeAudioChunk.collect { chunk ->
            pcmEngine.enqueuePlayback(chunk.pcmBytes, chunk.sampleRateHz)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.speakNotice.collect { notice ->
            speechPlayer.speak(
                text = notice,
                onStart = { viewModel.setPhase(VoicePhase.SPEAKING) },
                onComplete = {
                    val nextPhase = if (viewModel.state.value.isRealtimeMode) VoicePhase.LISTENING else VoicePhase.IDLE
                    viewModel.setPhase(nextPhase)
                },
            )
        }
    }

    LaunchedEffect(state.isRealtimeMode, state.realtimeInputSampleRateHz, hasMicPermission, state.isBudgetExceeded) {
        if (state.isRealtimeMode && hasMicPermission && !state.isBudgetExceeded) {
            val started = pcmEngine.startRecording(
                sampleRateHz = state.realtimeInputSampleRateHz,
                onChunk = { bytes, amp ->
                    liveAmplitude = amp
                    viewModel.sendRealtimeAudio(bytes)
                },
                onError = { msg -> viewModel.setError(msg) },
            )
            if (started && viewModel.state.value.phase == VoicePhase.IDLE) {
                viewModel.setPhase(VoicePhase.LISTENING)
            }
        } else {
            pcmEngine.stopRecording()
            if (state.isRealtimeMode && !hasMicPermission) {
                viewModel.setError(context.getString(CoreR.string.voice_perm_needed))
            }
        }
    }

    LaunchedEffect(state.isRealtimeMode, state.isCameraEnabled, hasCameraPermission, state.isBudgetExceeded) {
        if (!state.isRealtimeMode || !state.isCameraEnabled || !hasCameraPermission || state.isBudgetExceeded) {
            return@LaunchedEffect
        }
        var lastSentB64: String? = null
        while (isActive) {
            val b64 = frameHolder.latestJpegBase64
            if (!b64.isNullOrBlank() && b64 != lastSentB64) {
                viewModel.sendRealtimeImageFrame(b64)
                lastSentB64 = b64
            }
            delay(2_000L)
        }
    }

    fun snapshotIfCameraActive() = if (viewModel.state.value.isCameraEnabled && hasCameraPermission) {
        frameHolder.snapshotAttachment()
    } else {
        null
    }

    fun startListening() {
        val currentState = viewModel.state.value
        if (currentState.isBudgetExceeded) {
            viewModel.setError(context.getString(CoreR.string.token_budget_exceeded))
            return
        }
        if (!hasMicPermission) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        speechPlayer.stop()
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
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentState.speechLocaleTag)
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
                    if (viewModel.state.value.phase == VoicePhase.LISTENING) {
                        viewModel.setPhase(VoicePhase.IDLE)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (spoken.isBlank()) {
                        viewModel.setPhase(VoicePhase.IDLE)
                        return
                    }
                    val frame = snapshotIfCameraActive()
                    viewModel.submitSpokenQuery(spoken, frame) { reply ->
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

    fun handleOrbOrMicTap() {
        if (state.isRealtimeMode) {
            if (!hasMicPermission) {
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                return
            }
            when (state.phase) {
                VoicePhase.SPEAKING, VoicePhase.THINKING -> {
                    pcmEngine.stopPlaybackImmediate()
                    speechPlayer.stop()
                    viewModel.stopGeneration()
                    viewModel.setPhase(VoicePhase.LISTENING)
                }
                VoicePhase.IDLE -> viewModel.setPhase(VoicePhase.LISTENING)
                VoicePhase.LISTENING -> {
                    pcmEngine.stopPlaybackImmediate()
                    speechPlayer.stop()
                }
            }
            return
        }
        when (state.phase) {
            VoicePhase.IDLE -> startListening()
            VoicePhase.LISTENING -> {
                if (state.useCloudStt && state.isCloudSttAvailable) {
                    val bytes = audioRecorder.stopAndReadBytes()
                    if (bytes != null) {
                        val frame = snapshotIfCameraActive()
                        viewModel.transcribeAndSubmit(bytes, frame) { reply ->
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
    }

    // Automatic Voice Activity Detection (silence auto-submit) for hands-free Cloud Whisper STT
    LaunchedEffect(state.phase, state.useCloudStt, state.handsFree) {
        if (state.phase != VoicePhase.LISTENING || !state.useCloudStt || !state.handsFree) {
            liveAmplitude = 0f
            return@LaunchedEffect
        }
        delay(280L)
        var speechStarted = false
        var silentMs = 0L
        var elapsedMs = 0L
        while (isActive && viewModel.state.value.phase == VoicePhase.LISTENING && audioRecorder.isRecording) {
            val amp = audioRecorder.currentAmplitude()
            liveAmplitude = (amp / 10_000f).coerceIn(0f, 1f)
            if (amp > 1400) {
                speechStarted = true
                silentMs = 0L
            } else if (speechStarted && amp < 850) {
                silentMs += 120L
            }
            if ((speechStarted && silentMs >= 1350L) || (speechStarted && elapsedMs >= 25_000L)) {
                liveAmplitude = 0f
                val bytes = audioRecorder.stopAndReadBytes()
                if (bytes != null) {
                    val frame = snapshotIfCameraActive()
                    viewModel.transcribeAndSubmit(bytes, frame) { reply ->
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
                break
            }
            if (!speechStarted && elapsedMs >= 16_000L) {
                liveAmplitude = 0f
                audioRecorder.stopAndDelete()
                viewModel.setPhase(VoicePhase.IDLE)
                break
            }
            delay(120L)
            elapsedMs += 120L
        }
        liveAmplitude = 0f
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recognizer?.destroy() }
            pcmEngine.release()
            audioRecorder.stopAndDelete()
            speechPlayer.release()
            frameHolder.clear()
            viewModel.stopRealtime()
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Gemini Live Top Header
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("voice_back_button")) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(CoreR.string.back),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (state.phase != VoicePhase.IDLE || state.isCameraEnabled) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            ),
                    )
                    Text(
                        stringResource(CoreR.string.voice_live_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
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

            // Sleek Compact Control Chips (Language + STT Mode + Hands-free)
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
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

                Spacer(Modifier.width(8.dp))

                Surface(
                    shape = CircleShape,
                    color = if (state.handsFree) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(CircleShape)
                        .clickable { viewModel.setHandsFree(!state.handsFree) },
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = if (state.handsFree) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            stringResource(CoreR.string.voice_handsfree),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.handsFree) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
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
                            Modifier.padding(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            SttMiniChip(
                                label = stringResource(CoreR.string.stt_chip_whisper),
                                selected = state.useCloudStt,
                                testTag = "voice_stt_whisper_chip",
                                onClick = { viewModel.setUseCloudStt(true) },
                            )
                            SttMiniChip(
                                label = stringResource(CoreR.string.stt_chip_system),
                                selected = !state.useCloudStt,
                                testTag = "voice_stt_system_chip",
                                onClick = { viewModel.setUseCloudStt(false) },
                            )
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))
                val modeLabel = when {
                    state.isRealtimeMode -> stringResource(CoreR.string.jarvis_voice_mode_realtime)
                    !state.realtimeStatus.isNullOrBlank() -> state.realtimeStatus!!
                    else -> stringResource(CoreR.string.jarvis_voice_mode_http_fallback)
                }
                val modeDotColor = when {
                    state.isRealtimeMode -> JarvisColors.Accent
                    state.isRealtimeConnecting -> JarvisColors.Warning
                    else -> JarvisColors.OrbErrorMuted
                }
                JarvisStatusPill(
                    label = modeLabel,
                    dotColor = modeDotColor,
                    modifier = Modifier.testTag("voice_mode_status_pill"),
                )
            }

            val statusText = when {
                state.isTranscribing -> stringResource(CoreR.string.stt_transcribing)
                state.phase == VoicePhase.LISTENING && state.useCloudStt && !state.handsFree ->
                    stringResource(CoreR.string.stt_tap_finish)
                state.phase == VoicePhase.IDLE && state.isCameraEnabled -> stringResource(CoreR.string.voice_capture_hint)
                state.phase == VoicePhase.IDLE -> stringResource(CoreR.string.voice_state_idle)
                state.phase == VoicePhase.LISTENING -> stringResource(CoreR.string.voice_state_listening)
                state.phase == VoicePhase.THINKING -> stringResource(CoreR.string.voice_state_thinking)
                else -> stringResource(CoreR.string.voice_state_speaking)
            }

            // Main Stage: Camera Vision Viewfinder OR Minimalist Voice Orb
            if (state.isCameraEnabled && hasCameraPermission) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color.Black)
                        .testTag("live_camera_viewfinder"),
                ) {
                    LiveCameraPreview(
                        useFrontCamera = state.useFrontCamera,
                        frameHolder = frameHolder,
                        onCameraError = { msg -> viewModel.setError(msg) },
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Top subtle gradient & Vision Live badge
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
                                ),
                            )
                            .padding(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.58f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF10A37F)),
                                    )
                                    Text(
                                        stringResource(CoreR.string.voice_live_vision_badge),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                            AnimatedVisibility(
                                visible = !state.isVisionSupported,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                                ) {
                                    Text(
                                        stringResource(CoreR.string.voice_vision_no_support),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Bottom gradient scrim with live transcript & assistant response
                    Column(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                                ),
                            )
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.userTranscript.isNotBlank()) {
                            Text(
                                state.userTranscript,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.82f),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (state.assistantReply.isNotBlank()) {
                            Text(
                                state.assistantReply,
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { handleOrbOrMicTap() },
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    when (state.phase) {
                                        VoicePhase.IDLE -> Icons.Default.Mic
                                        VoicePhase.LISTENING -> Icons.Default.GraphicEq
                                        VoicePhase.THINKING, VoicePhase.SPEAKING -> Icons.Default.Stop
                                    },
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    statusText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))

                val orbState = when {
                    state.pendingDangerousAction != null -> JarvisOrbState.AWAITING_CONFIRMATION
                    state.error?.contains("bloklangan", ignoreCase = true) == true -> JarvisOrbState.BLOCKED
                    !state.error.isNullOrBlank() -> JarvisOrbState.ERROR
                    state.phase == VoicePhase.LISTENING -> JarvisOrbState.LISTENING
                    state.phase == VoicePhase.THINKING -> JarvisOrbState.THINKING
                    state.phase == VoicePhase.SPEAKING -> JarvisOrbState.SPEAKING
                    else -> JarvisOrbState.IDLE
                }

                JarvisOrb(
                    state = orbState,
                    size = 196.dp,
                    audioLevel = liveAmplitude,
                    replyLength = state.assistantReply.length,
                    errorReason = if (orbState == JarvisOrbState.ERROR) state.error else null,
                    contentDescriptionText = statusText,
                    onClick = { handleOrbOrMicTap() },
                    modifier = Modifier.testTag("voice_orb_button"),
                )

                Spacer(Modifier.height(12.dp))
                Text(
                    statusText,
                    style = MaterialTheme.typography.titleMedium,
                    color = when (orbState) {
                        JarvisOrbState.AWAITING_CONFIRMATION -> JarvisColors.Warning
                        JarvisOrbState.BLOCKED -> JarvisColors.Error
                        JarvisOrbState.ERROR -> JarvisColors.OrbErrorMuted
                        JarvisOrbState.SPEAKING -> JarvisColors.Success
                        else -> MaterialTheme.colorScheme.primary
                    },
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
                            Button(onClick = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) }) {
                                Text(stringResource(CoreR.string.voice_perm_grant))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                if (state.lastTools.isNotEmpty()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        state.lastTools.forEach { step ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .padding(horizontal = 4.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (step.actionType.isNotBlank()) {
                                            viewModel.requestPhoneAction(step)
                                        }
                                    },
                            ) {
                                Text(
                                    "${step.toolName}: ${step.inputSummary}".take(34),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(148.dp)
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
                        Text(
                            state.assistantReply,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        )
                    }
                }

                Spacer(Modifier.weight(0.6f))
            }

            if (state.isBudgetExceeded) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(CoreR.string.token_budget_exceeded),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onOpenSettings) {
                            Text(stringResource(CoreR.string.open_settings))
                        }
                    }
                }
            }

            state.error?.let { err ->
                Spacer(Modifier.height(6.dp))
                Text(
                    err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }

            if (state.phase != VoicePhase.IDLE) {
                JarvisStopButton(
                    label = stringResource(CoreR.string.jarvis_stop_label),
                    onClick = {
                        pcmEngine.stopPlaybackImmediate()
                        speechPlayer.stop()
                        runCatching { recognizer?.stopListening() }
                        audioRecorder.stopAndDelete()
                        viewModel.stopGeneration()
                    },
                    testTag = "voice_stop_button",
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            // Live Bottom Dock: Camera + Flip + Mic/Pause + End Call
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 18.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiveControlCircleButton(
                    icon = if (state.isCameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                    contentDescription = stringResource(
                        if (state.isCameraEnabled) CoreR.string.voice_camera_off else CoreR.string.voice_camera_on,
                    ),
                    active = state.isCameraEnabled,
                    testTag = "voice_camera_toggle_button",
                    onClick = {
                        if (state.isCameraEnabled) {
                            viewModel.setCameraEnabled(false)
                        } else if (hasCameraPermission) {
                            viewModel.setCameraEnabled(true)
                        } else {
                            cameraPermLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                )

                if (state.isCameraEnabled && hasCameraPermission) {
                    Spacer(Modifier.width(12.dp))
                    LiveControlCircleButton(
                        icon = Icons.Default.Cameraswitch,
                        contentDescription = stringResource(CoreR.string.voice_camera_flip),
                        active = false,
                        testTag = "voice_camera_flip_button",
                        onClick = viewModel::flipCamera,
                    )
                }

                Spacer(Modifier.width(12.dp))

                LiveControlCircleButton(
                    icon = when (state.phase) {
                        VoicePhase.IDLE -> Icons.Default.Mic
                        VoicePhase.LISTENING -> Icons.Default.GraphicEq
                        VoicePhase.THINKING, VoicePhase.SPEAKING -> Icons.Default.Pause
                    },
                    contentDescription = stringResource(CoreR.string.voice_tap_interrupt),
                    active = state.phase != VoicePhase.IDLE,
                    testTag = "voice_dock_mic_button",
                    onClick = { handleOrbOrMicTap() },
                )

                Spacer(Modifier.width(12.dp))

                Button(
                    onClick = {
                        pcmEngine.stopPlaybackImmediate()
                        pcmEngine.stopRecording()
                        speechPlayer.stop()
                        runCatching { recognizer?.stopListening() }
                        viewModel.stopRealtime()
                        viewModel.stopGeneration()
                        viewModel.setCameraEnabled(false)
                        onBack()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("voice_end_call_button"),
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(CoreR.string.voice_end_call), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    state.pendingDangerousAction?.let { step ->
        val promptTitle = if (DangerousActionPolicy.isCallAction(step)) confirmCallTitle else confirmTitle
        val promptDetails = DangerousActionPolicy.formatConfirmationPrompt(step)
        LaunchedEffect(step) {
            speechPlayer.speak(promptDetails, onStart = {}, onComplete = {})
        }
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
                yesTestTag = "voice_confirm_dangerous_yes",
                noTestTag = "voice_confirm_dangerous_no",
                onConfirm = { viewModel.confirmDangerousAction(step) },
                onDismiss = {
                    viewModel.dismissDangerousAction(step)
                    Toast.makeText(context, cancelledToast, Toast.LENGTH_SHORT).show()
                },
            )
        }
    }
}

@Composable
private fun SttMiniChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(32.dp)
            .clip(CircleShape)
            .testTag(testTag)
            .clickable(onClick = onClick),
    ) {
        Box(Modifier.padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LiveControlCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (active) Color.Transparent else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .testTag(testTag)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun VoiceOrb(
    phase: VoicePhase,
    liveAmplitude: Float = 0f,
    onClick: () -> Unit,
) {
    val inf = rememberInfiniteTransition(label = "orb")
    val pulse by inf.animateFloat(
        initialValue = 1f,
        targetValue = if (phase == VoicePhase.IDLE) 1.05f else 1.18f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse",
    )
    val targetScale = when (phase) {
        VoicePhase.IDLE -> 1f
        VoicePhase.LISTENING -> if (liveAmplitude > 0.02f) 1.04f + liveAmplitude * 0.28f else pulse
        else -> pulse
    }
    val scale by animateFloatAsState(targetScale, label = "scale")
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outlineVariant

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(196.dp)
            .clip(CircleShape)
            .testTag("voice_orb_button")
            .clickable(onClick = onClick),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val baseR = size.minDimension / 3.2f
            drawCircle(
                color = primary.copy(alpha = 0.05f),
                radius = baseR * scale * 1.56f,
            )
            drawCircle(
                color = primary.copy(alpha = 0.10f),
                radius = baseR * scale * 1.26f,
            )
            drawCircle(
                color = outline,
                radius = baseR * scale * 1.09f,
                style = Stroke(width = 1.5.dp.toPx()),
            )
            drawCircle(
                color = primary,
                radius = baseR * scale,
            )
        }
        Icon(
            imageVector = when (phase) {
                VoicePhase.IDLE -> Icons.Default.Mic
                VoicePhase.LISTENING -> Icons.Default.GraphicEq
                VoicePhase.THINKING, VoicePhase.SPEAKING -> Icons.Default.Stop
            },
            contentDescription = stringResource(CoreR.string.voice_tap_interrupt),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(42.dp),
        )
    }
}
