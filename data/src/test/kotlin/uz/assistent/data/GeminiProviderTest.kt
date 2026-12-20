package uz.assistent.data

import java.net.UnknownHostException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import uz.assistent.data.ai.GeminiCodec
import uz.assistent.data.ai.GeminiProvider
import uz.assistent.data.ai.HttpProviderInspector
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.AiException
import uz.assistent.domain.ai.ToolResult
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.tools.ApiConfigPolicy

class GeminiProviderTest {

    private lateinit var server: MockWebServer
    private val json = Json { ignoreUnknownKeys = true }
    private val testKey = "AIzaSyFakeSecretKeyValueForTesting9876"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun testConfig(model: String = "gemini-2.5-flash"): AiConfig = AiConfig(
        baseUrl = server.url("/v1beta").toString().trimEnd('/'),
        apiKey = testKey,
        model = model,
    )

    private class FakeTool(
        override val name: String,
        override val description: String,
        override val parametersHint: String,
        private val onExecute: (Map<String, String>) -> ToolResult,
    ) : AgentTool {
        var callCount: Int = 0
            private set

        override suspend fun execute(args: Map<String, String>): ToolResult {
            callCount++
            return onExecute(args)
        }
    }

    @Test
    fun buildFunctionDeclarations_mapsToolMetadataAndParametersSchema() {
        val calcTool = FakeTool(
            name = "calculate",
            description = "Hisoblash",
            parametersHint = """{"expression":"2+2"}""",
        ) { ToolResult("4") }
        val timeTool = FakeTool(
            name = "get_time",
            description = "Soatni olish",
            parametersHint = "{}",
        ) { ToolResult("14:30") }

        val declarations = GeminiCodec.buildFunctionDeclarations(listOf(calcTool, timeTool), json)
        assertEquals(2, declarations.size)

        val first = declarations[0].jsonObject
        assertEquals("calculate", first["name"]?.jsonPrimitive?.content)
        assertEquals("Hisoblash", first["description"]?.jsonPrimitive?.content)
        val params = first["parameters"]?.jsonObject
        assertNotNull(params)
        assertEquals("OBJECT", params?.get("type")?.jsonPrimitive?.content)
        assertEquals(
            "STRING",
            params?.get("properties")?.jsonObject?.get("expression")?.jsonObject?.get("type")?.jsonPrimitive?.content,
        )

        val second = declarations[1].jsonObject
        assertEquals("get_time", second["name"]?.jsonPrimitive?.content)
        assertFalse(second.containsKey("parameters"))
    }

    @Test
    fun endpointUrl_normalizesOpenAiSuffixAndNeverIncludesApiKey() {
        val url = GeminiCodec.endpointUrl(
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai/",
            model = "models/gemini-2.5-flash",
            stream = true,
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:streamGenerateContent?alt=sse",
            url,
        )
        assertFalse(url.contains(testKey))
        assertFalse(url.contains("key="))
    }

    @Test
    fun parseResponse_extractsFunctionCallsTextAndUsageAndSkipsThoughtParts() {
        val raw = """
            {
              "candidates": [{
                "content": {
                  "parts": [
                    {"text": "thinking...", "thought": true},
                    {"functionCall": {"name": "get_time", "args": {"zone": "Asia/Tashkent"}}},
                    {"text": "Tekshiryapman"}
                  ]
                }
              }],
              "usageMetadata": {
                "promptTokenCount": 12,
                "candidatesTokenCount": 8,
                "totalTokenCount": 20
              }
            }
        """.trimIndent()

        val parsed = GeminiCodec.parseResponse(raw, json)
        assertEquals("Tekshiryapman", parsed.text)
        assertEquals(1, parsed.functionCalls.size)
        assertEquals("get_time", parsed.functionCalls.first().name)
        assertEquals("Asia/Tashkent", parsed.functionCalls.first().arguments["zone"])
        assertEquals(12L, parsed.usage?.promptTokens)
        assertEquals(8L, parsed.usage?.completionTokens)
    }

    @Test
    fun mapHttpError_returnsUzbekMessagesAndMasksApiKey() {
        val invalid = GeminiCodec.mapHttpError(
            statusCode = 400,
            rawBody = """{"error":{"message":"API_KEY_INVALID for key $testKey"}}""",
            apiKey = testKey,
            json = json,
        )
        assertEquals(ApiConfigPolicy.ERROR_INVALID_KEY, invalid)
        assertFalse(invalid.contains(testKey))

        val quota = GeminiCodec.mapHttpError(
            statusCode = 429,
            rawBody = """{"error":{"message":"RESOURCE_EXHAUSTED quota exceeded"}}""",
            apiKey = testKey,
            json = json,
        )
        assertEquals(ApiConfigPolicy.ERROR_QUOTA_OR_LIMIT, quota)

        val notFound = GeminiCodec.mapHttpError(
            statusCode = 404,
            rawBody = """{"error":{"message":"models/bad-model is not found"}}""",
            apiKey = testKey,
            json = json,
        )
        assertEquals(ApiConfigPolicy.ERROR_MODEL_NOT_FOUND, notFound)

        val unknown = GeminiCodec.mapHttpError(
            statusCode = 418,
            rawBody = """{"error":{"message":"Rejected $testKey"}}""",
            apiKey = testKey,
            json = json,
        )
        assertFalse(unknown.contains(testKey))
        assertTrue(unknown.contains("9876"))
    }

    @Test
    fun complete_executesSafeToolAndSendsFunctionResponseForFinalAnswer() = runTest {
        val getTimeTool = FakeTool(
            name = "get_time",
            description = "Soatni olish",
            parametersHint = "{}",
        ) { ToolResult(output = "Hozirgi vaqt: 14:30", displayInput = "Soat", displayOutput = "14:30") }

        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "candidates": [{
                    "content": {
                      "role": "model",
                      "parts": [{"functionCall": {"name": "get_time", "args": {}}, "thoughtSignature": "sig-123"}]
                    }
                  }],
                  "usageMetadata": {"promptTokenCount": 10, "candidatesTokenCount": 4, "totalTokenCount": 14}
                }
                """.trimIndent(),
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "candidates": [{
                    "content": {
                      "role": "model",
                      "parts": [{"text": "Hozir soat 14:30."}]
                    }
                  }],
                  "usageMetadata": {"promptTokenCount": 18, "candidatesTokenCount": 6, "totalTokenCount": 24}
                }
                """.trimIndent(),
            ),
        )

        val emittedSteps = mutableListOf<ToolStep>()
        var reportedPrompt = 0L
        var reportedComp = 0L
        val provider = GeminiProvider(
            config = testConfig(),
            client = OkHttpClient(),
            tools = listOf(getTimeTool),
            onUsage = { p, c ->
                reportedPrompt = p
                reportedComp = c
            },
            onToolStep = { emittedSteps += it },
        )

        val answer = provider.complete(
            listOf(
                ChatMessage(role = Role.SYSTEM, content = "O'zbekcha javob ber."),
                ChatMessage(role = Role.USER, content = "Soat necha?"),
            ),
        )

        assertEquals("Hozir soat 14:30.", answer)
        assertEquals(1, getTimeTool.callCount)
        assertEquals(1, emittedSteps.size)
        assertEquals("get_time", emittedSteps.first().toolName)
        assertEquals(28L, reportedPrompt)
        assertEquals(10L, reportedComp)

        val firstReq = server.takeRequest()
        assertEquals(testKey, firstReq.getHeader("x-goog-api-key"))
        assertFalse(firstReq.path.orEmpty().contains(testKey))
        assertTrue(firstReq.body.readUtf8().contains("functionDeclarations"))

        val secondReq = server.takeRequest()
        val secondBody = secondReq.body.readUtf8()
        assertTrue(secondBody.contains("functionResponse"))
        assertTrue(secondBody.contains("Hozirgi vaqt: 14:30"))
        assertTrue(secondBody.contains("thoughtSignature"))
    }

    @Test
    fun streamWithTools_handlesSseToolRoundTripAndStreamsFinalTokens() = runTest {
        val getTimeTool = FakeTool(
            name = "get_time",
            description = "Soatni olish",
            parametersHint = "{}",
        ) { ToolResult(output = "09:15", displayInput = "Soat", displayOutput = "09:15") }

        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"candidates\":[{\"content\":{\"parts\":[{\"functionCall\":{\"name\":\"get_time\",\"args\":{}}}]}}]}\n\n",
                ),
        )
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Hozir \"}]}}]}\n\n" +
                        "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"09:15.\"}]}}],\"usageMetadata\":{\"promptTokenCount\":5,\"candidatesTokenCount\":3,\"totalTokenCount\":8}}\n\n",
                ),
        )

        val steps = mutableListOf<ToolStep>()
        val provider = GeminiProvider(
            config = testConfig(),
            client = OkHttpClient(),
            tools = listOf(getTimeTool),
        )
        val tokens = provider.streamWithTools(
            listOf(ChatMessage(role = Role.USER, content = "soat necha")),
        ) { steps += it }.toList()

        assertEquals("Hozir 09:15.", tokens.joinToString(""))
        assertEquals(1, getTimeTool.callCount)
        assertEquals("get_time", steps.single().toolName)
    }

    @Test
    fun complete_doesNotAutoExecuteDangerousToolAndEmitsConfirmationStep() = runTest {
        val smsTool = FakeTool(
            name = "send_sms",
            description = "SMS yuborish",
            parametersHint = """{"name":"Ali","number":"+998901234567","text":"Salom"}""",
        ) { ToolResult("Should never run", actionType = "SMS") }

        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "candidates": [{
                    "content": {
                      "parts": [{
                        "functionCall": {
                          "name": "send_sms",
                          "args": {"name": "Ali", "number": "+998901234567", "text": "Salom"}
                        }
                      }]
                    }
                  }]
                }
                """.trimIndent(),
            ),
        )

        val emittedSteps = mutableListOf<ToolStep>()
        val provider = GeminiProvider(
            config = testConfig(),
            client = OkHttpClient(),
            tools = listOf(smsTool),
            onToolStep = { emittedSteps += it },
        )

        val reply = provider.complete(listOf(ChatMessage(role = Role.USER, content = "Ali'ga Salom deb SMS yubor")))
        assertEquals(0, smsTool.callCount)
        assertEquals("Ali'ga SMS yuborilsinmi?", reply)
        assertEquals(1, emittedSteps.size)
        assertEquals("SMS", emittedSteps.first().actionType)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun complete_mapsOfflineAndMissingModelErrorsToUzbek() = runTest {
        val offlineClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { throw UnknownHostException("no network") })
            .build()
        val offlineProvider = GeminiProvider(testConfig(), offlineClient)
        val netErr = runCatching {
            offlineProvider.complete(listOf(ChatMessage(role = Role.USER, content = "Salom")))
        }.exceptionOrNull()
        assertTrue(netErr is AiException)
        assertEquals(ApiConfigPolicy.ERROR_NO_INTERNET, netErr?.message)

        val missingModelProvider = GeminiProvider(testConfig(model = ""), OkHttpClient())
        val modelErr = runCatching {
            missingModelProvider.complete(listOf(ChatMessage(role = Role.USER, content = "Salom")))
        }.exceptionOrNull()
        assertTrue(modelErr is AiException)
        assertEquals(ApiConfigPolicy.ERROR_MODEL_NOT_FOUND, modelErr?.message)
    }

    @Test
    fun inspector_detectsGeminiV1BetaAndParsesGenerateContentModelsOnly() {
        val detected = HttpProviderInspector.detectProviderByKey(testKey)
        assertEquals("Google Gemini", detected?.name)
        assertEquals("https://generativelanguage.googleapis.com/v1beta", detected?.baseUrl)

        val raw = """
            {
              "models": [
                {
                  "name": "models/gemini-2.5-flash",
                  "displayName": "Gemini 2.5 Flash",
                  "supportedGenerationMethods": ["generateContent", "countTokens"]
                },
                {
                  "name": "models/gemini-2.5-flash-live",
                  "displayName": "Gemini Live",
                  "supportedGenerationMethods": ["bidiGenerateContent"]
                },
                {
                  "name": "models/text-embedding-004",
                  "displayName": "Embedding 004",
                  "supportedGenerationMethods": ["embedContent"]
                }
              ]
            }
        """.trimIndent()
        val caps = HttpProviderInspector.parseModelsResponse(
            raw = raw,
            config = AiConfig(
                baseUrl = "https://generativelanguage.googleapis.com/v1beta",
                apiKey = testKey,
                model = "gemini-2.5-flash",
            ),
            json = json,
        )
        assertEquals(2, caps.models.size)
        assertEquals("gemini-2.5-flash", caps.models.first().id)
        assertTrue(caps.models.any { it.id == "gemini-2.5-flash-live" && it.supportsRealtime })
    }
}
