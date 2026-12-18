package uz.assistent.feature.settings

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.delay
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.VoiceConfig

private data class AiPreset(val label: String, val baseUrl: String, val model: String)

private val QuickPresets = listOf(
    AiPreset("APInex", "https://api.apinex.bond/v1", "gpt-4o-mini"),
    AiPreset("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
    AiPreset("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash"),
    AiPreset("Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
    AiPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
    AiPreset("Perplexity", "https://api.perplexity.ai", "sonar"),
    AiPreset("Lokal Ollama", "http://127.0.0.1:11434/v1", "llama3.2"),
)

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
    onGoogleSignIn: () -> Unit = {},
    onGoogleSignOut: () -> Unit = {},
    isGoogleSigningIn: Boolean = false,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val ai by viewModel.ai.collectAsStateWithLifecycle()
    val imageGen by viewModel.imageGen.collectAsStateWithLifecycle()
    val stt by viewModel.stt.collectAsStateWithLifecycle()
    val voice by viewModel.voice.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val isScreenAgentEnabled by viewModel.isScreenAgentEnabled.collectAsStateWithLifecycle()
    val cloudAccount by viewModel.cloudAccount.collectAsStateWithLifecycle()
    val tokenUsage by viewModel.tokenUsage.collectAsStateWithLifecycle()
    val memories by viewModel.memoryFacts.collectAsStateWithLifecycle()
    val modelProfiles by viewModel.modelProfiles.collectAsStateWithLifecycle()

    val context = androidx.compose.ui.platform.LocalContext.current
    var apiKey by remember(ai.apiKey) { mutableStateOf(ai.apiKey) }
    var baseUrl by remember(ai.baseUrl) { mutableStateOf(ai.baseUrl) }
    var model by remember(ai.model) { mutableStateOf(ai.model) }
    var revealKey by remember { mutableStateOf(false) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var showAddProfileDialog by remember { mutableStateOf(false) }
    var pickerModality by remember { mutableStateOf<PickerModality?>(null) }
    var newMemory by remember { mutableStateOf("") }
    var savedToast by remember { mutableStateOf(false) }

    val detectedByKey = remember(apiKey) { viewModel.detectProviderForKey(apiKey) }
    val providerLabel = remember(capabilities.providerName, detectedByKey, baseUrl) {
        capabilities.providerName.ifBlank {
            detectedByKey?.name ?: viewModel.providerDisplayName(baseUrl)
        }
    }

    // Automatically recognize provider & connect as soon as user enters or pastes a known key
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
                        viewModel.autoConnectKey(apiKey, baseUrl, model)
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
            }

            // 1. SINGLE AUTO-DETECTING API SECTION
            SectionCard(title = stringResource(CoreR.string.api_section_title)) {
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
                        trailingIcon = {
                            IconButton(onClick = { revealKey = !revealKey }) {
                                Icon(
                                    if (revealKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null,
                                )
                            }
                        },
                        label = { Text(stringResource(CoreR.string.field_api_key)) },
                        placeholder = {
                            Text(
                                stringResource(CoreR.string.api_key_placeholder),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                    )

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

                    val canDetect = (detectedByKey != null && apiKey.isNotBlank()) ||
                        (baseUrl.isNotBlank() && (apiKey.isNotBlank() || VoiceConfig.isLocalUrl(baseUrl)))

                    ProviderCapabilitiesCard(
                        capabilities = capabilities,
                        providerLabel = providerLabel,
                        activeModel = ai.model.ifBlank { model },
                        imageGen = imageGen,
                        stt = stt,
                        voice = voice,
                        isConfigured = canDetect,
                        onDetect = {
                            viewModel.autoConnectKey(apiKey, baseUrl, model)
                        },
                        onOpenModalityPicker = { pickerModality = it },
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
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                QuickPresets.forEach { p ->
                                    AssistChip(
                                        onClick = {
                                            baseUrl = p.baseUrl
                                            model = p.model
                                            savedToast = false
                                        },
                                        label = { Text(p.label) },
                                    )
                                }
                            }
                            val isUrlInvalid = baseUrl.isNotBlank() &&
                                !baseUrl.trim().startsWith("http://") &&
                                !baseUrl.trim().startsWith("https://")
                            OutlinedTextField(
                                value = baseUrl,
                                onValueChange = { baseUrl = it; savedToast = false },
                                modifier = Modifier.fillMaxWidth().testTag("settings_base_url"),
                                singleLine = true,
                                isError = isUrlInvalid,
                                supportingText = if (isUrlInvalid) {
                                    {
                                        Text(
                                            stringResource(CoreR.string.warning_invalid_url),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                } else null,
                                shape = RoundedCornerShape(14.dp),
                                label = { Text(stringResource(CoreR.string.field_base_url)) },
                            )
                            OutlinedTextField(
                                value = model,
                                onValueChange = { model = it; savedToast = false },
                                modifier = Modifier.fillMaxWidth().testTag("settings_model"),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                label = { Text(stringResource(CoreR.string.field_model)) },
                            )
                            if (baseUrl.contains("apinex.bond", ignoreCase = true) || providerLabel.equals("APInex", ignoreCase = true)) {
                                Text(
                                    "APInex mashhur modellari:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf("gpt-4o-mini", "claude-3.5-sonnet", "deepseek-chat", "deepseek-reasoner", "gemini-2.5-flash", "gpt-4o").forEach { m ->
                                        AssistChip(
                                            onClick = {
                                                model = m
                                                savedToast = false
                                            },
                                            label = { Text(m) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 1A. FALLBACK & MULTI-MODEL PROFILES
            SectionCard(title = stringResource(CoreR.string.api_fallback_models_toggle, modelProfiles.size)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(CoreR.string.model_fallback_toggle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                        onClick = { showAddProfileDialog = true },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("add_fallback_api_button"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(CoreR.string.model_add))
                    }
                }
            }

            // 1B. GOOGLE ACCOUNT & CLOUD SYNC
            SectionCard(title = stringResource(CoreR.string.google_section_title)) {
                GoogleAccountSectionContent(
                    account = cloudAccount,
                    isSigningIn = isGoogleSigningIn,
                    onSignIn = onGoogleSignIn,
                    onSignOut = onGoogleSignOut,
                    onSyncNow = viewModel::syncCloudNow,
                    onOpenWorkspaceApp = { pkg, webUrl ->
                        val pm = context.packageManager
                        val launch = pm.getLaunchIntentForPackage(pkg)
                        runCatching {
                            if (launch != null) {
                                launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(launch)
                            } else {
                                context.startActivity(
                                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(webUrl))
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        }
                    },
                )
            }

            // 1B. SCREEN & APP CONTROL (OPT-IN ACCESSIBILITY AGENT)
            SectionCard(title = stringResource(CoreR.string.screen_agent_section_title)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = if (isScreenAgentEnabled) {
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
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
                                    .background(
                                        if (isScreenAgentEnabled) {
                                            MaterialTheme.colorScheme.tertiary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    ),
                            )
                            Text(
                                stringResource(
                                    if (isScreenAgentEnabled) {
                                        CoreR.string.screen_agent_status_on
                                    } else {
                                        CoreR.string.screen_agent_status_off
                                    },
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isScreenAgentEnabled) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    Text(
                        stringResource(CoreR.string.screen_agent_disclosure),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("open_screen_agent_settings_button"),
                    ) {
                        Text(stringResource(CoreR.string.screen_agent_enable_btn))
                    }
                }
            }

            // 2. TOKEN CONTROL SECTION
            SectionCard(title = stringResource(CoreR.string.token_section_title)) {
                TokenControlCard(
                    usage = tokenUsage,
                    onSelectBudget = viewModel::setTokenBudget,
                    onReset = viewModel::resetTokenUsage,
                )
            }

            // 3. LANGUAGE & SYSTEM TOGGLES (No Theme / Dark Mode clutter)
            SectionCard(title = stringResource(CoreR.string.settings_general_title)) {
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
                }
            }

            // 4. AI MEMORY SECTION
            SectionCard(title = stringResource(CoreR.string.settings_memory)) {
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

            Spacer(Modifier.height(36.dp))
        }
    }

    pickerModality?.let { mod ->
        val activeForModality = when (mod) {
            PickerModality.IMAGE_GEN -> imageGen.model
            PickerModality.STT -> stt.model
            PickerModality.TTS -> voice.modelId
            PickerModality.CHAT, PickerModality.VISION, PickerModality.FILE -> ai.model.ifBlank { model }
        }
        DiscoveredModelPickerDialog(
            models = capabilities.models,
            currentModel = activeForModality,
            modality = mod,
            onSelect = { picked ->
                when (mod) {
                    PickerModality.IMAGE_GEN -> viewModel.selectImageModel(picked.id)
                    PickerModality.STT -> viewModel.selectSttModel(picked.id)
                    PickerModality.TTS -> viewModel.selectTtsModel(picked.id)
                    PickerModality.CHAT, PickerModality.VISION, PickerModality.FILE -> {
                        model = picked.id
                        savedToast = false
                        viewModel.selectModel(picked.id)
                    }
                }
                pickerModality = null
            },
            onSelectModeKey = { modeKey ->
                when (mod) {
                    PickerModality.IMAGE_GEN -> viewModel.selectImageModel(modeKey)
                    PickerModality.STT -> viewModel.selectSttModel(modeKey)
                    PickerModality.TTS -> viewModel.selectTtsModel(modeKey)
                    else -> Unit
                }
                pickerModality = null
            },
            onDismiss = { pickerModality = null },
        )
    }

    if (showAddProfileDialog) {
        AddModelProfileDialog(
            onDismiss = { showAddProfileDialog = false },
            onSave = { name, bUrl, mId, key, fallback ->
                viewModel.saveModelProfile(name, bUrl, mId, key, fallback)
                showAddProfileDialog = false
            },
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
                    profile.baseUrl,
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
    var model by remember { mutableStateOf(QuickPresets.first().model) }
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
                                if (name.isBlank()) name = p.label
                                baseUrl = p.baseUrl
                                model = p.model
                            },
                            label = { Text(p.label) },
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
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(16.dp))
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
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
private fun GoogleAccountSectionContent(
    account: uz.assistent.domain.ai.CloudAccountState,
    isSigningIn: Boolean,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenWorkspaceApp: (packageName: String, webUrl: String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!account.isSignedIn) {
            Text(
                stringResource(CoreR.string.google_signed_out_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onSignIn,
                enabled = !isSigningIn,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("google_sign_in_button"),
            ) {
                if (isSigningIn) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(stringResource(CoreR.string.google_sign_in_btn))
                }
            }
        } else {
            androidx.compose.runtime.key(account.uid) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                account.displayName.firstOrNull()?.uppercase() ?: "G",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            account.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (account.email.isNotBlank()) {
                            Text(
                                account.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            stringResource(
                                CoreR.string.google_synced_counts,
                                account.syncedMemoriesCount,
                                account.syncedSpacesCount,
                                account.syncedChatsCount,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }

                if (account.errorMessage.isNotBlank()) {
                    Text(
                        account.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onSyncNow,
                        enabled = !account.isSyncing,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("google_sync_now_button"),
                    ) {
                        Text(
                            stringResource(
                                if (account.isSyncing) CoreR.string.google_syncing else CoreR.string.google_sync_now,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = CircleShape,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("google_sign_out_button"),
                    ) {
                        Text(stringResource(CoreR.string.google_sign_out_btn), maxLines = 1)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    stringResource(CoreR.string.google_workspace_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AssistChip(
                        onClick = { onOpenWorkspaceApp("com.google.android.gm", "https://mail.google.com") },
                        label = { Text(stringResource(CoreR.string.google_ws_gmail)) },
                    )
                    AssistChip(
                        onClick = { onOpenWorkspaceApp("com.google.android.apps.docs", "https://drive.google.com") },
                        label = { Text(stringResource(CoreR.string.google_ws_drive)) },
                    )
                    AssistChip(
                        onClick = { onOpenWorkspaceApp("com.google.android.calendar", "https://calendar.google.com") },
                        label = { Text(stringResource(CoreR.string.google_ws_calendar)) },
                    )
                    AssistChip(
                        onClick = { onOpenWorkspaceApp("com.google.android.keep", "https://keep.google.com") },
                        label = { Text(stringResource(CoreR.string.google_ws_keep)) },
                    )
                }
            }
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
