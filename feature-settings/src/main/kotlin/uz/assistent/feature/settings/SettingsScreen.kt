package uz.assistent.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.assistent.core.R as CoreR
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.ModelProfile
import uz.assistent.domain.model.SttMode
import uz.assistent.domain.model.ThemeStyle
import uz.assistent.domain.model.TtsProviderType

private enum class SettingsTab(val labelRes: Int) {
    GENERAL(CoreR.string.tab_general),
    AI_MODELS(CoreR.string.tab_ai_models),
    VOICE_MEDIA(CoreR.string.tab_voice_media),
    GITHUB(CoreR.string.tab_github),
}

private data class AiPreset(val label: String, val baseUrl: String, val model: String)
private data class VoicePreset(val labelRes: Int?, val label: String, val type: TtsProviderType, val baseUrl: String, val voiceId: String, val modelId: String)
private data class SttPreset(val label: String, val baseUrl: String, val model: String)
private data class ImagePreset(val label: String, val baseUrl: String, val model: String)

private val Presets = listOf(
    AiPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
    AiPreset("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash"),
    AiPreset("Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
    AiPreset("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
    AiPreset("Perplexity", "https://api.perplexity.ai", "sonar"),
    AiPreset("Lokal Ollama", "http://127.0.0.1:11434/v1", "llama3.2"),
)

private val VoicePresets = listOf(
    VoicePreset(CoreR.string.voice_preset_auto, "", TtsProviderType.AUTO, "", "alloy", "tts-1"),
    VoicePreset(null, "ElevenLabs (O'zbek/Klon)", TtsProviderType.ELEVENLABS, "https://api.elevenlabs.io/v1", "JBFqnCBsd6RMkjVDRZzb", "eleven_multilingual_v2"),
    VoicePreset(null, "OpenAI TTS", TtsProviderType.OPENAI_COMPAT, "https://api.openai.com/v1", "alloy", "tts-1"),
    VoicePreset(null, "Lokal XTTS / Kokoro", TtsProviderType.OPENAI_COMPAT, "http://127.0.0.1:8880/v1", "uzbek_clone", "xtts-v2"),
    VoicePreset(null, "Tizim TTS", TtsProviderType.SYSTEM, "", "", ""),
)

private val SttPresets = listOf(
    SttPreset("Groq Whisper", "https://api.groq.com/openai/v1", "whisper-large-v3-turbo"),
    SttPreset("OpenAI Whisper", "https://api.openai.com/v1", "whisper-1"),
    SttPreset("Lokal Whisper", "http://127.0.0.1:8000/v1", "Systran/faster-whisper-small"),
)

private val ImagePresets = listOf(
    ImagePreset("OpenAI DALL-E 3", "https://api.openai.com/v1", "dall-e-3"),
    ImagePreset("OpenAI GPT Image", "https://api.openai.com/v1", "gpt-image-1"),
    ImagePreset("Together FLUX", "https://api.together.xyz/v1", "black-forest-labs/FLUX.1-schnell"),
    ImagePreset("Lokal SD / ComfyUI", "http://127.0.0.1:7860/v1", "sdxl"),
)

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val ai by viewModel.ai.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val modelProfiles by viewModel.modelProfiles.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    val voice by viewModel.voice.collectAsStateWithLifecycle()
    val stt by viewModel.stt.collectAsStateWithLifecycle()
    val imageGen by viewModel.imageGen.collectAsStateWithLifecycle()
    val github by viewModel.github.collectAsStateWithLifecycle()
    val memories by viewModel.memoryFacts.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable { mutableStateOf(SettingsTab.GENERAL) }

    var baseUrl by remember(ai) { mutableStateOf(ai.baseUrl) }
    var model by remember(ai) { mutableStateOf(ai.model) }
    var apiKey by remember(ai) { mutableStateOf(ai.apiKey) }
    var tavily by remember(search) { mutableStateOf(search.tavilyKey) }

    var voiceProvider by remember(voice) { mutableStateOf(voice.provider) }
    var voiceUrl by remember(voice) { mutableStateOf(voice.baseUrl) }
    var voiceKey by remember(voice) { mutableStateOf(voice.apiKey) }
    var voiceId by remember(voice) { mutableStateOf(voice.voiceId) }
    var voiceModel by remember(voice) { mutableStateOf(voice.modelId) }

    var sttMode by remember(stt) { mutableStateOf(stt.mode) }
    var sttUrl by remember(stt) { mutableStateOf(stt.baseUrl) }
    var sttKey by remember(stt) { mutableStateOf(stt.apiKey) }
    var sttModel by remember(stt) { mutableStateOf(stt.model) }
    var sttLang by remember(stt) { mutableStateOf(stt.language) }

    var imgUrl by remember(imageGen) { mutableStateOf(imageGen.baseUrl) }
    var imgKey by remember(imageGen) { mutableStateOf(imageGen.apiKey) }
    var imgModel by remember(imageGen) { mutableStateOf(imageGen.model) }
    var imgSize by remember(imageGen) { mutableStateOf(imageGen.size) }

    var ghToken by remember(github) { mutableStateOf(github.token) }
    var ghUser by remember(github) { mutableStateOf(github.defaultUsername) }

    var saved by remember { mutableStateOf(false) }
    var newMemory by remember { mutableStateOf("") }
    var showAddModelDialog by remember { mutableStateOf(false) }
    var showModelPickerDialog by remember { mutableStateOf(false) }

    val saveAll = {
        viewModel.saveAi(baseUrl, model, apiKey)
        viewModel.saveSearch(tavily)
        viewModel.saveVoice(voiceProvider, voiceUrl, voiceKey, voiceId, voiceModel)
        viewModel.saveStt(sttMode, sttUrl, sttKey, sttModel, sttLang)
        viewModel.saveImageGen(imgUrl, imgKey, imgModel, imgSize)
        viewModel.saveGitHub(ghToken, ghUser)
        saved = true
    }

    val primaryGlow = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryGlow.copy(alpha = 0.10f), Color.Transparent),
                        center = Offset(size.width * 0.86f, size.height * 0.08f),
                        radius = size.maxDimension * 0.42f,
                    ),
                    radius = size.maxDimension * 0.42f,
                    center = Offset(size.width * 0.86f, size.height * 0.08f),
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(CoreR.string.back))
                    }
                    Text(stringResource(CoreR.string.settings), style = MaterialTheme.typography.headlineSmall)
                }
                Button(
                    onClick = saveAll,
                    shape = CircleShape,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_save_button"),
                ) {
                    if (saved) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(stringResource(if (saved) CoreR.string.saved else CoreR.string.save))
                }
            }

            Spacer(Modifier.height(12.dp))

            // Clean Category Tab Row
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SettingsTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    FilterChip(
                        selected = selected,
                        onClick = { activeTab = tab },
                        label = { Text(stringResource(tab.labelRes)) },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            when (activeTab) {
                SettingsTab.GENERAL -> {
                    Section(stringResource(CoreR.string.settings_theme)) {
                        ChipRow(ThemeStyle.entries, s.themeStyle, { it.label() }, viewModel::setThemeStyle)
                    }
                    Section(stringResource(CoreR.string.settings_dark)) {
                        ChipRow(DarkMode.entries, s.darkMode, { it.label() }, viewModel::setDarkMode)
                    }
                    Section(stringResource(CoreR.string.settings_language)) {
                        ChipRow(AppLanguage.entries, s.language, { it.label() }, viewModel::setLanguage)
                    }
                    Section(stringResource(CoreR.string.settings_agent)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToggleRow(
                                label = stringResource(CoreR.string.toggle_agent_tools),
                                checked = s.agentToolsEnabled,
                                onCheckedChange = viewModel::setAgentToolsEnabled,
                            )
                            ToggleRow(
                                label = stringResource(CoreR.string.toggle_web_fallback),
                                checked = s.webSearchFallbackEnabled,
                                onCheckedChange = viewModel::setWebSearchFallbackEnabled,
                            )
                            ToggleRow(
                                label = stringResource(CoreR.string.toggle_stream_animations),
                                checked = s.streamAnimationsEnabled,
                                onCheckedChange = viewModel::setStreamAnimationsEnabled,
                            )
                        }
                    }
                    Section(stringResource(CoreR.string.settings_memory)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newMemory,
                                    onValueChange = { newMemory = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    label = { Text(stringResource(CoreR.string.memory_hint)) },
                                )
                                IconButton(
                                    onClick = {
                                        viewModel.addMemory(newMemory)
                                        newMemory = ""
                                    },
                                    enabled = newMemory.isNotBlank(),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = stringResource(CoreR.string.memory_add))
                                }
                            }
                            if (memories.isEmpty()) {
                                Text(
                                    stringResource(CoreR.string.memory_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                memories.forEach { fact ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(fact.fact, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                            IconButton(onClick = { viewModel.deleteMemory(fact.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = stringResource(CoreR.string.delete))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsTab.AI_MODELS -> {
                    Section(stringResource(CoreR.string.settings_presets)) {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Presets.forEach { p ->
                                AssistChip(
                                    onClick = {
                                        baseUrl = p.baseUrl
                                        model = p.model
                                        saved = false
                                    },
                                    label = { Text(p.label) },
                                )
                            }
                        }
                    }

                    Section(stringResource(CoreR.string.settings_ai)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                baseUrl,
                                { baseUrl = it; saved = false },
                                Modifier.fillMaxWidth().testTag("settings_base_url"),
                                singleLine = true,
                                label = { Text(stringResource(CoreR.string.field_base_url)) },
                            )
                            OutlinedTextField(
                                model,
                                { model = it; saved = false },
                                Modifier.fillMaxWidth().testTag("settings_model"),
                                singleLine = true,
                                label = { Text(stringResource(CoreR.string.field_model)) },
                            )
                            OutlinedTextField(
                                apiKey,
                                { apiKey = it; saved = false },
                                Modifier.fillMaxWidth().testTag("settings_api_key"),
                                singleLine = true,
                                label = { Text(stringResource(CoreR.string.field_api_key)) },
                                visualTransformation = PasswordVisualTransformation(),
                            )
                            val canDetect = baseUrl.isNotBlank() &&
                                (apiKey.isNotBlank() || uz.assistent.domain.model.VoiceConfig.isLocalUrl(baseUrl))
                            ProviderCapabilitiesCard(
                                capabilities = capabilities,
                                isConfigured = canDetect,
                                onDetect = { viewModel.detectCapabilities(baseUrl, model, apiKey) },
                                onOpenPicker = { showModelPickerDialog = true },
                            )
                        }
                    }

                    Section(stringResource(CoreR.string.settings_extra_models)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (modelProfiles.isEmpty()) {
                                Text(
                                    stringResource(CoreR.string.extra_models_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                modelProfiles.forEach { profile ->
                                    val isActive = profile.baseUrl == ai.baseUrl && profile.model == ai.model
                                    ModelProfileCard(
                                        profile = profile,
                                        isActive = isActive,
                                        onActivate = { viewModel.activateModelProfile(profile.id) },
                                        onToggleFallback = { viewModel.toggleProfileFallback(profile) },
                                        onDelete = { viewModel.deleteModelProfile(profile.id) },
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { showAddModelDialog = true },
                                modifier = Modifier.testTag("add_extra_model_button"),
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.widthIn(min = 6.dp))
                                Text(stringResource(CoreR.string.model_add))
                            }
                        }
                    }

                    Section(stringResource(CoreR.string.settings_search)) {
                        OutlinedTextField(
                            tavily,
                            { tavily = it; saved = false },
                            Modifier.fillMaxWidth().testTag("settings_tavily_key"),
                            singleLine = true,
                            label = { Text(stringResource(CoreR.string.field_tavily)) },
                            visualTransformation = PasswordVisualTransformation(),
                        )
                    }
                }

                SettingsTab.VOICE_MEDIA -> {
                    Section(stringResource(CoreR.string.settings_voice)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VoicePresets.forEach { vp ->
                                    val presetSelected = when (vp.type) {
                                        TtsProviderType.AUTO -> voiceProvider == TtsProviderType.AUTO
                                        TtsProviderType.SYSTEM -> voiceProvider == TtsProviderType.SYSTEM
                                        else -> voiceProvider == vp.type && voiceUrl.contains(vp.baseUrl.take(18))
                                    }
                                    val chipLabel = vp.labelRes?.let { stringResource(it) } ?: vp.label
                                    FilterChip(
                                        selected = presetSelected,
                                        onClick = {
                                            voiceProvider = vp.type
                                            voiceUrl = vp.baseUrl
                                            if (vp.voiceId.isNotEmpty()) voiceId = vp.voiceId
                                            if (vp.modelId.isNotEmpty()) voiceModel = vp.modelId
                                            saved = false
                                        },
                                        label = { Text(chipLabel) },
                                    )
                                }
                            }
                            if (voiceProvider == TtsProviderType.AUTO) {
                                Text(
                                    stringResource(CoreR.string.voice_auto_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else if (voiceProvider != TtsProviderType.SYSTEM) {
                                OutlinedTextField(
                                    voiceUrl,
                                    { voiceUrl = it; saved = false },
                                    Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    label = { Text(stringResource(CoreR.string.field_voice_url)) },
                                )
                                OutlinedTextField(
                                    voiceKey,
                                    { voiceKey = it; saved = false },
                                    Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    label = { Text(stringResource(CoreR.string.field_voice_key)) },
                                    visualTransformation = PasswordVisualTransformation(),
                                )
                                OutlinedTextField(
                                    voiceId,
                                    { voiceId = it; saved = false },
                                    Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    label = { Text(stringResource(CoreR.string.field_voice_id)) },
                                )
                                OutlinedTextField(
                                    voiceModel,
                                    { voiceModel = it; saved = false },
                                    Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    label = { Text(stringResource(CoreR.string.field_voice_model)) },
                                )
                            }
                        }
                    }

                    Section(stringResource(CoreR.string.settings_stt)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    SttMode.AUTO to CoreR.string.stt_mode_auto,
                                    SttMode.CLOUD_WHISPER to CoreR.string.stt_mode_cloud,
                                    SttMode.SYSTEM to CoreR.string.stt_mode_system,
                                ).forEach { (modeItem, labelRes) ->
                                    FilterChip(
                                        selected = sttMode == modeItem,
                                        onClick = {
                                            sttMode = modeItem
                                            saved = false
                                        },
                                        label = { Text(stringResource(labelRes)) },
                                        modifier = Modifier.testTag("stt_mode_${modeItem.name.lowercase()}"),
                                    )
                                }
                            }
                            if (sttMode == SttMode.AUTO) {
                                Text(
                                    stringResource(CoreR.string.stt_auto_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (sttMode != SttMode.SYSTEM) {
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SttPresets.forEach { sp ->
                                        AssistChip(
                                            onClick = {
                                                sttMode = SttMode.CLOUD_WHISPER
                                                sttUrl = sp.baseUrl
                                                sttModel = sp.model
                                                saved = false
                                            },
                                            label = { Text(sp.label) },
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    sttUrl,
                                    { sttUrl = it; saved = false },
                                    Modifier.fillMaxWidth().testTag("settings_stt_url"),
                                    singleLine = true,
                                    label = { Text(stringResource(CoreR.string.field_stt_url)) },
                                )
                                OutlinedTextField(
                                    sttKey,
                                    { sttKey = it; saved = false },
                                    Modifier.fillMaxWidth().testTag("settings_stt_key"),
                                    singleLine = true,
                                    label = { Text(stringResource(CoreR.string.field_stt_key)) },
                                    visualTransformation = PasswordVisualTransformation(),
                                )
                                OutlinedTextField(
                                    sttModel,
                                    { sttModel = it; saved = false },
                                    Modifier.fillMaxWidth().testTag("settings_stt_model"),
                                    singleLine = true,
                                    label = { Text(stringResource(CoreR.string.field_stt_model)) },
                                )
                                OutlinedTextField(
                                    sttLang,
                                    { sttLang = it; saved = false },
                                    Modifier.fillMaxWidth().testTag("settings_stt_lang"),
                                    singleLine = true,
                                    label = { Text(stringResource(CoreR.string.field_stt_lang)) },
                                )
                            }
                        }
                    }

                    Section(stringResource(CoreR.string.settings_image_gen)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(CoreR.string.img_auto_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ImagePresets.forEach { ip ->
                                    AssistChip(
                                        onClick = {
                                            imgUrl = ip.baseUrl
                                            imgModel = ip.model
                                            saved = false
                                        },
                                        label = { Text(ip.label) },
                                    )
                                }
                            }
                            OutlinedTextField(
                                imgUrl,
                                { imgUrl = it; saved = false },
                                Modifier.fillMaxWidth().testTag("settings_img_url"),
                                singleLine = true,
                                label = { Text(stringResource(CoreR.string.field_img_url)) },
                            )
                            OutlinedTextField(
                                imgKey,
                                { imgKey = it; saved = false },
                                Modifier.fillMaxWidth().testTag("settings_img_key"),
                                singleLine = true,
                                label = { Text(stringResource(CoreR.string.field_img_key)) },
                                visualTransformation = PasswordVisualTransformation(),
                            )
                            OutlinedTextField(
                                imgModel,
                                { imgModel = it; saved = false },
                                Modifier.fillMaxWidth().testTag("settings_img_model"),
                                singleLine = true,
                                label = { Text(stringResource(CoreR.string.field_img_model)) },
                            )
                            OutlinedTextField(
                                imgSize,
                                { imgSize = it; saved = false },
                                Modifier.fillMaxWidth().testTag("settings_img_size"),
                                singleLine = true,
                                label = { Text(stringResource(CoreR.string.field_img_size)) },
                            )
                        }
                    }
                }

                SettingsTab.GITHUB -> {
                    Section(stringResource(CoreR.string.settings_github)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                ghUser,
                                { ghUser = it; saved = false },
                                Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(CoreR.string.field_github_user)) },
                            )
                            OutlinedTextField(
                                ghToken,
                                { ghToken = it; saved = false },
                                Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(CoreR.string.field_github_token)) },
                                visualTransformation = PasswordVisualTransformation(),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }

    if (showAddModelDialog) {
        AddModelProfileDialog(
            onDismiss = { showAddModelDialog = false },
            onSave = { pName, pUrl, pModel, pKey, pFallback ->
                viewModel.saveModelProfile(pName, pUrl, pModel, pKey, pFallback)
                showAddModelDialog = false
            },
        )
    }

    if (showModelPickerDialog) {
        DiscoveredModelPickerDialog(
            models = capabilities.models,
            currentModel = model,
            onSelect = { picked ->
                model = picked.id
                saved = false
                showModelPickerDialog = false
                viewModel.detectCapabilities(baseUrl, picked.id, apiKey)
            },
            onDismiss = { showModelPickerDialog = false },
        )
    }
}

@Composable
private fun ModelProfileCard(
    profile: ModelProfile,
    isActive: Boolean,
    onActivate: () -> Unit,
    onToggleFallback: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            1.dp,
            if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        profile.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        profile.model,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isActive) {
                    AssistChip(
                        onClick = {},
                        enabled = false,
                        leadingIcon = { Icon(Icons.Default.Check, contentDescription = null) },
                        label = { Text(stringResource(CoreR.string.model_active)) },
                    )
                } else {
                    TextButton(
                        onClick = onActivate,
                        modifier = Modifier.testTag("activate_model_${profile.id}"),
                    ) {
                        Text(stringResource(CoreR.string.model_activate))
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_model_${profile.id}"),
                ) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(CoreR.string.delete))
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    profile.baseUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                FilterChip(
                    selected = profile.isFallback,
                    onClick = onToggleFallback,
                    label = { Text(stringResource(CoreR.string.model_fallback_badge)) },
                    modifier = Modifier.testTag("fallback_model_${profile.id}"),
                )
            }
        }
    }
}

@Composable
private fun AddModelProfileDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, baseUrl: String, model: String, apiKey: String, isFallback: Boolean) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf(Presets.first().baseUrl) }
    var model by remember { mutableStateOf(Presets.first().model) }
    var apiKey by remember { mutableStateOf("") }
    var isFallback by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreR.string.model_add)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Presets.forEach { p ->
                        AssistChip(
                            onClick = {
                                if (name.isBlank()) name = p.label
                                baseUrl = p.baseUrl
                                model = p.model
                            },
                            label = { Text(p.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_model_name"),
                    singleLine = true,
                    label = { Text(stringResource(CoreR.string.model_profile_name)) },
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_model_url"),
                    singleLine = true,
                    label = { Text(stringResource(CoreR.string.field_base_url)) },
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_model_id"),
                    singleLine = true,
                    label = { Text(stringResource(CoreR.string.field_model)) },
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_model_key"),
                    singleLine = true,
                    label = { Text(stringResource(CoreR.string.field_api_key)) },
                    visualTransformation = PasswordVisualTransformation(),
                )
                ToggleRow(
                    label = stringResource(CoreR.string.model_fallback_toggle),
                    checked = isFallback,
                    onCheckedChange = { isFallback = it },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, baseUrl, model, apiKey, isFallback) },
                enabled = baseUrl.isNotBlank() && model.isNotBlank(),
                modifier = Modifier.testTag("dialog_save_model_button"),
            ) {
                Text(stringResource(CoreR.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(CoreR.string.cancel))
            }
        },
    )
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(16.dp))
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun <T> ChipRow(
    items: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            FilterChip(selected = item == selected, onClick = { onSelect(item) }, label = { Text(label(item)) })
        }
    }
}

@Composable
private fun ThemeStyle.label() = stringResource(
    when (this) {
        ThemeStyle.TEAL -> CoreR.string.theme_teal
        ThemeStyle.MONO -> CoreR.string.theme_mono
        ThemeStyle.DYNAMIC -> CoreR.string.theme_dynamic
    },
)

@Composable
private fun DarkMode.label() = stringResource(
    when (this) {
        DarkMode.SYSTEM -> CoreR.string.dark_system
        DarkMode.LIGHT -> CoreR.string.dark_light
        DarkMode.DARK -> CoreR.string.dark_dark
    },
)

@Composable
private fun AppLanguage.label() = stringResource(
    when (this) {
        AppLanguage.SYSTEM -> CoreR.string.lang_system
        AppLanguage.UZ -> CoreR.string.lang_uz
        AppLanguage.RU -> CoreR.string.lang_ru
        AppLanguage.EN -> CoreR.string.lang_en
    },
)
