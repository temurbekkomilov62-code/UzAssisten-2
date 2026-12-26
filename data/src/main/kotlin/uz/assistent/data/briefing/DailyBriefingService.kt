package uz.assistent.data.briefing

import android.content.Context
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import uz.assistent.core.ui.ConnectorTokensStore
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.SearchProvider
import uz.assistent.domain.model.BriefingConfig
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.MemoryFact
import uz.assistent.domain.model.PromptLang
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.Source
import uz.assistent.data.routines.RoutineStore

class DailyBriefingService(
    private val context: Context,
    private val ai: AiProvider? = null,
    private val search: SearchProvider? = null,
    private val memory: MemoryRepository,
    private val routineStore: RoutineStore,
    private val store: BriefingStore,
) {
    private val client = OkHttpClient()
    fun getTodayDateString(): String {
        val d = Date()
        val y = SimpleDateFormat("yyyy", Locale.US).format(d)
        val m = SimpleDateFormat("MM", Locale.US).format(d)
        val day = SimpleDateFormat("dd", Locale.US).format(d)
        return "$y-$m-$day"
    }

    fun shouldAutoRunMorningBriefing(cfg: BriefingConfig): Boolean {
        if (!cfg.enabled) return false
        val today = getTodayDateString()
        if (cfg.lastGeneratedDate == today && cfg.lastSummary.trim().isNotBlank()) return false
        val now = Date()
        val nowMin = now.hours * 60 + now.minutes
        val targetMin = cfg.hour * 60 + cfg.minute
        return nowMin >= targetMin
    }

    suspend fun syncMorningBriefingNotification(cfg: BriefingConfig) {
        // Android uchun oddiy: enabled bo'lmasa hech narsa; aks holda alarm o'rnatish keyingi bosqichda.
        // (Manifest receiver qo'shish kerak bo'lgani uchun hozircha no-op.)
    }

    suspend fun generateDailyBriefing(lang: PromptLang): BriefingConfig = withContext(Dispatchers.IO) {
        val cfg = store.get()
        val today = getTodayDateString()
        val token = ConnectorTokensStore.get(context).googleToken.trim().removePrefix("Bearer ").trim()
        val routines = routineStore.all()
        val facts = runCatching { memory.snapshot() }.getOrDefault(emptyList()).take(5)

        val sections = mutableListOf<String>()
        val calendarLines = mutableListOf<String>()
        val gmailLines = mutableListOf<String>()
        val newsLines = mutableListOf<String>()

        if (token.isNotBlank()) {
            // Calendar
            try {
                val timeMin = isoUtc(System.currentTimeMillis())
                val url = "https://www.googleapis.com/calendar/v3/calendars/primary/events?timeMin=${enc(timeMin)}&maxResults=6&singleEvents=true&orderBy=startTime"
                val (code, raw) = googleCall(token, url)
                if (code in 200..299) {
                    val items = JSONObject(raw).optJSONArray("items") ?: JSONArray()
                    for (i in 0 until items.length()) {
                        val e = items.optJSONObject(i) ?: continue
                        val summary = e.optString("summary").ifBlank { "(Nomsiz)" }
                        val start = e.optJSONObject("start")?.optString("dateTime")
                            ?: e.optJSONObject("start")?.optString("date")
                            ?: ""
                        calendarLines += "• $summary (${start.ifBlank { "vaqti belgilanmagan" }})"
                    }
                    if (calendarLines.isNotEmpty()) sections += "Google Calendar:\n${calendarLines.joinToString("\n")}"
                    else sections += "Google Calendar: Bugun va yaqin kunlarda tadbirlar yo'q."
                } else {
                    sections += "Google Calendar: Ma'lumot olishda xatolik."
                }
            } catch (e: Exception) {
                sections += "Google Calendar: Ma'lumot olishda xatolik."
            }

            // Gmail
            try {
                val qPart = URLEncoder.encode("is:unread", "UTF-8").replace("+", "%20")
                val listUrl = "https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=5&q=$qPart"
                val (code, raw) = googleCall(token, listUrl)
                if (code in 200..299) {
                    val items = JSONObject(raw).optJSONArray("messages") ?: JSONArray()
                    val ids = mutableListOf<String>()
                    for (i in 0 until items.length()) ids += items.optJSONObject(i)?.optString("id").orEmpty()
                    val finalIds = if (ids.isNotEmpty()) ids else emptyList()
                    // if no unread, fetch recent
                    val idsToFetch = if (finalIds.isEmpty()) {
                        val (c2, r2) = googleCall(token, "https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=4")
                        if (c2 in 200..299) {
                            val arr = JSONObject(r2).optJSONArray("messages") ?: JSONArray()
                            buildList { for (i in 0 until arr.length()) add(arr.optJSONObject(i)?.optString("id").orEmpty()) }
                        } else emptyList()
                    } else finalIds

                    for (id in idsToFetch.take(5)) {
                        if (id.isBlank()) continue
                        val (c3, r3) = googleCall(token, "https://gmail.googleapis.com/gmail/v1/users/me/messages/$id?format=metadata&metadataHeaders=Subject&metadataHeaders=From&metadataHeaders=Date")
                        if (c3 !in 200..299) continue
                        val obj = JSONObject(r3)
                        val headers = obj.optJSONObject("payload")?.optJSONArray("headers") ?: JSONArray()
                        val subject = header(headers, "Subject").ifBlank { "(Mavzusiz)" }
                        val from = header(headers, "From").ifBlank { "Noma'lum" }
                        val snippet = obj.optString("snippet").take(80)
                        gmailLines += "• $subject — $from${if (snippet.isNotBlank()) ": $snippet" else ""}"
                    }
                    if (gmailLines.isNotEmpty()) sections += "Gmail:\n${gmailLines.joinToString("\n")}"
                    else sections += "Gmail: Yangi o'qilmagan xatlar yo'q."
                } else {
                    sections += "Gmail: Xatlarni tekshirish imkonsiz bo'ldi."
                }
            } catch (e: Exception) {
                sections += "Gmail: Xatlarni tekshirish imkonsiz bo'ldi."
            }
        } else {
            sections += "Google Workspace: Ulanmagan (Ulagichlar bo'limida ulash mumkin)."
        }

        if (routines.isNotEmpty()) {
            sections += "Rejali vazifalar:\n${routines.take(5).joinToString("\n") { "• ${it.title}" }}"
        }

        val weatherText = fetchQuickWeatherText(cfg.city.ifBlank { "Tashkent" })
        if (weatherText.isNotBlank()) sections += "Ob-havo: $weatherText"

        if (cfg.includeNews) {
            try {
                val news = search?.search("${cfg.city.ifBlank { "Uzbekistan" }} today news", 3).orEmpty()
                newsLines.clear()
                news.mapTo(newsLines) { n -> "• ${n.title}${if (n.snippet.isNotBlank()) " — ${n.snippet.take(90)}" else ""}" }
                if (newsLines.isNotEmpty()) sections += "Yangiliklar:\n${newsLines.joinToString("\n")}"
            } catch (e: Exception) {
                // ignore
            }
        }

        val rawContext = sections.joinToString("\n\n")
        var finalSummary = ""

        try {
            val langPrompt = when (lang) {
                PromptLang.RU -> "Ответь кратко, дружелюбно и структурированно на русском языке."
                PromptLang.EN -> "Reply concisely, warmly, and structured in English."
                else -> "Qisqa, tushunarli va tetik ohangda O'zbek tilida javob ber."
            }
            val msgs = listOf(
                ChatMessage(role = Role.SYSTEM, content = "Sen foydalanuvchining shaxsiy ertalabki yordamchisisiz. $langPrompt Faqat berilgan real ma'lumotlarga tayan, yo'q narsani to'qima. Qisqa bo'limlar (Taqvim, Xatlar, Vazifalar, Ob-havo/Yangiliklar) ko'rinishida 8-12 qatorda xulosa yoz."),
                ChatMessage(role = Role.USER, content = "Bugungi sana: $today\nShahar: ${cfg.city}\nXotira eslatmalari: ${facts.map { it.fact }.filter { it.isNotBlank() }.joinToString("; ").ifBlank { "yo'q" }}\n\nMa'lumotlar:\n$rawContext"),
            )
            if (ai != null) {
                finalSummary = ai.complete(msgs).trim()
            }
        } catch (e: Exception) {
            finalSummary = ""
        }

        if (finalSummary.isBlank()) {
            finalSummary = listOf(
                "📅 Bugungi kun ($today)",
                if (weatherText.isNotBlank()) "🌤 $weatherText" else "",
                if (calendarLines.isNotEmpty()) "🗓 Taqvim:\n${calendarLines.joinToString("\n")}" else "🗓 Taqvim: rejalashtirilgan tadbir topilmadi",
                if (gmailLines.isNotEmpty()) "✉️ Gmail:\n${gmailLines.take(3).joinToString("\n")}" else "",
                if (routines.isNotEmpty()) "⏰ Vazifalar: ${routines.take(5).map { it.title }.joinToString(", ")}" else "",
                if (newsLines.isNotEmpty()) "📰 Yangiliklar:\n${newsLines.take(2).joinToString("\n")}" else "",
            ).filter { it.isNotBlank() }.joinToString("\n\n")
        }

        val nextCfg = cfg.copy(
            lastGeneratedDate = today,
            lastSummary = finalSummary,
            lastGeneratedAt = System.currentTimeMillis(),
        )
        store.save(nextCfg)
        nextCfg
    }

    private fun fetchQuickWeatherText(city: String): String {
        return try {
            val url = "https://wttr.in/${enc(city.ifBlank { "Tashkent" })}?format=j1"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return ""
                val raw = resp.body?.string().orEmpty()
                val json = JSONObject(raw)
                val cur = json.optJSONArray("current_condition")?.optJSONObject(0)
                val day = json.optJSONArray("weather")?.optJSONObject(0)
                val temp = cur?.optString("temp_C").orEmpty()
                if (temp.isBlank()) return ""
                val desc = cur?.optJSONArray("weatherDesc")?.optJSONObject(0)?.optString("value").orEmpty()
                val range = if (day != null) " (min ${day.optString("mintempC")}°C / max ${day.optString("maxtempC")}°C)" else ""
                "$city: ${temp}°C$range${if (desc.isNotBlank()) ", $desc" else ""}"
            }
        } catch (e: Exception) {
            ""
        }
    }

    private fun googleCall(token: String, url: String): Pair<Int, String> {
        val req = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
        client.newCall(req).execute().use { resp ->
            return resp.code to (resp.body?.string().orEmpty())
        }
    }

    private fun header(headers: JSONArray, name: String): String {
        val lower = name.lowercase()
        for (i in 0 until headers.length()) {
            val o = headers.optJSONObject(i) ?: continue
            if (o.optString("name").lowercase() == lower) return o.optString("value")
        }
        return ""
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun isoUtc(ms: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(ms))
    }
}
