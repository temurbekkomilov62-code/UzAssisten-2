package uz.assistent.data.voice

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import uz.assistent.domain.ai.RealtimeAudioFormat
import uz.assistent.domain.ai.RealtimeEndpointResolver
import uz.assistent.domain.ai.RealtimeEvent
import uz.assistent.domain.ai.RealtimeProtocol
import uz.assistent.domain.ai.RealtimeSessionConfig
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.Role
import uz.assistent.domain.tools.ApiConfigPolicy

/**
 * OpenAI Realtime va Gemini Live WebSocket JSON protokollarini kodlash/dekodlash.
 * Audio baytlari, kalitlar va xom matnlar logga yozilmaydi.
 */
object RealtimeProtocolCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encodeSessionInit(config: RealtimeSessionConfig): String = when (config.protocol) {
        RealtimeProtocol.OPENAI_REALTIME -> buildJsonObject {
            put("type", "session.update")
            putJsonObject("session") {
                put("instructions", config.instructions)
                if (config.voice.isNotBlank()) {
                    put("voice", config.voice)
                }
                put("input_audio_format", "pcm16")
                put("output_audio_format", "pcm16")
                putJsonObject("input_audio_transcription") {
                    put("model", "whisper-1")
                }
                putJsonObject("turn_detection") {
                    put("type", "server_vad")
                    put("create_response", true)
                    put("interrupt_response", true)
                }
                if (config.tools.isNotEmpty()) {
                    put("tool_choice", "auto")
                    putJsonArray("tools") {
                        config.tools.forEach { tool ->
                            val params = runCatching {
                                json.parseToJsonElement(tool.parametersJsonSchema).jsonObject
                            }.getOrElse {
                                buildJsonObject {
                                    put("type", "object")
                                    putJsonObject("properties") {}
                                }
                            }
                            addJsonObject {
                                put("type", "function")
                                put("name", tool.name)
                                put("description", tool.description)
                                put("parameters", params)
                            }
                        }
                    }
                }
            }
        }.toString()

        RealtimeProtocol.GEMINI_LIVE -> buildJsonObject {
            putJsonObject("setup") {
                val modelName = if (config.model.startsWith("models/")) {
                    config.model
                } else {
                    "models/${config.model}"
                }
                put("model", modelName)
                putJsonObject("generationConfig") {
                    putJsonArray("responseModalities") {
                        add(kotlinx.serialization.json.JsonPrimitive("AUDIO"))
                    }
                }
                putJsonObject("systemInstruction") {
                    putJsonArray("parts") {
                        addJsonObject {
                            put("text", config.instructions)
                        }
                    }
                }
                putJsonObject("inputAudioTranscription") {}
                putJsonObject("outputAudioTranscription") {}
                putJsonObject("inputAudioTranscription") {}
                putJsonObject("outputAudioTranscription") {}
                if (config.tools.isNotEmpty()) {
                    putJsonArray("tools") {
                        addJsonObject {
                            putJsonArray("functionDeclarations") {
                                config.tools.forEach { tool ->
                                    val params = runCatching {
                                        json.parseToJsonElement(tool.parametersJsonSchema).jsonObject
                                    }.getOrElse {
                                        buildJsonObject {
                                            put("type", "object")
                                            putJsonObject("properties") {}
                                        }
                                    }
                                    addJsonObject {
                                        put("name", tool.name)
                                        put("description", tool.description)
                                        put("parameters", params)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }.toString()
    }

    fun encodeAudioAppend(protocol: RealtimeProtocol, base64Audio: String): String = when (protocol) {
        RealtimeProtocol.OPENAI_REALTIME -> buildJsonObject {
            put("type", "input_audio_buffer.append")
            put("audio", base64Audio)
        }.toString()

        RealtimeProtocol.GEMINI_LIVE -> buildJsonObject {
            putJsonObject("realtimeInput") {
                putJsonArray("mediaChunks") {
                    addJsonObject {
                        put("mimeType", "audio/pcm;rate=${RealtimeAudioFormat.GEMINI_INPUT_SAMPLE_RATE_HZ}")
                        put("data", base64Audio)
                    }
                }
            }
        }.toString()
    }

    fun encodeImageFrame(protocol: RealtimeProtocol, base64Jpeg: String): String = when (protocol) {
        RealtimeProtocol.OPENAI_REALTIME -> buildJsonObject {
            put("type", "conversation.item.create")
            putJsonObject("item") {
                put("type", "message")
                put("role", "user")
                putJsonArray("content") {
                    addJsonObject {
                        put("type", "input_image")
                        put("image_url", "data:image/jpeg;base64,$base64Jpeg")
                    }
                }
            }
        }.toString()

        RealtimeProtocol.GEMINI_LIVE -> buildJsonObject {
            putJsonObject("realtimeInput") {
                putJsonArray("mediaChunks") {
                    addJsonObject {
                        put("mimeType", "image/jpeg")
                        put("data", base64Jpeg)
                    }
                }
            }
        }.toString()
    }

    fun encodeCancelResponse(protocol: RealtimeProtocol): String? = when (protocol) {
        RealtimeProtocol.OPENAI_REALTIME -> buildJsonObject {
            put("type", "response.cancel")
        }.toString()

        // Gemini Live interrupts automatically when server detects user speech in realtimeInput.
        RealtimeProtocol.GEMINI_LIVE -> null
    }

    fun encodeToolResult(
        protocol: RealtimeProtocol,
        callId: String,
        toolName: String,
        outputText: String,
    ): List<String> = when (protocol) {
        RealtimeProtocol.OPENAI_REALTIME -> listOf(
            buildJsonObject {
                put("type", "conversation.item.create")
                putJsonObject("item") {
                    put("type", "function_call_output")
                    put("call_id", callId)
                    put("output", outputText)
                }
            }.toString(),
            buildJsonObject {
                put("type", "response.create")
            }.toString(),
        )

        RealtimeProtocol.GEMINI_LIVE -> listOf(
            buildJsonObject {
                putJsonObject("toolResponse") {
                    putJsonArray("functionResponses") {
                        addJsonObject {
                            if (callId.isNotBlank()) put("id", callId)
                            put("name", toolName)
                            putJsonObject("response") {
                                put("result", outputText)
                            }
                        }
                    }
                }
            }.toString(),
        )
    }

    fun encodeUserText(protocol: RealtimeProtocol, text: String): String = when (protocol) {
        RealtimeProtocol.OPENAI_REALTIME -> buildJsonObject {
            put("type", "conversation.item.create")
            putJsonObject("item") {
                put("type", "message")
                put("role", "user")
                putJsonArray("content") {
                    addJsonObject {
                        put("type", "input_text")
                        put("text", text)
                    }
                }
            }
        }.toString()

        RealtimeProtocol.GEMINI_LIVE -> buildJsonObject {
            putJsonObject("clientContent") {
                putJsonArray("turns") {
                    addJsonObject {
                        put("role", "user")
                        putJsonArray("parts") {
                            addJsonObject { put("text", text) }
                        }
                    }
                }
                put("turnComplete", true)
            }
        }.toString()
    }

    fun encodeContextMessages(
        protocol: RealtimeProtocol,
        messages: List<ChatMessage>,
    ): List<String> {
        val recent = messages
            .filter { it.role == Role.USER || it.role == Role.ASSISTANT }
            .filter { it.content.isNotBlank() }
            .takeLast(RealtimeAudioFormat.MAX_RECONNECT_CONTEXT_MESSAGES)
        if (recent.isEmpty()) return emptyList()

        return when (protocol) {
            RealtimeProtocol.OPENAI_REALTIME -> recent.map { msg ->
                val roleStr = if (msg.role == Role.USER) "user" else "assistant"
                val contentType = if (msg.role == Role.USER) "input_text" else "text"
                buildJsonObject {
                    put("type", "conversation.item.create")
                    putJsonObject("item") {
                        put("type", "message")
                        put("role", roleStr)
                        putJsonArray("content") {
                            addJsonObject {
                                put("type", contentType)
                                put("text", msg.content)
                            }
                        }
                    }
                }.toString()
            }

            RealtimeProtocol.GEMINI_LIVE -> listOf(
                buildJsonObject {
                    putJsonObject("clientContent") {
                        put("turns", buildJsonArray {
                            recent.forEach { msg ->
                                addJsonObject {
                                    put("role", if (msg.role == Role.USER) "user" else "model")
                                    putJsonArray("parts") {
                                        addJsonObject { put("text", msg.content) }
                                    }
                                }
                            }
                        })
                        put("turnComplete", false)
                    }
                }.toString(),
            )
        }
    }

    fun parseServerEvent(
        protocol: RealtimeProtocol,
        rawJson: String,
        decodeBase64: (String) -> ByteArray,
    ): List<RealtimeEvent> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return emptyList()

        return when (protocol) {
            RealtimeProtocol.OPENAI_REALTIME -> parseOpenAiEvent(root, decodeBase64)
            RealtimeProtocol.GEMINI_LIVE -> parseGeminiEvent(root, decodeBase64)
        }
    }

    private fun parseOpenAiEvent(
        root: kotlinx.serialization.json.JsonObject,
        decodeBase64: (String) -> ByteArray,
    ): List<RealtimeEvent> {
        val type = root["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return when (type) {
            "input_audio_buffer.speech_started" -> listOf(RealtimeEvent.SpeechStarted)
            "input_audio_buffer.speech_stopped" -> listOf(RealtimeEvent.SpeechStopped)
            "conversation.item.input_audio_transcription.delta" -> {
                val delta = root["delta"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (delta.isNotEmpty()) listOf(RealtimeEvent.PartialTranscript(delta)) else emptyList()
            }
            "conversation.item.input_audio_transcription.completed" -> {
                val text = root["transcript"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                if (text.isNotEmpty()) listOf(RealtimeEvent.FinalTranscript(text)) else emptyList()
            }
            "response.audio.delta" -> {
                val b64 = root["delta"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (b64.isEmpty()) return emptyList()
                val bytes = runCatching { decodeBase64(b64) }.getOrNull() ?: return emptyList()
                if (bytes.isEmpty()) emptyList() else listOf(
                    RealtimeEvent.ResponseAudioChunk(bytes, RealtimeAudioFormat.SAMPLE_RATE_HZ),
                )
            }
            "response.audio_transcript.delta", "response.text.delta" -> {
                val delta = root["delta"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (delta.isNotEmpty()) listOf(RealtimeEvent.ResponseText(delta, isFinal = false)) else emptyList()
            }
            "response.audio_transcript.done", "response.text.done" -> {
                val text = root["transcript"]?.jsonPrimitive?.contentOrNull
                    ?: root["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (text.isNotEmpty()) listOf(RealtimeEvent.ResponseText(text, isFinal = true)) else emptyList()
            }
            "response.function_call_arguments.done" -> {
                val callId = root["call_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val name = root["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val args = root["arguments"]?.jsonPrimitive?.contentOrNull ?: "{}"
                if (name.isNotBlank()) {
                    listOf(RealtimeEvent.ToolCallRequest(callId = callId, toolName = name, argumentsJson = args))
                } else {
                    emptyList()
                }
            }
            "error" -> {
                val rawErr = root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                    ?: "Realtime xatolik yuz berdi."
                listOf(RealtimeEvent.Error(ApiConfigPolicy.sanitizeErrorMessage(rawErr), recoverable = true))
            }
            else -> emptyList()
        }
    }

    private fun parseGeminiEvent(
        root: kotlinx.serialization.json.JsonObject,
        decodeBase64: (String) -> ByteArray,
    ): List<RealtimeEvent> {
        val out = ArrayList<RealtimeEvent>()
        val serverContent = runCatching { root["serverContent"]?.jsonObject }.getOrNull()
        if (serverContent != null) {
            val interrupted = serverContent["interrupted"]?.jsonPrimitive?.contentOrNull == "true"
            if (interrupted) {
                out += RealtimeEvent.SpeechStarted
            }
            val modelTurn = runCatching { serverContent["modelTurn"]?.jsonObject }.getOrNull()
            val parts = runCatching { modelTurn?.get("parts")?.jsonArray }.getOrNull().orEmpty()
            val sampleRate = RealtimeEndpointResolver.outputSampleRateFor(RealtimeProtocol.GEMINI_LIVE)
            for (el in parts) {
                val part = runCatching { el.jsonObject }.getOrNull() ?: continue
                val text = part["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (text.isNotEmpty()) {
                    out += RealtimeEvent.ResponseText(text, isFinal = false)
                }
                val inlineData = runCatching { part["inlineData"]?.jsonObject }.getOrNull()
                val mime = inlineData?.get("mimeType")?.jsonPrimitive?.contentOrNull.orEmpty()
                val b64 = inlineData?.get("data")?.jsonPrimitive?.contentOrNull.orEmpty()
                if (b64.isNotEmpty() && mime.startsWith("audio/")) {
                    val bytes = runCatching { decodeBase64(b64) }.getOrNull()
                    if (bytes != null && bytes.isNotEmpty()) {
                        out += RealtimeEvent.ResponseAudioChunk(bytes, sampleRate)
                    }
                }
            }
            val turnComplete = serverContent["turnComplete"]?.jsonPrimitive?.contentOrNull == "true"
            val outputTranscription = runCatching { serverContent["outputTranscription"]?.jsonObject }.getOrNull()
            val outputText = outputTranscription?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
            if (outputText.isNotEmpty()) {
                out += RealtimeEvent.ResponseText(outputText, isFinal = false)
            }
            if (turnComplete) {
                out += RealtimeEvent.ResponseText("", isFinal = true)
            }
            val inputTranscription = runCatching { serverContent["inputTranscription"]?.jsonObject }.getOrNull()
            val inputText = inputTranscription?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
            if (inputText.isNotBlank()) {
                out += RealtimeEvent.FinalTranscript(inputText)
            }
        }
        val toolCall = runCatching { root["toolCall"]?.jsonObject }.getOrNull()
        val functionCalls = runCatching { toolCall?.get("functionCalls")?.jsonArray }.getOrNull().orEmpty()
        for (el in functionCalls) {
            val fc = runCatching { el.jsonObject }.getOrNull() ?: continue
            val name = fc["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (name.isBlank()) continue
            val id = fc["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val argsJson = fc["args"]?.toString() ?: "{}"
            out += RealtimeEvent.ToolCallRequest(callId = id, toolName = name, argumentsJson = argsJson)
        }
        val errorObj = runCatching { root["error"]?.jsonObject }.getOrNull()
        if (errorObj != null) {
            val msg = errorObj["message"]?.jsonPrimitive?.contentOrNull ?: "Gemini Live xatolik yuz berdi."
            out += RealtimeEvent.Error(ApiConfigPolicy.sanitizeErrorMessage(msg), recoverable = true)
        }
        return out
    }
}
