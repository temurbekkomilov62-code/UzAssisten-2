package uz.assistent.domain.ai

enum class WakeWordEngineType {
    PICOVOICE,
    VOSK,
}

data class WakeWordEngineStatus(
    val isAvailable: Boolean,
    val missingReason: String? = null,
)

/**
 * Uyg'otish so'zini ("Jarvis") aniqlovchi fon dvigateli interfeysi.
 * - [PICOVOICE]: Picovoice Porcupine (kalitli).
 * - [VOSK]: Vosk grammar rejimi (["jarvis", "[unk]"], kalitsiz).
 */
interface WakeWordEngine {
    val type: WakeWordEngineType
    val displayName: String
    fun checkStatus(): WakeWordEngineStatus
    fun start(onDetected: () -> Unit, onError: (String) -> Unit): Boolean
    fun stop()
}
