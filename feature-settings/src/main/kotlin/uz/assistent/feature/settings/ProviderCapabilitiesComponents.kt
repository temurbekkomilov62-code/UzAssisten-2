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
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.domain.model.DiscoveredModel
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.tools.ApiConfigPolicy

@Composable
internal fun ProviderCapabilitiesCard(
    capabilities: ProviderCapabilities,
    providerLabel: String,
    activeModel: String,
    activeBaseUrl: String = capabilities.baseUrl,
    activeProviderName: String = "",
    isUsingFallback: Boolean = false,
    isConfigured: Boolean,
    onDetect: () -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val matchedDiscovered = remember(capabilities.models, activeModel) {
        if (activeModel.isBlank()) {
            null
        } else {
            capabilities.models.firstOrNull {
                it.id.equals(activeModel, ignoreCase = true) ||
                    it.id.removePrefix("models/").equals(activeModel.removePrefix("models/"), ignoreCase = true)
            }
        }
    }
    val effectiveToolCalling = if (activeModel.isNotBlank()) {
        ApiConfigPolicy.resolveToolCalling(activeModel, activeBaseUrl, matchedDiscovered?.supportsToolCalling)
    } else {
        capabilities.toolCallingSupported
    }
    val effectiveRealtime = matchedDiscovered?.supportsRealtime
        ?: ApiConfigPolicy.supportsRealtimeVoice(activeModel, activeBaseUrl)
    val normalizedActive = activeBaseUrl.trim().trimEnd('/').lowercase()
    val normalizedCaps = capabilities.baseUrl.trim().trimEnd('/').lowercase()
    val isLiveVerified = capabilities.tested &&
        capabilities.reachable &&
        (normalizedActive.isBlank() || normalizedActive == normalizedCaps)
    val isVerifiedPreset = normalizedActive.isBlank() ||
        ApiConfigPolicy.isVerifiedUrl(activeBaseUrl) ||
        isLiveVerified

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onDetect,
                enabled = !capabilities.isLoading,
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
                        if (capabilities.isLoading) CoreR.string.api_provider_detecting else CoreR.string.api_test_connection,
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
                                            .clickable(onClick = onOpenPicker)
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

                    if (activeProviderName.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isUsingFallback) JarvisColors.WarningContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(
                                    if (isUsingFallback) CoreR.string.api_active_provider_fallback else CoreR.string.api_active_provider_label,
                                    activeProviderName,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isUsingFallback) JarvisColors.Warning else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }

                    // Model capability badges (tool calling, realtime, unverified)
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StatusBadge(
                            text = stringResource(
                                if (effectiveToolCalling) CoreR.string.api_badge_tool_calling else CoreR.string.api_badge_no_tools,
                            ),
                            tint = if (effectiveToolCalling) JarvisColors.Success else JarvisColors.Warning,
                        )
                        StatusBadge(
                            text = stringResource(
                                if (effectiveRealtime) CoreR.string.api_badge_realtime else CoreR.string.api_badge_http_mode,
                            ),
                            tint = if (effectiveRealtime) JarvisColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!isVerifiedPreset) {
                            StatusBadge(
                                text = stringResource(CoreR.string.api_badge_unverified),
                                tint = JarvisColors.Warning,
                            )
                        } else if (normalizedActive.isNotBlank()) {
                            StatusBadge(
                                text = stringResource(CoreR.string.api_badge_verified),
                                tint = JarvisColors.Success,
                            )
                        }
                    }

                    // Honest voice mode indicator
                    Text(
                        text = stringResource(
                            CoreR.string.api_voice_mode_label,
                            stringResource(
                                if (effectiveRealtime) CoreR.string.jarvis_voice_mode_realtime else CoreR.string.jarvis_voice_mode_http_fallback,
                            ),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (activeModel.isNotBlank() && !effectiveToolCalling) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = JarvisColors.WarningContainer,
                            border = BorderStroke(1.dp, JarvisColors.Warning.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth().testTag("no_tool_calling_warning"),
                        ) {
                            Text(
                                text = stringResource(CoreR.string.api_no_tool_calling_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = JarvisColors.Warning,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }

                    if (capabilities.tested && !capabilities.reachable && capabilities.errorMessage.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                capabilities.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }

                    if (capabilities.tested) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CapabilityRow(
                            icon = Icons.Default.Description,
                            label = stringResource(CoreR.string.cap_files_label),
                            status = stringResource(CoreR.string.cap_on_device),
                            active = capabilities.fileReadingSupported,
                        )
                        CapabilityRow(
                            icon = Icons.Default.Image,
                            label = stringResource(CoreR.string.cap_vision_label),
                            status = stringResource(
                                if (capabilities.visionSupported) CoreR.string.cap_ready else CoreR.string.cap_not_supported,
                            ),
                            active = capabilities.visionSupported,
                        )
                        CapabilityRow(
                            icon = Icons.Default.AutoAwesome,
                            label = stringResource(CoreR.string.cap_image_gen_label),
                            status = capabilities.imageGenModel ?: stringResource(CoreR.string.cap_none),
                            active = !capabilities.imageGenModel.isNullOrBlank(),
                        )
                        CapabilityRow(
                            icon = Icons.Default.Mic,
                            label = stringResource(CoreR.string.cap_stt_label),
                            status = capabilities.sttModel ?: stringResource(CoreR.string.cap_system_fallback),
                            active = !capabilities.sttModel.isNullOrBlank(),
                        )
                        CapabilityRow(
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            label = stringResource(CoreR.string.cap_tts_label),
                            status = capabilities.ttsModel ?: stringResource(CoreR.string.cap_system_fallback),
                            active = !capabilities.ttsModel.isNullOrBlank(),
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
) {
    Row(
        Modifier.fillMaxWidth(),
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

private enum class ModelFilter { ALL, VISION, IMAGE_GEN, AUDIO }

@Composable
internal fun DiscoveredModelPickerDialog(
    models: List<DiscoveredModel>,
    currentModel: String,
    onSelect: (DiscoveredModel) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ModelFilter.ALL) }

    val filtered = remember(models, query, filter) {
        val q = query.trim().lowercase()
        models.filter { m ->
            val matchesQuery = q.isEmpty() ||
                m.id.lowercase().contains(q) ||
                m.name.lowercase().contains(q)
            val matchesFilter = when (filter) {
                ModelFilter.ALL -> true
                ModelFilter.VISION -> m.supportsVision
                ModelFilter.IMAGE_GEN -> m.supportsImageOutput
                ModelFilter.AUDIO -> m.isAudioStt || m.isAudioTts
            }
            matchesQuery && matchesFilter
        }
    }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreR.string.cap_model_picker_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    if (item.supportsToolCalling) {
                                        MiniTag(stringResource(CoreR.string.api_badge_tool_calling), selected)
                                    }
                                    if (item.supportsRealtime) {
                                        MiniTag(stringResource(CoreR.string.api_badge_realtime), selected)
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
private fun StatusBadge(text: String, tint: Color) {
    Surface(
        shape = CircleShape,
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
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
