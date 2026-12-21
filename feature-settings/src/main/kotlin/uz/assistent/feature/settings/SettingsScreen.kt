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
import androidx.compose.material.icons.automirrored.filled.Logout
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.NumberFormat
import java.util.Locale
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.AvatarStorage
import uz.assistent.core.ui.components.ObsidianGradientCard
import uz.assistent.core.ui.components.UserInitialsAvatar
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.core.ui.theme.UzAccents
import uz.assistent.domain.auth.AuthValidation
import uz.assistent.domain.auth.UserAccount
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.SttMode
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.TtsProviderType
import uz.assistent.domain.model.VoiceConfig
import uz.assistent.domain.tools.ApiConfigPolicy

private val QuickPresets = ApiConfigPolicy.Presets

private val BudgetOptions = listOf(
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
    onSignOut: (() -> Unit)? = null,
    onUpdateProfile: ((name: String, avatarPath: String?) -> Unit)? = null,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val account by viewModel.accountProfile.collectAsStateWithLifecycle()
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

    var profileName by remember(account.displayName) { mutableStateOf(account.displayName) }
    var profileEmail by remember(account.email) { mutableStateOf(account.email) }
    var profilePhone by remember(account.phone) { mutableStateOf(account.phone) }
    var profileBio by remember(account.roleOrBio) { mutableStateOf(account.roleOrBio) }

    // Write-only input: saved key is never loaded back into UI TextField state
    var apiKey by remember { mutableStateOf("") }
    var baseUrl by remember(ai.baseUrl) { mutableStateOf(ai.baseUrl) }
    var model by remember(ai.model) { mutableStateOf(ai.model) }
    var showDeleteKeyDialog by remember { mutableStateOf(false) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var showFallbacks by rememberSaveable { mutableStateOf(false) }
    var showAddModelDialog by remember { mutableStateOf(false) }
    var showModelPickerDialog by remember { mutableStateOf(false) }
    var newMemory by remember { mutableStateOf("") }
    var savedToast by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var editedName by remember(currentUser?.name) { mutableStateOf(currentUser?.name.orEmpty()) }
    var editedNameError by remember { mutableStateOf<String?>(null) }

    val uiScope = rememberCoroutineScope()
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
    val detectedByKey = remember(apiKey) { viewModel.detectProviderForKey(apiKey) }
    val providerLabel = remember(capabilities.providerName, detectedByKey, baseUrl) {
        capabilities.providerName.ifBlank {
            detectedByKey?.name ?: viewModel.providerDisplayName(baseUrl)
        }
    }

    // Automatically recognize provider & connect when user enters/pastes a new known key
    LaunchedEffect(apiKey) {
        val clean = apiKey.trim()
        if (clean.length >= 16 && clean != ai.apiKey.trim()) {
            val detected = viewModel.detectProviderForKey(clean)
            if (detected != null) {
                delay(450)
                baseUrl = detected.baseUrl
                if (model.isBlank() || ai.baseUrl != detected.baseUrl) {
                    model = detected.defaultModel
                }
                viewModel.autoConnectKey(clean, detected.baseUrl, model)
                apiKey = ""
                savedToast = true
            }
        }
    }

    val unknownFormat = apiKey.trim().length >= 12 && detectedByKey == null && baseUrl.isBlank()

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
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(CoreR.string.back),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Text(
                        stringResource(CoreR.string.settings),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Button(
                    onClick = {
                        if (effectiveApiKey.isBlank() && !VoiceConfig.isLocalUrl(baseUrl)) {
                            viewModel.detectCapabilities(baseUrl, model, "")
                            savedToast = false
                        } else {
                            viewModel.autoConnectKey(effectiveApiKey, baseUrl, model)
                            apiKey = ""
                            savedToast = true
                        }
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
            }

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
                                text = currentUser.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

            // 1. SINGLE AUTO-DETECTING API SECTION
            SectionCard(
                title = stringResource(CoreR.string.api_section_title),
                statusColor = when {
                    ai.apiKey.isNotBlank() && capabilities.tested -> JarvisColors.Success
                    ai.apiKey.isNotBlank() -> JarvisColors.Warning
                    else -> JarvisColors.Error
                },
                statusLabel = stringResource(
                    when {
                        ai.apiKey.isNotBlank() && capabilities.tested -> CoreR.string.status_connected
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

                    if (detectedByKey != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.tertiary),
                                )
                                Text(
                                    stringResource(CoreR.string.api_provider_detected, detectedByKey.name),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    } else if (unknownFormat) {
                        Text(
                            stringResource(CoreR.string.api_unknown_key_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val isGeminiSelected = baseUrl.contains("generativelanguage.googleapis.com", ignoreCase = true) ||
                        detectedByKey?.name == "Google Gemini"

                    if (isGeminiSelected) {
                        OutlinedTextField(
                            value = model,
                            onValueChange = {
                                model = it
                                savedToast = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_gemini_model"),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            label = { Text(stringResource(CoreR.string.field_model)) },
                            placeholder = { Text("gemini-2.5-flash") },
                        )
                    }

                    val canDetect = (detectedByKey != null && effectiveApiKey.isNotBlank()) ||
                        (baseUrl.isNotBlank() && (effectiveApiKey.isNotBlank() || VoiceConfig.isLocalUrl(baseUrl)))

                    ProviderCapabilitiesCard(
                        capabilities = capabilities,
                        providerLabel = providerLabel,
                        activeModel = model.ifBlank { ai.model },
                        activeBaseUrl = baseUrl.ifBlank { ai.baseUrl },
                        activeProviderName = activeProviderName,
                        isUsingFallback = isUsingFallback,
                        isConfigured = canDetect,
                        onDetect = {
                            if (canDetect) {
                                viewModel.autoConnectKey(effectiveApiKey, baseUrl, model)
                                apiKey = ""
                            } else {
                                viewModel.detectCapabilities(baseUrl, model, effectiveApiKey)
                            }
                        },
                        onOpenPicker = { showModelPickerDialog = true },
                    )

                    // Collapsible Advanced (Custom / Local URL + Fallback Models)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showAdvanced = !showAdvanced }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                            .testTag("settings_advanced_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            stringResource(CoreR.string.api_advanced_url),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            if (showAdvanced || unknownFormat) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    AnimatedVisibility(visible = showAdvanced || unknownFormat) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                QuickPresets.forEach { p ->
                                    val selected = baseUrl.trim().trimEnd('/').equals(p.baseUrl.trimEnd('/'), ignoreCase = true)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                baseUrl = p.baseUrl
                                                model = p.recommendedModel
                                                savedToast = false
                                            }
                                            .testTag("preset_${p.name.lowercase().replace(' ', '_')}"),
                                    ) {
                                        Column(
                                            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            val isLiveVerifiedPreset = capabilities.tested &&
                                                capabilities.reachable &&
                                                capabilities.baseUrl.trimEnd('/').equals(p.baseUrl.trimEnd('/'), ignoreCase = true)
                                            val isVerifiedPreset = p.verified || isLiveVerifiedPreset
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    p.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    stringResource(
                                                        if (isVerifiedPreset) CoreR.string.api_badge_verified else CoreR.string.api_badge_unverified,
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isVerifiedPreset) JarvisColors.Success else JarvisColors.Warning,
                                                )
                                            }
                                            Text(
                                                p.baseUrl,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    p.recommendedModel,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                                Text(
                                                    stringResource(
                                                        if (p.toolCallingSupported) CoreR.string.api_badge_tool_calling else CoreR.string.api_badge_no_tools,
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (p.toolCallingSupported) JarvisColors.Success else JarvisColors.Warning,
                                                )
                                                Text(
                                                    stringResource(
                                                        if (p.realtimeSupported) CoreR.string.api_badge_realtime else CoreR.string.api_badge_http_mode,
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (p.realtimeSupported) JarvisColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = baseUrl,
                                onValueChange = { baseUrl = it; savedToast = false },
                                modifier = Modifier.fillMaxWidth().testTag("settings_base_url"),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                label = { Text(stringResource(CoreR.string.field_base_url)) },
                            )
                            if (!isGeminiSelected) {
                                OutlinedTextField(
                                    value = model,
                                    onValueChange = { model = it; savedToast = false },
                                    modifier = Modifier.fillMaxWidth().testTag("settings_model"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    label = { Text(stringResource(CoreR.string.field_model)) },
                                )
                            }

                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showFallbacks = !showFallbacks }
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    stringResource(CoreR.string.api_fallback_models_toggle, modelProfiles.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Icon(
                                    if (showFallbacks) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            AnimatedVisibility(visible = showFallbacks) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    modelProfiles.forEach { profile ->
                                        val isActive = profile.baseUrl == ai.baseUrl && profile.model == ai.model
                                        ModelProfileCard(
                                            profile = profile,
                                            isActive = isActive,
                                            onActivate = { viewModel.activateModelProfile(profile.id) },
                                            onToggleFallback = { viewModel.toggleProfileFallback(profile) },
                                            onDelete = { viewModel.deleteModelProfile(profile.id) },
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { showAddModelDialog = true },
                                        shape = CircleShape,
                                        modifier = Modifier.testTag("add_extra_model_button"),
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(CoreR.string.model_add))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            WakeWordSettingsCard(
                engineType = wakeWordConfig.engineType,
                accessKeyStored = wakeWordConfig.accessKey,
                sensitivity = wakeWordConfig.sensitivity,
                wakeWordEnabled = s.wakeWordEnabled,
                isListening = isWakeWordListening,
                isLoading = isWakeWordLoading,
                isAssetPresent = wakeWordAssetPresent,
                isBatteryOptimizationIgnored = batteryOptimizationIgnored,
                lastError = wakeWordError,
                onSelectEngine = viewModel::saveWakeWordEngine,
                onSaveKey = viewModel::saveWakeWordKey,
                onSaveSensitivity = viewModel::saveWakeWordSensitivity,
                onToggleEnabled = viewModel::setWakeWordEnabled,
                onRefreshStatus = viewModel::refreshWakeWordStatus,
            )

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

            // 4. AI MEMORY SECTION
            SectionCard(
                title = stringResource(CoreR.string.settings_memory),
                statusColor = if (memories.isNotEmpty()) JarvisColors.Success else JarvisColors.Warning,
                statusLabel = "${memories.size}",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = newMemory,
                            onValueChange = { newMemory = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            label = { Text(stringResource(CoreR.string.memory_hint)) },
                        )
                        IconButton(
                            onClick = {
                                viewModel.addMemory(newMemory)
                                newMemory = ""
                            },
                            enabled = newMemory.isNotBlank(),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = stringResource(CoreR.string.memory_add))
                        }
                    }
                    if (memories.isEmpty()) {
                        Text(
                            stringResource(CoreR.string.memory_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        memories.forEach { fact ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        fact.fact,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { viewModel.deleteMemory(fact.id) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = stringResource(CoreR.string.delete),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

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

            // 4. ACCOUNT & PROFILE SECTION
            SectionCard(
                title = stringResource(CoreR.string.settings_account_title),
                statusColor = if (account.displayName.isNotBlank()) JarvisColors.Success else JarvisColors.Warning,
                statusLabel = stringResource(if (account.displayName.isNotBlank()) CoreR.string.status_complete else CoreR.string.status_empty),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        Text(
                            stringResource(CoreR.string.settings_account_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = profileName,
                        onValueChange = { profileName = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(stringResource(CoreR.string.profile_name)) },
                        modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
                    )
                    OutlinedTextField(
                        value = profileEmail,
                        onValueChange = { profileEmail = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(stringResource(CoreR.string.profile_email)) },
                        modifier = Modifier.fillMaxWidth().testTag("profile_email_input"),
                    )
                    OutlinedTextField(
                        value = profilePhone,
                        onValueChange = { profilePhone = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(stringResource(CoreR.string.profile_phone)) },
                        modifier = Modifier.fillMaxWidth().testTag("profile_phone_input"),
                    )
                    OutlinedTextField(
                        value = profileBio,
                        onValueChange = { profileBio = it },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(stringResource(CoreR.string.profile_bio)) },
                        modifier = Modifier.fillMaxWidth().testTag("profile_bio_input"),
                    )
                    Button(
                        onClick = {
                            viewModel.saveAccountProfile(profileName, profileEmail, profilePhone, profileBio)
                            Toast.makeText(
                                context,
                                context.getString(CoreR.string.account_saved_toast),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("profile_save_button"),
                    ) {
                        Text(stringResource(CoreR.string.account_save))
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        stringResource(CoreR.string.permissions_status_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    StatusActionRow(
                        label = stringResource(CoreR.string.settings_ai),
                        status = if (ai.isUsable) providerLabel.ifBlank { stringResource(CoreR.string.status_connected) } else stringResource(CoreR.string.status_not_connected),
                        isActive = ai.isUsable,
                        onClick = {},
                    )
                    StatusActionRow(
                        label = stringResource(CoreR.string.nav_connected_apps),
                        status = stringResource(CoreR.string.connected_apps_count_badge, s.connectedApps.size),
                        isActive = s.connectedApps.isNotEmpty(),
                        onClick = onOpenConnectedApps,
                    )
                    StatusActionRow(
                        label = stringResource(CoreR.string.screen_agent_title),
                        status = stringResource(if (isScreenAgentEnabled) CoreR.string.screen_agent_active else CoreR.string.screen_agent_inactive),
                        isActive = isScreenAgentEnabled,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    },
                                )
                            }.onFailure {
                                Toast.makeText(
                                    context,
                                    context.getString(CoreR.string.screen_agent_open_failed),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    )
                    if (!isScreenAgentEnabled) {
                        Text(
                            stringResource(CoreR.string.screen_agent_instruction),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }

            PhonePermissionsCard()

            SettingsGroupHeader(stringResource(CoreR.string.settings_group_app))

            // 3. CONNECTED PHONE APPS SECTION
            SectionCard(
                title = stringResource(CoreR.string.nav_connected_apps),
                statusColor = if (isScreenAgentEnabled) JarvisColors.Success else JarvisColors.Warning,
                statusLabel = stringResource(if (isScreenAgentEnabled) CoreR.string.status_active else CoreR.string.status_inactive),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenConnectedApps)
                        .testTag("settings_connected_apps_card"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(42.dp),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Apps,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            stringResource(CoreR.string.settings_connected_apps_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            stringResource(CoreR.string.settings_connected_apps_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Text(
                            stringResource(CoreR.string.connected_apps_count_badge, s.connectedApps.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 4. LANGUAGE & SYSTEM TOGGLES (No Theme / Dark Mode clutter)
            SectionCard(
                title = stringResource(CoreR.string.settings_general_title),
                statusColor = JarvisColors.Success,
                statusLabel = stringResource(CoreR.string.wake_word_status_ready_short),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(CoreR.string.settings_language),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ChipRow(AppLanguage.entries, s.language, { it.label() }, viewModel::setLanguage)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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

            SettingsGroupHeader(stringResource(CoreR.string.settings_group_system))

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

            if (onSignOut != null) {
                Spacer(Modifier.height(22.dp))
                OutlinedButton(
                    onClick = { showSignOutDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, UzAccents.DangerBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = UzAccents.DangerSurface,
                        contentColor = UzAccents.DangerText,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("settings_sign_out_button"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(CoreR.string.auth_sign_out),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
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

    if (showSignOutDialog && onSignOut != null) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(stringResource(CoreR.string.auth_sign_out_title)) },
            text = { Text(stringResource(CoreR.string.auth_sign_out_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_sign_out_confirm_button"),
                ) {
                    Text(stringResource(CoreR.string.auth_sign_out))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSignOutDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }

    if (showAddModelDialog) {
        AddModelProfileDialog(
            onDismiss = { showAddModelDialog = false },
            onSave = { pName, pUrl, pModel, pKey, pFallback ->
                viewModel.saveModelProfile(pName, pUrl, pModel, pKey, pFallback)
                showAddModelDialog = false
            },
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

    if (showModelPickerDialog) {
        DiscoveredModelPickerDialog(
            models = capabilities.models,
            currentModel = ai.model.ifBlank { model },
            onSelect = { picked ->
                model = picked.id
                savedToast = false
                showModelPickerDialog = false
                viewModel.selectModel(picked.id)
            },
            onDismiss = { showModelPickerDialog = false },
        )
    }
}

@Composable
private fun TokenControlCard(
    usage: TokenUsageStats,
    onSelectBudget: (Long) -> Unit,
    onReset: () -> Unit,
) {
    val formatter = remember { NumberFormat.getIntegerInstance(Locale.US) }
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("token_control_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    stringResource(CoreR.string.token_total_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    formatter.format(usage.totalTokens),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("token_total_value"),
                )
            }
            if (usage.tokenBudget > 0L) {
                val pct = ((usage.totalTokens.toFloat() / usage.tokenBudget.toFloat()) * 100f).toInt().coerceAtMost(999)
                Surface(
                    shape = CircleShape,
                    color = if (usage.isBudgetExceeded) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        "$pct% / ${formatCompactTokens(usage.tokenBudget)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = if (usage.isBudgetExceeded) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }

        if (usage.tokenBudget > 0L) {
            val progress = (usage.totalTokens.toFloat() / usage.tokenBudget.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(CircleShape),
                color = if (usage.isBudgetExceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            if (usage.isBudgetExceeded) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(CoreR.string.token_budget_exceeded),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // 2x2 Stat Breakdown Grid
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TokenStatBox(
                label = stringResource(CoreR.string.token_prompt_label),
                value = formatter.format(usage.promptTokens),
                modifier = Modifier.weight(1f),
            )
            TokenStatBox(
                label = stringResource(CoreR.string.token_completion_label),
                value = formatter.format(usage.completionTokens),
                modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TokenStatBox(
                label = stringResource(CoreR.string.token_requests_label),
                value = formatter.format(usage.requestCount),
                modifier = Modifier.weight(1f),
            )
            TokenStatBox(
                label = stringResource(CoreR.string.token_last_label),
                value = formatter.format(usage.lastTotalTokens),
                modifier = Modifier.weight(1f),
            )
        }

        // Budget Limit Selector Chips
        Text(
            stringResource(CoreR.string.token_budget_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val chipColors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            )
            BudgetOptions.forEach { (limit, labelRes) ->
                val text = if (labelRes != null) stringResource(labelRes) else formatCompactTokens(limit)
                FilterChip(
                    selected = usage.tokenBudget == limit,
                    onClick = { onSelectBudget(limit) },
                    colors = chipColors,
                    label = { Text(text) },
                    modifier = Modifier.testTag("token_budget_$limit"),
                )
            }
        }

        OutlinedButton(
            onClick = onReset,
            enabled = usage.totalTokens > 0L || usage.requestCount > 0L,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("reset_tokens_button"),
        ) {
            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(CoreR.string.token_reset_button))
        }
    }
}

@Composable
private fun TokenStatBox(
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
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal fun formatCompactTokens(tokens: Long): String = when {
    tokens >= 1_000_000L -> String.format(Locale.US, "%.1fM", tokens / 1_000_000f)
    tokens >= 1_000L -> String.format(Locale.US, "%.1fK", tokens / 1_000f)
    else -> tokens.toString()
}

@Composable
private fun ModelProfileCard(
    profile: ModelProfile,
    isActive: Boolean,
    onActivate: () -> Unit,
    onToggleFallback: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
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
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isActive) {
                    AssistChip(
                        onClick = {},
                        enabled = false,
                        leadingIcon = { Icon(Icons.Default.Check, contentDescription = null) },
                        label = { Text(stringResource(CoreR.string.model_active)) },
                    )
                } else {
                    TextButton(
                        onClick = onActivate,
                        modifier = Modifier.testTag("activate_model_${profile.id}"),
                    ) {
                        Text(stringResource(CoreR.string.model_activate))
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_model_${profile.id}"),
                ) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(CoreR.string.delete))
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    buildString {
                        append(profile.baseUrl)
                        if (profile.apiKey.isNotBlank()) {
                            append(" · ")
                            append(ApiConfigPolicy.maskApiKey(profile.apiKey))
                        }
                        if (!ApiConfigPolicy.supportsToolCalling(profile.model, profile.baseUrl)) {
                            append(" · ")
                            append("tool yo'q")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                FilterChip(
                    selected = profile.isFallback,
                    onClick = onToggleFallback,
                    label = { Text(stringResource(CoreR.string.model_fallback_badge)) },
                    modifier = Modifier.testTag("fallback_model_${profile.id}"),
                )
            }
        }
    }
}

@Composable
private fun AddModelProfileDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, baseUrl: String, model: String, apiKey: String, isFallback: Boolean) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf(QuickPresets.first().baseUrl) }
    var model by remember { mutableStateOf(QuickPresets.first().recommendedModel) }
    var apiKey by remember { mutableStateOf("") }
    var isFallback by remember { mutableStateOf(true) }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreR.string.model_add)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QuickPresets.forEach { p ->
                        AssistChip(
                            onClick = {
                                if (name.isBlank()) name = p.name
                                baseUrl = p.baseUrl
                                model = p.recommendedModel
                            },
                            label = {
                                Text(if (p.verified) p.name else "${p.name} (${ApiConfigPolicy.UNVERIFIED_BADGE})")
                            },
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_model_name"),
                    singleLine = true,
                    label = { Text(stringResource(CoreR.string.model_profile_name)) },
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_model_url"),
                    singleLine = true,
                    label = { Text(stringResource(CoreR.string.field_base_url)) },
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_model_id"),
                    singleLine = true,
                    label = { Text(stringResource(CoreR.string.field_model)) },
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_model_key"),
                    singleLine = true,
                    label = { Text(stringResource(CoreR.string.field_api_key)) },
                    visualTransformation = PasswordVisualTransformation(),
                )
                ToggleRow(
                    label = stringResource(CoreR.string.model_fallback_toggle),
                    checked = isFallback,
                    onCheckedChange = { isFallback = it },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, baseUrl, model, apiKey, isFallback) },
                enabled = baseUrl.isNotBlank() && model.isNotBlank(),
                modifier = Modifier.testTag("dialog_save_model_button"),
            ) {
                Text(stringResource(CoreR.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(CoreR.string.cancel))
            }
        },
    )
}


@Composable
private fun SettingsGroupHeader(title: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 22.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(width = 4.dp, height = 18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(UzAccents.triBorderBrush(alpha = 0.95f)),
        )
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SectionCard(
    title: String,
    statusColor: androidx.compose.ui.graphics.Color? = null,
    statusLabel: String? = null,
    content: @Composable () -> Unit,
) {
    Spacer(Modifier.height(16.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        if (statusColor != null && !statusLabel.isNullOrBlank()) {
            Surface(
                shape = CircleShape,
                color = statusColor.copy(alpha = 0.14f),
            ) {
                Row(
                    Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(statusColor),
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                    )
                }
            }
        }
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun <T> ChipRow(
    items: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    )
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            FilterChip(
                selected = item == selected,
                onClick = { onSelect(item) },
                colors = chipColors,
                label = { Text(label(item)) },
            )
        }
    }
}

@Composable
private fun StatusActionRow(
    label: String,
    status: String,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(
                    if (isActive) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                ),
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Surface(
            shape = CircleShape,
            color = if (isActive) {
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)
            } else {
                MaterialTheme.colorScheme.errorContainer
            },
        ) {
            Text(
                status,
                style = MaterialTheme.typography.labelSmall,
                color = if (isActive) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun AppLanguage.label() = stringResource(
    when (this) {
        AppLanguage.SYSTEM -> CoreR.string.lang_system
        AppLanguage.UZ -> CoreR.string.lang_uz
        AppLanguage.RU -> CoreR.string.lang_ru
        AppLanguage.EN -> CoreR.string.lang_en
    },
)

@Composable
private fun VoiceAndSttSettingsCard(
    voiceConfig: VoiceConfig,
    sttConfig: uz.assistent.domain.model.SttConfig,
    discoveredTtsModel: String?,
    discoveredSttModel: String?,
    onSaveVoice: (TtsProviderType, String, String, String, String) -> Unit,
    onClearVoiceKey: () -> Unit,
    onSaveStt: (SttMode, String, String, String) -> Unit,
    onClearSttKey: () -> Unit,
) {
    val context = LocalContext.current
    var selectedTts by remember(voiceConfig.provider) { mutableStateOf(voiceConfig.provider) }
    var ttsUrl by remember(voiceConfig.baseUrl) { mutableStateOf(voiceConfig.baseUrl) }
    var ttsApiKeyInput by remember { mutableStateOf("") }
    var ttsVoiceId by remember(voiceConfig.voiceId) { mutableStateOf(voiceConfig.voiceId) }
    var ttsModelId by remember(voiceConfig.modelId) { mutableStateOf(voiceConfig.modelId) }

    var selectedStt by remember(sttConfig.mode) { mutableStateOf(sttConfig.mode) }
    var sttUrl by remember(sttConfig.baseUrl) { mutableStateOf(sttConfig.baseUrl) }
    var sttApiKeyInput by remember { mutableStateOf("") }
    var sttModel by remember(sttConfig.model) { mutableStateOf(sttConfig.model) }

    val activeStatusLabel = when (selectedTts) {
        TtsProviderType.AUTO -> discoveredTtsModel ?: stringResource(CoreR.string.tts_mode_auto)
        TtsProviderType.SYSTEM -> stringResource(CoreR.string.tts_mode_system)
        TtsProviderType.ELEVENLABS -> stringResource(CoreR.string.tts_mode_elevenlabs)
        TtsProviderType.OPENAI_COMPAT -> stringResource(CoreR.string.tts_mode_openai_compat)
    }

    SectionCard(
        title = stringResource(CoreR.string.settings_voice_stt_title),
        statusColor = if (selectedTts == TtsProviderType.SYSTEM) JarvisColors.Warning else JarvisColors.Success,
        statusLabel = activeStatusLabel,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(CoreR.string.tts_provider_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChipRow(
                items = TtsProviderType.entries,
                selected = selectedTts,
                label = { mode ->
                    stringResource(
                        when (mode) {
                            TtsProviderType.AUTO -> CoreR.string.tts_mode_auto
                            TtsProviderType.SYSTEM -> CoreR.string.tts_mode_system
                            TtsProviderType.ELEVENLABS -> CoreR.string.tts_mode_elevenlabs
                            TtsProviderType.OPENAI_COMPAT -> CoreR.string.tts_mode_openai_compat
                        },
                    )
                },
                onSelect = { mode ->
                    selectedTts = mode
                    if (mode == TtsProviderType.ELEVENLABS && ttsUrl.isBlank()) {
                        ttsUrl = "https://api.elevenlabs.io/v1"
                        if (ttsVoiceId == "alloy" || ttsVoiceId.isBlank()) ttsVoiceId = "JBFqnCBsd6RMkjVDRZzb"
                        if (ttsModelId == "tts-1" || ttsModelId.isBlank()) ttsModelId = "eleven_multilingual_v2"
                    } else if (mode == TtsProviderType.OPENAI_COMPAT) {
                        if (ttsVoiceId.isBlank() || ttsVoiceId == "JBFqnCBsd6RMkjVDRZzb") ttsVoiceId = "alloy"
                        if (ttsModelId.isBlank() || ttsModelId == "eleven_multilingual_v2") ttsModelId = "tts-1"
                    }
                },
            )

            Text(
                stringResource(CoreR.string.voice_auto_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (selectedTts != TtsProviderType.SYSTEM) {
                OutlinedTextField(
                    value = ttsUrl,
                    onValueChange = { ttsUrl = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(stringResource(CoreR.string.field_voice_url)) },
                    placeholder = { Text(stringResource(CoreR.string.tts_url_placeholder)) },
                    modifier = Modifier.fillMaxWidth().testTag("settings_tts_url"),
                )
                OutlinedTextField(
                    value = ttsApiKeyInput,
                    onValueChange = { ttsApiKeyInput = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(stringResource(CoreR.string.field_voice_key)) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("settings_tts_key"),
                )
                if (voiceConfig.apiKey.isNotBlank()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            stringResource(CoreR.string.tts_key_masked_summary, ApiConfigPolicy.maskApiKey(voiceConfig.apiKey)),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = onClearVoiceKey, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(CoreR.string.delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ttsVoiceId,
                        onValueChange = { ttsVoiceId = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(stringResource(CoreR.string.field_voice_id)) },
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = ttsModelId,
                        onValueChange = { ttsModelId = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(stringResource(CoreR.string.field_voice_model)) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                stringResource(CoreR.string.settings_stt),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChipRow(
                items = SttMode.entries,
                selected = selectedStt,
                label = { mode ->
                    stringResource(
                        when (mode) {
                            SttMode.AUTO -> CoreR.string.stt_mode_auto
                            SttMode.CLOUD_WHISPER -> CoreR.string.stt_mode_cloud
                            SttMode.SYSTEM -> CoreR.string.stt_mode_system
                            SttMode.VOSK -> CoreR.string.stt_mode_vosk
                        },
                    )
                },
                onSelect = { selectedStt = it },
            )
            if (discoveredSttModel != null) {
                Text(
                    "${stringResource(CoreR.string.cap_stt_label)}: $discoveredSttModel",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisColors.Success,
                )
            }
            if (selectedStt == SttMode.VOSK) {
                val hasVoskSttModel = remember(context) {
                    java.io.File(context.filesDir, "vosk-model-uz").exists() ||
                        java.io.File(context.filesDir, "vosk-model").exists() ||
                        (runCatching { context.assets.list("")?.contains("vosk-model-uz") == true }.getOrDefault(false)) ||
                        (runCatching { context.assets.list("")?.contains("vosk-model") == true }.getOrDefault(false))
                }
                Text(
                    text = if (hasVoskSttModel) {
                        "Vosk offline modeli yuklangan (vosk-model-uz)"
                    } else {
                        stringResource(CoreR.string.stt_missing_vosk_model, "vosk-model-uz")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasVoskSttModel) JarvisColors.Success else MaterialTheme.colorScheme.error,
                )
            }
            if (selectedStt != SttMode.SYSTEM && selectedStt != SttMode.VOSK) {
                OutlinedTextField(
                    value = sttUrl,
                    onValueChange = { sttUrl = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(stringResource(CoreR.string.field_stt_url)) },
                    modifier = Modifier.fillMaxWidth().testTag("settings_stt_url"),
                )
                OutlinedTextField(
                    value = sttApiKeyInput,
                    onValueChange = { sttApiKeyInput = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(stringResource(CoreR.string.field_stt_key)) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("settings_stt_key"),
                )
                if (sttConfig.apiKey.isNotBlank()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            stringResource(CoreR.string.stt_key_masked_summary, ApiConfigPolicy.maskApiKey(sttConfig.apiKey)),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = onClearSttKey, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(CoreR.string.delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                OutlinedTextField(
                    value = sttModel,
                    onValueChange = { sttModel = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(stringResource(CoreR.string.field_stt_model)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Button(
                onClick = {
                    onSaveVoice(selectedTts, ttsUrl, ttsApiKeyInput, ttsVoiceId, ttsModelId)
                    onSaveStt(selectedStt, sttUrl, sttApiKeyInput, sttModel)
                    ttsApiKeyInput = ""
                    sttApiKeyInput = ""
                    Toast.makeText(
                        context,
                        context.getString(CoreR.string.tts_stt_saved_toast),
                        Toast.LENGTH_SHORT,
                    ).show()
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_save_voice_stt_button"),
            ) {
                Text(stringResource(CoreR.string.tts_stt_save_button))
            }
        }
    }
}
