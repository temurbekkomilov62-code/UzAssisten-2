package uz.assistent.domain.skydive

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.assistent.domain.ai.ScreenSnapshot
import uz.assistent.domain.core.EventBus
import uz.assistent.domain.core.JarvisEventType
import uz.assistent.domain.core.SharedEventBus
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.HighlightBounds
import uz.assistent.domain.tools.HighlightTone
import uz.assistent.domain.ultron.UltronNodeGrounder
import uz.assistent.domain.ultron.UltronSafetyShield
import uz.assistent.domain.ultron.UltronScreenVerifier

/**
 * Skydive / Open-Skydive / DeskDive / DiveMakeup uslubidagi ish rejimlari:
 * - [OBSERVE_ONLY]: standart xavfsiz rejim (faqat ko'radi, tushuntiradi, yozish/bosishni bloklaydi).
 * - [ANNOTATE_GUIDE]: ekranga strelka, qadam raqami va izoh chizib ko'rsatadi (teginmaydi).
 * - [AUTOPILOT]: foydalanuvchi ruxsati bilan bosish/yozish/aylantirishni bajaradi.
 */
enum class SkydiveMode {
    OBSERVE_ONLY,
    ANNOTATE_GUIDE,
    AUTOPILOT,
}

enum class AnnotationStyle {
    HIGHLIGHT_BOX,
    CIRCLE_FOCUS,
    POINTER_ARROW,
    STEP_BADGE,
    CALLOUT_LABEL,
    DANGER_WARNING,
}

data class SkydiveAnnotation(
    val bounds: HighlightBounds,
    val label: String,
    val style: AnnotationStyle = AnnotationStyle.POINTER_ARROW,
    val tone: HighlightTone = HighlightTone.NORMAL,
    val stepNumber: Int? = null,
)

enum class SkydiveActionKind {
    READ_SCREEN,
    ANNOTATE,
    TAP,
    TYPE_TEXT,
    SCROLL,
    BACK,
    HOME,
    STOP_TAKEOVER,
    SWITCH_MODE,
    NONE,
}

data class SkydiveDecision(
    val allowed: Boolean,
    val executedAsAnnotation: Boolean = false,
    val mode: SkydiveMode,
    val reason: String,
    val suggestedAnnotation: SkydiveAnnotation? = null,
)

/**
 * Foydalanuvchi istalgan payt ekranga teginsa yoki "to'xta/stop" desa,
 * agent harakatlarini darhol to'xtatuvchi (instant human takeover) himoya.
 */
class SkydiveTakeoverGuard(
    private val eventBus: EventBus = SharedEventBus.instance,
    private val agentGraceWindowMs: Long = 900L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val _takeoverActive = MutableStateFlow(false)
    val takeoverActive: StateFlow<Boolean> = _takeoverActive.asStateFlow()

    private val _lastInterruptReason = MutableStateFlow("")
    val lastInterruptReason: StateFlow<String> = _lastInterruptReason.asStateFlow()

    private val agentActingFlag = AtomicBoolean(false)
    private val agentGraceUntilMs = AtomicLong(0L)
    private val cancelEpoch = AtomicLong(0L)
    private val lastUserEventMs = AtomicLong(0L)

    fun currentEpoch(): Long = cancelEpoch.get()

    fun beginAgentAction() {
        agentActingFlag.set(true)
        agentGraceUntilMs.set(clockMs() + agentGraceWindowMs)
    }

    fun endAgentAction() {
        agentActingFlag.set(false)
        agentGraceUntilMs.set(clockMs() + agentGraceWindowMs)
    }

    fun isInsideAgentAction(): Boolean =
        agentActingFlag.get() || clockMs() <= agentGraceUntilMs.get()

    /**
     * Tashqi (foydalanuvchi) ekran bosishi yoki aylantirishi kelganda chaqiriladi.
     * Agar bu agentning o'z harakati bo'lmasa, darhol takeover yoqiladi.
     */
    fun onUserInteraction(reason: String = "user_touch"): Boolean {
        if (isInsideAgentAction()) return false
        lastUserEventMs.set(clockMs())
        triggerTakeover(reason)
        return true
    }

    fun onVoiceBargeIn(utterance: String): Boolean {
        if (!isStopCommand(utterance)) return false
        triggerTakeover("voice_barge_in")
        return true
    }

    fun triggerTakeover(reason: String) {
        cancelEpoch.incrementAndGet()
        _lastInterruptReason.value = reason
        _takeoverActive.value = true
        eventBus.publish(
            JarvisEventType.CUSTOM,
            source = "skydive_takeover",
            payload = mapOf(
                "event" to "takeover_triggered",
                "reason" to reason,
                "epoch" to cancelEpoch.get().toString(),
            ),
        )
    }

    fun resumeControl() {
        _takeoverActive.value = false
        _lastInterruptReason.value = ""
        eventBus.publish(
            JarvisEventType.CUSTOM,
            source = "skydive_takeover",
            payload = mapOf("event" to "control_resumed"),
        )
    }

    companion object {
        private val stopRegex = Regex(
            "^\\s*(to['’`]?xta\\w*|stop|bekor\\s*qil\\w*|bas\\s*qil|qo['’`]?yib\\s*yubor|pauza|pause|cancel|abort|стоп|останови\\w*|отмена|пауза)\\s*[!.?]*\\s*$",
            RegexOption.IGNORE_CASE,
        )

        fun isStopCommand(text: String): Boolean = stopRegex.matches(text.trim())
    }
}

data class ReflexMatch(
    val action: SkydiveActionKind,
    val targetQuery: String = "",
    val scrollForward: Boolean = true,
    val newMode: SkydiveMode? = null,
    val annotation: SkydiveAnnotation? = null,
    val replyUz: String,
    val latencyBudgetMs: Int = 5,
)

/**
 * Bulutli modelni kutmasdan (<5ms) mahalliy ishlaydigan tez refleks dvigateli
 * (`open-skydive` Reflex Engine g'oyasi, UZ/RU/EN buyruqlar).
 */
object SkydiveReflexEngine {
    private val backRegex = Regex(
        "^(ortga|orqaga|orqaga\\s+qayt|back|go\\s+back|назад)$",
        RegexOption.IGNORE_CASE,
    )
    private val homeRegex = Regex(
        "^(bosh\\s+sahifa\\w*|uyga|ekranga\\s+qayt|home|go\\s+home|домой|на\\s+главный)$",
        RegexOption.IGNORE_CASE,
    )
    private val scrollDownRegex = Regex(
        "^(pastga|pastga\\s+tush|pastga\\s+aylantir|scroll\\s+down|page\\s+down|вниз|прокрути\\s+вниз)$",
        RegexOption.IGNORE_CASE,
    )
    private val scrollUpRegex = Regex(
        "^(tepaga|yuqoriga|yuqoriga\\s+chiq|yuqoriga\\s+aylantir|scroll\\s+up|page\\s+up|вверх|прокрути\\s+вверх)$",
        RegexOption.IGNORE_CASE,
    )
    private val readScreenRegex = Regex(
        "(ekranda\\s+nima\\s+bor|ekranni\\s+o['’`]?qi|nima\\s+ko['’`]?rinyapti|read\\s+screen|what'?s\\s+on\\s+(my\\s+)?screen|что\\s+на\\s+экране)",
        RegexOption.IGNORE_CASE,
    )
    private val observeModeRegex = Regex(
        "(faqat\\s+kuzat|faqat\\s+o['’`]?qi|teginma|read[\\s-]?only|observe\\s+only|только\\s+просмотр)",
        RegexOption.IGNORE_CASE,
    )
    private val guideModeRegex = Regex(
        "(ko['’`]?rsatib\\s+ber|yo['’`]?l\\s+ko['’`]?rsat|guide\\s+mode|annotate\\s+mode|режим\\s+подсказок)",
        RegexOption.IGNORE_CASE,
    )
    private val autopilotModeRegex = Regex(
        "(o['’`]?zing\\s+boshqar|avtopilot|auto[\\s-]?pilot|full\\s+control|автопилот)",
        RegexOption.IGNORE_CASE,
    )
    private val whereIsUzRegex = Regex(
        "^(.+?)\\s+(?:qayerda|qani|tugmasi\\s+qayerda|qayerdan\\s+topaman|ko['’`]?rsat)\\s*[?!.]*$",
        RegexOption.IGNORE_CASE,
    )
    private val whereIsEnRegex = Regex(
        "^(?:where\\s+is|point\\s+to|highlight|show\\s+me)\\s+(?:the\\s+)?(.+?)\\s*[?!.]*$",
        RegexOption.IGNORE_CASE,
    )
    private val whereIsRuRegex = Regex(
        "^(?:где|покажи|подсвети)\\s+(.+?)\\s*[?!.]*$",
        RegexOption.IGNORE_CASE,
    )

    fun evaluate(utterance: String, snapshot: ScreenSnapshot? = null): ReflexMatch? {
        val clean = utterance.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return null

        if (SkydiveTakeoverGuard.isStopCommand(clean)) {
            return ReflexMatch(
                action = SkydiveActionKind.STOP_TAKEOVER,
                replyUz = "To'xtadim, boshqaruv sizda.",
            )
        }
        val stripped = clean.trimEnd('!', '?', '.')
        if (backRegex.matches(stripped)) {
            return ReflexMatch(
                action = SkydiveActionKind.BACK,
                replyUz = "Ortga qaytaman.",
            )
        }
        if (homeRegex.matches(stripped)) {
            return ReflexMatch(
                action = SkydiveActionKind.HOME,
                replyUz = "Bosh sahifaga o'taman.",
            )
        }
        if (scrollDownRegex.matches(stripped)) {
            return ReflexMatch(
                action = SkydiveActionKind.SCROLL,
                scrollForward = true,
                replyUz = "Pastga aylantiraman.",
            )
        }
        if (scrollUpRegex.matches(stripped)) {
            return ReflexMatch(
                action = SkydiveActionKind.SCROLL,
                scrollForward = false,
                replyUz = "Tepaga aylantiraman.",
            )
        }
        if (observeModeRegex.containsMatchIn(stripped)) {
            return ReflexMatch(
                action = SkydiveActionKind.SWITCH_MODE,
                newMode = SkydiveMode.OBSERVE_ONLY,
                replyUz = "Faqat kuzatish rejimiga o'tdim — ekranga teginmayman.",
            )
        }
        if (guideModeRegex.containsMatchIn(stripped)) {
            return ReflexMatch(
                action = SkydiveActionKind.SWITCH_MODE,
                newMode = SkydiveMode.ANNOTATE_GUIDE,
                replyUz = "Yo'l ko'rsatuvchi rejim yoqildi — kerakli joylarni belgilab beraman.",
            )
        }
        if (autopilotModeRegex.containsMatchIn(stripped)) {
            return ReflexMatch(
                action = SkydiveActionKind.SWITCH_MODE,
                newMode = SkydiveMode.AUTOPILOT,
                replyUz = "Avtopilot rejimi yoqildi. Istalgan payt ekranga tegib to'xtatishingiz mumkin.",
            )
        }
        if (readScreenRegex.containsMatchIn(stripped)) {
            return ReflexMatch(
                action = SkydiveActionKind.READ_SCREEN,
                replyUz = "Ekranni o'qiyapman.",
            )
        }

        val query = whereIsUzRegex.find(clean)?.groupValues?.getOrNull(1)
            ?: whereIsEnRegex.find(clean)?.groupValues?.getOrNull(1)
            ?: whereIsRuRegex.find(clean)?.groupValues?.getOrNull(1)
        if (!query.isNullOrBlank()) {
            val target = query.trim()
            val grounded = snapshot?.let { UltronNodeGrounder.ground(it, target) }
            val bounds = grounded?.node?.bounds?.takeIf { it.isValid }
            val annotation = if (bounds != null) {
                SkydiveAnnotation(
                    bounds = bounds,
                    label = grounded.node.label.ifBlank { target },
                    style = AnnotationStyle.POINTER_ARROW,
                    tone = HighlightTone.NORMAL,
                )
            } else {
                null
            }
            return ReflexMatch(
                action = SkydiveActionKind.ANNOTATE,
                targetQuery = target,
                annotation = annotation,
                replyUz = if (grounded != null) {
                    "Mana shu yerda: ${grounded.node.label}"
                } else {
                    "«$target» elementini ekranda qidiryapman."
                },
            )
        }

        return null
    }
}

/**
 * Jonli video/ekran oqimini tarmoqqa uzatishdan oldin
 * o'zgarish, chastota (throttle) va xavfsizlikni tekshiradi.
 */
object SkydiveVisionGate {
    const val DEFAULT_MIN_INTERVAL_MS = 1_200L

    fun shouldSendFrame(
        previous: ScreenSnapshot?,
        current: ScreenSnapshot,
        lastSentAtMs: Long,
        nowMs: Long,
        minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS,
        blockedPackages: Set<String> = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
    ): Boolean {
        val risk = UltronSafetyShield.inspect(current, blockedPackages)
        if (risk.isBlockedApp || risk.isSensitiveScreen) return false
        if (previous == null) return true
        if (nowMs - lastSentAtMs < minIntervalMs) return false
        return UltronScreenVerifier.snapshotSignature(previous) !=
            UltronScreenVerifier.snapshotSignature(current)
    }
}

/**
 * Skydive sessiyasining markaziy boshqaruvchisi:
 * - Read-only standart rejim (`OBSERVE_ONLY`),
 * - Avtopilot yozish harakatlarini rejim va takeover asosida tekshirish,
 * - Ko'p qadamli vizual yo'riqnoma yaratish,
 * - Real-time ovozli bo'lish (barge-in) bilan ishlash.
 */
class SkydiveSessionCoordinator(
    initialMode: SkydiveMode = SkydiveMode.OBSERVE_ONLY,
    val takeoverGuard: SkydiveTakeoverGuard = SkydiveTakeoverGuard(),
    private val eventBus: EventBus = SharedEventBus.instance,
) {
    private val _mode = MutableStateFlow(initialMode)
    val mode: StateFlow<SkydiveMode> = _mode.asStateFlow()

    private val lastFrameSnapshot = AtomicReference<ScreenSnapshot?>(null)
    private val lastFrameSentAtMs = AtomicLong(0L)

    fun setMode(newMode: SkydiveMode) {
        if (_mode.value == newMode) return
        _mode.value = newMode
        eventBus.publish(
            JarvisEventType.CUSTOM,
            source = "skydive",
            payload = mapOf("event" to "mode_changed", "mode" to newMode.name),
        )
    }

    fun evaluateAction(
        kind: SkydiveActionKind,
        snapshot: ScreenSnapshot,
        targetQuery: String = "",
        blockedPackages: Set<String> = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
    ): SkydiveDecision {
        val currentMode = _mode.value

        if (kind == SkydiveActionKind.STOP_TAKEOVER) {
            takeoverGuard.triggerTakeover("explicit_stop")
            return SkydiveDecision(
                allowed = true,
                mode = currentMode,
                reason = "Agent to'xtatildi, boshqaruv foydalanuvchiga qaytarildi.",
            )
        }

        if (takeoverGuard.takeoverActive.value) {
            return SkydiveDecision(
                allowed = false,
                mode = currentMode,
                reason = "Foydalanuvchi boshqaruvni qo'lga olgan. Davom etish uchun ruxsat bering.",
            )
        }

        val isWriteAction = kind == SkydiveActionKind.TAP ||
            kind == SkydiveActionKind.TYPE_TEXT ||
            kind == SkydiveActionKind.SCROLL ||
            kind == SkydiveActionKind.BACK ||
            kind == SkydiveActionKind.HOME

        val risk = UltronSafetyShield.inspect(snapshot, blockedPackages)
        if (risk.isBlockedApp || (isWriteAction && risk.isSensitiveScreen)) {
            return SkydiveDecision(
                allowed = false,
                mode = currentMode,
                reason = "Xavfsizlik himoyasi: bloklangan yoki maxfiy ekran (${risk.matchedSignals.joinToString(", ")}).",
            )
        }

        if (isWriteAction && currentMode != SkydiveMode.AUTOPILOT) {
            val grounded = targetQuery.takeIf { it.isNotBlank() }?.let { UltronNodeGrounder.ground(snapshot, it) }
            val bounds = grounded?.node?.bounds?.takeIf { it.isValid }
            val suggestion = if (bounds != null) {
                SkydiveAnnotation(
                    bounds = bounds,
                    label = grounded.node.label.ifBlank { targetQuery },
                    style = AnnotationStyle.POINTER_ARROW,
                    tone = HighlightTone.NORMAL,
                )
            } else {
                null
            }
            return SkydiveDecision(
                allowed = false,
                executedAsAnnotation = suggestion != null,
                mode = currentMode,
                reason = if (suggestion != null) {
                    "Kuzatish rejimi: bosish o'rniga ekranda ko'rsatib berildi."
                } else {
                    "Kuzatish rejimi faol: avval Avtopilot rejimini yoqing."
                },
                suggestedAnnotation = suggestion,
            )
        }

        return SkydiveDecision(
            allowed = true,
            mode = currentMode,
            reason = "Harakatga ruxsat berildi.",
        )
    }

    fun buildGuideAnnotations(
        snapshot: ScreenSnapshot,
        stepTargets: List<Pair<String, String>>,
    ): List<SkydiveAnnotation> = buildList {
        stepTargets.forEachIndexed { idx, (query, caption) ->
            val grounded = UltronNodeGrounder.ground(snapshot, query) ?: return@forEachIndexed
            val bounds = grounded.node.bounds?.takeIf { it.isValid } ?: return@forEachIndexed
            add(
                SkydiveAnnotation(
                    bounds = bounds,
                    label = caption.ifBlank { grounded.node.label },
                    style = AnnotationStyle.STEP_BADGE,
                    tone = HighlightTone.NORMAL,
                    stepNumber = idx + 1,
                ),
            )
        }
    }

    fun shouldStreamVisionFrame(
        current: ScreenSnapshot,
        nowMs: Long = System.currentTimeMillis(),
        minIntervalMs: Long = SkydiveVisionGate.DEFAULT_MIN_INTERVAL_MS,
        blockedPackages: Set<String> = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
    ): Boolean {
        val send = SkydiveVisionGate.shouldSendFrame(
            previous = lastFrameSnapshot.get(),
            current = current,
            lastSentAtMs = lastFrameSentAtMs.get(),
            nowMs = nowMs,
            minIntervalMs = minIntervalMs,
            blockedPackages = blockedPackages,
        )
        if (send) {
            lastFrameSnapshot.set(current)
            lastFrameSentAtMs.set(nowMs)
        }
        return send
    }

    fun resetVisionHistory() {
        lastFrameSnapshot.set(null)
        lastFrameSentAtMs.set(0L)
    }
}

/**
 * AccessibilityService va AndroidScreenAgentController o'rtasidagi
 * umumiy Skydive runtime holati (standart: [SkydiveMode.OBSERVE_ONLY]).
 */
object SkydiveRuntime {
    val coordinator: SkydiveSessionCoordinator = SkydiveSessionCoordinator(
        initialMode = SkydiveMode.OBSERVE_ONLY,
    )
}
