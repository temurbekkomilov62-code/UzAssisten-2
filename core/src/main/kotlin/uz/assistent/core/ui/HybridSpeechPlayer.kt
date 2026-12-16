package uz.assistent.core.ui

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
    private var mediaPlayer: MediaPlayer? = null
    private var systemTts: TextToSpeech? = null
    private var systemReady = false

    init {
        systemTts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                systemReady = true
                val uz = Locale("uz", "UZ")
                val res = systemTts?.setLanguage(uz)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    systemTts?.language = Locale.getDefault()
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
            onComplete()
            return
        }

        onStart()
        scope.launch {
            val bytes = neuralEngine?.synthesize(clean)
            if (bytes != null) {
                playMp3Bytes(bytes, onComplete)
            } else {
                speakSystem(clean, onComplete)
            }
        }
    }

    private suspend fun playMp3Bytes(bytes: ByteArray, onComplete: () -> Unit) {
        val file = withContext(Dispatchers.IO) {
            File.createTempFile("uz_tts_", ".mp3", context.cacheDir).apply {
                writeBytes(bytes)
            }
        }
        withContext(Dispatchers.Main) {
            runCatching {
                mediaPlayer?.release()
                mediaPlayer = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setOnCompletionListener {
                        file.delete()
                        onComplete()
                    }
                    setOnErrorListener { _, _, _ ->
                        file.delete()
                        onComplete()
                        true
                    }
                    prepare()
                    start()
                }
            }.onFailure {
                file.delete()
                speakSystem(" ", onComplete)
            }
        }
    }

    private fun speakSystem(text: String, onComplete: () -> Unit) {
        val tts = systemTts
        if (tts == null || !systemReady) {
            onComplete()
            return
        }
        tts.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) { onComplete() }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { onComplete() }
            },
        )
        tts.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, "uz_utterance_${System.currentTimeMillis()}")
    }

    fun stop() {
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
