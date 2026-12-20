package uz.assistent.core.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.assistent.domain.ai.VoiceSynthesisEngine

/**
 * Gibrid ovoz o'qituvchi:
 * 1) Neyro/Klon TTS (ElevenLabs o'zbekcha yoki OpenAI-mos / XTTS-v2) sozlangan bo'lsa, o'sha ovozda o'qiydi.
 * 2) Aks holda qurilmadagi tizim TextToSpeech orqali o'qiydi.
 */
class HybridSpeechPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val neuralEngine: VoiceSynthesisEngine?,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var systemTts: TextToSpeech? = null
    private var systemReady = false
    private var systemInitFailed = false
    private var speakJob: Job? = null
    private var activeUtteranceId: String? = null
    private var pendingSystemText: String? = null
    private var pendingSystemOnComplete: (() -> Unit)? = null

    init {
        systemTts = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    systemReady = true
                    systemInitFailed = false
                    runCatching {
                        systemTts?.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build(),
                        )
                    }
                    val uz = Locale("uz", "UZ")
                    val res = systemTts?.setLanguage(uz)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        val defRes = systemTts?.setLanguage(Locale.getDefault())
                        if (defRes == TextToSpeech.LANG_MISSING_DATA || defRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                            systemTts?.language = Locale.US
                        }
                    }
                    val queuedText = pendingSystemText
                    val queuedComplete = pendingSystemOnComplete
                    pendingSystemText = null
                    pendingSystemOnComplete = null
                    if (!queuedText.isNullOrBlank() && queuedComplete != null) {
                        speakSystem(queuedText, queuedComplete)
                    }
                } else {
                    systemInitFailed = true
                    val queuedComplete = pendingSystemOnComplete
                    pendingSystemText = null
                    pendingSystemOnComplete = null
                    queuedComplete?.invoke()
                }
            }
        }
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
                        file.delete()
                        mainHandler.post { onComplete() }
                    }
                    setOnErrorListener { _, _, _ ->
                        file.delete()
                        speakSystem(fallbackText, onComplete)
                        true
                    }
                    prepare()
                    start()
                }
            }.onFailure {
                file.delete()
                speakSystem(fallbackText, onComplete)
            }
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
        runCatching { systemTts?.stop() }
    }

    fun release() {
        stop()
        runCatching { systemTts?.shutdown() }
        systemTts = null
    }
}
