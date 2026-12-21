package uz.assistent.data.tools

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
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
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.DangerousActionPolicy
import uz.assistent.domain.tools.MakeCallTool
import uz.assistent.domain.tools.MathEvaluator
import uz.assistent.domain.tools.SearchContactsTool
import uz.assistent.domain.tools.SendSmsTool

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
) {
    val allTools: List<AgentTool> by lazy {
        listOf(
            CalculateTool(),
            FetchUrlTool(client),
            RememberFactTool(memory),
            UserProfileTool(settingsRepository),
            GetTimeTool(),
            DeviceStatusTool(context),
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
            ShareToAppTool(),
            GitHubReposTool(client, config),
            GitHubReadFileTool(client, config),
            GitHubCreateIssueTool(client, config),
            GenerateImageTool(context, client, config, inspector),
            CreateFileTool(context),
            ScheduleReminderTool(context),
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
            is DeviceControlResult.Error -> ToolResult(output = r.message, displayInput = "Hotspot", displayOutput = "Xato")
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

