package uz.assistent.app.routine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import dagger.hilt.android.AndroidEntryPoint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import uz.assistent.app.MainActivity
import uz.assistent.app.R
import uz.assistent.core.R as CoreR
import uz.assistent.data.routines.AgentRoutine
import uz.assistent.data.routines.RoutineStore
import uz.assistent.domain.ai.MemoryRepository
import uz.assistent.domain.ai.PipelineFactory
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.PromptContext
import uz.assistent.domain.model.PromptLang
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.pipeline.PipelineEvent
import uz.assistent.domain.repository.SettingsRepository

/**
 * Doimiy fon agenti: rejali vazifani AI pipeline orqali bajaradi, natijani
 * bildirishnoma qilib chiqaradi va keyingi ishga tushishni rejalashtiradi.
 */
@AndroidEntryPoint
class BackgroundAgentService : Service() {

    @Inject lateinit var routineStore: RoutineStore
    @Inject lateinit var pipelineFactory: PipelineFactory
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var memoryRepository: MemoryRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_RUN) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val routineId = intent.getStringExtra(RoutineStore.EXTRA_ROUTINE_ID).orEmpty()
        val routine = routineStore.get(routineId)
        if (routine == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        startAsForeground(routine)
        scope.launch {
            try {
                runRoutine(routine)
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground(routine: AgentRoutine) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(getString(CoreR.string.background_agent_running))
            .setContentText(routine.title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent())
            .build()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    FOREGROUND_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(FOREGROUND_ID, notification)
            }
        }
    }

    private suspend fun runRoutine(routine: AgentRoutine) {
        val now = System.currentTimeMillis()
        val answer = runCatching { executeRoutine(routine) }.getOrElse { err ->
            "Xatolik: ${err.message ?: err.javaClass.simpleName}"
        }.trim().ifBlank { "Javob olinmadi." }

        val nextRunAt = if (routine.intervalMinutes > 0) {
            now + routine.intervalMinutes * 60_000L
        } else {
            0L
        }
        if (nextRunAt > 0L) {
            val updated = routine.copy(
                nextRunAt = nextRunAt,
                lastRunAt = now,
                lastResult = answer.take(1000),
                enabled = true,
            )
            routineStore.save(updated)
            RoutineStore.scheduleAlarm(this, updated)
        } else {
            routineStore.delete(routine.id)
        }
        notifyResult(routine, answer)
    }

    private suspend fun executeRoutine(routine: AgentRoutine): String {
        val pipeline = pipelineFactory.create()
            ?: return "AI provayder sozlanmagan. Sozlamalarda API kalit kiriting."
        val settings = settingsRepository.settings.first()
        val lang = when (settings.language) {
            AppLanguage.UZ -> PromptLang.UZ
            AppLanguage.RU -> PromptLang.RU
            AppLanguage.EN -> PromptLang.EN
            AppLanguage.SYSTEM -> when (Locale.getDefault().language) {
                "ru" -> PromptLang.RU
                "en" -> PromptLang.EN
                else -> PromptLang.UZ
            }
        }
        val memoryText = runCatching {
            memoryRepository.snapshot().joinToString("\n") { "- ${it.fact}" }
        }.getOrDefault("")
        val account = runCatching {
            settingsRepository.accountProfile.first().toPromptSummary()
        }.getOrDefault("")
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm (EEEE)", Locale.getDefault()).format(Date())
        val ctx = PromptContext(
            date = date,
            language = lang,
            memory = memoryText,
            accountSummary = account,
            screenAgentSummary = "Fon rejimida ishlayapti; ekranni boshqarish vositalari mavjud emas.",
        )
        val out = StringBuilder()
        pipeline.run(
            history = emptyList(),
            question = routine.prompt,
            mode = SearchMode.QUICK,
            ctx = ctx,
        ).collect { event ->
            if (event is PipelineEvent.Token) out.append(event.text)
        }
        return out.toString()
    }

    private fun notifyResult(routine: AgentRoutine, answer: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val notification = NotificationCompat.Builder(this, RESULT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(routine.title)
            .setContentText(answer)
            .setStyle(NotificationCompat.BigTextStyle().bigText(answer))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent())
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(RESULT_BASE_ID + (routine.id.hashCode() and 0x3ff), notification)
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(CoreR.string.background_agent_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(CoreR.string.background_agent_channel_desc)
                    setShowBadge(false)
                },
            )
        }
        if (nm.getNotificationChannel(RESULT_CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    RESULT_CHANNEL_ID,
                    getString(CoreR.string.background_agent_result_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = getString(CoreR.string.background_agent_channel_desc)
                },
            )
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_RUN = "uz.assistent.app.routine.ACTION_RUN"
        private const val CHANNEL_ID = "background_agent"
        private const val RESULT_CHANNEL_ID = "background_agent_result"
        private const val FOREGROUND_ID = 3100
        private const val RESULT_BASE_ID = 3200
    }
}
