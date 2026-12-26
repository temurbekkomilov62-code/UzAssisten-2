package uz.assistent.domain.tools

import uz.assistent.domain.ai.ScreenAgentBridge
import uz.assistent.domain.ai.ToolCall

data class FastCommandMatch(
    val call: ToolCall,
    val skipWebSearch: Boolean = true,
)

/**
 * Oddiy va aniq telefon/ilova/ekran buyruqlarini qo'shimcha LLM planner so'rovisiz
 * darhol asbob chaqiruviga aylantiradi (tezlikni oshiradi va API limitni tejaydi).
 */
object FastCommandMatcher {

    private val openVerbs = listOf(
        "och", "ochib ber", "oching", "kir", "kiring", "ishga tushir",
        "open", "launch", "start",
        "открой", "открыть", "запусти", "запустить", "войди",
    )

    private val appAliases = listOf(
        "youtube" to listOf("youtube", "yutub", "ютуб"),
        "telegram" to listOf("telegram", "телеграм", "телеграмм", "tg"),
        "instagram" to listOf("instagram", "инстаграм", "insta"),
        "whatsapp" to listOf("whatsapp", "vatsap", "ватсап", "ватсапп"),
        "gmail" to listOf("gmail", "pochta", "гмейл"),
        "drive" to listOf("google drive", "drive", "google disk", "диск"),
        "calendar" to listOf("google calendar", "calendar", "kalendar", "taqvim", "календарь"),
        "keep" to listOf("google keep", "keep"),
        "maps" to listOf("google maps", "maps", "xarita", "карта", "карты"),
        "chrome" to listOf("chrome", "brauzer", "хром", "браузер"),
        "settings" to listOf("sozlamalar", "settings", "настройки"),
    )

    fun match(question: String): FastCommandMatch? {
        val raw = question.trim()
        if (raw.isEmpty() || raw.length > 140) return null
        val q = raw.lowercase()
            .replace("’", "'")
            .replace("‘", "'")
            .replace("ʻ", "'")

        // 1. YouTube search: "youtube da X qidir / qo'y / och"
        val ytSearchRegex = Regex(
            "(?:youtube|yutub|ютуб)\\s*(?:da|dan|'da|да|в|on)?\\s+(.+?)\\s+(?:qidir|top|ko'r|qo'y|qo'sh|och|ishlat|найди|включи|поищи|search|play)\\b",
        )
        ytSearchRegex.find(q)?.let { m ->
            val query = m.groupValues[1].trim()
            if (query.isNotEmpty() && query.length <= 80) {
                return FastCommandMatch(
                    call = ToolCall("youtube_search", mapOf("query" to query)),
                )
            }
        }

        // 2. Direct app open: "youtube och", "telegramni och", "open instagram", "открой ютуб"
        val hasOpenVerb = openVerbs.any { v -> Regex("\\b${Regex.escape(v)}\\b").containsMatchIn(q) }
        if (hasOpenVerb || q in setOf("youtube", "yutub", "telegram", "instagram", "whatsapp", "gmail", "xarita")) {
            for ((canonical, aliases) in appAliases) {
                if (aliases.any { alias -> Regex("\\b${Regex.escape(alias)}(?:ni|ga|da|ing|чи|у)?\\b").containsMatchIn(q) }) {
                    return FastCommandMatch(
                        call = ToolCall("open_app", mapOf("app" to canonical)),
                    )
                }
            }
        }

        // 3. Screen reading queries (when Screen Agent is enabled)
        if (ScreenAgentBridge.isServiceEnabled.value) {
            val asksScreenRead = (
                q.contains("ekran") || q.contains("screen") || q.contains("экран")
                ) && (
                q.contains("ko'r") || q.contains("kor") || q.contains("o'qi") || q.contains("oqi") ||
                    q.contains("nima bor") || q.contains("tahlil") || q.contains("read") ||
                    q.contains("what") || q.contains("посмотри") || q.contains("что на")
                )
            if (asksScreenRead) {
                return FastCommandMatch(ToolCall("screen_read"))
            }

            // Screen tap: "<X> ni bos", "tap <X>", "нажми <X>"
            val tapUz = Regex("^(.+?)\\s*(?:ni|ga)?\\s+(?:bos|bosing|tanla|tanlang)$").find(q)
            val tapPrefix = Regex("^(?:bos|tap|click|press|нажми(?:те)?)\\s+(.+)$").find(q)
            val tapTarget = (tapUz?.groupValues?.getOrNull(1) ?: tapPrefix?.groupValues?.getOrNull(1))?.trim()
            if (!tapTarget.isNullOrBlank() && tapTarget.length <= 50) {
                return FastCommandMatch(ToolCall("screen_tap", mapOf("target" to tapTarget)))
            }

            // Screen input: "<matn> deb yoz", "write <matn>"
            val inputUz = Regex("^[\"']?(.+?)[\"']?\\s+(?:deb\\s+)?(?:yoz|yozing|kirit|kiriting)$").find(q)
            val inputPrefix = Regex("^(?:yoz|type|input|enter|напиши|введи)\\s+(.+)$").find(q)
            val inputVal = (inputUz?.groupValues?.getOrNull(1) ?: inputPrefix?.groupValues?.getOrNull(1))?.trim()
            if (!inputVal.isNullOrBlank() && !q.contains("kod") && !q.contains("insho") && !q.contains("she'r")) {
                return FastCommandMatch(ToolCall("screen_input", mapOf("text" to inputVal)))
            }

            // Screen scroll
            if (q == "pastga tush" || q == "pastga aylantir" || q == "scroll down" || q == "вниз") {
                return FastCommandMatch(ToolCall("screen_scroll", mapOf("direction" to "down")))
            }
            if (q == "yuqoriga chiq" || q == "tepaga chiq" || q == "scroll up" || q == "вверх") {
                return FastCommandMatch(ToolCall("screen_scroll", mapOf("direction" to "up")))
            }

            // Screen global navigation
            if (q == "orqaga qayt" || q == "go back" || q == "назад") {
                return FastCommandMatch(ToolCall("screen_nav", mapOf("action" to "back")))
            }
            if (q == "bosh ekranga qayt" || q == "uyga qayt" || q == "go home" || q == "домой") {
                return FastCommandMatch(ToolCall("screen_nav", mapOf("action" to "home")))
            }
        }

        // 4. Google account page
        if ((q.contains("google") && (q.contains("akkaunt") || q.contains("akaunt") || q.contains("account"))) &&
            hasOpenVerb
        ) {
            return FastCommandMatch(ToolCall("google_account"))
        }

        // 5. Device control: flashlight
        if (q.contains("fonarik") || q.contains("flashlight") || q.contains("фонарик") || q.contains("fener")) {
            val off = q.contains("o'ch") || q.contains("ochir") || q.contains("off") || q.contains("выкл") || q.contains("o‘ch")
            return FastCommandMatch(ToolCall("flashlight", mapOf("state" to if (off) "off" else "on")))
        }

        // 6. Airplane mode settings
        if (q.contains("havo rejimi") || q.contains("airplane") || q.contains("самолет") || q.contains("самолёт")) {
            return FastCommandMatch(ToolCall("airplane_mode"))
        }

        // 7. Hotspot settings
        if (q.contains("hotspot") || q.contains("internet ulashish") || q.contains("точка доступа") || q.contains("modem")) {
            return FastCommandMatch(ToolCall("hotspot"))
        }

        return null
    }
}
