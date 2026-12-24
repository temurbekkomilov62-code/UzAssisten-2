package uz.assistent.app.wakeword

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import uz.assistent.domain.ai.WakeWordController

/**
 * "Jarvis" wake word o'chirildi (Vosk va Picovoice olib tashlandi).
 * Ovozli muloqot faqat mikrofon tugmasini bosib Google xizmati orqali boshlanadi.
 */
@Singleton
class AndroidWakeWordController @Inject constructor() : WakeWordController {

    override val isListening: StateFlow<Boolean> = MutableStateFlow(false)
    override val isLoading: StateFlow<Boolean> = MutableStateFlow(false)
    override val lastError: StateFlow<String?> = MutableStateFlow(null)

    override fun isKeywordAssetPresent(): Boolean = false

    override fun isModelPresent(type: uz.assistent.domain.ai.WakeWordEngineType): Boolean = false

    override fun isBatteryOptimizationIgnored(): Boolean = true

    override fun start() = Unit

    override fun stop() = Unit

    override fun pauseForVoiceCall() = Unit

    override fun resumeAfterVoiceCall() = Unit
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WakeWordModule {
    @Binds
    abstract fun wakeWordController(impl: AndroidWakeWordController): WakeWordController
}
