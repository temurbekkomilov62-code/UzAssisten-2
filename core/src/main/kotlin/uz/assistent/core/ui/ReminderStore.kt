package uz.assistent.core.ui

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Saqlangan eslatma: [id] — AlarmManager/PendingIntent request kodi bilan bir xil. */
data class SavedReminder(
    val id: Int,
    val title: String,
    val message: String,
    val triggerAt: Long,
)

/** Eslatmalar ro'yxatini SharedPreferences'da saqlaydi (kelajakdagi vaqti bo'yicha saraladi). */
object ReminderStore {
    private const val PREFS = "smart_reminders"
    private const val KEY_LIST = "list"

    fun all(context: Context): List<SavedReminder> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LIST, "[]").orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val triggerAt = o.optLong("triggerAt", 0L)
                    if (triggerAt <= 0L) continue
                    add(
                        SavedReminder(
                            id = o.optInt("id"),
                            title = o.optString("title"),
                            message = o.optString("message"),
                            triggerAt = triggerAt,
                        ),
                    )
                }
            }.sortedBy { it.triggerAt }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, reminder: SavedReminder) {
        val list = all(context).filterNot { it.id == reminder.id } + reminder
        write(context, list)
    }

    fun delete(context: Context, id: Int) {
        ReminderScheduler.cancel(context, id)
        write(context, all(context).filterNot { it.id == id })
    }

    fun clear(context: Context) {
        write(context, emptyList())
    }

    private fun write(context: Context, list: List<SavedReminder>) {
        val arr = JSONArray()
        list.sortedBy { it.triggerAt }.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("message", r.message)
                    put("triggerAt", r.triggerAt)
                },
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, arr.toString())
            .apply()
    }
}
