package uz.assistent.app.wakeword

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import ai.picovoice.porcupine.PorcupineException
import ai.picovoice.porcupine.PorcupineManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import uz.assistent.app.MainActivity
import uz.assistent.app.R
import uz.assistent.core.R as CoreR
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.model.WakeWordConfig
import uz.assistent.domain.repository.SettingsRepository

/**
 * "Jarvis" uyg'otish so'zini Picovoice Porcupine orqali doimiy tinglaydigan Foreground Service.
 * - Ovoz yozuvi saqlanmaydi; faqat qurilma ichida uyg'otish so'zini aniqlash uchun ishlatiladi.
 * - Access key loglarda chiqarilmaydi va faqat SecureConfigRepository orqali o'qiladi.
 */
@AndroidEntryPoint
class WakeWordService : Service() {

    @Inject lateinit var configRepository: ConfigRepository
    @Inject lateinit var settingsRepository: SettingsRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var porcupineManager: PorcupineManager? = null
    private var isPausedForCall = false
    private var lastTriggerMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return when (intent?.action) {
            ACTION_STOP -> {
                if (intent.getBooleanExtra(EXTRA_DISABLE_SETTING, false)) {
                    serviceScope.launch { settingsRepository.setWakeWordEnabled(false) }
                }
                stopAndRelease()
                START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                pauseListening()
                START_NOT_STICKY
            }
            ACTION_RESUME -> {
                isPausedForCall = false
                startListeningOrFail()
            }
            ACTION_START, null -> {
                isPausedForCall = false
                startListeningOrFail()
            }
            else -> START_NOT_STICKY
        }
    }

    private fun startListeningOrFail(): Int {
        ensureChannels()

        if (!hasRecordAudioPermission()) {
            reportError(getString(CoreR.string.wake_word_mic_rationale))
            stopAndRelease()
            return START_NOT_STICKY
        }

        val accessKey = configRepository.wakeWord.value.accessKey.trim()
        if (accessKey.isEmpty()) {
            reportError(getString(CoreR.string.wake_word_missing_key))
            stopAndRelease()
            return START_NOT_STICKY
        }

        if (!hasKeywordAsset(this)) {
            reportError(getString(CoreR.string.wake_word_missing_ppn, WakeWordConfig.KEYWORD_ASSET_FILE))
            stopAndRelease()
            return START_NOT_STICKY
        }

        val ongoingNotification = buildOngoingNotification(getString(CoreR.string.wake_word_notif_listening))
        val startedForeground = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    ongoingNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, ongoingNotification)
            }
        }.onFailure { error ->
            Log.w(TAG, "Foreground service start failed: ${error.javaClass.simpleName}")
            reportError(getString(CoreR.string.wake_word_error_start))
            stopAndRelease()
        }.isSuccess

        if (!startedForeground) return START_NOT_STICKY

        if (porcupineManager != null) {
            WakeWordState.setListening(true)
            WakeWordState.setError(null)
            return START_STICKY
        }

        return try {
            val manager = PorcupineManager.Builder()
                .setAccessKey(accessKey)
                .setKeywordPath(WakeWordConfig.KEYWORD_ASSET_FILE)
                .setSensitivity(SENSITIVITY)
                .setErrorCallback { err ->
                    Log.w(TAG, "Porcupine runtime error: ${err.javaClass.simpleName}")
                    mainHandler.post {
                        reportError(getString(CoreR.string.wake_word_error_runtime))
                        stopAndRelease()
                    }
                }
                .build(applicationContext) { _ ->
                    mainHandler.post { onWakeWordDetected() }
                }
            manager.start()
            porcupineManager = manager
            WakeWordState.setListening(true)
            WakeWordState.setError(null)
            START_STICKY
        } catch (e: PorcupineException) {
            Log.w(TAG, "Porcupine init failed: ${e.javaClass.simpleName}")
            reportError(getString(CoreR.string.wake_word_error_init))
            stopAndRelease()
            START_NOT_STICKY
        } catch (e: SecurityException) {
            Log.w(TAG, "Microphone access denied: ${e.javaClass.simpleName}")
            reportError(getString(CoreR.string.wake_word_mic_rationale))
            stopAndRelease()
            START_NOT_STICKY
        } catch (e: Exception) {
            Log.w(TAG, "Unexpected wake word error: ${e.javaClass.simpleName}")
            reportError(getString(CoreR.string.wake_word_error_start))
            stopAndRelease()
            START_NOT_STICKY
        }
    }

    private fun onWakeWordDetected() {
        val now = System.currentTimeMillis()
        if (now - lastTriggerMs < TRIGGER_DEBOUNCE_MS) return
        lastTriggerMs = now

        // Ovozli qo'ng'iroq mikrofon bilan to'qnashmasligi uchun darhol bo'shatamiz.
        pauseListening()
        playShortChime()
        openVoiceCallScreen()
    }

    private fun pauseListening() {
        isPausedForCall = true
        releasePorcupine()
        WakeWordState.setListening(false)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(NOTIFICATION_ID, buildOngoingNotification(getString(CoreR.string.wake_word_notif_paused)))
    }

    private fun playShortChime() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
            mainHandler.postDelayed({ runCatching { tone.release() } }, 250L)
        }
    }

    private fun openVoiceCallScreen() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_WAKE_WORD_TRIGGER, true)
        }
        runCatching { startActivity(launchIntent) }
    }

    private fun releasePorcupine() {
        val manager = porcupineManager ?: return
        porcupineManager = null
        runCatching { manager.stop() }
        runCatching { manager.delete() }
    }

    private fun stopAndRelease() {
        isPausedForCall = false
        releasePorcupine()
        WakeWordState.setListening(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releasePorcupine()
        WakeWordState.setListening(false)
        mainHandler.removeCallbacksAndMessages(null)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun reportError(message: String) {
        WakeWordState.setError(message)
        WakeWordState.setListening(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannels()
        val tapIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val tapPi = PendingIntent.getActivity(
            this,
            ERROR_NOTIFICATION_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ERROR_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(getString(CoreR.string.wake_word_title))
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(tapPi)
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(ERROR_NOTIFICATION_ID, notification)
    }

    private fun buildOngoingNotification(text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_WAKE_WORD_TRIGGER, true)
        }
        val openPi = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, WakeWordService::class.java).apply {
            action = ACTION_STOP
            putExtra(EXTRA_DISABLE_SETTING, true)
        }
        val stopPi = PendingIntent.getService(
            this,
            NOTIFICATION_ID + 1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(getString(CoreR.string.wake_word_notif_listening))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPi)
            .addAction(0, getString(CoreR.string.chat_stop), stopPi)
            .build()
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(CoreR.string.wake_word_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(CoreR.string.wake_word_channel_desc)
                    setShowBadge(false)
                },
            )
        }
        if (nm.getNotificationChannel(CHANNEL_ERROR_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ERROR_ID,
                    getString(CoreR.string.wake_word_title),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
    }

    companion object {
        private const val TAG = "WakeWordService"
        private const val SENSITIVITY = 0.6f
        private const val TRIGGER_DEBOUNCE_MS = 1_500L

        const val ACTION_START = "uz.assistent.app.wakeword.ACTION_START"
        const val ACTION_STOP = "uz.assistent.app.wakeword.ACTION_STOP"
        const val ACTION_PAUSE = "uz.assistent.app.wakeword.ACTION_PAUSE"
        const val ACTION_RESUME = "uz.assistent.app.wakeword.ACTION_RESUME"
        const val EXTRA_DISABLE_SETTING = "extra_disable_setting"
        const val EXTRA_WAKE_WORD_TRIGGER = "extra_wake_word_trigger"

        private const val CHANNEL_ID = "wake_word_channel"
        private const val CHANNEL_ERROR_ID = "wake_word_error_channel"
        private const val NOTIFICATION_ID = 2042
        private const val ERROR_NOTIFICATION_ID = 2043

        fun hasKeywordAsset(context: Context): Boolean = runCatching {
            context.assets.list("")?.contains(WakeWordConfig.KEYWORD_ASSET_FILE) == true
        }.getOrDefault(false)
    }
}
