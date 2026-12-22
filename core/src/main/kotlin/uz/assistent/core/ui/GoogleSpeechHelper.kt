package uz.assistent.core.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import uz.assistent.domain.tools.GoogleSpeechPolicy

/**
 * Android SpeechRecognizer uchun Google ovoz xizmatini afzal ko'radigan va
 * `uz-UZ` -> `ru-RU` til zaxirasini qo'llab-quvvatlaydigan yordamchi funksiyalar.
 */
object GoogleSpeechHelper {

    fun findGoogleRecognitionComponent(context: Context): ComponentName? {
        val pm = context.packageManager
        val intent = Intent(RecognitionService.SERVICE_INTERFACE)
        val services = runCatching { pm.queryIntentServices(intent, 0) }.getOrDefault(emptyList())
        for (preferredPkg in GoogleSpeechPolicy.GOOGLE_RECOGNITION_PACKAGES) {
            val match = services.firstOrNull {
                it.serviceInfo?.packageName?.equals(preferredPkg, ignoreCase = true) == true
            }?.serviceInfo
            if (match != null) {
                return ComponentName(match.packageName, match.name)
            }
        }
        return null
    }

    fun createSpeechRecognizer(context: Context): SpeechRecognizer? {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            val googleComp = findGoogleRecognitionComponent(context) ?: return null
            return runCatching {
                SpeechRecognizer.createSpeechRecognizer(context, googleComp)
            }.getOrNull()
        }
        val googleComp = findGoogleRecognitionComponent(context)
        if (googleComp != null) {
            runCatching {
                return SpeechRecognizer.createSpeechRecognizer(context, googleComp)
            }
        }
        return runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
    }

    fun buildRecognitionIntent(
        localeTag: String = GoogleSpeechPolicy.PRIMARY_STT_LOCALE,
        completeSilenceMs: Long = 1_600L,
        possiblyCompleteSilenceMs: Long = 1_400L,
    ): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, completeSilenceMs)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, possiblyCompleteSilenceMs)
        val cleanLocale = GoogleSpeechPolicy.normalizeLocaleTag(localeTag)
        if (cleanLocale.isNotBlank()) {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, cleanLocale)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, cleanLocale)
            putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf(GoogleSpeechPolicy.FALLBACK_STT_LOCALE))
        }
    }

    fun isGoogleTtsInstalled(context: Context): Boolean =
        runCatching {
            val pm = context.packageManager
            val ttsIntent = Intent("android.intent.action.TTS_SERVICE")
            val pkgs = pm.queryIntentServices(ttsIntent, 0).mapNotNull { it.serviceInfo?.packageName }
            GoogleSpeechPolicy.preferredGoogleTtsEngine(pkgs) != null
        }.getOrDefault(false)
}
