package uz.assistent.data.tools

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.DeviceControlGateway
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.ai.RealtimeToolExecution
import uz.assistent.domain.ai.RealtimeToolExecutor
import uz.assistent.domain.ai.RealtimeToolSpec
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.BlockedAppsRuntimeGuard
import uz.assistent.domain.tools.DeviceSettingsPanelTool
import uz.assistent.domain.tools.MediaControlTool
import uz.assistent.domain.tools.SmartOpenAppTool
import uz.assistent.domain.tools.guardBlockedApps

@Singleton
class RealtimeToolExecutorImpl @Inject constructor(
    private val registry: AgentToolRegistry,
    private val settingsRepository: SettingsRepository,
    private val phoneAppsGateway: PhoneAppsGateway,
    private val screenAgentController: ScreenAgentController,
    private val deviceControlGateway: DeviceControlGateway,
) : RealtimeToolExecutor {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun listTools(): List<RealtimeToolSpec> {
        val activeTools = resolveGuardedTools()
        return activeTools.map { tool ->
            RealtimeToolSpec(
                name = tool.name,
                description = tool.description,
                parametersJsonSchema = hintToJsonSchema(tool.parametersHint),
            )
        }
    }

    override suspend fun executeTool(name: String, argumentsJson: String): RealtimeToolExecution? {
        val activeTools = resolveGuardedTools()
        val tool = activeTools.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } ?: return null
        val args = parseArguments(argumentsJson)
        val result = tool.execute(args)
        val step = ToolStep(
            toolName = tool.name,
            inputSummary = result.displayInput.ifBlank { args.values.joinToString(", ") },
            outputSummary = result.displayOutput.ifBlank { result.output.take(180) },
            actionType = result.actionType,
            actionPayload = result.actionPayload,
        )
        return RealtimeToolExecution(
            step = step,
            modelOutput = result.output.ifBlank { step.outputSummary }.take(2000),
        )
    }

    private suspend fun resolveGuardedTools(): List<AgentTool> {
        val appSettings = settingsRepository.settings.first()
        if (!appSettings.agentToolsEnabled) return emptyList()
        val blockedPackages = appSettings.blockedApps
        BlockedAppsRuntimeGuard.blockedPackages = blockedPackages
        val baseTools = registry.allTools.map { tool ->
            if (tool.name == "open_app") {
                SmartOpenAppTool(phoneAppsGateway, blockedPackages)
            } else {
                tool
            }
        } + listOf(
            DeviceSettingsPanelTool(deviceControlGateway),
            MediaControlTool(deviceControlGateway),
        )
        return baseTools.map { tool ->
            tool.guardBlockedApps(
                blockedPackages = blockedPackages,
                resolvePackage = { query -> phoneAppsGateway.resolveApp(query)?.packageName },
                activePackageProvider = { screenAgentController.readScreen()?.activePackage },
            )
        }
    }

    private fun parseArguments(rawJson: String): Map<String, String> {
        if (rawJson.isBlank()) return emptyMap()
        val obj = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyMap()
        val map = LinkedHashMap<String, String>()
        for ((k, v) in obj) {
            val scalar = runCatching { v.jsonPrimitive.contentOrNull }.getOrNull()
            map[k] = scalar ?: v.toString()
        }
        return map
    }

    private fun hintToJsonSchema(hint: String): String {
        val obj = runCatching { json.parseToJsonElement(hint).jsonObject }.getOrNull()
        val props = buildJsonObject {
            obj?.forEach { (key, value) ->
                val sample = runCatching { value.jsonPrimitive.contentOrNull }.getOrNull().orEmpty()
                putJsonObject(key) {
                    put("type", JsonPrimitive("string"))
                    if (sample.isNotBlank()) {
                        put("description", JsonPrimitive("Masalan: $sample"))
                    }
                }
            }
        }
        return buildJsonObject {
            put("type", "object")
            put("properties", props)
        }.toString()
    }
}
