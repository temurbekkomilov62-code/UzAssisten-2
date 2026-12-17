package uz.assistent.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.domain.model.DiscoveredModel
import uz.assistent.domain.model.ImageGenConfig
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.SttConfig
import uz.assistent.domain.model.SttMode
import uz.assistent.domain.model.TtsProviderType
import uz.assistent.domain.model.VoiceConfig

internal enum class PickerModality { CHAT, VISION, FILE, IMAGE_GEN, STT, TTS }

@Composable
internal fun ProviderCapabilitiesCard(
    capabilities: ProviderCapabilities,
    providerLabel: String,
    activeModel: String,
    imageGen: ImageGenConfig,
    stt: SttConfig,
    voice: VoiceConfig,
    isConfigured: Boolean,
    onDetect: () -> Unit,
    onOpenModalityPicker: (PickerModality) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onDetect,
                enabled = isConfigured && !capabilities.isLoading,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("detect_capabilities_button"),
            ) {
                if (capabilities.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.size(8.dp))
                Text(
                    stringResource(
                        if (capabilities.isLoading) CoreR.string.api_provider_detecting else CoreR.string.cap_detect_btn,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (capabilities.tested || providerLabel.isNotBlank() || activeModel.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("capabilities_summary_card"),
            ) {
                Column(
                    Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Provider Name + Model Count Header
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            capabilities.reachable -> MaterialTheme.colorScheme.tertiary
                                            capabilities.tested && !capabilities.reachable -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    ),
                            )
                            val titleText = when {
                                capabilities.providerName.isNotBlank() && capabilities.models.isNotEmpty() ->
                                    stringResource(CoreR.string.api_provider_connected, capabilities.providerName, capabilities.models.size)
                                providerLabel.isNotBlank() && capabilities.models.isNotEmpty() ->
                                    stringResource(CoreR.string.api_provider_connected, providerLabel, capabilities.models.size)
                                capabilities.providerName.isNotBlank() -> capabilities.providerName
                                else -> providerLabel.ifBlank { stringResource(CoreR.string.cap_card_title) }
                            }
                            Text(
                                titleText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Active Model Row with 1-Tap Switcher
                    if (activeModel.isNotBlank() || capabilities.models.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .then(
                                    if (capabilities.models.isNotEmpty()) {
                                        Modifier
                                            .clickable { onOpenModalityPicker(PickerModality.CHAT) }
                                            .testTag("open_model_picker_button")
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        stringResource(CoreR.string.api_model_active),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        activeModel.ifBlank { "—" },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (capabilities.models.isNotEmpty()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                Icons.Default.SwapHoriz,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                stringResource(CoreR.string.api_model_change),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (capabilities.tested && !capabilities.reachable && capabilities.errorMessage.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth().testTag("provider_connection_error"),
                        ) {
                            Column(
                                Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        stringResource(CoreR.string.connection_error_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isConfigured && !capabilities.isLoading) {
                                        TextButton(
                                            onClick = onDetect,
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) {
                                            Text(stringResource(CoreR.string.action_recheck))
                                        }
                                    }
                                }
                                Text(
                                    capabilities.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }

                    if (capabilities.tested) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        val activeFileLabel = capabilities.models
                            .firstOrNull { it.id.equals(activeModel, ignoreCase = true) && it.supportsFileInput }
                            ?.id?.substringAfterLast('/')
                            ?: stringResource(CoreR.string.cap_on_device)
                        CapabilityRow(
                            icon = Icons.Default.Description,
                            label = stringResource(CoreR.string.cap_files_label),
                            status = activeFileLabel,
                            active = capabilities.fileReadingSupported,
                            enabled = capabilities.models.isNotEmpty(),
                            onClick = { onOpenModalityPicker(PickerModality.FILE) },
                        )

                        val activeVisionLabel = if (capabilities.visionSupported) {
                            activeModel.substringAfterLast('/').ifBlank { stringResource(CoreR.string.cap_ready) }
                        } else {
                            stringResource(CoreR.string.cap_not_supported)
                        }
                        CapabilityRow(
                            icon = Icons.Default.Image,
                            label = stringResource(CoreR.string.cap_vision_label),
                            status = activeVisionLabel,
                            active = capabilities.visionSupported,
                            enabled = capabilities.models.isNotEmpty(),
                            onClick = { onOpenModalityPicker(PickerModality.VISION) },
                        )

                        val activeImageGenLabel = if (imageGen.hasExplicitEndpoint) {
                            imageGen.model.substringAfterLast('/')
                        } else {
                            capabilities.imageGenModel?.substringAfterLast('/') ?: stringResource(CoreR.string.cap_none)
                        }
                        CapabilityRow(
                            icon = Icons.Default.AutoAwesome,
                            label = stringResource(CoreR.string.cap_image_gen_label),
                            status = activeImageGenLabel,
                            active = imageGen.hasExplicitEndpoint || !capabilities.imageGenModel.isNullOrBlank(),
                            enabled = true,
                            onClick = { onOpenModalityPicker(PickerModality.IMAGE_GEN) },
                        )

                        val activeSttLabel = when {
                            stt.mode == SttMode.SYSTEM -> stringResource(CoreR.string.cap_system_fallback)
                            stt.hasExplicitEndpoint -> stt.model.substringAfterLast('/')
                            else -> capabilities.sttModel?.substringAfterLast('/') ?: stringResource(CoreR.string.cap_system_fallback)
                        }
                        CapabilityRow(
                            icon = Icons.Default.Mic,
                            label = stringResource(CoreR.string.cap_stt_label),
                            status = activeSttLabel,
                            active = stt.mode != SttMode.SYSTEM && (stt.hasExplicitEndpoint || !capabilities.sttModel.isNullOrBlank()),
                            enabled = true,
                            onClick = { onOpenModalityPicker(PickerModality.STT) },
                        )

                        val activeTtsLabel = when {
                            voice.provider == TtsProviderType.SYSTEM -> stringResource(CoreR.string.cap_system_fallback)
                            voice.isCloudReady -> voice.modelId.substringAfterLast('/')
                            else -> capabilities.ttsModel?.substringAfterLast('/') ?: stringResource(CoreR.string.cap_system_fallback)
                        }
                        CapabilityRow(
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            label = stringResource(CoreR.string.cap_tts_label),
                            status = activeTtsLabel,
                            active = voice.provider != TtsProviderType.SYSTEM && (voice.isCloudReady || !capabilities.ttsModel.isNullOrBlank()),
                            enabled = true,
                            onClick = { onOpenModalityPicker(PickerModality.TTS) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityRow(
    icon: ImageVector,
    label: String,
    status: String,
    active: Boolean,
    enabled: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .then(if (enabled && onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            shape = CircleShape,
            color = if (active) {
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ) {
            Text(
                status,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = 9.dp, vertical = 4.dp)
                    .heightIn(min = 16.dp),
            )
        }
    }
}

private enum class ModelFilter { ALL, VISION, FILE, IMAGE_GEN, AUDIO }

@Composable
internal fun DiscoveredModelPickerDialog(
    models: List<DiscoveredModel>,
    currentModel: String,
    modality: PickerModality = PickerModality.CHAT,
    onSelect: (DiscoveredModel) -> Unit,
    onSelectModeKey: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember(modality) {
        mutableStateOf(
            when (modality) {
                PickerModality.VISION -> ModelFilter.VISION
                PickerModality.FILE -> ModelFilter.FILE
                PickerModality.IMAGE_GEN -> ModelFilter.IMAGE_GEN
                PickerModality.STT, PickerModality.TTS -> ModelFilter.AUDIO
                PickerModality.CHAT -> ModelFilter.ALL
            },
        )
    }

    val filtered = remember(models, query, filter) {
        val q = query.trim().lowercase()
        models.filter { m ->
            val matchesQuery = q.isEmpty() ||
                m.id.lowercase().contains(q) ||
                m.name.lowercase().contains(q)
            val matchesFilter = when (filter) {
                ModelFilter.ALL -> true
                ModelFilter.VISION -> m.supportsVision
                ModelFilter.FILE -> m.supportsFileInput
                ModelFilter.IMAGE_GEN -> m.supportsImageOutput
                ModelFilter.AUDIO -> m.isAudioStt || m.isAudioTts
            }
            matchesQuery && matchesFilter
        }
    }

    val dialogTitle = when (modality) {
        PickerModality.CHAT -> stringResource(CoreR.string.cap_model_picker_title)
        PickerModality.VISION -> stringResource(CoreR.string.cap_pick_vision)
        PickerModality.FILE -> stringResource(CoreR.string.cap_pick_file)
        PickerModality.IMAGE_GEN -> stringResource(CoreR.string.cap_pick_image_gen)
        PickerModality.STT -> stringResource(CoreR.string.cap_pick_stt)
        PickerModality.TTS -> stringResource(CoreR.string.cap_pick_tts)
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onSelectModeKey != null && (modality == PickerModality.IMAGE_GEN || modality == PickerModality.STT || modality == PickerModality.TTS)) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onSelectModeKey("AUTO") },
                            shape = CircleShape,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(CoreR.string.cap_auto_option), style = MaterialTheme.typography.labelMedium)
                        }
                        if (modality == PickerModality.STT || modality == PickerModality.TTS) {
                            OutlinedButton(
                                onClick = { onSelectModeKey("SYSTEM") },
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(CoreR.string.cap_system_option), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().testTag("model_picker_search"),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(stringResource(CoreR.string.cap_model_search_hint)) },
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val chipColors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    )
                    FilterChip(
                        selected = filter == ModelFilter.ALL,
                        onClick = { filter = ModelFilter.ALL },
                        colors = chipColors,
                        label = { Text(stringResource(CoreR.string.focus_all)) },
                    )
                    FilterChip(
                        selected = filter == ModelFilter.VISION,
                        onClick = { filter = ModelFilter.VISION },
                        colors = chipColors,
                        label = { Text(stringResource(CoreR.string.cap_badge_vision)) },
                    )
                    FilterChip(
                        selected = filter == ModelFilter.FILE,
                        onClick = { filter = ModelFilter.FILE },
                        colors = chipColors,
                        label = { Text(stringResource(CoreR.string.cap_badge_file_filter)) },
                    )
                    FilterChip(
                        selected = filter == ModelFilter.IMAGE_GEN,
                        onClick = { filter = ModelFilter.IMAGE_GEN },
                        colors = chipColors,
                        label = { Text(stringResource(CoreR.string.cap_badge_image_gen)) },
                    )
                    FilterChip(
                        selected = filter == ModelFilter.AUDIO,
                        onClick = { filter = ModelFilter.AUDIO },
                        colors = chipColors,
                        label = { Text(stringResource(CoreR.string.cap_badge_voice)) },
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { it.id }) { item ->
                        val selected = item.id.equals(currentModel, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onSelect(item) }
                                .testTag("pick_model_${item.id}"),
                        ) {
                            Column(
                                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        item.name,
                                        style = MaterialTheme.typography.titleSmall,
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
                                if (!item.name.equals(item.id, ignoreCase = true)) {
                                    Text(
                                        item.id,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (item.supportsVision) {
                                        MiniTag(stringResource(CoreR.string.cap_badge_vision), selected)
                                    }
                                    if (item.supportsImageOutput) {
                                        MiniTag(stringResource(CoreR.string.cap_badge_image_gen), selected)
                                    }
                                    if (item.isAudioStt || item.isAudioTts) {
                                        MiniTag(stringResource(CoreR.string.cap_badge_voice), selected)
                                    }
                                    if (item.supportsFileInput) {
                                        MiniTag(stringResource(CoreR.string.cap_badge_file), selected)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(CoreR.string.cancel))
            }
        },
    )
}

@Composable
private fun MiniTag(text: String, inverted: Boolean) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (inverted) {
            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = if (inverted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
