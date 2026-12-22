package uz.assistent.domain.ai

enum class SttEngineType {
    ANDROID_SYSTEM,
    VOSK_OFFLINE,
    CLOUD_WHISPER,
}

data class SttEngineStatus(
    val isAvailable: Boolean,
    val missingReason: String? = null,
)

/**
 * Ovozni matnga aylantirish (Speech-To-Text) dvigateli interfeysi.
 * Faqat yordamchi uyg'otilgandan keyin ishlaydi, fon xizmati bilan bir vaqtda mikrofonni ushlamaydi.
 * - [ANDROID_SYSTEM]: Android tizimi SpeechRecognizer (uz-UZ).
 * - [VOSK_OFFLINE]: Vosk offline o'zbek modeli (internet va kalitsiz).
 * - [CLOUD_WHISPER]: OpenAI/Groq mos bulut/lokal Whisper STT.
 */
interface SpeechToTextEngine {
    val type: SttEngineType
    val displayName: String
    fun checkStatus(): SttEngineStatus
    suspend fun transcribe(
        audioBytes: ByteArray,
        fileName: String,
        languageHint: String,
    ): Result<String>
}
