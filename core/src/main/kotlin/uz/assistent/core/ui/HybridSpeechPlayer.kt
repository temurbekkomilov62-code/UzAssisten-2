package uz.assistent.core.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.assistent.domain.ai.VoiceSynthesisEngine
import uz.assistent.domain.tools.GoogleSpeechPolicy

/**
 * Gibrid ovoz o'qituvchi:
 * 1) Neyro/Klon TTS (ElevenLabs o'zbekcha yoki OpenAI-mos / XTTS-v2) sozlangan bo'lsa, o'sha ovozda o'qiydi.
 * 2) Aks holda Google TextToSpeech dvigatelidan foydalanadi: o'zbek ovozi (`uz-UZ`/`uz`) bo'lsa o'shani,
 *    bo'lmasa eng yaqin tilni (`ru-RU`, `tr-TR`, `en-US`, tizim standarti) tanlaydi.
 * Ovoz ma'lumotlari saqlanmaydi — vaqtinchalik bufer fayli darhol o'chiriladi.
 */
class HybridSpeechPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val neuralEngine: VoiceSynthesisEngine?,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var activeTempFile: File? = null
    private var systemTts: TextToSpeech? = null
    private var systemReady = false
    private var systemInitFailed = false
    private var triedDefaultFallback = false
    private var speakJob: Job? = null
    private var activeUtteranceId: String? = null
    private var pendingSystemText: String? = null
    private var pendingSystemOnComplete: (() -> Unit)? = null

    var activeTtsEnginePackage: String = ""
        private set

    var activeTtsLocaleTag: String = ""
        private set

    init {
        val preferGoogle = GoogleSpeechHelper.isGoogleTtsInstalled(context)
        if (preferGoogle) {
            initTts(enginePackage = GoogleSpeechPolicy.GOOGLE_TTS_ENGINE_PACKAGE)
        } else {
            triedDefaultFallback = true
            initTts(enginePackage = null)
        }
    }

    private fun initTts(enginePackage: String?) {
        val listener = TextToSpeech.OnInitListener { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    systemReady = true
                    systemInitFailed = false
                    activeTtsEnginePackage = enginePackage ?: systemTts?.defaultEngine.orEmpty()
                    runCatching {
                        systemTts?.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build(),
                        )
                    }
                    activeTtsLocaleTag = configureBestLocaleAndVoice(systemTts)
                    val queuedText = pendingSystemText
                    val queuedComplete = pendingSystemOnComplete
                    pendingSystemText = null
                    pendingSystemOnComplete = null
                    if (!queuedText.isNullOrBlank() && queuedComplete != null) {
                        speakSystem(queuedText, queuedComplete)
                    }
                } else if (!triedDefaultFallback && enginePackage != null) {
                    triedDefaultFallback = true
                    runCatching { systemTts?.shutdown() }
                    systemTts = null
                    initTts(enginePackage = null)
                } else {
                    systemInitFailed = true
                    val queuedComplete = pendingSystemOnComplete
                    pendingSystemText = null
                    pendingSystemOnComplete = null
                    queuedComplete?.invoke()
                }
            }
        }
        systemTts = runCatching {
            if (enginePackage != null) {
                TextToSpeech(context.applicationContext, listener, enginePackage)
            } else {
                TextToSpeech(context.applicationContext, listener)
            }
        }.getOrElse {
            if (!triedDefaultFallback && enginePackage != null) {
                triedDefaultFallback = true
                runCatching { TextToSpeech(context.applicationContext, listener) }.getOrNull()
            } else {
                systemInitFailed = true
                null
            }
        }
    }

    private fun configureBestLocaleAndVoice(tts: TextToSpeech?): String {
        if (tts == null) return ""
        val installedVoices: Set<Voice> = runCatching { tts.voices }.getOrNull().orEmpty()
        val voiceTags = installedVoices
            .filter { !it.isNetworkConnectionRequired || it.locale != null }
            .mapNotNull { it.locale?.toLanguageTag() }

        val supportedPriorityTags = GoogleSpeechPolicy.TTS_LOCALE_PRIORITY.filter { tag ->
            val locale = Locale.forLanguageTag(tag)
            val availability = runCatching { tts.isLanguageAvailable(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            availability >= TextToSpeech.LANG_AVAILABLE
        }

        val chosenTag = GoogleSpeechPolicy.selectBestTtsLocale(voiceTags)
            ?: GoogleSpeechPolicy.selectBestTtsLocale(supportedPriorityTags)
            ?: Locale.getDefault().toLanguageTag()

        val chosenLocale = Locale.forLanguageTag(chosenTag)
        val matchedVoice = installedVoices
            .filter {
                val vTag = GoogleSpeechPolicy.normalizeLocaleTag(it.locale?.toLanguageTag().orEmpty())
                vTag.equals(chosenTag, ignoreCase = true) ||
                    vTag.substringBefore('-').equals(chosenLocale.language, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<Voice> { !it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality },
            )
            .firstOrNull()

        if (matchedVoice != null) {
            runCatching { tts.voice = matchedVoice }
        }
        val langResult = runCatching { tts.setLanguage(chosenLocale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallbackLocale = Locale.getDefault()
            val defRes = runCatching { tts.setLanguage(fallbackLocale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            return if (defRes == TextToSpeech.LANG_MISSING_DATA || defRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                runCatching { tts.language = Locale.US }
                Locale.US.toLanguageTag()
            } else {
                fallbackLocale.toLanguageTag()
            }
        }
        return chosenLocale.toLanguageTag()
    }

    fun speak(
        text: String,
        onStart: () -> Unit = {},
        onComplete: () -> Unit = {},
    ) {
        stop()
        val clean = text
            .replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("[#*`\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isEmpty()) {
            mainHandler.post { onComplete() }
            return
        }

        mainHandler.post { onStart() }
        speakJob = scope.launch {
            val bytes = neuralEngine?.synthesize(clean)
            if (bytes != null) {
                playMp3Bytes(bytes, clean, onComplete)
            } else {
                withContext(Dispatchers.Main) {
                    speakSystem(clean, onComplete)
                }
            }
        }
    }

    private suspend fun playMp3Bytes(
        bytes: ByteArray,
        fallbackText: String,
        onComplete: () -> Unit,
    ) {
        val file = withContext(Dispatchers.IO) {
            File.createTempFile("uz_tts_", ".mp3", context.cacheDir).apply {
                writeBytes(bytes)
            }
        }
        withContext(Dispatchers.Main) {
            activeTempFile = file
            runCatching {
                mediaPlayer?.release()
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    setDataSource(file.absolutePath)
                    setOnCompletionListener {
                        deleteActiveTempFile()
                        mainHandler.post { onComplete() }
                    }
                    setOnErrorListener { _, _, _ ->
                        deleteActiveTempFile()
                        speakSystem(fallbackText, onComplete)
                        true
                    }
                    prepare()
                    start()
                }
            }.onFailure {
                deleteActiveTempFile()
                speakSystem(fallbackText, onComplete)
            }
        }
    }

    private fun deleteActiveTempFile() {
        val file = activeTempFile
        activeTempFile = null
        if (file != null) {
            runCatching { file.delete() }
        }
    }

    private fun speakSystem(text: String, onComplete: () -> Unit) {
        val tts = systemTts
        if (tts == null || systemInitFailed) {
            mainHandler.post { onComplete() }
            return
        }
        if (!systemReady) {
            pendingSystemText = text
            pendingSystemOnComplete = onComplete
            return
        }
        val utteranceId = "uz_utterance_${System.currentTimeMillis()}"
        activeUtteranceId = utteranceId
        tts.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) {
                    if (id == activeUtteranceId) {
                        activeUtteranceId = null
                        mainHandler.post { onComplete() }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == activeUtteranceId) {
                        activeUtteranceId = null
                        mainHandler.post { onComplete() }
                    }
                }
                override fun onError(id: String?, errorCode: Int) {
                    if (id == activeUtteranceId) {
                        activeUtteranceId = null
                        mainHandler.post { onComplete() }
                    }
                }
            },
        )
        val result = tts.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            activeUtteranceId = null
            mainHandler.post { onComplete() }
        }
    }

    fun stop() {
        speakJob?.cancel()
        speakJob = null
        activeUtteranceId = null
        pendingSystemText = null
        pendingSystemOnComplete = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        deleteActiveTempFile()
        runCatching { systemTts?.stop() }
    }

    fun release() {
        stop()
        runCatching { systemTts?.shutdown() }
        systemTts = null
    }
}

