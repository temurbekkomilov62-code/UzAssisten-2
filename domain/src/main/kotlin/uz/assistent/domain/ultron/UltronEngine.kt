package uz.assistent.domain.ultron

import uz.assistent.domain.ai.ScreenNodeInfo
import uz.assistent.domain.ai.ScreenSnapshot
import uz.assistent.domain.tools.BlockedAppsPolicy

/**
 * Ultron avtonom ekran agenti uchun tuzilgan harakat turlari.
 */
enum class UltronActionType {
    TAP_NODE,
    TAP_COORDS,
    TYPE_TEXT,
    SCROLL,
    BACK,
    HOME,
    WAIT,
    REQUEST_CONFIRM,
    ABORT_SENSITIVE,
}

data class UltronAction(
    val type: UltronActionType,
    val target: String = "",
    val text: String = "",
    val submit: Boolean = false,
    val x: Float? = null,
    val y: Float? = null,
    val forward: Boolean = true,
    val reason: String = "",
    val confidence: Float = 1.0f,
)

data class ScreenRiskAssessment(
    val isBlockedApp: Boolean,
    val isSensitiveScreen: Boolean,
    val matchedSignals: List<String> = emptyList(),
    val requireHumanApproval: Boolean = isBlockedApp || isSensitiveScreen,
)

/**
 * OTP, SMS kod, CVV, karta raqami, PIN/parol va to'lov tasdiqlash ekranlarini
 * aniqlab, skrinshot yoki avto-bosishdan himoya qiluvchi qalqon (UZ/RU/EN).
 */
object UltronSafetyShield {
    private val sensitivePatterns: List<Pair<String, Regex>> = listOf(
        "otp_code" to Regex(
            "\\b(otp|2fa|verification\\s+code|security\\s+code|one[-\\s]?time\\s+(code|password)|sms\\s*kod|tasdiqlash\\s+kodi|bir\\s+martalik\\s+kod|код\\s+подтверждения|одноразовый\\s+код|смс[-\\s]?код)\\b",
            RegexOption.IGNORE_CASE,
        ),
        "card_secret" to Regex(
            "\\b(cvv2?|cvc2?|card\\s+number|expiry\\s+date|expiration|karta\\s+raqam\\w*|amal\\s+qilish\\s+muddati|номер\\s+карты|срок\\s+действия)\\b",
            RegexOption.IGNORE_CASE,
        ),
        "pin_password" to Regex(
            "\\b(pin[-\\s]?code|enter\\s+pin|passcode|password|pin[-\\s]?kod|parol\\w*|введите\\s+пин|пин[-\\s]?код|пароль)\\b",
            RegexOption.IGNORE_CASE,
        ),
        "payment_confirm" to Regex(
            "\\b(confirm\\s+payment|transfer\\s+money|pul\\s+o['’`]?tkaz\\w*|to['’`]?lovni\\s+tasdiqla\\w*|tolovni\\s+tasdiqla\\w*|подтвердить\\s+оплату|перевод\\s+средств)\\b",
            RegexOption.IGNORE_CASE,
        ),
        "card_number_pattern" to Regex("\\b(?:\\d{4}[\\s-]){3}\\d{4}\\b"),
    )

    fun inspect(
        snapshot: ScreenSnapshot,
        blockedPackages: Set<String> = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
    ): ScreenRiskAssessment {
        val signals = mutableListOf<String>()
        val isBlocked = snapshot.activePackage.isNotBlank() &&
            BlockedAppsPolicy.isBlockedPackage(snapshot.activePackage, blockedPackages)
        if (isBlocked) {
            signals += "blocked_app:${snapshot.activePackage}"
        }

        val combinedText = snapshot.nodes.joinToString("\n") { "${it.label} ${it.viewId}" }
        sensitivePatterns.forEach { (signal, regex) ->
            if (regex.containsMatchIn(combinedText)) {
                signals += signal
            }
        }
        if (snapshot.nodes.any { it.className.contains("password", ignoreCase = true) }) {
            signals += "password_node"
        }

        val isSensitive = signals.any { !it.startsWith("blocked_app:") }
        return ScreenRiskAssessment(
            isBlockedApp = isBlocked,
            isSensitiveScreen = isSensitive,
            matchedSignals = signals.distinct(),
            requireHumanApproval = isBlocked || isSensitive,
        )
    }

    fun shouldAllowScreenshot(
        snapshot: ScreenSnapshot,
        blockedPackages: Set<String> = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
    ): Boolean {
        val assessment = inspect(snapshot, blockedPackages)
        return !assessment.isBlockedApp && !assessment.isSensitiveScreen
    }
}

data class ActionVerification(
    val changed: Boolean,
    val packageChanged: Boolean,
    val nodeCountDelta: Int,
    val summary: String,
)

/**
 * Harakatdan oldingi va keyingi ekran holatlarini solishtirib,
 * bosish/yozish/aylantirish haqiqatan ta'sir qilganini aniqlaydi.
 */
object UltronScreenVerifier {
    fun snapshotSignature(snapshot: ScreenSnapshot): String = buildString {
        append(snapshot.activePackage.trim().lowercase())
        append('|')
        append(snapshot.nodes.size)
        append('|')
        snapshot.nodes.take(60).forEach { node ->
            append(node.index)
            append(':')
            append(node.label.trim().lowercase())
            append(':')
            append(node.viewId.trim().lowercase())
            append(':')
            append(if (node.focused) 'F' else '-')
            append(if (node.clickable) 'C' else '-')
            append(if (node.editable) 'E' else '-')
            append(';')
        }
    }

    fun verifyActionEffect(
        before: ScreenSnapshot,
        after: ScreenSnapshot,
        expectedPackage: String? = null,
    ): ActionVerification {
        val packageChanged = !before.activePackage.equals(after.activePackage, ignoreCase = true)
        val sigChanged = snapshotSignature(before) != snapshotSignature(after)
        val delta = after.nodes.size - before.nodes.size
        val expectedMatched = !expectedPackage.isNullOrBlank() &&
            after.activePackage.equals(expectedPackage.trim(), ignoreCase = true)

        val summary = when {
            expectedMatched && packageChanged ->
                "Kutilgan ilova ochildi: ${after.activePackage}"
            packageChanged ->
                "Ilova o'zgardi: ${before.activePackage.ifBlank { "noma'lum" }} -> ${after.activePackage.ifBlank { "noma'lum" }}"
            sigChanged ->
                "Ekran yangilandi (elementlar farqi: ${if (delta >= 0) "+$delta" else delta})"
            else ->
                "Ekranda o'zgarish aniqlanmadi"
        }

        return ActionVerification(
            changed = packageChanged || sigChanged,
            packageChanged = packageChanged,
            nodeCountDelta = delta,
            summary = summary,
        )
    }
}

data class GroundedNode(
    val node: ScreenNodeInfo,
    val score: Int,
    val centerX: Int?,
    val centerY: Int?,
    val matchReason: String,
)

/**
 * So'rovni eng mos UI elementga bog'laydi (#index, aniq matn, viewId, bosiladigan ustuvorlik)
 * va agar koordinatalar mavjud bo'lsa markaziy (x, y) nuqtasini qaytaradi.
 */
object UltronNodeGrounder {
    fun ground(snapshot: ScreenSnapshot, query: String): GroundedNode? =
        rankCandidates(snapshot, query).firstOrNull()

    fun rankCandidates(snapshot: ScreenSnapshot, query: String): List<GroundedNode> {
        val clean = query.trim()
        if (clean.isEmpty() || snapshot.nodes.isEmpty()) return emptyList()

        if (clean.startsWith("#")) {
            val targetIdx = clean.drop(1).toIntOrNull()
            if (targetIdx != null) {
                val exact = snapshot.nodes.firstOrNull { it.index == targetIdx }
                if (exact != null) {
                    val b = exact.bounds?.takeIf { it.isValid }
                    return listOf(
                        GroundedNode(
                            node = exact,
                            score = 1_000,
                            centerX = b?.centerX,
                            centerY = b?.centerY,
                            matchReason = "exact_index",
                        ),
                    )
                }
            }
        }

        val needle = clean.lowercase()
        val needleTokens = needle.split(Regex("\\s+")).filter { it.length >= 2 }

        return snapshot.nodes.mapNotNull { node ->
            val label = node.label.trim().lowercase()
            val viewId = node.viewId.trim().lowercase()

            var baseScore = 0
            var reason = ""
            when {
                label == needle && label.isNotEmpty() -> {
                    baseScore = 100
                    reason = "exact_label"
                }
                viewId == needle && viewId.isNotEmpty() -> {
                    baseScore = 95
                    reason = "exact_view_id"
                }
                label.startsWith(needle) -> {
                    baseScore = 75
                    reason = "prefix_label"
                }
                label.contains(needle) -> {
                    baseScore = 60
                    reason = "contains_label"
                }
                viewId.contains(needle) -> {
                    baseScore = 50
                    reason = "contains_view_id"
                }
                needleTokens.isNotEmpty() -> {
                    val hay = "$label $viewId"
                    val hits = needleTokens.count { hay.contains(it) }
                    if (hits > 0) {
                        baseScore = ((hits.toFloat() / needleTokens.size) * 35f).toInt().coerceAtLeast(10)
                        reason = "token_overlap"
                    }
                }
            }

            if (baseScore == 0) return@mapNotNull null

            var score = baseScore
            if (node.clickable) score += 15
            if (node.editable) score += 15
            if (node.focused) score += 8
            val validBounds = node.bounds?.takeIf { it.isValid }
            if (validBounds != null) score += 5

            GroundedNode(
                node = node,
                score = score,
                centerX = validBounds?.centerX,
                centerY = validBounds?.centerY,
                matchReason = reason,
            )
        }.sortedWith(compareByDescending<GroundedNode> { it.score }.thenBy { it.node.index })
    }
}

/**
 * Token byudjetini tejash uchun takroriy no-interaktiv matnlarni qisqartiradi,
 * lekin bosiladigan/yoziladigan elementlar va ularning original #index raqamlarini saqlaydi.
 */
object UltronTreePruner {
    fun prune(snapshot: ScreenSnapshot, maxNodes: Int = 45): ScreenSnapshot {
        if (maxNodes <= 0 || snapshot.nodes.isEmpty()) {
            return snapshot.copy(nodes = emptyList())
        }
        val seenStaticLabels = HashSet<String>()
        val kept = ArrayList<ScreenNodeInfo>(minOf(snapshot.nodes.size, maxNodes))

        for (node in snapshot.nodes) {
            val isInteractive = node.clickable || node.editable || node.scrollable || node.focused
            if (isInteractive) {
                kept += node
            } else {
                val key = node.label.trim().lowercase()
                if (key.isNotEmpty() && seenStaticLabels.add(key)) {
                    kept += node
                }
            }
            if (kept.size >= maxNodes) break
        }
        return snapshot.copy(nodes = kept)
    }
}
