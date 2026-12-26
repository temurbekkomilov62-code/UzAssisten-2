package uz.assistent.domain.connectors

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.assistent.domain.core.EventBus
import uz.assistent.domain.core.JarvisEventType
import uz.assistent.domain.core.SharedEventBus
import uz.assistent.domain.mcp.McpServerConfig

/**
 * Claude / ChatGPT / Gemini / Perplexity uslubidagi yagona Ulagichlar (Connectors) bo'limi.
 */
enum class ConnectorCategory(val labelUz: String) {
    ALL("Barchasi"),
    WORKSPACE("Google"),
    COMMUNICATION("Aloqa"),
    PRODUCTIVITY("Mahsuldorlik"),
    DEVELOPER("Dasturlash"),
    DEVICE("Qurilma"),
    MCP("MCP"),
}

enum class ConnectorAuthType(val labelUz: String) {
    OAUTH("OAuth"),
    API_KEY("API kalit"),
    MCP_URL("MCP URL"),
    ANDROID_PERMISSION("Android ruxsat"),
    LOCAL_BUILTIN("Ichki"),
}

data class ConnectorDescriptor(
    val id: String,
    val name: String,
    val subtitleUz: String,
    val category: ConnectorCategory,
    val authType: ConnectorAuthType,
    val capabilities: List<String>,
    val builtIn: Boolean = false,
    val defaultEnabled: Boolean = false,
    val docsHintUz: String = "",
)

object ConnectorCatalog {
    val ALL: List<ConnectorDescriptor> = listOf(
        ConnectorDescriptor(
            id = "google_drive",
            name = "Google Drive",
            subtitleUz = "Fayl qidirish, hujjat o'qish va kontekstga biriktirish",
            category = ConnectorCategory.WORKSPACE,
            authType = ConnectorAuthType.OAUTH,
            capabilities = listOf("Qidiruv", "O'qish", "Tahlil"),
            docsHintUz = "Google hisobingiz bilan ulang",
        ),
        ConnectorDescriptor(
            id = "gmail",
            name = "Gmail",
            subtitleUz = "Xatlarni qisqartirish, qidirish va javob qoralama tayyorlash",
            category = ConnectorCategory.WORKSPACE,
            authType = ConnectorAuthType.OAUTH,
            capabilities = listOf("Xatlar", "Qoralama", "Qidiruv"),
            docsHintUz = "Tasdiqsiz xat yuborilmaydi",
        ),
        ConnectorDescriptor(
            id = "google_calendar",
            name = "Google Calendar",
            subtitleUz = "Kun tartibi, uchrashuvlar va eslatmalar boshqaruvi",
            category = ConnectorCategory.WORKSPACE,
            authType = ConnectorAuthType.OAUTH,
            capabilities = listOf("Taqvim", "Reja", "Eslatma"),
            docsHintUz = "Kunlik brifing bilan ishlaydi",
        ),
        ConnectorDescriptor(
            id = "telegram",
            name = "Telegram Bot",
            subtitleUz = "Chat va kanal bilan sinxronlash, tezkor buyruqlar",
            category = ConnectorCategory.COMMUNICATION,
            authType = ConnectorAuthType.API_KEY,
            capabilities = listOf("Xabarlar", "Mini App", "Bildirishnoma"),
            docsHintUz = "BotFather token orqali ulanadi",
        ),
        ConnectorDescriptor(
            id = "slack",
            name = "Slack",
            subtitleUz = "Jamoa kanallari va muhim xabarlarni kuzatish",
            category = ConnectorCategory.COMMUNICATION,
            authType = ConnectorAuthType.OAUTH,
            capabilities = listOf("Kanallar", "Qisqartma"),
        ),
        ConnectorDescriptor(
            id = "notion",
            name = "Notion",
            subtitleUz = "Bilimlar bazasi, sahifalar va vazifalar ro'yxati",
            category = ConnectorCategory.PRODUCTIVITY,
            authType = ConnectorAuthType.OAUTH,
            capabilities = listOf("Sahifalar", "Qidiruv", "Vazifalar"),
        ),
        ConnectorDescriptor(
            id = "spotify",
            name = "Spotify",
            subtitleUz = "Musiqa boshqaruvi va pleylist tavsiyalari",
            category = ConnectorCategory.PRODUCTIVITY,
            authType = ConnectorAuthType.OAUTH,
            capabilities = listOf("Ijro", "Qidiruv"),
        ),
        ConnectorDescriptor(
            id = "github",
            name = "GitHub",
            subtitleUz = "Repozitoriy o'qish, issue ochish va diff tahlili",
            category = ConnectorCategory.DEVELOPER,
            authType = ConnectorAuthType.API_KEY,
            capabilities = listOf("Repo", "Fayllar", "Issues"),
            defaultEnabled = true,
            docsHintUz = "FreeBuff jamoasi bilan bevosita ishlaydi",
        ),
        ConnectorDescriptor(
            id = "webhooks",
            name = "Custom Webhooks",
            subtitleUz = "Tashqi API va avtomatlashtirish oqimlariga ulanish",
            category = ConnectorCategory.DEVELOPER,
            authType = ConnectorAuthType.API_KEY,
            capabilities = listOf("HTTP", "Avtomatika"),
        ),
        ConnectorDescriptor(
            id = "ultron_accessibility",
            name = "Ultron & Skydive Ekran",
            subtitleUz = "Ekran o'qish, vizual strelka, OTP himoyasi va xavfsiz bosish",
            category = ConnectorCategory.DEVICE,
            authType = ConnectorAuthType.ANDROID_PERMISSION,
            capabilities = listOf("Annotatsiya", "Takeover", "Shield"),
            builtIn = true,
            defaultEnabled = true,
            docsHintUz = "Maxsus imkoniyatlar ruxsatini yoqing",
        ),
        ConnectorDescriptor(
            id = "shizuku_shell",
            name = "Shizuku Shell",
            subtitleUz = "Xavfsiz tekshiruvdan o'tgan ADB/shell buyruqlar",
            category = ConnectorCategory.DEVICE,
            authType = ConnectorAuthType.ANDROID_PERMISSION,
            capabilities = listOf("Shell", "Guardrails"),
            builtIn = true,
        ),
        ConnectorDescriptor(
            id = "voice_live",
            name = "Jonli Ovoz (Skydive)",
            subtitleUz = "Real-time WebSocket ovozli suhbat va tezkor refleks",
            category = ConnectorCategory.DEVICE,
            authType = ConnectorAuthType.LOCAL_BUILTIN,
            capabilities = listOf("Voice", "Barge-in", "Refleks"),
            builtIn = true,
            defaultEnabled = true,
        ),
    )

    fun filter(
        category: ConnectorCategory = ConnectorCategory.ALL,
        query: String = "",
    ): List<ConnectorDescriptor> {
        val needle = query.trim().lowercase()
        return ALL.filter { item ->
            val catOk = category == ConnectorCategory.ALL || item.category == category
            val qOk = needle.isEmpty() ||
                item.name.lowercase().contains(needle) ||
                item.subtitleUz.lowercase().contains(needle) ||
                item.capabilities.any { it.lowercase().contains(needle) }
            catOk && qOk
        }
    }
}

/**
 * Ulagichlar holati va maxsus MCP serverlar ro'yxatini saqlovchi oqimga xavfsiz store.
 */
class ConnectorRegistryStore(
    private val eventBus: EventBus = SharedEventBus.instance,
) {
    private val _enabledMap = MutableStateFlow(
        ConnectorCatalog.ALL.associate { it.id to it.defaultEnabled },
    )
    val enabledMap: StateFlow<Map<String, Boolean>> = _enabledMap.asStateFlow()

    private val _customMcpServers = MutableStateFlow<List<McpServerConfig>>(emptyList())
    val customMcpServers: StateFlow<List<McpServerConfig>> = _customMcpServers.asStateFlow()

    fun isEnabled(id: String): Boolean = _enabledMap.value[id] == true

    fun setEnabled(id: String, enabled: Boolean) {
        _enabledMap.value = _enabledMap.value + (id to enabled)
        eventBus.publish(
            JarvisEventType.CUSTOM,
            source = "connectors",
            payload = mapOf(
                "event" to "connector_toggled",
                "id" to id,
                "enabled" to enabled.toString(),
            ),
        )
    }

    fun addMcpServer(name: String, endpoint: String, bearerToken: String = ""): Result<McpServerConfig> {
        val cleanName = name.trim()
        val cleanUrl = endpoint.trim()
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Server nomi bo'sh bo'lishi mumkin emas."))
        }
        val lower = cleanUrl.lowercase()
        val validScheme = lower.startsWith("https://") ||
            lower.startsWith("http://127.0.0.1") ||
            lower.startsWith("http://localhost")
        if (!validScheme) {
            return Result.failure(IllegalArgumentException("MCP URL https:// (yoki localhost) bilan boshlanishi shart."))
        }
        val config = McpServerConfig(
            id = "mcp_${cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "_")}_${_customMcpServers.value.size + 1}",
            name = cleanName,
            endpointUrl = cleanUrl,
            authToken = bearerToken.trim(),
            enabled = true,
        )
        _customMcpServers.value = _customMcpServers.value + config
        eventBus.publish(
            JarvisEventType.MCP_CONNECTED,
            source = "connectors",
            payload = mapOf("id" to config.id, "name" to config.name),
        )
        return Result.success(config)
    }

    fun removeMcpServer(id: String) {
        _customMcpServers.value = _customMcpServers.value.filterNot { it.id == id }
    }
}

object SharedConnectorStore {
    val instance: ConnectorRegistryStore = ConnectorRegistryStore()
}
