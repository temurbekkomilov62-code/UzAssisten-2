package uz.assistent.domain.tools

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import uz.assistent.domain.model.WakeWordConfig

/**
 * Vosk grammar rejimi (["jarvis", "[unk]"]) uchun sof Kotlin yordamchi mantiq.
 * Faqat "jarvis" so'zini va sezgirlik chegarasini tekshiradi.
 */
object VoskWakeWordMatcher {
    const val WAKE_WORD = "jarvis"
    const val GRAMMAR_JSON = """["jarvis", "[unk]"]"""
    const val DEFAULT_DEBOUNCE_MS = 1_500L

    private val json = Json { ignoreUnknownKeys = true }
    private val jarvisWordRegex = Regex("""\bjarvis\b""")

    /**
     * Sezgirlik (0.1..1.0) qiymatini minimal ishonch (confidence) chegarasiga o'giradi.
     * - Yuqori sezgirlik (1.0) -> yumshoq chegara (0.35), tezroq uyg'onadi.
     * - Past sezgirlik (0.1) -> qattiq chegara (0.90), noto'g'ri uyg'onishlar kamayadi.
     * - Standart (0.6) -> ~0.59.
     */
    fun minConfidenceForSensitivity(sensitivity: Float): Float {
        val clamped = sensitivity.coerceIn(WakeWordConfig.MIN_SENSITIVITY, WakeWordConfig.MAX_SENSITIVITY)
        val normalized = (clamped - WakeWordConfig.MIN_SENSITIVITY) /
            (WakeWordConfig.MAX_SENSITIVITY - WakeWordConfig.MIN_SENSITIVITY)
        return (0.90f - normalized * 0.55f).coerceIn(0.35f, 0.90f)
    }

    /**
     * Vosk JSON natijasida aniq "jarvis" so'zi borligini va sezgirlik chegarasidan
     * o'tishini tekshiradi. Partial natijalar faqat sezgirlik >= 0.7 bo'lganda qabul qilinadi.
     */
    fun matchesWakeWord(
        hypothesisJson: String?,
        sensitivity: Float = WakeWordConfig.DEFAULT_SENSITIVITY,
        isPartial: Boolean = false,
    ): Boolean {
        if (hypothesisJson.isNullOrBlank()) return false
        val clampedSensitivity = sensitivity.coerceIn(WakeWordConfig.MIN_SENSITIVITY, WakeWordConfig.MAX_SENSITIVITY)
        if (isPartial && clampedSensitivity < 0.7f) return false

        val obj = runCatching { json.parseToJsonElement(hypothesisJson).jsonObject }.getOrNull() ?: return false
        val rawText = (if (isPartial) obj["partial"] else obj["text"])?.jsonPrimitive?.contentOrNull
            ?: obj["text"]?.jsonPrimitive?.contentOrNull
            ?: obj["partial"]?.jsonPrimitive?.contentOrNull
            ?: return false

        val text = rawText.trim().lowercase()
        if (text.isEmpty() || text == "[unk]") return false
        if (!jarvisWordRegex.containsMatchIn(text)) return false

        val threshold = minConfidenceForSensitivity(clampedSensitivity)
        val words = obj["result"]?.let { runCatching { it.jsonArray }.getOrNull() }
        if (words != null && words.isNotEmpty()) {
            val jarvisConfs = words.mapNotNull { elem ->
                val wordObj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
                val w = wordObj["word"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase()
                if (w == WAKE_WORD) wordObj["conf"]?.jsonPrimitive?.doubleOrNull else null
            }
            if (jarvisConfs.isNotEmpty()) {
                return jarvisConfs.any { it >= threshold }
            }
        }
        return true
    }
}

/**
 * Bitta mikrofon egasi qoidasini (navbatini) ifodalovchi holat mashinasi.
 * Uyg'otish servisi va ovozli suhbat bir vaqtning o'zida mikrofonni ushlamaydi.
 */
enum class MicOwner {
    STOPPED,
    LOADING,
    WAKE_WORD,
    VOICE_CALL,
}

class WakeWordMicQueue(
    initialOwner: MicOwner = MicOwner.STOPPED,
) {
    var currentOwner: MicOwner = initialOwner
        private set

    fun beginWakeWordLoading(): Boolean {
        if (currentOwner == MicOwner.VOICE_CALL) return false
        currentOwner = MicOwner.LOADING
        return true
    }

    fun markWakeWordListening(): Boolean {
        if (currentOwner != MicOwner.LOADING) return false
        currentOwner = MicOwner.WAKE_WORD
        return true
    }

    fun acquireForVoiceCall(): Boolean {
        currentOwner = MicOwner.VOICE_CALL
        return true
    }

    fun releaseVoiceCall(shouldResumeWakeWord: Boolean): MicOwner {
        if (currentOwner == MicOwner.VOICE_CALL) {
            currentOwner = if (shouldResumeWakeWord) MicOwner.LOADING else MicOwner.STOPPED
        }
        return currentOwner
    }

    fun stopAll() {
        currentOwner = MicOwner.STOPPED
    }

    val isMicHeldByWakeWord: Boolean get() = currentOwner == MicOwner.WAKE_WORD
    val isWakeWordBusy: Boolean get() = currentOwner == MicOwner.LOADING || currentOwner == MicOwner.WAKE_WORD
}
