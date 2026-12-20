package uz.assistent.app.wakeword

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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

/**
 * Vosk offline uyg'otish so'zi dvigateli (asosiy variant).
 * - Model faylini faqat Dispatchers.IO da yuklaydi (UI qotmaydi).
 * - Grammar rejimi: ["jarvis", "[unk]"].
 * - Sezgirlik (confidence) chegara va 1.5s debounce bilan noto'g'ri uyg'onishlarni kamaytiradi.
 * - Hech qanday ovoz yozuvi diskka saqlanmaydi.
 */
@Singleton
class VoskWakeWordEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val configRepository: ConfigRepository,
) : WakeWordEngine {

    override val type: WakeWordEngineType = WakeWordEngineType.VOSK
    override val displayName: String = "Vosk (offline, asosiy)"

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val generation = AtomicInteger(0)

    @Volatile private var loadJob: Job? = null
    @Volatile private var model: Model? = null
    @Volatile private var speechService: SpeechService? = null
    @Volatile private var lastTriggerMs = 0L

    /**
     * Faqat fayl mavjudligini tekshiradi (asset ochish/yuklashni main thread'da bajarmaydi).
     */
    override fun checkStatus(): WakeWordEngineStatus {
        val present = VoskModelUtils.isModelPresent(context, WakeWordConfig.VOSK_WAKE_MODEL_DIR) ||
            VoskModelUtils.isModelPresent(context, WakeWordConfig.VOSK_STT_MODEL_DIR)
        return if (present) {
            WakeWordEngineStatus(isAvailable = true, missingReason = null)
        } else {
            WakeWordEngineStatus(
                isAvailable = false,
                missingReason = context.getString(
                    CoreR.string.wake_word_missing_vosk_model,
                    WakeWordConfig.VOSK_WAKE_MODEL_DIR,
                ),
            )
        }
    }

    override fun start(onDetected: () -> Unit, onError: (String) -> Unit): Boolean =
        startAsync(
            onLoading = {},
            onStarted = {},
            onDetected = onDetected,
            onError = onError,
        )

    fun startAsync(
        onLoading: () -> Unit,
        onStarted: () -> Unit,
        onDetected: () -> Unit,
        onError: (String) -> Unit,
    ): Boolean {
        stop()
        val status = checkStatus()
        if (!status.isAvailable) {
            onError(status.missingReason ?: context.getString(CoreR.string.wake_word_missing_vosk_model, WakeWordConfig.VOSK_WAKE_MODEL_DIR))
            return false
        }

        val myGen = generation.incrementAndGet()
        mainHandler.post { onLoading() }

        loadJob = engineScope.launch {
            var loadedModel: Model? = null
            var service: SpeechService? = null
            try {
                val modelPath = VoskModelUtils.resolveModelPath(context, WakeWordConfig.VOSK_WAKE_MODEL_DIR)
                    ?: VoskModelUtils.resolveModelPath(context, WakeWordConfig.VOSK_STT_MODEL_DIR)

                if (myGen != generation.get()) return@launch
                if (modelPath == null) {
                    val missingMsg = context.getString(
                        CoreR.string.wake_word_missing_vosk_model,
                        WakeWordConfig.VOSK_WAKE_MODEL_DIR,
                    )
                    mainHandler.post {
                        if (myGen == generation.get()) onError(missingMsg)
                    }
                    return@launch
                }

                loadedModel = Model(modelPath)
                if (myGen != generation.get()) {
                    runCatching { loadedModel.close() }
                    return@launch
                }

                val recognizer = Recognizer(loadedModel, SAMPLE_RATE, VoskWakeWordMatcher.GRAMMAR_JSON).apply {
                    setWords(true)
                }
                service = SpeechService(recognizer, SAMPLE_RATE)

                if (myGen != generation.get()) {
                    runCatching { service.shutdown() }
                    runCatching { loadedModel.close() }
                    return@launch
                }

                model = loadedModel
                speechService = service

                service.startListening(
                    object : RecognitionListener {
                        override fun onPartialResult(hypothesis: String?) {
                            if (myGen != generation.get()) return
                            checkHypothesis(hypothesis, isPartial = true, myGen = myGen, onDetected = onDetected)
                        }

                        override fun onResult(hypothesis: String?) {
                            if (myGen != generation.get()) return
                            checkHypothesis(hypothesis, isPartial = false, myGen = myGen, onDetected = onDetected)
                        }

                        override fun onFinalResult(hypothesis: String?) {
                            if (myGen != generation.get()) return
                            checkHypothesis(hypothesis, isPartial = false, myGen = myGen, onDetected = onDetected)
                        }

                        override fun onError(exception: Exception?) {
                            if (myGen != generation.get()) return
                            Log.w(TAG, "Vosk recognition error: ${exception?.javaClass?.simpleName}")
                            mainHandler.post {
                                if (myGen == generation.get()) {
                                    onError(context.getString(CoreR.string.wake_word_error_runtime))
                                }
                            }
                        }

                        override fun onTimeout() = Unit
                    },
                )

                mainHandler.post {
                    if (myGen == generation.get()) onStarted()
                }
            } catch (e: IOException) {
                Log.w(TAG, "Vosk model load IO error: ${e.javaClass.simpleName}")
                runCatching { service?.shutdown() }
                runCatching { loadedModel?.close() }
                clearResourcesIfOwner(service, loadedModel)
                mainHandler.post {
                    if (myGen == generation.get()) {
                        onError(context.getString(CoreR.string.wake_word_error_vosk_load))
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Vosk start error: ${e.javaClass.simpleName}")
                runCatching { service?.shutdown() }
                runCatching { loadedModel?.close() }
                clearResourcesIfOwner(service, loadedModel)
                mainHandler.post {
                    if (myGen == generation.get()) {
                        onError(context.getString(CoreR.string.wake_word_error_start))
                    }
                }
            }
        }
        return true
    }

    private fun checkHypothesis(
        hypothesisJson: String?,
        isPartial: Boolean,
        myGen: Int,
        onDetected: () -> Unit,
    ) {
        val sensitivity = configRepository.wakeWord.value.sensitivity
        if (!VoskWakeWordMatcher.matchesWakeWord(hypothesisJson, sensitivity, isPartial)) return

        val now = System.currentTimeMillis()
        if (now - lastTriggerMs < VoskWakeWordMatcher.DEFAULT_DEBOUNCE_MS) return
        lastTriggerMs = now
        mainHandler.post {
            if (myGen == generation.get()) onDetected()
        }
    }

    private fun clearResourcesIfOwner(service: SpeechService?, loadedModel: Model?) {
        if (speechService === service) speechService = null
        if (model === loadedModel) model = null
    }

    override fun stop() {
        generation.incrementAndGet()
        loadJob?.cancel()
        loadJob = null
        val service = speechService
        speechService = null
        val loaded = model
        model = null
        runCatching {
            service?.stop()
            service?.shutdown()
        }
        runCatching { loaded?.close() }
    }

    companion object {
        private const val TAG = "VoskWakeWordEngine"
        private const val SAMPLE_RATE = 16000.0f
    }
}
