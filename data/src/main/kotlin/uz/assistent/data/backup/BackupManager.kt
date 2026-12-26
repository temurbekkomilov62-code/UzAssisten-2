package uz.assistent.data.backup

import android.content.Context
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import uz.assistent.core.ui.ReminderScheduler
import uz.assistent.core.ui.ReminderStore
import uz.assistent.data.db.AppDatabase
import uz.assistent.data.db.ConversationEntity
import uz.assistent.data.db.MemoryEntity
import uz.assistent.data.db.MessageEntity
import uz.assistent.data.db.SpaceEntity
import uz.assistent.data.routines.AgentRoutine
import uz.assistent.data.routines.RoutineStore
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.ThemeStyle
import uz.assistent.domain.repository.BackupRepository
import uz.assistent.domain.repository.SettingsRepository

/**
 * JSON zaxira nusxasi. Format Android ilova va Telegram mini-app uchun umumiy:
 * settings, conversations, messages (map: conversationId -> [...mix]), spaces,
 * memoryFacts, routines, reminders.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val settingsRepository: SettingsRepository,
) : BackupRepository {

    override suspend fun exportJson(): String {
        val chatDao = database.chatDao()
        val conversations = chatDao.allConversations()
        val messages = chatDao.allMessages()
        val spaces = database.spaceDao().all()
        val memory = database.memoryDao().all()
        val settings = settingsRepository.settings.first()
        val routines = RoutineStore(context).all()
        val reminders = ReminderStore.all(context)

        val root = JSONObject()
        root.put("version", 2)
        root.put("app", "UzAssisten")
        root.put("exportedAt", System.currentTimeMillis())
        root.put(
            "settings",
            JSONObject().apply {
                put("themeStyle", settings.themeStyle.name)
                put("darkMode", settings.darkMode.name)
                put("language", settings.language.name)
                put("responseLanguage", settings.responseLanguage.name)
                put("agentToolsEnabled", settings.agentToolsEnabled)
                put("webSearchFallbackEnabled", settings.webSearchFallbackEnabled)
                put("streamAnimationsEnabled", settings.streamAnimationsEnabled)
                put("autoSpeakReplies", settings.autoSpeakReplies)
                put("multiAgentEnabled", settings.multiAgentEnabled)
                put("autoRunAppActions", settings.autoRunAppActions)
                put("wakeWordEnabled", settings.wakeWordEnabled)
                put("screenIndicatorEnabled", settings.screenIndicatorEnabled)
            },
        )
        root.put(
            "conversations",
            JSONArray().apply {
                conversations.forEach { c ->
                    put(
                        JSONObject().apply {
                            put("id", c.id)
                            put("title", c.title)
                            put("pinned", c.pinned)
                            put("updatedAt", c.updatedAt)
                            if (c.spaceId != null) put("spaceId", c.spaceId)
                        },
                    )
                }
            },
        )
        val messagesMap = JSONObject()
        messages.groupBy { it.conversationId }.forEach { (convId, list) ->
            messagesMap.put(
                convId.toString(),
                JSONArray().apply {
                    list.forEach { m ->
                        put(
                            JSONObject().apply {
                                put("id", m.id)
                                put("conversationId", m.conversationId)
                                put("role", m.role)
                                put("content", m.content)
                                put("createdAt", m.createdAt)
                            },
                        )
                    }
                },
            )
        }
        root.put("messages", messagesMap)
        root.put(
            "spaces",
            JSONArray().apply {
                spaces.forEach { s ->
                    put(
                        JSONObject().apply {
                            put("id", s.id)
                            put("name", s.name)
                            put("description", s.description)
                            put("instructions", s.instructions)
                            put("defaultFocus", s.defaultFocus)
                            put("iconKey", s.iconKey)
                            put("isBuiltin", s.isBuiltin)
                            put("updatedAt", s.updatedAt)
                        },
                    )
                }
            },
        )
        root.put(
            "memoryFacts",
            JSONArray().apply {
                memory.forEach { m ->
                    put(
                        JSONObject().apply {
                            put("id", m.id)
                            put("fact", m.fact)
                            put("createdAt", m.createdAt)
                        },
                    )
                }
            },
        )
        root.put(
            "routines",
            JSONArray().apply {
                routines.forEach { r ->
                    put(
                        JSONObject().apply {
                            put("id", r.id)
                            put("title", r.title)
                            put("prompt", r.prompt)
                            put("intervalMinutes", r.intervalMinutes)
                            put("nextRunAt", r.nextRunAt)
                        },
                    )
                }
            },
        )
        root.put(
            "reminders",
            JSONArray().apply {
                reminders.forEach { r ->
                    put(
                        JSONObject().apply {
                            put("id", r.id)
                            put("title", r.title)
                            put("message", r.message)
                            put("triggerAt", r.triggerAt)
                        },
                    )
                }
            },
        )
        return root.toString(2)
    }

    override suspend fun importJson(raw: String): Int {
        val root = JSONObject(raw)
        val convArray = root.optJSONArray("conversations")
            ?: throw IllegalArgumentException("conversations topilmadi")
        val now = System.currentTimeMillis()

        val conversations = buildList {
            for (i in 0 until convArray.length()) {
                val o = convArray.optJSONObject(i) ?: continue
                val title = o.optString("title").ifBlank { "Suhbat" }
                add(
                    ConversationEntity(
                        id = o.optLong("id", 0L),
                        title = title,
                        pinned = o.optBoolean("pinned", false),
                        updatedAt = o.optLong("updatedAt", now),
                        spaceId = if (o.has("spaceId") && !o.isNull("spaceId")) o.optLong("spaceId") else null,
                    ),
                )
            }
        }

        val messages = buildList {
            val rawMessages = root.opt("messages")
            if (rawMessages is JSONArray) {
                for (i in 0 until rawMessages.length()) {
                    val o = rawMessages.optJSONObject(i) ?: continue
                    val convId = o.optLong("conversationId", 0L)
                    if (convId == 0L) continue
                    add(
                        MessageEntity(
                            id = o.optLong("id", 0L),
                            conversationId = convId,
                            role = o.optString("role", "user").ifBlank { "user" },
                            content = o.optString("content"),
                            createdAt = o.optLong("createdAt", now),
                        ),
                    )
                }
            } else if (rawMessages is JSONObject) {
                val keys = rawMessages.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val convId = key.toLongOrNull() ?: continue
                    val arr = rawMessages.optJSONArray(key) ?: continue
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(
                            MessageEntity(
                                id = o.optLong("id", 0L),
                                conversationId = convId,
                                role = o.optString("role", "user").ifBlank { "user" },
                                content = o.optString("content"),
                                createdAt = o.optLong("createdAt", now),
                            ),
                        )
                    }
                }
            }
        }

        val spaces = buildList {
            val arr = root.optJSONArray("spaces") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    SpaceEntity(
                        id = o.optLong("id", 0L),
                        name = o.optString("name").ifBlank { "Space" },
                        description = o.optString("description"),
                        instructions = o.optString("instructions").ifBlank { o.optString("systemInstructions") },
                        defaultFocus = o.optString("defaultFocus", "ALL").ifBlank { "ALL" },
                        iconKey = o.optString("iconKey").ifBlank { o.optString("iconName").ifBlank { "spark" } },
                        isBuiltin = o.optBoolean("isBuiltin", o.optBoolean("isBuiltIn", false)),
                        updatedAt = o.optLong("updatedAt", o.optLong("createdAt", now)),
                    ),
                )
            }
        }

        val memory = buildList {
            val arr = root.optJSONArray("memoryFacts") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val fact = o.optString("fact").ifBlank { o.optString("content") }
                if (fact.isBlank()) continue
                add(
                    MemoryEntity(
                        id = o.optLong("id", 0L),
                        fact = fact,
                        createdAt = o.optLong("createdAt", now),
                    ),
                )
            }
        }

        database.withTransaction {
            val chatDao = database.chatDao()
            chatDao.deleteAllMessages()
            chatDao.deleteAllConversations()
            if (conversations.isNotEmpty()) chatDao.insertConversations(conversations)
            if (messages.isNotEmpty()) chatDao.insertMessages(messages)
            val spaceDao = database.spaceDao()
            spaceDao.deleteAll()
            if (spaces.isNotEmpty()) spaceDao.insertAllReplace(spaces)
            val memoryDao = database.memoryDao()
            memoryDao.deleteAll()
            if (memory.isNotEmpty()) memoryDao.insertAll(memory)
        }

        root.optJSONObject("settings")?.let { applySettings(it) }
        restoreRoutines(root.optJSONArray("routines"))
        restoreReminders(root.optJSONArray("reminders"))
        return conversations.size
    }

    private suspend fun applySettings(s: JSONObject) {
        runCatching {
            if (s.has("responseLanguage")) {
                settingsRepository.setResponseLanguage(parseLanguage(s.optString("responseLanguage")))
            }
            if (s.has("language")) {
                settingsRepository.setLanguage(parseLanguage(s.optString("language")))
            }
            if (s.has("themeStyle")) {
                ThemeStyle.entries.firstOrNull { it.name == s.optString("themeStyle") }
                    ?.let { settingsRepository.setThemeStyle(it) }
            }
            if (s.has("darkMode")) {
                DarkMode.entries.firstOrNull { it.name == s.optString("darkMode") }
                    ?.let { settingsRepository.setDarkMode(it) }
            }
            if (s.has("agentToolsEnabled")) {
                settingsRepository.setAgentToolsEnabled(s.optBoolean("agentToolsEnabled", true))
            }
            if (s.has("webSearchFallbackEnabled")) {
                settingsRepository.setWebSearchFallbackEnabled(s.optBoolean("webSearchFallbackEnabled", true))
            }
            if (s.has("streamAnimationsEnabled")) {
                settingsRepository.setStreamAnimationsEnabled(s.optBoolean("streamAnimationsEnabled", true))
            }
            if (s.has("autoSpeakReplies")) {
                settingsRepository.setAutoSpeakReplies(s.optBoolean("autoSpeakReplies", false))
            }
            if (s.has("multiAgentEnabled")) {
                settingsRepository.setMultiAgentEnabled(s.optBoolean("multiAgentEnabled", false))
            }
            if (s.has("autoRunAppActions")) {
                settingsRepository.setAutoRunAppActions(s.optBoolean("autoRunAppActions", true))
            }
            if (s.has("wakeWordEnabled")) {
                settingsRepository.setWakeWordEnabled(s.optBoolean("wakeWordEnabled", false))
            }
            if (s.has("screenIndicatorEnabled")) {
                settingsRepository.setScreenIndicatorEnabled(s.optBoolean("screenIndicatorEnabled", true))
            }
        }
    }

    private fun parseLanguage(raw: String): AppLanguage = when (raw.trim().uppercase()) {
        "UZ" -> AppLanguage.UZ
        "RU" -> AppLanguage.RU
        "EN" -> AppLanguage.EN
        else -> AppLanguage.SYSTEM
    }

    private fun restoreRoutines(arr: JSONArray?) {
        if (arr == null) return
        val store = RoutineStore(context)
        store.all().forEach { RoutineStore.cancelAlarm(context, it.id) }
        store.deleteAll()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() }
            val title = o.optString("title").ifBlank { "Vazifa" }
            val prompt = o.optString("prompt")
            if (prompt.isBlank()) continue
            val nextRunAt = o.optLong("nextRunAt", System.currentTimeMillis() + 60_000L)
            val routine = AgentRoutine(
                id = id,
                title = title,
                prompt = prompt,
                intervalMinutes = o.optInt("intervalMinutes", 0),
                nextRunAt = nextRunAt,
            )
            store.save(routine)
            RoutineStore.scheduleAlarm(context, routine)
        }
    }

    private fun restoreReminders(arr: JSONArray?) {
        if (arr == null) return
        ReminderStore.clear(context)
        val now = System.currentTimeMillis()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val triggerAt = o.optLong("triggerAt", 0L)
            if (triggerAt <= now) continue
            val title = o.optString("title").ifBlank { "UzAssistent Eslatma" }
            val message = o.optString("message").ifBlank { o.optString("body").ifBlank { title } }
            ReminderScheduler.schedule(context, triggerAt, title, message)
        }
    }
}
