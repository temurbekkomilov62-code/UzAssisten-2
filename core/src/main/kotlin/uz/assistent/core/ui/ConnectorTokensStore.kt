package uz.assistent.core.ui

import android.content.Context
import org.json.JSONObject

/** Uchinchi tomon xizmatlari (Notion, Slack, Spotify, Telegram, Instagram, Google) tokenlari. */
data class ConnectorTokens(
    val notionToken: String = "",
    val slackToken: String = "",
    val spotifyToken: String = "",
    val telegramBotToken: String = "",
    val telegramDefaultChatId: String = "",
    val instagramToken: String = "",
    val googleToken: String = "",
)

/** Ulagich tokenlarini SharedPreferences'da saqlaydi. */
object ConnectorTokensStore {
    private const val PREFS = "connector_tokens"
    private const val KEY = "tokens"

    fun get(context: Context): ConnectorTokens {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "{}").orEmpty()
        return runCatching {
            val o = JSONObject(raw)
            ConnectorTokens(
                notionToken = o.optString("notionToken"),
                slackToken = o.optString("slackToken"),
                spotifyToken = o.optString("spotifyToken"),
                telegramBotToken = o.optString("telegramBotToken"),
                telegramDefaultChatId = o.optString("telegramDefaultChatId"),
                instagramToken = o.optString("instagramToken"),
                googleToken = o.optString("googleToken"),
            )
        }.getOrDefault(ConnectorTokens())
    }

    fun save(context: Context, tokens: ConnectorTokens) {
        val o = JSONObject().apply {
            put("notionToken", tokens.notionToken)
            put("slackToken", tokens.slackToken)
            put("spotifyToken", tokens.spotifyToken)
            put("telegramBotToken", tokens.telegramBotToken)
            put("telegramDefaultChatId", tokens.telegramDefaultChatId)
            put("instagramToken", tokens.instagramToken)
            put("googleToken", tokens.googleToken)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, o.toString()).apply()
    }

    fun has(context: Context, key: (ConnectorTokens) -> String): Boolean =
        key(get(context)).isNotBlank()
}
