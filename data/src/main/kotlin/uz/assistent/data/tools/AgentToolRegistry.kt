package uz.assistent.data.tools

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import androidx.core.content.ContextCompat
import android.os.BatteryManager
import android.os.Build
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import uz.assistent.data.routines.AgentRoutine
import uz.assistent.data.routines.RoutineStore
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.ContactsGateway
import uz.assistent.domain.ai.DeviceControlGateway
import uz.assistent.domain.ai.DeviceControlResult
import uz.assistent.domain.ai.FilesGateway
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.ai.ToolResult
import uz.assistent.domain.model.PhoneAppActionKind
import uz.assistent.domain.model.PhoneAppActionPayload
import uz.assistent.domain.model.UserAccountProfile
import uz.assistent.domain.freebuff.FileCandidate
import uz.assistent.domain.freebuff.FreeBuffFilePicker
import uz.assistent.domain.freebuff.FreeBuffOrchestrator
import uz.assistent.domain.freebuff.FreeBuffPatchEngine
import uz.assistent.domain.freebuff.FreeBuffReviewer
import uz.assistent.domain.freebuff.PatchStatus
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.skydive.AnnotationStyle
import uz.assistent.domain.skydive.SkydiveActionKind
import uz.assistent.domain.skydive.SkydiveAnnotation
import uz.assistent.domain.skydive.SkydiveMode
import uz.assistent.domain.skydive.SkydiveReflexEngine
import uz.assistent.domain.skydive.SkydiveRuntime
import uz.assistent.domain.tools.DangerousActionPolicy
import uz.assistent.domain.tools.HighlightTone
import uz.assistent.domain.tools.MakeCallTool
import uz.assistent.domain.tools.MathEvaluator
import uz.assistent.core.ui.ConnectorTokensStore
import uz.assistent.domain.tools.SearchContactsTool
import uz.assistent.domain.tools.SendSmsTool
import uz.assistent.domain.ultron.UltronNodeGrounder

@Singleton
class AgentToolRegistry @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
    private val memory: MemoryRepository,
    private val config: ConfigRepository,
    private val inspector: ProviderInspector,
    private val phoneAppsGateway: PhoneAppsGateway,
    private val contactsGateway: ContactsGateway,
    private val screenAgent: ScreenAgentController,
    private val settingsRepository: SettingsRepository,
    private val deviceControl: DeviceControlGateway,
    private val filesGateway: FilesGateway,
    private val toolLogRepository: uz.assistent.domain.ai.ToolLogRepository,
) {
    val allTools: List<AgentTool> by lazy {
        listOf(
            CalculateTool(),
            FetchUrlTool(client),
            RememberFactTool(memory),
            UserProfileTool(settingsRepository),
            GetTimeTool(),
            DeviceStatusTool(context),
            GetLocationTool(context),
            ShellTool(context),
            ClipboardTool(context),
            RecentActionsTool(toolLogRepository),
            SetAlarmTool(),
            SetTimerTool(),
            FlashlightTool(deviceControl),
            AirplaneModeTool(deviceControl),
            HotspotTool(deviceControl),
            SearchFilesTool(filesGateway),
            ReadFileTool(filesGateway),
            OpenUrlTool(),
            ComposeEmailTool(),
            SearchContactsTool(contactsGateway),
            SendSmsTool(contactsGateway),
            MakeCallTool(contactsGateway),
            ConnectedAppsTool(phoneAppsGateway),
            RunAppActionTool(phoneAppsGateway, screenAgent),
            OpenAppTool(context, phoneAppsGateway),
            ScreenReadTool(context, screenAgent),
            ScreenTapTool(screenAgent),
            ScreenTypeTool(screenAgent),
            ScreenScrollTool(screenAgent),
            ScreenNavigateTool(screenAgent),
            ScreenScreenshotTool(context, screenAgent),
            ScreenAnnotateTool(screenAgent),
            SkydiveModeTool(),
            SkydiveReflexTool(screenAgent),
            FreeBuffPlanTool(),
            FreeBuffPickFilesTool(),
            FreeBuffDiffTool(),
            FreeBuffPatchTool(),
            ScheduleRoutineTool(context),
            ListRoutinesTool(context),
            CancelRoutineTool(context),
            CloudComputerTool(client, config),
            ShareToAppTool(),
            GitHubReposTool(client, config),
            GitHubReadFileTool(client, config),
            GitHubCreateIssueTool(client, config),
            GenerateImageTool(context, client, config, inspector),
            CreateFileTool(context),
            ScheduleReminderTool(context),
            NotionSearchTool(context, client),
            SlackSendMessageTool(context, client),
            TelegramSendMessageTool(context, client),
            SpotifyStatusTool(context, client),
            GoogleDriveListTool(context, client),
            GoogleDriveReadTool(context, client),
            GoogleDriveCreateTool(context, client),
            GmailListTool(context, client),
            GmailReadTool(context, client),
            GmailSendTool(context, client),
            CalendarListEventsTool(context, client),
            CalendarCreateEventTool(context, client),
            GoogleDocsReadTool(context, client),
            GoogleDocsCreateTool(context, client),
            GoogleSheetsReadTool(context, client),
            GoogleSheetsAppendTool(context, client),
            InstagramProfileTool(context, client),
            GoogleDocsAppendTool(context, client),
            GoogleSheetsUpdateTool(context, client),
            GoogleDriveDeleteTool(context, client),
            GoogleDriveRenameTool(context, client),
            CalendarUpdateEventTool(context, client),
            CalendarDeleteEventTool(context, client),
            GmailReplyTool(context, client),
            GoogleTasksListTool(context, client),
            GoogleTasksCreateTool(context, client),
            YoutubeSearchTool(context, client),
            InstagramCommentsListTool(context, client),
            InstagramCommentAddTool(context, client),
            InstagramPostInsightsTool(context, client),
            InstagramSendDmTool(context, client),
            SpotifySearchTool(context, client),
            SpotifyPlayTool(context, client),
            SpotifyControlTool(context, client),
            SlackChannelsTool(context, client),
            TodoistTasksListTool(context, client),
            TodoistTaskCreateTool(context, client),
            TodoistTaskCompleteTool(context, client),
            TrelloBoardsListTool(context, client),
            TrelloCardsListTool(context, client),
            TrelloCardCreateTool(context, client),
            DropboxListTool(context, client),
            DropboxUploadTool(context, client),
            OneDriveListTool(context, client),
            OneDriveUploadTool(context, client),
            WhatsappSendMessageTool(context, client),
            SmartFilePickerTool(filesGateway),
            InspectImageTool(context, filesGateway),
            EditDeviceFileTool(context, filesGateway),
            EditDeviceImageTool(context, filesGateway),
            GetWeatherTool(client),
            GetCurrencyRateTool(client),
            TranslateTextTool(client),
            ReadDocumentTool(client),
            CustomConnectorCallTool(context, client),
            TelegramUpdatesTool(context, client),
            TelegramSendTool(context, client),
            ListDeviceFilesTool(filesGateway),
            ReadDeviceFileTool(context, filesGateway),
            OpenDeviceFileTool(context, filesGateway),
        )
    }
}

private class CalculateTool : AgentTool {
    override val name = "calculate"
    override val description = "Matematik ifodani aniq hisoblash (+, -, *, /, %, ^, sqrt, sin, cos, log, pi, e)"
    override val parametersHint = "{\"expression\": \"245 * 18 / 3\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val expr = args["expression"] ?: args.values.firstOrNull().orEmpty()
        return try {
            val value = MathEvaluator.evaluate(expr)
            val formatted = MathEvaluator.format(value)
            ToolResult(
                output = "$expr = $formatted",
                displayInput = expr,
                displayOutput = formatted,
            )
        } catch (e: Exception) {
            ToolResult(
                output = "Calculation error: ${e.message}",
                displayInput = expr,
                displayOutput = e.message.orEmpty(),
            )
        }
    }
}

private class FetchUrlTool(private val client: OkHttpClient) : AgentTool {
    override val name = "fetch_url"
    override val description = "Berilgan veb-sahifa (URL) matnini o'qib olish"
    override val parametersHint = "{\"url\": \"https://example.com\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val rawUrl = (args["url"] ?: args.values.firstOrNull().orEmpty()).trim()
        val url = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
        runCatching {
            val req = Request.Builder().url(url).header("User-Agent", "UzAssistent/1.0").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ToolResult("HTTP ${resp.code}", url, "HTTP ${resp.code}")
                }
                val html = resp.body?.string().orEmpty()
                val text = html
                    .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
                    .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
                    .replace(Regex("<[^>]+>"), " ")
                    .replace("&nbsp;", " ")
                    .replace("&amp;", "&")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(4000)
                ToolResult(
                    output = text.ifBlank { "Sahifada matn topilmadi." },
                    displayInput = url,
                    displayOutput = "${text.length} belgi o'qildi",
                )
            }
        }.getOrElse { e ->
            ToolResult("URL ochilmadi: ${e.message}", url, e.message.orEmpty())
        }
    }
}

private class RememberFactTool(private val memory: MemoryRepository) : AgentTool {
    override val name = "remember_fact"
    override val description = "Foydalanuvchi haqidagi muhim faktni doimiy xotiraga saqlash"
    override val parametersHint = "{\"fact\": \"Foydalanuvchi Android dasturchi\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val fact = (args["fact"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (fact.isBlank()) return ToolResult("Bo'sh fakt", "", "")
        memory.add(fact)
        return ToolResult(
            output = "Xotiraga saqlandi: $fact",
            displayInput = fact,
            displayOutput = "Saqlandi",
        )
    }
}

private class DeviceStatusTool(private val context: Context) : AgentTool {
    override val name = "device_status"
    override val description = "Joriy sana, soat, vaqt mintaqasi, qurilma modeli va batareya darajasini olish"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss (EEEE)", Locale.getDefault()).format(Date())
        val tz = TimeZone.getDefault().id
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val battery = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val model = "${Build.MANUFACTURER} ${Build.MODEL}"
        val summary = "Vaqt: $now | Zona: $tz | Qurilma: $model" + if (battery >= 0) " | Batareya: $battery%" else ""
        return ToolResult(
            output = summary,
            displayInput = "Device",
            displayOutput = if (battery >= 0) "$battery% • $now" else now,
        )
    }
}

private class GetTimeTool : AgentTool {
    override val name = "get_time"
    override val description = "Joriy soat, sana va hafta kunini olish"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val nowDate = Date()
        val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(nowDate)
        val fullText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss (EEEE)", Locale.getDefault()).format(nowDate)
        val tz = TimeZone.getDefault().id
        return ToolResult(
            output = "Hozirgi vaqt: $fullText | Vaqt mintaqasi: $tz",
            displayInput = "Soat",
            displayOutput = timeText,
        )
    }
}

private class SetAlarmTool : AgentTool {
    override val name = "set_alarm"
    override val description = "Telefonda budilnik o'rnatish"
    override val parametersHint = "{\"hour\": \"7\", \"minute\": \"30\", \"label\": \"Uyg'onish\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val hour = args["hour"]?.toIntOrNull()?.coerceIn(0, 23) ?: 7
        val minute = args["minute"]?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val label = args["label"].orEmpty().ifBlank { "UzAssistent" }
        val timeText = String.format(Locale.US, "%02d:%02d", hour, minute)
        return ToolResult(
            output = "Budilnik tayyorlandi: $timeText ($label)",
            displayInput = "$timeText • $label",
            displayOutput = timeText,
            actionType = "SET_ALARM",
            actionPayload = "$hour:$minute|$label",
        )
    }
}

private class SetTimerTool : AgentTool {
    override val name = "set_timer"
    override val description = "Telefonda taymer o'rnatish (soniyalarda)"
    override val parametersHint = "{\"seconds\": \"300\", \"label\": \"Choy\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val seconds = args["seconds"]?.toIntOrNull()?.coerceAtLeast(1)
            ?: ((args["minutes"]?.toIntOrNull() ?: 1) * 60)
        val label = args["label"].orEmpty().ifBlank { "UzAssistent" }
        return ToolResult(
            output = "Taymer tayyorlandi: $seconds soniya ($label)",
            displayInput = "${seconds}s • $label",
            displayOutput = "${seconds}s",
            actionType = "SET_TIMER",
            actionPayload = "$seconds|$label",
        )
    }
}

private class OpenUrlTool : AgentTool {
    override val name = "open_url"
    override val description = "Havolani brauzerda ochish"
    override val parametersHint = "{\"url\": \"https://example.com\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val raw = (args["url"] ?: args.values.firstOrNull().orEmpty()).trim()
        val url = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
        return ToolResult(
            output = "Havola ochiladi: $url",
            displayInput = url,
            displayOutput = url,
            actionType = "OPEN_URL",
            actionPayload = url,
        )
    }
}

private class ComposeEmailTool : AgentTool {
    override val name = "compose_email"
    override val description = "Elektron pochta xabarini tayyorlash"
    override val parametersHint = "{\"to\": \"mail@example.com\", \"subject\": \"Mavzu\", \"body\": \"Matn\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val to = args["to"].orEmpty()
        val subject = args["subject"].orEmpty()
        val body = args["body"].orEmpty()
        return ToolResult(
            output = "Email tayyorlandi: $to | $subject",
            displayInput = to.ifBlank { subject },
            displayOutput = subject.ifBlank { "Email" },
            actionType = "COMPOSE_EMAIL",
            actionPayload = listOf(to, subject, body).joinToString("|") { it.replace("|", " ") },
        )
    }
}

private class ConnectedAppsTool(
    private val phoneAppsGateway: PhoneAppsGateway,
) : AgentTool {
    override val name = "connected_apps"
    override val description = "Telefondagi o'rnatilgan va ulangan ilovalar ro'yxatini hamda har bir ilovada bajarish mumkin bo'lgan amallarni olish"
    override val parametersHint = "{\"filter\": \"connected | all\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val apps = phoneAppsGateway.listInstalledApps()
        val onlyConnected = args["filter"]?.trim()?.equals("connected", ignoreCase = true) == true
        val connected = apps.filter { it.isConnected }
        val shown = if (onlyConnected && connected.isNotEmpty()) connected else apps.take(25)
        val summary = if (shown.isEmpty()) {
            "Telefonda ilovalar ro'yxati topilmadi."
        } else {
            buildString {
                appendLine("Ulangan ilovalar (${connected.size} ta):")
                if (connected.isEmpty()) {
                    appendLine("- Hali ilova ulanmagan (Telefondagi ilovalar bo'limidan ulash mumkin).")
                } else {
                    connected.forEach { app ->
                        appendLine("- ${app.label} [${app.packageName}]: ${app.supportedActions.joinToString { it.wireName }}")
                    }
                }
                if (!onlyConnected) {
                    val others = shown.filterNot { it.isConnected }
                    if (others.isNotEmpty()) {
                        appendLine("O'rnatilgan boshqa ilovalar:")
                        others.forEach { app ->
                            appendLine("- ${app.label} [${app.packageName}]: ${app.supportedActions.joinToString { it.wireName }}")
                        }
                    }
                }
            }.trim()
        }
        return ToolResult(
            output = summary,
            displayInput = if (onlyConnected) "Ulanganlar" else "Telefon ilovalari",
            displayOutput = "${connected.size} ulangan / ${apps.size} jami",
        )
    }
}

private class RunAppActionTool(
    private val phoneAppsGateway: PhoneAppsGateway,
    private val screenAgent: ScreenAgentController,
) : AgentTool {
    override val name = "run_app_action"
    override val description = "Telefondagi ilova ichida amalni bajarish: ilovani ochish, Telegram/WhatsApp xabar yuborish, YouTube/brauzerda qidirish, Xaritada yo'nalish qurish, qo'ng'iroq terish, SMS/email yozish, taqvim tadbiri qo'shish, matn ulashish yoki sozlamani ochish"
    override val parametersHint = "{\"app\": \"Telegram\", \"action\": \"message|search|navigate|call|sms|email|calendar|share|settings|open\", \"target\": \"@username/+998.../manzil\", \"text\": \"matn yoki qidiruv\", \"title\": \"sarlavha\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val appQuery = (args["app"] ?: args["name"] ?: "").trim()
        val actionKind = PhoneAppActionKind.fromWire(args["action"] ?: "open")
        val target = (args["target"] ?: args["to"] ?: args["query"] ?: args["address"] ?: "").trim()
        val text = (args["text"] ?: args["message"] ?: args["body"] ?: args["query"] ?: "").trim()
        val title = (args["title"] ?: args["subject"] ?: "").trim()

        val resolved = if (appQuery.isNotBlank()) phoneAppsGateway.resolveApp(appQuery) else null
        val appLabel = resolved?.label ?: appQuery.ifBlank { actionKind.wireName.replaceFirstChar { it.uppercase() } }
        val payload = PhoneAppActionPayload(
            packageName = resolved?.packageName.orEmpty(),
            appLabel = appLabel,
            action = actionKind.wireName,
            target = target,
            text = text,
            title = title,
        )
        val encoded = Json.encodeToString(PhoneAppActionPayload.serializer(), payload)
        val detailParts = listOf(target, title, text).filter { it.isNotBlank() }.joinToString(" • ").take(70)
        val connectionNote = when {
            resolved == null && appQuery.isNotBlank() -> " (ilova topilmadi, tizim orqali bajariladi)"
            resolved?.isConnected == true -> " (ulangan ilova)"
            else -> ""
        }
        val screenHint = if (screenAgent.isEnabled()) {
            " | Ekran agenti faol: ilova ochilgach screen_read, screen_tap, screen_type bilan ichida yozish va bosish mumkin."
        } else {
            ""
        }
        return ToolResult(
            output = "Ilova amali ishga tushirildi$connectionNote: $appLabel -> ${actionKind.wireName}" +
                (if (detailParts.isNotBlank()) " ($detailParts)" else "") + screenHint,
            displayInput = "$appLabel • ${actionKind.wireName}",
            displayOutput = detailParts.ifBlank { appLabel },
            actionType = "APP_ACTION",
            actionPayload = encoded,
        )
    }
}

private class UserProfileTool(
    private val settingsRepository: SettingsRepository,
) : AgentTool {
    override val name = "user_profile"
    override val description = "Foydalanuvchi akkaunt profilini (ism, email, telefon, soha) ko'rish yoki yangilash"
    override val parametersHint = "{\"mode\": \"get|update\", \"name\": \"...\", \"email\": \"...\", \"phone\": \"...\", \"bio\": \"...\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val current = runCatching { settingsRepository.accountProfile.first() }.getOrDefault(UserAccountProfile())
        val mode = args["mode"]?.trim()?.lowercase().orEmpty()
        val hasUpdates = listOf("name", "email", "phone", "bio").any { !args[it].isNullOrBlank() }
        if (mode == "update" || hasUpdates) {
            val updated = current.copy(
                displayName = args["name"]?.trim()?.takeIf { it.isNotBlank() } ?: current.displayName,
                email = args["email"]?.trim()?.takeIf { it.isNotBlank() } ?: current.email,
                phone = args["phone"]?.trim()?.takeIf { it.isNotBlank() } ?: current.phone,
                roleOrBio = args["bio"]?.trim()?.takeIf { it.isNotBlank() } ?: current.roleOrBio,
            )
            settingsRepository.saveAccountProfile(updated)
            return ToolResult(
                output = "Akkaunt profili yangilandi: ${updated.toPromptSummary()}",
                displayInput = updated.displayName.ifBlank { "Profil" },
                displayOutput = "Saqlandi",
            )
        }
        val summary = current.toPromptSummary().ifBlank { "Profil ma'lumotlari hali kiritilmagan." }
        return ToolResult(
            output = summary,
            displayInput = "Akkaunt profili",
            displayOutput = current.displayName.ifBlank { "Bo'sh" },
        )
    }
}

private class ScreenReadTool(
    private val context: Context,
    private val screenAgent: ScreenAgentController,
) : AgentTool {
    override val name = "screen_read"
    override val description = "Hozir ekranda ochilgan ilovani ko'rish: barcha tugmalar, matnlar va yozish maydonlarini o'qish (Accessibility ruxsati kerak)"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        if (!screenAgent.isEnabled()) {
            return ToolResult(
                output = "Ekran agenti (Accessibility Service) yoqilmagan. Telefondagi ilovalar bo'limidan 'Ekran va ilova boshqaruvi' ruxsatini yoqing.",
                displayInput = "Ekranni ko'rish",
                displayOutput = "Ruxsat yoqilmagan",
            )
        }
        // Wait briefly if another app is transitioning into foreground
        var snap = screenAgent.readScreen()
        var attempts = 0
        while (attempts < 4 && (snap == null || snap.activePackage == context.packageName)) {
            delay(350)
            snap = screenAgent.readScreen()
            attempts++
        }
        val text = snap?.toPromptText() ?: "Ekranni o'qib bo'lmadi."
        return ToolResult(
            output = text,
            displayInput = snap?.activePackage?.substringAfterLast('.').orEmpty().ifBlank { "Ekran" },
            displayOutput = "${snap?.nodes?.size ?: 0} element ko'rindi",
        )
    }
}

private class ScreenTapTool(
    private val screenAgent: ScreenAgentController,
) : AgentTool {
    override val name = "screen_tap"
    override val description = "Ekrandagi tugma, chat, menyu yoki elementni matni/indeksi (#0, #1...) bo'yicha bosish"
    override val parametersHint = "{\"target\": \"Yuborish yoki #3\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        if (!screenAgent.isEnabled()) {
            return ToolResult("Ekran agenti ruxsati yoqilmagan.", "Bosish", "Ruxsat yo'q")
        }
        if (SkydiveRuntime.coordinator.takeoverGuard.takeoverActive.value) {
            return ToolResult(
                output = "Foydalanuvchi boshqaruvni qo'lga olgan. Davom etish uchun skydive_mode='resume' chaqiring.",
                displayInput = "Takeover",
                displayOutput = "To'xtatilgan",
            )
        }
        val query = (args["target"] ?: args["label"] ?: args["text"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (query.isBlank()) return ToolResult("Bosiladigan element nomi berilmadi.", "", "Xato")
        if (DangerousActionPolicy.isDangerousScreenTap(query)) {
            runCatching { screenAgent.highlightTarget(query, dangerous = true) }
            return ToolResult(
                output = "XAVFSIZLIK: '$query' tugmasini bosish xavfli amal. Foydalanuvchidan '${DangerousActionPolicy.CONFIRM_PROMPT_UZ}' deb so'ra va tasdiqsiz bosma.",
                displayInput = query,
                displayOutput = DangerousActionPolicy.CONFIRM_PROMPT_UZ,
            )
        }
        val highlighted = runCatching { screenAgent.highlightTarget(query, dangerous = false) }.getOrDefault(false)
        if (highlighted) {
            delay(uz.assistent.domain.tools.OverlayHighlightPolicy.PRE_TAP_DELAY_MS)
        }
        val ok = try {
            screenAgent.tap(query)
        } finally {
            runCatching { screenAgent.hideHighlight() }
        }
        return ToolResult(
            output = if (ok) "Ekranda '$query' bosildi." else "Ekranda '$query' elementi topilmadi yoki bosilmadi.",
            displayInput = query,
            displayOutput = if (ok) "Bosildi" else "Topilmadi",
        )
    }
}

private class ScreenTypeTool(
    private val screenAgent: ScreenAgentController,
) : AgentTool {
    override val name = "screen_type"
    override val description = "Ochilgan ilovadagi yozish maydoniga matn yozish (va xohlasa Yuborish tugmasini bosish)"
    override val parametersHint = "{\"text\": \"Salom!\", \"field\": \"Xabar yoki Qidirish\", \"submit\": \"true\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        if (!screenAgent.isEnabled()) {
            return ToolResult("Ekran agenti ruxsati yoqilmagan.", "Yozish", "Ruxsat yo'q")
        }
        val text = (args["text"] ?: args["message"] ?: args["query"] ?: "").trim()
        val field = (args["field"] ?: args["target"] ?: "").trim()
        val submit = args["submit"]?.equals("true", ignoreCase = true) == true
        if (text.isBlank()) return ToolResult("Yoziladigan matn bo'sh.", "", "Xato")
        val effectiveSubmit = submit && !DangerousActionPolicy.isDangerousScreenType(field, submit)
        delay(350)
        val ok = screenAgent.typeText(text, field, effectiveSubmit)
        val blockedNote = if (submit && !effectiveSubmit) {
            " Matn yozildi, lekin yuborish tasdiqsiz bajarilmadi — foydalanuvchidan '${DangerousActionPolicy.CONFIRM_PROMPT_UZ}' deb so'ra."
        } else {
            ""
        }
        return ToolResult(
            output = if (ok) {
                "Ilova ichidagi maydonga yozildi: \"$text\"" +
                    (if (effectiveSubmit) " va yuborish bosildi." else ".") +
                    blockedNote
            } else {
                "Ekranda yozish maydoni topilmadi."
            },
            displayInput = text.take(40),
            displayOutput = when {
                !ok -> "Maydon topilmadi"
                submit && !effectiveSubmit -> DangerousActionPolicy.CONFIRM_PROMPT_UZ
                else -> "Yozildi"
            },
        )
    }
}

private class ScreenScrollTool(
    private val screenAgent: ScreenAgentController,
) : AgentTool {
    override val name = "screen_scroll"
    override val description = "Ochilgan ilova ekranini pastga (down) yoki tepaga (up) aylantirish"
    override val parametersHint = "{\"direction\": \"down|up\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        if (!screenAgent.isEnabled()) {
            return ToolResult("Ekran agenti ruxsati yoqilmagan.", "Aylantirish", "Ruxsat yo'q")
        }
        val dir = (args["direction"] ?: "down").lowercase()
        val forward = !dir.contains("up") && !dir.contains("tep")
        val ok = screenAgent.scroll(forward)
        return ToolResult(
            output = if (ok) "Ekran ${if (forward) "pastga" else "tepaga"} aylantirildi." else "Aylantirib bo'lmadi.",
            displayInput = if (forward) "Pastga" else "Tepaga",
            displayOutput = if (ok) "Bajarildi" else "Xato",
        )
    }
}

private class ScreenNavigateTool(
    private val screenAgent: ScreenAgentController,
) : AgentTool {
    override val name = "screen_navigate"
    override val description = "Ilovadan orqaga qaytish (back) yoki bosh ekranga chiqish (home)"
    override val parametersHint = "{\"action\": \"back|home\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        if (!screenAgent.isEnabled()) {
            return ToolResult("Ekran agenti ruxsati yoqilmagan.", "Navigatsiya", "Ruxsat yo'q")
        }
        val act = (args["action"] ?: "back").lowercase()
        val ok = if (act.contains("home") || act.contains("bosh")) screenAgent.pressHome() else screenAgent.pressBack()
        return ToolResult(
            output = if (ok) "Navigatsiya bajarildi: $act" else "Bajarib bo'lmadi.",
            displayInput = act,
            displayOutput = if (ok) "Bajarildi" else "Xato",
        )
    }
}

private class ScreenAnnotateTool(
    private val screenAgent: ScreenAgentController,
) : AgentTool {
    override val name = "screen_annotate"
    override val description = "Ekranga tegmasdan tugma yoki elementga strelka, ramka, doira yoki qadam raqami chizib ko'rsatish (Skydive vizual yo'riqnoma)"
    override val parametersHint = "{\"target\": \"Wi-Fi\", \"label\": \"Shu yerni bosing\", \"style\": \"arrow|box|circle|step|danger\", \"step\": \"1\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        if (!screenAgent.isEnabled()) {
            return ToolResult("Ekran agenti ruxsati yoqilmagan.", "Belgilash", "Ruxsat yo'q")
        }
        val query = (args["target"] ?: args["query"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (query.isBlank()) return ToolResult("Belgilash uchun element nomi berilmadi.", "", "Xato")
        val snap = screenAgent.readScreen()
            ?: return ToolResult("Ekranni o'qib bo'lmadi.", query, "Xato")
        val grounded = UltronNodeGrounder.ground(snap, query)
            ?: return ToolResult("Ekranda '$query' elementi topilmadi.", query, "Topilmadi")
        val bounds = grounded.node.bounds?.takeIf { it.isValid }
            ?: return ToolResult("Element koordinatalari aniqlanmadi.", query, "Koordinata yo'q")

        val styleRaw = (args["style"] ?: "arrow").lowercase()
        val style = when {
            styleRaw.contains("box") -> AnnotationStyle.HIGHLIGHT_BOX
            styleRaw.contains("circle") || styleRaw.contains("doira") -> AnnotationStyle.CIRCLE_FOCUS
            styleRaw.contains("step") || styleRaw.contains("qadam") -> AnnotationStyle.STEP_BADGE
            styleRaw.contains("danger") || styleRaw.contains("xavf") -> AnnotationStyle.DANGER_WARNING
            styleRaw.contains("label") -> AnnotationStyle.CALLOUT_LABEL
            else -> AnnotationStyle.POINTER_ARROW
        }
        val tone = if (style == AnnotationStyle.DANGER_WARNING || DangerousActionPolicy.isDangerousScreenTap(query)) {
            HighlightTone.DANGEROUS
        } else {
            HighlightTone.NORMAL
        }
        val label = (args["label"] ?: grounded.node.label).trim()
        val step = args["step"]?.toIntOrNull()
        val shown = screenAgent.showAnnotation(
            SkydiveAnnotation(
                bounds = bounds,
                label = label,
                style = style,
                tone = tone,
                stepNumber = step,
            ),
        )
        return ToolResult(
            output = if (shown) "Ekranda '${grounded.node.label}' elementi vizual belgilandi." else "Overlay ruxsati yoki bloklangan ilova sababli belgilab bo'lmadi.",
            displayInput = grounded.node.label,
            displayOutput = if (shown) "Belgilandi" else "Bloklangan",
        )
    }
}

private class SkydiveModeTool : AgentTool {
    override val name = "skydive_mode"
    override val description = "Skydive ish rejimini boshqarish: observe (faqat kuzatish), guide (vizual yo'riqnoma), autopilot (bajarish), stop (to'xtatish), resume (davom ettirish)"
    override val parametersHint = "{\"mode\": \"observe|guide|autopilot|stop|resume\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val raw = (args["mode"] ?: args.values.firstOrNull().orEmpty()).trim().lowercase()
        val coordinator = SkydiveRuntime.coordinator
        return when {
            raw.contains("stop") || raw.contains("to'xta") || raw.contains("pause") -> {
                coordinator.takeoverGuard.triggerTakeover("tool_stop")
                ToolResult("Skydive to'xtatildi, boshqaruv foydalanuvchida.", "stop", "To'xtatildi")
            }
            raw.contains("resume") || raw.contains("davom") -> {
                coordinator.takeoverGuard.resumeControl()
                ToolResult("Skydive boshqaruvi qayta yoqildi (${coordinator.mode.value.name}).", "resume", "Faol")
            }
            raw.contains("guide") || raw.contains("annotate") || raw.contains("ko'rsat") -> {
                coordinator.setMode(SkydiveMode.ANNOTATE_GUIDE)
                ToolResult("Skydive Yo'l ko'rsatuvchi (ANNOTATE_GUIDE) rejimiga o'tdi.", "guide", "Yo'riqnoma")
            }
            raw.contains("auto") || raw.contains("pilot") -> {
                coordinator.setMode(SkydiveMode.AUTOPILOT)
                coordinator.takeoverGuard.resumeControl()
                ToolResult("Skydive Avtopilot (AUTOPILOT) rejimiga o'tdi.", "autopilot", "Avtopilot")
            }
            else -> {
                coordinator.setMode(SkydiveMode.OBSERVE_ONLY)
                ToolResult("Skydive Faqat kuzatish (OBSERVE_ONLY) rejimiga o'tdi.", "observe", "Kuzatish")
            }
        }
    }
}

private class SkydiveReflexTool(
    private val screenAgent: ScreenAgentController,
) : AgentTool {
    override val name = "skydive_reflex"
    override val description = "Tezkor mahalliy Skydive refleks buyrug'ini bajarish (to'xta, ortga, bosh sahifa, pastga, tepaga, '<element> qayerda?')"
    override val parametersHint = "{\"utterance\": \"Tungi rejim qayerda?\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val utterance = (args["utterance"] ?: args["command"] ?: args.values.firstOrNull().orEmpty()).trim()
        val snap = if (screenAgent.isEnabled()) screenAgent.readScreen() else null
        val match = SkydiveReflexEngine.evaluate(utterance, snap)
            ?: return ToolResult("Bu buyruq uchun tezkor refleks topilmadi.", utterance, "Refleks yo'q")

        val coordinator = SkydiveRuntime.coordinator
        val executed = when (match.action) {
            SkydiveActionKind.STOP_TAKEOVER -> {
                coordinator.takeoverGuard.triggerTakeover("reflex_stop")
                screenAgent.hideHighlight()
                true
            }
            SkydiveActionKind.BACK -> screenAgent.isEnabled() && screenAgent.pressBack()
            SkydiveActionKind.HOME -> screenAgent.isEnabled() && screenAgent.pressHome()
            SkydiveActionKind.SCROLL -> screenAgent.isEnabled() && screenAgent.scroll(match.scrollForward)
            SkydiveActionKind.SWITCH_MODE -> {
                match.newMode?.let { coordinator.setMode(it) }
                true
            }
            SkydiveActionKind.ANNOTATE -> {
                val ann = match.annotation
                ann != null && screenAgent.isEnabled() && screenAgent.showAnnotation(ann)
            }
            SkydiveActionKind.READ_SCREEN -> snap != null
            else -> false
        }
        return ToolResult(
            output = if (executed) match.replyUz else "${match.replyUz} (bajarish uchun ruxsat yoki element yetishmadi)",
            displayInput = utterance.take(40),
            displayOutput = match.action.name,
        )
    }
}

private class FreeBuffPlanTool : AgentTool {
    override val name = "freebuff_plan"
    override val description = "FreeBuff ko'p agentli dasturlash rejasini tuzish (file-picker -> planner -> editor -> reviewer -> commander)"
    override val parametersHint = "{\"task\": \"Vazifa tavsifi\", \"files\": \"app/Main.kt, domain/Auth.kt\"}"

    private val orchestrator = FreeBuffOrchestrator()

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val task = (args["task"] ?: args["goal"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (task.isBlank()) return ToolResult("Vazifa tavsifi berilmadi.", "", "Xato")
        val rawFiles = (args["files"] ?: "").split(',', '\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val candidates = rawFiles.map { FileCandidate(path = it) }
        val plan = orchestrator.createPlan(task = task, candidates = candidates)
        val out = buildString {
            appendLine("FreeBuff rejasi: ${plan.task}")
            if (plan.selectedFiles.isNotEmpty()) {
                appendLine("Tanlangan fayllar (${plan.selectedFiles.size}):")
                plan.selectedFiles.forEach { f ->
                    appendLine("- ${f.path} (ball=${f.score}, ~${f.estimatedTokens} token)")
                }
            }
            appendLine("Bosqichlar:")
            plan.steps.forEach { s ->
                appendLine("${s.order}. [${s.role.id}] ${s.titleUz} (${s.role.preferredTier.name}) — ${s.inputSummary}")
            }
        }.trim()
        return ToolResult(
            output = out,
            displayInput = task.take(40),
            displayOutput = "${plan.steps.size} bosqich",
        )
    }
}

private class FreeBuffPickFilesTool : AgentTool {
    override val name = "freebuff_pick_files"
    override val description = "Berilgan fayllar ro'yxatidan vazifaga eng moslarini token byudjeti bilan saralash (FreeBuff file-picker)"
    override val parametersHint = "{\"query\": \"screen agent\", \"files\": \"a.kt, b.kt, c.kt\", \"max_files\": \"6\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val query = (args["query"] ?: args["task"] ?: "").trim()
        val rawFiles = (args["files"] ?: "").split(',', '\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val maxFiles = args["max_files"]?.toIntOrNull()?.coerceIn(1, 20) ?: 8
        val budget = args["token_budget"]?.toIntOrNull()?.coerceIn(500, 64_000) ?: 12_000
        if (rawFiles.isEmpty()) return ToolResult("Fayllar ro'yxati bo'sh.", query, "Xato")
        val picked = FreeBuffFilePicker.pickFiles(
            query = query,
            candidates = rawFiles.map { FileCandidate(path = it) },
            maxFiles = maxFiles,
            tokenBudget = budget,
        )
        val out = if (picked.isEmpty()) {
            "Mos fayl topilmadi."
        } else {
            picked.joinToString("\n") { "- ${it.path} (ball=${it.score}, ~${it.estimatedTokens} token)" }
        }
        return ToolResult(
            output = out,
            displayInput = query.take(40),
            displayOutput = "${picked.size} fayl",
        )
    }
}

private class FreeBuffDiffTool : AgentTool {
    override val name = "freebuff_diff"
    override val description = "Eski va yangi kod o'rtasida unified diff yaratish va FreeBuff reviewer orqali xavfsizlik/qavs/secret tekshiruvini bajarish"
    override val parametersHint = "{\"path\": \"Demo.kt\", \"before\": \"...\", \"after\": \"...\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val path = (args["path"] ?: "file.kt").trim().ifBlank { "file.kt" }
        val before = args["before"] ?: ""
        val after = args["after"] ?: ""
        val diff = FreeBuffPatchEngine.createUnifiedDiff(path, before, after)
        val report = FreeBuffReviewer.reviewPatch(path, before, after, diff)
        val out = buildString {
            appendLine("Reviewer: ${report.summaryUz} (xavf: ${report.riskLevel.name})")
            if (report.issues.isNotEmpty()) {
                report.issues.forEach { issue ->
                    appendLine("! [${issue.code}] ${issue.messageUz}")
                }
            }
            if (diff.isNotBlank()) {
                appendLine()
                append(diff)
            } else {
                appendLine("O'zgarish yo'q.")
            }
        }.trim()
        return ToolResult(
            output = out,
            displayInput = path,
            displayOutput = if (report.approved) "Tasdiqlandi" else "Rad etildi",
        )
    }
}

private class FreeBuffPatchTool : AgentTool {
    override val name = "freebuff_patch"
    override val description = "Strict str_replace yoki SEARCH/REPLACE bloki orqali aniq tahrir qo'llash va unified diff + review natijasini qaytarish"
    override val parametersHint = "{\"path\": \"Demo.kt\", \"original\": \"...\", \"search\": \"...\", \"replace\": \"...\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val path = (args["path"] ?: "file.kt").trim().ifBlank { "file.kt" }
        val original = args["original"] ?: return ToolResult("original matn berilmadi.", path, "Xato")
        val rawBlocks = args["blocks"].orEmpty()
        val patch = if (rawBlocks.isNotBlank()) {
            val blocks = FreeBuffPatchEngine.parseSearchReplaceBlocks(rawBlocks)
            FreeBuffPatchEngine.applyBlocks(original, blocks, path)
        } else {
            val search = args["search"] ?: return ToolResult("search yoki blocks berilmadi.", path, "Xato")
            val replace = args["replace"] ?: ""
            FreeBuffPatchEngine.applyStrictReplace(original, search, replace, path)
        }
        if (patch.status != PatchStatus.APPLIED) {
            return ToolResult(
                output = "Patch qo'llanmadi (${patch.status.name}): ${patch.messageUz}",
                displayInput = path,
                displayOutput = patch.status.name,
            )
        }
        val review = FreeBuffReviewer.reviewPatch(path, original, patch.updatedContent, patch.unifiedDiff)
        val out = buildString {
            appendLine(patch.messageUz)
            appendLine("Reviewer: ${review.summaryUz}")
            if (patch.unifiedDiff.isNotBlank()) {
                appendLine()
                append(patch.unifiedDiff)
            }
        }.trim()
        return ToolResult(
            output = out,
            displayInput = path,
            displayOutput = if (review.approved) "+${patch.addedLines}/-${patch.removedLines}" else "Review rad etdi",
        )
    }
}

private class ScreenScreenshotTool(
    private val context: Context,
    private val screenAgent: ScreenAgentController,
) : AgentTool {
    override val name = "screen_look"
    override val description = "Hozirgi ekranning haqiqiy rasmini (screenshot) olish va foydalanuvchiga ko'rsatish. Ekranda nima ko'rinayotganini aniq ko'rish uchun ishlatiladi (Accessibility ruxsati va Android 11+ kerak)."
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        if (!screenAgent.isEnabled()) {
            return@withContext ToolResult(
                output = "Ekran agenti ruxsati yoqilmagan. Maxsus imkoniyatlar ruxsatini yoqing.",
                displayInput = "Ekran rasmi",
                displayOutput = "Ruxsat yo'q",
            )
        }
        val attachment = screenAgent.captureScreenshot()
            ?: return@withContext ToolResult(
                output = "Ekran rasmini olib bo'lmadi. Android 11+ va faol ekran kerak.",
                displayInput = "Ekran rasmi",
                displayOutput = "Olinmadi",
            )
        runCatching {
            val bytes = Base64.decode(attachment.base64Data, Base64.DEFAULT)
            val file = File(context.cacheDir, attachment.name.ifBlank { "screen_${System.currentTimeMillis()}.jpg" })
            file.outputStream().use { it.write(bytes) }
            val kb = (bytes.size / 1024).coerceAtLeast(1)
            ToolResult(
                output = "Ekran rasmi olindi: ${file.name} ($kb KB). Foydalanuvchi chatda rasmni ko'rib, galereyaga saqlashi mumkin.",
                displayInput = "Ekran rasmi",
                displayOutput = "$kb KB",
                actionType = "GENERATED_IMAGE",
                actionPayload = "${file.absolutePath}|Ekran rasmi",
            )
        }.getOrElse { err ->
            ToolResult("Ekran rasmini saqlashda xato: ${err.message}", "Ekran rasmi", "Xato")
        }
    }
}

private class ScheduleRoutineTool(private val context: Context) : AgentTool {
    override val name = "schedule_routine"
    override val description = "Doimiy fon agentiga rejali vazifa qo'shish. Agent belgilangan vaqtda o'zi AI orqali bajaradi va natijani bildirishnoma qiladi. Masalan: har kuni 8:00 da ob-havoni aytish. Vaqt: 'time' (HH:mm), 'delay_minutes' yoki 'hour'+'minute'; takrorlanish: 'interval_minutes' (0 yoki berilmasa bir martalik)."
    override val parametersHint = "{\"prompt\": \"Bugungi ob-havoni qisqa aytib ber\", \"title\": \"Ob-havo\", \"time\": \"08:00\", \"interval_minutes\": \"1440\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val prompt = (args["prompt"] ?: args["task"] ?: args["text"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (prompt.isBlank()) return ToolResult("Rejali vazifa matni bo'sh.", "Fon vazifasi", "Xato")
        val title = args["title"]?.trim()?.takeIf { it.isNotBlank() } ?: prompt.take(40)
        val now = System.currentTimeMillis()
        val lower = prompt.lowercase()
        val inferredInterval = when {
            lower.contains("har kuni") || lower.contains("daily") || lower.contains("every day") || lower.contains("каждый день") -> 1440
            lower.contains("har soat") || lower.contains("hourly") || lower.contains("every hour") || lower.contains("каждый час") -> 60
            lower.contains("har hafta") || lower.contains("weekly") || lower.contains("every week") || lower.contains("каждую неделю") -> 10080
            else -> 0
        }
        val explicitInterval = args["interval_minutes"]?.toIntOrNull()?.takeIf { it > 0 }
        val interval = explicitInterval ?: inferredInterval
        val delayMin = (args["delay_minutes"] ?: args["minutes"])?.toLongOrNull()?.coerceAtLeast(1L)
        val timeRaw = args["time"]?.trim().orEmpty()
        val hourArg = args["hour"]?.toIntOrNull()
        val minuteArg = (args["minute"]?.toIntOrNull() ?: 0).coerceIn(0, 59)
        val triggerAt = when {
            delayMin != null -> now + delayMin * 60_000L
            timeRaw.contains(":") -> {
                val parts = timeRaw.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
                val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                nextOccurrenceMillis(h, m, now)
            }
            hourArg != null -> nextOccurrenceMillis(hourArg.coerceIn(0, 23), minuteArg, now)
            else -> now + 10 * 60_000L
        }
        val routine = AgentRoutine(
            id = java.util.UUID.randomUUID().toString(),
            title = title,
            prompt = prompt,
            intervalMinutes = interval,
            nextRunAt = triggerAt,
        )
        val store = RoutineStore(context)
        store.save(routine)
        RoutineStore.scheduleAlarm(context, routine)
        val fmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(triggerAt))
        val repeatText = when {
            interval <= 0 -> "bir martalik"
            interval == 1440 -> "har kuni"
            interval == 60 -> "har soat"
            interval == 10080 -> "har hafta"
            else -> "har $interval daqiqada"
        }
        return ToolResult(
            output = "Fon vazifasi qo'shildi: \"$title\" — $fmt ($repeatText). Agent javobni bildirishnoma qilib yuboradi. Eslatma: aniq ishlashi uchun batareya optimizatsiyasidan chetlashtirish va bildirishnoma ruxsati kerak.",
            displayInput = "$title • $fmt",
            displayOutput = fmt,
        )
    }

    private fun nextOccurrenceMillis(hour: Int, minute: Int, now: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}

private class ListRoutinesTool(private val context: Context) : AgentTool {
    override val name = "list_routines"
    override val description = "Doimiy fon agentidagi rejali vazifalar ro'yxatini ko'rish"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val routines = RoutineStore(context).all()
        if (routines.isEmpty()) {
            return ToolResult("Hali rejali vazifalar yo'q. Masalan: 'har kuni 8:00 da ob-havoni aytib ber'.", "Fon vazifalari", "Bo'sh")
        }
        val fmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
        val summary = routines.joinToString("\n") { r ->
            val next = fmt.format(Date(r.nextRunAt))
            val period = if (r.intervalMinutes > 0) "har ${r.intervalMinutes} daq" else "bir martalik"
            buildString {
                append("- ${r.title} [id=${r.id.take(8)}]: $next ($period)")
                if (r.lastResult.isNotBlank()) append(" | oxirgi: ${r.lastResult.take(60)}")
            }
        }
        return ToolResult(
            output = "Fon vazifalari (${routines.size} ta):\n$summary",
            displayInput = "Fon vazifalari",
            displayOutput = "${routines.size} ta",
        )
    }
}

private class CancelRoutineTool(private val context: Context) : AgentTool {
    override val name = "cancel_routine"
    override val description = "Rejali fon vazifasini bekor qilish (sarlavha, matn yoki id bo'yicha; 'all' bilan hammasini)"
    override val parametersHint = "{\"query\": \"ob-havo\", \"all\": \"false\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val store = RoutineStore(context)
        val all = args["all"]?.equals("true", ignoreCase = true) == true
        if (all) {
            val routines = store.all()
            routines.forEach { RoutineStore.cancelAlarm(context, it.id) }
            store.deleteAll()
            return ToolResult("Barcha fon vazifalari bekor qilindi (${routines.size} ta).", "Fon vazifalari", "Bekor qilindi")
        }
        val query = (args["query"] ?: args["title"] ?: args["id"] ?: args["prompt"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (query.isBlank()) return ToolResult("Bekor qilish uchun vazifa nomi yoki id kerak.", "Fon vazifasi", "Xato")
        val routines = store.all()
        val target = routines.firstOrNull { it.id.equals(query, true) || it.id.startsWith(query, true) } ?: routines.firstOrNull {
            it.title.lowercase().contains(query.lowercase()) || it.prompt.lowercase().contains(query.lowercase())
        }
        if (target == null) {
            return ToolResult("'$query' bo'yicha fon vazifasi topilmadi.", query, "Topilmadi")
        }
        store.delete(target.id)
        RoutineStore.cancelAlarm(context, target.id)
        return ToolResult("Fon vazifasi bekor qilindi: ${target.title}", target.title, "Bekor qilindi")
    }
}

private class CloudComputerTool(
    private val client: OkHttpClient,
    private val config: ConfigRepository,
) : AgentTool {
    override val name = "cloud_computer"
    override val description = "Bulutli alohida kompyuterni (GitHub Codespaces) boshqarish: ro'yxat (list), yaratish (create), ishga tushirish (start), to'xtatish (stop), brauzerda ochish (open). Bulutda alohida Linux kompyuter (terminal, VS Code, brauzer) bo'ladi va telefondan boshqariladi."
    override val parametersHint = "{\"action\": \"list|create|start|stop|open\", \"repo\": \"owner/repo\", \"name\": \"codespace_nomi\", \"ref\": \"main\"}"
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = config.github.value.token.trim()
        if (token.isBlank()) {
            return@withContext ToolResult(
                output = "Bulut kompyuter uchun GitHub token kerak. Sozlamalar -> GitHub bo'limida 'codespace' huquqiga ega token kiriting.",
                displayInput = "Bulut kompyuter",
                displayOutput = "Token yo'q",
            )
        }
        val action = (args["action"] ?: args["mode"] ?: "list").trim().lowercase()
        val name = (args["name"] ?: args["codespace"] ?: "").trim()

        when (action) {
            "list", "royxat", "ro'yxat" -> {
                val req = Request.Builder()
                    .url("https://api.github.com/user/codespaces?per_page=20")
                    .header("Accept", "application/vnd.github+json")
                    .header("Authorization", "Bearer $token")
                    .header("User-Agent", "UzAssistent")
                    .build()
                return@withContext runCatching {
                    client.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) return@withContext ToolResult(githubError(resp.code, body), "Bulut kompyuter", "HTTP ${resp.code}")
                        val arr = json.parseToJsonElement(body).jsonObject["codespaces"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: emptyList()
                        if (arr.isEmpty()) {
                            return@withContext ToolResult(
                                "Bulut kompyuter yo'q. 'create' amali bilan repo nomini bering (masalan owner/repo) — yangi bulut kompyuter yaratiladi.",
                                "Bulut kompyuter",
                                "0 ta",
                            )
                        }
                        val lines = arr.take(20).joinToString("\n") { el ->
                            val o = el.jsonObject
                            val repo = o["repository"]?.let { r -> runCatching { r.jsonObject["full_name"]?.jsonPrimitive?.contentOrNull }.getOrNull() }.orEmpty()
                            "- ${o["name"]?.jsonPrimitive?.contentOrNull.orEmpty()} ($repo) [${o["state"]?.jsonPrimitive?.contentOrNull.orEmpty()}]"
                        }
                        ToolResult("Bulut kompyuterlar (${arr.size} ta):\n$lines", "Bulut kompyuter", "${arr.size} ta")
                    }
                }.getOrElse { e -> ToolResult("Bulut kompyuter xatosi: ${e.message}", "Bulut kompyuter", "Xato") }
            }
            "create", "yaratish", "yangi" -> {
                val repo = (args["repo"] ?: args["repository"] ?: "").trim()
                if (repo.isBlank()) {
                    return@withContext ToolResult("Yaratish uchun 'repo' kerak, masalan owner/repo.", "Bulut kompyuter", "Repo yo'q")
                }
                val repoReq = Request.Builder()
                    .url("https://api.github.com/repos/$repo")
                    .header("Accept", "application/vnd.github+json")
                    .header("Authorization", "Bearer $token")
                    .header("User-Agent", "UzAssistent")
                    .build()
                val repoBody = runCatching {
                    client.newCall(repoReq).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) return@withContext ToolResult(githubError(resp.code, body), repo, "HTTP ${resp.code}")
                        body
                    }
                }.getOrElse { e -> return@withContext ToolResult("Repo tekshirish xatosi: ${e.message}", repo, "Xato") }
                val repoId = runCatching {
                    json.parseToJsonElement(repoBody).jsonObject["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                }.getOrNull() ?: return@withContext ToolResult("Repo id aniqlanmadi: $repo", repo, "Xato")
                val payload = buildJsonObject {
                    put("repository_id", repoId)
                    args["ref"]?.takeIf { it.isNotBlank() }?.let { put("ref", it.trim()) }
                    args["machine"]?.takeIf { it.isNotBlank() }?.let { put("machine", it.trim()) }
                    args["location"]?.takeIf { it.isNotBlank() }?.let { put("location", it.trim()) }
                    args["devcontainer_path"]?.takeIf { it.isNotBlank() }?.let { put("devcontainer_path", it.trim()) }
                }.toString()
                val req = Request.Builder()
                    .url("https://api.github.com/user/codespaces")
                    .header("Accept", "application/vnd.github+json")
                    .header("Authorization", "Bearer $token")
                    .header("User-Agent", "UzAssistent")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                return@withContext runCatching {
                    client.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) return@withContext ToolResult(githubError(resp.code, body), repo, "HTTP ${resp.code}")
                        val o = json.parseToJsonElement(body).jsonObject
                        val csName = o["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val state = o["state"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val url = o["web_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        ToolResult(
                            output = "Bulut kompyuter yaratildi: $csName [$state]. Ochish uchun 'open' amalini yoki havolani ishlating: $url",
                            displayInput = repo,
                            displayOutput = csName.ifBlank { state },
                            actionType = if (url.isNotBlank()) "OPEN_URL" else "",
                            actionPayload = url,
                        )
                    }
                }.getOrElse { e -> ToolResult("Yaratish xatosi: ${e.message}", repo, "Xato") }
            }
            "start", "ishga", "yondirish", "stop", "toxtatish", "to'xtatish", "open", "ochish" -> {
                if (name.isBlank()) {
                    return@withContext ToolResult("Codespace nomi kerak ('name'). Avval 'list' amalini ishlating.", "Bulut kompyuter", "Nom yo'q")
                }
                val isStop = action == "stop" || action == "toxtatish" || action == "to'xtatish"
                val isOpen = action == "open" || action == "ochish"
                val path = when {
                    isOpen -> "https://api.github.com/user/codespaces/$name"
                    isStop -> "https://api.github.com/user/codespaces/$name/stop"
                    else -> "https://api.github.com/user/codespaces/$name/start"
                }
                val builder = Request.Builder()
                    .url(path)
                    .header("Accept", "application/vnd.github+json")
                    .header("Authorization", "Bearer $token")
                    .header("User-Agent", "UzAssistent")
                if (!isOpen) builder.post("{}".toRequestBody("application/json".toMediaType()))
                return@withContext runCatching {
                    client.newCall(builder.build()).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) return@withContext ToolResult(githubError(resp.code, body), name, "HTTP ${resp.code}")
                        val o = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                        val state = o?.get("state")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val url = o?.get("web_url")?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (isOpen) {
                            if (url.isBlank()) {
                                ToolResult("Codespace topilmadi yoki havola yo'q: $name", name, "Xato")
                            } else {
                                ToolResult(
                                    output = "Bulut kompyuter brauzerda ochilmoqda: $url",
                                    displayInput = name,
                                    displayOutput = url,
                                    actionType = "OPEN_URL",
                                    actionPayload = url,
                                )
                            }
                        } else {
                            val verb = if (isStop) "to'xtatildi" else "ishga tushirildi"
                            ToolResult(
                                output = "Bulut kompyuter $name $verb" + if (state.isNotBlank()) " [$state]" else "" + ". Holatni 'list' bilan tekshiring.",
                                displayInput = name,
                                displayOutput = state.ifBlank { verb },
                            )
                        }
                    }
                }.getOrElse { e -> ToolResult("Bulut kompyuter xatosi: ${e.message}", name, "Xato") }
            }
            else -> return@withContext ToolResult("Noma'lum amal: $action. list, create, start, stop yoki open ishlatilsin.", action, "Xato")
        }
    }

    private fun githubError(code: Int, body: String): String = when (code) {
        401, 403 -> "GitHub ruxsati yo'q yoki token 'codespace' huquqiga ega emas (HTTP $code). ${body.take(160)}"
        404 -> "Bulut kompyuter yoki repo topilmadi (HTTP 404). ${body.take(160)}"
        422 -> "So'rov noto'g'ri yoki Codespaces akkauntda yoqilmagan (HTTP 422). ${body.take(200)}"
        else -> "GitHub HTTP $code: ${body.take(200)}"
    }
}

private class OpenAppTool(
    private val context: Context,
    private val phoneAppsGateway: PhoneAppsGateway,
) : AgentTool {
    override val name = "open_app"
    override val description = "Telefondagi ilovalarni (Instagram, Telegram, WhatsApp, YouTube, Gmail, Maps, Chrome, Settings) ochish"
    override val parametersHint = "{\"app\": \"Telegram\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val raw = (args["app"] ?: args.values.firstOrNull().orEmpty()).trim()
        val query = raw.lowercase()
        val resolved = phoneAppsGateway.resolveApp(raw)
        if (resolved != null) {
            return ToolResult(
                output = "Ilova topildi: ${resolved.label} (${resolved.packageName})",
                displayInput = resolved.label,
                displayOutput = resolved.packageName,
                actionType = "OPEN_APP",
                actionPayload = resolved.packageName,
            )
        }
        val pm = context.packageManager
        val installedApps = runCatching { phoneAppsGateway.listInstalledApps() }.getOrDefault(emptyList())
        val matchedApp = installedApps.firstOrNull {
            it.label.lowercase().contains(query) || it.packageName.lowercase().contains(query)
        }
        val pkgName = matchedApp?.packageName ?: when {
            query.contains("instagram") -> "com.instagram.android"
            query.contains("telegram") -> "org.telegram.messenger"
            query.contains("whatsapp") -> "com.whatsapp"
            query.contains("youtube") -> "com.google.android.youtube"
            query.contains("gmail") -> "com.google.android.gm"
            query.contains("maps") -> "com.google.android.apps.maps"
            query.contains("settings") -> "com.android.settings"
            else -> ""
        }
        if (pkgName.isNotBlank()) {
            return ToolResult(
                output = "Ilova ochilmoqda: ${matchedApp?.label ?: raw} ($pkgName)",
                displayInput = raw,
                displayOutput = pkgName,
                actionType = "OPEN_APP",
                actionPayload = pkgName,
            )
        }
        val fallbackUrl = when {
            query.contains("instagram") -> "https://instagram.com"
            query.contains("telegram") -> "https://t.me"
            query.contains("whatsapp") -> "https://wa.me"
            query.contains("youtube") -> "https://youtube.com"
            else -> ""
        }
        return if (fallbackUrl.isNotEmpty()) {
            ToolResult(
                output = "Ilova topilmadi, veb-versiya ochiladi: $fallbackUrl",
                displayInput = raw,
                displayOutput = fallbackUrl,
                actionType = "OPEN_URL",
                actionPayload = fallbackUrl,
            )
        } else {
            ToolResult("Ilova topilmadi: $raw", raw, "Topilmadi")
        }
    }
}


private class ShareToAppTool : AgentTool {
    override val name = "share_to_app"
    override val description = "Matn, post yoki xabarni Instagram, Telegram yoki boshqa ilovalarga ulashish"
    override val parametersHint = "{\"text\": \"Post matni\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val text = (args["text"] ?: args.values.firstOrNull().orEmpty()).trim()
        return ToolResult(
            output = "Ulashish oynasi tayyorlandi",
            displayInput = text.take(40),
            displayOutput = "Ulashish",
            actionType = "SHARE_TEXT",
            actionPayload = text,
        )
    }
}

private class GitHubReposTool(
    private val client: OkHttpClient,
    private val config: ConfigRepository,
) : AgentTool {
    override val name = "github_repos"
    override val description = "GitHub akkauntidagi repozitoriyalar ro'yxatini olish"
    override val parametersHint = "{\"username\": \"ixtiyoriy\"}"
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val gh = config.github.value
        val user = (args["username"]?.takeIf { it.isNotBlank() } ?: gh.defaultUsername).trim()
        val url = when {
            gh.token.isNotBlank() && user.isBlank() -> "https://api.github.com/user/repos?sort=updated&per_page=10"
            user.isNotBlank() -> "https://api.github.com/users/$user/repos?sort=updated&per_page=10"
            else -> return@withContext ToolResult("GitHub token yoki username Sozlamalarda kiritilmagan.", "", "Sozlanmagan")
        }
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "UzAssistent")
                .apply { if (gh.token.isNotBlank()) header("Authorization", "Bearer ${gh.token}") }
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext ToolResult("GitHub HTTP ${resp.code}: ${body.take(200)}", user, "HTTP ${resp.code}")
                val arr = json.parseToJsonElement(body).jsonArray
                val list = arr.take(10).joinToString("\n") { el ->
                    val o = el.jsonObject
                    val full = o["full_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val desc = o["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val lang = o["language"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    "- $full ($lang): $desc"
                }
                ToolResult(
                    output = list.ifBlank { "Repozitoriy topilmadi." },
                    displayInput = user.ifBlank { "My repos" },
                    displayOutput = "${arr.size} ta repo",
                )
            }
        }.getOrElse { e -> ToolResult("GitHub xatosi: ${e.message}", user, "Xato") }
    }
}

private class GitHubReadFileTool(
    private val client: OkHttpClient,
    private val config: ConfigRepository,
) : AgentTool {
    override val name = "github_read_file"
    override val description = "GitHub repozitoriysidan fayl (README, kod) matnini o'qish"
    override val parametersHint = "{\"repo\": \"owner/repo\", \"path\": \"README.md\"}"
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val repo = args["repo"].orEmpty().trim()
        val path = args["path"].orEmpty().trim().trimStart('/')
        if (repo.isBlank() || path.isBlank()) return@withContext ToolResult("repo va path kerak", "", "Xato")
        val gh = config.github.value
        runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$repo/contents/$path")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "UzAssistent")
                .apply { if (gh.token.isNotBlank()) header("Authorization", "Bearer ${gh.token}") }
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext ToolResult("GitHub HTTP ${resp.code}", "$repo/$path", "HTTP ${resp.code}")
                val obj = json.parseToJsonElement(body).jsonObject
                val contentB64 = obj["content"]?.jsonPrimitive?.contentOrNull?.replace("\n", "").orEmpty()
                val decoded = if (contentB64.isNotEmpty()) {
                    Base64.decode(contentB64, Base64.DEFAULT).toString(Charsets.UTF_8).take(4500)
                } else {
                    body.take(2000)
                }
                ToolResult(
                    output = decoded,
                    displayInput = "$repo/$path",
                    displayOutput = "${decoded.length} belgi",
                )
            }
        }.getOrElse { e -> ToolResult("Xato: ${e.message}", "$repo/$path", "Xato") }
    }
}

private class GitHubCreateIssueTool(
    private val client: OkHttpClient,
    private val config: ConfigRepository,
) : AgentTool {
    override val name = "github_create_issue"
    override val description = "GitHub repozitoriysida yangi Issue (vazifa/xabar) ochish"
    override val parametersHint = "{\"repo\": \"owner/repo\", \"title\": \"Sarlavha\", \"body\": \"Tavsif\"}"
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val gh = config.github.value
        if (gh.token.isBlank()) return@withContext ToolResult("Issue ochish uchun Sozlamalarda GitHub Token kiriting.", "", "Token yo'q")
        val repo = args["repo"].orEmpty().trim()
        val title = args["title"].orEmpty().trim()
        val issueBody = args["body"].orEmpty().trim()
        if (repo.isBlank() || title.isBlank()) return@withContext ToolResult("repo va title kerak", "", "Xato")

        val payload = buildJsonObject {
            put("title", title)
            if (issueBody.isNotEmpty()) put("body", issueBody)
        }.toString()

        runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$repo/issues")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "UzAssistent")
                .header("Authorization", "Bearer ${gh.token}")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext ToolResult("GitHub HTTP ${resp.code}: ${raw.take(200)}", repo, "HTTP ${resp.code}")
                val htmlUrl = json.parseToJsonElement(raw).jsonObject["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                ToolResult(
                    output = "Issue yaratildi: $htmlUrl",
                    displayInput = "$repo: $title",
                    displayOutput = "Yaratildi",
                    actionType = if (htmlUrl.isNotEmpty()) "OPEN_URL" else "",
                    actionPayload = htmlUrl,
                )
            }
        }.getOrElse { e -> ToolResult("Xato: ${e.message}", repo, "Xato") }
    }
}

private class GenerateImageTool(
    context: Context,
    client: OkHttpClient,
    config: ConfigRepository,
    inspector: ProviderInspector,
) : AgentTool {
    override val name = "generate_image"
    override val description = "Matn tavsifi asosida yangi rasm chizish/yaratish (AI Image Generation)"
    override val parametersHint = "{\"prompt\": \"Detailed English prompt\", \"size\": \"1024x1024\"}"
    private val generator = ImageGenerator(context, client, config, inspector)

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val prompt = (args["prompt"] ?: args.values.firstOrNull().orEmpty()).trim()
        val size = args["size"].orEmpty()
        generator.generate(prompt, size).fold(
            onSuccess = { file ->
                ToolResult(
                    output = "Rasm muvaffaqiyatli yaratildi: ${file.name} (${file.length() / 1024} KB). Foydalanuvchi chatda rasmni ko'rib galereyaga saqlashi mumkin.",
                    displayInput = prompt.take(60),
                    displayOutput = "${file.name} (${(file.length() / 1024).coerceAtLeast(1)} KB)",
                    actionType = "GENERATED_IMAGE",
                    actionPayload = "${file.absolutePath}|$prompt",
                )
            },
            onFailure = { err ->
                ToolResult(
                    output = "Rasm yaratilmadi: ${err.message}",
                    displayInput = prompt.take(60),
                    displayOutput = err.message.orEmpty().take(80),
                )
            },
        )
    }
}

private class CreateFileTool(private val context: Context) : AgentTool {
    override val name = "create_file"
    override val description = "Yuklab olish mumkin bo'lgan haqiqiy fayl yaratish: .pdf, .csv (Excel), .doc/.rtf (Word), .html, .md, .txt, .json yoki kod (.py, .kt, .js, .sql)"
    override val parametersHint = "{\"filename\": \"hisobot.pdf\", \"title\": \"Sarlavha\", \"content\": \"Fayl matni\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val filename = (args["filename"] ?: args["name"] ?: "hujjat.txt").trim()
        val title = args["title"].orEmpty().trim()
        val content = (args["content"] ?: args["body"] ?: args["text"] ?: "").trim()
        if (content.isEmpty()) {
            return@withContext ToolResult("Fayl matni bo'sh", filename, "Xato")
        }
        runCatching {
            val created = FileCreator.create(context, filename, content, title)
            val kb = (created.file.length() / 1024).coerceAtLeast(1)
            ToolResult(
                output = "Fayl yaratildi: ${created.file.name} ($kb KB, ${created.mimeType}). Foydalanuvchi chatdan ochishi, yuklab olishi yoki ulashishi mumkin.",
                displayInput = created.file.name,
                displayOutput = "$kb KB • ${created.file.extension.uppercase()}",
                actionType = "OPEN_FILE",
                actionPayload = "${created.file.absolutePath}|${created.mimeType}",
            )
        }.getOrElse { err ->
            ToolResult("Fayl yaratishda xato: ${err.message}", filename, "Xato")
        }
    }
}

private class ScheduleReminderTool(private val context: Context) : AgentTool {
    override val name = "schedule_reminder"
    override val description = "Belgilangan daqiqa yoki soatda aqlli bildirishnoma eslatmasi (reminder) o'rnatish"
    override val parametersHint = "{\"title\": \"Suv ichish\", \"message\": \"Tanaffus vaqti\", \"delay_minutes\": \"15\", \"time\": \"18:30\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val title = (args["title"] ?: "UzAssistent Eslatma").trim().ifBlank { "UzAssistent Eslatma" }
        val message = (args["message"] ?: args["text"] ?: title).trim()
        val delayMin = (args["delay_minutes"] ?: args["minutes"])?.toLongOrNull()?.coerceAtLeast(1L)
        val timeRaw = args["time"].orEmpty().trim()
        val hourArg = args["hour"]?.toIntOrNull()
        val minArg = args["minute"]?.toIntOrNull()

        val now = System.currentTimeMillis()
        val triggerAt = when {
            delayMin != null -> now + delayMin * 60_000L
            timeRaw.contains(":") -> {
                val parts = timeRaw.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 9
                val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                nextOccurrenceMillis(h, m, now)
            }
            hourArg != null -> nextOccurrenceMillis(hourArg.coerceIn(0, 23), (minArg ?: 0).coerceIn(0, 59), now)
            else -> now + 10 * 60_000L
        }

        val id = ((triggerAt / 1000L) xor title.hashCode().toLong()).toInt()
        runCatching {
            val intent = Intent("uz.assistent.app.ACTION_SHOW_REMINDER").apply {
                setPackage(context.packageName)
                putExtra("reminder_title", title)
                putExtra("reminder_message", message)
                putExtra("reminder_id", id)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            am?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            uz.assistent.core.ui.ReminderStore.save(
                context,
                uz.assistent.core.ui.SavedReminder(id, title, message, triggerAt),
            )
        }

        val formattedTime = SimpleDateFormat("HH:mm (dd.MM)", Locale.getDefault()).format(Date(triggerAt))
        return ToolResult(
            output = "Aqlli eslatma tayyorlandi: \"$title\" — $formattedTime. Agar bildirishnoma ruxsati berilmagan bo'lsa, chatdagi kartadan yoqish mumkin.",
            displayInput = "$title • $formattedTime",
            displayOutput = formattedTime,
            actionType = "SET_REMINDER",
            actionPayload = "$triggerAt|$title|$message",
        )
    }

    private fun nextOccurrenceMillis(hour: Int, minute: Int, now: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}

private class FlashlightTool(
    private val gateway: DeviceControlGateway,
) : AgentTool {
    override val name = "flashlight"
    override val description = "Telefon fonarigini (flashlight/torch) yoqish yoki o'chirish"
    override val parametersHint = "{\"state\": \"on|off|toggle\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val raw = (args["state"] ?: args["mode"] ?: args.values.firstOrNull().orEmpty()).trim().lowercase()
        val on = when {
            raw.contains("off") || raw.contains("o'ch") || raw.contains("ochir") || raw.contains("выкл") -> false
            raw.contains("on") || raw.contains("yoq") || raw.contains("вкл") -> true
            else -> null
        }
        return when (val r = gateway.toggleFlashlight(on)) {
            is DeviceControlResult.Success -> ToolResult(output = r.message, displayInput = "Fonarik", displayOutput = r.message)
            is DeviceControlResult.PermissionRequired -> ToolResult(output = r.message, displayInput = "Fonarik", displayOutput = "Ruxsat kerak")
            is DeviceControlResult.Error -> ToolResult(output = r.message, displayInput = "Fonarik", displayOutput = "Xato")
        }
    }
}

private class AirplaneModeTool(
    private val gateway: DeviceControlGateway,
) : AgentTool {
    override val name = "airplane_mode"
    override val description = "Havo rejimi (airplane mode) sozlamalarini ochish (Android cheklovi sababli foydalanuvchi o'zi yoqadi/o'chiradi)"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        return when (val r = gateway.openAirplaneModeSettings()) {
            is DeviceControlResult.Success -> ToolResult(output = r.message, displayInput = "Havo rejimi", displayOutput = "Sozlamalar ochildi")
            is DeviceControlResult.PermissionRequired -> ToolResult(output = r.message, displayInput = "Havo rejimi", displayOutput = "Ruxsat kerak")
            is DeviceControlResult.Error -> ToolResult(output = r.message, displayInput = "Havo rejimi", displayOutput = "Xato")
        }
    }
}

private class HotspotTool(
    private val gateway: DeviceControlGateway,
) : AgentTool {
    override val name = "hotspot"
    override val description = "Hotspot (Internet ulashish) sozlamalarini ochish"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        return when (val r = gateway.openHotspotSettings()) {
            is DeviceControlResult.Success -> ToolResult(output = r.message, displayInput = "Hotspot", displayOutput = "Sozlamalar ochildi")
            is DeviceControlResult.PermissionRequired -> ToolResult(output = r.message, displayInput = "Hotspot", displayOutput = "Ruxsat kerak")
            is             DeviceControlResult.Error -> ToolResult(output = r.message, displayInput = "Hotspot", displayOutput = "Xato")
        }
    }
}

private class GetLocationTool(private val context: Context) : AgentTool {
    override val name = "get_location"
    override val description = "Qurilmaning joriy GPS joylashuvini (kenglik, uzunlik, aniqlik) olish"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val fineGranted = ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) {
            return@withContext ToolResult(
                output = "Joylashuv ruxsati berilmagan. Sozlamalar → Ruxsatlar bo'limidan joylashuv ruxsatini bering.",
                displayInput = "Joylashuv",
                displayOutput = "Ruxsat kerak",
            )
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext ToolResult("Joylashuv xizmati mavjud emas.", "Joylashuv", "Xato")
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        var best: android.location.Location? = null
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull()
            if (loc != null && (best == null || loc.time > best.time)) best = loc
        }
        if (best == null) {
            return@withContext ToolResult(
                output = "Joylashuv aniqlanmadi. GPS/joylashuv xizmati yoqilganini va ruxsat berilganini tekshiring.",
                displayInput = "Joylashuv",
                displayOutput = "Aniqlanmadi",
            )
        }
        val text = "Kenglik: ${best.latitude}, Uzunlik: ${best.longitude}, Aniqlik: ${best.accuracy.toInt()}m, Vaqt: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(best.time))}"
        ToolResult(
            output = text,
            displayInput = "Joylashuv",
            displayOutput = "${best.latitude}, ${best.longitude}",
        )
    }

}

private class ShellTool(private val context: Context) : AgentTool {
    override val name = "run_shell"
    override val description = "Shell buyrug'ini bajarish. Shizuku bo'lsa ADB/shell huquqi bilan, bo'lmasa oddiy Android buyruqlari bilan bajariladi."
    override val parametersHint = "{\"command\": \"ls /sdcard\", \"timeout_seconds\": \"15\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val command = (args["command"] ?: args["cmd"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (command.isBlank()) return@withContext ToolResult("Buyruq bo'sh.", "Shell", "Xato")
        val lower = command.lowercase()
        val blocked = listOf("rm -rf /", "rm -rf /*", "mkfs", "reboot", "shutdown", "format ", ":(){", "dd if=", "> /dev/block")
        if (blocked.any { lower.contains(it) }) {
            return@withContext ToolResult("Xavfli buyruq bloklandi: $command", command.take(40), "Bloklandi")
        }
        val timeout = (args["timeout_seconds"]?.toIntOrNull() ?: 15).coerceIn(1, 60)
        val shizukuAlive = ShizukuShell.isBinderAlive()
        val shizukuGranted = shizukuAlive && ShizukuShell.isPermissionGranted()
        if (shizukuAlive && !shizukuGranted) {
            ShizukuShell.requestPermission()
        }
        val termuxInstalled = runCatching { context.packageManager.getPackageInfo("com.termux", 0) }.isSuccess
        runCatching {
            val proc = if (shizukuGranted) {
                ShizukuShell.newProcess(command)
                    ?: return@runCatching ToolResult("Shizuku orqali jarayon ochilmadi.", command.take(40), "Xato")
            } else {
                Runtime.getRuntime().exec(arrayOf("/system/bin/sh", "-c", command))
            }
            val stdout = StringBuilder()
            val stderr = StringBuilder()
            val outThread = Thread {
                runCatching { proc.inputStream.bufferedReader().forEachLine { stdout.appendLine(it) } }
            }.apply { isDaemon = true; start() }
            val errThread = Thread {
                runCatching { proc.errorStream.bufferedReader().forEachLine { stderr.appendLine(it) } }
            }.apply { isDaemon = true; start() }
            val finished = proc.waitFor(timeout.toLong(), java.util.concurrent.TimeUnit.SECONDS)
            if (!finished) proc.destroyForcibly()
            outThread.join(1_000)
            errThread.join(1_000)
            val outText = stdout.toString().trim().take(4000)
            val errText = stderr.toString().trim().take(1000)
            val exit = if (finished) proc.exitValue() else -1
            val result = buildString {
                if (outText.isNotBlank()) appendLine(outText)
                if (errText.isNotBlank()) {
                    if (outText.isNotBlank()) appendLine()
                    appendLine("STDERR:")
                    appendLine(errText)
                }
                appendLine()
                append("Exit code: $exit" + if (!finished) " (vaqt tugadi)" else "")
                appendLine()
                when {
                    shizukuGranted -> append("Eslatma: buyruq Shizuku orqali (ADB/shell huquqi bilan) bajarildi.")
                    shizukuAlive -> append("Eslatma: Shizuku aniqlandi, lekin ruxsat berilmagan. Ruxsat so'rovi yuborildi — ilovadagi Shizuku ruxsatini tasdiqlang.")
                    termuxInstalled -> append("Eslatma: Shizuku yo'q. Termux aniqlandi; bu yerda faqat Android tizim buyruqlari bajariladi.")
                    else -> append("Eslatma: Shizuku o'rnatilmagan (yoki o'chirilgan). Oddiy Android tizim buyruqlari bajarildi. Kengroq huquq uchun Shizuku ilovasini o'rnatib, yoqing.")
                }
            }.trim()
            ToolResult(
                output = result.ifBlank { "(chiqish bo'sh)" },
                displayInput = command.take(40),
                displayOutput = "exit $exit",
            )
        }.getOrElse { e ->
            ToolResult("Buyruq bajarilmadi: ${e.message}", command.take(40), "Xato")
        }
    }
}


private class SearchFilesTool(
    private val gateway: uz.assistent.domain.ai.FilesGateway,
) : uz.assistent.domain.ai.AgentTool {
    override val name = "search_files"
    override val description = "Telefondagi fayllarni nomi bo'yicha qidirish (MediaStore orqali)"
    override val parametersHint = "{\"query\": \"hisobot\", \"max_results\": \"20\"}"

    override suspend fun execute(args: Map<String, String>): uz.assistent.domain.ai.ToolResult {
        if (!gateway.hasReadPermission()) {
            return uz.assistent.domain.ai.ToolResult(
                output = "Fayllarni qidirish uchun xotira ruxsati kerak. Sozlamalar → Ruxsatlar bo'limidan ruxsat bering.",
                displayInput = "Fayl qidirish",
                displayOutput = "Ruxsat kerak",
            )
        }
        val query = (args["query"] ?: args["name"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (query.isBlank()) {
            return uz.assistent.domain.ai.ToolResult("Qidiruv so'zi bo'sh.", "Fayl qidirish", "Xato")
        }
        val max = args["max_results"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
        val matches = gateway.searchByName(query, max)
        if (matches.isEmpty()) {
            return uz.assistent.domain.ai.ToolResult(
                output = "'$query' bo'yicha fayl topilmadi.",
                displayInput = query,
                displayOutput = "0 ta",
            )
        }
        val summary = buildString {
            appendLine("Topilgan fayllar (${matches.size} ta):")
            matches.forEach { f ->
                val sizeKb = (f.sizeBytes / 1024).coerceAtLeast(0)
                appendLine("- ${f.name} (${sizeKb} KB) ${f.mimeType} — ${f.uri}")
            }
        }.trim()
        return uz.assistent.domain.ai.ToolResult(
            output = summary,
            displayInput = query,
            displayOutput = "${matches.size} ta fayl",
        )
    }
}

private class ReadFileTool(
    private val gateway: uz.assistent.domain.ai.FilesGateway,
) : uz.assistent.domain.ai.AgentTool {
    override val name = "read_file"
    override val description = "Telefondagi matnli fayl (txt, md, json, csv va h.k.) mazmunini o'qish"
    override val parametersHint = "{\"path\": \"content://... yoki fayl uri\", \"max_chars\": \"4000\"}"

    override suspend fun execute(args: Map<String, String>): uz.assistent.domain.ai.ToolResult {
        val path = (args["path"] ?: args["uri"] ?: args["file"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (path.isBlank()) {
            return uz.assistent.domain.ai.ToolResult("Fayl manzili berilmadi.", "Fayl o'qish", "Xato")
        }
        val maxChars = args["max_chars"]?.toIntOrNull()?.coerceIn(100, 20000) ?: 4000
        return when (val r = gateway.readFile(path, maxChars)) {
            is uz.assistent.domain.ai.FileReadResult.Success -> uz.assistent.domain.ai.ToolResult(
                output = r.content.ifBlank { "Fayl bo'sh." },
                displayInput = r.name,
                displayOutput = "${r.content.length} belgi",
            )
            is uz.assistent.domain.ai.FileReadResult.PermissionRequired -> uz.assistent.domain.ai.ToolResult(
                output = r.message,
                displayInput = path,
                displayOutput = "Ruxsat kerak",
            )
            is uz.assistent.domain.ai.FileReadResult.NotFound -> uz.assistent.domain.ai.ToolResult(
                output = r.message,
                displayInput = path,
                displayOutput = "Topilmadi",
            )
            is uz.assistent.domain.ai.FileReadResult.Error -> uz.assistent.domain.ai.ToolResult(
                output = r.message,
                displayInput = path,
                displayOutput = "Xato",
            )
        }
    }
}


private class ClipboardTool(private val context: Context) : AgentTool {
    override val name = "clipboard"
    override val description = "Clipboard (bufer) matnini o'qish yoki yangi matn yozish"
    override val parametersHint = "{\"mode\": \"get|set\", \"text\": \"matn\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            ?: return@withContext ToolResult("Clipboard xizmati mavjud emas.", "Clipboard", "Xato")
        val mode = (args["mode"] ?: if (args.containsKey("text")) "set" else "get").trim().lowercase()
        if (mode == "set" || mode == "write" || mode == "put") {
            val text = (args["text"] ?: args["value"] ?: args.values.firstOrNull().orEmpty()).trim()
            if (text.isBlank()) return@withContext ToolResult("Yoziladigan matn bo'sh.", "Clipboard", "Xato")
            cm.setPrimaryClip(android.content.ClipData.newPlainText("UzAssistent", text))
            return@withContext ToolResult(
                output = "Clipboard'ga yozildi: ${text.take(80)}",
                displayInput = text.take(40),
                displayOutput = "Yozildi",
            )
        }
        val clip = cm.primaryClip
        val text = clip?.getItemAt(0)?.text?.toString().orEmpty()
        if (text.isBlank()) {
            ToolResult(output = "Clipboard bo'sh.", displayInput = "Clipboard", displayOutput = "Bo'sh")
        } else {
            ToolResult(
                output = text.take(4000),
                displayInput = "Clipboard",
                displayOutput = "${text.length} belgi",
            )
        }
    }
}

private class RecentActionsTool(private val toolLogRepository: uz.assistent.domain.ai.ToolLogRepository) : AgentTool {
    override val name = "recent_actions"
    override val description = "So'nggi bajarilgan asboblar va amallar tarixini ko'rish (o'rganish/o'z-o'zini yaxshilash uchun)"
    override val parametersHint = "{\"limit\": \"10\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val limit = (args["limit"]?.toIntOrNull() ?: 10).coerceIn(1, 50)
        val logs = runCatching { toolLogRepository.logs().first() }.getOrDefault(emptyList()).takeLast(limit)
        if (logs.isEmpty()) {
            return@withContext ToolResult("Hali amallar tarixi yo'q.", "Tarix", "Bo'sh")
        }
        val summary = logs.joinToString("\n") { log ->
            "${java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(log.timestamp))} • ${log.toolName} [${log.status}]: ${log.summary.take(60)}"
        }
        ToolResult(
            output = summary,
            displayInput = "So'nggi amallar",
            displayOutput = "${logs.size} ta",
        )
    }
}

private class NotionSearchTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "notion_search"
    override val description = "Notion'da sahifalar va ma'lumotlar bazalarini qidirish (Notion token kerak)"
    override val parametersHint = "{\"query\": \"loyiha\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).notionToken
        if (token.isBlank()) return@withContext ToolResult("Notion token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Notion", "Token yo'q")
        val query = (args["query"] ?: args.values.firstOrNull().orEmpty()).trim()
        val body = buildJsonObject { put("query", query) }.toString()
        runCatching {
            val req = Request.Builder()
                .url("https://api.notion.com/v1/search")
                .header("Authorization", "Bearer $token")
                .header("Notion-Version", "2022-06-28")
                .header("Content-Type", "application/json")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext ToolResult("Notion xatosi: HTTP ${resp.code} ${text.take(160)}", query, "Xato")
                val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                val results = runCatching { json.parseToJsonElement(text).jsonObject["results"]?.jsonArray }.getOrNull() ?: emptyList()
                val lines = results.take(10).mapIndexed { i, el ->
                    val o = el.jsonObject
                    val title = o["properties"]?.let { p ->
                        runCatching { p.jsonObject.values.firstOrNull()?.jsonObject?.get("title")?.jsonArray?.firstOrNull()?.jsonObject?.get("plain_text")?.jsonPrimitive?.contentOrNull }.getOrNull()
                    }.orEmpty()
                    "- ${title.ifBlank { "Nomsiz" }} [${o["id"]?.jsonPrimitive?.contentOrNull.orEmpty()}]"
                }
                ToolResult(
                    output = if (lines.isEmpty()) "Notion'da natija topilmadi." else "Notion natijalari (${results.size}):\n${lines.joinToString("\n")}",
                    displayInput = query,
                    displayOutput = "${results.size} ta",
                )
            }
        }.getOrElse { e -> ToolResult("Notion xatosi: ${e.message}", query, "Xato") }
    }
}

private class SlackSendMessageTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "slack_send_message"
    override val description = "Slack kanaliga xabar yuborish (Slack bot token kerak)"
    override val parametersHint = "{\"channel\": \"#general\", \"text\": \"Salom\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).slackToken
        if (token.isBlank()) return@withContext ToolResult("Slack token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Slack", "Token yo'q")
        val channel = (args["channel"] ?: args["to"] ?: "").trim()
        val text = (args["text"] ?: args["message"] ?: args["body"] ?: "").trim()
        if (channel.isBlank() || text.isBlank()) return@withContext ToolResult("Kanal va matn kerak.", "Slack", "Xato")
        val body = buildJsonObject { put("channel", channel); put("text", text) }.toString()
        runCatching {
            val req = Request.Builder()
                .url("https://slack.com/api/chat.postMessage")
                .header("Authorization", "Bearer $token")
                .header("Content-Type", "application/json")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val ok = runCatching { kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.parseToJsonElement(raw).jsonObject["ok"]?.jsonPrimitive?.content == "true" }.getOrNull() == true
                ToolResult(
                    output = if (ok) "Slack xabar yuborildi: $channel" else "Slack xatosi: $raw",
                    displayInput = "$channel • $text",
                    displayOutput = if (ok) "Yuborildi" else "Xato",
                )
            }
        }.getOrElse { e -> ToolResult("Slack xatosi: ${e.message}", channel, "Xato") }
    }
}

private class TelegramSendMessageTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "telegram_send_message"
    override val description = "Telegram bot orqali xabar yuborish (Telegram bot token kerak)"
    override val parametersHint = "{\"chat_id\": \"123456\", \"text\": \"Salom\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val tokens = ConnectorTokensStore.get(context)
        val token = tokens.telegramBotToken
        if (token.isBlank()) return@withContext ToolResult("Telegram bot token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Telegram", "Token yo'q")
        val chatId = (args["chat_id"] ?: args["chatId"] ?: tokens.telegramDefaultChatId).trim()
        val text = (args["text"] ?: args["message"] ?: args["body"] ?: "").trim()
        if (chatId.isBlank() || text.isBlank()) return@withContext ToolResult("chat_id va matn kerak.", "Telegram", "Xato")
        runCatching {
            val url = "https://api.telegram.org/bot$token/sendMessage"
            val body = buildJsonObject { put("chat_id", chatId); put("text", text) }.toString()
            val req = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val ok = runCatching { kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.parseToJsonElement(raw).jsonObject["ok"]?.jsonPrimitive?.content == "true" }.getOrNull() == true
                ToolResult(
                    output = if (ok) "Telegram xabar yuborildi." else "Telegram xatosi: $raw",
                    displayInput = "$chatId • $text",
                    displayOutput = if (ok) "Yuborildi" else "Xato",
                )
            }
        }.getOrElse { e -> ToolResult("Telegram xatosi: ${e.message}", chatId, "Xato") }
    }
}

private class SpotifyStatusTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "spotify_status"
    override val description = "Spotify'da hozir ijro etilayotgan qo'shiq va pleylistlarni ko'rish (Spotify token kerak)"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).spotifyToken
        if (token.isBlank()) return@withContext ToolResult("Spotify token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Spotify", "Token yo'q")
        runCatching {
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            val auth = "Bearer $token"
            val playerReq = Request.Builder()
                .url("https://api.spotify.com/v1/me/player/currently-playing")
                .header("Authorization", auth)
                .build()
            val playerRaw = client.newCall(playerReq).execute().use { resp ->
                if (resp.code == 204) return@use null
                if (resp.code == 401) throw IllegalStateException("Spotify token yaroqsiz yoki muddati tugagan (401).")
                resp.body?.string().orEmpty()
            }
            val nowStr = if (playerRaw == null) {
                "Hozir hech qanday qo'shiq ijro etilmayapti."
            } else {
                val o = runCatching { json.parseToJsonElement(playerRaw).jsonObject }.getOrNull()
                val item = o?.get("item")?.jsonObject
                val track = item?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                val artists = item?.get("artists")?.jsonArray?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }?.joinToString(", ").orEmpty()
                val album = item?.get("album")?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                val device = o?.get("device")?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                val isPlaying = o?.get("is_playing")?.jsonPrimitive?.contentOrNull == "true"
                val progress = o?.get("progress_ms")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                val duration = item?.get("duration_ms")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                buildString {
                    if (track.isNotBlank()) {
                        append("Hozir: $track")
                        if (artists.isNotBlank()) append(" — $artists")
                        if (album.isNotBlank()) append(" ($album)")
                        append(if (isPlaying) " [ijro etilmoqda]" else " [pauza]")
                        if (duration > 0) append(" ${progress / 1000}s/${duration / 1000}s")
                    } else {
                        append("Hozir hech qanday qo'shiq ijro etilmayapti.")
                    }
                    if (device.isNotBlank()) append("\nQurilma: $device")
                }
            }
            val plReq = Request.Builder()
                .url("https://api.spotify.com/v1/me/playlists?limit=10")
                .header("Authorization", auth)
                .build()
            val plRaw = client.newCall(plReq).execute().use { resp ->
                if (resp.code == 401) throw IllegalStateException("Spotify token yaroqsiz yoki muddati tugagan (401).")
                resp.body?.string().orEmpty()
            }
            val playlists = runCatching { json.parseToJsonElement(plRaw).jsonObject["items"]?.jsonArray }.getOrNull() ?: emptyList()
            val plLines = playlists.mapNotNull { p ->
                val name = p.jsonObject["name"]?.jsonPrimitive?.contentOrNull
                val tracks = p.jsonObject["tracks"]?.jsonObject?.get("total")?.jsonPrimitive?.contentOrNull
                if (name.isNullOrBlank()) null else "- $name (${tracks ?: "?"} ta qo'shiq)"
            }
            val plStr = if (plLines.isEmpty()) "" else "\n\nPleylistlar (${playlists.size}):\n" + plLines.joinToString("\n")
            val output = nowStr + plStr
            ToolResult(
                output = output,
                displayInput = "Spotify",
                displayOutput = if (playerRaw == null) "${playlists.size} pleylist" else "Status",
            )
        }.getOrElse { e -> ToolResult("Spotify xatosi: ${e.message}", "Spotify", "Xato") }
    }
}
