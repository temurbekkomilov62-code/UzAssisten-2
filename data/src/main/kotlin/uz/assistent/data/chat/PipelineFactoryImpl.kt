package uz.assistent.data.chat

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import uz.assistent.data.ai.FallbackAiProvider
import uz.assistent.data.ai.GeminiCodec
import uz.assistent.data.ai.GeminiProvider
import uz.assistent.data.ai.HttpProviderInspector
import uz.assistent.data.ai.OpenAiCompatProvider
import uz.assistent.data.ai.PollinationsFreeProvider
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.tools.ActiveProviderTracker
import uz.assistent.data.search.FallbackWebSearchProvider
import uz.assistent.data.search.TavilySearchProvider
import uz.assistent.data.tools.AgentToolRegistry
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.ai.ConfigRepository
import uz.assistent.domain.ai.DeviceControlGateway
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.ai.PipelineFactory
import uz.assistent.domain.ai.ScreenAgentBridge
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.core.SharedEventBus
import uz.assistent.domain.pipeline.AskPipeline
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.BlockedAppsRuntimeGuard
import uz.assistent.domain.tools.DeviceSettingsPanelTool
import uz.assistent.domain.tools.MediaControlTool
import uz.assistent.domain.tools.ScreenAgentLoop
import uz.assistent.domain.tools.SharedAgentLoop
import uz.assistent.domain.tools.SmartOpenAppTool
import uz.assistent.domain.tools.guardBlockedApps
import uz.assistent.domain.traces.TraceStore

@Singleton
class PipelineFactoryImpl @Inject constructor(
    private val config: ConfigRepository,
    private val settings: SettingsRepository,
    private val tools: AgentToolRegistry,
    private val phoneAppsGateway: PhoneAppsGateway,
    private val screenAgentController: ScreenAgentController,
    private val deviceControlGateway: DeviceControlGateway,
    private val traceStore: TraceStore,
    private val client: OkHttpClient,
) : PipelineFactory {
    private val usageScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override suspend fun create(): AskPipeline? {
        val primary = config.ai.value
        val fallbacks = config.modelProfiles.value
            .filter { it.isFallback && it.isUsable }
            .map { it.toAiConfig() }
            .filterNot { it.baseUrl == primary.baseUrl && it.model == primary.model }

        val usableConfigs = buildList {
            if (primary.isUsable) add(primary)
            addAll(fallbacks)
        }
        val useFreeMode = usableConfigs.isEmpty()
        val chainConfigs = if (useFreeMode) listOf(AiConfig.Free) else usableConfigs

        val recordUsage: (Long, Long) -> Unit = { promptTok, completionTok ->
            usageScope.launch {
                settings.recordTokenUsage(promptTok, completionTok)
            }
        }

        val appSettings = settings.settings.first()
        val key = config.search.value.tavilyKey
        val search = if (useFreeMode) null else when {
            key.isNotBlank() -> TavilySearchProvider(key, client)
            appSettings.webSearchFallbackEnabled -> FallbackWebSearchProvider(client)
            else -> null
        }
        val blockedPackages = appSettings.blockedApps
        BlockedAppsRuntimeGuard.blockedPackages = blockedPackages
        val activeTools = if (!useFreeMode && appSettings.agentToolsEnabled) {
            val baseTools = tools.allTools.map { tool ->
                if (tool.name == "open_app") {
                    SmartOpenAppTool(phoneAppsGateway, blockedPackages)
                } else {
                    tool
                }
            } + listOf(
                DeviceSettingsPanelTool(deviceControlGateway),
                MediaControlTool(deviceControlGateway),
            )
            baseTools.map { tool ->
                tool.guardBlockedApps(
                    blockedPackages = blockedPackages,
                    resolvePackage = { query -> phoneAppsGateway.resolveApp(query)?.packageName },
                    activePackageProvider = { screenAgentController.readScreen()?.activePackage },
                )
            }
        } else {
            emptyList()
        }

        val providerNames = chainConfigs.map { cfg ->
            if (cfg.isFreeMode) {
                "Bepul rejim · ${cfg.model.substringAfterLast('/')}"
            } else {
                val label = HttpProviderInspector.providerDisplayName(cfg.baseUrl).ifBlank { "Custom API" }
                "$label · ${cfg.model.substringAfterLast('/')}"
            }
        }
        ActiveProviderTracker.setActive(providerNames.first(), isFallback = false)

        fun buildProvider(cfg: AiConfig): AiProvider =
            when {
                cfg.isFreeMode -> PollinationsFreeProvider(client, cfg, onUsage = recordUsage)
                GeminiCodec.isGeminiUrl(cfg.baseUrl) ->
                    GeminiProvider(cfg, client, tools = activeTools, onUsage = recordUsage)
                else -> OpenAiCompatProvider(cfg, client, onUsage = recordUsage)
            }

        val aiProvider: AiProvider = if (chainConfigs.size == 1) {
            buildProvider(chainConfigs.first())
        } else {
            FallbackAiProvider(
                providers = chainConfigs.map(::buildProvider),
                providerNames = providerNames,
            )
        }
        val awaitScreenChange: suspend () -> Unit = {
            val before = ScreenAgentBridge.screenVersion.value
            withTimeoutOrNull(ScreenAgentLoop.CONTENT_CHANGE_TIMEOUT_MS) {
                ScreenAgentBridge.screenVersion.first { it > before }
            }
        }
        return AskPipeline(
            ai = aiProvider,
            search = search,
            tools = activeTools,
            loopGuard = SharedAgentLoop.guard,
            awaitScreenChange = awaitScreenChange,
            eventBus = SharedEventBus.instance,
            traceStore = traceStore,
            selectedModelName = providerNames.first(),
        )
    }
}
