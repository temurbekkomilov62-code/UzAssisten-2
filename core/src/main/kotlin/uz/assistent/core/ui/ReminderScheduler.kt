package uz.assistent.core.ui

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object ReminderScheduler {
    const val ACTION_SHOW_REMINDER = "uz.assistent.app.ACTION_SHOW_REMINDER"
    const val CHANNEL_ID = "uz_smart_reminders"
    const val EXTRA_TITLE = "reminder_title"
    const val EXTRA_MESSAGE = "reminder_message"
    const val EXTRA_ID = "reminder_id"

    fun reminderId(triggerAtMillis: Long, title: String): Int =
        ((triggerAtMillis / 1000L) xor title.hashCode().toLong()).toInt()

    fun ensureChannel(context: Context, channelName: String, channelDesc: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    channelName,
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = channelDesc
                    enableVibration(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun schedule(
        context: Context,
        triggerAtMillis: Long,
        title: String,
        message: String,
    ): Int {
        val id = reminderId(triggerAtMillis, title)
        val intent = Intent(ACTION_SHOW_REMINDER).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_MESSAGE, message)
            putExtra(EXTRA_ID, id)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val safeTrigger = triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 5_000L)
        am?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
        ReminderStore.save(context, SavedReminder(id, title, message, triggerAtMillis))
        return id
    }

    fun cancel(context: Context, id: Int) {
        val intent = Intent(ACTION_SHOW_REMINDER).setPackage(context.packageName)
        val pi = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            runCatching { am?.cancel(pi) }
            runCatching { pi.cancel() }
        }
    }
}
