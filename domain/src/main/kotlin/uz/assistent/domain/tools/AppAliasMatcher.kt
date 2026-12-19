package uz.assistent.domain.tools

import kotlin.math.abs
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.ai.ToolResult
import uz.assistent.domain.model.InstalledPhoneApp
import uz.assistent.domain.model.PhoneAppCatalog

data class AppAliasEntry(
    val packageName: String,
    val displayName: String,
    val aliases: List<String>,
)

/**
 * Ilovalarni o'zbek, rus va ingliz nomlari hamda imlo xatolariga bardoshli (fuzzy)
 * tarzda qidirish va Play Market havolasini taklif qilish uchun jadval.
 */
object AppAliasMatcher {

    val DEFAULT_ALIASES: List<AppAliasEntry> = listOf(
        AppAliasEntry(
            packageName = "org.telegram.messenger",
            displayName = "Telegram",
            aliases = listOf("telegram", "telegramm", "tele gram", "telegrm", "tg", "телеграм", "телеграмм", "тг", "telegramx"),
        ),
        AppAliasEntry(
            packageName = "com.instagram.android",
            displayName = "Instagram",
            aliases = listOf("instagram", "insta", "instagrm", "inst", "инстаграм", "инста", "инст"),
        ),
        AppAliasEntry(
            packageName = "com.google.android.youtube",
            displayName = "YouTube",
            aliases = listOf("youtube", "youtub", "utube", "yt", "ютуб", "ютьюб", "ютюб", "yutub", "yutyub"),
        ),
        AppAliasEntry(
            packageName = "com.whatsapp",
            displayName = "WhatsApp",
            aliases = listOf("whatsapp", "whatsap", "watsap", "wa", "вотсап", "ватсап", "вацап", "vatsap"),
        ),
        AppAliasEntry(
            packageName = "com.google.android.gm",
            displayName = "Gmail",
            aliases = listOf("gmail", "gmal", "email", "mail", "pochta", "гмейл", "почта", "емейл"),
        ),
        AppAliasEntry(
            packageName = "com.android.chrome",
            displayName = "Chrome",
            aliases = listOf("chrome", "chrom", "brauzer", "browser", "хром", "браузер"),
        ),
        AppAliasEntry(
            packageName = "com.google.android.apps.maps",
            displayName = "Google Maps",
            aliases = listOf("maps", "google maps", "xarita", "xaritalar", "карты", "гугл карты", "navigator"),
        ),
        AppAliasEntry(
            packageName = "ru.yandex.yandexmaps",
            displayName = "Yandex Maps",
            aliases = listOf("yandex maps", "yandex", "yandeks", "яндекс карты", "яндекс", "yandex xarita"),
        ),
        AppAliasEntry(
            packageName = "com.android.settings",
            displayName = "Settings",
            aliases = listOf("settings", "setting", "sozlama", "sozlamalar", "настройки", "настройка"),
        ),
        AppAliasEntry(
            packageName = "com.spotify.music",
            displayName = "Spotify",
            aliases = listOf("spotify", "spotifi", "спотифай", "musiqa"),
        ),
        AppAliasEntry(
            packageName = "com.google.android.calendar",
            displayName = "Calendar",
            aliases = listOf("calendar", "kalendar", "taqvim", "календарь"),
        ),
    )

    fun defaultAliasMap(): Map<String, List<String>> =
        DEFAULT_ALIASES.associate { it.packageName.lowercase() to it.aliases }

    fun normalize(raw: String): String = raw
        .trim()
        .lowercase()
        .replace(Regex("['`’]"), "")
        .replace(Regex("[^\\p{L}\\p{N}\\s.]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun collapse(raw: String): String = normalize(raw).replace(" ", "").replace(".", "")

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost,
                )
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        return prev[b.length]
    }

    fun fuzzyScore(
        app: InstalledPhoneApp,
        rawQuery: String,
        aliasMap: Map<String, List<String>> = defaultAliasMap(),
    ): Int {
        val q = normalize(rawQuery)
        if (q.isEmpty()) return 0
        val qCompact = collapse(rawQuery)
        val label = normalize(app.label)
        val labelCompact = collapse(app.label)
        val pkg = app.packageName.lowercase()

        val aliasesForApp = buildList {
            aliasMap[pkg]?.let { addAll(it) }
            aliasMap.forEach { (aliasPkg, words) ->
                val token = aliasPkg.substringAfterLast('.')
                if (token.length >= 4 && pkg.contains(token) && words !in listOf(aliasMap[pkg])) {
                    addAll(words)
                }
            }
        }.map { normalize(it) }.distinct()

        var score = when {
            pkg == q || label == q -> 100
            aliasesForApp.any { it == q || collapse(it) == qCompact } -> 95
            label.startsWith(q) || aliasesForApp.any { it.startsWith(q) } -> 85
            qCompact.length >= 3 && (labelCompact == qCompact || aliasesForApp.any { collapse(it) == qCompact }) -> 84
            label.contains(q) -> 72
            aliasesForApp.any { it.length >= 3 && (it.contains(q) || (q.length >= 4 && q.contains(it))) } -> 70
            pkg.contains(q) -> 62
            else -> 0
        }

        if (score == 0 && qCompact.length >= 3) {
            val targets = (listOf(labelCompact) + aliasesForApp.map { collapse(it) }).filter { it.length >= 3 }.distinct()
            val bestDist = targets.minOfOrNull { target ->
                val maxAllowed = when {
                    maxOf(target.length, qCompact.length) <= 4 -> 1
                    maxOf(target.length, qCompact.length) <= 8 -> 2
                    else -> 3
                }
                val dist = levenshtein(qCompact, target)
                if (dist <= maxAllowed && abs(target.length - qCompact.length) <= maxAllowed) dist else 99
            } ?: 99
            score = when (bestDist) {
                0 -> 84
                1 -> 74
                2 -> 64
                3 -> 56
                else -> 0
            }
        }

        val catalogScore = PhoneAppCatalog.matchScore(app, rawQuery)
        if (catalogScore > score) score = catalogScore

        if (score > 0 && app.isConnected) {
            score += 10
        }
        return score
    }

    fun findCandidates(
        apps: List<InstalledPhoneApp>,
        rawQuery: String,
        aliasMap: Map<String, List<String>> = defaultAliasMap(),
        minScore: Int = 55,
    ): List<Pair<InstalledPhoneApp, Int>> = apps
        .map { it to fuzzyScore(it, rawQuery, aliasMap) }
        .filter { it.second >= minScore }
        .sortedWith(compareByDescending<Pair<InstalledPhoneApp, Int>> { it.second }.thenBy { it.first.label.lowercase() })

    fun isAmbiguous(candidates: List<Pair<InstalledPhoneApp, Int>>): Boolean {
        if (candidates.size < 2) return false
        val first = candidates[0]
        val second = candidates[1]
        if (first.first.packageName == second.first.packageName) return false
        return first.second < 105 && (first.second - second.second) <= 12
    }

    fun knownPackageForQuery(
        rawQuery: String,
        aliasMap: Map<String, List<String>> = defaultAliasMap(),
    ): String? {
        val q = collapse(rawQuery)
        if (q.isEmpty()) return null
        return aliasMap.entries.firstOrNull { (pkg, aliases) ->
            collapse(pkg) == q || aliases.any { collapse(it) == q || levenshtein(q, collapse(it)) <= 1 }
        }?.key
    }

    fun playStoreSuggestionUrl(rawQuery: String, knownPackage: String? = knownPackageForQuery(rawQuery)): String {
        val pkg = knownPackage?.trim().orEmpty()
        return if (pkg.contains('.')) {
            "https://play.google.com/store/apps/details?id=$pkg"
        } else {
            "https://play.google.com/store/search?q=${rawQuery.trim().replace(" ", "%20")}&c=apps"
        }
    }
}

/**
 * Mavjud open_app vositasini buzmasdan aqlli fuzzy qidiruv, bir nechta natijada
 * foydalanuvchidan so'rash va o'rnatilmagan ilova uchun Play Market taklifini qo'shadi.
 */
class SmartOpenAppTool(
    private val phoneAppsGateway: PhoneAppsGateway,
    private val blockedPackages: Set<String> = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
) : AgentTool {
    override val name = "open_app"
    override val description = "Telefondagi o'rnatilgan ilovani (o'zbek, rus, ingliz nomlari va imlo xatolari bilan) aqlli qidirib ochish"
    override val parametersHint = "{\"app\": \"Telegram\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val raw = (args["app"] ?: args["name"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (raw.isBlank()) {
            return ToolResult("Ochish uchun ilova nomini kiriting.", "", "Xato")
        }

        val knownPkg = AppAliasMatcher.knownPackageForQuery(raw)
        if (BlockedAppsPolicy.isBlockedAppQuery(raw, knownPkg, blockedPackages)) {
            val target = knownPkg ?: raw
            return ToolResult(
                output = BlockedAppsPolicy.BLOCKED_MESSAGE_UZ,
                displayInput = target,
                displayOutput = "Bloklangan",
                actionType = BlockedAppsPolicy.ACTION_TYPE_BLOCKED,
                actionPayload = target,
            )
        }

        val installed = runCatching { phoneAppsGateway.listInstalledApps() }.getOrDefault(emptyList())
        val candidates = AppAliasMatcher.findCandidates(installed, raw)

        if (candidates.isEmpty()) {
            val storeUrl = AppAliasMatcher.playStoreSuggestionUrl(raw, knownPkg)
            return ToolResult(
                output = "'$raw' ilovasi telefonda o'rnatilmagan. Play Market sahifasini ochishni xohlaysizmi? $storeUrl",
                displayInput = raw,
                displayOutput = "O'rnatilmagan",
            )
        }

        if (AppAliasMatcher.isAmbiguous(candidates)) {
            val top = candidates.take(5)
            val listText = top.mapIndexed { idx, (app, _) ->
                "${idx + 1}. ${app.label} (${app.packageName})"
            }.joinToString("\n")
            return ToolResult(
                output = "'$raw' bo'yicha bir nechta ilova topildi:\n$listText\nFoydalanuvchidan qaysi birini ochish kerakligini so'ra.",
                displayInput = raw,
                displayOutput = "${top.size} ta mos ilova — qaysi biri?",
            )
        }

        val picked = candidates.first().first
        if (BlockedAppsPolicy.isBlockedPackage(picked.packageName, blockedPackages)) {
            return ToolResult(
                output = BlockedAppsPolicy.BLOCKED_MESSAGE_UZ,
                displayInput = picked.packageName,
                displayOutput = "Bloklangan",
                actionType = BlockedAppsPolicy.ACTION_TYPE_BLOCKED,
                actionPayload = picked.packageName,
            )
        }

        return ToolResult(
            output = "Ilova ochilmoqda: ${picked.label} (${picked.packageName})",
            displayInput = picked.label,
            displayOutput = picked.packageName,
            actionType = "OPEN_APP",
            actionPayload = picked.packageName,
        )
    }
}
