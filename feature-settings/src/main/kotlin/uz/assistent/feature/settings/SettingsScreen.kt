package uz.assistent.feature.settings

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import uz.assistent.data.briefing.BriefingStore
import uz.assistent.data.briefing.DailyBriefingService
import uz.assistent.data.routines.RoutineStore
import uz.assistent.domain.model.BriefingConfig
import uz.assistent.domain.model.PromptLang
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.NumberFormat
import java.util.Locale
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.emptyFlow
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.components.UzTopBar
import uz.assistent.core.ui.AvatarStorage
import uz.assistent.core.ui.components.ObsidianGradientCard
import uz.assistent.core.ui.components.UzPrimaryCta
import uz.assistent.core.ui.components.UserInitialsAvatar
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.core.ui.theme.UzAccents
import uz.assistent.domain.auth.AuthValidation
import uz.assistent.domain.auth.UserAccount
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.SttMode
import uz.assistent.domain.model.ThemeStyle
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.TtsProviderType
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.tools.ApiConfigPolicy

internal val QuickPresets = ApiConfigPolicy.Presets

internal val BudgetOptions = listOf(
    0L to CoreR.string.token_budget_unlimited,
    50_000L to null,
    200_000L to null,
    1_000_000L to null,
)

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenConnectedApps: () -> Unit = {},
    currentUser: UserAccount? = null,
    onUpdateProfile: ((name: String, avatarPath: String?) -> Unit)? = null,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val isScreenAgentEnabled by viewModel.isScreenAgentEnabled.collectAsStateWithLifecycle()
    val ai by viewModel.ai.collectAsStateWithLifecycle()
    val voiceConfig by viewModel.voice.collectAsStateWithLifecycle()
    val sttConfig by viewModel.stt.collectAsStateWithLifecycle()
    val activeProviderName by viewModel.activeProviderName.collectAsStateWithLifecycle()
    val isUsingFallback by viewModel.isUsingFallback.collectAsStateWithLifecycle()
    val wakeWordConfig by viewModel.wakeWordConfig.collectAsStateWithLifecycle()
    val isWakeWordListening by viewModel.isWakeWordListening.collectAsStateWithLifecycle()
    val isWakeWordLoading by viewModel.isWakeWordLoading.collectAsStateWithLifecycle()
    val wakeWordError by viewModel.wakeWordError.collectAsStateWithLifecycle()
    val wakeWordAssetPresent by viewModel.wakeWordAssetPresent.collectAsStateWithLifecycle()
    val batteryOptimizationIgnored by viewModel.batteryOptimizationIgnored.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val modelProfiles by viewModel.modelProfiles.collectAsStateWithLifecycle()
    val tokenUsage by viewModel.tokenUsage.collectAsStateWithLifecycle()
    val memories by viewModel.memoryFacts.collectAsStateWithLifecycle()
    val searchConfig by viewModel.search.collectAsStateWithLifecycle()
    val githubConfig by viewModel.github.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshScreenAgentStatus()
                viewModel.refreshWakeWordStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Write-only input: saved key is never loaded back into UI TextField state
    var apiKey by remember { mutableStateOf("") }
    var baseUrl by remember(ai.baseUrl) { mutableStateOf(ai.baseUrl) }
    var model by remember(ai.model) { mutableStateOf(ai.model) }
    var showDeleteKeyDialog by remember { mutableStateOf(false) }
    var showFallbacks by rememberSaveable { mutableStateOf(false) }
    var showAddModelDialog by remember { mutableStateOf(false) }
    var showModelPickerDialog by remember { mutableStateOf(false) }
    var newMemory by remember { mutableStateOf("") }

    val briefingStore = remember { BriefingStore(context) }
    var briefingCfg by remember { mutableStateOf(briefingStore.get()) }
    var briefingRunning by remember { mutableStateOf(false) }
    var tavilyDraft by remember { mutableStateOf("") }
    var ghTokenDraft by remember { mutableStateOf("") }
    var ghUsername by remember(githubConfig.defaultUsername) { mutableStateOf(githubConfig.defaultUsername) }
    var savedToast by remember { mutableStateOf(false) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var editedName by remember(currentUser?.name) { mutableStateOf(currentUser?.name.orEmpty()) }
    var editedNameError by remember { mutableStateOf<String?>(null) }

    val uiScope = rememberCoroutineScope()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uiScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = viewModel.exportBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("stream")
                }.isSuccess
            }
            Toast.makeText(
                context,
                context.getString(if (ok) CoreR.string.backup_exported else CoreR.string.backup_import_error),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uiScope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            }
            if (raw.isNullOrBlank()) {
                Toast.makeText(context, context.getString(CoreR.string.backup_import_error), Toast.LENGTH_SHORT).show()
                return@launch
            }
            val count = viewModel.importBackupJson(raw).getOrNull()
            val msg = if (count != null) {
                context.getString(CoreR.string.backup_imported, count)
            } else {
                context.getString(CoreR.string.backup_import_error)
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }
    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val user = currentUser ?: return@rememberLauncherForActivityResult
        if (uri == null || onUpdateProfile == null) return@rememberLauncherForActivityResult
        uiScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                AvatarStorage.savePickedAvatar(
                    context = context,
                    userId = user.id,
                    uri = uri,
                    oldAvatarPath = user.avatarPath,
                )
            }
            if (savedPath != null) {
                onUpdateProfile(user.name, savedPath)
                Toast.makeText(
                    context,
                    context.getString(CoreR.string.profile_avatar_saved),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                Toast.makeText(
                    context,
                    context.getString(CoreR.string.profile_avatar_error),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val effectiveApiKey = apiKey.trim().ifBlank { ai.apiKey.trim() }
    val providerLabel = remember(capabilities.providerName, baseUrl) {
        capabilities.providerName.ifBlank { viewModel.providerDisplayName(baseUrl) }
    }

    // Avtomatik ulanish aniqlash: sozlamalar ochilganda saqlangan API tekshiriladi
    LaunchedEffect(ai.baseUrl, ai.apiKey) {
        val normalized = ai.baseUrl.trim().trimEnd('/')
        if (ai.isUsable && capabilities.baseUrl.trim().trimEnd('/') != normalized) {
            viewModel.detectCapabilities(ai.baseUrl, ai.model, ai.apiKey)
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
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            UzTopBar(
                title = stringResource(CoreR.string.settings),
                onBack = onBack,
                trailing = {
                    Button(
                        onClick = {
                            viewModel.saveAi(baseUrl, model, effectiveApiKey)
                            viewModel.detectCapabilities(baseUrl, model, effectiveApiKey)
                            apiKey = ""
                            savedToast = true
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_save_button"),
                    ) {
                        if (savedToast) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(stringResource(if (savedToast) CoreR.string.saved else CoreR.string.save))
                    }
                },
            )

            if (currentUser != null) {
                Spacer(Modifier.height(12.dp))
                ObsidianGradientCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_profile_header_card"),
                    cornerRadius = 22.dp,
                    borderAlpha = 0.72f,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable(enabled = onUpdateProfile != null) {
                                    avatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                }
                                .testTag("settings_avatar_picker_button"),
                        ) {
                            UserInitialsAvatar(
                                initials = currentUser.initials,
                                size = 62.dp,
                                avatarPath = currentUser.avatarPath,
                                contentDesc = stringResource(CoreR.string.profile_change_avatar),
                            )
                            if (onUpdateProfile != null) {
                                Surface(
                                    shape = CircleShape,
                                    color = UzAccents.ObsidianCard,
                                    border = BorderStroke(1.dp, UzAccents.Cyan),
                                    modifier = Modifier
                                        .size(22.dp)
                                        .align(Alignment.BottomEnd),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.CameraAlt,
                                            contentDescription = null,
                                            tint = UzAccents.Cyan,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = currentUser.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(
                                    if (onUpdateProfile != null) CoreR.string.profile_change_avatar else CoreR.string.auth_local_badge,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = UzAccents.Cyan,
                            )
                        }
                        if (onUpdateProfile != null) {
                            IconButton(
                                onClick = {
                                    editedName = currentUser.name
                                    editedNameError = null
                                    showEditNameDialog = true
                                },
                                modifier = Modifier.testTag("settings_edit_profile_name_button"),
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = stringResource(CoreR.string.profile_edit_title),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            SettingsGroupHeader(stringResource(CoreR.string.settings_group_ai))

            // Qo'lda sozlanadigan yagona API bo'limi
            SectionCard(
                title = stringResource(CoreR.string.api_section_title),
                statusColor = when {
                    ai.apiKey.isNotBlank() && capabilities.tested && capabilities.reachable -> JarvisColors.Success
                    ai.apiKey.isNotBlank() && capabilities.tested && !capabilities.reachable -> JarvisColors.Error
                    ai.apiKey.isNotBlank() -> JarvisColors.Warning
                    else -> JarvisColors.Error
                },
                statusLabel = stringResource(
                    when {
                        ai.apiKey.isNotBlank() && capabilities.tested && capabilities.reachable -> CoreR.string.status_connected
                        ai.apiKey.isNotBlank() && capabilities.tested && !capabilities.reachable -> CoreR.string.status_failed
                        ai.apiKey.isNotBlank() -> CoreR.string.status_saved
                        else -> CoreR.string.status_no_key
                    },
                ),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(CoreR.string.api_auto_summary_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it; savedToast = false },
                        modifier = Modifier.fillMaxWidth().testTag("settings_base_url"),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(stringResource(CoreR.string.field_base_url)) },
                        placeholder = { Text("https://api.openai.com/v1") },
                    )

                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it; savedToast = false },
                        modifier = Modifier.fillMaxWidth().testTag("settings_model"),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(stringResource(CoreR.string.field_model)) },
                        placeholder = { Text("gpt-4o-mini") },
                    )

                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            savedToast = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_api_key"),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        leadingIcon = {
                            Icon(
                                Icons.Default.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = { Text(stringResource(CoreR.string.field_api_key)) },
                        placeholder = {
                            Text(
                                stringResource(CoreR.string.api_key_placeholder),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        visualTransformation = PasswordVisualTransformation(),
                    )

                    if (ai.apiKey.isNotBlank()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(
                                    CoreR.string.api_key_masked_summary,
                                    ApiConfigPolicy.maskApiKey(ai.apiKey),
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = { showDeleteKeyDialog = true },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("settings_delete_api_key"),
                            ) {
                                Text(
                                    stringResource(CoreR.string.api_key_delete_button),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(CoreR.string.api_key_empty_message),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    ProviderCapabilitiesCard(
                        capabilities = capabilities,
                        providerLabel = providerLabel,
                        activeModel = model.ifBlank { ai.model },
                        activeBaseUrl = baseUrl,
                        activeProviderName = activeProviderName,
                        isUsingFallback = isUsingFallback,
                        isConfigured = effectiveApiKey.isNotBlank() || VoiceConfig.isLocalUrl(baseUrl),
                        onDetect = {
                            viewModel.saveAi(baseUrl, model, effectiveApiKey)
                            viewModel.detectCapabilities(baseUrl, model, effectiveApiKey)
                        },
                        onOpenPicker = { showModelPickerDialog = true },
                    )
                }
            }

            VoiceAndSttSettingsCard(
                voiceConfig = voiceConfig,
                sttConfig = sttConfig,
                discoveredTtsModel = capabilities.ttsModel,
                discoveredSttModel = capabilities.sttModel,
                onSaveVoice = viewModel::saveVoiceConfig,
                onClearVoiceKey = viewModel::clearVoiceApiKey,
                onSaveStt = viewModel::saveSttConfig,
                onClearSttKey = viewModel::clearSttApiKey,
            )

            SettingsGroupHeader(stringResource(CoreR.string.settings_group_security))

            // 2. TOKEN CONTROL SECTION
            SectionCard(
                title = stringResource(CoreR.string.token_section_title),
                statusColor = if (tokenUsage.isBudgetExceeded) JarvisColors.Error else JarvisColors.Success,
                statusLabel = stringResource(if (tokenUsage.isBudgetExceeded) CoreR.string.status_limit else CoreR.string.status_active),
            ) {
                TokenControlCard(
                    usage = tokenUsage,
                    onSelectBudget = viewModel::setTokenBudget,
                    onReset = viewModel::resetTokenUsage,
                )
            }

            SettingsGroupHeader(stringResource(CoreR.string.settings_group_app))

            // 4. SYSTEM TOGGLES (No Theme / Dark Mode clutter)
            SectionCard(
                title = stringResource(CoreR.string.settings_general_title),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(CoreR.string.settings_theme_mode),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DarkMode.entries.forEach { mode ->
                            FilterChip(
                                selected = s.darkMode == mode,
                                onClick = { viewModel.setDarkMode(mode) },
                                label = { Text(mode.name) },
                            )
                        }
                    }
                    Text(
                        stringResource(CoreR.string.settings_theme_style),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ThemeStyle.MONO to "Obsidian", ThemeStyle.TEAL to "Teal").forEach { (style, label) ->
                            FilterChip(
                                selected = s.themeStyle == style,
                                onClick = { viewModel.setThemeStyle(style) },
                                label = { Text(label) },
                            )
                        }
                    }
                    Text(
                        stringResource(CoreR.string.response_language_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = s.responseLanguage == lang,
                                onClick = { viewModel.setResponseLanguage(lang) },
                                label = { Text(lang.label()) },
                            )
                        }
                    }
                    ToggleRow(
                        label = stringResource(CoreR.string.toggle_agent_tools),
                        checked = s.agentToolsEnabled,
                        onCheckedChange = viewModel::setAgentToolsEnabled,
                    )
                    ToggleRow(
                        label = stringResource(CoreR.string.toggle_web_fallback),
                        checked = s.webSearchFallbackEnabled,
                        onCheckedChange = viewModel::setWebSearchFallbackEnabled,
                    )
                    ToggleRow(
                        label = stringResource(CoreR.string.toggle_stream_animations),
                        checked = s.streamAnimationsEnabled,
                        onCheckedChange = viewModel::setStreamAnimationsEnabled,
                    )
                    ToggleRow(
                        label = stringResource(CoreR.string.toggle_auto_speak),
                        checked = s.autoSpeakReplies,
                        onCheckedChange = viewModel::setAutoSpeakReplies,
                    )
                    ToggleRow(
                        label = stringResource(CoreR.string.toggle_multi_agent),
                        checked = s.multiAgentEnabled,
                        onCheckedChange = viewModel::setMultiAgentEnabled,
                    )
                    ToggleRow(
                        label = stringResource(CoreR.string.toggle_screen_indicator),
                        checked = s.screenIndicatorEnabled,
                        onCheckedChange = viewModel::setScreenIndicatorEnabled,
                    )
                }
            }

            BlockedAppsCard(
                blockedApps = s.blockedApps,
                onAddBlockedApp = { viewModel.setBlockedApp(it, true) },
                onRemoveBlockedApp = { viewModel.setBlockedApp(it, false) },
                onResetBlockedApps = viewModel::resetBlockedApps,
            )

            SectionCard(
                title = stringResource(CoreR.string.settings_memory) + " (${memories.size})",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = newMemory,
                            onValueChange = { newMemory = it },
                            placeholder = { Text(stringResource(CoreR.string.memory_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        UzPrimaryCta(
                            text = stringResource(CoreR.string.memory_add),
                            onClick = {
                                if (newMemory.isNotBlank()) {
                                    viewModel.addMemory(newMemory.trim())
                                    newMemory = ""
                                }
                            },
                            enabled = newMemory.isNotBlank(),
                        )
                    }
                    if (memories.isEmpty()) {
                        Text(
                            stringResource(CoreR.string.memory_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        memories.forEach { fact ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    fact.fact,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { viewModel.deleteMemory(fact.id) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = stringResource(CoreR.string.delete),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SectionCard(
                title = "Daily briefing",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Yoqish", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = briefingCfg.enabled, onCheckedChange = { v ->
                            val next = briefingCfg.copy(enabled = v)
                            briefingCfg = next
                            briefingStore.save(next)
                        })
                    }
                    OutlinedTextField(
                        value = "${briefingCfg.hour.toString().padStart(2, '0')}:${briefingCfg.minute.toString().padStart(2, '0')}",
                        onValueChange = { txt ->
                            val parts = txt.split(":")
                            val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23)
                            val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59)
                            if (h != null && m != null) {
                                val next = briefingCfg.copy(hour = h, minute = m)
                                briefingCfg = next
                                briefingStore.save(next)
                            }
                        },
                        label = { Text("Vaqt (HH:mm)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = briefingCfg.city,
                        onValueChange = { v ->
                            val next = briefingCfg.copy(city = v)
                            briefingCfg = next
                            briefingStore.save(next)
                        },
                        label = { Text("Shahar") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Yangiliklar", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = briefingCfg.includeNews, onCheckedChange = { v ->
                            val next = briefingCfg.copy(includeNews = v)
                            briefingCfg = next
                            briefingStore.save(next)
                        })
                    }
                    if (briefingCfg.lastSummary.isNotBlank()) {
                        Text(briefingCfg.lastSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    }
                    UzPrimaryCta(
                        text = if (briefingRunning) "Tayyorlanmoqda..." else "Hozir brifing tuzish",
                        onClick = {
                            briefingRunning = true
                            uiScope.launch {
                                try {
                                    val svc = DailyBriefingService(
                                        context,
                                        null,
                                        null,
                                        object : uz.assistent.domain.ai.MemoryRepository {
                                            override fun facts() = kotlinx.coroutines.flow.emptyFlow<List<uz.assistent.domain.model.MemoryFact>>()
                                            override suspend fun snapshot() = emptyList<uz.assistent.domain.model.MemoryFact>()
                                            override suspend fun add(fact: String): Long = 1L
                                            override suspend fun delete(id: Long) = Unit
                                            override suspend fun clear() = Unit
                                        },
                                        RoutineStore(context),
                                        briefingStore,
                                    )
                                    val next = svc.generateDailyBriefing(PromptLang.UZ)
                                    briefingCfg = next
                                } finally {
                                    briefingRunning = false
                                }
                            }
                        },
                        enabled = !briefingRunning,
                    )
                }
            }

            SectionCard(
                title = stringResource(CoreR.string.settings_search_github_title),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = tavilyDraft,
                        onValueChange = { tavilyDraft = it },
                        placeholder = {
                            Text(
                                if (searchConfig.tavilyKey.isNotBlank()) {
                                    ApiConfigPolicy.maskApiKey(searchConfig.tavilyKey)
                                } else {
                                    stringResource(CoreR.string.settings_tavily_hint)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = ghTokenDraft,
                        onValueChange = { ghTokenDraft = it },
                        placeholder = {
                            Text(
                                if (githubConfig.token.isNotBlank()) {
                                    ApiConfigPolicy.maskApiKey(githubConfig.token)
                                } else {
                                    stringResource(CoreR.string.settings_github_token_hint)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = ghUsername,
                        onValueChange = { ghUsername = it },
                        placeholder = { Text(stringResource(CoreR.string.settings_github_user_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    UzPrimaryCta(
                        text = stringResource(CoreR.string.save),
                        onClick = {
                            viewModel.saveSearchKey(tavilyDraft)
                            viewModel.saveGitHub(ghTokenDraft, ghUsername)
                            tavilyDraft = ""
                            ghTokenDraft = ""
                            Toast.makeText(context, context.getString(CoreR.string.saved), Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }

            SettingsGroupHeader(stringResource(CoreR.string.settings_group_system))

            SectionCard(
                title = stringResource(CoreR.string.backup_title),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(CoreR.string.backup_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { exportBackupLauncher.launch("uzassistent-backup.json") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_backup_export"),
                    ) {
                        Text(stringResource(CoreR.string.backup_export))
                    }
                    OutlinedButton(
                        onClick = { importBackupLauncher.launch(arrayOf("application/json", "text/plain")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_backup_import"),
                    ) {
                        Text(stringResource(CoreR.string.backup_import))
                    }
                }
            }

            SectionCard(
                title = stringResource(CoreR.string.settings_about_title),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        stringResource(CoreR.string.settings_about_version),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    val ctx = LocalContext.current
                    val versionName = remember {
                        runCatching {
                            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
                        }.getOrNull().orEmpty()
                    }
                    Text(
                        versionName,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }


            Spacer(Modifier.height(36.dp))
        }
    }

    if (showEditNameDialog && currentUser != null && onUpdateProfile != null) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showEditNameDialog = false },
            title = { Text(stringResource(CoreR.string.profile_edit_title)) },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = {
                        editedName = it
                        editedNameError = null
                    },
                    singleLine = true,
                    isError = editedNameError != null,
                    supportingText = editedNameError?.let { err -> { Text(err) } },
                    label = { Text(stringResource(CoreR.string.auth_name_label)) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_edit_name_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = editedName.trim()
                        if (trimmed.isEmpty()) {
                            editedNameError = AuthValidation.MSG_NAME_EMPTY
                            return@Button
                        }
                        showEditNameDialog = false
                        onUpdateProfile(trimmed, currentUser.avatarPath)
                        Toast.makeText(
                            context,
                            context.getString(CoreR.string.profile_name_updated),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_edit_name_save_button"),
                ) {
                    Text(stringResource(CoreR.string.save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditNameDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }


    if (showModelPickerDialog) {
        DiscoveredModelPickerDialog(
            models = capabilities.models,
            currentModel = model.ifBlank { ai.model },
            onSelect = { picked ->
                viewModel.selectModel(picked.id)
                model = picked.id
                showModelPickerDialog = false
            },
            onDismiss = { showModelPickerDialog = false },
        )
    }

    if (showDeleteKeyDialog) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showDeleteKeyDialog = false },
            title = { Text(stringResource(CoreR.string.api_key_delete_title)) },
            text = { Text(stringResource(CoreR.string.api_key_delete_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteKeyDialog = false
                        apiKey = ""
                        viewModel.clearApiKey()
                        Toast.makeText(
                            context,
                            context.getString(CoreR.string.api_key_deleted_toast),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("settings_delete_api_key_confirm"),
                ) {
                    Text(stringResource(CoreR.string.delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteKeyDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }

}
