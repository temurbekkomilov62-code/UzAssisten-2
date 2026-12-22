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
 * - AUTO va SYSTEM: Google SpeechRecognizer (asosiy).
 * - CLOUD_WHISPER: Whisper bulut xizmati (zaxira).
 * - VOSK: Vosk oflayn dvigateli (zaxira).
 */
@Singleton
class CompositeSpeechToTextEngine @Inject constructor(
    private val config: ConfigRepository,
    private val androidStt: AndroidSpeechToTextEngine,
    private val voskStt: VoskSpeechToTextEngine,
    private val httpStt: HttpSpeechTranscriptionEngine,
) : SpeechToTextEngine, SpeechTranscriptionEngine {

    override fun isCloudAvailable(): Boolean = httpStt.isCloudAvailable()

    override val type: SttEngineType
        get() = when (config.stt.value.mode) {
            SttMode.VOSK -> SttEngineType.VOSK_OFFLINE
            SttMode.SYSTEM, SttMode.AUTO -> SttEngineType.ANDROID_SYSTEM
            SttMode.CLOUD_WHISPER -> SttEngineType.CLOUD_WHISPER
        }

    override val displayName: String
        get() = when (config.stt.value.mode) {
            SttMode.VOSK -> voskStt.displayName
            SttMode.SYSTEM, SttMode.AUTO -> androidStt.displayName
            SttMode.CLOUD_WHISPER -> httpStt.displayName
        }

    override fun checkStatus(): SttEngineStatus = when (config.stt.value.mode) {
        SttMode.VOSK -> voskStt.checkStatus()
        SttMode.SYSTEM, SttMode.AUTO -> androidStt.checkStatus()
        SttMode.CLOUD_WHISPER -> httpStt.checkStatus()
    }

    override suspend fun transcribe(
        audioBytes: ByteArray,
        fileName: String,
        languageHint: String,
    ): Result<String> = when (config.stt.value.mode) {
        SttMode.VOSK -> voskStt.transcribe(audioBytes, fileName, languageHint)
        SttMode.SYSTEM, SttMode.AUTO -> androidStt.transcribe(audioBytes, fileName, languageHint)
        SttMode.CLOUD_WHISPER -> httpStt.transcribe(audioBytes, fileName, languageHint)
    }
}
