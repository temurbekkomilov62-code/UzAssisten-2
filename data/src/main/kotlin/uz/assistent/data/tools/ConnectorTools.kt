package uz.assistent.data.tools

import android.content.Context
import android.util.Base64
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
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
import uz.assistent.core.ui.ConnectorTokensStore
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.ToolResult

private val connectorJson = Json { ignoreUnknownKeys = true }

private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

private fun parseObj(raw: String): JsonObject? =
    runCatching { connectorJson.parseToJsonElement(raw).jsonObject }.getOrNull()

private fun parseArr(raw: String, key: String): JsonArray =
    runCatching { connectorJson.parseToJsonElement(raw).jsonObject[key]?.jsonArray }.getOrNull() ?: JsonArray(emptyList())

private fun JsonElement.str(key: String): String =
    runCatching { this.jsonObject[key]?.jsonPrimitive?.contentOrNull.orEmpty() }.getOrDefault("")

private fun googleToken(context: Context): String =
    ConnectorTokensStore.get(context).googleToken.trim().removePrefix("Bearer ").trim()

private fun googleCall(
    client: OkHttpClient,
    token: String,
    url: String,
    method: String = "GET",
    body: String? = null,
    contentType: String = "application/json",
): Pair<Int, String> {
    val builder = Request.Builder().url(url).header("Authorization", "Bearer $token")
    if (body != null) {
        builder.method(method, body.toRequestBody(contentType.toMediaType()))
    } else if (method != "GET") {
        builder.method(method, "".toRequestBody(null))
    }
    client.newCall(builder.build()).execute().use { resp ->
        return resp.code to resp.body?.string().orEmpty()
    }
}

private fun googleError(prefix: String, code: Int, raw: String): String = when (code) {
    401 -> "Google token yaroqsiz yoki muddati tugagan (401). Sozlamalar -> Ulagichlar bo'limida yangilang."
    else -> "$prefix (HTTP $code): ${raw.take(180)}"
}

private fun googleFail(prefix: String, label: String, code: Int, raw: String): ToolResult =
    ToolResult(googleError(prefix, code, raw), label, "Xato")

private fun isoUtc(ms: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date(ms))
}

private fun parseIsoMs(raw: String): Long? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm",
    )
    patterns.forEach { pattern ->
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }.parse(clean)?.time
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}

private fun decodeBase64Url(data: String): String = runCatching {
    val bytes = Base64.decode(data, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    String(bytes, Charsets.UTF_8)
}.getOrDefault("")

private fun gmailHeader(headers: JsonArray, name: String): String {
    val lower = name.lowercase()
    return headers.firstOrNull { el ->
        el.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.lowercase() == lower
    }?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull.orEmpty()
}

class GoogleDriveListTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_drive_list"
    override val description = "Google Drive fayllari ro'yxatini ko'rish yoki nom bo'yicha qidirish (Google token kerak)"
    override val parametersHint = "{\"query\": \"ixtiyoriy fayl nomi\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleToken(context)
        if (token.isBlank()) return@withContext ToolResult("Google access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Google Drive", "Token yo'q")
        val query = (args["query"] ?: args.values.firstOrNull().orEmpty()).trim()
        val q = if (query.isBlank()) {
            "trashed = false"
        } else {
            "trashed = false and name contains '${query.replace("'", "\\'")}'"
        }
        val url = "https://www.googleapis.com/drive/v3/files?q=${enc(q)}&pageSize=15&orderBy=${enc("modifiedTime desc")}&fields=${enc("files(id,name,mimeType,modifiedTime,size,webViewLink)")}"
        runCatching {
            val (code, raw) = googleCall(client, token, url)
            if (code !in 200..299) return@withContext googleFail("Drive xatosi", "Google Drive", code, raw)
            val files = parseArr(raw, "files")
            val lines = files.take(15).map { f ->
                val id = f.str("id")
                val name = f.str("name").ifBlank { "Nomsiz" }
                val mime = f.str("mimeType")
                "- $name [id: $id, tur: $mime]"
            }
            ToolResult(
                output = if (lines.isEmpty()) "Google Drive'da mos fayl topilmadi." else "Google Drive fayllari (${files.size}):\n${lines.joinToString("\n")}",
                displayInput = query.ifBlank { "Google Drive" },
                displayOutput = "${files.size} ta fayl",
            )
        }.getOrElse { e -> ToolResult("Drive xatosi: ${e.message}", "Google Drive", "Xato") }
    }
}

class GoogleDriveReadTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_drive_read"
    override val description = "Google Drive faylini id bo'yicha o'qish (Google token kerak)"
    override val parametersHint = "{\"fileId\": \"drive_file_id\", \"mimeType\": \"ixtiyoriy\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleToken(context)
        if (token.isBlank()) return@withContext ToolResult("Google access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Google Drive", "Token yo'q")
        val fileId = (args["fileId"] ?: args["id"] ?: "").trim()
        if (fileId.isBlank()) return@withContext ToolResult("fileId kerak.", "", "Xato")
        runCatching {
            var mime = (args["mimeType"] ?: "").trim()
            var name = fileId
            if (mime.isBlank()) {
                val (metaCode, metaRaw) = googleCall(
                    client,
                    token,
                    "https://www.googleapis.com/drive/v3/files/${enc(fileId)}?fields=id,name,mimeType",
                )
                if (metaCode in 200..299) {
                    val meta = parseObj(metaRaw)
                    mime = meta?.get("mimeType")?.jsonPrimitive?.contentOrNull.orEmpty()
                    name = meta?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { fileId }
                }
            }
            val url = when (mime) {
                "application/vnd.google-apps.document" -> "https://www.googleapis.com/drive/v3/files/${enc(fileId)}/export?mimeType=text/plain"
                "application/vnd.google-apps.spreadsheet" -> "https://www.googleapis.com/drive/v3/files/${enc(fileId)}/export?mimeType=text/csv"
                else -> "https://www.googleapis.com/drive/v3/files/${enc(fileId)}?alt=media"
            }
            val (code, raw) = googleCall(client, token, url)
            if (code !in 200..299) return@withContext googleFail("Drive fayl o'qilmadi", fileId, code, raw)
            val text = raw.take(8000)
            ToolResult(
                output = text.ifBlank { "(bo'sh)" },
                displayInput = name,
                displayOutput = "${text.length} belgi",
            )
        }.getOrElse { e -> ToolResult("Drive o'qish xatosi: ${e.message}", fileId, "Xato") }
    }
}

class GoogleDriveCreateTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_drive_create"
    override val description = "Google Drive'ga yangi matn yoki hujjat fayl yaratish (Google token kerak)"
    override val parametersHint = "{\"name\": \"eslatma.txt\", \"content\": \"Matn\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleToken(context)
        if (token.isBlank()) return@withContext ToolResult("Google access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Google Drive", "Token yo'q")
        val name = (args["name"] ?: args["filename"] ?: "UzAssistent_eslatma.txt").trim()
        val content = (args["content"] ?: args["text"] ?: "").trim()
        val mime = (args["mimeType"] ?: "text/plain").trim().ifBlank { "text/plain" }
        if (content.isBlank()) return@withContext ToolResult("content bo'sh.", name, "Xato")
        runCatching {
            val boundary = "uzassistent_${System.currentTimeMillis()}"
            val metadata = buildJsonObject {
                put("name", name)
                put("mimeType", mime)
            }.toString()
            val multipart = "--$boundary\r\n" +
                "Content-Type: application/json; charset=UTF-8\r\n\r\n" +
                "$metadata\r\n" +
                "--$boundary\r\n" +
                "Content-Type: $mime; charset=UTF-8\r\n\r\n" +
                "$content\r\n" +
                "--$boundary--"
            val (code, raw) = googleCall(
                client,
                token,
                "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,mimeType,modifiedTime,webViewLink",
                method = "POST",
                body = multipart,
                contentType = "multipart/related; boundary=$boundary",
            )
            if (code !in 200..299) return@withContext googleFail("Drive fayl saqlanmadi", name, code, raw)
            val obj = parseObj(raw)
            val id = obj?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
            val savedName = obj?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { name }
            ToolResult(
                output = "Google Drive'ga saqlandi: $savedName (id: $id)",
                displayInput = savedName,
                displayOutput = "Saqlandi",
            )
        }.getOrElse { e -> ToolResult("Drive saqlash xatosi: ${e.message}", name, "Xato") }
    }
}

class GmailListTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "gmail_list"
    override val description = "Gmail pochta xatlarini ko'rish yoki qidirish (Google token kerak)"
    override val parametersHint = "{\"query\": \"ixtiyoriy qidiruv\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleToken(context)
        if (token.isBlank()) return@withContext ToolResult("Google access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Gmail", "Token yo'q")
        val query = (args["query"] ?: args.values.firstOrNull().orEmpty()).trim()
        val qPart = if (query.isBlank()) "" else "&q=${enc(query)}"
        val listUrl = "https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=8$qPart"
        runCatching {
            val (code, raw) = googleCall(client, token, listUrl)
            if (code !in 200..299) return@withContext googleFail("Gmail xatosi", "Gmail", code, raw)
            val items = parseArr(raw, "messages")
            if (items.isEmpty()) return@withContext ToolResult("Mos xatlar topilmadi.", query.ifBlank { "Gmail" }, "Bo'sh")
            val lines = items.take(8).map { item ->
                val id = item.str("id")
                val (mc, mr) = googleCall(
                    client,
                    token,
                    "https://gmail.googleapis.com/gmail/v1/users/me/messages/${enc(id)}?format=metadata&metadataHeaders=Subject&metadataHeaders=From&metadataHeaders=Date",
                )
                if (mc !in 200..299) {
                    "- [$id] (o'qilmadi: HTTP $mc)"
                } else {
                    val obj = parseObj(mr)
                    val headers = runCatching { obj?.get("payload")?.jsonObject?.get("headers")?.jsonArray }.getOrNull() ?: JsonArray(emptyList())
                    val subject = gmailHeader(headers, "Subject").ifBlank { "(Mavzusiz)" }
                    val from = gmailHeader(headers, "From").ifBlank { "Noma'lum" }
                    val snippet = obj?.get("snippet")?.jsonPrimitive?.contentOrNull.orEmpty()
                    "- [$id] $subject | Kimdan: $from\n  $snippet"
                }
            }
            ToolResult(
                output = "Gmail xatlar (${items.size}):\n${lines.joinToString("\n")}",
                displayInput = query.ifBlank { "Gmail" },
                displayOutput = "${items.size} ta xat",
            )
        }.getOrElse { e -> ToolResult("Gmail xatosi: ${e.message}", "Gmail", "Xato") }
    }
}

class GmailReadTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "gmail_read"
    override val description = "Gmail xatini id bo'yicha to'liq o'qish (Google token kerak)"
    override val parametersHint = "{\"messageId\": \"gmail_message_id\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleToken(context)
        if (token.isBlank()) return@withContext ToolResult("Google access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Gmail", "Token yo'q")
        val id = (args["messageId"] ?: args["id"] ?: "").trim()
        if (id.isBlank()) return@withContext ToolResult("messageId kerak.", "", "Xato")
        runCatching {
            val (code, raw) = googleCall(client, token, "https://gmail.googleapis.com/gmail/v1/users/me/messages/${enc(id)}?format=full")
            if (code !in 200..299) return@withContext googleFail("Gmail xatosi", id, code, raw)
            val obj = parseObj(raw)
            val payload = runCatching { obj?.get("payload")?.jsonObject }.getOrNull()
            val headers = runCatching { payload?.get("headers")?.jsonArray }.getOrNull() ?: JsonArray(emptyList())
            val subject = gmailHeader(headers, "Subject").ifBlank { "(Mavzusiz)" }
            val from = gmailHeader(headers, "From")
            val date = gmailHeader(headers, "Date")
            val parts = runCatching { payload?.get("parts")?.jsonArray }.getOrNull()
            val textPart = parts?.firstOrNull { it.str("mimeType") == "text/plain" }
                ?.jsonObject?.get("body")?.jsonObject?.get("data")?.jsonPrimitive?.contentOrNull
                ?: payload?.get("body")?.jsonObject?.get("data")?.jsonPrimitive?.contentOrNull
                ?: parts?.firstOrNull()?.jsonObject?.get("body")?.jsonObject?.get("data")?.jsonPrimitive?.contentOrNull
                ?: ""
            val snippet = obj?.get("snippet")?.jsonPrimitive?.contentOrNull.orEmpty()
            val body = (if (textPart.isNotBlank()) decodeBase64Url(textPart) else snippet).take(6000)
            ToolResult(
                output = "Mavzu: $subject\nKimdan: $from\nSana: $date\n\n$body",
                displayInput = subject,
                displayOutput = "O'qildi",
            )
        }.getOrElse { e -> ToolResult("Gmail xatosi: ${e.message}", id, "Xato") }
    }
}

class GmailSendTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "gmail_send"
    override val description = "Gmail orqali xat yuborish (Google token kerak; faqat foydalanuvchi aniq so'raganda ishlatilsin)"
    override val parametersHint = "{\"to\": \"mail@example.com\", \"subject\": \"Mavzu\", \"body\": \"Matn\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleToken(context)
        if (token.isBlank()) return@withContext ToolResult("Google access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Gmail", "Token yo'q")
        val to = (args["to"] ?: "").trim()
        val subject = (args["subject"] ?: "UzAssistent xabari").trim().ifBlank { "UzAssistent xabari" }
        val body = (args["body"] ?: args["text"] ?: "").trim()
        if (to.isBlank() || body.isBlank()) return@withContext ToolResult("to va body kerak.", to, "Xato")
        runCatching {
            val subjectB64 = Base64.encodeToString(subject.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val mime = "To: $to\r\n" +
                "Subject: =?UTF-8?B?$subjectB64?=\r\n" +
                "MIME-Version: 1.0\r\n" +
                "Content-Type: text/plain; charset=UTF-8\r\n\r\n" +
                body
            val raw = Base64.encodeToString(
                mime.toByteArray(Charsets.UTF_8),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
            )
            val payload = buildJsonObject { put("raw", raw) }.toString()
            val (code, respRaw) = googleCall(
                client,
                token,
                "https://gmail.googleapis.com/gmail/v1/users/me/messages/send",
                method = "POST",
                body = payload,
            )
            if (code !in 200..299) return@withContext googleFail("Gmail xat yuborilmadi", to, code, respRaw)
            val id = parseObj(respRaw)?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
            ToolResult(
                output = "Gmail xati yuborildi: $to (\"$subject\", id: $id)",
                displayInput = to,
                displayOutput = "Yuborildi",
            )
        }.getOrElse { e -> ToolResult("Gmail yuborish xatosi: ${e.message}", to, "Xato") }
    }
}

class CalendarListEventsTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "calendar_list_events"
    override val description = "Google Calendar'dagi yaqin tadbirlarni ko'rish (Google token kerak)"
    override val parametersHint = "{\"limit\": \"10\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleToken(context)
        if (token.isBlank()) return@withContext ToolResult("Google access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Calendar", "Token yo'q")
        val limit = (args["limit"]?.toIntOrNull() ?: 10).coerceIn(1, 25)
        runCatching {
            val timeMin = isoUtc(System.currentTimeMillis())
            val url = "https://www.googleapis.com/calendar/v3/calendars/primary/events?timeMin=${enc(timeMin)}&maxResults=$limit&singleEvents=true&orderBy=startTime"
            val (code, raw) = googleCall(client, token, url)
            if (code !in 200..299) return@withContext googleFail("Calendar xatosi", "Calendar", code, raw)
            val items = parseArr(raw, "items")
            if (items.isEmpty()) return@withContext ToolResult("Yaqin orada tadbirlar yo'q.", "Calendar", "Bo'sh")
            val lines = items.take(limit).map { ev ->
                val summary = ev.str("summary").ifBlank { "(Nomsiz tadbir)" }
                val start = runCatching { ev.jsonObject["start"]?.jsonObject?.get("dateTime")?.jsonPrimitive?.contentOrNull }.getOrNull()
                    ?: runCatching { ev.jsonObject["start"]?.jsonObject?.get("date")?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
                val location = ev.str("location")
                "- $summary ($start${if (location.isNotBlank()) ", $location" else ""})"
            }
            ToolResult(
                output = "Yaqin tadbirlar (${items.size}):\n${lines.joinToString("\n")}",
                displayInput = "Calendar",
                displayOutput = "${items.size} ta tadbir",
            )
        }.getOrElse { e -> ToolResult("Calendar xatosi: ${e.message}", "Calendar", "Xato") }
    }
}

class CalendarCreateEventTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "calendar_create_event"
    override val description = "Google Calendar'ga yangi tadbir qo'shish (Google token kerak; faqat foydalanuvchi so'raganda ishlatilsin)"
    override val parametersHint = "{\"summary\": \"Uchrashuv\", \"startIso\": \"2026-12-25T10:00:00+05:00\", \"description\": \"Izoh\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleToken(context)
        if (token.isBlank()) return@withContext ToolResult("Google access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Calendar", "Token yo'q")
        val summary = (args["summary"] ?: args["title"] ?: "").trim()
        if (summary.isBlank()) return@withContext ToolResult("Tadbir nomi kerak.", "", "Xato")
        runCatching {
            val startMs = parseIsoMs(args["startIso"] ?: args["start"] ?: "") ?: (System.currentTimeMillis() + 3_600_000L)
            val endMs = parseIsoMs(args["endIso"] ?: "") ?: (startMs + 3_600_000L)
            val startIso = isoUtc(startMs)
            val endIso = isoUtc(endMs)
            val body = buildJsonObject {
                put("summary", summary)
                put("description", (args["description"] ?: "").trim())
                put("start", buildJsonObject { put("dateTime", startIso) })
                put("end", buildJsonObject { put("dateTime", endIso) })
            }.toString()
            val (code, raw) = googleCall(
                client,
                token,
                "https://www.googleapis.com/calendar/v3/calendars/primary/events",
                method = "POST",
                body = body,
            )
            if (code !in 200..299) return@withContext googleFail("Calendar tadbiri yaratilmadi", summary, code, raw)
            val obj = parseObj(raw)
            val id = obj?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
            val link = obj?.get("htmlLink")?.jsonPrimitive?.contentOrNull.orEmpty()
            ToolResult(
                output = "Calendar tadbiri yaratildi: $summary ($startIso, id: $id)${if (link.isNotBlank()) "\n$link" else ""}",
                displayInput = summary,
                displayOutput = "Yaratildi",
            )
        }.getOrElse { e -> ToolResult("Calendar yaratish xatosi: ${e.message}", summary, "Xato") }
    }
}

class GoogleDocsReadTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_docs_read"
    override val description = "Google Docs hujjatini documentId orqali o'qish (Google token kerak)"
    override val parametersHint = "{\"documentId\": \"doc_id\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleToken(context)
        if (token.isBlank()) return@withContext ToolResult("Google access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Google Docs", "Token yo'q")
        val id = (args["documentId"] ?: args["id"] ?: "").trim()
        if (id.isBlank()) return@withContext ToolResult("documentId kerak.", "", "Xato")
        runCatching {
            val (code, raw) = googleCall(client, token, "https://docs.googleapis.com/v1/documents/${enc(id)}")
            if (code !in 200..299) return@withContext googleFail("Docs xatosi", id, code, raw)
            val obj = parseObj(raw)
            val title = obj?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "Google Doc" }
            val content = runCatching {
                obj?.get("body")?.jsonObject?.get("content")?.jsonArray.orEmpty()
                    .flatMap { block ->
                        runCatching { block.jsonObject["paragraph"]?.jsonObject?.get("elements")?.jsonArray }.getOrNull()?.toList().orEmpty()
                    }
                    .mapNotNull { el ->
                        runCatching { el.jsonObject["textRun"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull }.getOrNull()
                    }
                    .joinToString("")
            }.getOrDefault("").take(8000)
            ToolResult(
                output = "# $title\n\n${content.ifBlank { "(bo'sh)" }}",
                displayInput = title,
                displayOutput = "${content.length} belgi",
            )
        }.getOrElse { e -> ToolResult("Docs o'qish xatosi: ${e.message}", id, "Xato") }
    }
}

class GoogleDocsCreateTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_docs_create"
    override val description = "Yangi Google Docs hujjati yaratish (Google token kerak; faqat foydalanuvchi so'raganda ishlatilsin)"
    override val parametersHint = "{\"title\": \"Hujjat nomi\", \"content\": \"Matn\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleToken(context)
        if (token.isBlank()) return@withContext ToolResult("Google access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Google Docs", "Token yo'q")
        val title = (args["title"] ?: "Yangi hujjat").trim().ifBlank { "Yangi hujjat" }
        val content = (args["content"] ?: args["text"] ?: "").trim()
        runCatching {
            val createBody = buildJsonObject { put("title", title) }.toString()
            val (code, raw) = googleCall(
                client,
                token,
                "https://docs.googleapis.com/v1/documents",
                method = "POST",
                body = createBody,
            )
            if (code !in 200..299) return@withContext googleFail("Docs hujjati yaratilmadi", title, code, raw)
            val docId = parseObj(raw)?.get("documentId")?.jsonPrimitive?.contentOrNull.orEmpty()
            if (content.isNotBlank() && docId.isNotBlank()) {
                val updateBody = buildJsonObject {
                    putJsonArray("requests") {
                        add(
                            buildJsonObject {
                                putJsonObject("insertText") {
                                    putJsonObject("location") { put("index", 1) }
                                    put("text", content)
                                }
                            },
                        )
                    }
                }.toString()
                val (uc, ur) = googleCall(
                    client,
                    token,
                    "https://docs.googleapis.com/v1/documents/${enc(docId)}:batchUpdate",
                    method = "POST",
                    body = updateBody,
                )
                if (uc !in 200..299) {
                    return@withContext ToolResult("Docs yaratildi, lekin matn qo'shilmadi: ${googleError("Docs xatosi", uc, ur)}", title, "Qisman")
                }
            }
            ToolResult(
                output = "Google Docs hujjati yaratildi: \"$title\" (id: $docId)",
                displayInput = title,
                displayOutput = "Yaratildi",
            )
        }.getOrElse { e -> ToolResult("Docs yaratish xatosi: ${e.message}", title, "Xato") }
    }
}

class GoogleSheetsReadTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_sheets_read"
    override val description = "Google Sheets jadvalini o'qish (Google token kerak)"
    override val parametersHint = "{\"spreadsheetId\": \"sheet_id\", \"range\": \"ixtiyoriy\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleToken(context)
        if (token.isBlank()) return@withContext ToolResult("Google access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Google Sheets", "Token yo'q")
        val id = (args["spreadsheetId"] ?: args["id"] ?: "").trim()
        if (id.isBlank()) return@withContext ToolResult("spreadsheetId kerak.", "", "Xato")
        val rangeArg = (args["range"] ?: "").trim()
        runCatching {
            val (mc, mr) = googleCall(
                client,
                token,
                "https://sheets.googleapis.com/v4/spreadsheets/${enc(id)}?fields=${enc("properties.title,sheets.properties.title")}",
            )
            if (mc !in 200..299) return@withContext googleFail("Sheets xatosi", id, mc, mr)
            val meta = parseObj(mr)
            val title = meta?.get("properties")?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "Google Sheet" }
            val firstSheet = runCatching {
                meta?.get("sheets")?.jsonArray?.firstOrNull()?.jsonObject?.get("properties")?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull
            }.getOrNull().orEmpty().ifBlank { "Sheet1" }
            val targetRange = rangeArg.ifBlank { "$firstSheet!A1:Z50" }
            val (code, raw) = googleCall(
                client,
                token,
                "https://sheets.googleapis.com/v4/spreadsheets/${enc(id)}/values/${enc(targetRange)}",
            )
            if (code !in 200..299) return@withContext googleFail("Sheets o'qish xatosi", title, code, raw)
            val rows = parseArr(raw, "values")
            val lines = rows.take(30).joinToString("\n") { row ->
                row.jsonArray.joinToString(" | ") { cell -> runCatching { cell.jsonPrimitive.contentOrNull.orEmpty() }.getOrDefault("") }
            }
            ToolResult(
                output = "$title ($firstSheet):\n${lines.ifBlank { "(bo'sh)" }}",
                displayInput = title,
                displayOutput = "${rows.size} qator",
            )
        }.getOrElse { e -> ToolResult("Sheets o'qish xatosi: ${e.message}", id, "Xato") }
    }
}

class GoogleSheetsAppendTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "google_sheets_append"
    override val description = "Google Sheets jadvaliga yangi qator qo'shish (Google token kerak; faqat foydalanuvchi so'raganda ishlatilsin)"
    override val parametersHint = "{\"spreadsheetId\": \"sheet_id\", \"values\": \"Qiymat1, Qiymat2\"}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = googleToken(context)
        if (token.isBlank()) return@withContext ToolResult("Google access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Google Sheets", "Token yo'q")
        val id = (args["spreadsheetId"] ?: args["id"] ?: "").trim()
        val rawVals = (args["values"] ?: "").trim()
        if (id.isBlank() || rawVals.isBlank()) return@withContext ToolResult("spreadsheetId va values kerak.", id, "Xato")
        val values = rawVals.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (values.isEmpty()) return@withContext ToolResult("values bo'sh.", id, "Xato")
        runCatching {
            val (mc, mr) = googleCall(
                client,
                token,
                "https://sheets.googleapis.com/v4/spreadsheets/${enc(id)}?fields=${enc("sheets.properties.title")}",
            )
            if (mc !in 200..299) return@withContext googleFail("Sheets xatosi", id, mc, mr)
            val meta = parseObj(mr)
            val firstSheet = runCatching {
                meta?.get("sheets")?.jsonArray?.firstOrNull()?.jsonObject?.get("properties")?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull
            }.getOrNull().orEmpty().ifBlank { "Sheet1" }
            val targetRange = (args["range"] ?: "").trim().ifBlank { "$firstSheet!A1" }
            val body = buildJsonObject {
                putJsonArray("values") {
                    add(
                        JsonArray(values.map { kotlinx.serialization.json.JsonPrimitive(it) }),
                    )
                }
            }.toString()
            val (code, raw) = googleCall(
                client,
                token,
                "https://sheets.googleapis.com/v4/spreadsheets/${enc(id)}/values/${enc(targetRange)}:append?valueInputOption=USER_ENTERED",
                method = "POST",
                body = body,
            )
            if (code !in 200..299) return@withContext googleFail("Sheets qator qo'shilmadi", id, code, raw)
            val updated = runCatching {
                parseObj(raw)?.get("updates")?.jsonObject?.get("updatedRows")?.jsonPrimitive?.contentOrNull
            }.getOrNull() ?: "1"
            ToolResult(
                output = "Google Sheets jadvaliga qator qo'shildi (${values.joinToString(" | ")}, qatorlar: $updated)",
                displayInput = values.joinToString(", "),
                displayOutput = "Qo'shildi",
            )
        }.getOrElse { e -> ToolResult("Sheets qo'shish xatosi: ${e.message}", id, "Xato") }
    }
}

class InstagramProfileTool(
    private val context: Context,
    private val client: OkHttpClient,
) : AgentTool {
    override val name = "instagram_profile"
    override val description = "Ulangan Instagram hisobi statistikasi va so'nggi postlarini ko'rish (Instagram Graph token kerak)"
    override val parametersHint = "{}"

    override suspend fun execute(args: Map<String, String>): ToolResult = withContext(Dispatchers.IO) {
        val token = ConnectorTokensStore.get(context).instagramToken.trim()
        if (token.isBlank()) return@withContext ToolResult("Instagram Graph access token kiritilmagan. Sozlamalar -> Ulagichlar bo'limida kiriting.", "Instagram", "Token yo'q")
        val meUrl = "https://graph.instagram.com/me?fields=${enc("id,username,account_type,media_count")}&access_token=${enc(token)}"
        val mediaUrl = "https://graph.instagram.com/me/media?fields=${enc("id,caption,media_type,permalink,timestamp")}&limit=8&access_token=${enc(token)}"
        runCatching {
            val (meCode, meRaw) = googleCall(client, token, meUrl)
            if (meCode !in 200..299) {
                return@withContext ToolResult(
                    if (meCode == 401) "Instagram token yaroqsiz yoki muddati tugagan (401). Sozlamalar -> Ulagichlar bo'limida yangilang."
                    else "Instagram API xatosi (HTTP $meCode): ${meRaw.take(180)}",
                    "Instagram",
                    "Xato",
                )
            }
            val me = parseObj(meRaw)
            val errorObj = me?.get("error")?.jsonObject
            if (errorObj != null) {
                val msg = errorObj["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
                return@withContext ToolResult("Instagram xatosi: ${msg.ifBlank { meRaw.take(180) }}", "Instagram", "Xato")
            }
            val username = me?.get("username")?.jsonPrimitive?.contentOrNull.orEmpty()
            val accountType = me?.get("account_type")?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "BUSINESS" }
            val mediaCount = me?.get("media_count")?.jsonPrimitive?.contentOrNull ?: "0"
            val (mediaCode, mediaRaw) = googleCall(client, token, mediaUrl)
            val mediaItems = if (mediaCode in 200..299) parseArr(mediaRaw, "data") else JsonArray(emptyList())
            val postsText = mediaItems.take(5).mapNotNull { item ->
                val caption = item.str("caption").ifBlank { "(Izohsiz post)" }.replace("\n", " ").take(80)
                val type = item.str("mediaType").ifBlank { item.str("media_type").ifBlank { "IMAGE" } }
                val link = item.str("permalink")
                "- [$type] $caption${if (link.isNotBlank()) " ($link)" else ""}"
            }.joinToString("\n")
            val output = "@${username.ifBlank { "instagram" }} ($accountType, $mediaCount ta post)\n${postsText.ifBlank { "Postlar topilmadi." }}"
            ToolResult(
                output = output,
                displayInput = "@${username.ifBlank { "Instagram" }}",
                displayOutput = "$mediaCount ta post",
            )
        }.getOrElse { e -> ToolResult("Instagram xatosi: ${e.message}", "Instagram", "Xato") }
    }
}
