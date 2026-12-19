package uz.assistent.feature.settings

import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.PhoneAppActionExecutor
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.domain.model.InstalledPhoneApp
import uz.assistent.domain.model.PhoneAppActionKind
import uz.assistent.domain.model.PhoneAppActionPayload
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.DangerousActionPolicy

@Composable
fun ConnectedAppsScreen(
    onBack: () -> Unit,
    onRunWithAi: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ConnectedAppsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var activeTaskApp by remember { mutableStateOf<InstalledPhoneApp?>(null) }
    var pendingDangerousPayload by remember { mutableStateOf<PhoneAppActionPayload?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshScreenAgentStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("connected_apps_back_button"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(CoreR.string.back),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Text(
                        stringResource(CoreR.string.nav_connected_apps),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        stringResource(CoreR.string.connected_apps_count_badge, state.connectedCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Text(
                stringResource(CoreR.string.connected_apps_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (state.isScreenAgentEnabled) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    1.dp,
                    if (state.isScreenAgentEnabled) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("screen_agent_status_card"),
            ) {
                Column(
                    Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.isScreenAgentEnabled) {
                                            MaterialTheme.colorScheme.tertiary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                    ),
                            )
                            Icon(
                                Icons.Default.TouchApp,
                                contentDescription = null,
                                tint = if (state.isScreenAgentEnabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(CoreR.string.screen_agent_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    stringResource(
                                        if (state.isScreenAgentEnabled) CoreR.string.screen_agent_active else CoreR.string.screen_agent_inactive,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (state.isScreenAgentEnabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                        Text(
                            stringResource(CoreR.string.screen_agent_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!state.isScreenAgentEnabled) {
                            Text(
                                stringResource(CoreR.string.screen_agent_instruction),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Medium,
                            )
                            Button(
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
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("enable_screen_agent_button"),
                            ) {
                                Text(stringResource(CoreR.string.screen_agent_enable_cta))
                            }
                        }
                }
            }

            Spacer(Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        stringResource(CoreR.string.connected_apps_auto_run),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                    )
                    Switch(
                        checked = state.autoRunAppActions,
                        onCheckedChange = viewModel::setAutoRunAppActions,
                        modifier = Modifier.testTag("connected_apps_auto_run_switch"),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(CoreR.string.delete))
                        }
                    }
                },
                placeholder = { Text(stringResource(CoreR.string.connected_apps_search_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("connected_apps_search_field"),
            )

            Spacer(Modifier.height(8.dp))

            val chipColors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !state.onlyConnected,
                    onClick = { viewModel.setOnlyConnected(false) },
                    colors = chipColors,
                    label = { Text(stringResource(CoreR.string.connected_apps_filter_all, state.totalCount)) },
                    modifier = Modifier.testTag("connected_apps_filter_all"),
                )
                FilterChip(
                    selected = state.onlyConnected,
                    onClick = { viewModel.setOnlyConnected(true) },
                    colors = chipColors,
                    label = { Text(stringResource(CoreR.string.connected_apps_filter_connected, state.connectedCount)) },
                    modifier = Modifier.testTag("connected_apps_filter_connected"),
                )
            }

            Spacer(Modifier.height(8.dp))

            when {
                state.isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.filteredApps.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(CoreR.string.connected_apps_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.filteredApps, key = { it.packageName }) { app ->
                            PhoneAppCard(
                                app = app,
                                onToggleConnected = { connected ->
                                    viewModel.setAppConnected(app.packageName, connected)
                                },
                                onOpenTaskSheet = { activeTaskApp = app },
                            )
                        }
                    }
                }
            }
        }
    }

    activeTaskApp?.let { app ->
        ExecuteAppTaskDialog(
            app = app,
            onDismiss = { activeTaskApp = null },
            onExecuteDirect = { payload ->
                if (!app.isConnected) {
                    viewModel.setAppConnected(app.packageName, true)
                }
                activeTaskApp = null
                if (BlockedAppsPolicy.isBlockedAppQuery(payload.appLabel, payload.packageName, state.blockedApps)) {
                    viewModel.logAppAction(payload, "BLOCKED")
                    Toast.makeText(
                        context,
                        context.getString(CoreR.string.blocked_app_message),
                        Toast.LENGTH_LONG,
                    ).show()
                    return@ExecuteAppTaskDialog
                }
                val kind = PhoneAppActionKind.fromWire(payload.action)
                val isDangerous = DangerousActionPolicy.isDangerousAppAction(kind) ||
                    (kind == PhoneAppActionKind.OPEN && DangerousActionPolicy.isDangerous(
                        actionType = "OPEN_APP",
                        actionPayload = payload.packageName,
                        toolName = "connected_app_action",
                        inputSummary = payload.appLabel,
                    ))
                if (isDangerous) {
                    pendingDangerousPayload = payload
                } else {
                    PhoneAppActionExecutor.execute(context, payload)
                    viewModel.logAppAction(payload, "EXECUTED")
                }
            },
            onExecuteWithAi = { prompt ->
                if (!app.isConnected) {
                    viewModel.setAppConnected(app.packageName, true)
                }
                activeTaskApp = null
                onRunWithAi(prompt)
            },
        )
    }

    pendingDangerousPayload?.let { payload ->
        val actionSummary = buildString {
            append(payload.appLabel.ifBlank { payload.packageName })
            append(" · ")
            append(payload.action)
            if (payload.target.isNotBlank()) append(" (${payload.target})")
            if (payload.text.isNotBlank()) append("\n${payload.text.take(120)}")
        }
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = {
                viewModel.logAppAction(payload, "CANCELLED")
                pendingDangerousPayload = null
                Toast.makeText(
                    context,
                    context.getString(CoreR.string.action_cancelled_toast),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            title = {
                Text(
                    stringResource(
                        if (PhoneAppActionKind.fromWire(payload.action) == PhoneAppActionKind.CALL) {
                            CoreR.string.confirm_call_title
                        } else {
                            CoreR.string.confirm_dangerous_title
                        },
                    ),
                )
            },
            text = { Text(stringResource(CoreR.string.confirm_dangerous_message, actionSummary)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDangerousPayload = null
                        PhoneAppActionExecutor.execute(context, payload)
                        viewModel.logAppAction(payload, "EXECUTED")
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("connected_apps_confirm_dangerous_yes"),
                ) {
                    Text(stringResource(CoreR.string.confirm_yes))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.logAppAction(payload, "CANCELLED")
                        pendingDangerousPayload = null
                        Toast.makeText(
                            context,
                            context.getString(CoreR.string.action_cancelled_toast),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("connected_apps_confirm_dangerous_no"),
                ) {
                    Text(stringResource(CoreR.string.confirm_no))
                }
            },
        )
    }
}

@Composable
private fun PhoneAppCard(
    app: InstalledPhoneApp,
    onToggleConnected: (Boolean) -> Unit,
    onOpenTaskSheet: () -> Unit,
) {
    val context = LocalContext.current
    var iconBitmap by remember(app.packageName) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(app.packageName) {
        iconBitmap = withContext(Dispatchers.IO) {
            PhoneAppActionExecutor.loadAppIcon(context, app.packageName)
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (app.isConnected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenTaskSheet),
    ) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.size(44.dp),
                ) {
                    val bmp = iconBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = app.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Apps,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        app.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        app.packageName,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = app.isConnected,
                    onCheckedChange = onToggleConnected,
                    modifier = Modifier.testTag("app_connect_switch_${app.packageName}"),
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    app.supportedActions.forEach { kind ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Text(
                                stringResource(kind.labelRes()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = onOpenTaskSheet,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("app_run_task_${app.packageName}"),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(CoreR.string.connected_apps_run_task))
                }
            }
        }
    }
}

@Composable
private fun ExecuteAppTaskDialog(
    app: InstalledPhoneApp,
    onDismiss: () -> Unit,
    onExecuteDirect: (PhoneAppActionPayload) -> Unit,
    onExecuteWithAi: (String) -> Unit,
) {
    val defaultKind = app.supportedActions.firstOrNull { it != PhoneAppActionKind.OPEN }
        ?: PhoneAppActionKind.OPEN
    var selectedAction by remember(app.packageName) { mutableStateOf(defaultKind) }
    var target by remember(app.packageName) { mutableStateOf("") }
    var title by remember(app.packageName) { mutableStateOf("") }
    var text by remember(app.packageName) { mutableStateOf("") }

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(CoreR.string.connected_apps_task_title))
                Text(
                    app.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(CoreR.string.connected_apps_action_type),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val chipColors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    )
                    app.supportedActions.forEach { kind ->
                        FilterChip(
                            selected = selectedAction == kind,
                            onClick = { selectedAction = kind },
                            colors = chipColors,
                            leadingIcon = if (selectedAction == kind) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else {
                                null
                            },
                            label = { Text(stringResource(kind.labelRes())) },
                        )
                    }
                }

                if (selectedAction in setOf(
                        PhoneAppActionKind.MESSAGE,
                        PhoneAppActionKind.NAVIGATE,
                        PhoneAppActionKind.CALL,
                        PhoneAppActionKind.SMS,
                        PhoneAppActionKind.EMAIL,
                        PhoneAppActionKind.CALENDAR,
                        PhoneAppActionKind.SETTINGS,
                    )
                ) {
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        label = { Text(stringResource(CoreR.string.connected_apps_target_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_task_target_input"),
                    )
                }

                if (selectedAction in setOf(
                        PhoneAppActionKind.EMAIL,
                        PhoneAppActionKind.CALENDAR,
                        PhoneAppActionKind.SHARE,
                    )
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        label = { Text(stringResource(CoreR.string.connected_apps_title_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_task_title_input"),
                    )
                }

                if (selectedAction != PhoneAppActionKind.OPEN) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        maxLines = 4,
                        shape = RoundedCornerShape(12.dp),
                        label = { Text(stringResource(CoreR.string.connected_apps_text_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_task_text_input"),
                    )
                }

                OutlinedButton(
                    onClick = {
                        val details = listOf(
                            target.takeIf { it.isNotBlank() }?.let { "manzil: $it" },
                            title.takeIf { it.isNotBlank() }?.let { "sarlavha: $it" },
                            text.takeIf { it.isNotBlank() }?.let { "matn: $it" },
                        ).filterNotNull().joinToString(", ")
                        val prompt = buildString {
                            append("${app.label} (${app.packageName}) ilovasida '${selectedAction.wireName}' amalini bajar")
                            if (details.isNotBlank()) append(": $details")
                        }
                        onExecuteWithAi(prompt)
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("app_task_run_ai_button"),
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(CoreR.string.connected_apps_run_ai))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onExecuteDirect(
                        PhoneAppActionPayload(
                            packageName = app.packageName,
                            appLabel = app.label,
                            action = selectedAction.wireName,
                            target = target.trim(),
                            text = text.trim(),
                            title = title.trim(),
                        ),
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("app_task_execute_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(CoreR.string.connected_apps_execute_now))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(CoreR.string.cancel))
            }
        },
    )
}

@StringRes
private fun PhoneAppActionKind.labelRes(): Int = when (this) {
    PhoneAppActionKind.OPEN -> CoreR.string.app_action_open
    PhoneAppActionKind.MESSAGE -> CoreR.string.app_action_message
    PhoneAppActionKind.SEARCH -> CoreR.string.app_action_search
    PhoneAppActionKind.NAVIGATE -> CoreR.string.app_action_navigate
    PhoneAppActionKind.CALL -> CoreR.string.app_action_call
    PhoneAppActionKind.SMS -> CoreR.string.app_action_sms
    PhoneAppActionKind.EMAIL -> CoreR.string.app_action_email
    PhoneAppActionKind.CALENDAR -> CoreR.string.app_action_calendar
    PhoneAppActionKind.SHARE -> CoreR.string.app_action_share
    PhoneAppActionKind.SETTINGS -> CoreR.string.app_action_settings
}
