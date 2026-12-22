package uz.assistent.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.domain.ai.WakeWordEngineType
import uz.assistent.domain.model.WakeWordConfig

@Composable
internal fun WakeWordSettingsCard(
    engineType: WakeWordEngineType,
    accessKeyStored: String,
    sensitivity: Float,
    wakeWordEnabled: Boolean,
    isListening: Boolean,
    isLoading: Boolean,
    isAssetPresent: Boolean,
    isBatteryOptimizationIgnored: Boolean,
    lastError: String?,
    onSelectEngine: (WakeWordEngineType) -> Unit,
    onSaveKey: (String) -> Unit,
    onSaveSensitivity: (Float) -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onRefreshStatus: () -> Unit,
) {
    val context = LocalContext.current
    var keyDraft by remember(accessKeyStored) { mutableStateOf(accessKeyStored) }
    var sensitivityDraft by remember(sensitivity) { mutableFloatStateOf(sensitivity) }
    var showMicRationale by remember { mutableStateOf(false) }
    var showBatteryConsent by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        onToggleEnabled(true)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onToggleEnabled(true)
            }
        } else {
            onToggleEnabled(false)
            Toast.makeText(
                context,
                context.getString(CoreR.string.wake_word_mic_denied),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    val isPorcupine = engineType == WakeWordEngineType.PICOVOICE
    val hasKey = accessKeyStored.isNotBlank()
    val canEnableWakeWord = if (isPorcupine) hasKey && isAssetPresent else isAssetPresent
    val micGrantedNow = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED

    val statusText = when {
        isPorcupine && !hasKey -> stringResource(CoreR.string.wake_word_missing_key)
        isPorcupine && !isAssetPresent -> stringResource(CoreR.string.wake_word_missing_ppn, WakeWordConfig.KEYWORD_ASSET_FILE)
        !isPorcupine && !isAssetPresent -> stringResource(CoreR.string.wake_word_missing_vosk_model, WakeWordConfig.VOSK_WAKE_MODEL_DIR)
        !lastError.isNullOrBlank() -> lastError
        isLoading -> stringResource(CoreR.string.wake_word_status_loading)
        wakeWordEnabled && !micGrantedNow -> stringResource(CoreR.string.wake_word_mic_rationale)
        isListening -> stringResource(CoreR.string.wake_word_status_listening)
        canEnableWakeWord -> stringResource(CoreR.string.wake_word_status_ready_short)
        else -> stringResource(CoreR.string.wake_word_status_off)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val badgeColor = when {
                (isPorcupine && !hasKey) || !isAssetPresent || !lastError.isNullOrBlank() -> MaterialTheme.colorScheme.error
                isLoading || (wakeWordEnabled && !micGrantedNow) -> JarvisColors.Warning
                isListening -> MaterialTheme.colorScheme.tertiary
                canEnableWakeWord -> JarvisColors.Success
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val badgeLabel = when {
                isPorcupine && !hasKey -> stringResource(CoreR.string.wake_word_status_needs_key)
                !isAssetPresent -> stringResource(CoreR.string.wake_word_status_model_missing)
                !lastError.isNullOrBlank() -> stringResource(CoreR.string.status_error)
                isLoading -> stringResource(CoreR.string.wake_word_status_loading)
                wakeWordEnabled && !micGrantedNow -> stringResource(CoreR.string.wake_word_permission_missing)
                isListening -> stringResource(CoreR.string.status_active)
                canEnableWakeWord -> stringResource(CoreR.string.wake_word_status_ready_short)
                else -> stringResource(CoreR.string.wake_word_status_off)
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    stringResource(CoreR.string.wake_word_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = CircleShape,
                    color = badgeColor.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Text(
                stringResource(CoreR.string.wake_word_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Dvigatel tanlash (Picovoice / Vosk)
            Text(
                stringResource(CoreR.string.wake_word_engine_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val orderedEngines = remember {
                listOf(WakeWordEngineType.VOSK, WakeWordEngineType.PICOVOICE)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                orderedEngines.forEach { type ->
                    val isSelected = type == engineType
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectEngine(type) },
                        label = {
                            Text(
                                stringResource(
                                    when (type) {
                                        WakeWordEngineType.VOSK -> CoreR.string.wake_word_engine_vosk
                                        WakeWordEngineType.PICOVOICE -> CoreR.string.wake_word_engine_porcupine
                                    },
                                ),
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("wake_engine_chip_${type.name.lowercase()}"),
                    )
                }
            }

            if (isPorcupine) {
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(stringResource(CoreR.string.wake_word_key_label)) },
                    leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("picovoice_key_input"),
                )

                Button(
                    onClick = {
                        onSaveKey(keyDraft)
                        Toast.makeText(
                            context,
                            context.getString(CoreR.string.wake_word_key_saved),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("picovoice_key_save_button"),
                ) {
                    Text(stringResource(CoreR.string.wake_word_key_save))
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        stringResource(CoreR.string.wake_word_toggle_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (canEnableWakeWord) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            (isPorcupine && !hasKey) || !isAssetPresent || !lastError.isNullOrBlank() -> MaterialTheme.colorScheme.error
                            isLoading -> JarvisColors.Warning
                            isListening -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Switch(
                    checked = wakeWordEnabled && canEnableWakeWord,
                    enabled = canEnableWakeWord,
                    onCheckedChange = { enable ->
                        if (!enable || !canEnableWakeWord) {
                            onToggleEnabled(false)
                        } else {
                            val micGranted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!micGranted) {
                                showMicRationale = true
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onToggleEnabled(true)
                            }
                        }
                    },
                    modifier = Modifier.testTag("wake_word_toggle_switch"),
                )
            }

            // Sinov uchun sezgirlik sozlamasi (Vosk va Porcupine uchun saqlanadi)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(
                        CoreR.string.wake_word_sensitivity_label,
                        (sensitivityDraft * 100).toInt(),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Slider(
                    value = sensitivityDraft,
                    onValueChange = { sensitivityDraft = it },
                    onValueChangeFinished = { onSaveSensitivity(sensitivityDraft) },
                    valueRange = WakeWordConfig.MIN_SENSITIVITY..WakeWordConfig.MAX_SENSITIVITY,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("wake_word_sensitivity_slider"),
                )
                Text(
                    text = stringResource(CoreR.string.wake_word_sensitivity_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (isBatteryOptimizationIgnored) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        stringResource(CoreR.string.wake_word_battery_ignored),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            } else {
                OutlinedButton(
                    onClick = { showBatteryConsent = true },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("wake_word_battery_button"),
                ) {
                    Icon(Icons.Default.BatteryChargingFull, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(CoreR.string.wake_word_battery_button))
                }
            }
        }
    }

    if (showMicRationale) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = {
                showMicRationale = false
                onToggleEnabled(false)
            },
            title = { Text(stringResource(CoreR.string.wake_word_title)) },
            text = { Text(stringResource(CoreR.string.wake_word_mic_rationale)) },
            confirmButton = {
                Button(
                    onClick = {
                        showMicRationale = false
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("wake_word_mic_allow_button"),
                ) {
                    Text(stringResource(CoreR.string.voice_perm_grant))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showMicRationale = false
                        onToggleEnabled(false)
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }

    if (showBatteryConsent) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showBatteryConsent = false },
            title = { Text(stringResource(CoreR.string.wake_word_battery_dialog_title)) },
            text = { Text(stringResource(CoreR.string.wake_word_battery_dialog_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showBatteryConsent = false
                        val opened = runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                },
                            )
                        }.isSuccess
                        if (!opened) {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }.onFailure {
                                Toast.makeText(
                                    context,
                                    context.getString(CoreR.string.wake_word_battery_open_failed),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                        onRefreshStatus()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("wake_word_battery_confirm_button"),
                ) {
                    Text(stringResource(CoreR.string.wake_word_battery_agree))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showBatteryConsent = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }
}
