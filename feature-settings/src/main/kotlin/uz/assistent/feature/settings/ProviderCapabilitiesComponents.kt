package uz.assistent.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.assistent.core.R as CoreR
import uz.assistent.domain.model.DiscoveredModel
import uz.assistent.domain.model.ProviderCapabilities

@Composable
internal fun ProviderCapabilitiesCard(
    capabilities: ProviderCapabilities,
    isConfigured: Boolean,
    onDetect: () -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onDetect,
                enabled = isConfigured && !capabilities.isLoading,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("detect_capabilities_button"),
            ) {
                if (capabilities.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.size(8.dp))
                Text(
                    stringResource(
                        if (capabilities.isLoading) CoreR.string.cap_detecting else CoreR.string.cap_detect_btn,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (capabilities.models.isNotEmpty()) {
                OutlinedButton(
                    onClick = onOpenPicker,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("open_model_picker_button"),
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(
                        stringResource(CoreR.string.cap_pick_model, capabilities.models.size),
                        maxLines = 1,
                    )
                }
            }
        }

        if (capabilities.tested) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("capabilities_summary_card"),
            ) {
                Column(
                    Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(CoreR.string.cap_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    if (!capabilities.reachable && capabilities.errorMessage.isNotBlank()) {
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

                    CapabilityRow(
                        icon = Icons.Default.Image,
                        label = stringResource(CoreR.string.cap_vision_label),
                        status = stringResource(
                            if (capabilities.visionSupported) CoreR.string.cap_ready else CoreR.string.cap_not_supported,
                        ),
                        active = capabilities.visionSupported,
                    )
                    CapabilityRow(
                        icon = Icons.Default.Description,
                        label = stringResource(CoreR.string.cap_files_label),
                        status = stringResource(CoreR.string.cap_on_device),
                        active = capabilities.fileReadingSupported,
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
                        icon = Icons.Default.VolumeUp,
                        label = stringResource(CoreR.string.cap_tts_label),
                        status = capabilities.ttsModel ?: stringResource(CoreR.string.cap_system_fallback),
                        active = !capabilities.ttsModel.isNullOrBlank(),
                    )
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
                modifier = Modifier.size(18.dp),
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (active) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ) {
            Text(
                status,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 4.dp)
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
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreR.string.cap_model_picker_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().testTag("model_picker_search"),
                    singleLine = true,
                    label = { Text(stringResource(CoreR.string.cap_model_search_hint)) },
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = filter == ModelFilter.ALL,
                        onClick = { filter = ModelFilter.ALL },
                        label = { Text(stringResource(CoreR.string.focus_all)) },
                    )
                    FilterChip(
                        selected = filter == ModelFilter.VISION,
                        onClick = { filter = ModelFilter.VISION },
                        label = { Text(stringResource(CoreR.string.cap_badge_vision)) },
                    )
                    FilterChip(
                        selected = filter == ModelFilter.IMAGE_GEN,
                        onClick = { filter = ModelFilter.IMAGE_GEN },
                        label = { Text(stringResource(CoreR.string.cap_badge_image_gen)) },
                    )
                    FilterChip(
                        selected = filter == ModelFilter.AUDIO,
                        onClick = { filter = ModelFilter.AUDIO },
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
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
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
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (selected) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                if (!item.name.equals(item.id, ignoreCase = true)) {
                                    Text(
                                        item.id,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (item.supportsVision) {
                                        MiniTag(stringResource(CoreR.string.cap_badge_vision))
                                    }
                                    if (item.supportsImageOutput) {
                                        MiniTag(stringResource(CoreR.string.cap_badge_image_gen))
                                    }
                                    if (item.isAudioStt || item.isAudioTts) {
                                        MiniTag(stringResource(CoreR.string.cap_badge_voice))
                                    }
                                    if (item.supportsFileInput) {
                                        MiniTag(stringResource(CoreR.string.cap_badge_file))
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
private fun MiniTag(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
