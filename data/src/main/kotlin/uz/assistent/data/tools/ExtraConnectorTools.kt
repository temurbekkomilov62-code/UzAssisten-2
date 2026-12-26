package uz.assistent.data.tools

import android.content.Context
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.Locale
import java.util.zip.Inflater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uz.assistent.core.ui.ConnectorTokens
import uz.assistent.core.ui.ConnectorTokensStore
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.ToolResult

private val extJson = Json { ignoreUnknownKeys = true }

private fun xEnc(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

private fun xObj(raw: String): JsonObject? =
    runCatching { extJson.parseToJsonElement(raw).jsonObject }.getOrNull()

private fun xArr(raw: String, key: String): JsonArray =
    runCatching { extJson.parseToJsonElement(raw).jsonObject[key]?.jsonArray }.getOrNull() ?: JsonArray(emptyList())

private fun JsonElement.xStr(key: String): String =
    runCatching { this.jsonObject[key]?.jsonPrimitive?.contentOrNull.orEmpty() }.getOrDefault("")

private fun xCall(
    client: OkHttpClient,
    url: String,
    method: String = "GET",
    body: String? = null,
    headers: Map<String, String> = emptyMap(),
    contentType: String = "application/json",
): Pair<Int, String> {
    val builder = Request.Builder().url(url).header("User-Agent", "UzAssistent/1.0")
    headers.forEach { (k, v) -> builder.header(k, v) }
    val noBody = method == "GET" || method == "DELETE"
    if (noBody) {
        builder.method(method, null)
    } else if (body != null) {
        builder.method(method, body.toRequestBody(contentType.toMediaType()))
    } else {
        builder.method(method, "".toRequestBody(null))
    }
    client.newCall(builder.build()).execute().use { resp ->
        return resp.code to resp.body?.string().orEmpty()
    }
}

private fun googleTokenOf(tokens: ConnectorTokens): String =
    tokens.googleToken.trim().removePrefix("Bearer ").trim()

private fun googleCallExt(
    client: OkHttpClient,
    token: String,
    url: String,
    method: String = "GET",
    body: String? = null,
): Pair<Int, String> = xCall(
    client,
    url,
    method,
    body,
    mapOf("Authorization" to "Bearer $token"),
)

private fun googleErrExt(code: Int, raw: String): String = when (code) {
    401 -> "Google token yaroqsiz yoki muddati tugagan (401). Sozlamalar -> Ulagichlar bo'limida yangilang."
    403 -> "Google ruxsati yetarli emas (403). Token'ga kerakli ruxsat (scope) berilganini tekshiring: ${raw.take(160)}"
    else -> "Google API xatosi (HTTP $code): ${raw.take(180)}"
}

private fun tokenMissing(name: String): ToolResult =
    ToolResult("$name token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", name, "Token yo'q")

private fun normDue(raw: String): String? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    return when {
        Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(clean) -> "${clean}T00:00:00.000Z"
        clean.endsWith("Z") -> clean
        Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}").matches(clean) -> "${clean}:00.000Z".replace(":00.000Z:00.000Z", ":00.000Z")
        else -> clean
    }
}

// ==================== GOOGLE EXTRAS ====================

class GoogleDocsAppendTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_docs_append"
    override val description = "Google Docs hujjatining oxiriga matn qo'shish (Google token kerak)"
    override val parametersHint = "{\"documentId\": \"doc_id\", \"text\": \"Qo'shiladigan matn\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleTokenOf(ConnectorTokensStore.get(context))
        if (token.isBlank()) return@withContext tokenMissing("Google")
        val id = (args["documentId"] ?: args["id"] ?: "").trim()
        val text = (args["text"] ?: args["content"] ?: "").trim()
        if (id.isBlank() || text.isBlank()) return@withContext ToolResult("documentId va text kerak.", "", "Xato")
        val payload = buildJsonObject {
            putJsonArray("requests") {
                add(buildJsonObject {
                    putJsonObject("insertText") {
                        putJsonObject("endOfSegmentLocation") {}
                        put("text", "\n$text")
                    }
                })
            }
        }.toString()
        runCatching {
            val (code, raw) = googleCallExt(
                client, token,
                "https://docs.googleapis.com/v1/documents/${xEnc(id)}:batchUpdate",
                "POST", payload,
            )
            if (code !in 200..299) return@withContext ToolResult(googleErrExt(code, raw), id, "Xato")
            ToolResult("Google Docs hujjatiga matn qo'shildi (${text.length} belgi).", id, "Qo'shildi")
        }.getOrElse { e -> ToolResult("Docs xatosi: ${e.message}", id, "Xato") }
    }
}

class GoogleSheetsUpdateTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_sheets_update"
    override val description = "Google Sheets jadvalida ma'lum kataklarni yangilash (Google token kerak)"
    override val parametersHint = "{\"spreadsheetId\": \"sheet_id\", \"range\": \"Sheet1!A1:B1\", \"values\": \"Qiymat1, Qiymat2\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleTokenOf(ConnectorTokensStore.get(context))
        if (token.isBlank()) return@withContext tokenMissing("Google")
        val id = (args["spreadsheetId"] ?: args["id"] ?: "").trim()
        val range = (args["range"] ?: "").trim()
        val rawVals = (args["values"] ?: "").trim()
        if (id.isBlank() || range.isBlank() || rawVals.isBlank()) {
            return@withContext ToolResult("spreadsheetId, range va values kerak.", id, "Xato")
        }
        val values = rawVals.split(",").map { it.trim() }
        val payload = buildJsonObject { putJsonArray("values") { add(buildJsonArray { values.forEach { add(it) } }) } }.toString()
        runCatching {
            val (code, raw) = googleCallExt(
                client, token,
                "https://sheets.googleapis.com/v4/spreadsheets/${xEnc(id)}/values/${xEnc(range)}?valueInputOption=USER_ENTERED",
                "PUT", payload,
            )
            if (code !in 200..299) return@withContext ToolResult(googleErrExt(code, raw), id, "Xato")
            val updated = runCatching { xObj(raw)?.get("updatedCells")?.jsonPrimitive?.contentOrNull }.getOrNull() ?: "?"
            ToolResult("Google Sheets yangilandi ($range): ${values.joinToString(" | ")} (kataklar: $updated).", range, "Yangilandi")
        }.getOrElse { e -> ToolResult("Sheets xatosi: ${e.message}", id, "Xato") }
    }
}

class GoogleDriveDeleteTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_drive_delete"
    override val description = "Google Drive faylini id bo'yicha o'chirish (Google token kerak)"
    override val parametersHint = "{\"fileId\": \"drive_file_id\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleTokenOf(ConnectorTokensStore.get(context))
        if (token.isBlank()) return@withContext tokenMissing("Google")
        val fileId = (args["fileId"] ?: args["id"] ?: "").trim()
        if (fileId.isBlank()) return@withContext ToolResult("fileId kerak.", "", "Xato")
        runCatching {
            val (code, raw) = googleCallExt(client, token, "https://www.googleapis.com/drive/v3/files/${xEnc(fileId)}", "DELETE")
            if (code !in 200..299) return@withContext ToolResult(googleErrExt(code, raw), fileId, "Xato")
            ToolResult("Google Drive fayli o'chirildi: $fileId", fileId, "O'chirildi")
        }.getOrElse { e -> ToolResult("Drive o'chirish xatosi: ${e.message}", fileId, "Xato") }
    }
}

class GoogleDriveRenameTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_drive_rename"
    override val description = "Google Drive faylini qayta nomlash (Google token kerak)"
    override val parametersHint = "{\"fileId\": \"drive_file_id\", \"name\": \"yangi_nom.txt\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleTokenOf(ConnectorTokensStore.get(context))
        if (token.isBlank()) return@withContext tokenMissing("Google")
        val fileId = (args["fileId"] ?: args["id"] ?: "").trim()
        val name = (args["name"] ?: args["newName"] ?: "").trim()
        if (fileId.isBlank() || name.isBlank()) return@withContext ToolResult("fileId va name kerak.", "", "Xato")
        val payload = buildJsonObject { put("name", name) }.toString()
        runCatching {
            val (code, raw) = googleCallExt(
                client, token,
                "https://www.googleapis.com/drive/v3/files/${xEnc(fileId)}?fields=id,name",
                "PATCH", payload,
            )
            if (code !in 200..299) return@withContext ToolResult(googleErrExt(code, raw), fileId, "Xato")
            ToolResult("Google Drive fayli nomi yangilandi: $name", name, "Yangilandi")
        }.getOrElse { e -> ToolResult("Drive nomlash xatosi: ${e.message}", fileId, "Xato") }
    }
}

class CalendarUpdateEventTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "calendar_update_event"
    override val description = "Google Calendar tadbirini tahrirlash: nom, vaqt yoki izohini o'zgartirish (Google token kerak)"
    override val parametersHint = "{\"eventId\": \"event_id\", \"summary\": \"Yangi nom\", \"startIso\": \"2026-12-25T10:00:00+05:00\", \"description\": \"Izoh\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleTokenOf(ConnectorTokensStore.get(context))
        if (token.isBlank()) return@withContext tokenMissing("Google")
        val eventId = (args["eventId"] ?: args["id"] ?: "").trim()
        if (eventId.isBlank()) return@withContext ToolResult("eventId kerak.", "", "Xato")
        val summary = (args["summary"] ?: args["title"] ?: "").trim()
        val start = (args["startIso"] ?: args["start"] ?: "").trim()
        val end = (args["endIso"] ?: args["end"] ?: "").trim()
        val description = (args["description"] ?: args["notes"] ?: "").trim()
        val patch = buildJsonObject {
            if (summary.isNotBlank()) put("summary", summary)
            if (description.isNotBlank()) put("description", description)
            if (start.isNotBlank()) putJsonObject("start") { put("dateTime", start) }
            if (end.isNotBlank()) putJsonObject("end") { put("dateTime", end) }
        }.toString()
        if (patch == "{}") return@withContext ToolResult("O'zgartirish uchun summary, startIso yoki description kerak.", eventId, "Xato")
        runCatching {
            val (code, raw) = googleCallExt(
                client, token,
                "https://www.googleapis.com/calendar/v3/calendars/primary/events/${xEnc(eventId)}",
                "PATCH", patch,
            )
            if (code !in 200..299) return@withContext ToolResult(googleErrExt(code, raw), eventId, "Xato")
            val updatedSummary = runCatching { xObj(raw)?.get("summary")?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty().ifBlank { summary }
            ToolResult("Calendar tadbiri yangilandi: $updatedSummary", updatedSummary, "Yangilandi")
        }.getOrElse { e -> ToolResult("Calendar xatosi: ${e.message}", eventId, "Xato") }
    }
}

class CalendarDeleteEventTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "calendar_delete_event"
    override val description = "Google Calendar tadbirini o'chirish (Google token kerak)"
    override val parametersHint = "{\"eventId\": \"event_id\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleTokenOf(ConnectorTokensStore.get(context))
        if (token.isBlank()) return@withContext tokenMissing("Google")
        val eventId = (args["eventId"] ?: args["id"] ?: "").trim()
        if (eventId.isBlank()) return@withContext ToolResult("eventId kerak.", "", "Xato")
        runCatching {
            val (code, raw) = googleCallExt(
                client, token,
                "https://www.googleapis.com/calendar/v3/calendars/primary/events/${xEnc(eventId)}",
                "DELETE",
            )
            if (code !in 200..299) return@withContext ToolResult(googleErrExt(code, raw), eventId, "Xato")
            ToolResult("Calendar tadbiri o'chirildi: $eventId", eventId, "O'chirildi")
        }.getOrElse { e -> ToolResult("Calendar xatosi: ${e.message}", eventId, "Xato") }
    }
}

private fun gmailHeaderOf(headers: JsonArray, name: String): String {
    val lower = name.lowercase()
    return headers.firstOrNull { el ->
        el.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.lowercase() == lower
    }?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull.orEmpty()
}

class GmailReplyTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "gmail_reply"
    override val description = "Gmail xatiga javob yuborish (messageId bo'yicha; Google token kerak)"
    override val parametersHint = "{\"messageId\": \"gmail_message_id\", \"body\": \"Javob matni\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleTokenOf(ConnectorTokensStore.get(context))
        if (token.isBlank()) return@withContext tokenMissing("Google")
        val messageId = (args["messageId"] ?: args["id"] ?: "").trim()
        val body = (args["body"] ?: args["text"] ?: "").trim()
        if (messageId.isBlank() || body.isBlank()) return@withContext ToolResult("messageId va body kerak.", "", "Xato")
        runCatching {
            val (metaCode, metaRaw) = googleCallExt(
                client, token,
                "https://gmail.googleapis.com/gmail/v1/users/me/messages/${xEnc(messageId)}?format=metadata&metadataHeaders=From&metadataHeaders=Subject&metadataHeaders=Message-ID",
            )
            if (metaCode !in 200..299) return@withContext ToolResult(googleErrExt(metaCode, metaRaw), messageId, "Xato")
            val meta = xObj(metaRaw)
            val threadId = meta?.get("threadId")?.jsonPrimitive?.contentOrNull.orEmpty()
            val headers = runCatching {
                meta?.get("payload")?.jsonObject?.get("headers")?.jsonArray ?: JsonArray(emptyList())
            }.getOrDefault(JsonArray(emptyList()))
            val to = gmailHeaderOf(headers, "From")
            val subjectRaw = gmailHeaderOf(headers, "Subject").ifBlank { "Xabar" }
            val subject = if (subjectRaw.startsWith("Re:", ignoreCase = true)) subjectRaw else "Re: $subjectRaw"
            val origId = gmailHeaderOf(headers, "Message-ID")
            val subjectEnc = Base64.encodeToString(subject.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val mime = buildString {
                append("To: ").append(to).append("\r\n")
                append("Subject: =?UTF-8?B?").append(subjectEnc).append("?=\r\n")
                if (origId.isNotBlank()) {
                    append("In-Reply-To: ").append(origId).append("\r\n")
                    append("References: ").append(origId).append("\r\n")
                }
                append("MIME-Version: 1.0\r\n")
                append("Content-Type: text/plain; charset=UTF-8\r\n\r\n")
                append(body)
            }
            val raw = Base64.encodeToString(
                mime.toByteArray(Charsets.UTF_8),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
            )
            val payload = buildJsonObject {
                put("raw", raw)
                if (threadId.isNotBlank()) put("threadId", threadId)
            }.toString()
            val (code, rawResp) = googleCallExt(
                client, token,
                "https://gmail.googleapis.com/gmail/v1/users/me/messages/send",
                "POST", payload,
            )
            if (code !in 200..299) return@withContext ToolResult(googleErrExt(code, rawResp), to, "Xato")
            ToolResult("Gmail javobi yuborildi: $to ($subject)", to, "Yuborildi")
        }.getOrElse { e -> ToolResult("Gmail xatosi: ${e.message}", messageId, "Xato") }
    }
}

class GoogleTasksListTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_tasks_list"
    override val description = "Google Tasks vazifalari ro'yxatini ko'rish (Google token kerak)"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleTokenOf(ConnectorTokensStore.get(context))
        if (token.isBlank()) return@withContext tokenMissing("Google")
        runCatching {
            val (code, raw) = googleCallExt(
                client, token,
                "https://tasks.googleapis.com/v1/lists/@default/tasks?showCompleted=false&maxResults=20",
            )
            if (code !in 200..299) return@withContext ToolResult(googleErrExt(code, raw), "Google Tasks", "Xato")
            val items = xArr(raw, "items")
            if (items.isEmpty()) return@withContext ToolResult("Google Tasks'da faol vazifalar yo'q.", "Google Tasks", "Bo'sh")
            val lines = items.take(20).map { t ->
                val due = t.xStr("due").take(10)
                "- ${t.xStr("title").ifBlank { "Nomsiz" }} [id: ${t.xStr("id")}]${if (due.isNotBlank()) " (muddat: $due)" else ""}"
            }.joinToString("\n")
            ToolResult("Google Tasks (${items.size} ta):\n$lines", "Google Tasks", "${items.size} ta")
        }.getOrElse { e -> ToolResult("Tasks xatosi: ${e.message}", "Google Tasks", "Xato") }
    }
}

class GoogleTasksCreateTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_tasks_create"
    override val description = "Google Tasks'ga yangi vazifa qo'shish (Google token kerak)"
    override val parametersHint = "{\"title\": \"Hisobot tayyorlash\", \"notes\": \"Izoh\", \"due\": \"2026-12-30\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleTokenOf(ConnectorTokensStore.get(context))
        if (token.isBlank()) return@withContext tokenMissing("Google")
        val title = (args["title"] ?: args["text"] ?: args["task"] ?: "").trim()
        if (title.isBlank()) return@withContext ToolResult("title kerak.", "", "Xato")
        val notes = (args["notes"] ?: args["description"] ?: "").trim()
        val due = normDue(args["due"] ?: args["dueDate"] ?: "")
        val payload = buildJsonObject {
            put("title", title)
            if (notes.isNotBlank()) put("notes", notes)
            if (due != null) put("due", due)
        }.toString()
        runCatching {
            val (code, raw) = googleCallExt(
                client, token,
                "https://tasks.googleapis.com/v1/lists/@default/tasks",
                "POST", payload,
            )
            if (code !in 200..299) return@withContext ToolResult(googleErrExt(code, raw), title, "Xato")
            val id = xObj(raw)?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
            ToolResult("Google Tasks vazifasi qo'shildi: $title${if (id.isNotBlank()) " [id: $id]" else ""}", title, "Qo'shildi")
        }.getOrElse { e -> ToolResult("Tasks xatosi: ${e.message}", title, "Xato") }
    }
}

class YoutubeSearchTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "youtube_search"
    override val description = "YouTube'dan video qidirish (Google token kerak)"
    override val parametersHint = "{\"query\": \"o'zbek qo'shiqlari\", \"limit\": \"5\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleTokenOf(ConnectorTokensStore.get(context))
        if (token.isBlank()) return@withContext tokenMissing("Google")
        val query = (args["query"] ?: args["q"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (query.isBlank()) return@withContext ToolResult("Qidiruv matni kerak.", "", "Xato")
        val limit = (args["limit"]?.toIntOrNull() ?: 5).coerceIn(1, 10)
        val url = "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=$limit&q=${xEnc(query)}"
        runCatching {
            val (code, raw) = googleCallExt(client, token, url)
            if (code !in 200..299) return@withContext ToolResult(googleErrExt(code, raw), query, "Xato")
            val items = xArr(raw, "items")
            if (items.isEmpty()) return@withContext ToolResult("YouTube'da natija topilmadi.", query, "Bo'sh")
            val lines = items.map { it ->
                val vid = it.xStr("id").ifBlank { runCatching { it.jsonObject["id"]?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull.orEmpty() }.getOrDefault("") }
                val sn = it.jsonObject["snippet"]?.jsonObject
                val title = sn?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty()
                val channel = sn?.get("channelTitle")?.jsonPrimitive?.contentOrNull.orEmpty()
                "- $title ($channel) https://youtu.be/$vid"
            }.joinToString("\n")
            ToolResult("YouTube natijalari:\n$lines", query, "${items.size} ta video")
        }.getOrElse { e -> ToolResult("YouTube xatosi: ${e.message}", query, "Xato") }
    }
}

// ==================== INSTAGRAM EXTRAS ====================

private fun igTokenOf(context: Context): String = ConnectorTokensStore.get(context).instagramToken.trim()

private fun igFail(code: Int, raw: String): String {
    val msg = runCatching { xObj(raw)?.get("error")?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
    return when (code) {
        401 -> "Instagram token yaroqsiz yoki muddati tugagan (401). Sozlamalar -> Ulagichlar bo'limida yangilang."
        else -> "Instagram API xatosi (HTTP $code): ${msg.ifBlank { raw.take(180) }}"
    }
}

class InstagramCommentsListTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "instagram_comments_list"
    override val description = "Instagram postining izohlarini ko'rish (Instagram Graph token kerak)"
    override val parametersHint = "{\"mediaId\": \"post_id\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = igTokenOf(context)
        if (token.isBlank()) return@withContext tokenMissing("Instagram Graph")
        val mediaId = (args["mediaId"] ?: args["id"] ?: "").trim()
        if (mediaId.isBlank()) return@withContext ToolResult("mediaId kerak (post id).", "", "Xato")
        val url = "https://graph.instagram.com/${xEnc(mediaId)}/comments?fields=${xEnc("id,text,username,timestamp")}&limit=20&access_token=${xEnc(token)}"
        runCatching {
            val (code, raw) = xCall(client, url)
            if (code !in 200..299) return@withContext ToolResult(igFail(code, raw), mediaId, "Xato")
            val data = xArr(raw, "data")
            if (data.isEmpty()) return@withContext ToolResult("Postda izohlar yo'q.", mediaId, "Bo'sh")
            val lines = data.map { c ->
                "- @${c.xStr("username")}: ${c.xStr("text")} [id: ${c.xStr("id")}]"
            }.joinToString("\n")
            ToolResult("Instagram izohlari (${data.size} ta):\n$lines", mediaId, "${data.size} ta izoh")
        }.getOrElse { e -> ToolResult("Instagram xatosi: ${e.message}", mediaId, "Xato") }
    }
}

class InstagramCommentAddTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "instagram_comment_add"
    override val description = "Instagram postiga izoh yozish (Instagram Graph token kerak)"
    override val parametersHint = "{\"mediaId\": \"post_id\", \"text\": \"Ajoyib post!\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = igTokenOf(context)
        if (token.isBlank()) return@withContext tokenMissing("Instagram Graph")
        val mediaId = (args["mediaId"] ?: args["id"] ?: "").trim()
        val text = (args["text"] ?: args["message"] ?: args["comment"] ?: "").trim()
        if (mediaId.isBlank() || text.isBlank()) return@withContext ToolResult("mediaId va text kerak.", "", "Xato")
        runCatching {
            val url = "https://graph.instagram.com/${xEnc(mediaId)}/comments?access_token=${xEnc(token)}"
            val (code, raw) = xCall(client, url, "POST", "message=${xEnc(text)}", contentType = "application/x-www-form-urlencoded")
            if (code !in 200..299) return@withContext ToolResult(igFail(code, raw), mediaId, "Xato")
            val id = xObj(raw)?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
            ToolResult("Instagram postiga izoh yozildi: \"$text\"${if (id.isNotBlank()) " [id: $id]" else ""}", mediaId, "Yozildi")
        }.getOrElse { e -> ToolResult("Instagram xatosi: ${e.message}", mediaId, "Xato") }
    }
}

class InstagramPostInsightsTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "instagram_post_insights"
    override val description = "Instagram postining statistikasini ko'rish: ko'rishlar, qamrov, layklar, izohlar (Instagram Graph token kerak)"
    override val parametersHint = "{\"mediaId\": \"post_id\", \"metric\": \"impressions,reach,likes,comments,shares\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = igTokenOf(context)
        if (token.isBlank()) return@withContext tokenMissing("Instagram Graph")
        val mediaId = (args["mediaId"] ?: args["id"] ?: "").trim()
        if (mediaId.isBlank()) return@withContext ToolResult("mediaId kerak (post id).", "", "Xato")
        val metric = (args["metric"] ?: "impressions,reach,likes,comments,shares").trim()
        val url = "https://graph.instagram.com/${xEnc(mediaId)}/insights?metric=${xEnc(metric)}&access_token=${xEnc(token)}"
        runCatching {
            val (code, raw) = xCall(client, url)
            if (code !in 200..299) return@withContext ToolResult(igFail(code, raw), mediaId, "Xato")
            val data = xArr(raw, "data")
            val lines = data.map { el ->
                val name = el.xStr("name")
                val value = runCatching {
                    el.jsonObject["values"]?.jsonArray?.firstOrNull()?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull.orEmpty()
                }.getOrDefault("")
                "- $name: $value"
            }.joinToString("\n")
            ToolResult("Instagram post statistikasi:\n${lines.ifBlank { raw.take(300) }}", mediaId, "${data.size} ko'rsatkich")
        }.getOrElse { e -> ToolResult("Instagram xatosi: ${e.message}", mediaId, "Xato") }
    }
}

class InstagramSendDmTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "instagram_send_dm"
    override val description = "Instagram Direct orqali xabar yuborish (foydalanuvchi Instagram ID si kerak; Instagram token kerak)"
    override val parametersHint = "{\"recipient\": \"instagram_user_id\", \"text\": \"Salom!\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = igTokenOf(context)
        if (token.isBlank()) return@withContext tokenMissing("Instagram Graph")
        val recipient = (args["recipient"] ?: args["recipientId"] ?: args["to"] ?: "").trim()
        val text = (args["text"] ?: args["message"] ?: "").trim()
        if (recipient.isBlank() || text.isBlank()) {
            return@withContext ToolResult("recipient (Instagram foydalanuvchi ID) va text kerak.", "", "Xato")
        }
        val payload = buildJsonObject {
            putJsonObject("recipient") { put("id", recipient) }
            putJsonObject("message") { put("text", text) }
        }.toString()
        runCatching {
            val url = "https://graph.instagram.com/me/messages?access_token=${xEnc(token)}"
            val (code, raw) = xCall(client, url, "POST", payload)
            if (code !in 200..299) return@withContext ToolResult(igFail(code, raw), recipient, "Xato")
            ToolResult("Instagram Direct xabari yuborildi ($recipient).", recipient, "Yuborildi")
        }.getOrElse { e -> ToolResult("Instagram xatosi: ${e.message}", recipient, "Xato") }
    }
}

// ==================== SPOTIFY EXTRAS ====================

private fun spotifyCall(
    client: OkHttpClient,
    token: String,
    url: String,
    method: String = "GET",
    body: String? = null,
): Pair<Int, String> = xCall(client, url, method, body, mapOf("Authorization" to "Bearer $token"))

private fun spotifyErr(code: Int, raw: String): String = when (code) {
    401 -> "Spotify token yaroqsiz yoki muddati tugagan (401). Sozlamalar -> Ulagichlar bo'limida yangilang."
    403 -> "Spotify Premium obunasi yoki qo'shimcha ruxsat kerak (403): ${raw.take(160)}"
    else -> "Spotify API xatosi (HTTP $code): ${raw.take(180)}"
}

class SpotifySearchTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "spotify_search"
    override val description = "Spotify'dan qo'shiq qidirish (Spotify token kerak)"
    override val parametersHint = "{\"query\": \"qo'shiq nomi\", \"limit\": \"5\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).spotifyToken.trim()
        if (token.isBlank()) return@withContext tokenMissing("Spotify")
        val query = (args["query"] ?: args["q"] ?: args.values.firstOrNull().orEmpty()).trim()
        if (query.isBlank()) return@withContext ToolResult("Qidiruv matni kerak.", "", "Xato")
        val limit = (args["limit"]?.toIntOrNull() ?: 5).coerceIn(1, 10)
        val url = "https://api.spotify.com/v1/search?q=${xEnc(query)}&type=track&limit=$limit"
        runCatching {
            val (code, raw) = spotifyCall(client, token, url)
            if (code !in 200..299) return@withContext ToolResult(spotifyErr(code, raw), query, "Xato")
            val items = runCatching {
                extJson.parseToJsonElement(raw).jsonObject["tracks"]?.jsonObject?.get("items")?.jsonArray
            }.getOrNull() ?: JsonArray(emptyList())
            if (items.isEmpty()) return@withContext ToolResult("Spotify'da qo'shiq topilmadi.", query, "Bo'sh")
            val lines = items.map { tr ->
                val name = tr.xStr("name")
                val artists = runCatching {
                    tr.jsonObject["artists"]?.jsonArray?.mapNotNull { it.xStr("name").ifBlank { null } }?.joinToString(", ")
                }.getOrNull().orEmpty()
                "- $name — $artists [uri: ${tr.xStr("uri")}]"
            }.joinToString("\n")
            ToolResult("Spotify natijalari:\n$lines", query, "${items.size} ta qo'shiq")
        }.getOrElse { e -> ToolResult("Spotify xatosi: ${e.message}", query, "Xato") }
    }
}

class SpotifyPlayTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "spotify_play"
    override val description = "Spotify'da qo'shiq yoki pleylistni ijro etishni boshlash (uri: spotify:track:...; Spotifiy token kerak)"
    override val parametersHint = "{\"uri\": \"spotify:track:4uLU6hMCjMI75M1A2tKUQC\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).spotifyToken.trim()
        if (token.isBlank()) return@withContext tokenMissing("Spotify")
        val uri = (args["uri"] ?: args["url"] ?: "").trim()
        val payload = if (uri.isBlank()) null else buildJsonObject { putJsonArray("uris") { add(uri) } }.toString()
        runCatching {
            val (code, raw) = spotifyCall(client, token, "https://api.spotify.com/v1/me/player/play", "PUT", payload)
            if (code !in 200..299 && code != 204) return@withContext ToolResult(spotifyErr(code, raw), "Spotify", "Xato")
            ToolResult(
                if (uri.isBlank()) "Spotify ijro etish davom ettirildi." else "Spotify ijro etilmoqda: $uri",
                uri.ifBlank { "Play" },
                "Ijro etilmoqda",
            )
        }.getOrElse { e -> ToolResult("Spotify xatosi: ${e.message}", "Spotify", "Xato") }
    }
}

class SpotifyControlTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "spotify_control"
    override val description = "Spotify pleyerini boshqarish: play, pause, next (keyingi), previous (oldingi) (Spotify token kerak)"
    override val parametersHint = "{\"action\": \"play|pause|next|previous\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).spotifyToken.trim()
        if (token.isBlank()) return@withContext tokenMissing("Spotify")
        val action = (args["action"] ?: args["command"] ?: "pause").trim().lowercase()
        val (method, path, label) = when (action) {
            "play", "ijro" -> Triple("PUT", "play", "Ijro davom ettirildi")
            "pause", "pauza", "toxtatish", "to'xtatish" -> Triple("PUT", "pause", "Pauza qilindi")
            "next", "keyingi" -> Triple("POST", "next", "Keyingi qo'shiq")
            "previous", "prev", "oldingi" -> Triple("POST", "previous", "Oldingi qo'shiq")
            else -> return@withContext ToolResult("Noma'lum amal: $action. play, pause, next yoki previous ishlatilsin.", action, "Xato")
        }
        runCatching {
            val (code, raw) = spotifyCall(client, token, "https://api.spotify.com/v1/me/player/$path", method, if (method == "PUT") null else "")
            if (code !in 200..299 && code != 204) return@withContext ToolResult(spotifyErr(code, raw), action, "Xato")
            ToolResult("Spotify: $label", action, "Bajarildi")
        }.getOrElse { e -> ToolResult("Spotify xatosi: ${e.message}", action, "Xato") }
    }
}

// ==================== SLACK ====================

class SlackChannelsTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "slack_channels"
    override val description = "Slack ish maydoni kanallari ro'yxatini olish (Slack token kerak)"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).slackToken.trim()
        if (token.isBlank()) return@withContext tokenMissing("Slack")
        runCatching {
            val (code, raw) = xCall(
                client,
                "https://slack.com/api/conversations.list?types=public_channel,private_channel&limit=25",
                headers = mapOf("Authorization" to "Bearer $token"),
            )
            if (code !in 200..299) return@withContext ToolResult("Slack HTTP $code: ${raw.take(180)}", "Slack", "Xato")
            val root = xObj(raw)
            if (root?.get("ok")?.jsonPrimitive?.contentOrNull == "false") {
                return@withContext ToolResult("Slack xatosi: ${root["error"]?.jsonPrimitive?.contentOrNull.orEmpty()}", "Slack", "Xato")
            }
            val channels = root?.get("channels")?.jsonArray ?: JsonArray(emptyList())
            if (channels.isEmpty()) return@withContext ToolResult("Slack kanallari topilmadi.", "Slack", "Bo'sh")
            val lines = channels.map { c -> "- #${c.xStr("name")} [id: ${c.xStr("id")}]" }.joinToString("\n")
            ToolResult("Slack kanallari (${channels.size} ta):\n$lines", "Slack kanallar", "${channels.size} ta")
        }.getOrElse { e -> ToolResult("Slack xatosi: ${e.message}", "Slack", "Xato") }
    }
}

// ==================== TODOIST ====================

class TodoistTasksListTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "todoist_tasks_list"
    override val description = "Todoist vazifalari ro'yxatini ko'rish (Todoist token kerak)"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).todoistToken.trim()
        if (token.isBlank()) return@withContext tokenMissing("Todoist")
        runCatching {
            val (code, raw) = xCall(
                client,
                "https://api.todoist.com/rest/v2/tasks",
                headers = mapOf("Authorization" to "Bearer $token"),
            )
            if (code == 401 || code == 403) return@withContext ToolResult("Todoist token yaroqsiz (HTTP $code). Sozlamalar -> Ulagichlar bo'limida yangilang.", "Todoist", "Xato")
            if (code !in 200..299) return@withContext ToolResult("Todoist xatosi (HTTP $code): ${raw.take(180)}", "Todoist", "Xato")
            val arr = runCatching { extJson.parseToJsonElement(raw).jsonArray }.getOrDefault(JsonArray(emptyList()))
            if (arr.isEmpty()) return@withContext ToolResult("Todoist'da faol vazifalar yo'q.", "Todoist", "Bo'sh")
            val lines = arr.take(20).joinToString("\n") { t ->
                val due = runCatching { t.jsonObject["due"]?.jsonObject?.get("string")?.jsonPrimitive?.contentOrNull.orEmpty() }.getOrDefault("")
                "- ${t.xStr("content").ifBlank { "Nomsiz" }} [id: ${t.xStr("id")}]${if (due.isNotBlank()) " (muddat: $due)" else ""}"
            }
            ToolResult("Todoist vazifalari (${arr.size} ta):\n$lines", "Todoist", "${arr.size} ta")
        }.getOrElse { e -> ToolResult("Todoist xatosi: ${e.message}", "Todoist", "Xato") }
    }
}

class TodoistTaskCreateTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "todoist_task_create"
    override val description = "Todoist'ga yangi vazifa qo'shish (Todoist token kerak)"
    override val parametersHint = "{\"content\": \"Hisobot tayyorlash\", \"due\": \"ertaga\", \"projectId\": \"ixtiyoriy\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).todoistToken.trim()
        if (token.isBlank()) return@withContext tokenMissing("Todoist")
        val content = (args["content"] ?: args["text"] ?: args["title"] ?: "").trim()
        if (content.isBlank()) return@withContext ToolResult("content kerak.", "", "Xato")
        val due = (args["due"] ?: args["due_string"] ?: args["dueString"] ?: "").trim()
        val projectId = (args["projectId"] ?: args["project_id"] ?: "").trim()
        val payload = buildJsonObject {
            put("content", content)
            if (due.isNotBlank()) put("due_string", due)
            if (projectId.isNotBlank()) put("project_id", projectId)
        }.toString()
        runCatching {
            val (code, raw) = xCall(
                client,
                "https://api.todoist.com/rest/v2/tasks",
                "POST", payload,
                mapOf("Authorization" to "Bearer $token"),
            )
            if (code !in 200..299) return@withContext ToolResult("Todoist xatosi (HTTP $code): ${raw.take(180)}", content, "Xato")
            val id = xObj(raw)?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
            ToolResult("Todoist vazifasi qo'shildi: $content${if (id.isNotBlank()) " [id: $id]" else ""}", content, "Qo'shildi")
        }.getOrElse { e -> ToolResult("Todoist xatosi: ${e.message}", content, "Xato") }
    }
}

class TodoistTaskCompleteTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "todoist_task_complete"
    override val description = "Todoist vazifasini bajarilgan deb belgilash (Todoist token kerak)"
    override val parametersHint = "{\"taskId\": \"todoist_task_id\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).todoistToken.trim()
        if (token.isBlank()) return@withContext tokenMissing("Todoist")
        val taskId = (args["taskId"] ?: args["id"] ?: "").trim()
        if (taskId.isBlank()) return@withContext ToolResult("taskId kerak.", "", "Xato")
        runCatching {
            val (code, raw) = xCall(
                client,
                "https://api.todoist.com/rest/v2/tasks/${xEnc(taskId)}/close",
                "POST", "",
                mapOf("Authorization" to "Bearer $token"),
            )
            if (code !in 200..299 && code != 204) return@withContext ToolResult("Todoist xatosi (HTTP $code): ${raw.take(180)}", taskId, "Xato")
            ToolResult("Todoist vazifasi bajarildi: $taskId", taskId, "Bajarildi")
        }.getOrElse { e -> ToolResult("Todoist xatosi: ${e.message}", taskId, "Xato") }
    }
}

// ==================== TRELLO ====================

class TrelloBoardsListTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "trello_boards_list"
    override val description = "Trello doskalari ro'yxatini ko'rish (Trello API key va token kerak)"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val tokens = ConnectorTokensStore.get(context)
        val key = tokens.trelloKey.trim()
        val token = tokens.trelloToken.trim()
        if (key.isBlank() || token.isBlank()) return@withContext tokenMissing("Trello (API key va token)")
        runCatching {
            val url = "https://api.trello.com/1/members/me/boards?fields=${xEnc("name,url")}&key=${xEnc(key)}&token=${xEnc(token)}"
            val (code, raw) = xCall(client, url)
            if (code !in 200..299) return@withContext ToolResult("Trello xatosi (HTTP $code): ${raw.take(180)}", "Trello", "Xato")
            val arr = runCatching { extJson.parseToJsonElement(raw).jsonArray }.getOrDefault(JsonArray(emptyList()))
            if (arr.isEmpty()) return@withContext ToolResult("Trello doskalari topilmadi.", "Trello", "Bo'sh")
            val lines = arr.take(15).joinToString("\n") { b -> "- ${b.xStr("name")} [id: ${b.xStr("id")}]" }
            ToolResult("Trello doskalari (${arr.size} ta):\n$lines", "Trello", "${arr.size} ta")
        }.getOrElse { e -> ToolResult("Trello xatosi: ${e.message}", "Trello", "Xato") }
    }
}

class TrelloCardsListTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "trello_cards_list"
    override val description = "Trello doskasidagi kartalar (vazifalar) ro'yxatini ko'rish (Trello API key va token kerak)"
    override val parametersHint = "{\"boardId\": \"board_id\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val tokens = ConnectorTokensStore.get(context)
        val key = tokens.trelloKey.trim()
        val token = tokens.trelloToken.trim()
        if (key.isBlank() || token.isBlank()) return@withContext tokenMissing("Trello (API key va token)")
        val boardId = (args["boardId"] ?: args["board"] ?: args["id"] ?: "").trim()
        if (boardId.isBlank()) return@withContext ToolResult("boardId kerak.", "", "Xato")
        runCatching {
            val url = "https://api.trello.com/1/boards/${xEnc(boardId)}/cards?fields=${xEnc("name,desc,url")}&key=${xEnc(key)}&token=${xEnc(token)}"
            val (code, raw) = xCall(client, url)
            if (code !in 200..299) return@withContext ToolResult("Trello xatosi (HTTP $code): ${raw.take(180)}", boardId, "Xato")
            val arr = runCatching { extJson.parseToJsonElement(raw).jsonArray }.getOrDefault(JsonArray(emptyList()))
            if (arr.isEmpty()) return@withContext ToolResult("Doskada kartalar yo'q.", boardId, "Bo'sh")
            val lines = arr.take(20).joinToString("\n") { c -> "- ${c.xStr("name")} [id: ${c.xStr("id")}]" }
            ToolResult("Trello kartalari (${arr.size} ta):\n$lines", boardId, "${arr.size} ta")
        }.getOrElse { e -> ToolResult("Trello xatosi: ${e.message}", boardId, "Xato") }
    }
}

class TrelloCardCreateTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "trello_card_create"
    override val description = "Trello ro'yxatiga yangi karta qo'shish (listId kerak; Trello API key va token kerak)"
    override val parametersHint = "{\"listId\": \"list_id\", \"name\": \"Yangi vazifa\", \"desc\": \"Tavsif\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val tokens = ConnectorTokensStore.get(context)
        val key = tokens.trelloKey.trim()
        val token = tokens.trelloToken.trim()
        if (key.isBlank() || token.isBlank()) return@withContext tokenMissing("Trello (API key va token)")
        val listId = (args["listId"] ?: args["list"] ?: "").trim()
        val name = (args["name"] ?: args["title"] ?: "").trim()
        val desc = (args["desc"] ?: args["description"] ?: "").trim()
        if (listId.isBlank() || name.isBlank()) return@withContext ToolResult("listId va name kerak.", "", "Xato")
        runCatching {
            val url = "https://api.trello.com/1/cards?idList=${xEnc(listId)}&name=${xEnc(name)}&desc=${xEnc(desc)}&key=${xEnc(key)}&token=${xEnc(token)}"
            val (code, raw) = xCall(client, url, "POST", "")
            if (code !in 200..299) return@withContext ToolResult("Trello xatosi (HTTP $code): ${raw.take(180)}", name, "Xato")
            ToolResult("Trello kartasi yaratildi: $name", name, "Yaratildi")
        }.getOrElse { e -> ToolResult("Trello xatosi: ${e.message}", name, "Xato") }
    }
}

// ==================== DROPBOX ====================

class DropboxListTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "dropbox_list"
    override val description = "Dropbox papkasidagi fayllar ro'yxatini ko'rish (Dropbox token kerak)"
    override val parametersHint = "{\"path\": \"\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).dropboxToken.trim()
        if (token.isBlank()) return@withContext tokenMissing("Dropbox")
        val raw = (args["path"] ?: "").trim()
        val path = if (raw == "/" ) "" else raw
        val payload = buildJsonObject { put("path", path); put("limit", 20) }.toString()
        runCatching {
            val (code, body) = xCall(
                client,
                "https://api.dropboxapi.com/2/files/list_folder",
                "POST", payload,
                mapOf("Authorization" to "Bearer $token"),
            )
            if (code == 401) return@withContext ToolResult("Dropbox token yaroqsiz (401). Sozlamalar -> Ulagichlar bo'limida yangilang.", "Dropbox", "Xato")
            if (code !in 200..299) return@withContext ToolResult("Dropbox xatosi (HTTP $code): ${body.take(180)}", "Dropbox", "Xato")
            val entries = xArr(body, "entries")
            if (entries.isEmpty()) return@withContext ToolResult("Dropbox papkasi bo'sh.", path.ifBlank { "Dropbox" }, "Bo'sh")
            val lines = entries.take(20).joinToString("\n") { e ->
                val tag = e.xStr(".tag")
                "- ${e.xStr("name")}${if (tag == "folder") " (papka)" else " (${e.xStr("size")} bayt)"}"
            }
            ToolResult("Dropbox fayllari (${entries.size} ta):\n$lines", path.ifBlank { "Dropbox" }, "${entries.size} ta")
        }.getOrElse { e -> ToolResult("Dropbox xatosi: ${e.message}", "Dropbox", "Xato") }
    }
}

class DropboxUploadTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "dropbox_upload"
    override val description = "Dropbox'ga matnli fayl yuklash (Dropbox token kerak)"
    override val parametersHint = "{\"name\": \"eslatma.txt\", \"content\": \"Matn\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).dropboxToken.trim()
        if (token.isBlank()) return@withContext tokenMissing("Dropbox")
        val name = (args["name"] ?: args["filename"] ?: "eslatma.txt").trim().trimStart('/')
        val content = (args["content"] ?: args["text"] ?: "").trim()
        if (name.isBlank() || content.isBlank()) return@withContext ToolResult("name va content kerak.", name, "Xato")
        val apiArg = buildJsonObject {
            put("path", "/$name")
            put("mode", "overwrite")
            put("autorename", true)
            put("mute", false)
        }.toString()
        runCatching {
            val (code, body) = xCall(
                client,
                "https://content.dropboxapi.com/2/files/upload",
                "POST", content,
                mapOf("Authorization" to "Bearer $token", "Dropbox-API-Arg" to apiArg),
                contentType = "application/octet-stream",
            )
            if (code !in 200..299) return@withContext ToolResult("Dropbox xatosi (HTTP $code): ${body.take(180)}", name, "Xato")
            ToolResult("Dropbox'ga yuklandi: /$name", name, "Yuklandi")
        }.getOrElse { e -> ToolResult("Dropbox xatosi: ${e.message}", name, "Xato") }
    }
}

// ==================== ONEDRIVE ====================

class OneDriveListTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "onedrive_list"
    override val description = "OneDrive (Microsoft) fayllari ro'yxatini ko'rish (OneDrive token kerak)"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).onedriveToken.trim()
        if (token.isBlank()) return@withContext tokenMissing("OneDrive")
        runCatching {
            val (code, raw) = xCall(
                client,
                "https://graph.microsoft.com/v1.0/me/drive/root/children?\$top=20",
                headers = mapOf("Authorization" to "Bearer $token"),
            )
            if (code == 401) return@withContext ToolResult("OneDrive token yaroqsiz (401). Sozlamalar -> Ulagichlar bo'limida yangilang.", "OneDrive", "Xato")
            if (code !in 200..299) return@withContext ToolResult("OneDrive xatosi (HTTP $code): ${raw.take(180)}", "OneDrive", "Xato")
            val arr = xArr(raw, "value")
            if (arr.isEmpty()) return@withContext ToolResult("OneDrive bo'sh.", "OneDrive", "Bo'sh")
            val lines = arr.take(20).joinToString("\n") { e ->
                val folder = e.jsonObject["folder"] != null
                "- ${e.xStr("name")}${if (folder) " (papka)" else " (${e.xStr("size")} bayt)"}"
            }
            ToolResult("OneDrive fayllari (${arr.size} ta):\n$lines", "OneDrive", "${arr.size} ta")
        }.getOrElse { e -> ToolResult("OneDrive xatosi: ${e.message}", "OneDrive", "Xato") }
    }
}

class OneDriveUploadTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "onedrive_upload"
    override val description = "OneDrive'ga matnli fayl yuklash (OneDrive token kerak)"
    override val parametersHint = "{\"name\": \"eslatma.txt\", \"content\": \"Matn\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).onedriveToken.trim()
        if (token.isBlank()) return@withContext tokenMissing("OneDrive")
        val name = (args["name"] ?: args["filename"] ?: "eslatma.txt").trim().trimStart('/')
        val content = (args["content"] ?: args["text"] ?: "").trim()
        if (name.isBlank() || content.isBlank()) return@withContext ToolResult("name va content kerak.", name, "Xato")
        runCatching {
            val (code, raw) = xCall(
                client,
                "https://graph.microsoft.com/v1.0/me/drive/root:/${xEnc(name)}:/content",
                "PUT", content,
                mapOf("Authorization" to "Bearer $token"),
                contentType = "text/plain; charset=utf-8",
            )
            if (code !in 200..299) return@withContext ToolResult("OneDrive xatosi (HTTP $code): ${raw.take(180)}", name, "Xato")
            ToolResult("OneDrive'ga yuklandi: $name", name, "Yuklandi")
        }.getOrElse { e -> ToolResult("OneDrive xatosi: ${e.message}", name, "Xato") }
    }
}

// ==================== WHATSAPP BUSINESS ====================

class WhatsappSendMessageTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "whatsapp_send_message"
    override val description = "WhatsApp Business API orqali xabar yuborish (token va Phone Number ID kerak)"
    override val parametersHint = "{\"to\": \"998901234567\", \"text\": \"Salom!\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val tokens = ConnectorTokensStore.get(context)
        val token = tokens.whatsappToken.trim()
        val phoneId = tokens.whatsappPhoneId.trim()
        if (token.isBlank() || phoneId.isBlank()) return@withContext tokenMissing("WhatsApp Business (token va Phone Number ID)")
        val to = (args["to"] ?: args["phone"] ?: args["recipient"] ?: "").trim().filter { it.isDigit() }
        val text = (args["text"] ?: args["message"] ?: args["body"] ?: "").trim()
        if (to.isBlank() || text.isBlank()) return@withContext ToolResult("to (telefon raqam) va text kerak.", to, "Xato")
        val payload = buildJsonObject {
            put("messaging_product", "whatsapp")
            put("to", to)
            put("type", "text")
            putJsonObject("text") { put("body", text) }
        }.toString()
        runCatching {
            val (code, raw) = xCall(
                client,
                "https://graph.facebook.com/v21.0/${xEnc(phoneId)}/messages",
                "POST", payload,
                mapOf("Authorization" to "Bearer $token"),
            )
            if (code !in 200..299) return@withContext ToolResult("WhatsApp xatosi (HTTP $code): ${raw.take(180)}", to, "Xato")
            ToolResult("WhatsApp xabari yuborildi: +$to", "+$to", "Yuborildi")
        }.getOrElse { e -> ToolResult("WhatsApp xatosi: ${e.message}", to, "Xato") }
    }
}

// ==================== UTILITY TOOLS ====================

class GetWeatherTool(
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "get_weather"
    override val description = "Ob-havo ma'lumotini olish: harorat, namlik, shamol va 3 kunlik prognoz (shahar nomi yoki lat/lon)"
    override val parametersHint = "{\"city\": \"Toshkent\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val city = (args["city"] ?: args["place"] ?: args["query"] ?: "").trim()
        val latArg = args["lat"]?.toDoubleOrNull()
        val lonArg = args["lon"]?.toDoubleOrNull()
        runCatching {
            var lat = latArg
            var lon = lonArg
            var place = city
            if (lat == null || lon == null) {
                val name = city.ifBlank { "Tashkent" }
                val (gCode, gRaw) = xCall(client, "https://geocoding-api.open-meteo.com/v1/search?name=${xEnc(name)}&count=1&language=uz&format=json")
                if (gCode !in 200..299) return@withContext ToolResult("Geokodlash xatosi (HTTP $gCode).", name, "Xato")
                val first = xArr(gRaw, "results").firstOrNull()
                    ?: return@withContext ToolResult("'$name' shahri topilmadi. Boshqa nom bilan urinib ko'ring.", name, "Topilmadi")
                val geo = first.jsonObject
                lat = geo["latitude"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                lon = geo["longitude"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                place = geo["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { name }
                val country = geo["country"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (country.isNotBlank()) place = "$place, $country"
            }
            if (lat == null || lon == null) return@withContext ToolResult("Shahar yoki koordinata kerak.", city, "Xato")
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=3"
            val (code, raw) = xCall(client, url)
            if (code !in 200..299) return@withContext ToolResult("Ob-havo xatosi (HTTP $code): ${raw.take(180)}", place, "Xato")
            val root = xObj(raw)
            val cur = root?.get("current")?.jsonObject
            val temp = cur?.get("temperature_2m")?.jsonPrimitive?.contentOrNull.orEmpty()
            val feels = cur?.get("apparent_temperature")?.jsonPrimitive?.contentOrNull.orEmpty()
            val hum = cur?.get("relative_humidity_2m")?.jsonPrimitive?.contentOrNull.orEmpty()
            val wind = cur?.get("wind_speed_10m")?.jsonPrimitive?.contentOrNull.orEmpty()
            val wcode = cur?.get("weather_code")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
            val daily = root?.get("daily")?.jsonObject
            val days = daily?.get("time")?.jsonArray.orEmpty()
            val maxArr = daily?.get("temperature_2m_max")?.jsonArray
            val minArr = daily?.get("temperature_2m_min")?.jsonArray
            val forecast = days.mapIndexedNotNull { i, d ->
                val max = runCatching { maxArr?.getOrNull(i)?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
                val min = runCatching { minArr?.getOrNull(i)?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
                if (max.isBlank() && min.isBlank()) null else "- ${d.jsonPrimitive.contentOrNull.orEmpty()}: $min..$max°C"
            }.joinToString("\n")
            val out = buildString {
                append("$place: ${weatherDesc(wcode)}, ${temp}°C (his: ${feels}°C), namlik ${hum}%, shamol ${wind} km/soat")
                if (forecast.isNotBlank()) append("\n3 kunlik prognoz:\n$forecast")
            }
            ToolResult(out, place, "${temp}°C")
        }.getOrElse { e -> ToolResult("Ob-havo xatosi: ${e.message}", city, "Xato") }
    }

    private fun weatherDesc(code: Int): String = when (code) {
        0 -> "ochiq osmon"
        1, 2, 3 -> "qisman bulutli"
        45, 48 -> "tuman"
        51, 53, 55 -> "mayda yomg'ir"
        61, 63, 65 -> "yomg'ir"
        71, 73, 75, 77 -> "qor"
        80, 81, 82 -> "jala"
        95, 96, 99 -> "momaqaldiroq"
        else -> "bulutli"
    }
}

class GetCurrencyRateTool(
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "get_currency_rate"
    override val description = "Valyuta kurslarini olish: so'm, rubl, dollar, yevro va boshqalar (ochiq kurs API)"
    override val parametersHint = "{\"from\": \"USD\", \"to\": \"UZS,RUB,EUR\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val from = (args["from"] ?: args["base"] ?: "USD").trim().uppercase()
        val targets = (args["to"] ?: "UZS,RUB,EUR").split(",").map { it.trim().uppercase() }.filter { it.isNotBlank() }
        runCatching {
            val (code, raw) = xCall(client, "https://open.er-api.com/v6/latest/${xEnc(from)}")
            if (code !in 200..299) return@withContext ToolResult("Kurs xatosi (HTTP $code).", from, "Xato")
            val root = xObj(raw)
            if (root?.get("result")?.jsonPrimitive?.contentOrNull == "error") {
                return@withContext ToolResult("Valyuta xatosi: ${root["error-type"]?.jsonPrimitive?.contentOrNull.orEmpty()}", from, "Xato")
            }
            val rates = root?.get("rates")?.jsonObject
            val lines = targets.mapNotNull { t ->
                val v = rates?.get(t)?.jsonPrimitive?.contentOrNull
                if (v == null) "- $t: topilmadi" else "- 1 $from = ${"%.2f".format(Locale.US, v.toDoubleOrNull() ?: 0.0)} $t"
            }.joinToString("\n")
            val updated = root?.get("time_last_update_utc")?.jsonPrimitive?.contentOrNull.orEmpty()
            ToolResult("Valyuta kursi${if (updated.isNotBlank()) " ($updated)" else ""}:\n${lines.ifBlank { "Natija yo'q" }}", from, "${targets.size} kurs")
        }.getOrElse { e -> ToolResult("Kurs xatosi: ${e.message}", from, "Xato") }
    }
}

class TranslateTextTool(
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "translate_text"
    override val description = "Matnni bir tildan boshqa tilga tarjima qilish (masalan en -> uz, uz -> ru)"
    override val parametersHint = "{\"text\": \"Hello world\", \"from\": \"en\", \"to\": \"uz\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val text = (args["text"] ?: args["q"] ?: args["message"] ?: "").trim()
        if (text.isBlank()) return@withContext ToolResult("Tarjima uchun matn kerak.", "", "Xato")
        val from = (args["from"] ?: args["source"] ?: "en").trim().lowercase()
        val to = (args["to"] ?: args["target"] ?: "uz").trim().lowercase()
        val langpair = xEnc(if (from == "auto") "en|$to" else "$from|$to")
        val url = "https://api.mymemory.translated.net/get?q=${xEnc(text.take(900))}&langpair=$langpair"
        runCatching {
            val (code, raw) = xCall(client, url)
            if (code !in 200..299) return@withContext ToolResult("Tarjima xatosi (HTTP $code).", "$from→$to", "Xato")
            val root = xObj(raw)
            val translated = runCatching {
                root?.get("responseData")?.jsonObject?.get("translatedText")?.jsonPrimitive?.contentOrNull.orEmpty()
            }.getOrNull().orEmpty()
            if (translated.isBlank()) return@withContext ToolResult("Tarjima natijasi bo'sh: ${raw.take(180)}", "$from→$to", "Xato")
            ToolResult("Tarjima ($from → $to):\n$translated", "$from→$to", "${translated.length} belgi")
        }.getOrElse { e -> ToolResult("Tarjima xatosi: ${e.message}", "$from→$to", "Xato") }
    }
}

private fun extractPdfText(bytes: ByteArray): String {
    val latin = String(bytes, Charsets.ISO_8859_1)
    val out = StringBuilder()
    val streamRegex = Regex("stream\\r?\\n([\\s\\S]*?)\\r?\\nendstream")
    for (m in streamRegex.findAll(latin)) {
        val chunk = m.groupValues[1].toByteArray(Charsets.ISO_8859_1)
        val inflated = runCatching {
            val inf = Inflater()
            inf.setInput(chunk)
            val buf = ByteArray(65536)
            val bos = ByteArrayOutputStream()
            var guard = 0
            while (!inf.finished() && guard < 512) {
                val n = inf.inflate(buf)
                if (n <= 0) break
                bos.write(buf, 0, n)
                guard++
            }
            inf.end()
            bos.toByteArray()
        }.getOrNull() ?: chunk
        val content = String(inflated, Charsets.ISO_8859_1)
        val tokens = Regex("\\(((?:\\\\.|[^\\\\)])*)\\)").findAll(content)
        val sb = StringBuilder()
        for (t in tokens) {
            sb.append(
                t.groupValues[1]
                    .replace("\\(", "(")
                    .replace("\\)", ")")
                    .replace("\\\\", "\\"),
            )
        }
        val line = sb.toString().filter { it == '\n' || it.code in 32..126 || it.code > 160 }.trim()
        if (line.length > 2) out.append(line).append('\n')
    }
    return out.toString().trim()
}

class ReadDocumentTool(
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "read_document"
    override val description = "Hujjat yoki PDF havolasini o'qib matnini qaytarish (URL; matnli, HTML va PDF fayllar)"
    override val parametersHint = "{\"url\": \"https://example.com/hujjat.pdf\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val rawUrl = (args["url"] ?: args["link"] ?: "").trim()
        if (rawUrl.isBlank()) return@withContext ToolResult("Hujjat URL manzili kerak.", "", "Xato")
        val url = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
        runCatching {
            val req = Request.Builder().url(url).header("User-Agent", "UzAssistent/1.0").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext ToolResult("Hujjat ochilmadi (HTTP ${resp.code}).", url, "HTTP ${resp.code}")
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                val isPdf = bytes.size > 4 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "%PDF"
                val text = if (isPdf) {
                    extractPdfText(bytes)
                } else {
                    String(bytes, Charsets.UTF_8)
                        .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
                        .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
                        .replace(Regex("<[^>]+>"), " ")
                        .replace("&nbsp;", " ")
                        .replace("&amp;", "&")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                }
                val limited = text.take(6000)
                if (limited.isBlank()) {
                    ToolResult(
                        if (isPdf) "PDF matni topilmadi (skanerlangan PDF bo'lishi mumkin)." else "Hujjat bo'sh.",
                        url,
                        "Bo'sh",
                    )
                } else {
                    ToolResult(limited, url, "${limited.length} belgi")
                }
            }
        }.getOrElse { e -> ToolResult("Hujjat o'qish xatosi: ${e.message}", url, "Xato") }
    }
}
