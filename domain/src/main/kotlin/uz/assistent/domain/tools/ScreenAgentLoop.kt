package uz.assistent.domain.tools

/**
 * Ko'p qadamli ekran agenti sikli uchun xavfsizlik chegaralari:
 * maksimal 15 qadam, element topilmasa 3 qayta urinish va darhol STOP.
 */
object ScreenAgentLoop {
    const val MAX_STEPS = 15
    const val MAX_ELEMENT_RETRIES = 3
    const val CONTENT_CHANGE_TIMEOUT_MS = 1_200L

    const val CONTINUE_PROMPT_UZ = "Davom ettiraymi, janob?"
    const val ELEMENT_NOT_FOUND_PROMPT_UZ = "Tugmani topa olmadim, qo'lda davom ettirasizmi?"
    const val STOPPED_PROMPT_UZ = "Amal to'xtatildi."

    val SCREEN_TOOL_NAMES: Set<String> = setOf(
        "screen_read",
        "screen_tap",
        "screen_type",
        "screen_scroll",
        "screen_navigate",
    )

    fun isElementMiss(toolName: String, output: String): Boolean {
        if (toolName !in setOf("screen_tap", "screen_type")) return false
        val lower = output.lowercase()
        return lower.contains("topilmadi") || lower.contains("bosilmadi")
    }
}

class AgentLoopGuard(
    private val maxSteps: Int = ScreenAgentLoop.MAX_STEPS,
    private val maxRetries: Int = ScreenAgentLoop.MAX_ELEMENT_RETRIES,
) {
    @Volatile
    private var stopped: Boolean = false

    @Volatile
    private var elementMissCount: Int = 0

    @Volatile
    private var lastMissedTarget: String = ""

    fun stop() {
        stopped = true
    }

    fun reset() {
        stopped = false
        elementMissCount = 0
        lastMissedTarget = ""
    }

    fun isStopped(): Boolean = stopped

    fun currentRetryCount(): Int = elementMissCount

    fun canContinue(stepIndex: Int): Boolean = !stopped && stepIndex < maxSteps

    fun reachedStepLimit(stepIndex: Int): Boolean = !stopped && stepIndex >= maxSteps

    /**
     * Element topilmaganda chaqiriladi. [maxRetries] marta yetganda true qaytaradi.
     */
    fun recordElementMiss(target: String = ""): Boolean {
        val clean = target.trim().lowercase()
        if (clean.isNotEmpty() && clean != lastMissedTarget) {
            lastMissedTarget = clean
            elementMissCount = 1
        } else {
            elementMissCount += 1
        }
        return elementMissCount >= maxRetries
    }

    fun clearElementMiss() {
        elementMissCount = 0
        lastMissedTarget = ""
    }
}

object SharedAgentLoop {
    val guard: AgentLoopGuard = AgentLoopGuard()
}
