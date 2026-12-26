package uz.assistent.data.tools

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uz.assistent.core.ui.ConnectorTokensStore
import uz.assistent.core.ui.CustomConnectorStore
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.ToolResult

private val extCallJson = Json { ignoreUnknownKeys = true }

/** Foydalanuvchi qo'shgan maxsus Webhook / REST API ulagichni ishga tushirish. */
class CustomConnectorCallTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "custom_connector_call"
    override val description = "Foydalanuvchi qo'shgan maxsus Webhook / REST API ulagichni ishga tushirish (Sozlamalar -> Ulagichlar bo'limida qo'shilgan)"
    override val parametersHint = "{\"name\": \"Ulagich nomi\", \"payload\": \"{\\\"text\\\": \\\"salom\\\"}\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val name = (args["name"] ?: args["connector"] ?: args["id"] ?: "").trim()
        if (name.isBlank()) return@withContext ToolResult("Ulagich nomi kerak.", "", "Xato")
        val connector = CustomConnectorStore.find(context, name)
            ?: return@withContext ToolResult(
                "\"$name\" nomli maxsus ulagich topilmadi. Sozlamalar -> Ulagichlar bo'limida qo'shing.",
                name,
                "Topilmadi",
            )
        if (!connector.enabled) {
            return@withContext ToolResult("\"${connector.name}\" ulagichi o'chirilgan.", connector.name, "O'chirilgan")
        }
        val url = connector.url.trim().let { raw ->
            if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
        }
        if (url == "https://" || url.isBlank()) {
            return@withContext ToolResult("\"${connector.name}\" ulagichining URL manzili noto'g'ri.", connector.name, "Xato")
        }
        val method = connector.method.trim().uppercase().let { if (it == "GET") "GET" else "POST" }
        val rawPayload = (args["payload"] ?: args["body"] ?: "").trim()
        val bodyJson = if (rawPayload.isNotBlank()) {
            runCatching {
                extCallJson.parseToJsonElement(rawPayload).toString()
            }.getOrElse {
                buildJsonObject { put("text", rawPayload) }.toString()
            }
        } else {
            buildJsonObject {
                put("source", "UzAssistent")
                put("connector", connector.name)
            }.toString()
        }
        runCatching {
            val builder = Request.Builder().url(url).header("User-Agent", "UzAssistent/1.0")
            if (connector.authHeader.isNotBlank()) builder.header("Authorization", connector.authHeader.trim())
            if (method == "POST") {
                builder.header("Content-Type", "application/json")
                builder.post(bodyJson.toRequestBody("application/json".toMediaType()))
            } else {
                builder.get()
            }
            client.newCall(builder.build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty().take(1200)
                CustomConnectorStore.save(
                    context,
                    connector.copy(
                        lastTestedAt = System.currentTimeMillis(),
                        lastStatus = "HTTP ${resp.code}",
                    ),
                )
                if (resp.isSuccessful) {
                    ToolResult(
                        "Ulagich \"${connector.name}\" bajarildi (HTTP ${resp.code}). Javob: ${text.take(600)}",
                        connector.name,
                        "HTTP ${resp.code}",
                    )
                } else {
                    ToolResult(
                        "Ulagich \"${connector.name}\" xato qaytardi (HTTP ${resp.code}): ${text.take(300)}",
                        connector.name,
                        "HTTP ${resp.code}",
                    )
                }
            }
        }.getOrElse { e ->
            ToolResult("Ulagich xatosi: ${e.message}", connector.name, "Xato")
        }
    }
}

/** Telegram Bot xabarlari va Chat ID larni o'qish (mini app dagi telegram_updates bilan bir xil). */
class TelegramUpdatesTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "telegram_updates"
    override val description = "Ulangan Telegram Bot xabarlari va Chat ID larni o'qish (Telegram bot token kerak)"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).telegramBotToken.trim()
        if (token.isBlank()) {
            return@withContext ToolResult(
                "Telegram Bot token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.",
                "Telegram",
                "Token yo'q",
            )
        }
        runCatching {
            val meReq = Request.Builder().url("https://api.telegram.org/bot$token/getMe").build()
            val meRaw = client.newCall(meReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext ToolResult("Telegram HTTP ${resp.code}: ${body.take(180)}", "Telegram", "Xato")
                body
            }
            val meJson = runCatching { extCallJson.parseToJsonElement(meRaw).jsonObject }.getOrNull()
            if (meJson?.get("ok")?.jsonPrimitive?.contentOrNull == "false") {
                return@withContext ToolResult(
                    "Telegram Bot xatosi: ${meJson["description"]?.jsonPrimitive?.contentOrNull.orEmpty()}",
                    "Telegram",
                    "Xato",
                )
            }
            val bot = meJson?.get("result")?.jsonObject
            val botUsername = bot?.get("username")?.jsonPrimitive?.contentOrNull.orEmpty()
            val updReq = Request.Builder().url("https://api.telegram.org/bot$token/getUpdates?limit=12").build()
            val updRaw = client.newCall(updReq).execute().use { resp -> resp.body?.string().orEmpty() }
            val updJson = runCatching { extCallJson.parseToJsonElement(updRaw).jsonObject }.getOrNull()
            val updates = updJson?.get("result")?.jsonArray
            val lines = updates?.mapNotNull { el ->
                val msg = runCatching {
                    val o = el.jsonObject
                    (o["message"] ?: o["channel_post"])?.jsonObject
                }.getOrNull() ?: return@mapNotNull null
                val chat = runCatching { msg["chat"]?.jsonObject }.getOrNull()
                val from = runCatching { msg["from"]?.jsonObject }.getOrNull()
                val chatId = chat?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
                val sender = listOfNotNull(
                    from?.get("first_name")?.jsonPrimitive?.contentOrNull,
                    from?.get("last_name")?.jsonPrimitive?.contentOrNull,
                ).joinToString(" ").ifBlank {
                    from?.get("username")?.jsonPrimitive?.contentOrNull
                        ?: chat?.get("title")?.jsonPrimitive?.contentOrNull
                        ?: chat?.get("username")?.jsonPrimitive?.contentOrNull
                        ?: "Foydalanuvchi"
                }
                val text = msg["text"]?.jsonPrimitive?.contentOrNull
                    ?: msg["caption"]?.jsonPrimitive?.contentOrNull
                    ?: "[Media xabar]"
                "- [$chatId] $sender: $text"
            }.orEmpty()
            val output = if (lines.isNotEmpty()) {
                "Bot: @${botUsername.ifBlank { "telegram" }}\nSo'nggi xabarlar:\n${lines.joinToString("\n")}"
            } else {
                "Bot @${botUsername.ifBlank { "telegram" }} faol, hozircha yangi xabar yo'q."
            }
            ToolResult(output, "@${botUsername.ifBlank { "telegram" }}", "${updates?.size ?: 0} ta xabar")
        }.getOrElse { e -> ToolResult("Telegram xatosi: ${e.message}", "Telegram", "Xato") }
    }
}

/** Telegram Bot orqali xabar yuborish (mini app dagi telegram_send nomi bilan). */
class TelegramSendTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "telegram_send"
    override val description = "Telegram Bot orqali chat yoki kanalga xabar yuborish (Telegram bot token kerak)"
    override val parametersHint = "{\"chat_id\": \"123456789 yoki @kanal\", \"text\": \"Salom!\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val tokens = ConnectorTokensStore.get(context)
        val token = tokens.telegramBotToken.trim()
        if (token.isBlank()) {
            return@withContext ToolResult(
                "Telegram Bot token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.",
                "Telegram",
                "Token yo'q",
            )
        }
        val chatId = (args["chat_id"] ?: args["chatId"] ?: args["target"] ?: tokens.telegramDefaultChatId).trim()
        val text = (args["text"] ?: args["message"] ?: args["body"] ?: "").trim()
        if (chatId.isBlank() || text.isBlank()) {
            return@withContext ToolResult("chat_id va matn kerak.", "Telegram", "Xato")
        }
        runCatching {
            val payload = buildJsonObject { put("chat_id", chatId); put("text", text) }.toString()
            val req = Request.Builder()
                .url("https://api.telegram.org/bot$token/sendMessage")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val ok = runCatching {
                    extCallJson.parseToJsonElement(raw).jsonObject["ok"]?.jsonPrimitive?.content == "true"
                }.getOrNull() == true
                ToolResult(
                    if (ok) "Telegram xabar yuborildi ($chatId)." else "Telegram xatosi: ${raw.take(180)}",
                    "$chatId • ${text.take(40)}",
                    if (ok) "Yuborildi" else "Xato",
                )
            }
        }.getOrElse { e -> ToolResult("Telegram xatosi: ${e.message}", chatId, "Xato") }
    }
}
