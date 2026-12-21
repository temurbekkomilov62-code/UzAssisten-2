package uz.assistent.domain.tools

/**
 * Ekran ustidagi ko'rsatkich (overlay) uchun rang/ma'no turi.
 * - [NORMAL]: oddiy tugma bosilishidan oldin (moviy/aksent rang).
 * - [DANGEROUS]: xavfli tugma (yubor, o'chir, to'lov, tasdiqlash) uchun (qizil/sariq).
 */
enum class HighlightTone {
    NORMAL,
    DANGEROUS,
}

/**
 * AccessibilityNodeInfo.getBoundsInScreen orqali olingan koordinatalarning sof Kotlin modeli.
 */
data class HighlightBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = left + width / 2
    val centerY: Int get() = top + height / 2
    val isValid: Boolean get() = width > 0 && height > 0

    /** Kvadratga yaqin kichik tugmalar uchun doira, keng elementlar uchun yumaloq to'rtburchak. */
    val preferCircle: Boolean
        get() = isValid && width <= height * 1.45f && height <= width * 1.45f

    /** Chegarani ekran o'lchamiga moslab, padding bilan kengaytiradi. */
    fun expandedAndClamped(
        paddingPx: Int,
        screenWidth: Int,
        screenHeight: Int,
    ): HighlightBounds {
        val pad = paddingPx.coerceAtLeast(0)
        val maxW = screenWidth.coerceAtLeast(1)
        val maxH = screenHeight.coerceAtLeast(1)
        val l = (left - pad).coerceIn(0, maxW - 1)
        val t = (top - pad).coerceIn(0, maxH - 1)
        val r = (right + pad).coerceIn(l + 1, maxW)
        val b = (bottom + pad).coerceIn(t + 1, maxH)
        return HighlightBounds(left = l, top = t, right = r, bottom = b)
    }

    /** Matn yorlig'i pastga sig'masa tepaga qo'yiladi. */
    fun shouldPlaceLabelAbove(screenHeight: Int, requiredLabelHeightPx: Int): Boolean =
        screenHeight > 0 && (screenHeight - bottom) < requiredLabelHeightPx

    companion object {
        fun fromRaw(left: Int, top: Int, right: Int, bottom: Int): HighlightBounds? {
            if (right <= left || bottom <= top) return null
            return HighlightBounds(left = left, top = top, right = right, bottom = bottom)
        }
    }
}

/**
 * Overlay ko'rsatkich xavfsizlik, rang va matn qoidalari.
 */
object OverlayHighlightPolicy {
    const val AUTO_HIDE_MS = 1_500L
    const val PRE_TAP_DELAY_MS = 300L
    private const val MAX_LABEL_CHARS = 28

    private val extraDangerousKeywords = listOf(
        "tasdiqla",
        "confirm",
        "to'lov",
        "tolov",
        "подтверд",
        "оплат",
    )

    fun shouldShow(
        overlayEnabled: Boolean,
        activePackage: String,
        blockedPackages: Set<String>,
        bounds: HighlightBounds?,
    ): Boolean {
        if (!overlayEnabled) return false
        if (bounds == null || !bounds.isValid) return false
        if (BlockedAppsPolicy.isBlockedPackage(activePackage, blockedPackages)) return false
        return true
    }

    fun resolveTone(labelOrTarget: String, explicitDangerous: Boolean = false): HighlightTone {
        if (explicitDangerous) return HighlightTone.DANGEROUS
        if (DangerousActionPolicy.isDangerousScreenTap(labelOrTarget)) return HighlightTone.DANGEROUS
        val lower = labelOrTarget.trim().lowercase()
        return if (extraDangerousKeywords.any { lower.contains(it) }) {
            HighlightTone.DANGEROUS
        } else {
            HighlightTone.NORMAL
        }
    }

    fun formatLabel(target: String, tone: HighlightTone): String {
        val clean = target.trim().replace(Regex("\\s+"), " ").ifBlank { "Tugma" }
        val short = if (clean.length > MAX_LABEL_CHARS) "${clean.take(MAX_LABEL_CHARS - 1)}…" else clean
        return when (tone) {
            HighlightTone.NORMAL -> "Bosilmoqda: $short"
            HighlightTone.DANGEROUS -> "Tasdiq kerak: $short"
        }
    }
}

/**
 * AccessibilityService uchun "Ekran ko'rsatkichi" sozlamasining engil xotira nusxasi.
 */
object ScreenOverlayRuntimeGuard {
    @Volatile
    var enabled: Boolean = true
}
