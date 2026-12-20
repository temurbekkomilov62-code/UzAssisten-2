package uz.assistent.data.ai

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.AiException
import uz.assistent.domain.ai.NativeToolCallingProvider
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.AttachmentKind
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.tools.ApiConfigPolicy
import uz.assistent.domain.tools.DangerousActionPolicy

data class GeminiFunctionCall(
    val name: String,
    val arguments: Map<String, String> = emptyMap(),
    val rawArgs: JsonObject = JsonObject(emptyMap()),
    val rawPart: JsonObject? = null,
)

data class GeminiParseResult(
    val text: String = "",
    val functionCalls: List<GeminiFunctionCall> = emptyList(),
    val usage: TokenCount? = null,
)

object GeminiCodec {
    private const val DEFAULT_GEMINI_HOST = "generativelanguage.googleapis.com"

    fun isGeminiUrl(baseUrl: String): Boolean =
        baseUrl.trim().lowercase().contains(DEFAULT_GEMINI_HOST)

    fun normalizeBaseUrl(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return if (trimmed.lowercase().endsWith("/openai")) {
            trimmed.dropLast("/openai".length)
        } else {
            trimmed
        }
    }

    fun normalizeModelName(model: String): String =
        model.trim().removePrefix("models/")

    fun endpointUrl(baseUrl: String, model: String, stream: Boolean): String {
        val base = normalizeBaseUrl(baseUrl)
        val modelId = normalizeModelName(model)
        val action = if (stream) "streamGenerateContent?alt=sse" else "generateContent"
        return "$base/models/$modelId:$action"
    }

    fun buildFunctionDeclarations(
        tools: List<AgentTool>,
        json: Json = Json { ignoreUnknownKeys = true },
    ): JsonArray = buildJsonArray {
        tools.forEach { tool ->
            add(
                buildJsonObject {
                    put("name", tool.name)
                    put("description", tool.description)
                    val params = buildParametersSchema(tool.parametersHint, json)
                    if (params != null) {
                        put("parameters", params)
                    }
                },
            )
        }
    }

    private fun buildParametersSchema(
        parametersHint: String,
        json: Json,
    ): JsonObject? {
        val trimmed = parametersHint.trim()
        if (trimmed.isEmpty() || trimmed == "{}") return null
        val hintObj = runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull() ?: return null
        if (hintObj.isEmpty()) return null
        return buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                hintObj.forEach { (key, value) ->
                    putJsonObject(key) {
                        put("type", "STRING")
                        val desc = value.jsonPrimitiveOrNull()?.contentOrNull.orEmpty()
                        if (desc.isNotBlank()) {
                            put("description", "Masalan: $desc")
                        }
                    }
                }
            }
        }
    }

    private fun JsonElement.jsonPrimitiveOrNull(): JsonPrimitive? = this as? JsonPrimitive

    fun buildRequestBody(
        messages: List<ChatMessage>,
        tools: List<AgentTool>,
        extraContents: List<JsonObject> = emptyList(),
        json: Json = Json { ignoreUnknownKeys = true },
    ): JsonObject {
        val systemText = messages
            .filter { it.role == Role.SYSTEM && it.content.isNotBlank() }
            .joinToString("\n\n") { it.content.trim() }

        return buildJsonObject {
            if (systemText.isNotBlank()) {
                putJsonObject("systemInstruction") {
                    putJsonArray("parts") {
                        add(buildJsonObject { put("text", systemText) })
                    }
                }
            }
            putJsonArray("contents") {
                messages
                    .filter { it.role != Role.SYSTEM }
                    .forEach { msg ->
                        val role = if (msg.role == Role.ASSISTANT) "model" else "user"
                        val images = msg.attachments.filter {
                            it.kind == AttachmentKind.IMAGE && it.base64Data.isNotEmpty()
                        }
                        if (msg.content.isBlank() && images.isEmpty()) return@forEach
                        add(
                            buildJsonObject {
                                put("role", role)
                                putJsonArray("parts") {
                                    if (msg.content.isNotBlank()) {
                                        add(buildJsonObject { put("text", msg.content) })
                                    }
                                    images.forEach { img ->
                                        add(
                                            buildJsonObject {
                                                putJsonObject("inlineData") {
                                                    put("mimeType", img.mimeType)
                                                    put("data", img.base64Data)
                                                }
                                            },
                                        )
                                    }
                                }
                            },
                        )
                    }
                extraContents.forEach { add(it) }
            }
            if (tools.isNotEmpty()) {
                putJsonArray("tools") {
                    add(
                        buildJsonObject {
                            put("functionDeclarations", buildFunctionDeclarations(tools, json))
                        },
                    )
                }
            }
        }
    }

    fun parseResponse(
        raw: String,
        json: Json = Json { ignoreUnknownKeys = true },
    ): GeminiParseResult {
        if (raw.isBlank()) return GeminiParseResult()
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: return GeminiParseResult()
        return parseRootObject(root)
    }

    fun parseSseLine(
        line: String,
        json: Json = Json { ignoreUnknownKeys = true },
    ): GeminiParseResult? {
        if (!line.startsWith("data:")) return null
        val payload = line.removePrefix("data:").trim()
        if (payload.isEmpty() || payload == "[DONE]") return null
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull()
            ?: return null
        return parseRootObject(root)
    }

    private fun parseRootObject(root: JsonObject): GeminiParseResult {
        val textBuilder = StringBuilder()
        val calls = mutableListOf<GeminiFunctionCall>()

        val parts = root["candidates"]
            ?.jsonArray
            ?.firstOrNull()
            ?.jsonObject
            ?.get("content")
            ?.jsonObject
            ?.get("parts")
            ?.jsonArray

        parts?.forEach { element ->
            val partObj = runCatching { element.jsonObject }.getOrNull() ?: return@forEach
            val isThought = partObj["thought"]?.jsonPrimitive?.contentOrNull?.equals("true", ignoreCase = true) == true
            val text = partObj["text"]?.jsonPrimitive?.contentOrNull
            if (!text.isNullOrEmpty() && !isThought) {
                textBuilder.append(text)
            }
            val fc = partObj["functionCall"]?.jsonObject
            if (fc != null) {
                val name = fc["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (name.isNotEmpty()) {
                    val rawArgs = fc["args"]?.jsonObject ?: JsonObject(emptyMap())
                    val stringArgs = rawArgs.mapValues { (_, v) ->
                        when (v) {
                            is JsonPrimitive -> v.contentOrNull ?: v.toString()
                            else -> v.toString()
                        }
                    }
                    calls += GeminiFunctionCall(
                        name = name,
                        arguments = stringArgs,
                        rawArgs = rawArgs,
                        rawPart = partObj,
                    )
                }
            }
        }

        val usageObj = root["usageMetadata"]?.jsonObject
        val usage = if (usageObj != null) {
            val prompt = usageObj["promptTokenCount"]?.jsonPrimitive?.longOrNull ?: 0L
            val comp = usageObj["candidatesTokenCount"]?.jsonPrimitive?.longOrNull ?: 0L
            val total = usageObj["totalTokenCount"]?.jsonPrimitive?.longOrNull ?: (prompt + comp)
            if (prompt == 0L && comp == 0L && total == 0L) null else TokenCount(prompt, comp, total)
        } else {
            null
        }

        return GeminiParseResult(
            text = textBuilder.toString(),
            functionCalls = calls,
            usage = usage,
        )
    }

    fun buildModelFunctionCallContent(calls: List<GeminiFunctionCall>): JsonObject = buildJsonObject {
        put("role", "model")
        putJsonArray("parts") {
            calls.forEach { call ->
                val part = call.rawPart ?: buildJsonObject {
                    putJsonObject("functionCall") {
                        put("name", call.name)
                        put("args", call.rawArgs)
                    }
                }
                add(part)
            }
        }
    }

    fun buildFunctionResponseContent(responses: List<Pair<String, String>>): JsonObject = buildJsonObject {
        put("role", "user")
        putJsonArray("parts") {
            responses.forEach { (name, output) ->
                add(
                    buildJsonObject {
                        putJsonObject("functionResponse") {
                            put("name", name)
                            putJsonObject("response") {
                                put("output", output)
                            }
                        }
                    },
                )
            }
        }
    }

    fun mapHttpError(
        statusCode: Int,
        rawBody: String,
        apiKey: String,
        json: Json = Json { ignoreUnknownKeys = true },
    ): String {
        val extracted = runCatching {
            val obj = json.parseToJsonElement(rawBody).jsonObject
            obj["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                ?: obj["message"]?.jsonPrimitive?.contentOrNull
                ?: rawBody.take(300)
        }.getOrDefault(rawBody.take(300))

        val keyRedacted = if (apiKey.isNotBlank()) {
            extracted.replace(apiKey.trim(), ApiConfigPolicy.maskApiKey(apiKey))
        } else {
            extracted
        }
        val mapped = ApiConfigPolicy.friendlyHttpError(statusCode, keyRedacted)
        return if (apiKey.isNotBlank()) {
            mapped.replace(apiKey.trim(), ApiConfigPolicy.maskApiKey(apiKey))
        } else {
            mapped
        }
    }

    fun actionTypeForDangerousTool(toolName: String): String = when (toolName.trim().lowercase()) {
        "send_sms" -> "SMS"
        "make_call" -> "CALL"
        "compose_email" -> "COMPOSE_EMAIL"
        "share_to_app" -> "SHARE_TEXT"
        "delete_file", "delete_memory", "clear_memory" -> "DELETE"
        "make_payment" -> "PAYMENT"
        "change_settings" -> "SETTINGS"
        else -> "APP_ACTION"
    }

    fun buildPendingDangerousStep(call: GeminiFunctionCall): ToolStep {
        val summary = listOfNotNull(
            call.arguments["name"],
            call.arguments["target"],
            call.arguments["to"],
            call.arguments["recipient"],
            call.arguments["number"],
        ).firstOrNull { it.isNotBlank() }
            ?: call.arguments.values.firstOrNull { it.isNotBlank() }.orEmpty()
        return ToolStep(
            toolName = call.name,
            inputSummary = summary.ifBlank { call.name },
            outputSummary = "Tasdiq kutilmoqda",
            actionType = actionTypeForDangerousTool(call.name),
            actionPayload = call.rawArgs.toString(),
        )
    }
}

/**
 * Google Gemini API (generateContent va streamGenerateContent?alt=sse) provayderi.
 * Model nomi kodga qattiq yozilmaydi — faqat [AiConfig.model] dan olinadi.
 * API kalit URL parametrida emas, `x-goog-api-key` sarlavhasida yuboriladi.
 */
class GeminiProvider(
    private val config: AiConfig,
    private val client: OkHttpClient,
    private val tools: List<AgentTool> = emptyList(),
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val onUsage: (promptTokens: Long, completionTokens: Long) -> Unit = { _, _ -> },
    private val onToolStep: (ToolStep) -> Unit = {},
    private val maxToolRounds: Int = 5,
) : NativeToolCallingProvider {

    override fun stream(messages: List<ChatMessage>): Flow<String> =
        streamWithTools(messages) { step -> onToolStep(step) }

    override fun streamWithTools(
        messages: List<ChatMessage>,
        onToolStep: suspend (ToolStep) -> Unit,
    ): Flow<String> = flow {
        validateConfig()
        val toolMap = tools.associateBy { it.name }
        val extraContents = mutableListOf<JsonObject>()
        var totalPromptTokens = 0L
        var totalCompletionTokens = 0L

        for (round in 0..maxToolRounds) {
            currentCoroutineContext().ensureActive()
            val req = buildRequest(messages, extraContents, stream = true)
            val call = client.newCall(req)
            val roundCalls = mutableListOf<GeminiFunctionCall>()
            var emittedTextInRound = false
            var roundUsage: TokenCount? = null

            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = resp.body?.string().orEmpty()
                        throw AiException(
                            resp.code,
                            GeminiCodec.mapHttpError(resp.code, errBody, config.apiKey, json),
                        )
                    }
                    val source = resp.body?.source()
                        ?: throw AiException(resp.code, ApiConfigPolicy.ERROR_PROVIDER_SERVER)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val line = source.readUtf8Line() ?: break
                        val parsed = GeminiCodec.parseSseLine(line, json) ?: continue
                        parsed.usage?.let { roundUsage = it }
                        if (parsed.text.isNotEmpty()) {
                            emittedTextInRound = true
                            emit(parsed.text)
                        }
                        if (parsed.functionCalls.isNotEmpty()) {
                            roundCalls += parsed.functionCalls
                        }
                    }
                }
            } catch (e: CancellationException) {
                call.cancel()
                throw e
            } catch (e: AiException) {
                call.cancel()
                throw e
            } catch (e: IOException) {
                call.cancel()
                throw wrapIoException(e)
            } finally {
                call.cancel()
            }

            roundUsage?.let {
                totalPromptTokens += it.promptTokens
                totalCompletionTokens += it.completionTokens
            }

            if (roundCalls.isEmpty() || round >= maxToolRounds) {
                break
            }

            val responses = mutableListOf<Pair<String, String>>()
            var pendingConfirmation: String? = null

            for (fc in roundCalls) {
                if (fc.name in DangerousActionPolicy.dangerousToolNames) {
                    val pendingStep = GeminiCodec.buildPendingDangerousStep(fc)
                    onToolStep(pendingStep)
                    pendingConfirmation = DangerousActionPolicy.formatConfirmationPrompt(pendingStep)
                    break
                }
                val tool = toolMap[fc.name]
                if (tool == null) {
                    responses += fc.name to "Tool topilmadi: ${fc.name}"
                    continue
                }
                val result = tool.execute(fc.arguments)
                val step = ToolStep(
                    toolName = tool.name,
                    inputSummary = result.displayInput.ifBlank { fc.arguments.values.joinToString(", ") },
                    outputSummary = result.displayOutput.ifBlank { result.output.take(180) },
                    actionType = result.actionType,
                    actionPayload = result.actionPayload,
                )
                onToolStep(step)
                if (DangerousActionPolicy.isDangerous(step)) {
                    pendingConfirmation = DangerousActionPolicy.formatConfirmationPrompt(step)
                    break
                }
                responses += fc.name to result.output
            }

            if (pendingConfirmation != null) {
                if (!emittedTextInRound) {
                    emit(pendingConfirmation)
                }
                break
            }

            extraContents += GeminiCodec.buildModelFunctionCallContent(roundCalls)
            extraContents += GeminiCodec.buildFunctionResponseContent(responses)
        }

        if (totalPromptTokens > 0L || totalCompletionTokens > 0L) {
            onUsage(totalPromptTokens, totalCompletionTokens)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun complete(messages: List<ChatMessage>): String = withContext(Dispatchers.IO) {
        validateConfig()
        val toolMap = tools.associateBy { it.name }
        val extraContents = mutableListOf<JsonObject>()
        var totalPromptTokens = 0L
        var totalCompletionTokens = 0L
        val textAccumulator = StringBuilder()

        for (round in 0..maxToolRounds) {
            currentCoroutineContext().ensureActive()
            val req = buildRequest(messages, extraContents, stream = false)
            val parsed = try {
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw AiException(
                            resp.code,
                            GeminiCodec.mapHttpError(resp.code, raw, config.apiKey, json),
                        )
                    }
                    GeminiCodec.parseResponse(raw, json)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                throw e
            } catch (e: IOException) {
                throw wrapIoException(e)
            }

            parsed.usage?.let {
                totalPromptTokens += it.promptTokens
                totalCompletionTokens += it.completionTokens
            }

            if (parsed.text.isNotEmpty()) {
                textAccumulator.append(parsed.text)
            }

            if (parsed.functionCalls.isEmpty() || round >= maxToolRounds) {
                break
            }

            val responses = mutableListOf<Pair<String, String>>()
            var pendingConfirmation: String? = null

            for (fc in parsed.functionCalls) {
                if (fc.name in DangerousActionPolicy.dangerousToolNames) {
                    val pendingStep = GeminiCodec.buildPendingDangerousStep(fc)
                    onToolStep(pendingStep)
                    pendingConfirmation = DangerousActionPolicy.formatConfirmationPrompt(pendingStep)
                    break
                }
                val tool = toolMap[fc.name]
                if (tool == null) {
                    responses += fc.name to "Tool topilmadi: ${fc.name}"
                    continue
                }
                val result = tool.execute(fc.arguments)
                val step = ToolStep(
                    toolName = tool.name,
                    inputSummary = result.displayInput.ifBlank { fc.arguments.values.joinToString(", ") },
                    outputSummary = result.displayOutput.ifBlank { result.output.take(180) },
                    actionType = result.actionType,
                    actionPayload = result.actionPayload,
                )
                onToolStep(step)
                if (DangerousActionPolicy.isDangerous(step)) {
                    pendingConfirmation = DangerousActionPolicy.formatConfirmationPrompt(step)
                    break
                }
                responses += fc.name to result.output
            }

            if (pendingConfirmation != null) {
                if (textAccumulator.isEmpty()) {
                    textAccumulator.append(pendingConfirmation)
                }
                break
            }

            extraContents += GeminiCodec.buildModelFunctionCallContent(parsed.functionCalls)
            extraContents += GeminiCodec.buildFunctionResponseContent(responses)
        }

        if (totalPromptTokens > 0L || totalCompletionTokens > 0L) {
            onUsage(totalPromptTokens, totalCompletionTokens)
        }
        textAccumulator.toString()
    }

    private fun validateConfig() {
        if (config.apiKey.isBlank()) {
            throw AiException(401, ApiConfigPolicy.ERROR_INVALID_KEY)
        }
        if (config.model.isBlank()) {
            throw AiException(404, ApiConfigPolicy.ERROR_MODEL_NOT_FOUND)
        }
    }

    private fun buildRequest(
        messages: List<ChatMessage>,
        extraContents: List<JsonObject>,
        stream: Boolean,
    ): Request {
        val url = GeminiCodec.endpointUrl(config.baseUrl, config.model, stream)
        val payload = GeminiCodec.buildRequestBody(
            messages = messages,
            tools = tools,
            extraContents = extraContents,
            json = json,
        ).toString()

        return Request.Builder()
            .url(url)
            .header("x-goog-api-key", config.apiKey.trim())
            .header("Accept", if (stream) "text/event-stream" else "application/json")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
    }

    private fun wrapIoException(error: IOException): AiException {
        val kind = ApiConfigPolicy.classifyThrowable(error)
        return AiException(0, ApiConfigPolicy.friendlyNetworkError(kind))
    }
}
