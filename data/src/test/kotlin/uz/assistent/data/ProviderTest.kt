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
            assertEquals("Balans yoki limit tugagan.", e.message)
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
        val fakeRepo = fakeConfig(
            stt = uz.assistent.domain.model.SttConfig(
                mode = uz.assistent.domain.model.SttMode.CLOUD_WHISPER,
                baseUrl = server.url("/v1").toString(),
                apiKey = "whisper-key",
                model = "whisper-large-v3-turbo",
                language = "uz",
            ),
        )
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
    fun providerInspectorParsesOpenRouterAndGroqModalities() = runBlocking {
        val openRouterJson = """
            {
              "data": [
                {
                  "id": "openai/gpt-4o-mini",
                  "name": "GPT-4o mini",
                  "architecture": { "input_modalities": ["text", "image", "file"], "output_modalities": ["text"] }
                },
                {
                  "id": "google/gemini-2.5-flash-image",
                  "name": "Gemini 2.5 Flash Image",
                  "architecture": { "input_modalities": ["text", "image"], "output_modalities": ["text", "image"] }
                }
              ]
            }
        """.trimIndent()
        val orCaps = uz.assistent.data.ai.HttpProviderInspector.parseModelsResponse(
            openRouterJson,
            AiConfig(baseUrl = "https://openrouter.ai/api/v1", apiKey = "or-key", model = "openai/gpt-4o-mini"),
        )
        assertTrue(orCaps.reachable)
        assertTrue(orCaps.visionSupported)
        assertEquals("google/gemini-2.5-flash-image", orCaps.imageGenModel)
        assertEquals(2, orCaps.models.size)

        val groqJson = """
            {
              "data": [
                { "id": "llama-3.3-70b-versatile" },
                { "id": "whisper-large-v3-turbo" },
                { "id": "meta-llama/llama-4-scout-17b-16e-instruct" }
              ]
            }
        """.trimIndent()
        val groqCaps = uz.assistent.data.ai.HttpProviderInspector.parseModelsResponse(
            groqJson,
            AiConfig(baseUrl = "https://api.groq.com/openai/v1", apiKey = "gsk", model = "llama-3.3-70b-versatile"),
        )
        assertEquals("whisper-large-v3-turbo", groqCaps.sttModel)
        assertEquals(null, groqCaps.imageGenModel)
        assertEquals(false, groqCaps.visionSupported)
        assertTrue(groqCaps.models.first { it.id.contains("llama-4") }.supportsVision)

        val inceptionJson = """
            {
              "data": [
                {
                  "id": "mercury-2",
                  "name": "Inception: Mercury 2",
                  "input_modalities": ["text"],
                  "output_modalities": ["text"],
                  "supported_features": ["tools", "json_mode"]
                }
              ]
            }
        """.trimIndent()
        val inceptionCaps = uz.assistent.data.ai.HttpProviderInspector.parseModelsResponse(
            inceptionJson,
            AiConfig(baseUrl = "https://api.inceptionlabs.ai/v1", apiKey = "sk-inc-test", model = "mercury-2"),
        )
        assertTrue(inceptionCaps.reachable)
        assertTrue(inceptionCaps.toolCallingSupported)
        assertEquals("mercury-2", inceptionCaps.recommendedChatModel)
    }

    @Test
    fun inspectorDiscoversSttAndRoutesImageViaChatModalities() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "data": [
                    {
                      "id": "google/gemini-2.5-flash-image",
                      "name": "Gemini Image",
                      "architecture": { "input_modalities": ["text", "image"], "output_modalities": ["text", "image"] }
                    },
                    { "id": "whisper-large-v3-turbo" }
                  ]
                }
                """.trimIndent(),
            ),
        )
        val tinyPngB64 = java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3, 4))
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "choices": [
                    {
                      "message": {
                        "role": "assistant",
                        "content": "Mana rasm",
                        "images": [
                          { "type": "image_url", "image_url": { "url": "data:image/png;base64,$tinyPngB64" } }
                        ]
                      }
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )

        val base = server.url("/openrouter.ai/api/v1").toString()
        val repo = fakeConfig(ai = AiConfig(baseUrl = base, apiKey = "k-auto", model = "openai/gpt-4o-mini"))
        val inspector = uz.assistent.data.ai.HttpProviderInspector(OkHttpClient())
        val caps = inspector.inspect(repo.ai.value)
        assertEquals("google/gemini-2.5-flash-image", caps.imageGenModel)
        assertEquals("whisper-large-v3-turbo", caps.sttModel)

        val sttEngine = uz.assistent.data.voice.HttpSpeechTranscriptionEngine(repo, OkHttpClient(), inspector)
        assertTrue(sttEngine.isCloudAvailable())

        val tempDir = java.nio.file.Files.createTempDirectory("uzimg_test").toFile()
        try {
            val generator = uz.assistent.data.tools.ImageGenerator(tempDir, OkHttpClient(), repo, inspector)
            val generated = generator.generate("Tog' manzarasi")
            assertTrue(generated.isSuccess)
            val file = generated.getOrThrow()
            assertTrue(file.exists() && file.readBytes().contentEquals(byteArrayOf(1, 2, 3, 4)))

            val req1 = server.takeRequest()
            assertTrue(req1.path!!.contains("output_modalities=all"))
            val req2 = server.takeRequest()
            assertTrue(req2.path!!.endsWith("/chat/completions"))
            assertTrue(req2.body.readUtf8().contains(""""modalities":["image","text"]"""))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun autoTtsUsesGoogleSystemByDefault() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"data":[{"id":"tts-1"},{"id":"gpt-4o-mini"}]}"""))
        server.enqueue(MockResponse().setBody("MP3_BYTES"))

        val base = server.url("/v1").toString()
        val repo = fakeConfig(
            ai = AiConfig(baseUrl = base, apiKey = "k-tts", model = "gpt-4o-mini"),
            voice = uz.assistent.domain.model.VoiceConfig(provider = uz.assistent.domain.model.TtsProviderType.AUTO),
        )
        val inspector = uz.assistent.data.ai.HttpProviderInspector(OkHttpClient())
        inspector.inspect(repo.ai.value)

        val ttsEngine = uz.assistent.data.voice.HttpVoiceSynthesisEngine(repo, OkHttpClient(), inspector)
        val bytes = ttsEngine.synthesize("Salom dunyo")
        // AUTO rejimi Google TTS (tizim) ishlatadi; neyro TTS uchun provayder ochiq tanlanadi.
        assertEquals(null, bytes)

        val noTtsRepo = fakeConfig(
            ai = AiConfig(baseUrl = "https://api.groq.com/openai/v1", apiKey = "gsk", model = "llama-3.3-70b-versatile"),
            voice = uz.assistent.domain.model.VoiceConfig(provider = uz.assistent.domain.model.TtsProviderType.AUTO),
        )
        val noTtsEngine = uz.assistent.data.voice.HttpVoiceSynthesisEngine(noTtsRepo, OkHttpClient())
        assertEquals(null, noTtsEngine.synthesize("Salom"))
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

    @Test
    fun detectsProviderByKeyPrefixAndInspectsName() {
        val or = uz.assistent.data.ai.HttpProviderInspector.detectProviderByKey("sk-or-v1-abc123")
        assertEquals("OpenRouter", or?.name)
        assertEquals("https://openrouter.ai/api/v1", or?.baseUrl)

        val gemini = uz.assistent.data.ai.HttpProviderInspector.detectProviderByKey("AIzaSyDummyKey12345")
        assertEquals("Google Gemini", gemini?.name)

        val groq = uz.assistent.data.ai.HttpProviderInspector.detectProviderByKey("gsk_abcdef123456")
        assertEquals("Groq", groq?.name)

        val pplx = uz.assistent.data.ai.HttpProviderInspector.detectProviderByKey("pplx-123456")
        assertEquals("Perplexity", pplx?.name)

        val xai = uz.assistent.data.ai.HttpProviderInspector.detectProviderByKey("xai-123456")
        assertEquals("xAI Grok", xai?.name)

        val openai = uz.assistent.data.ai.HttpProviderInspector.detectProviderByKey("sk-proj-123456")
        assertEquals("OpenAI", openai?.name)

        assertEquals(null, uz.assistent.data.ai.HttpProviderInspector.detectProviderByKey("unknown-token"))
    }

    @Test
    fun tracksExactAndFallbackTokenUsage() = runBlocking {
        // 1. Streaming SSE with explicit usage chunk
        val sseBody = "data: {\"choices\":[{\"delta\":{\"content\":\"Salom\"}}]}\n\n" +
            "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":120,\"completion_tokens\":35}}\n\n" +
            "data: [DONE]\n\n"
        server.enqueue(MockResponse().setBody(sseBody))

        var recordedPrompt = 0L
        var recordedCompletion = 0L
        val trackedProvider = OpenAiCompatProvider(
            config = AiConfig(baseUrl = server.url("/v1").toString(), apiKey = "k", model = "m"),
            client = OkHttpClient(),
            onUsage = { p, c ->
                recordedPrompt = p
                recordedCompletion = c
            },
        )
        trackedProvider.stream(msgs).toList()
        assertEquals(120L, recordedPrompt)
        assertEquals(35L, recordedCompletion)

        // 2. Non-streaming complete() without usage falls back to character estimation (> 0)
        server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"Qisqa javob"}}]}"""))
        var fallbackPrompt = 0L
        var fallbackCompletion = 0L
        val fallbackProvider = OpenAiCompatProvider(
            config = AiConfig(baseUrl = server.url("/v1").toString(), apiKey = "k", model = "m"),
            client = OkHttpClient(),
            onUsage = { p, c ->
                fallbackPrompt = p
                fallbackCompletion = c
            },
        )
        assertEquals("Qisqa javob", fallbackProvider.complete(msgs))
        assertTrue(fallbackPrompt > 0L)
        assertTrue(fallbackCompletion > 0L)
    }

    private fun fakeConfig(
        ai: AiConfig = AiConfig(),
        voice: uz.assistent.domain.model.VoiceConfig = uz.assistent.domain.model.VoiceConfig(),
        stt: uz.assistent.domain.model.SttConfig = uz.assistent.domain.model.SttConfig(),
    ) = object : uz.assistent.domain.ai.ConfigRepository {
        override val ai = kotlinx.coroutines.flow.MutableStateFlow(ai)
        override val search = kotlinx.coroutines.flow.MutableStateFlow(uz.assistent.domain.model.SearchConfig())
        override val voice = kotlinx.coroutines.flow.MutableStateFlow(voice)
        override val stt = kotlinx.coroutines.flow.MutableStateFlow(stt)
        override val imageGen = kotlinx.coroutines.flow.MutableStateFlow(uz.assistent.domain.model.ImageGenConfig())
        override val github = kotlinx.coroutines.flow.MutableStateFlow(uz.assistent.domain.model.GitHubConfig())
        override val wakeWord = kotlinx.coroutines.flow.MutableStateFlow(uz.assistent.domain.model.WakeWordConfig())
        override val modelProfiles = kotlinx.coroutines.flow.MutableStateFlow(emptyList<uz.assistent.domain.model.ModelProfile>())
        override fun saveAi(config: AiConfig) = Unit
        override fun saveSearch(config: uz.assistent.domain.model.SearchConfig) = Unit
        override fun saveVoice(config: uz.assistent.domain.model.VoiceConfig) = Unit
        override fun saveStt(config: uz.assistent.domain.model.SttConfig) = Unit
        override fun saveImageGen(config: uz.assistent.domain.model.ImageGenConfig) = Unit
        override fun saveGitHub(config: uz.assistent.domain.model.GitHubConfig) = Unit
        override fun saveWakeWord(config: uz.assistent.domain.model.WakeWordConfig) = Unit
        override fun saveModelProfile(profile: uz.assistent.domain.model.ModelProfile) = Unit
        override fun deleteModelProfile(id: String) = Unit
        override fun activateModelProfile(id: String) = Unit
    }
}
