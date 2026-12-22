package uz.assistent.app.wakeword

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import ai.picovoice.porcupine.PorcupineException
import ai.picovoice.porcupine.PorcupineManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import uz.assistent.core.R as CoreR
import uz.assistent.data.voice.VoskModelUtils
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.WakeWordEngine
import uz.assistent.domain.ai.WakeWordEngineStatus
import uz.assistent.domain.ai.WakeWordEngineType
import uz.assistent.domain.model.WakeWordConfig
import uz.assistent.domain.tools.VoskWakeWordMatcher

private const val TAG = "WakeWordEngines"
private const val PORCUPINE_SENSITIVITY = 0.6f

@Singleton
class PorcupineWakeWordEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val configRepository: ConfigRepository,
) : WakeWordEngine {

    override val type: WakeWordEngineType = WakeWordEngineType.PICOVOICE
    override val displayName: String = "Picovoice Porcupine (kalitli)"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var porcupineManager: PorcupineManager? = null

    override fun checkStatus(): WakeWordEngineStatus {
        val key = configRepository.wakeWord.value.accessKey.trim()
        if (key.isEmpty()) {
            return WakeWordEngineStatus(
                isAvailable = false,
                missingReason = context.getString(CoreR.string.wake_word_missing_key),
            )
        }
        if (!WakeWordService.hasKeywordAsset(context)) {
            return WakeWordEngineStatus(
                isAvailable = false,
                missingReason = context.getString(CoreR.string.wake_word_missing_ppn, WakeWordConfig.KEYWORD_ASSET_FILE),
            )
        }
        return WakeWordEngineStatus(isAvailable = true, missingReason = null)
    }

    override fun start(onDetected: () -> Unit, onError: (String) -> Unit): Boolean {
        stop()
        val status = checkStatus()
        if (!status.isAvailable) {
            onError(status.missingReason ?: context.getString(CoreR.string.wake_word_error_start))
            return false
        }
        val key = configRepository.wakeWord.value.accessKey.trim()
        val sensitivity = configRepository.wakeWord.value.sensitivity
            .coerceIn(WakeWordConfig.MIN_SENSITIVITY, WakeWordConfig.MAX_SENSITIVITY)
        return try {
            val manager = PorcupineManager.Builder()
                .setAccessKey(key)
                .setKeywordPath(WakeWordConfig.KEYWORD_ASSET_FILE)
                .setSensitivity(sensitivity)
                .setErrorCallback { err ->
                    Log.w(TAG, "Porcupine runtime error: ${err.javaClass.simpleName}")
                    mainHandler.post {
                        onError(context.getString(CoreR.string.wake_word_error_runtime))
                    }
                }
                .build(context) { _ ->
                    mainHandler.post { onDetected() }
                }
            manager.start()
            porcupineManager = manager
            true
        } catch (e: PorcupineException) {
            Log.w(TAG, "Porcupine init error: ${e.message}")
            onError(context.getString(CoreR.string.wake_word_error_init))
            false
        } catch (e: Exception) {
            Log.w(TAG, "Porcupine start error: ${e.message}")
            onError(context.getString(CoreR.string.wake_word_error_start))
            false
        }
    }

    override fun stop() {
        val manager = porcupineManager ?: return
        porcupineManager = null
        runCatching { manager.stop() }
        runCatching { manager.delete() }
    }
}

@Singleton
class VoskGrammarWakeWordEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val configRepository: ConfigRepository,
) : WakeWordEngine {

    override val type: WakeWordEngineType = WakeWordEngineType.VOSK
    override val displayName: String = "Vosk grammar rejimi (kalitsiz)"

    private val json = Json { ignoreUnknownKeys = true }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var model: Model? = null
    private var speechService: SpeechService? = null
    private var lastTriggerMs = 0L

    override fun checkStatus(): WakeWordEngineStatus {
        val modelPath = VoskModelUtils.resolveModelPath(context, WakeWordConfig.VOSK_WAKE_MODEL_DIR)
            ?: VoskModelUtils.resolveModelPath(context, WakeWordConfig.VOSK_STT_MODEL_DIR)
        return if (modelPath != null) {
            WakeWordEngineStatus(isAvailable = true, missingReason = null)
        } else {
            WakeWordEngineStatus(
                isAvailable = false,
                missingReason = "Vosk modeli topilmadi (${WakeWordConfig.VOSK_WAKE_MODEL_DIR})",
            )
        }
    }

    override fun start(onDetected: () -> Unit, onError: (String) -> Unit): Boolean {
        stop()
        val status = checkStatus()
        if (!status.isAvailable) {
            onError(status.missingReason ?: "Vosk modeli topilmadi")
            return false
        }
        val modelPath = VoskModelUtils.resolveModelPath(context, WakeWordConfig.VOSK_WAKE_MODEL_DIR)
            ?: VoskModelUtils.resolveModelPath(context, WakeWordConfig.VOSK_STT_MODEL_DIR)
            ?: return false

        return try {
            val loadedModel = Model(modelPath)
            model = loadedModel
            // Grammar array containing "jarvis" and "[unk]"
            val grammarJson = VoskWakeWordMatcher.GRAMMAR_JSON
            val recognizer = Recognizer(loadedModel, 16000.0f, grammarJson)
            val service = SpeechService(recognizer, 16000.0f)
            service.startListening(
                object : RecognitionListener {
                    override fun onPartialResult(hypothesis: String?) {
                        checkForWakeWord(hypothesis, onDetected, isPartial = true)
                    }

                    override fun onResult(hypothesis: String?) {
                        checkForWakeWord(hypothesis, onDetected, isPartial = false)
                    }

                    override fun onFinalResult(hypothesis: String?) {
                        checkForWakeWord(hypothesis, onDetected, isPartial = false)
                    }

                    override fun onError(exception: java.lang.Exception?) {
                        Log.w(TAG, "Vosk recognition error: ${exception?.message}")
                        mainHandler.post {
                            onError(exception?.message ?: "Vosk xatosi")
                        }
                    }

                    override fun onTimeout() = Unit
                },
            )
            speechService = service
            true
        } catch (e: IOException) {
            Log.w(TAG, "Vosk init error: ${e.message}")
            onError("Vosk modelini yuklashda xatolik: ${e.message}")
            false
        } catch (e: Exception) {
            Log.w(TAG, "Vosk start error: ${e.message}")
            onError("Vosk ishga tushmadi: ${e.message}")
            false
        }
    }

    private fun checkForWakeWord(hypothesisJson: String?, onDetected: () -> Unit, isPartial: Boolean) {
        if (hypothesisJson.isNullOrBlank()) return
        val sensitivity = configRepository.wakeWord.value.sensitivity
        if (!VoskWakeWordMatcher.matchesWakeWord(hypothesisJson, sensitivity, isPartial)) return
        val now = System.currentTimeMillis()
        if (now - lastTriggerMs > VoskWakeWordMatcher.DEFAULT_DEBOUNCE_MS) {
            lastTriggerMs = now
            mainHandler.post { onDetected() }
        }
    }

    override fun stop() {
        val service = speechService
        speechService = null
        runCatching {
            service?.stop()
            service?.shutdown()
        }
        val loaded = model
        model = null
        runCatching { loaded?.close() }
    }
}
