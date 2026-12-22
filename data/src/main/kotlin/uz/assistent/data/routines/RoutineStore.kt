package uz.assistent.data.routines

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONObject

/** Doimiy fon agenti bajaradigan rejali vazifa. */
data class AgentRoutine(
    val id: String,
    val title: String,
    val prompt: String,
    val intervalMinutes: Int = 0,
    val nextRunAt: Long,
    val lastRunAt: Long = 0L,
    val lastResult: String = "",
    val enabled: Boolean = true,
)

/**
 * Rejali vazifalarni SharedPreferences'da saqlaydi va AlarmManager orqali
 * [ACTION_RUN_ROUTINE] broadcast'ini rejalashtiradi.
 */
@Singleton
class RoutineStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private fun prefs() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun all(): List<AgentRoutine> {
        val raw = prefs().getString(KEY_LIST, "[]").orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        AgentRoutine(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            prompt = o.optString("prompt"),
                            intervalMinutes = o.optInt("intervalMinutes", 0),
                            nextRunAt = o.optLong("nextRunAt", 0L),
                            lastRunAt = o.optLong("lastRunAt", 0L),
                            lastResult = o.optString("lastResult"),
                            enabled = o.optBoolean("enabled", true),
                        ),
                    )
                }
            }.filter { it.id.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun get(id: String): AgentRoutine? = all().firstOrNull { it.id == id }

    fun save(routine: AgentRoutine) {
        val list = all().toMutableList()
        val idx = list.indexOfFirst { it.id == routine.id }
        if (idx >= 0) list[idx] = routine else list += routine
        write(list)
    }

    fun delete(id: String) {
        write(all().filterNot { it.id == id })
    }

    fun deleteAll() {
        write(emptyList())
    }

    private fun write(list: List<AgentRoutine>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("prompt", r.prompt)
                    put("intervalMinutes", r.intervalMinutes)
                    put("nextRunAt", r.nextRunAt)
                    put("lastRunAt", r.lastRunAt)
                    put("lastResult", r.lastResult)
                    put("enabled", r.enabled)
                },
            )
        }
        prefs().edit().putString(KEY_LIST, arr.toString()).apply()
    }

    companion object {
        const val PREFS = "agent_routines"
        const val KEY_LIST = "list"
        const val ACTION_RUN_ROUTINE = "uz.assistent.app.ACTION_RUN_ROUTINE"
        const val EXTRA_ROUTINE_ID = "routine_id"

        fun scheduleAlarm(context: Context, routine: AgentRoutine) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = pendingIntent(context, routine.id, routine.nextRunAt)
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, routine.nextRunAt, pi) }
        }

        fun cancelAlarm(context: Context, routineId: String) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(ACTION_RUN_ROUTINE).setPackage(context.packageName)
            val pi = PendingIntent.getBroadcast(
                context,
                requestCode(routineId),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pi != null) {
                runCatching { am.cancel(pi) }
                runCatching { pi.cancel() }
            }
        }

        private fun pendingIntent(context: Context, routineId: String, requestTime: Long): PendingIntent {
            val intent = Intent(ACTION_RUN_ROUTINE).apply {
                setPackage(context.packageName)
                putExtra(EXTRA_ROUTINE_ID, routineId)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode(routineId),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun requestCode(routineId: String): Int = routineId.hashCode() and 0x7fffffff
    }
}
