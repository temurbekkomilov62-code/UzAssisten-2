package uz.assistent.data.search

import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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
import uz.assistent.domain.ai.AiException
import uz.assistent.domain.ai.SearchProvider
import uz.assistent.domain.model.Source

class TavilySearchProvider(
    private val apiKey: String,
    private val client: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : SearchProvider {

    override suspend fun search(query: String, limit: Int): List<Source> = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("query", query)
            put("max_results", limit)
            put("search_depth", "basic")
        }.toString()
        val request = Request.Builder()
            .url("https://api.tavily.com/search")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw AiException(resp.code, text.take(300))
            parse(text, json)
        }
    }

    companion object {
        fun parse(body: String, json: Json = Json { ignoreUnknownKeys = true }): List<Source> = try {
            val results: JsonArray = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: JsonArray(emptyList())
            results.mapIndexedNotNull { i, el ->
                val o = el.jsonObject
                val url = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapIndexedNotNull null
                Source(
                    index = i + 1,
                    title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { url },
                    url = url,
                    snippet = o["content"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    domain = domainOf(url),
                    date = o["published_date"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }

        fun domainOf(url: String): String =
            runCatching { URI(url).host?.removePrefix("www.") }.getOrNull().orEmpty()
    }
}
