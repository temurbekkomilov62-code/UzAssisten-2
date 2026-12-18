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
import uz.assistent.domain.pipeline.AskPipeline
import uz.assistent.domain.repository.SettingsRepository

@Singleton
class PipelineFactoryImpl @Inject constructor(
    private val config: ConfigRepository,
    private val settings: SettingsRepository,
    private val tools: AgentToolRegistry,
    private val client: OkHttpClient,
) : PipelineFactory {
    private val usageScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override suspend fun create(): AskPipeline? {
        val primary = config.ai.value
        val fallbacks = config.modelProfiles.value
            .filter { it.isFallback && it.isUsable }
            .map { it.toAiConfig() }
            .filterNot { it.baseUrl == primary.baseUrl && it.model == primary.model }

        val chainConfigs = buildList {
            if (primary.isUsable) add(primary)
            addAll(fallbacks)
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
}
