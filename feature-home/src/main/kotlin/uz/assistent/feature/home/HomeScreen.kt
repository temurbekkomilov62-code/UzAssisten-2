package uz.assistent.feature.home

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
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.AttachmentReader
import uz.assistent.core.ui.GoogleSpeechHelper
import uz.assistent.core.ui.JarvisOrb
import uz.assistent.core.ui.JarvisOrbState
import uz.assistent.core.ui.JarvisStatusPill
import uz.assistent.core.ui.JarvisStopButton
import uz.assistent.core.ui.components.UserInitialsAvatar
import uz.assistent.core.ui.components.UzStarLogo
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.core.ui.theme.UzAccents
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.domain.tools.GoogleSpeechPolicy
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.Focus
import uz.assistent.domain.model.SearchMode

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenMenu: () -> Unit = {},
    onOpenVoiceCall: () -> Unit = {},
    onSubmit: (query: String, mode: SearchMode) -> Unit = { _, _ -> },
    onMicActiveChanged: (Boolean) -> Unit = {},
    currentUserInitials: String = "",
    currentUserAvatarPath: String? = null,
    onOpenProfile: (() -> Unit)? = null,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val model by viewModel.providerModel.collectAsStateWithLifecycle()
    val providerName by viewModel.providerName.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val tokenUsage by viewModel.tokenUsage.collectAsStateWithLifecycle()
    val isScreenAgentEnabled by viewModel.isScreenAgentEnabled.collectAsStateWithLifecycle()
    val jarvisWakeStatus by viewModel.jarvisWakeStatus.collectAsStateWithLifecycle()
    val isRealtimeVoice by viewModel.isRealtimeVoice.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var query by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf(SearchMode.QUICK) }
    var focus by rememberSaveable { mutableStateOf(Focus.ALL) }
    val attachments = remember { mutableStateListOf<Attachment>() }
    var showModeSheet by remember { mutableStateOf(false) }
    var showModelSheet by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showMicRationale by remember { mutableStateOf(false) }
    var startVoiceAfterPerm by remember { mutableStateOf(false) }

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

    var homeOrbState by remember { mutableStateOf(JarvisOrbState.IDLE) }
    var hudTime by remember { mutableStateOf(formatHudTime()) }
    var hudDate by remember { mutableStateOf(formatHudDate()) }
    val recognizer = remember {
        GoogleSpeechHelper.createSpeechRecognizer(context)
    }

    LaunchedEffect(homeOrbState) {
        onMicActiveChanged(homeOrbState == JarvisOrbState.LISTENING)
    }

    DisposableEffect(Unit) {
        onDispose {
            onMicActiveChanged(false)
            runCatching { recognizer?.destroy() }
        }
    }

    LaunchedEffect(lifecycleOwner) {
        while (true) {
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                hudTime = formatHudTime()
                hudDate = formatHudDate()
            }
            delay(30_000L)
        }
    }

    val fallbackAttachmentPrompt = stringResource(CoreR.string.prompt_analyze_attachment)
    val createFilePrefix = stringResource(CoreR.string.prompt_create_file_prefix)
    val aiImagePrefix = stringResource(CoreR.string.prompt_ai_image_prefix)
    val deepResearchPrefix = stringResource(CoreR.string.prompt_deep_research_prefix)
    val quickCodePrompt = stringResource(CoreR.string.prompt_quick_code)
    val quickReminderPrompt = stringResource(CoreR.string.prompt_quick_reminder)

    val submit = {
        val text = query.trim()
        if (text.isNotEmpty() || attachments.isNotEmpty()) {
            val finalPrompt = text.ifEmpty { fallbackAttachmentPrompt }
            viewModel.prepareLaunch(attachments.toList(), focus)
            onSubmit(finalPrompt, mode)
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        homeOrbState = JarvisOrbState.IDLE
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
            if (!spoken.isNullOrBlank()) {
                val combined = if (query.isBlank()) spoken else "$query $spoken"
                query = combined
                viewModel.prepareLaunch(attachments.toList(), focus)
                onSubmit(combined, mode)
            }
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

    fun startHomeVoiceCapture(
        localeTag: String = GoogleSpeechPolicy.PRIMARY_STT_LOCALE,
        attemptedLocales: Set<String> = emptySet(),
    ) {
        if (homeOrbState == JarvisOrbState.LISTENING) {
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
        val sr = recognizer
        if (sr == null) {
            homeOrbState = JarvisOrbState.LISTENING
            val intent = GoogleSpeechHelper.buildRecognitionIntent(localeTag = localeTag)
            runCatching { voiceLauncher.launch(intent) }.onFailure {
                homeOrbState = JarvisOrbState.IDLE
                onOpenVoiceCall()
            }
            return
        }
        runCatching { sr.cancel() }
        homeOrbState = JarvisOrbState.LISTENING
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
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!partial.isNullOrBlank()) query = partial
                }

                override fun onError(error: Int) {
                    homeOrbState = JarvisOrbState.IDLE
                    when (error) {
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                            val fallbackLocale = GoogleSpeechPolicy.nextSttLocale(
                                currentLocale = localeTag,
                                attemptedLocales = nextAttempted,
                            )
                            if (fallbackLocale != null) {
                                startHomeVoiceCapture(
                                    localeTag = fallbackLocale,
                                    attemptedLocales = nextAttempted,
                                )
                            } else {
                                onOpenVoiceCall()
                            }
                        }
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> showMicRationale = true
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            Toast.makeText(context, context.getString(CoreR.string.voice_no_speech_detected), Toast.LENGTH_SHORT).show()
                        }
                        else -> onOpenVoiceCall()
                    }
                }

                override fun onResults(results: Bundle?) {
                    homeOrbState = JarvisOrbState.IDLE
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                    if (spoken.isBlank()) {
                        Toast.makeText(context, context.getString(CoreR.string.voice_no_speech_detected), Toast.LENGTH_SHORT).show()
                    } else {
                        val combined = if (query.isBlank() || query == spoken) spoken else "$query $spoken"
                        query = combined
                        viewModel.prepareLaunch(attachments.toList(), focus)
                        onSubmit(combined, mode)
                    }
                }
            },
        )
        runCatching { sr.startListening(intent) }.onFailure {
            homeOrbState = JarvisOrbState.IDLE
            onOpenVoiceCall()
        }
    }

    LaunchedEffect(startVoiceAfterPerm) {
        if (startVoiceAfterPerm) {
            startVoiceAfterPerm = false
            delay(220L)
            startHomeVoiceCapture()
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
        ) {
            // Header: menu, logo + wordmark, token pill, settings (mockup)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = onOpenMenu,
                    modifier = Modifier.testTag("home_menu_button"),
                ) {
                    Icon(
                        Icons.Default.Menu,
                        contentDescription = stringResource(CoreR.string.home_open_menu),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                UzStarLogo(size = 30.dp)
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(CoreR.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                // Live Token Usage Pill -> opens Token Control in Settings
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
                        .height(36.dp)
                        .clip(CircleShape)
                        .testTag("home_token_pill")
                        .clickable(onClick = onOpenSettings),
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Default.DataUsage,
                            contentDescription = stringResource(CoreR.string.token_section_title),
                            tint = if (tokenUsage.isBudgetExceeded) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            stringResource(CoreR.string.token_pill_label, formatHomeTokens(tokenUsage.totalTokens)),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (tokenUsage.isBudgetExceeded) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onBackground
                            },
                            maxLines = 1,
                        )
                    }
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_settings_button"),
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = stringResource(CoreR.string.settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Model cards strip — real models of the active provider (mockup style)
            val chatModelCards = remember(capabilities.models) {
                capabilities.models
                    .filter { !it.isAudioStt && !it.isAudioTts && !it.supportsImageOutput }
                    .ifEmpty { capabilities.models }
                    .take(8)
            }
            if (chatModelCards.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    chatModelCards.forEach { m ->
                        val selected = m.id.equals(model, ignoreCase = true)
                        val cardShape = RoundedCornerShape(16.dp)
                        Surface(
                            shape = cardShape,
                            color = if (selected) UzAccents.ObsidianCard else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (selected) UzAccents.Violet.copy(alpha = 0.85f) else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .height(60.dp)
                                .widthIn(max = 176.dp)
                                .clip(cardShape)
                                .testTag(if (selected) "provider_status_chip" else "home_model_card")
                                .clickable {
                                    if (selected) showModelSheet = true else viewModel.selectModel(m.id)
                                },
                        ) {
                            Column(
                                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) UzAccents.Cyan else MaterialTheme.colorScheme.onSurfaceVariant),
                                    )
                                    Text(
                                        m.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                }
                                Text(
                                    if (selected) {
                                        stringResource(CoreR.string.model_active)
                                    } else {
                                        providerName.ifBlank { stringResource(CoreR.string.provider_none) }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) UzAccents.Cyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    val allShape = RoundedCornerShape(16.dp)
                    Surface(
                        shape = allShape,
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .height(60.dp)
                            .clip(allShape)
                            .clickable { showModelSheet = true }
                            .testTag("home_all_models_chip"),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Default.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                stringResource(CoreR.string.home_models_all),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Top JARVIS status indicators (Wake word, Mic button, Screen agent, Voice mode)
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val (wakeLabel, wakeColor) = when (jarvisWakeStatus) {
                    JarvisWakeStatus.ACTIVE -> stringResource(CoreR.string.jarvis_status_wake_active) to JarvisColors.Success
                    JarvisWakeStatus.NEEDS_KEY -> stringResource(CoreR.string.jarvis_status_wake_needs_key) to JarvisColors.Warning
                    JarvisWakeStatus.MISSING_MODEL -> stringResource(CoreR.string.jarvis_status_wake_missing_model) to JarvisColors.Warning
                    JarvisWakeStatus.DISABLED -> stringResource(CoreR.string.jarvis_status_wake_off) to JarvisColors.Warning
                }
                JarvisStatusPill(
                    label = wakeLabel,
                    dotColor = wakeColor,
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_wake_status_pill"),
                )
                JarvisStatusPill(
                    label = stringResource(CoreR.string.jarvis_status_mic_ready),
                    dotColor = JarvisColors.Success,
                    onClick = { startHomeVoiceCapture() },
                    modifier = Modifier.testTag("home_mic_status_pill"),
                )
                JarvisStatusPill(
                    label = stringResource(
                        if (isScreenAgentEnabled) CoreR.string.jarvis_status_agent_on else CoreR.string.jarvis_status_agent_off,
                    ),
                    dotColor = if (isScreenAgentEnabled) JarvisColors.Success else JarvisColors.Error,
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_agent_status_pill"),
                )
                JarvisStatusPill(
                    label = stringResource(
                        CoreR.string.home_mode_prefix,
                        stringResource(
                            if (isRealtimeVoice) CoreR.string.jarvis_voice_mode_realtime else CoreR.string.jarvis_voice_mode_standard,
                        ),
                    ),
                    dotColor = if (isRealtimeVoice) JarvisColors.Accent else JarvisColors.Warning,
                    onClick = onOpenVoiceCall,
                    modifier = Modifier.testTag("home_voice_mode_pill"),
                )
            }

            // Calm Airy Center Canvas
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val orbStatusLabel = stringResource(
                    when (homeOrbState) {
                        JarvisOrbState.IDLE -> CoreR.string.orb_status_ready
                        JarvisOrbState.LISTENING -> CoreR.string.orb_status_listening
                        JarvisOrbState.THINKING -> CoreR.string.orb_status_thinking
                        JarvisOrbState.SPEAKING -> CoreR.string.orb_status_speaking
                        JarvisOrbState.AWAITING_CONFIRMATION -> CoreR.string.orb_status_confirming
                        JarvisOrbState.BLOCKED -> CoreR.string.orb_status_blocked
                        JarvisOrbState.ERROR -> CoreR.string.orb_status_error
                    },
                )
                Text(
                    text = orbStatusLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = when (homeOrbState) {
                        JarvisOrbState.LISTENING -> JarvisColors.Accent
                        JarvisOrbState.SPEAKING -> JarvisColors.Success
                        JarvisOrbState.AWAITING_CONFIRMATION -> JarvisColors.Warning
                        JarvisOrbState.BLOCKED -> JarvisColors.Error
                        JarvisOrbState.ERROR -> JarvisColors.OrbErrorMuted
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(10.dp))

                JarvisOrb(
                    state = homeOrbState,
                    size = 164.dp,
                    contentDescriptionText = orbStatusLabel,
                    onClick = onOpenVoiceCall,
                    modifier = Modifier.testTag("home_jarvis_orb"),
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    stringResource(CoreR.string.home_headline),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    stringResource(CoreR.string.home_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )

                if (model == null) {
                    Spacer(Modifier.height(20.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .testTag("home_setup_banner")
                            .clickable(onClick = onOpenSettings),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    stringResource(CoreR.string.home_setup_banner_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    stringResource(CoreR.string.home_setup_banner_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                            ) {
                                Text(
                                    stringResource(CoreR.string.home_setup_banner_cta),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

            }

            // Bottom Floating Input Capsule
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 14.dp, top = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (homeOrbState != JarvisOrbState.IDLE) {
                    JarvisStopButton(
                        label = stringResource(CoreR.string.jarvis_stop_label),
                        onClick = {
                            runCatching { recognizer?.cancel() }
                            homeOrbState = JarvisOrbState.IDLE
                        },
                        testTag = "home_stop_button",
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
                if (attachments.isNotEmpty()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        attachments.forEach { att ->
                            InputChip(
                                selected = true,
                                onClick = { attachments.remove(att) },
                                label = { Text(att.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = stringResource(CoreR.string.delete),
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                        }
                    }
                }

                    // Lightweight Minimalist Suggestion Pills
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SuggestionChipPill(
                            icon = Icons.Default.AutoAwesome,
                            label = stringResource(CoreR.string.tile_ai_image),
                            onClick = { query = aiImagePrefix },
                        )
                        SuggestionChipPill(
                            icon = Icons.Default.Description,
                            label = stringResource(CoreR.string.tile_create_file),
                            onClick = { query = createFilePrefix },
                        )
                        SuggestionChipPill(
                            icon = Icons.Default.Code,
                            label = stringResource(CoreR.string.quick_cap_code),
                            onClick = { query = quickCodePrompt },
                        )
                        SuggestionChipPill(
                            icon = Icons.Default.Public,
                            label = stringResource(CoreR.string.mode_deep),
                            onClick = {
                                mode = SearchMode.DEEP
                                focus = Focus.ACADEMIC
                                query = deepResearchPrefix
                            },
                        )
                        SuggestionChipPill(
                            icon = Icons.Default.NotificationsActive,
                            label = stringResource(CoreR.string.quick_cap_tools),
                            onClick = { query = quickReminderPrompt },
                        )
                    }

                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 40.dp)
                                .padding(end = 8.dp),
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    stringResource(CoreR.string.home_hint),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onBackground,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                maxLines = 6,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { submit() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_query_input"),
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
                                        modifier = Modifier.testTag("home_attach_menu_button"),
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
                                            modifier = Modifier.testTag("home_attach_image"),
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
                                            modifier = Modifier.testTag("home_attach_file"),
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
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
                                            tint = MaterialTheme.colorScheme.onBackground,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            stringResource(mode.labelRes()),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                        Icon(
                                            Icons.Default.ExpandMore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                IconButton(
                                    onClick = { startHomeVoiceCapture() },
                                    modifier = Modifier.testTag("home_voice_input"),
                                ) {
                                    val micListening = homeOrbState == JarvisOrbState.LISTENING
                                    Icon(
                                        if (micListening) Icons.Default.Stop else Icons.Default.Mic,
                                        contentDescription = stringResource(CoreR.string.action_voice_input),
                                        tint = if (micListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }

                                IconButton(
                                    onClick = onOpenVoiceCall,
                                    modifier = Modifier.testTag("home_live_voice_button"),
                                ) {
                                    Icon(
                                        Icons.Default.GraphicEq,
                                        contentDescription = stringResource(CoreR.string.voice_call_button),
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }

                                val canSend = query.isNotBlank() || attachments.isNotEmpty()
                                val sendShape = RoundedCornerShape(14.dp)
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(sendShape)
                                        .then(
                                            if (canSend) {
                                                Modifier.background(
                                                    Brush.horizontalGradient(listOf(UzAccents.Amber, UzAccents.Violet)),
                                                    sendShape,
                                                )
                                            } else {
                                                Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, sendShape)
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    IconButton(
                                        onClick = { submit() },
                                        enabled = canSend,
                                        modifier = Modifier.testTag("home_send_button"),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Send,
                                            contentDescription = stringResource(CoreR.string.home_send),
                                            tint = if (canSend) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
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

    if (showModeSheet) {
        ModalBottomSheet(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showModeSheet = false },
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
                            selected = focus == f,
                            onClick = { focus = f },
                            label = { Text(stringResource(f.labelRes())) },
                        )
                    }
                }
            }
        }
    }

    if (showModelSheet) {
        ModalBottomSheet(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showModelSheet = false },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(CoreR.string.model_switch_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val chatModels = remember(capabilities.models) {
                    capabilities.models.filter { !it.isAudioStt && !it.isAudioTts && !it.supportsImageOutput }
                        .ifEmpty { capabilities.models }
                }
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(chatModels, key = { it.id }) { m ->
                        val selected = m.id.equals(model, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.selectModel(m.id)
                                    showModelSheet = false
                                },
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    m.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp),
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
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(CoreR.string.drawer_api_settings))
                }
            }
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
                        .testTag("home_mic_rationale_allow"),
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

@Composable
private fun SuggestionChipPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatHudTime(): String =
    SimpleDateFormat("HH:mm", Locale.US).format(Date())

private fun formatHudDate(): String =
    SimpleDateFormat("d MMM, EEE", Locale("uz", "UZ")).format(Date())

private fun formatHomeTokens(tokens: Long): String = when {
    tokens >= 1_000_000L -> String.format(Locale.US, "%.1fM", tokens / 1_000_000f)
    tokens >= 1_000L -> String.format(Locale.US, "%.1fK", tokens / 1_000f)
    else -> tokens.toString()
}

@StringRes
private fun SearchMode.labelRes(): Int = when (this) {
    SearchMode.QUICK -> CoreR.string.mode_quick
    SearchMode.PRO -> CoreR.string.mode_pro
    SearchMode.DEEP -> CoreR.string.mode_deep
}

@StringRes
private fun Focus.labelRes(): Int = when (this) {
    Focus.ALL -> CoreR.string.focus_all
    Focus.ACADEMIC -> CoreR.string.focus_academic
    Focus.NEWS -> CoreR.string.focus_news
    Focus.FINANCE -> CoreR.string.focus_finance
    Focus.VIDEO -> CoreR.string.focus_video
    Focus.SOCIAL -> CoreR.string.focus_social
}
