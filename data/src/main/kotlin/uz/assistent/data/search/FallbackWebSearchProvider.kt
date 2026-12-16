package uz.assistent.data.search

import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import uz.assistent.domain.ai.SearchProvider
import uz.assistent.domain.model.Source

/**
 * Kalitsiz ishlaydigan zaxira veb-qidiruv: Wikipedia API + DuckDuckGo Instant Answer.
 * Tavily kaliti kiritilmaganda ham ilova real veb-ma'lumotlar bilan javob bera oladi.
 */
class FallbackWebSearchProvider(
    private val client: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : SearchProvider {

    override suspend fun search(query: String, limit: Int): List<Source> = withContext(Dispatchers.IO) {
        val results = ArrayList<Source>()
        val encoded = URLEncoder.encode(query, "UTF-8")

        // 1. DuckDuckGo Instant Answer API
        runCatching {
            val ddgReq = Request.Builder()
                .url("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
                .header("User-Agent", "UzAssistent/1.0")
                .build()
            client.newCall(ddgReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val obj = json.parseToJsonElement(body).jsonObject
                    val abstractText = obj["AbstractText"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val abstractUrl = obj["AbstractURL"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val heading = obj["Heading"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (abstractText.isNotBlank() && abstractUrl.isNotBlank()) {
                        results += Source(
                            index = results.size + 1,
                            title = heading.ifBlank { query },
                            url = abstractUrl,
                            snippet = abstractText,
                            domain = TavilySearchProvider.domainOf(abstractUrl),
                        )
                    }
                    obj["RelatedTopics"]?.jsonArray?.take(3)?.forEach { item ->
                        val topic = item.jsonObject
                        val firstUrl = topic["FirstURL"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val text = topic["Text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (firstUrl.isNotBlank() && text.isNotBlank()) {
                            results += Source(
                                index = results.size + 1,
                                title = text.substringBefore(" - ").take(80),
                                url = firstUrl,
                                snippet = text,
                                domain = TavilySearchProvider.domainOf(firstUrl),
                            )
                        }
                    }
                }
            }
        }

        // 2. Wikipedia Search API (uz -> en fallback)
        if (results.size < limit) {
            for (wikiLang in listOf("uz", "en")) {
                if (results.size >= limit) break
                runCatching {
                    val wikiUrl = "https://$wikiLang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&utf8=&format=json&srlimit=4"
                    val wikiReq = Request.Builder()
                        .url(wikiUrl)
                        .header("User-Agent", "UzAssistent/1.0")
                        .build()
                    client.newCall(wikiReq).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val body = resp.body?.string().orEmpty()
                            val arr = json.parseToJsonElement(body).jsonObject["query"]
                                ?.jsonObject?.get("search")?.jsonArray.orEmpty()
                            arr.forEach { el ->
                                val o = el.jsonObject
                                val title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                val rawSnippet = o["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                val cleanSnippet = rawSnippet.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
                                if (title.isNotBlank()) {
                                    val pageUrl = "https://$wikiLang.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                                    if (results.none { it.url == pageUrl }) {
                                        results += Source(
                                            index = results.size + 1,
                                            title = title,
                                            url = pageUrl,
                                            snippet = cleanSnippet,
                                            domain = "$wikiLang.wikipedia.org",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        results.take(limit).mapIndexed { i, s -> s.copy(index = i + 1) }
    }
}
