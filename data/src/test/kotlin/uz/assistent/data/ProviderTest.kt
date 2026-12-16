package uz.assistent.data

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import uz.assistent.data.ai.OpenAiCompatProvider
import uz.assistent.data.ai.OpenAiSse
import uz.assistent.data.ai.SseEvent
import uz.assistent.data.search.TavilySearchProvider
import uz.assistent.domain.ai.AiException
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.Role

class ProviderTest {
    private val server = MockWebServer()
    private val json = Json { ignoreUnknownKeys = true }
    private val msgs = listOf(ChatMessage(role = Role.USER, content = "salom"))

    @Before fun setUp() { server.start() }
    @After fun tearDown() { server.shutdown() }

    private fun provider() =
        OpenAiCompatProvider(AiConfig(baseUrl = server.url("/v1").toString(), apiKey = "k", model = "m"), OkHttpClient())

    @Test
    fun sseLineParsing() {
        assertEquals(SseEvent.Done, OpenAiSse.parseLine("data: [DONE]", json))
        assertEquals(SseEvent.Ignore, OpenAiSse.parseLine(": keepalive", json))
        assertEquals(SseEvent.Ignore, OpenAiSse.parseLine("data: {buzuq", json))
        assertEquals(SseEvent.Delta("Sal"), OpenAiSse.parseLine("""data: {"choices":[{"delta":{"content":"Sal"}}]}""", json))
        assertEquals(SseEvent.Ignore, OpenAiSse.parseLine("""data: {"choices":[{"delta":{"content":null}}]}""", json))
    }

    @Test
    fun streamsTokens() = runBlocking {
        val body = "data: {\"choices\":[{\"delta\":{\"content\":\"Sal\"}}]}\n\n" +
            "data: {\"choices\":[{\"delta\":{\"content\":\"om\"}}]}\n\n" +
            "data: [DONE]\n\n"
        server.enqueue(MockResponse().setBody(body))
        val tokens = provider().stream(msgs).toList()
        assertEquals(listOf("Sal", "om"), tokens)
        val req = server.takeRequest()
        assertEquals("Bearer k", req.getHeader("Authorization"))
        assertTrue(req.path!!.endsWith("/v1/chat/completions"))
    }

    @Test
    fun rateLimitThrowsAiException() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setBody("{\"error\":\"rate_limit_exceeded\"}"))
        try {
            provider().stream(msgs).toList()
            fail("AiException kutilgan edi")
        } catch (e: AiException) {
            assertEquals(429, e.httpCode)
            assertTrue(e.message!!.contains("rate_limit_exceeded"))
        }
    }

    @Test
    fun completeReturnsMessage() = runBlocking {
        server.enqueue(MockResponse().setBody("{\"choices\":[{\"message\":{\"content\":\"Javob\"}}]}"))
        assertEquals("Javob", provider().complete(msgs))
    }

    @Test
    fun tavilyParsing() {
        val sources = TavilySearchProvider.parse(
            """{"results":[{"title":"A","url":"https://www.example.com/p","content":"matn"},{"title":"yo'q"}]}""",
        )
        assertEquals(1, sources.size)
        assertEquals("example.com", sources[0].domain)
        assertEquals(emptyList<Any>(), TavilySearchProvider.parse("buzuq"))
    }

    @Test
    fun fallbackProviderRecoversOnPrimaryFailure() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setBody("{\"error\":\"limit\"}"))
        server.enqueue(MockResponse().setBody("data: {\"choices\":[{\"delta\":{\"content\":\"Zaxira\"}}]}\n\ndata: [DONE]\n\n"))
        val p1 = OpenAiCompatProvider(AiConfig(baseUrl = server.url("/v1").toString(), apiKey = "k1", model = "m1"), OkHttpClient())
        val p2 = OpenAiCompatProvider(AiConfig(baseUrl = server.url("/v1").toString(), apiKey = "k2", model = "m2"), OkHttpClient())
        val fallback = uz.assistent.data.ai.FallbackAiProvider(listOf(p1, p2))
        assertEquals(listOf("Zaxira"), fallback.stream(msgs).toList())
    }

    @Test
    fun whisperTranscriptionUploadsAudioAndParsesUzbekText() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"text":"Assalomu alaykum, bugun ob-havo yaxshi."}"""))
        val fakeRepo = object : uz.assistent.domain.ai.ConfigRepository {
            override val ai = kotlinx.coroutines.flow.MutableStateFlow(AiConfig())
            override val search = kotlinx.coroutines.flow.MutableStateFlow(uz.assistent.domain.model.SearchConfig())
            override val voice = kotlinx.coroutines.flow.MutableStateFlow(uz.assistent.domain.model.VoiceConfig())
            override val stt = kotlinx.coroutines.flow.MutableStateFlow(
                uz.assistent.domain.model.SttConfig(
                    mode = uz.assistent.domain.model.SttMode.CLOUD_WHISPER,
                    baseUrl = server.url("/v1").toString(),
                    apiKey = "whisper-key",
                    model = "whisper-large-v3-turbo",
                    language = "uz",
                ),
            )
            override val imageGen = kotlinx.coroutines.flow.MutableStateFlow(uz.assistent.domain.model.ImageGenConfig())
            override val github = kotlinx.coroutines.flow.MutableStateFlow(uz.assistent.domain.model.GitHubConfig())
            override val modelProfiles = kotlinx.coroutines.flow.MutableStateFlow(emptyList<uz.assistent.domain.model.ModelProfile>())
            override fun saveAi(config: AiConfig) = Unit
            override fun saveSearch(config: uz.assistent.domain.model.SearchConfig) = Unit
            override fun saveVoice(config: uz.assistent.domain.model.VoiceConfig) = Unit
            override fun saveStt(config: uz.assistent.domain.model.SttConfig) = Unit
            override fun saveImageGen(config: uz.assistent.domain.model.ImageGenConfig) = Unit
            override fun saveGitHub(config: uz.assistent.domain.model.GitHubConfig) = Unit
            override fun saveModelProfile(profile: uz.assistent.domain.model.ModelProfile) = Unit
            override fun deleteModelProfile(id: String) = Unit
            override fun activateModelProfile(id: String) = Unit
        }
        val engine = uz.assistent.data.voice.HttpSpeechTranscriptionEngine(fakeRepo, OkHttpClient())
        assertTrue(engine.isCloudAvailable())
        val result = engine.transcribe(byteArrayOf(1, 2, 3, 4), "voice.m4a", "uz-UZ")
        assertTrue(result.isSuccess)
        assertEquals("Assalomu alaykum, bugun ob-havo yaxshi.", result.getOrNull())
        val req = server.takeRequest()
        assertTrue(req.path!!.endsWith("/v1/audio/transcriptions"))
        assertEquals("Bearer whisper-key", req.getHeader("Authorization"))
        val bodyStr = req.body.readUtf8()
        assertTrue(bodyStr.contains("whisper-large-v3-turbo"))
        assertTrue(bodyStr.contains("name=\"language\""))
    }

    @Test
    fun fileCreatorMimeTypesAndAgentToolParsing() {
        assertEquals("application/pdf", uz.assistent.data.tools.FileCreator.mimeForExtension("PDF"))
        assertEquals("text/csv", uz.assistent.data.tools.FileCreator.mimeForExtension("csv"))
        assertEquals("application/rtf", uz.assistent.data.tools.FileCreator.mimeForExtension("doc"))
        val decision = uz.assistent.domain.pipeline.JsonReplies.agentDecision(
            """{"action":"tool","tool":"create_file","args":{"filename":"hisobot.pdf","title":"Hisobot","content":"Salom\nDunyo"}}""",
        )
        assertTrue(decision is uz.assistent.domain.pipeline.AgentPlanDecision.UseTool)
        val call = (decision as uz.assistent.domain.pipeline.AgentPlanDecision.UseTool).call
        assertEquals("create_file", call.name)
        assertEquals("hisobot.pdf", call.arguments["filename"])
    }
}
