package uz.assistent.data.voice

import javax.inject.Inject
import javax.inject.Singleton
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.SpeechToTextEngine
import uz.assistent.domain.ai.SpeechTranscriptionEngine
import uz.assistent.domain.ai.SttEngineStatus
import uz.assistent.domain.ai.SttEngineType
import uz.assistent.domain.model.SttMode

/**
 * Ovozni tanish:
 * - SYSTEM: Google SpeechRecognizer (jonli mikrofon).
 * - CLOUD_WHISPER: tashqi Whisper API (OpenAI / Groq yoki lokal server).
 * - AUTO: tashqi API sozlangan bo'lsa Whisper, aks holda Google.
 */
@Singleton
class CompositeSpeechToTextEngine @Inject constructor(
    private val config: ConfigRepository,
    private val androidStt: AndroidSpeechToTextEngine,
    private val httpStt: HttpSpeechTranscriptionEngine,
) : SpeechToTextEngine, SpeechTranscriptionEngine {

    override fun isCloudAvailable(): Boolean = httpStt.isCloudAvailable()

    private fun useCloud(): Boolean = when (config.stt.value.mode) {
        SttMode.CLOUD_WHISPER -> true
        SttMode.SYSTEM -> false
        SttMode.AUTO -> httpStt.isCloudAvailable()
        SttMode.VOSK -> false
    }

    override val type: SttEngineType
        get() = if (useCloud()) SttEngineType.CLOUD_WHISPER else SttEngineType.ANDROID_SYSTEM

    override val displayName: String
        get() = if (useCloud()) httpStt.displayName else androidStt.displayName

    override fun checkStatus(): SttEngineStatus =
        if (useCloud()) httpStt.checkStatus() else androidStt.checkStatus()

    override suspend fun transcribe(
        audioBytes: ByteArray,
        fileName: String,
        languageHint: String,
    ): Result<String> =
        if (useCloud()) {
            httpStt.transcribe(audioBytes, fileName, languageHint)
        } else {
            androidStt.transcribe(audioBytes, fileName, languageHint)
        }
}
