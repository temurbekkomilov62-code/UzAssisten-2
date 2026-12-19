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
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import uz.assistent.core.R as CoreR
import uz.assistent.domain.model.WakeWordConfig

@Composable
internal fun WakeWordSettingsCard(
    accessKeyStored: String,
    wakeWordEnabled: Boolean,
    isListening: Boolean,
    isAssetPresent: Boolean,
    isBatteryOptimizationIgnored: Boolean,
    lastError: String?,
    onSaveKey: (String) -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onRefreshStatus: () -> Unit,
) {
    val context = LocalContext.current
    var keyDraft by remember(accessKeyStored) { mutableStateOf(accessKeyStored) }
    var revealKey by remember { mutableStateOf(false) }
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

    val hasKey = accessKeyStored.isNotBlank()

    val statusText = when {
        !hasKey -> stringResource(CoreR.string.wake_word_missing_key)
        !isAssetPresent -> stringResource(CoreR.string.wake_word_missing_ppn, WakeWordConfig.KEYWORD_ASSET_FILE)
        !lastError.isNullOrBlank() -> lastError
        isListening -> stringResource(CoreR.string.wake_word_status_listening)
        wakeWordEnabled -> stringResource(CoreR.string.wake_word_status_ready)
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
                !hasKey || !isAssetPresent || !lastError.isNullOrBlank() -> MaterialTheme.colorScheme.error
                isListening -> MaterialTheme.colorScheme.tertiary
                wakeWordEnabled -> uz.assistent.core.ui.theme.JarvisColors.Warning
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val badgeLabel = when {
                !hasKey -> "Kalit yo'q"
                !isAssetPresent -> "Fayl yo'q"
                !lastError.isNullOrBlank() -> "Xato"
                isListening -> "Faol"
                wakeWordEnabled -> "Tayyor"
                else -> "O'chiq"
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

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        stringResource(CoreR.string.wake_word_toggle_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (hasKey) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            !hasKey || !isAssetPresent || !lastError.isNullOrBlank() -> MaterialTheme.colorScheme.error
                            isListening -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Switch(
                    checked = wakeWordEnabled && hasKey,
                    enabled = hasKey,
                    onCheckedChange = { enable ->
                        if (!enable) {
                            onToggleEnabled(false)
                        } else if (!hasKey) {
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
