package uz.assistent.feature.settings

import android.widget.Toast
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.ConnectorTokens
import uz.assistent.core.ui.ConnectorTokensStore
import uz.assistent.core.ui.CustomConnector
import uz.assistent.core.ui.CustomConnectorStore
import uz.assistent.core.ui.components.UzPrimaryCta
import uz.assistent.core.ui.components.UzSoftBorderCard
import uz.assistent.core.ui.components.UzTopBar
import uz.assistent.core.ui.theme.JarvisColors
import uz.assistent.core.ui.theme.JetBrainsMonoFontFamily
import uz.assistent.core.ui.theme.UzAccents
import uz.assistent.domain.connectors.ConnectorCatalog
import uz.assistent.domain.connectors.ConnectorCategory
import uz.assistent.domain.connectors.SharedConnectorStore

@Composable
fun ConnectorsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val initial = remember { ConnectorTokensStore.get(context) }
    var notion by remember { mutableStateOf(initial.notionToken) }
    var slack by remember { mutableStateOf(initial.slackToken) }
    var spotify by remember { mutableStateOf(initial.spotifyToken) }
    var telegram by remember { mutableStateOf(initial.telegramBotToken) }
    var telegramChat by remember { mutableStateOf(initial.telegramDefaultChatId) }
    var instagram by remember { mutableStateOf(initial.instagramToken) }
    var google by remember { mutableStateOf(initial.googleToken) }
    var todoist by remember { mutableStateOf(initial.todoistToken) }
    var trelloKey by remember { mutableStateOf(initial.trelloKey) }
    var trelloToken by remember { mutableStateOf(initial.trelloToken) }
    var dropbox by remember { mutableStateOf(initial.dropboxToken) }
    var onedrive by remember { mutableStateOf(initial.onedriveToken) }
    var whatsapp by remember { mutableStateOf(initial.whatsappToken) }
    var whatsappPhone by remember { mutableStateOf(initial.whatsappPhoneId) }
    var customList by remember { mutableStateOf(CustomConnectorStore.all(context)) }
    var customName by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }
    var customDesc by remember { mutableStateOf("") }
    var customAuth by remember { mutableStateOf("") }
    var customMethod by remember { mutableStateOf("POST") }
    var showCatalogTab by remember { mutableStateOf(true) }

    val connectorStore = remember { SharedConnectorStore.instance }
    val enabledMap by connectorStore.enabledMap.collectAsStateWithLifecycle()
    val customMcpServers by connectorStore.customMcpServers.collectAsStateWithLifecycle()
    var selectedCategory by remember { mutableStateOf(ConnectorCategory.ALL) }
    var catalogQuery by remember { mutableStateOf("") }
    var showAddMcpDialog by remember { mutableStateOf(false) }
    val filteredCatalog = remember(selectedCategory, catalogQuery) {
        ConnectorCatalog.filter(selectedCategory, catalogQuery)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        UzTopBar(
            title = stringResource(CoreR.string.connectors_title),
            subtitle = stringResource(CoreR.string.connectors_subtitle),
            onBack = onBack,
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(true to "Katalog & MCP", false to "Tokenlar & Webhook").forEach { (isCatalog, label) ->
                val active = showCatalogTab == isCatalog
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) UzAccents.Cyan.copy(alpha = 0.16f) else JarvisColors.Surface,
                    border = BorderStroke(
                        1.dp,
                        if (active) UzAccents.Cyan.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showCatalogTab = isCatalog },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) UzAccents.Cyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        if (showCatalogTab) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = catalogQuery,
                    onValueChange = { catalogQuery = it },
                    placeholder = { Text("Ulagich qidirish…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = { showAddMcpDialog = true }) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("MCP")
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ConnectorCategory.entries.forEach { cat ->
                    val active = selectedCategory == cat
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) UzAccents.Cyan.copy(alpha = 0.16f) else JarvisColors.Surface,
                        border = BorderStroke(
                            1.dp,
                            if (active) UzAccents.Cyan.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.clickable { selectedCategory = cat },
                    ) {
                        Text(
                            text = cat.labelUz,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) UzAccents.Cyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (selectedCategory == ConnectorCategory.ALL || selectedCategory == ConnectorCategory.MCP) {
                    customMcpServers.forEach { server ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = JarvisColors.SurfaceMid,
                            border = BorderStroke(1.dp, UzAccents.Violet.copy(alpha = 0.45f)),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Outlined.Hub, contentDescription = null, tint = UzAccents.Violet)
                                Column(Modifier.weight(1f)) {
                                    Text(server.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        server.endpointUrl,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { connectorStore.removeMcpServer(server.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "O'chirish", tint = JarvisColors.Error)
                                }
                            }
                        }
                    }
                }
                filteredCatalog.forEach { item ->
                    val enabled = enabledMap[item.id] == true
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = JarvisColors.Surface,
                        border = BorderStroke(
                            1.dp,
                            if (enabled) UzAccents.Cyan.copy(alpha = 0.38f) else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "${item.authType.labelUz} · ${if (enabled) "Faol" else "O'chiq"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (enabled) JarvisColors.Success else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = enabled,
                                    onCheckedChange = { connectorStore.setEnabled(item.id, it) },
                                )
                            }
                            Text(
                                item.subtitleUz,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                item.capabilities.joinToString(" · "),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = UzAccents.Violet,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        } else {

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ConnectorTokenField(stringResource(CoreR.string.connectors_notion), notion, onChange = { notion = it })
            ConnectorTokenField(stringResource(CoreR.string.connectors_slack), slack, onChange = { slack = it })
            ConnectorTokenField(stringResource(CoreR.string.connectors_spotify), spotify, onChange = { spotify = it })
            ConnectorTokenField(stringResource(CoreR.string.connectors_telegram), telegram, onChange = { telegram = it })
            OutlinedTextField(
                value = telegramChat,
                onValueChange = { telegramChat = it },
                label = { Text(stringResource(CoreR.string.connectors_telegram_chat)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            ConnectorTokenField(stringResource(CoreR.string.connectors_instagram), instagram, onChange = { instagram = it })
            ConnectorTokenField(stringResource(CoreR.string.connectors_google), google, onChange = { google = it })
            ConnectorTokenField(stringResource(CoreR.string.connectors_todoist), todoist, onChange = { todoist = it })
            ConnectorTokenField(stringResource(CoreR.string.connectors_trello_key), trelloKey, onChange = { trelloKey = it })
            ConnectorTokenField(stringResource(CoreR.string.connectors_trello_token), trelloToken, onChange = { trelloToken = it })
            ConnectorTokenField(stringResource(CoreR.string.connectors_dropbox), dropbox, onChange = { dropbox = it })
            ConnectorTokenField(stringResource(CoreR.string.connectors_onedrive), onedrive, onChange = { onedrive = it })
            ConnectorTokenField(stringResource(CoreR.string.connectors_whatsapp), whatsapp, onChange = { whatsapp = it })
            OutlinedTextField(
                value = whatsappPhone,
                onValueChange = { whatsappPhone = it },
                label = { Text(stringResource(CoreR.string.connectors_whatsapp_phone)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(16.dp))
        UzPrimaryCta(
            text = stringResource(CoreR.string.connectors_save),
            onClick = {
                ConnectorTokensStore.save(
                    context,
                    ConnectorTokens(
                        notionToken = notion.trim(),
                        slackToken = slack.trim(),
                        spotifyToken = spotify.trim(),
                        telegramBotToken = telegram.trim(),
                        telegramDefaultChatId = telegramChat.trim(),
                        instagramToken = instagram.trim(),
                        googleToken = google.trim(),
                        todoistToken = todoist.trim(),
                        trelloKey = trelloKey.trim(),
                        trelloToken = trelloToken.trim(),
                        dropboxToken = dropbox.trim(),
                        onedriveToken = onedrive.trim(),
                        whatsappToken = whatsapp.trim(),
                        whatsappPhoneId = whatsappPhone.trim(),
                    ),
                )
                Toast.makeText(context, context.getString(CoreR.string.connectors_saved), Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(CoreR.string.connectors_custom_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(CoreR.string.connectors_custom_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))

        if (customList.isEmpty()) {
            Text(
                stringResource(CoreR.string.connectors_custom_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            customList.forEach { connector ->
                UzSoftBorderCard(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                    Text(
                        "${connector.name} • ${connector.method}" + if (!connector.enabled) " (o'chirilgan)" else "",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        connector.url + if (connector.lastStatus.isNotBlank()) " • ${connector.lastStatus}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                CustomConnectorStore.save(context, connector.copy(enabled = !connector.enabled))
                                customList = CustomConnectorStore.all(context)
                            },
                        ) {
                            Text(
                                stringResource(
                                    if (connector.enabled) CoreR.string.connectors_custom_disable else CoreR.string.connectors_custom_enable,
                                ),
                            )
                        }
                        TextButton(
                            onClick = {
                                CustomConnectorStore.delete(context, connector.id)
                                customList = CustomConnectorStore.all(context)
                            },
                        ) {
                            Text(stringResource(CoreR.string.connectors_custom_delete))
                        }
                    }
                }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ConnectorTokenField(stringResource(CoreR.string.connectors_custom_name), customName, onChange = { customName = it }, secret = false)
            ConnectorTokenField(stringResource(CoreR.string.connectors_custom_url), customUrl, onChange = { customUrl = it }, secret = false)
            ConnectorTokenField(stringResource(CoreR.string.connectors_custom_desc), customDesc, onChange = { customDesc = it }, secret = false)
            ConnectorTokenField(stringResource(CoreR.string.connectors_custom_auth), customAuth, onChange = { customAuth = it })
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(
                onClick = { customMethod = if (customMethod == "POST") "GET" else "POST" },
            ) {
                Text(stringResource(CoreR.string.connectors_custom_method, customMethod))
            }
            UzPrimaryCta(
                text = stringResource(CoreR.string.connectors_custom_add),
                onClick = {
                    val name = customName.trim()
                    val url = customUrl.trim()
                    if (name.isBlank() || url.isBlank()) {
                        Toast.makeText(context, context.getString(CoreR.string.connectors_custom_need_name_url), Toast.LENGTH_SHORT).show()
                    } else {
                        CustomConnectorStore.save(
                            context,
                            CustomConnector(
                                name = name,
                                url = url,
                                method = customMethod,
                                authHeader = customAuth.trim(),
                                description = customDesc.trim(),
                                enabled = true,
                            ),
                        )
                        customList = CustomConnectorStore.all(context)
                        customName = ""
                        customUrl = ""
                        customDesc = ""
                        customAuth = ""
                        Toast.makeText(context, context.getString(CoreR.string.connectors_custom_added), Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
        Spacer(Modifier.height(24.dp))
        }
    }

    if (showAddMcpDialog) {
        var mcpName by remember { mutableStateOf("") }
        var mcpUrl by remember { mutableStateOf("https://") }
        var mcpToken by remember { mutableStateOf("") }
        var mcpErr by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddMcpDialog = false },
            title = { Text("MCP Server qo'shish") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = mcpName,
                        onValueChange = { mcpName = it; mcpErr = null },
                        label = { Text("Server nomi") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = mcpUrl,
                        onValueChange = { mcpUrl = it; mcpErr = null },
                        label = { Text("Endpoint URL (https://)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = mcpToken,
                        onValueChange = { mcpToken = it },
                        label = { Text("Bearer token (ixtiyoriy)") },
                        singleLine = true,
                    )
                    if (mcpErr != null) {
                        Text(mcpErr!!, style = MaterialTheme.typography.bodySmall, color = JarvisColors.Error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val res = connectorStore.addMcpServer(mcpName, mcpUrl, mcpToken)
                        if (res.isSuccess) showAddMcpDialog = false
                        else mcpErr = res.exceptionOrNull()?.message
                    },
                ) {
                    Text("Qo'shish")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMcpDialog = false }) {
                    Text("Bekor qilish")
                }
            },
        )
    }
}

@Composable
private fun ConnectorTokenField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    secret: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

