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
import androidx.compose.foundation.border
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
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
import uz.assistent.core.ui.GoogleSpeechHelper
import uz.assistent.core.ui.HybridSpeechPlayer
import uz.assistent.core.ui.JarvisOrb
import uz.assistent.core.ui.JarvisOrbState
import uz.assistent.core.ui.JarvisStatusPill
import uz.assistent.core.ui.JarvisStopButton
import uz.assistent.core.ui.PhoneAppActionExecutor
import uz.assistent.core.ui.RealtimePcmAudioEngine
import uz.assistent.core.ui.VoiceAudioRecorder
import uz.assistent.core.ui.components.ObsidianGradientCard
import uz.assistent.core.ui.components.UzStarLogo
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.core.ui.theme.UzAccents
import uz.assistent.domain.tools.DangerousActionPolicy
import uz.assistent.domain.tools.GoogleSpeechPolicy

@Composable
fun VoiceCallScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    autoStartListening: Boolean = false,
    onAutoStartConsumed: () -> Unit = {},
    viewModel: VoiceCallViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showLangMenu by remember { mutableStateOf(false) }
    var liveAmplitude by remember { mutableFloatStateOf(0f) }
    var showMicRationale by remember { mutableStateOf(false) }
    var pendingListenAfterPermission by remember { mutableStateOf(false) }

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
        if (!granted) {
            pendingListenAfterPermission = false
            viewModel.setError(context.getString(CoreR.string.voice_mic_rationale))
        }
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
    val pcmEngine = remember(context) {
        RealtimePcmAudioEngine(context.applicationContext) {
            viewModel.onRealtimePlaybackIdle()
        }
    }
    val recognizer = remember {
        GoogleSpeechHelper.createSpeechRecognizer(context)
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
            delay(180L)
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

    fun startListening(
        allowLocaleFallback: Boolean = true,
        emptyRetryCount: Int = 0,
        attemptedLocales: Set<String> = emptySet(),
        overrideLocale: String? = null,
    ) {
        val currentState = viewModel.state.value
        if (currentState.isRealtimeMode) return
        if (currentState.isBudgetExceeded) {
            viewModel.setError(context.getString(CoreR.string.token_budget_exceeded))
            return
        }
        val grantedNow = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        hasMicPermission = grantedNow
        if (!grantedNow) {
            pendingListenAfterPermission = true
            showMicRationale = true
            return
        }
        speechPlayer.stop()
        fun fallbackToCloudSttIfPossible(): Boolean {
            if (!viewModel.state.value.isCloudSttAvailable) return false
            runCatching { recognizer?.cancel() }
            viewModel.setUseCloudStt(true)
            viewModel.setPhase(VoicePhase.IDLE)
            Toast.makeText(
                context,
                context.getString(CoreR.string.voice_stt_fallback_notice),
                Toast.LENGTH_SHORT,
            ).show()
            scope.launch {
                delay(180L)
                startListening()
            }
            return true
        }
        if (currentState.useCloudStt && currentState.isCloudSttAvailable) {
            runCatching { recognizer?.cancel() }
            if (audioRecorder.start("call_voice.m4a").isSuccess) {
                viewModel.setError(null)
                viewModel.setPhase(VoicePhase.LISTENING)
            } else {
                scope.launch {
                    delay(260L)
                    if (audioRecorder.start("call_voice.m4a").isSuccess) {
                        viewModel.setError(null)
                        viewModel.setPhase(VoicePhase.LISTENING)
                    } else {
                        viewModel.setError(context.getString(CoreR.string.voice_mic_error))
                    }
                }
            }
            return
        }
        val sr = recognizer
        if (sr == null) {
            if (!fallbackToCloudSttIfPossible()) {
                viewModel.setError(context.getString(CoreR.string.voice_unavailable))
            }
            return
        }
        runCatching { sr.cancel() }
        viewModel.setError(null)
        viewModel.setPhase(VoicePhase.LISTENING)
        val activeLocale = overrideLocale ?: currentState.speechLocaleTag.ifBlank { GoogleSpeechPolicy.PRIMARY_STT_LOCALE }
        val nextAttempted = attemptedLocales + activeLocale
        val intent = GoogleSpeechHelper.buildRecognitionIntent(
            localeTag = if (allowLocaleFallback) activeLocale else "",
            completeSilenceMs = 1_800L,
            possiblyCompleteSilenceMs = 1_500L,
        )
        sr.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) {
                    liveAmplitude = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                }
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    liveAmplitude = 0f
                }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!text.isNullOrBlank()) viewModel.setPartialTranscript(text)
                }

                override fun onError(error: Int) {
                    liveAmplitude = 0f
                    if (viewModel.state.value.phase != VoicePhase.LISTENING) return
                    when (error) {
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                            val fallbackLocale = GoogleSpeechPolicy.nextSttLocale(
                                currentLocale = activeLocale,
                                attemptedLocales = nextAttempted,
                            )
                            if (fallbackLocale != null) {
                                startListening(
                                    allowLocaleFallback = true,
                                    emptyRetryCount = emptyRetryCount,
                                    attemptedLocales = nextAttempted,
                                    overrideLocale = fallbackLocale,
                                )
                            } else if (allowLocaleFallback) {
                                startListening(
                                    allowLocaleFallback = false,
                                    emptyRetryCount = emptyRetryCount,
                                    attemptedLocales = nextAttempted,
                                )
                            } else if (!fallbackToCloudSttIfPossible()) {
                                viewModel.setPhase(VoicePhase.IDLE)
                                viewModel.setError(context.getString(CoreR.string.voice_unavailable))
                            }
                        }
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            if (viewModel.state.value.handsFree && emptyRetryCount < 1) {
                                startListening(
                                    allowLocaleFallback = allowLocaleFallback,
                                    emptyRetryCount = emptyRetryCount + 1,
                                    attemptedLocales = attemptedLocales,
                                    overrideLocale = overrideLocale,
                                )
                            } else {
                                viewModel.setPhase(VoicePhase.IDLE)
                                viewModel.setError(context.getString(CoreR.string.voice_no_speech_detected))
                            }
                        }
                        SpeechRecognizer.ERROR_AUDIO,
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                            runCatching { sr.cancel() }
                            if (!fallbackToCloudSttIfPossible()) {
                                viewModel.setPhase(VoicePhase.IDLE)
                                viewModel.setError(context.getString(CoreR.string.voice_mic_error))
                            }
                        }
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            viewModel.setPhase(VoicePhase.IDLE)
                            hasMicPermission = false
                            showMicRationale = true
                            viewModel.setError(context.getString(CoreR.string.voice_mic_rationale))
                        }
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                            if (!fallbackToCloudSttIfPossible()) {
                                viewModel.setPhase(VoicePhase.IDLE)
                                viewModel.setError(context.getString(CoreR.string.err_network))
                            }
                        }
                        else -> {
                            if (!fallbackToCloudSttIfPossible()) {
                                viewModel.setPhase(VoicePhase.IDLE)
                                viewModel.setError(context.getString(CoreR.string.voice_unavailable))
                            }
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    liveAmplitude = 0f
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                    if (spoken.isBlank()) {
                        if (viewModel.state.value.handsFree && emptyRetryCount < 1) {
                            startListening(allowLocaleFallback = allowLocaleFallback, emptyRetryCount = emptyRetryCount + 1)
                        } else {
                            viewModel.setPhase(VoicePhase.IDLE)
                            viewModel.setError(context.getString(CoreR.string.voice_no_speech_detected))
                        }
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
            liveAmplitude = 0f
            if (!fallbackToCloudSttIfPossible()) {
                viewModel.setPhase(VoicePhase.IDLE)
                viewModel.setError(it.message)
            }
        }
    }

    LaunchedEffect(hasMicPermission, pendingListenAfterPermission) {
        if (hasMicPermission && pendingListenAfterPermission) {
            pendingListenAfterPermission = false
            if (!viewModel.state.value.isRealtimeMode && viewModel.state.value.phase == VoicePhase.IDLE) {
                startListening()
            }
        }
    }

    LaunchedEffect(
        autoStartListening,
        state.isRealtimeConnecting,
        state.isRealtimeMode,
        state.realtimeStatus,
        state.phase,
        hasMicPermission,
        state.isBudgetExceeded,
    ) {
        if (!autoStartListening || state.isRealtimeConnecting) return@LaunchedEffect
        if (state.isRealtimeMode) {
            onAutoStartConsumed()
            return@LaunchedEffect
        }
        if (!state.realtimeStatus.isNullOrBlank() && state.phase == VoicePhase.IDLE && !state.isBudgetExceeded) {
            onAutoStartConsumed()
            delay(260L)
            if (!hasMicPermission) {
                pendingListenAfterPermission = true
                showMicRationale = true
            } else {
                startListening()
            }
        }
    }

    fun handleOrbOrMicTap() {
        if (state.isRealtimeMode) {
            if (!hasMicPermission) {
                showMicRationale = true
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
    LaunchedEffect(state.phase, state.useCloudStt, state.handsFree, state.isRealtimeMode) {
        if (state.isRealtimeMode || state.phase != VoicePhase.LISTENING || !state.useCloudStt || !state.handsFree) {
            if (!state.isRealtimeMode) liveAmplitude = 0f
            return@LaunchedEffect
        }
        delay(180L)
        var noisePeak = 0
        repeat(2) {
            noisePeak = maxOf(noisePeak, audioRecorder.currentAmplitude())
            delay(100L)
        }
        val speechThreshold = maxOf(420, (noisePeak * 2.1).toInt().coerceAtMost(1_800))
        val silenceThreshold = maxOf(250, (speechThreshold * 0.65).toInt())

        var speechStarted = false
        var silentMs = 0L
        var elapsedMs = 0L
        while (isActive && viewModel.state.value.phase == VoicePhase.LISTENING && audioRecorder.isRecording) {
            val amp = audioRecorder.currentAmplitude()
            liveAmplitude = (amp / 4_500f).coerceIn(0f, 1f)
            if (amp > speechThreshold) {
                speechStarted = true
                silentMs = 0L
            } else if (speechStarted && amp < silenceThreshold) {
                silentMs += 120L
            }
            if ((speechStarted && silentMs >= 1_350L) || (speechStarted && elapsedMs >= 25_000L)) {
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
            if (!speechStarted && elapsedMs >= 20_000L) {
                liveAmplitude = 0f
                audioRecorder.stopAndDelete()
                viewModel.setPhase(VoicePhase.IDLE)
                viewModel.setError(context.getString(CoreR.string.voice_no_speech_detected))
                onBack()
                break
            }
            delay(120L)
            elapsedMs += 120L
        }
        liveAmplitude = 0f
    }

    // 20 soniya jimlikdan keyin STT yopiladi, ovozli ekran chiqadi va wake word qayta boshlanadi
    LaunchedEffect(state.phase) {
        if (state.phase == VoicePhase.LISTENING) {
            delay(20_000L)
            if (viewModel.state.value.phase == VoicePhase.LISTENING) {
                runCatching { recognizer?.stopListening() }
                audioRecorder.stopAndDelete()
                viewModel.setPhase(VoicePhase.IDLE)
                viewModel.setError(context.getString(CoreR.string.voice_no_speech_detected))
                onBack()
            }
        }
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
            .drawBehind {
                // Obsidian tri-tone ambient glow (amber chap-tepa, violet markaz, cyan o'ng-past)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(UzAccents.Amber.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.16f, size.height * 0.24f),
                        radius = size.width * 0.72f,
                    ),
                    radius = size.width * 0.72f,
                    center = Offset(size.width * 0.16f, size.height * 0.24f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(UzAccents.Violet.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.50f, size.height * 0.38f),
                        radius = size.width * 0.78f,
                    ),
                    radius = size.width * 0.78f,
                    center = Offset(size.width * 0.50f, size.height * 0.38f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(UzAccents.Cyan.copy(alpha = 0.12f), Color.Transparent),
                        center = Offset(size.width * 0.86f, size.height * 0.74f),
                        radius = size.width * 0.72f,
                    ),
                    radius = size.width * 0.72f,
                    center = Offset(size.width * 0.86f, size.height * 0.74f),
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
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Obsidian Live Top Header + Red LIVE Pill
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
                    UzStarLogo(size = 26.dp, showOrbitRing = false, contentDesc = null)
                    Text(
                        stringResource(CoreR.string.voice_live_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    LivePulseBadge(
                        active = state.phase != VoicePhase.IDLE || state.isRealtimeMode || state.isCameraEnabled,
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
                Spacer(Modifier.weight(0.55f))

                val orbState = when {
                    state.pendingDangerousAction != null -> JarvisOrbState.AWAITING_CONFIRMATION
                    state.error?.contains("bloklangan", ignoreCase = true) == true -> JarvisOrbState.BLOCKED
                    !state.error.isNullOrBlank() -> JarvisOrbState.ERROR
                    state.phase == VoicePhase.LISTENING -> JarvisOrbState.LISTENING
                    state.phase == VoicePhase.THINKING -> JarvisOrbState.THINKING
                    state.phase == VoicePhase.SPEAKING -> JarvisOrbState.SPEAKING
                    else -> JarvisOrbState.IDLE
                }

                LiveVoiceRingOrb(
                    orbState = orbState,
                    phase = state.phase,
                    audioLevel = liveAmplitude,
                    contentDescriptionText = statusText,
                    onClick = { handleOrbOrMicTap() },
                    modifier = Modifier.testTag("voice_orb_button"),
                )

                Spacer(Modifier.height(12.dp))
                Text(
                    statusText,
                    style = MaterialTheme.typography.titleMedium,
                    color = when (orbState) {
                        JarvisOrbState.AWAITING_CONFIRMATION -> UzAccents.Amber
                        JarvisOrbState.BLOCKED -> JarvisColors.Error
                        JarvisOrbState.ERROR -> JarvisColors.OrbErrorMuted
                        JarvisOrbState.SPEAKING -> UzAccents.Cyan
                        JarvisOrbState.LISTENING -> UzAccents.Violet
                        else -> MaterialTheme.colorScheme.onBackground
                    },
                    fontWeight = FontWeight.SemiBold,
                )

                if (!hasMicPermission) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = UzAccents.DangerSurface,
                        border = BorderStroke(1.dp, UzAccents.DangerBorder),
                    ) {
                        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                stringResource(CoreR.string.voice_mic_rationale),
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { showMicRationale = true },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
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
                                color = UzAccents.ObsidianCard,
                                border = BorderStroke(1.dp, UzAccents.softCardBorderBrush()),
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
                                    color = UzAccents.Cyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                // Obsidian Glass Transcript Card (matching mockup #2)
                ObsidianGradientCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 124.dp, max = 186.dp),
                    cornerRadius = 22.dp,
                    borderAlpha = 0.58f,
                    backgroundColor = UzAccents.ObsidianCard.copy(alpha = 0.88f),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (state.userTranscript.isBlank() && state.assistantReply.isBlank()) {
                            Text(
                                text = stringResource(CoreR.string.voice_transcript_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        } else {
                            if (state.userTranscript.isNotBlank()) {
                                Text(
                                    state.userTranscript,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = UzAccents.Amber.copy(alpha = 0.92f),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (state.assistantReply.isNotBlank()) {
                                Text(
                                    state.assistantReply,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(0.55f))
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
                        pcmEngine.stopRecording()
                        speechPlayer.stop()
                        runCatching { recognizer?.stopListening() }
                        audioRecorder.stopAndDelete()
                        viewModel.stopGeneration()
                        viewModel.setPhase(VoicePhase.IDLE)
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

                Spacer(Modifier.width(14.dp))

                // Glowing Gradient Primary Mic Orb (mockup #2)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    UzAccents.Violet.copy(alpha = if (state.phase != VoicePhase.IDLE) 0.55f else 0.30f),
                                    UzAccents.ObsidianCard,
                                ),
                            ),
                            CircleShape,
                        )
                        .border(BorderStroke(2.dp, UzAccents.triBorderBrush(alpha = 0.95f)), CircleShape)
                        .testTag("voice_dock_mic_button")
                        .clickable { handleOrbOrMicTap() },
                ) {
                    Icon(
                        imageVector = when (state.phase) {
                            VoicePhase.IDLE -> Icons.Default.Mic
                            VoicePhase.LISTENING -> Icons.Default.GraphicEq
                            VoicePhase.THINKING, VoicePhase.SPEAKING -> Icons.Default.Pause
                        },
                        contentDescription = stringResource(CoreR.string.voice_tap_interrupt),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Spacer(Modifier.width(14.dp))

                Surface(
                    shape = CircleShape,
                    color = UzAccents.DangerSurface,
                    border = BorderStroke(1.dp, UzAccents.DangerBorder),
                    modifier = Modifier
                        .height(54.dp)
                        .clip(CircleShape)
                        .testTag("voice_end_call_button")
                        .clickable {
                            pcmEngine.stopPlaybackImmediate()
                            pcmEngine.stopRecording()
                            speechPlayer.stop()
                            runCatching { recognizer?.stopListening() }
                            viewModel.stopRealtime()
                            viewModel.stopGeneration()
                            viewModel.setCameraEnabled(false)
                            onBack()
                        },
                ) {
                    Row(
                        Modifier.padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = null,
                            tint = UzAccents.DangerText,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            stringResource(CoreR.string.voice_end_call),
                            style = MaterialTheme.typography.labelLarge,
                            color = UzAccents.DangerText,
                        )
                    }
                }
            }
        }
    }

    state.pendingDangerousAction?.let { step ->
        val promptTitle = if (DangerousActionPolicy.isCallAction(step)) confirmCallTitle else confirmTitle
        val promptDetails = DangerousActionPolicy.formatConfirmationPrompt(step)
        LaunchedEffect(step) {
            if (!viewModel.state.value.isRealtimeMode) {
                speechPlayer.speak(
                    text = promptDetails,
                    onStart = { viewModel.setPhase(VoicePhase.SPEAKING) },
                    onComplete = {
                        if (viewModel.state.value.pendingDangerousAction == step) {
                            startListening()
                        } else {
                            viewModel.setPhase(VoicePhase.IDLE)
                        }
                    },
                )
            }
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

    if (showMicRationale) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = {
                showMicRationale = false
                pendingListenAfterPermission = false
            },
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
                        .testTag("voice_mic_rationale_allow"),
                ) {
                    Text(stringResource(CoreR.string.voice_perm_grant))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showMicRationale = false
                        pendingListenAfterPermission = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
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
private fun LivePulseBadge(active: Boolean) {
    val inf = rememberInfiniteTransition(label = "live_badge")
    val dotAlpha by inf.animateFloat(
        initialValue = if (active) 0.35f else 0.7f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "live_dot",
    )
    Surface(
        shape = CircleShape,
        color = UzAccents.DangerSurface,
        border = BorderStroke(1.dp, UzAccents.DangerBorder),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(JarvisColors.Error.copy(alpha = dotAlpha)),
            )
            Text(
                text = stringResource(CoreR.string.voice_live_badge),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = UzAccents.DangerText,
            )
        }
    }
}

@Composable
private fun LiveVoiceRingOrb(
    orbState: JarvisOrbState,
    phase: VoicePhase,
    audioLevel: Float,
    contentDescriptionText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val inf = rememberInfiniteTransition(label = "live_rings")
    val phaseAngle by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(if (phase == VoicePhase.IDLE) 6000 else 2800), RepeatMode.Restart),
        label = "ring_phase",
    )
    val spinDeg by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000), RepeatMode.Restart),
        label = "ring_spin",
    )
    val targetAmp = when {
        phase == VoicePhase.LISTENING -> audioLevel.coerceIn(0.18f, 1f)
        phase == VoicePhase.SPEAKING -> 0.62f
        phase == VoicePhase.THINKING -> 0.42f
        else -> 0.14f
    }
    val amp by animateFloatAsState(targetAmp, animationSpec = tween(180), label = "ring_amp")

    val primaryColor = when (orbState) {
        JarvisOrbState.AWAITING_CONFIRMATION -> UzAccents.Amber
        JarvisOrbState.BLOCKED -> JarvisColors.Error
        JarvisOrbState.ERROR -> JarvisColors.OrbErrorMuted
        else -> UzAccents.Violet
    }
    val secondaryColor = when (orbState) {
        JarvisOrbState.AWAITING_CONFIRMATION -> UzAccents.Amber
        JarvisOrbState.BLOCKED -> UzAccents.DangerText
        JarvisOrbState.ERROR -> JarvisColors.Outline
        else -> UzAccents.Cyan
    }
    val tertiaryColor = when (orbState) {
        JarvisOrbState.AWAITING_CONFIRMATION -> Color(0xFFFFD699)
        JarvisOrbState.BLOCKED -> JarvisColors.Error
        JarvisOrbState.ERROR -> JarvisColors.OrbErrorMuted
        else -> UzAccents.Amber
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(236.dp)
            .clip(CircleShape)
            .semantics { contentDescription = contentDescriptionText }
            .clickable(onClick = onClick),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = size.minDimension * 0.46f

            // Yumshoq ichki halo glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.24f + amp * 0.12f),
                        secondaryColor.copy(alpha = 0.10f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = maxR * 1.15f,
                ),
                radius = maxR * 1.15f,
                center = Offset(cx, cy),
            )

            // 3 ta sinusoidal ko'p-rangli waveform halqa (amber, violet, cyan)
            val rings = listOf(
                Triple(tertiaryColor, maxR * 0.88f, 3.2.dp.toPx() to 0f),
                Triple(primaryColor, maxR * 0.77f, 2.6.dp.toPx() to 2.1f),
                Triple(secondaryColor, maxR * 0.67f, 2.2.dp.toPx() to 4.2f),
            )
            rings.forEachIndexed { idx, (color, baseRadius, strokeAndOffset) ->
                val (strokeW, offset) = strokeAndOffset
                val path = Path()
                val steps = 96
                val waveScale = (if (phase == VoicePhase.IDLE) 4.dp.toPx() else 12.dp.toPx()) * amp
                val harmonic = idx + 3
                for (i in 0..steps) {
                    val theta = (i.toDouble() / steps.toDouble()) * 2.0 * PI
                    val wave = sin(theta * harmonic + phaseAngle + offset) * waveScale +
                        cos(theta * (harmonic + 2) - phaseAngle * 1.2) * (waveScale * 0.45)
                    val r = baseRadius + wave.toFloat()
                    val x = cx + cos(theta).toFloat() * r
                    val y = cy + sin(theta).toFloat() * r
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(
                    path = path,
                    color = color.copy(alpha = if (phase == VoicePhase.IDLE) 0.58f else 0.92f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
            }

            // Nozik aylanuvchi orbital chiziq
            rotate(degrees = spinDeg, pivot = Offset(cx, cy)) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(Color.Transparent, secondaryColor.copy(alpha = 0.65f), tertiaryColor.copy(alpha = 0.5f), Color.Transparent),
                    ),
                    startAngle = 0f,
                    sweepAngle = 210f,
                    useCenter = false,
                    topLeft = Offset(cx - maxR * 0.98f, cy - maxR * 0.98f),
                    size = androidx.compose.ui.geometry.Size(maxR * 1.96f, maxR * 1.96f),
                    style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Obsidian markaziy yadro
            val coreR = maxR * (0.48f + amp * 0.06f)
            drawCircle(
                color = UzAccents.ObsidianDeep,
                radius = coreR,
                center = Offset(cx, cy),
            )
            drawCircle(
                brush = Brush.linearGradient(listOf(tertiaryColor, primaryColor, secondaryColor)),
                radius = coreR,
                center = Offset(cx, cy),
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        Icon(
            imageVector = when (phase) {
                VoicePhase.IDLE -> Icons.Default.Mic
                VoicePhase.LISTENING -> Icons.Default.GraphicEq
                VoicePhase.THINKING, VoicePhase.SPEAKING -> Icons.Default.Stop
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(36.dp),
        )
    }
}
