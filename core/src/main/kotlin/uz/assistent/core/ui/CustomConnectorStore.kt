package uz.assistent.core.ui

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Foydalanuvchi qo'shgan maxsus Webhook / REST ulagichi. */
data class CustomConnector(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val description: String = "",
    val url: String = "",
    val method: String = "POST",
    val authHeader: String = "",
    val enabled: Boolean = true,
    val lastTestedAt: Long = 0L,
    val lastStatus: String = "",
)

/** Maxsus Webhook / REST ulagichlarini SharedPreferences'da saqlaydi. */
object CustomConnectorStore {
    private const val PREFS = "custom_connectors"
    private const val KEY = "connectors"

    fun all(context: Context): List<CustomConnector> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "[]").orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                CustomConnector(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    name = o.optString("name"),
                    description = o.optString("description"),
                    url = o.optString("url"),
                    method = o.optString("method", "POST").ifBlank { "POST" },
                    authHeader = o.optString("authHeader"),
                    enabled = o.optBoolean("enabled", true),
                    lastTestedAt = o.optLong("lastTestedAt", 0L),
                    lastStatus = o.optString("lastStatus"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, connector: CustomConnector) {
        val list = all(context).filterNot { it.id == connector.id } + connector
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("description", c.description)
                    put("url", c.url)
                    put("method", c.method)
                    put("authHeader", c.authHeader)
                    put("enabled", c.enabled)
                    put("lastTestedAt", c.lastTestedAt)
                    put("lastStatus", c.lastStatus)
                },
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    fun delete(context: Context, id: String) {
        val list = all(context).filterNot { it.id == id }
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("description", c.description)
                    put("url", c.url)
                    put("method", c.method)
                    put("authHeader", c.authHeader)
                    put("enabled", c.enabled)
                    put("lastTestedAt", c.lastTestedAt)
                    put("lastStatus", c.lastStatus)
                },
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    fun find(context: Context, query: String): CustomConnector? {
        val q = query.trim().lowercase()
        if (q.isBlank()) return null
        val list = all(context)
        return list.firstOrNull { it.id == query.trim() }
            ?: list.firstOrNull { it.name.lowercase() == q }
            ?: list.firstOrNull { it.name.lowercase().contains(q) }
    }
}
