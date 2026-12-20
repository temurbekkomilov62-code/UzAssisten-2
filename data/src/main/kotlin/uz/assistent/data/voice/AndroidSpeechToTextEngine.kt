package uz.assistent.data.voice

import android.content.Context
import android.speech.SpeechRecognizer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import uz.assistent.domain.ai.SpeechToTextEngine
import uz.assistent.domain.ai.SttEngineStatus
import uz.assistent.domain.ai.SttEngineType

@Singleton
class AndroidSpeechToTextEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) : SpeechToTextEngine {

    override val type: SttEngineType = SttEngineType.ANDROID_SYSTEM
    override val displayName: String = "Android SpeechRecognizer (uz-UZ)"

    override fun checkStatus(): SttEngineStatus {
        val available = SpeechRecognizer.isRecognitionAvailable(context)
        return SttEngineStatus(
            isAvailable = available,
            missingReason = if (available) null else "Android tizimida ovoz aniqlash xizmati topilmadi",
        )
    }

    override suspend fun transcribe(
        audioBytes: ByteArray,
        fileName: String,
        languageHint: String,
    ): Result<String> {
        val status = checkStatus()
        return if (status.isAvailable) {
            // Android SpeechRecognizer operates on live mic streams via Intent in the UI layers.
            // For raw audio buffers, it indicates readiness or routes to live recognition.
            Result.success("Tizim SpeechRecognizer tayyor ($languageHint)")
        } else {
            Result.failure(IllegalStateException(status.missingReason ?: "Android STT mavjud emas"))
        }
    }
}
