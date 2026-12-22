package uz.assistent.domain.tools

import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.ToolResult

data class BlockedAppEntry(
    val packageName: String,
    val label: String,
    val keywords: List<String> = emptyList(),
)

/**
 * Bank va to'lov ilovalarini xavfsizlik uchun bloklash siyosati.
 * Mavjud AgentToolRegistry va DangerousActionPolicy ni o'zgartirmasdan ishlatiladi.
 */
object BlockedAppsPolicy {
    const val BLOCKED_MESSAGE_UZ = "Bu ilova xavfsizlik uchun bloklangan."
    const val ACTION_TYPE_BLOCKED = "BLOCKED_APP"

    val GUARDED_TOOL_NAMES: Set<String> = setOf(
        "open_app",
        "run_app_action",
        "open_url",
        "fetch_url",
        "screen_navigate",
        "screen_tap",
        "screen_type",
    )

    val BLOCKED_PAYMENT_DOMAINS: Set<String> = setOf(
        "click.uz",
        "payme.uz",
        "paycom.uz",
        "uzumbank.uz",
        "apelsin.uz",
        "paynet.uz",
        "uzcard.uz",
        "humocard.uz",
        "anorbank.uz",
        "kapitalbank.uz",
        "tbcbank.uz",
        "hamkorbank.uz",
        "ipotekabank.uz",
        "agrobank.uz",
        "xazna.uz",
        "sqb.uz",
        "asakabank.uz",
        "zoomrad.uz",
        "nbu.uz",
        "ipakyulibank.uz",
        "tengebank.uz",
    )

    val DEFAULT_BLOCKED_APPS: List<BlockedAppEntry> = listOf(
        BlockedAppEntry("air.com.ssdsoftwaresolutions.clickuz", "Click Up", listOf("click", "clickup", "click uz")),
        BlockedAppEntry("uz.dida.payme", "Payme", listOf("payme")),
        BlockedAppEntry("uz.uzum.app", "Uzum", listOf("uzum")),
        BlockedAppEntry("uz.uzum.bank", "Uzum Bank", listOf("uzum bank", "uzumbank", "apelsin")),
        BlockedAppEntry("uz.paynet.android", "Paynet", listOf("paynet")),
        BlockedAppEntry("uz.paynet.app", "Paynet Mobile", listOf("paynet")),
        BlockedAppEntry("uz.uzcard.mobile", "Uzcard", listOf("uzcard")),
        BlockedAppEntry("uz.humo.app", "Humo", listOf("humo", "humocard")),
        BlockedAppEntry("uz.kapitalbank.app", "Kapitalbank", listOf("kapitalbank", "kapital bank")),
        BlockedAppEntry("uz.anorbank.app", "Anorbank", listOf("anorbank", "anor bank")),
        BlockedAppEntry("uz.tbc.mobile", "TBC UZ", listOf("tbc", "tbc uz")),
        BlockedAppEntry("uz.hamkorbank.mobile", "Hamkorbank", listOf("hamkorbank", "hamkor bank")),
        BlockedAppEntry("uz.ipotekabank.mobile", "Ipotekabank", listOf("ipotekabank", "ipoteka bank")),
        BlockedAppEntry("uz.agrobank.mobile", "Agrobank", listOf("agrobank", "agro bank")),
        BlockedAppEntry("uz.xb.mobile", "Xalq banki", listOf("xalq bank", "xazna")),
        BlockedAppEntry("uz.sqb.mobile", "SQB Mobile (Joyda)", listOf("sqb", "joyda")),
        BlockedAppEntry("uz.asakabank.mobile", "Asakabank", listOf("asakabank", "asaka bank")),
        BlockedAppEntry("uz.ofb.mobile", "Orient Finans Bank", listOf("ofb", "orient finans")),
        BlockedAppEntry("uz.aloqabank.zoomrad", "Zoomrad (Aloqabank)", listOf("zoomrad", "aloqabank")),
        BlockedAppEntry("uz.nbu.milliy", "Milliy (NBU)", listOf("milliy", "nbu")),
        BlockedAppEntry("uz.ipakyulibank.mobile", "Ipak Yo'li Bank", listOf("ipak yuli", "ipak yo'li", "ipakyuli")),
        BlockedAppEntry("uz.tengebank.app", "Tenge Bank", listOf("tengebank", "tenge bank")),
        BlockedAppEntry("uz.brb.mobile", "BRB", listOf("brb", "biznesni rivojlantirish banki")),
        BlockedAppEntry("com.paypal.android.p2pmobile", "PayPal", listOf("paypal")),
        BlockedAppEntry("com.google.android.apps.walletnfcrel", "Google Wallet", listOf("google wallet", "gpay")),
    )

    val DEFAULT_BLOCKED_PACKAGES: Set<String> = DEFAULT_BLOCKED_APPS.map { it.packageName }.toSet()

    private val defaultByPackage: Map<String, BlockedAppEntry> =
        DEFAULT_BLOCKED_APPS.associateBy { it.packageName.lowercase() }

    fun displayLabel(packageName: String): String =
        defaultByPackage[packageName.trim().lowercase()]?.label ?: packageName.trim()

    fun isBlockedPackage(packageName: String, blockedPackages: Set<String>): Boolean {
        val clean = packageName.trim()
        if (clean.isEmpty() || blockedPackages.isEmpty()) return false
        return blockedPackages.any { it.trim().equals(clean, ignoreCase = true) }
    }

    fun isBlockedAppQuery(
        query: String,
        resolvedPackage: String?,
        blockedPackages: Set<String>,
    ): Boolean {
        if (blockedPackages.isEmpty()) return false
        if (!resolvedPackage.isNullOrBlank()) {
            return isBlockedPackage(resolvedPackage, blockedPackages)
        }
        val q = query.trim().lowercase()
        if (q.isEmpty()) return false
        if (isBlockedPackage(q, blockedPackages)) return true
        return blockedPackages.any { pkg ->
            val cleanPkg = pkg.trim().lowercase()
            if (cleanPkg.isEmpty()) return@any false
            val entry = defaultByPackage[cleanPkg]
            if (entry != null) {
                matchesToken(q, entry.label.lowercase()) ||
                    entry.keywords.any { matchesToken(q, it) }
            } else {
                q == cleanPkg || (!cleanPkg.contains('.') && matchesToken(q, cleanPkg))
            }
        }
    }

    fun isBlockedTapTarget(
        target: String,
        blockedPackages: Set<String>,
    ): Boolean {
        val clean = target.trim().lowercase()
        if (clean.isEmpty() || clean.startsWith("#") || blockedPackages.isEmpty()) return false
        if (isBlockedPackage(clean, blockedPackages)) return true
        return blockedPackages.any { pkg ->
            val cleanPkg = pkg.trim().lowercase()
            val entry = defaultByPackage[cleanPkg]
            if (entry != null) {
                clean == entry.label.lowercase() || entry.keywords.any { clean == it }
            } else {
                clean == cleanPkg
            }
        }
    }

    fun isBlockedPaymentUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim().lowercase()
        if (trimmed.isEmpty()) return false
        val withoutScheme = trimmed
            .substringAfter("://", trimmed)
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
            .removePrefix("www.")
        if (withoutScheme.isEmpty()) return false
        return BLOCKED_PAYMENT_DOMAINS.any { domain ->
            withoutScheme == domain || withoutScheme.endsWith(".$domain")
        }
    }

    private fun matchesToken(text: String, token: String): Boolean {
        if (token.isBlank()) return false
        return if (token.length <= 4 && token.all { it.isLetterOrDigit() }) {
            Regex("(^|[^\\p{L}\\p{N}])${Regex.escape(token)}([^\\p{L}\\p{N}]|$)").containsMatchIn(text)
        } else {
            text.contains(token)
        }
    }
}

/**
 * AccessibilityService uchun joriy bloklangan paketlarning engil xotira nusxasi.
 */
object BlockedAppsRuntimeGuard {
    @Volatile
    var blockedPackages: Set<String> = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES
}

/**
 * open_app, run_app_action, screen_navigate, screen_tap, screen_type vositalarini
 * bloklangan bank/to'lov ilovalaridan himoyalaydigan o'rovchi (decorator).
 */
class BlockedAppGuardedTool(
    private val delegate: AgentTool,
    private val blockedPackages: Set<String>,
    private val resolvePackage: suspend (String) -> String?,
    private val activePackageProvider: () -> String?,
) : AgentTool {
    override val name: String get() = delegate.name
    override val description: String get() = delegate.description
    override val parametersHint: String get() = delegate.parametersHint

    override suspend fun execute(args: Map<String, String>): ToolResult {
        val blockedTarget = findBlockedTarget(args)
        if (blockedTarget != null) {
            return ToolResult(
                output = BlockedAppsPolicy.BLOCKED_MESSAGE_UZ,
                displayInput = blockedTarget,
                displayOutput = "Bloklangan",
                actionType = BlockedAppsPolicy.ACTION_TYPE_BLOCKED,
                actionPayload = blockedTarget,
            )
        }
        return delegate.execute(args)
    }

    private suspend fun findBlockedTarget(args: Map<String, String>): String? = when (delegate.name) {
        "open_app", "run_app_action" -> {
            val query = (args["app"] ?: args["name"] ?: args.values.firstOrNull().orEmpty()).trim()
            val urlHint = (args["target"] ?: args["text"] ?: "").trim()
            val resolvedPkg = if (query.isNotBlank()) resolvePackage(query) else null
            when {
                BlockedAppsPolicy.isBlockedAppQuery(query, resolvedPkg, blockedPackages) ->
                    resolvedPkg?.takeIf { it.isNotBlank() } ?: query
                BlockedAppsPolicy.isBlockedPaymentUrl(urlHint) -> urlHint
                else -> null
            }
        }
        "open_url", "fetch_url" -> {
            val url = (args["url"] ?: args.values.firstOrNull().orEmpty()).trim()
            if (BlockedAppsPolicy.isBlockedPaymentUrl(url)) url else null
        }
        "screen_navigate", "screen_type" -> {
            val activePkg = activePackageProvider().orEmpty().trim()
            if (activePkg.isNotBlank() && BlockedAppsPolicy.isBlockedPackage(activePkg, blockedPackages)) {
                activePkg
            } else {
                null
            }
        }
        "screen_tap" -> {
            val activePkg = activePackageProvider().orEmpty().trim()
            if (activePkg.isNotBlank() && BlockedAppsPolicy.isBlockedPackage(activePkg, blockedPackages)) {
                activePkg
            } else {
                val target = (args["target"] ?: args["label"] ?: args["text"] ?: args.values.firstOrNull().orEmpty()).trim()
                if (BlockedAppsPolicy.isBlockedTapTarget(target, blockedPackages)) {
                    target
                } else {
                    null
                }
            }
        }
        else -> null
    }
}

fun AgentTool.guardBlockedApps(
    blockedPackages: Set<String>,
    resolvePackage: suspend (String) -> String?,
    activePackageProvider: () -> String?,
): AgentTool = if (name in BlockedAppsPolicy.GUARDED_TOOL_NAMES) {
    BlockedAppGuardedTool(
        delegate = this,
        blockedPackages = blockedPackages,
        resolvePackage = resolvePackage,
        activePackageProvider = activePackageProvider,
    )
} else {
    this
}
