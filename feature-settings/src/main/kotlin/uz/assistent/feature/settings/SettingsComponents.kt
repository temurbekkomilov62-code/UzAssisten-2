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

@Composable
internal fun TokenControlCard(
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
internal fun TokenStatBox(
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
internal fun ModelProfileCard(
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
internal fun AddModelProfileDialog(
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
internal fun SettingsGroupHeader(title: String) {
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
internal fun ToggleRow(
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
internal fun SectionCard(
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
internal fun <T> ChipRow(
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
internal fun StatusActionRow(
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
internal fun AppLanguage.label() = stringResource(
    when (this) {
        AppLanguage.SYSTEM -> CoreR.string.lang_system
        AppLanguage.UZ -> CoreR.string.lang_uz
        AppLanguage.RU -> CoreR.string.lang_ru
        AppLanguage.EN -> CoreR.string.lang_en
    },
)

@Composable
internal fun VoiceAndSttSettingsCard(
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

            if (selectedTts == TtsProviderType.ELEVENLABS || selectedTts == TtsProviderType.OPENAI_COMPAT) {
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
                items = SttMode.entries.filter { it != SttMode.VOSK },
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
                    listOf("vosk-model-uz", "vosk-model", "vosk-model-small-uz-0.22").any { name ->
                        java.io.File(context.filesDir, name).exists() && (java.io.File(context.filesDir, name).isDirectory && java.io.File(context.filesDir, name).list()?.isNotEmpty() == true) ||
                            (runCatching { context.assets.list("")?.contains(name) == true }.getOrDefault(false)) ||
                            (runCatching { context.assets.list("models")?.contains(name) == true }.getOrDefault(false)) ||
                            context.getExternalFilesDir("models")?.let { java.io.File(it, name) }?.let { it.exists() && it.isDirectory && it.list()?.isNotEmpty() == true } == true
                    }
                }
                Text(
                    text = if (hasVoskSttModel) {
                        "Vosk offline modeli yuklangan (vosk-model-uz / vosk-model / vosk-model-small-uz-0.22)"
                    } else {
                        stringResource(CoreR.string.stt_missing_vosk_model, "vosk-model-uz")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasVoskSttModel) JarvisColors.Success else MaterialTheme.colorScheme.error,
                )
                if (!hasVoskSttModel) {
                    OutlinedButton(
                        onClick = {
                            val url = "https://alphacephei.com/vosk/models/vosk-model-small-uz-0.22.zip"
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                )
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 40.dp),
                    ) {
                        Text("Vosk modelini yuklab olish (49 MB)")
                    }
                    Text(
                        text = "Yuklab olingan zip'ni ochib, papkani (vosk-model-small-uz-0.22) " +
                            "telefonning Android/data/uz.assistent/files/ (yoki ilova fayllari) papkasiga ko'chiring. " +
                            "Qayta nomlash shart emas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (selectedStt == SttMode.CLOUD_WHISPER) {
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
