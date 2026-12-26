package uz.assistent.domain.mcp

import kotlinx.serialization.Serializable

/**
 * OpenJarvis (`mcp/`) uslubidagi Model Context Protocol (HTTP JSON-RPC) modellari va interfeysi.
 */
@Serializable
data class McpServerConfig(
    val id: String,
    val name: String,
    val endpointUrl: String,
    val authToken: String = "",
    val enabled: Boolean = true,
)

@Serializable
data class McpToolDescriptor(
    val name: String,
    val description: String = "",
    val inputSchemaJson: String = "{}",
)

@Serializable
data class McpCallResult(
    val content: String,
    val isError: Boolean = false,
)

interface McpClient {
    suspend fun initialize(server: McpServerConfig): Result<String>
    suspend fun listTools(server: McpServerConfig): Result<List<McpToolDescriptor>>
    suspend fun callTool(
        server: McpServerConfig,
        toolName: String,
        argumentsJson: String = "{}",
    ): Result<McpCallResult>
}
