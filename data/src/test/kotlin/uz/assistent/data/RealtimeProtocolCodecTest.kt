package uz.assistent.data

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.data.voice.RealtimeProtocolCodec
import uz.assistent.domain.ai.RealtimeAudioFormat
import uz.assistent.domain.ai.RealtimeEndpointResolver
import uz.assistent.domain.ai.RealtimeEvent
import uz.assistent.domain.ai.RealtimeProtocol
import uz.assistent.domain.ai.RealtimeSessionConfig
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.DiscoveredModel
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.model.Role
import uz.assistent.domain.ai.RealtimeToolSpec
import uz.assistent.domain.tools.DangerousActionPolicy

class RealtimeProtocolCodecTest {

    private val decodeB64: (String) -> ByteArray = { Base64.getDecoder().decode(it) }

    @Test
    fun openAiSessionInit_enablesServerVadAndPcm16() {
        val cfg = RealtimeSessionConfig(
            protocol = RealtimeProtocol.OPENAI_REALTIME,
            endpointUrl = "wss://api.openai.com/v1/realtime?model=gpt-4o-realtime-preview",
            model = "gpt-4o-realtime-preview",
            apiKey = "sk-test-secret",
            instructions = "Qisqa javob ber",
            voice = "alloy",
        )
        val json = RealtimeProtocolCodec.encodeSessionInit(cfg)
        assertTrue(json.contains("\"session.update\""))
        assertTrue(json.contains("\"server_vad\""))
        assertTrue(json.contains("\"pcm16\""))
        assertTrue(json.contains("\"interrupt_response\":true"))
        assertFalse(json.contains("sk-test-secret"))
    }

    @Test
    fun geminiSessionInit_requestsAudioModality() {
        val cfg = RealtimeSessionConfig(
            protocol = RealtimeProtocol.GEMINI_LIVE,
            endpointUrl = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent",
            model = "gemini-2.0-flash-live-001",
            apiKey = "AIzaTestKey1234567890",
            instructions = "O'zbekcha gapir",
        )
        val json = RealtimeProtocolCodec.encodeSessionInit(cfg)
        assertTrue(json.contains("\"setup\""))
        assertTrue(json.contains("\"models/gemini-2.0-flash-live-001\""))
        assertTrue(json.contains("\"AUDIO\""))
        assertEquals(1, Regex("\"inputAudioTranscription\"").findAll(json).count())
        assertEquals(1, Regex("\"outputAudioTranscription\"").findAll(json).count())
        assertFalse(json.contains("AIzaTestKey1234567890"))

        val prefixedJson = RealtimeProtocolCodec.encodeSessionInit(cfg.copy(model = "models/gemini-2.0-flash-live-001"))
        assertFalse(prefixedJson.contains("models/models/"))
        assertTrue(prefixedJson.contains("\"models/gemini-2.0-flash-live-001\""))
    }

    @Test
    fun sessionInit_encodesToolSchemasForOpenAiAndGemini() {
        val tool = RealtimeToolSpec(
            name = "calculate",
            description = "Hisoblash",
            parametersJsonSchema = """{"type":"object","properties":{"expression":{"type":"string"}}}""",
        )
        val openAiJson = RealtimeProtocolCodec.encodeSessionInit(
            RealtimeSessionConfig(
                protocol = RealtimeProtocol.OPENAI_REALTIME,
                endpointUrl = "wss://api.openai.com/v1/realtime?model=gpt-4o-realtime-preview",
                model = "gpt-4o-realtime-preview",
                apiKey = "sk-test",
                instructions = "Test",
                tools = listOf(tool),
            ),
        )
        assertTrue(openAiJson.contains("\"tool_choice\":\"auto\""))
        assertTrue(openAiJson.contains("\"type\":\"function\""))
        assertTrue(openAiJson.contains("\"name\":\"calculate\""))

        val geminiJson = RealtimeProtocolCodec.encodeSessionInit(
            RealtimeSessionConfig(
                protocol = RealtimeProtocol.GEMINI_LIVE,
                endpointUrl = "wss://generativelanguage.googleapis.com/ws/test",
                model = "gemini-2.0-flash-live-001",
                apiKey = "AIzaTest",
                instructions = "Test",
                tools = listOf(tool),
            ),
        )
        assertTrue(geminiJson.contains("\"functionDeclarations\""))
        assertTrue(geminiJson.contains("\"name\":\"calculate\""))
        assertTrue(geminiJson.contains("\"expression\""))
    }

    @Test
    fun openAiEvents_parseSpeechTranscriptAudioTextAndSanitizeError() {
        assertEquals(
            listOf(RealtimeEvent.SpeechStarted),
            RealtimeProtocolCodec.parseServerEvent(
                RealtimeProtocol.OPENAI_REALTIME,
                """{"type":"input_audio_buffer.speech_started"}""",
                decodeB64,
            ),
        )
        assertEquals(
            listOf(RealtimeEvent.SpeechStopped),
            RealtimeProtocolCodec.parseServerEvent(
                RealtimeProtocol.OPENAI_REALTIME,
                """{"type":"input_audio_buffer.speech_stopped"}""",
                decodeB64,
            ),
        )
        assertEquals(
            listOf(RealtimeEvent.PartialTranscript("Salom ")),
            RealtimeProtocolCodec.parseServerEvent(
                RealtimeProtocol.OPENAI_REALTIME,
                """{"type":"conversation.item.input_audio_transcription.delta","delta":"Salom "}""",
                decodeB64,
            ),
        )
        assertEquals(
            listOf(RealtimeEvent.FinalTranscript("Salom janob")),
            RealtimeProtocolCodec.parseServerEvent(
                RealtimeProtocol.OPENAI_REALTIME,
                """{"type":"conversation.item.input_audio_transcription.completed","transcript":"Salom janob"}""",
                decodeB64,
            ),
        )

        val pcmSample = byteArrayOf(1, 2, 3, 4)
        val b64 = Base64.getEncoder().encodeToString(pcmSample)
        val audioEvents = RealtimeProtocolCodec.parseServerEvent(
            RealtimeProtocol.OPENAI_REALTIME,
            """{"type":"response.audio.delta","delta":"$b64"}""",
            decodeB64,
        )
        assertEquals(1, audioEvents.size)
        val chunk = audioEvents[0] as RealtimeEvent.ResponseAudioChunk
        assertTrue(pcmSample.contentEquals(chunk.pcmBytes))
        assertEquals(RealtimeAudioFormat.SAMPLE_RATE_HZ, chunk.sampleRateHz)

        assertEquals(
            listOf(RealtimeEvent.ResponseText("Tayyor", isFinal = true)),
            RealtimeProtocolCodec.parseServerEvent(
                RealtimeProtocol.OPENAI_REALTIME,
                """{"type":"response.audio_transcript.done","transcript":"Tayyor"}""",
                decodeB64,
            ),
        )

        val errEvents = RealtimeProtocolCodec.parseServerEvent(
            RealtimeProtocol.OPENAI_REALTIME,
            """{"type":"error","error":{"message":"Invalid key sk-1234567890abcdef123456"}}""",
            decodeB64,
        )
        assertEquals(1, errEvents.size)
        val errMsg = (errEvents[0] as RealtimeEvent.Error).message
        assertFalse(errMsg.contains("sk-1234567890abcdef123456"))
    }

    @Test
    fun openAiAndGeminiToolCalls_parseToolCallRequestAndEncodeToolResult() {
        val openAiEvents = RealtimeProtocolCodec.parseServerEvent(
            RealtimeProtocol.OPENAI_REALTIME,
            """{"type":"response.function_call_arguments.done","call_id":"call_42","name":"calculate","arguments":"{\"expression\":\"2+2\"}"}""",
            decodeB64,
        )
        assertEquals(
            listOf(RealtimeEvent.ToolCallRequest("call_42", "calculate", """{"expression":"2+2"}""")),
            openAiEvents,
        )

        val geminiEvents = RealtimeProtocolCodec.parseServerEvent(
            RealtimeProtocol.GEMINI_LIVE,
            """{"toolCall":{"functionCalls":[{"id":"fn_7","name":"open_app","args":{"app":"Telegram"}}]}}""",
            decodeB64,
        )
        assertEquals(1, geminiEvents.size)
        val geminiToolCall = geminiEvents.single() as RealtimeEvent.ToolCallRequest
        assertEquals("fn_7", geminiToolCall.callId)
        assertEquals("open_app", geminiToolCall.toolName)
        assertTrue(geminiToolCall.argumentsJson.contains("Telegram"))

        val openAiFrames = RealtimeProtocolCodec.encodeToolResult(
            RealtimeProtocol.OPENAI_REALTIME,
            callId = "call_42",
            toolName = "calculate",
            outputText = "2+2 = 4",
        )
        assertEquals(2, openAiFrames.size)
        assertTrue(openAiFrames[0].contains("\"function_call_output\""))
        assertTrue(openAiFrames[0].contains("\"call_id\":\"call_42\""))
        assertTrue(openAiFrames[0].contains("2+2 = 4"))
        assertTrue(openAiFrames[1].contains("\"response.create\""))

        val geminiFrames = RealtimeProtocolCodec.encodeToolResult(
            RealtimeProtocol.GEMINI_LIVE,
            callId = "fn_7",
            toolName = "open_app",
            outputText = "Telegram ochildi",
        )
        assertEquals(1, geminiFrames.size)
        assertTrue(geminiFrames[0].contains("\"toolResponse\""))
        assertTrue(geminiFrames[0].contains("\"functionResponses\""))
        assertTrue(geminiFrames[0].contains("\"id\":\"fn_7\""))
        assertTrue(geminiFrames[0].contains("Telegram ochildi"))
    }

    @Test
    fun geminiEvents_parseInterruptedAudioTextTurnCompleteAndTranscription() {
        val pcmSample = byteArrayOf(10, 20, 30, 40)
        val b64 = Base64.getEncoder().encodeToString(pcmSample)
        val raw = """
            {
              "serverContent": {
                "interrupted": true,
                "modelTurn": {
                  "parts": [
                    {"text": "Salom!"},
                    {"inlineData": {"mimeType": "audio/pcm;rate=24000", "data": "$b64"}}
                  ]
                },
                "turnComplete": true,
                "inputTranscription": {"text": "Hozir soat necha?"},
                "outputTranscription": {"text": "Soat 10:00."}
              }
            }
        """.trimIndent()
        val events = RealtimeProtocolCodec.parseServerEvent(RealtimeProtocol.GEMINI_LIVE, raw, decodeB64)
        assertTrue(events.contains(RealtimeEvent.SpeechStarted))
        assertTrue(events.contains(RealtimeEvent.ResponseText("Salom!", isFinal = false)))
        assertTrue(events.contains(RealtimeEvent.ResponseText("Soat 10:00.", isFinal = false)))
        assertTrue(events.contains(RealtimeEvent.ResponseText("", isFinal = true)))
        assertTrue(events.contains(RealtimeEvent.FinalTranscript("Hozir soat necha?")))
        val audio = events.filterIsInstance<RealtimeEvent.ResponseAudioChunk>().single()
        assertTrue(pcmSample.contentEquals(audio.pcmBytes))
        assertEquals(RealtimeAudioFormat.GEMINI_OUTPUT_SAMPLE_RATE_HZ, audio.sampleRateHz)
    }

    @Test
    fun bargeInCancel_emitsResponseCancelForOpenAiAndNullForGemini() {
        val openAiCancel = RealtimeProtocolCodec.encodeCancelResponse(RealtimeProtocol.OPENAI_REALTIME)
        assertNotNull(openAiCancel)
        assertTrue(openAiCancel!!.contains("\"response.cancel\""))
        assertNull(RealtimeProtocolCodec.encodeCancelResponse(RealtimeProtocol.GEMINI_LIVE))
    }

    @Test
    fun reconnectContext_truncatesToLast20Messages() {
        val messages = (1..30).map { i ->
            ChatMessage(
                role = if (i % 2 == 1) Role.USER else Role.ASSISTANT,
                content = "msg-$i",
            )
        }
        val openAiFrames = RealtimeProtocolCodec.encodeContextMessages(RealtimeProtocol.OPENAI_REALTIME, messages)
        assertEquals(RealtimeAudioFormat.MAX_RECONNECT_CONTEXT_MESSAGES, openAiFrames.size)
        assertFalse(openAiFrames.any { it.contains("msg-10\"") })
        assertTrue(openAiFrames.first().contains("msg-11"))
        assertTrue(openAiFrames.last().contains("msg-30"))

        val geminiFrames = RealtimeProtocolCodec.encodeContextMessages(RealtimeProtocol.GEMINI_LIVE, messages)
        assertEquals(1, geminiFrames.size)
        assertFalse(geminiFrames[0].contains("\"msg-10\""))
        assertTrue(geminiFrames[0].contains("\"msg-11\""))
        assertTrue(geminiFrames[0].contains("\"msg-30\""))
    }

    @Test
    fun reconnectBackoffSchedule_isExactExponentialFiveAttempts() {
        assertEquals(
            listOf(1_000L, 2_000L, 4_000L, 8_000L, 8_000L),
            RealtimeAudioFormat.RECONNECT_BACKOFF_MS,
        )
    }

    @Test
    fun endpointResolver_neverGuessesUnsupportedProviders() {
        val unsupported = RealtimeEndpointResolver.resolveSession(
            aiConfig = AiConfig(
                baseUrl = "https://openrouter.ai/api/v1",
                apiKey = "sk-or-test-key",
                model = "openai/gpt-4o-mini",
            ),
            capabilities = ProviderCapabilities(),
            instructions = "Test",
        )
        assertNull(unsupported)

        val openAiSession = RealtimeEndpointResolver.resolveSession(
            aiConfig = AiConfig(
                baseUrl = "https://api.openai.com/v1",
                apiKey = "sk-test",
                model = "gpt-4o-realtime-preview",
            ),
            capabilities = ProviderCapabilities(),
            instructions = "Test",
        )
        assertNotNull(openAiSession)
        assertEquals(RealtimeProtocol.OPENAI_REALTIME, openAiSession!!.protocol)
        assertTrue(openAiSession.endpointUrl.startsWith("wss://api.openai.com/v1/realtime?model="))

        val geminiFromCaps = RealtimeEndpointResolver.resolveSession(
            aiConfig = AiConfig(
                baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
                apiKey = "AIzaTest",
                model = "gemini-2.0-flash",
            ),
            capabilities = ProviderCapabilities(
                models = listOf(DiscoveredModel(id = "gemini-2.0-flash-live-001", name = "Gemini Live")),
            ),
            instructions = "Test",
        )
        assertNotNull(geminiFromCaps)
        assertEquals(RealtimeProtocol.GEMINI_LIVE, geminiFromCaps!!.protocol)
    }

    @Test
    fun voiceConfirmationPolicy_strictlyRequiresExplicitApproval() {
        assertTrue(DangerousActionPolicy.isExplicitApproval("ha"))
        assertTrue(DangerousActionPolicy.isExplicitApproval("Ha, yubor"))
        assertFalse(DangerousActionPolicy.isExplicitApproval("yo'q"))
        assertFalse(DangerousActionPolicy.isExplicitApproval("yoq, bekor qil"))
        assertFalse(DangerousActionPolicy.isExplicitApproval("balki"))
        assertFalse(DangerousActionPolicy.isExplicitApproval(""))
    }

    @Test
    fun imageFrameEncoding_matchesOpenAiAndGeminiLiveSchemas() {
        val sampleJpeg = "/9j/4AAQSkZJRg=="
        val openAiFrame = RealtimeProtocolCodec.encodeImageFrame(RealtimeProtocol.OPENAI_REALTIME, sampleJpeg)
        assertTrue(openAiFrame.contains("\"conversation.item.create\""))
        assertTrue(openAiFrame.contains("\"input_image\""))
        assertTrue(openAiFrame.contains("data:image/jpeg;base64,$sampleJpeg"))

        val geminiFrame = RealtimeProtocolCodec.encodeImageFrame(RealtimeProtocol.GEMINI_LIVE, sampleJpeg)
        assertTrue(geminiFrame.contains("\"realtimeInput\""))
        assertTrue(geminiFrame.contains("\"mediaChunks\""))
        assertTrue(geminiFrame.contains("\"image/jpeg\""))
        assertTrue(geminiFrame.contains(sampleJpeg))
    }
}
