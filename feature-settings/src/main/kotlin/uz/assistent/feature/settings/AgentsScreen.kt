package uz.assistent.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.components.UzIconTile
import uz.assistent.core.ui.components.UzOutlinePill
import uz.assistent.core.ui.components.UzPrimaryCta
import uz.assistent.core.ui.components.UzSoftBorderCard
import uz.assistent.core.ui.components.UzTopBar
import uz.assistent.core.ui.theme.UzAccents

@Composable
fun AgentsScreen(
    isScreenAgentEnabled: Boolean,
    onOpenSettings: () -> Unit,
    onOpenConnectedApps: () -> Unit,
    onOpenVoiceCall: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenMenu: (() -> Unit)? = null,
    onOpenConnectors: (() -> Unit)? = null,
    onOpenDeviceFiles: (() -> Unit)? = null,
    connectedAppsCount: Int = 0,
    deviceFilesCount: Int = 0,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        UzTopBar(
            title = stringResource(CoreR.string.agents_screen_title),
            subtitle = stringResource(CoreR.string.agents_screen_subtitle),
            onMenu = onOpenMenu,
        )
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Ovoz agenti
                AgentRowCard(
                    icon = Icons.Outlined.GraphicEq,
                    tint = UzAccents.Amber,
                    title = stringResource(CoreR.string.agent_voice_title),
                    description = stringResource(CoreR.string.agent_voice_desc),
                    action = {
                        UzPrimaryCta(
                            text = stringResource(CoreR.string.agent_open),
                            onClick = onOpenVoiceCall,
                            leadingIcon = null,
                        )
                    },
                )

                // Ulangan ilovalar agenti
                AgentRowCard(
                    icon = Icons.Outlined.Apps,
                    tint = UzAccents.Cyan,
                    title = stringResource(CoreR.string.agent_apps_title),
                    description = stringResource(CoreR.string.agent_apps_desc) + " ($connectedAppsCount)",
                    action = {
                        UzOutlinePill(
                            text = stringResource(CoreR.string.agent_open),
                            onClick = onOpenConnectedApps,
                        )
                    },
                )

                // Ulagichlar
                if (onOpenConnectors != null) {
                    AgentRowCard(
                        icon = Icons.Default.Link,
                        tint = UzAccents.Violet,
                        title = stringResource(CoreR.string.agents_connectors_title),
                        description = stringResource(CoreR.string.agents_connectors_desc),
                        action = {
                            UzOutlinePill(
                                text = stringResource(CoreR.string.agent_open),
                                onClick = onOpenConnectors,
                            )
                        },
                    )
                }

                // Qurilma fayllari va rasmlar
                if (onOpenDeviceFiles != null) {
                    AgentRowCard(
                        icon = Icons.Default.FolderOpen,
                        tint = Color(0xFF2DD4BF),
                        title = stringResource(CoreR.string.agents_device_files_title),
                        description = stringResource(CoreR.string.agents_device_files_desc, deviceFilesCount),
                        action = {
                            UzOutlinePill(
                                text = stringResource(CoreR.string.agent_open),
                                onClick = onOpenDeviceFiles,
                            )
                        },
                    )
                }

                // Ekran agenti (mini app dagi kabi: surface + outline-variant, settings tugmasi)
                val shape = RoundedCornerShape(20.dp)
                Surface(
                    shape = shape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        UzIconTile(icon = Icons.Outlined.Apps, tint = UzAccents.Violet)
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(CoreR.string.agent_screen_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                stringResource(CoreR.string.agent_screen_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        UzOutlinePill(
                            text = stringResource(CoreR.string.agent_open_settings),
                            onClick = onOpenSettings,
                            leadingIcon = Icons.Default.Settings,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentRowCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    description: String,
    action: @Composable () -> Unit,
) {
    UzSoftBorderCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            UzIconTile(icon = icon, tint = tint)
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            action()
        }
    }
}
