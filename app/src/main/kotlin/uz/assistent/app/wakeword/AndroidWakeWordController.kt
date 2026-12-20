package uz.assistent.app.wakeword

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow
import uz.assistent.core.R as CoreR
import uz.assistent.domain.ai.WakeWordController

@Singleton
class AndroidWakeWordController @Inject constructor(
    @ApplicationContext private val context: Context,
) : WakeWordController {

    override val isListening: StateFlow<Boolean> = WakeWordState.isListening
    override val isLoading: StateFlow<Boolean> = WakeWordState.isLoading
    override val lastError: StateFlow<String?> = WakeWordState.lastError

    override fun isKeywordAssetPresent(): Boolean = WakeWordService.hasKeywordAsset(context)

    override fun isModelPresent(type: uz.assistent.domain.ai.WakeWordEngineType): Boolean = when (type) {
        uz.assistent.domain.ai.WakeWordEngineType.PICOVOICE -> WakeWordService.hasKeywordAsset(context)
        uz.assistent.domain.ai.WakeWordEngineType.VOSK -> WakeWordService.hasVoskModel(context)
    }

    override fun isBatteryOptimizationIgnored(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    override fun start() {
        val intent = Intent(context, WakeWordService::class.java).apply {
            action = WakeWordService.ACTION_START
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure { error ->
            Log.w("WakeWordController", "Failed to start service: ${error.javaClass.simpleName}")
            WakeWordState.setError(context.getString(CoreR.string.wake_word_error_start))
        }
    }

    override fun stop() {
        val intent = Intent(context, WakeWordService::class.java).apply {
            action = WakeWordService.ACTION_STOP
        }
        runCatching {
            context.stopService(intent)
        }
        WakeWordState.setError(null)
        WakeWordState.setLoading(false)
        WakeWordState.setListening(false)
    }

    override fun pauseForVoiceCall() {
        if (!WakeWordState.isListening.value && !WakeWordState.isLoading.value) return
        val intent = Intent(context, WakeWordService::class.java).apply {
            action = WakeWordService.ACTION_PAUSE
        }
        runCatching {
            context.startService(intent)
        }
    }

    override fun resumeAfterVoiceCall() {
        val intent = Intent(context, WakeWordService::class.java).apply {
            action = WakeWordService.ACTION_RESUME
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WakeWordModule {
    @Binds
    abstract fun wakeWordController(impl: AndroidWakeWordController): WakeWordController
}
