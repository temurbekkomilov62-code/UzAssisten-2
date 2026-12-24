package uz.assistent.data.voice

import android.content.Context
import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import uz.assistent.domain.ai.SpeechToTextEngine
import uz.assistent.domain.ai.SttEngineStatus
import uz.assistent.domain.ai.SttEngineType
import uz.assistent.domain.tools.GoogleSpeechPolicy

@Singleton
class AndroidSpeechToTextEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) : SpeechToTextEngine {

    override val type: SttEngineType = SttEngineType.ANDROID_SYSTEM
    override val displayName: String = "Google SpeechRecognizer (${GoogleSpeechPolicy.PRIMARY_STT_LOCALE} / ${GoogleSpeechPolicy.FALLBACK_STT_LOCALE})"

    override fun checkStatus(): SttEngineStatus {
        val systemAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        val hasGoogleService = runCatching {
            val services = context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
            services.any { info ->
                val pkg = info.serviceInfo?.packageName.orEmpty()
                GoogleSpeechPolicy.GOOGLE_RECOGNITION_PACKAGES.any { it.equals(pkg, ignoreCase = true) }
            }
        }.getOrDefault(false)
        val available = systemAvailable || hasGoogleService
        return SttEngineStatus(
            isAvailable = available,
            missingReason = if (available) null else "Google ovoz aniqlash xizmati topilmadi",
        )
    }

    override suspend fun transcribe(
        audioBytes: ByteArray,
        fileName: String,
        languageHint: String,
    ): Result<String> {
        val status = checkStatus()
        val locale = languageHint.ifBlank { GoogleSpeechPolicy.PRIMARY_STT_LOCALE }
        return if (status.isAvailable) {
            // Google SpeechRecognizer faqat jonli mikrofon oqimi bilan ishlaydi.
            Result.failure(
                IllegalStateException("Google nutq tanish jonli mikrofon orqali ishlaydi ($locale)"),
            )
        } else {
            Result.failure(IllegalStateException(status.missingReason ?: "Google STT mavjud emas"))
        }
    }
}

