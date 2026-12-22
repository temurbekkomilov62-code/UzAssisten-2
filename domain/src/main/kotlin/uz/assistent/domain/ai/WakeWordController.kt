package uz.assistent.domain.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** "Jarvis" uyg'otish so'zi foreground xizmatini boshqarish interfeysi. */
interface WakeWordController {
    val isListening: StateFlow<Boolean>
    val isLoading: StateFlow<Boolean> get() = NO_LOADING
    val lastError: StateFlow<String?>
    fun isKeywordAssetPresent(): Boolean
    fun isModelPresent(type: WakeWordEngineType): Boolean = isKeywordAssetPresent()
    fun isBatteryOptimizationIgnored(): Boolean
    fun start()
    fun stop()
    fun pauseForVoiceCall()
    fun resumeAfterVoiceCall()

    companion object {
        private val NO_LOADING: StateFlow<Boolean> = MutableStateFlow(false)
    }
}
