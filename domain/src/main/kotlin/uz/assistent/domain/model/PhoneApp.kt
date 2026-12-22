package uz.assistent.domain.model

import kotlinx.serialization.Serializable

enum class PhoneAppCategory {
    MESSAGING,
    MEDIA,
    PRODUCTIVITY,
    MAPS_TRAVEL,
    SYSTEM,
    OTHER,
}

enum class PhoneAppActionKind(val wireName: String) {
    OPEN("open"),
    MESSAGE("message"),
    SEARCH("search"),
    NAVIGATE("navigate"),
    CALL("call"),
    SMS("sms"),
    EMAIL("email"),
    CALENDAR("calendar"),
    SHARE("share"),
    SETTINGS("settings");

    companion object {
        fun fromWire(value: String): PhoneAppActionKind {
            val clean = value.trim().lowercase()
            return when (clean) {
                "open", "launch", "ochish" -> OPEN
                "message", "msg", "chat", "send", "xabar", "yozish" -> MESSAGE
                "search", "find", "play", "qidirish", "qidiruv" -> SEARCH
                "navigate", "route", "map", "maps", "yo'nalish", "manzil" -> NAVIGATE
                "call", "dial", "qo'ng'iroq", "tel" -> CALL
                "sms", "text" -> SMS
                "email", "mail", "pochta" -> EMAIL
                "calendar", "event", "meeting", "tadbir", "taqvim" -> CALENDAR
                "share", "ulashish" -> SHARE
                "settings", "config", "sozlamalar" -> SETTINGS
                else -> entries.firstOrNull { it.wireName == clean } ?: OPEN
            }
        }
    }
}

data class InstalledPhoneApp(
    val packageName: String,
    val label: String,
    val category: PhoneAppCategory,
    val supportedActions: List<PhoneAppActionKind>,
    val isConnected: Boolean = false,
)

@Serializable
data class PhoneAppActionPayload(
    val packageName: String = "",
    val appLabel: String = "",
    val action: String = PhoneAppActionKind.OPEN.wireName,
    val target: String = "",
    val text: String = "",
    val title: String = "",
)

object PhoneAppCatalog {

    fun classify(packageName: String, label: String): Pair<PhoneAppCategory, List<PhoneAppActionKind>> {
        val p = packageName.lowercase()
        val l = label.lowercase()
        return when {
            p.contains("telegram") || p.contains("nekogram") || p.contains("plusmessenger") || l.contains("telegram") ->
                PhoneAppCategory.MESSAGING to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.MESSAGE,
                    PhoneAppActionKind.SEARCH,
                    PhoneAppActionKind.SHARE,
                )

            p.contains("whatsapp") || l.contains("whatsapp") ->
                PhoneAppCategory.MESSAGING to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.MESSAGE,
                    PhoneAppActionKind.CALL,
                    PhoneAppActionKind.SHARE,
                )

            p.contains("instagram") || l.contains("instagram") ->
                PhoneAppCategory.MESSAGING to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.SHARE,
                )

            p == "com.google.android.gm" || p.contains("mail") || l.contains("gmail") || l.contains("mail") || l.contains("pochta") ->
                PhoneAppCategory.PRODUCTIVITY to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.EMAIL,
                    PhoneAppActionKind.SHARE,
                )

            p.contains("dialer") || p.contains("telecom") || p == "com.android.phone" ||
                l == "phone" || l.contains("telefon") || l.contains("звонил") ->
                PhoneAppCategory.SYSTEM to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.CALL,
                    PhoneAppActionKind.SHARE,
                )

            p.contains("messaging") || p.contains("mms") || p.contains("apps.messaging") ||
                l == "messages" || l.contains("xabarlar") || l.contains("сообщения") ->
                PhoneAppCategory.MESSAGING to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.SMS,
                    PhoneAppActionKind.SHARE,
                )

            p.contains("apps.maps") || p.contains("yandexmaps") || p.contains("yandexnavi") ||
                p.contains("waze") || p.contains("osmand") || p.contains("2gis") ||
                l.contains("maps") || l.contains("xarita") || l.contains("карты") || l.contains("navigator") ->
                PhoneAppCategory.MAPS_TRAVEL to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.NAVIGATE,
                    PhoneAppActionKind.SEARCH,
                    PhoneAppActionKind.SHARE,
                )

            p.contains("youtube") || l.contains("youtube") ->
                PhoneAppCategory.MEDIA to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.SEARCH,
                    PhoneAppActionKind.SHARE,
                )

            p.contains("spotify") || p.contains("music") || l.contains("spotify") || l.contains("music") || l.contains("musiqa") ->
                PhoneAppCategory.MEDIA to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.SEARCH,
                    PhoneAppActionKind.SHARE,
                )

            p.contains("chrome") || p.contains("browser") || p.contains("firefox") || p.contains("opera") ||
                l.contains("chrome") || l.contains("browser") || l.contains("brauzer") ->
                PhoneAppCategory.PRODUCTIVITY to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.SEARCH,
                    PhoneAppActionKind.SHARE,
                )

            p.contains("calendar") || l.contains("calendar") || l.contains("taqvim") || l.contains("календар") ->
                PhoneAppCategory.PRODUCTIVITY to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.CALENDAR,
                    PhoneAppActionKind.SHARE,
                )

            p == "com.android.settings" || p.endsWith(".settings") ||
                l == "settings" || l.contains("sozlama") || l.contains("настройк") ->
                PhoneAppCategory.SYSTEM to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.SETTINGS,
                    PhoneAppActionKind.SHARE,
                )

            p.contains("clock") || p.contains("alarm") || l.contains("clock") || l.contains("soat") || l.contains("часы") ->
                PhoneAppCategory.SYSTEM to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.SHARE,
                )

            p.contains("keep") || p.contains("notes") || p.contains("notion") || p.contains("todo") || p.contains("obsidian") ->
                PhoneAppCategory.PRODUCTIVITY to listOf(
                    PhoneAppActionKind.OPEN,
                    PhoneAppActionKind.SHARE,
                )

            else -> PhoneAppCategory.OTHER to listOf(
                PhoneAppActionKind.OPEN,
                PhoneAppActionKind.SHARE,
            )
        }
    }

    fun matchScore(app: InstalledPhoneApp, rawQuery: String): Int {
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) return 0
        val label = app.label.lowercase()
        val pkg = app.packageName.lowercase()

        var score = when {
            pkg == q || label == q -> 100
            label.startsWith(q) -> 85
            label.contains(q) -> 70
            pkg.contains(q) -> 60
            else -> 0
        }

        if (score == 0) {
            val aliasHit = when {
                (q.contains("telefon") || q.contains("qo'ng'iroq") || q.contains("call") || q.contains("звон")) &&
                    PhoneAppActionKind.CALL in app.supportedActions -> 55
                (q.contains("sms") || q.contains("xabar")) &&
                    PhoneAppActionKind.SMS in app.supportedActions -> 55
                (q.contains("pochta") || q.contains("mail")) &&
                    PhoneAppActionKind.EMAIL in app.supportedActions -> 55
                (q.contains("xarita") || q.contains("map") || q.contains("manzil") || q.contains("карт")) &&
                    app.category == PhoneAppCategory.MAPS_TRAVEL -> 55
                (q.contains("taqvim") || q.contains("kalendar") || q.contains("calendar")) &&
                    PhoneAppActionKind.CALENDAR in app.supportedActions -> 55
                (q.contains("sozlama") || q.contains("setting") || q.contains("настрой")) &&
                    PhoneAppActionKind.SETTINGS in app.supportedActions -> 55
                (q.contains("brauzer") || q.contains("browser")) &&
                    app.packageName.lowercase().let { it.contains("chrome") || it.contains("browser") || it.contains("firefox") } -> 50
                else -> 0
            }
            score = aliasHit
        }

        if (score > 0 && app.isConnected) {
            score += 25
        }
        return score
    }
}
