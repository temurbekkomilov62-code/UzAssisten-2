package uz.assistent.data.chat

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import uz.assistent.data.ai.FallbackAiProvider
import uz.assistent.data.ai.OpenAiCompatProvider
import uz.assistent.data.search.FallbackWebSearchProvider
import uz.assistent.data.search.TavilySearchProvider
import uz.assistent.data.tools.AgentToolRegistry
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.PipelineFactory
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.pipeline.AskPipeline
import uz.assistent.domain.repository.SettingsRepository

@Singleton
class PipelineFactoryImpl @Inject constructor(
    private val config: ConfigRepository,
    private val settings: SettingsRepository,
    private val tools: AgentToolRegistry,
    private val client: OkHttpClient,
    private val inspector: ProviderInspector? = null,
) : PipelineFactory {
    constructor(
        config: ConfigRepository,
        settings: SettingsRepository,
        tools: AgentToolRegistry,
        client: OkHttpClient,
    ) : this(config, settings, tools, client, null)

    private val usageScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override suspend fun create(): AskPipeline? {
        val primary = config.ai.value
        val userFallbacks = config.modelProfiles.value
            .filter { it.isFallback && it.isUsable }
            .map { it.toAiConfig() }
            .filterNot { it.baseUrl == primary.baseUrl && it.model == primary.model }

        // Avtomatik zaxira (fallback) modellar:
        // APInex, OpenRouter yoki boshqa provayderda limit (429, 402, 404) yetsa, shu provayderning boshqa chat modellariga avtomatik o'tadi
        val autoModelFallbacks = if (primary.isUsable) {
            val discovered = inspector?.capabilities?.value?.models.orEmpty()
                .filter { !it.isAudioStt && !it.isAudioTts && !it.supportsImageOutput }
                .map { it.id }
                .filterNot { it.equals(primary.model, ignoreCase = true) }

            val hostDefaults = defaultFallbackModelsForHost(primary.baseUrl)
                .filterNot { it.equals(primary.model, ignoreCase = true) }

            (discovered.take(3) + hostDefaults)
                .distinct()
                .take(3)
                .map { modelId ->
                    AiConfig(baseUrl = primary.baseUrl, apiKey = primary.apiKey, model = modelId)
                }
        } else {
            emptyList()
        }

        val chainConfigs = buildList {
            if (primary.isUsable) add(primary)
            addAll(userFallbacks)
            addAll(autoModelFallbacks.filterNot { autoCfg ->
                any { it.baseUrl == autoCfg.baseUrl && it.model == autoCfg.model }
            })
        }
        if (chainConfigs.isEmpty()) return null

        val recordUsage: (Long, Long) -> Unit = { promptTok, completionTok ->
            usageScope.launch {
                settings.recordTokenUsage(promptTok, completionTok)
            }
        }

        val aiProvider: AiProvider = if (chainConfigs.size == 1) {
            OpenAiCompatProvider(chainConfigs.first(), client, onUsage = recordUsage)
        } else {
            FallbackAiProvider(chainConfigs.map { OpenAiCompatProvider(it, client, onUsage = recordUsage) })
        }

        val appSettings = settings.settings.first()
        val key = config.search.value.tavilyKey
        val search = when {
            key.isNotBlank() -> TavilySearchProvider(key, client)
            appSettings.webSearchFallbackEnabled -> FallbackWebSearchProvider(client)
            else -> null
        }
        val activeTools = if (appSettings.agentToolsEnabled) tools.allTools else emptyList()
        return AskPipeline(aiProvider, search, activeTools)
    }

    private fun defaultFallbackModelsForHost(baseUrl: String): List<String> {
        val lower = baseUrl.lowercase()
        return when {
            lower.contains("apinex.bond") || lower.contains("apinex.ai") -> listOf("gpt-4o-mini", "gemini-2.5-flash", "deepseek-chat", "gpt-4o")
            lower.contains("openrouter.ai") -> listOf("openai/gpt-4o-mini", "google/gemini-2.5-flash", "deepseek/deepseek-chat")
            lower.contains("api.groq.com") -> listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant")
            lower.contains("api.openai.com") -> listOf("gpt-4o-mini", "gpt-4o")
            lower.contains("generativelanguage.googleapis.com") -> listOf("gemini-2.5-flash", "gemini-2.0-flash")
            else -> emptyList()
        }
    }
}
