package uz.assistent.feature.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import uz.assistent.core.R as CoreR
import uz.assistent.core.ui.ConnectorTokens
import uz.assistent.core.ui.ConnectorTokensStore
import uz.assistent.core.ui.CustomConnector
import uz.assistent.core.ui.CustomConnectorStore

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

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("connectors_back_button")) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(CoreR.string.back),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Column {
                Text(
                    stringResource(CoreR.string.connectors_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    stringResource(CoreR.string.connectors_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        @Composable
        fun field(label: String, value: String, onChange: (String) -> Unit, secret: Boolean = true) {
            OutlinedTextField(
                value = value,
                onValueChange = onChange,
                label = { Text(label) },
                visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            field(stringResource(CoreR.string.connectors_notion), notion, onChange = { notion = it })
            field(stringResource(CoreR.string.connectors_slack), slack, onChange = { slack = it })
            field(stringResource(CoreR.string.connectors_spotify), spotify, onChange = { spotify = it })
            field(stringResource(CoreR.string.connectors_telegram), telegram, onChange = { telegram = it })
            OutlinedTextField(
                value = telegramChat,
                onValueChange = { telegramChat = it },
                label = { Text(stringResource(CoreR.string.connectors_telegram_chat)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            field(stringResource(CoreR.string.connectors_instagram), instagram, onChange = { instagram = it })
            field(stringResource(CoreR.string.connectors_google), google, onChange = { google = it })
            field(stringResource(CoreR.string.connectors_todoist), todoist, onChange = { todoist = it })
            field(stringResource(CoreR.string.connectors_trello_key), trelloKey, onChange = { trelloKey = it })
            field(stringResource(CoreR.string.connectors_trello_token), trelloToken, onChange = { trelloToken = it })
            field(stringResource(CoreR.string.connectors_dropbox), dropbox, onChange = { dropbox = it })
            field(stringResource(CoreR.string.connectors_onedrive), onedrive, onChange = { onedrive = it })
            field(stringResource(CoreR.string.connectors_whatsapp), whatsapp, onChange = { whatsapp = it })
            OutlinedTextField(
                value = whatsappPhone,
                onValueChange = { whatsappPhone = it },
                label = { Text(stringResource(CoreR.string.connectors_whatsapp_phone)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(16.dp))
        Button(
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
            modifier = Modifier.fillMaxWidth().testTag("connectors_save_button"),
        ) {
            Text(stringResource(CoreR.string.connectors_save))
        }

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
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .padding(12.dp),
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

        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            field(stringResource(CoreR.string.connectors_custom_name), customName, onChange = { customName = it }, secret = false)
            field(stringResource(CoreR.string.connectors_custom_url), customUrl, onChange = { customUrl = it }, secret = false)
            field(stringResource(CoreR.string.connectors_custom_desc), customDesc, onChange = { customDesc = it }, secret = false)
            field(stringResource(CoreR.string.connectors_custom_auth), customAuth, onChange = { customAuth = it })
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(
                onClick = { customMethod = if (customMethod == "POST") "GET" else "POST" },
            ) {
                Text(stringResource(CoreR.string.connectors_custom_method, customMethod))
            }
            Button(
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
            ) {
                Text(stringResource(CoreR.string.connectors_custom_add))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
