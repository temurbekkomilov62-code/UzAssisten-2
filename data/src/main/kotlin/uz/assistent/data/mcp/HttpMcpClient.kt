package uz.assistent.data.mcp

import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uz.assistent.domain.core.JarvisEventType
import uz.assistent.domain.core.SharedEventBus
import uz.assistent.domain.mcp.McpCallResult
import uz.assistent.domain.mcp.McpClient
import uz.assistent.domain.mcp.McpServerConfig
import uz.assistent.domain.mcp.McpToolDescriptor
import uz.assistent.domain.security.SecurityGuardrails

/**
 * OpenJarvis (`mcp/`) uslubidagi yengil HTTP JSON-RPC 2.0 MCP mijozi (OkHttp bilan).
 */
@Singleton
class HttpMcpClient @Inject constructor(
    private val client: OkHttpClient,
) : McpClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val rpcCounter = AtomicInteger(1)

    override suspend fun initialize(server: McpServerConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val params = buildJsonObject {
                put("protocolVersion", "2024-11-05")
                put("capabilities", buildJsonObject {})
                put(
                    "clientInfo",
                    buildJsonObject {
                        put("name", "UzAssistent")
                        put("version", "1.0.0")
                    },
                )
            }
            val result = rpcCall(server, "initialize", params)
            val serverName = result["serverInfo"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                ?: server.name
            SharedEventBus.instance.publish(
                type = JarvisEventType.MCP_CONNECTED,
                source = "mcp_client",
                payload = mapOf("server" to serverName, "endpoint" to server.endpointUrl),
            )
            serverName
        }
    }

    override suspend fun listTools(server: McpServerConfig): Result<List<McpToolDescriptor>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val result = rpcCall(server, "tools/list", buildJsonObject {})
                val arr = result["tools"] as? JsonArray ?: JsonArray(emptyList())
                arr.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (name.isEmpty()) return@mapNotNull null
                    McpToolDescriptor(
                        name = name,
                        description = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        inputSchemaJson = obj["inputSchema"]?.toString() ?: "{}",
                    )
                }
            }
        }

    override suspend fun callTool(
        server: McpServerConfig,
        toolName: String,
        argumentsJson: String,
    ): Result<McpCallResult> = withContext(Dispatchers.IO) {
        runCatching {
            val parsedArgs = runCatching {
                json.parseToJsonElement(argumentsJson.ifBlank { "{}" }).jsonObject
            }.getOrDefault(buildJsonObject {})
            val params = buildJsonObject {
                put("name", toolName)
                put("arguments", parsedArgs)
            }
            val result = rpcCall(server, "tools/call", params)
            val isError = result["isError"]?.jsonPrimitive?.booleanOrNull ?: false
            val contentArray = result["content"] as? JsonArray
            val textContent = contentArray?.mapNotNull { item ->
                (item as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
            }?.joinToString("\n").orEmpty()
            val sanitized = SecurityGuardrails.sanitizeExternalContent(textContent.ifBlank { result.toString() })
            SharedEventBus.instance.publish(
                type = JarvisEventType.MCP_TOOL_INVOKED,
                source = "mcp_client",
                payload = mapOf("server" to server.name, "tool" to toolName, "isError" to isError.toString()),
            )
            McpCallResult(content = sanitized, isError = isError)
        }
    }

    private fun rpcCall(
        server: McpServerConfig,
        method: String,
        params: JsonObject,
    ): JsonObject {
        val url = server.endpointUrl.trim()
        require(url.startsWith("https://") || url.startsWith("http://localhost") || url.startsWith("http://127.0.0.1")) {
            "MCP server faqat HTTPS yoki localhost manzilda bo'lishi kerak"
        }
        val id = rpcCounter.getAndIncrement()
        val payload = buildJsonObject {
            put("jsonrpc", JsonPrimitive("2.0"))
            put("id", JsonPrimitive(id))
            put("method", JsonPrimitive(method))
            put("params", params)
        }
        val requestBuilder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("Accept", "application/json")
        if (server.authToken.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${server.authToken.trim()}")
        }
        client.newCall(requestBuilder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("MCP HTTP ${response.code}: ${body.take(180)}")
            }
            val envelope = json.parseToJsonElement(body).jsonObject
            envelope["error"]?.let { errObj ->
                val msg = (errObj as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull ?: errObj.toString()
                throw IOException("MCP RPC xatosi: $msg")
            }
            return envelope["result"]?.jsonObject ?: buildJsonObject {}
        }
    }
}
