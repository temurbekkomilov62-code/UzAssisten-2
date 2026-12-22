package uz.assistent.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.theme.JarvisColors

@Composable
fun AgentsScreen(
    isScreenAgentEnabled: Boolean,
    onOpenSettings: () -> Unit,
    onOpenConnectedApps: () -> Unit,
    onOpenVoiceCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = androidx.compose.ui.res.stringResource(CoreR.string.agents_screen_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = androidx.compose.ui.res.stringResource(CoreR.string.agents_screen_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(4.dp))

        AgentCard(
            icon = Icons.Outlined.AutoAwesome,
            title = androidx.compose.ui.res.stringResource(CoreR.string.agent_screen_title),
            description = androidx.compose.ui.res.stringResource(CoreR.string.agent_screen_desc),
            status = if (isScreenAgentEnabled)
                androidx.compose.ui.res.stringResource(CoreR.string.status_active)
            else
                androidx.compose.ui.res.stringResource(CoreR.string.status_inactive),
            statusColor = if (isScreenAgentEnabled) JarvisColors.Success else MaterialTheme.colorScheme.onSurfaceVariant,
            actionLabel = androidx.compose.ui.res.stringResource(CoreR.string.agent_open_settings),
            onAction = onOpenSettings,
        )

        AgentCard(
            icon = Icons.Outlined.GraphicEq,
            title = androidx.compose.ui.res.stringResource(CoreR.string.agent_voice_title),
            description = androidx.compose.ui.res.stringResource(CoreR.string.agent_voice_desc),
            status = androidx.compose.ui.res.stringResource(CoreR.string.status_active),
            statusColor = JarvisColors.Accent,
            actionLabel = androidx.compose.ui.res.stringResource(CoreR.string.agent_open),
            onAction = onOpenVoiceCall,
        )

        AgentCard(
            icon = Icons.Outlined.Apps,
            title = androidx.compose.ui.res.stringResource(CoreR.string.agent_apps_title),
            description = androidx.compose.ui.res.stringResource(CoreR.string.agent_apps_desc),
            status = null,
            statusColor = MaterialTheme.colorScheme.onSurfaceVariant,
            actionLabel = androidx.compose.ui.res.stringResource(CoreR.string.agent_open),
            onAction = onOpenConnectedApps,
        )
    }
}

@Composable
private fun AgentCard(
    icon: ImageVector,
    title: String,
    description: String,
    status: String?,
    statusColor: androidx.compose.ui.graphics.Color,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (status != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}
