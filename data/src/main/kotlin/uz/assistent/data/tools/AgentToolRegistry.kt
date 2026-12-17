package uz.assistent.data.tools

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.ai.ToolResult
import uz.assistent.domain.tools.MathEvaluator
import uz.assistent.domain.tools.ScreenAgentBridge

@Singleton
class AgentToolRegistry @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
    private val memory: MemoryRepository,
    private val config: ConfigRepository,
    private val inspector: ProviderInspector,
) {
    val allTools: List<AgentTool> by lazy {
        listOf(
            CalculateTool(),
            FetchUrlTool(client),
            RememberFactTool(memory),
            DeviceStatusTool(context),
            SetAlarmTool(),
            SetTimerTool(),
            OpenUrlTool(),
            ComposeEmailTool(),
            OpenAppTool(context),
            YouTubeSearchTool(),
            TelegramOpenTool(),
            WhatsAppOpenTool(),
            MapsSearchTool(),
            DialPhoneTool(),
            SendSmsTool(),
            ScreenReadTool(),
            ScreenTapTool(),
            ScreenInputTool(),
            ScreenScrollTool(),
            ScreenNavTool(),
            ShareToAppTool(),
            GoogleAccountTool(),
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

private class OpenAppTool(private val context: Context) : AgentTool {
    override val name = "open_app"
    override val description = "Telefondagi ilovalarni (YouTube, Instagram, Telegram, WhatsApp, Gmail, Maps, Chrome, Settings) ochish"
    override val parametersHint = "{\"app\": \"YouTube\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val query = (args["app"] ?: args.values.firstOrNull().orEmpty()).trim().lowercase()
        val pm = context.packageManager
        val candidates = when {
            query.contains("youtube") || query.contains("yutub") || query.contains("ютуб") ->
                listOf("com.google.android.youtube")
            query.contains("instagram") || query.contains("инста") ->
                listOf("com.instagram.android")
            query.contains("telegram") || query.contains("телеграм") || query == "tg" ->
                listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram")
            query.contains("whatsapp") || query.contains("vatsap") || query.contains("ватсап") ->
                listOf("com.whatsapp", "com.whatsapp.w4b")
            query.contains("gmail") || query.contains("pochta") ->
                listOf("com.google.android.gm")
            query.contains("drive") || query.contains("disk") || query.contains("диск") ->
                listOf("com.google.android.apps.docs")
            query.contains("calendar") || query.contains("kalendar") || query.contains("taqvim") || query.contains("календар") ->
                listOf("com.google.android.calendar")
            query.contains("keep") || query.contains("eslatma") || query.contains("замет") ->
                listOf("com.google.android.keep")
            query.contains("maps") || query.contains("xarita") || query.contains("карт") ->
                listOf("com.google.android.apps.maps")
            query.contains("chrome") || query.contains("brauzer") || query.contains("хром") ->
                listOf("com.android.chrome")
            query.contains("settings") || query.contains("sozlama") || query.contains("настрой") ->
                listOf("com.android.settings")
            else -> emptyList()
        }
        for (pkgName in candidates) {
            val launch = pm.getLaunchIntentForPackage(pkgName)
            if (launch != null) {
                return ToolResult(
                    output = "Ilova ochilmoqda: $pkgName",
                    displayInput = query.ifBlank { pkgName },
                    displayOutput = pkgName,
                    actionType = "OPEN_APP",
                    actionPayload = pkgName,
                )
            }
        }
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
        val matched = apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            label.contains(query) || pkg.contains(query)
        }
        if (matched != null) {
            val pkg = matched.activityInfo.packageName
            val label = matched.loadLabel(pm).toString()
            return ToolResult(
                output = "Ilova topildi va ochilmoqda: $label ($pkg)",
                displayInput = label,
                displayOutput = pkg,
                actionType = "OPEN_APP",
                actionPayload = pkg,
            )
        }
        val fallbackUrl = when {
            query.contains("youtube") || query.contains("yutub") || query.contains("ютуб") -> "https://www.youtube.com"
            query.contains("instagram") || query.contains("инста") -> "https://www.instagram.com"
            query.contains("telegram") || query.contains("телеграм") || query == "tg" -> "https://t.me"
            query.contains("whatsapp") || query.contains("vatsap") || query.contains("ватсап") -> "https://wa.me"
            query.contains("maps") || query.contains("xarita") -> "https://maps.google.com"
            query.contains("gmail") -> "https://mail.google.com"
            query.contains("drive") || query.contains("disk") || query.contains("диск") -> "https://drive.google.com"
            query.contains("calendar") || query.contains("kalendar") || query.contains("taqvim") -> "https://calendar.google.com"
            query.contains("keep") -> "https://keep.google.com"
            query.contains("google account") || query.contains("akkaunt") || query.contains("account") -> "https://myaccount.google.com"
            else -> ""
        }
        return if (fallbackUrl.isNotEmpty()) {
            ToolResult(
                output = "Ilova topilmadi, veb-versiya ochilmoqda: $fallbackUrl",
                displayInput = query,
                displayOutput = fallbackUrl,
                actionType = "OPEN_URL",
                actionPayload = fallbackUrl,
            )
        } else {
            ToolResult("Ilova topilmadi: $query", query, "Topilmadi")
        }
    }
}

private class YouTubeSearchTool : AgentTool {
    override val name = "youtube_search"
    override val description = "YouTube ilovasida yoki vebda video/musiqa qidirish va ochish"
    override val parametersHint = "{\"query\": \"lofi music\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val q = (args["query"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (q.isBlank()) {
            return ToolResult("Qidiruv so'rovi bo'sh", "", "Xato")
        }
        return ToolResult(
            output = "YouTube'da qidirilmoqda: $q",
            displayInput = q,
            displayOutput = "YouTube",
            actionType = "YOUTUBE_SEARCH",
            actionPayload = q,
        )
    }
}

private class TelegramOpenTool : AgentTool {
    override val name = "telegram_open"
    override val description = "Telegram ilovasida kanal/foydalanuvchini ochish yoki xabar tayyorlash"
    override val parametersHint = "{\"username\": \"durov\", \"message\": \"Salom\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val username = (args["username"] ?: args["user"] ?: "").trim().trimStart('@')
        val msg = (args["message"] ?: args["text"] ?: "").trim()
        val url = when {
            username.isNotBlank() && msg.isNotBlank() ->
                "https://t.me/$username?text=${Uri.encode(msg)}"
            username.isNotBlank() -> "https://t.me/$username"
            msg.isNotBlank() -> "https://t.me/share/url?text=${Uri.encode(msg)}"
            else -> "https://t.me"
        }
        return ToolResult(
            output = "Telegram ochilmoqda: ${username.ifBlank { "Asosiy oyna" }}",
            displayInput = username.ifBlank { msg.take(30).ifBlank { "Telegram" } },
            displayOutput = "Telegram",
            actionType = "OPEN_TELEGRAM",
            actionPayload = url,
        )
    }
}

private class WhatsAppOpenTool : AgentTool {
    override val name = "whatsapp_open"
    override val description = "WhatsApp'da raqamga xabar yozish oynasini ochish"
    override val parametersHint = "{\"phone\": \"998901234567\", \"message\": \"Salom\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val phone = args["phone"].orEmpty().filter { it.isDigit() }
        val msg = (args["message"] ?: args["text"] ?: "").trim()
        val url = buildString {
            append("https://wa.me/")
            if (phone.isNotBlank()) append(phone)
            if (msg.isNotBlank()) append("?text=").append(Uri.encode(msg))
        }
        return ToolResult(
            output = "WhatsApp ochilmoqda",
            displayInput = phone.ifBlank { msg.take(30).ifBlank { "WhatsApp" } },
            displayOutput = "WhatsApp",
            actionType = "OPEN_WHATSAPP",
            actionPayload = url,
        )
    }
}

private class MapsSearchTool : AgentTool {
    override val name = "maps_search"
    override val description = "Google Maps / Xaritada manzil yoki joyni qidirish"
    override val parametersHint = "{\"query\": \"Toshkent Chorsu\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val q = (args["query"] ?: args.values.firstOrNull().orEmpty()).trim()
        return ToolResult(
            output = "Xaritada ochilmoqda: $q",
            displayInput = q,
            displayOutput = "Maps",
            actionType = "MAPS_SEARCH",
            actionPayload = q,
        )
    }
}

private class DialPhoneTool : AgentTool {
    override val name = "dial_phone"
    override val description = "Telefon terish (Dialer) oynasida raqamni ochish"
    override val parametersHint = "{\"phone\": \"+998901234567\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val phone = (args["phone"] ?: args.values.firstOrNull().orEmpty()).trim()
        return ToolResult(
            output = "Qo'ng'iroq oynasi tayyorlandi: $phone",
            displayInput = phone,
            displayOutput = "Dial",
            actionType = "DIAL_PHONE",
            actionPayload = phone,
        )
    }
}

private class SendSmsTool : AgentTool {
    override val name = "send_sms"
    override val description = "SMS xabar ilovasida raqam va matn tayyorlash"
    override val parametersHint = "{\"phone\": \"+998901234567\", \"message\": \"Matn\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val phone = args["phone"].orEmpty().trim()
        val msg = (args["message"] ?: args["text"] ?: "").trim()
        return ToolResult(
            output = "SMS tayyorlandi",
            displayInput = phone.ifBlank { "SMS" },
            displayOutput = "SMS",
            actionType = "SEND_SMS",
            actionPayload = "${phone.replace("|", "")}|$msg",
        )
    }
}

private class ScreenReadTool : AgentTool {
    override val name = "screen_read"
    override val description = "Hozirgi telefon ekranidagi ilova va elementlarni real vaqtda o'qish"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        if (!ScreenAgentBridge.isServiceEnabled.value) {
            return ToolResult(
                output = "Real vaqtda ekran ko'rish o'chiq. Sozlamalardan Ekran va Ilova Boshqaruvini (Accessibility) yoqing.",
                displayInput = "Ekran",
                displayOutput = "Ruxsat kerak",
                actionType = "OPEN_SCREEN_AGENT_SETTINGS",
                actionPayload = "accessibility",
            )
        }
        val snap = ScreenAgentBridge.readScreen()
        return ToolResult(
            output = snap.summary.ifBlank { "Ekran ma'lumoti bo'sh" },
            displayInput = snap.packageName.ifBlank { "Ekran" },
            displayOutput = "${snap.elements.size} ta element",
        )
    }
}

private class ScreenTapTool : AgentTool {
    override val name = "screen_tap"
    override val description = "Ekrandagi tugma, yozuv yoki elementni nomi bo'yicha bosish"
    override val parametersHint = "{\"target\": \"Qidirish\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        if (!ScreenAgentBridge.isServiceEnabled.value) {
            return ToolResult(
                output = "Ekranni bosish uchun Sozlamalarda Ekran boshqaruvini yoqing.",
                displayInput = args["target"].orEmpty(),
                displayOutput = "Ruxsat kerak",
                actionType = "OPEN_SCREEN_AGENT_SETTINGS",
                actionPayload = "accessibility",
            )
        }
        val target = (args["target"] ?: args.values.firstOrNull().orEmpty()).trim()
        val res = ScreenAgentBridge.tap(target)
        return res.fold(
            onSuccess = { ToolResult(it, target, "Bosildi") },
            onFailure = { ToolResult(it.message ?: "Bosilmadi", target, "Xato") },
        )
    }
}

private class ScreenInputTool : AgentTool {
    override val name = "screen_input"
    override val description = "Ekrandagi matn maydoniga matn yozish"
    override val parametersHint = "{\"text\": \"Salom\", \"target\": \"ixtiyoriy maydon nomi\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        if (!ScreenAgentBridge.isServiceEnabled.value) {
            return ToolResult(
                output = "Matn yozish uchun Ekran boshqaruvini yoqing.",
                displayInput = args["text"].orEmpty(),
                displayOutput = "Ruxsat kerak",
                actionType = "OPEN_SCREEN_AGENT_SETTINGS",
                actionPayload = "accessibility",
            )
        }
        val text = (args["text"] ?: args.values.firstOrNull().orEmpty()).trim()
        val target = args["target"]?.trim()
        val res = ScreenAgentBridge.inputText(target, text)
        return res.fold(
            onSuccess = { ToolResult(it, text.take(40), "Yozildi") },
            onFailure = { ToolResult(it.message ?: "Yozilmadi", text.take(40), "Xato") },
        )
    }
}

private class ScreenScrollTool : AgentTool {
    override val name = "screen_scroll"
    override val description = "Ekranni pastga (down) yoki yuqoriga (up) aylantirish"
    override val parametersHint = "{\"direction\": \"down\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        if (!ScreenAgentBridge.isServiceEnabled.value) {
            return ToolResult(
                output = "Aylantirish uchun Ekran boshqaruvini yoqing.",
                displayInput = args["direction"].orEmpty(),
                displayOutput = "Ruxsat kerak",
                actionType = "OPEN_SCREEN_AGENT_SETTINGS",
                actionPayload = "accessibility",
            )
        }
        val dir = (args["direction"] ?: "down").trim()
        val res = ScreenAgentBridge.scroll(dir)
        return res.fold(
            onSuccess = { ToolResult(it, dir, "Bajarildi") },
            onFailure = { ToolResult(it.message ?: "Aylantirilmadi", dir, "Xato") },
        )
    }
}

private class ScreenNavTool : AgentTool {
    override val name = "screen_nav"
    override val description = "Tizim navigatsiya amali: back (orqaga), home (bosh ekran), recents"
    override val parametersHint = "{\"action\": \"back\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        if (!ScreenAgentBridge.isServiceEnabled.value) {
            return ToolResult(
                output = "Navigatsiya uchun Ekran boshqaruvini yoqing.",
                displayInput = args["action"].orEmpty(),
                displayOutput = "Ruxsat kerak",
                actionType = "OPEN_SCREEN_AGENT_SETTINGS",
                actionPayload = "accessibility",
            )
        }
        val action = (args["action"] ?: "back").trim()
        val res = ScreenAgentBridge.navigate(action)
        return res.fold(
            onSuccess = { ToolResult(it, action, "Bajarildi") },
            onFailure = { ToolResult(it.message ?: "Bajarilmadi", action, "Xato") },
        )
    }
}

private class GoogleAccountTool : AgentTool {
    override val name = "google_account"
    override val description = "Google Akkaunt sozlamalari va xavfsizlik sahifasini ochish"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        return ToolResult(
            output = "Google Akkaunt sahifasi ochilmoqda",
            displayInput = "Google Account",
            displayOutput = "myaccount.google.com",
            actionType = "OPEN_URL",
            actionPayload = "https://myaccount.google.com",
        )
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
