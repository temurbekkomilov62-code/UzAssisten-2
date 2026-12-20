package uz.assistent.domain.ai

import kotlinx.coroutines.flow.StateFlow

/** "Jarvis" uyg'otish so'zi foreground xizmatini boshqarish interfeysi. */
interface WakeWordController {
    val isListening: StateFlow<Boolean>
    val lastError: StateFlow<String?>
    fun isKeywordAssetPresent(): Boolean
    fun isModelPresent(type: WakeWordEngineType): Boolean = isKeywordAssetPresent()
    fun isBatteryOptimizationIgnored(): Boolean
    fun start()
    fun stop()
    fun pauseForVoiceCall()
    fun resumeAfterVoiceCall()
}
