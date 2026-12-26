package uz.assistent.domain.pipeline

import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.ai.FreeAiProvider
import uz.assistent.domain.ai.NativeToolCallingProvider
import uz.assistent.domain.ai.SearchProvider
import uz.assistent.domain.core.EventBus
import uz.assistent.domain.core.JarvisEventType
import uz.assistent.domain.core.SharedEventBus
import uz.assistent.domain.hub.ThinkingTraceStep
import uz.assistent.domain.hub.UnifiedAssistentHub
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.PromptContext
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.Source
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.prompts.SystemPrompts
import uz.assistent.domain.security.RiskLevel
import uz.assistent.domain.security.SecurityGuardrails
import uz.assistent.domain.tools.AgentLoopGuard
import uz.assistent.domain.tools.DangerousActionPolicy
import uz.assistent.domain.tools.ScreenAgentLoop
import uz.assistent.domain.traces.TraceCollector
import uz.assistent.domain.traces.TraceStore

sealed interface PipelineEvent {
    enum class Step { USING_TOOLS, REFORMULATING, SEARCHING, ANSWERING }

    data class Status(val step: Step) : PipelineEvent
    data class Thinking(val steps: List<ThinkingTraceStep>) : PipelineEvent
    data class ToolExecuted(val step: ToolStep) : PipelineEvent
    data class SourcesFound(val sources: List<Source>) : PipelineEvent
    data class Token(val text: String) : PipelineEvent
    data class Related(val questions: List<String>) : PipelineEvent
}

/**
 * Savol -> yagona hub tahlili -> agent asboblari -> qayta shakllantirish -> qidiruv -> manbalar bilan javob -> keyingi savollar.
 * [search] null bo'lsa, qidiruvsiz javob beradi.
 */
class AskPipeline(
    private val ai: AiProvider,
    private val search: SearchProvider?,
    private val tools: List<AgentTool> = emptyList(),
    private val loopGuard: AgentLoopGuard = AgentLoopGuard(),
    private val awaitScreenChange: suspend () -> Unit = {},
    private val eventBus: EventBus = SharedEventBus.instance,
    private val traceStore: TraceStore? = null,
    private val selectedModelName: String = "active",
) {
    fun run(
        history: List<ChatMessage>,
        question: String,
        mode: SearchMode,
        ctx: PromptContext,
        attachments: List<Attachment> = emptyList(),
    ): Flow<PipelineEvent> = flow {
        val toolSteps = ArrayList<ToolStep>()
        val hasImages = attachments.any { it.base64Data.isNotEmpty() }
        val hasDocuments = attachments.any { it.textContent.isNotBlank() }
        val unifiedPlan = UnifiedAssistentHub.instance.dispatch(
            prompt = question,
            hasImages = hasImages,
            hasDocuments = hasDocuments,
            historyTurns = history.size,
        )
        val assessment = unifiedPlan.complexity
        val promptGuard = unifiedPlan.promptGuard
        if (unifiedPlan.thinkingSteps.isNotEmpty()) {
            emit(PipelineEvent.Thinking(unifiedPlan.thinkingSteps))
        }
        val traceCollector = TraceCollector(
            id = UUID.randomUUID().toString(),
            promptSummary = question,
            domain = assessment.domain.name,
            complexityTier = assessment.tier.name,
            selectedModel = selectedModelName,
        )
        if (promptGuard.risk != RiskLevel.SAFE) {
            eventBus.publish(
                type = JarvisEventType.SECURITY_ALERT,
                source = "ask_pipeline",
                payload = mapOf(
                    "risk" to promptGuard.risk.name,
                    "findings" to promptGuard.findings.joinToString(","),
                ),
            )
            traceCollector.recordSpan(
                name = "security_scan",
                status = promptGuard.risk.name,
                detail = promptGuard.findings.joinToString(","),
            )
        }
        eventBus.publish(
            type = JarvisEventType.REQUEST_STARTED,
            source = "ask_pipeline",
            payload = mapOf(
                "domain" to assessment.domain.name,
                "tier" to assessment.tier.name,
                "model" to selectedModelName,
                "engines" to unifiedPlan.activeCapabilities.joinToString(",") { it.tag },
            ),
        )
        val trimmedQ = question.trim()
        val isConversational = assessment.isCasualFastPath || (
            trimmedQ.length < 28 && Regex(
                "^(salom|assalomu?\\s+alaykum|hello|hi|hey|привет|rahmat|ok|xo'?p|ha|yo'?q|qalesan|qalaysiz)[!?.\\s]*$",
                RegexOption.IGNORE_CASE,
            ).matches(trimmedQ)
        )

        val freeMode = ai is FreeAiProvider
        val usesNativeTools = ai is NativeToolCallingProvider
        try {
        if (!freeMode && !usesNativeTools && tools.isNotEmpty() && !hasImages && !isConversational) {
            emit(PipelineEvent.Status(PipelineEvent.Step.USING_TOOLS))
            val toolMap = tools.associateBy { it.name }
            val scratch = StringBuilder()
            val recentHistory = history.takeLast(2).map {
                it.copy(
                    content = it.content.take(300),
                    attachments = emptyList(),
                    sources = emptyList(),
                    related = emptyList(),
                    toolSteps = emptyList(),
                )
            }
            // Multi-step tool execution: e.g. open app -> read screen -> type/tap (max 15 steps)
            loopGuard.reset()
            var stepIndex = 0
            while (true) {
                if (!loopGuard.canContinue(stepIndex)) {
                    if (loopGuard.isStopped()) {
                        scratch.appendLine(ScreenAgentLoop.STOPPED_PROMPT_UZ)
                    } else if (loopGuard.reachedStepLimit(stepIndex)) {
                        scratch.appendLine("Qadamlar chegarasiga yetildi (${ScreenAgentLoop.MAX_STEPS}). ${ScreenAgentLoop.CONTINUE_PROMPT_UZ}")
                    }
                    break
                }
                val prompt = buildList {
                    add(ChatMessage(role = Role.SYSTEM, content = SystemPrompts.toolPlanner(ctx.language, tools, ctx.date, ctx)))
                    addAll(recentHistory)
                    val userPrompt = if (scratch.isEmpty()) question else "$question\n\nOldingi natijalar:\n$scratch"
                    add(ChatMessage(role = Role.USER, content = userPrompt))
                }
                val decisionRaw = safe { ai.complete(prompt) }.orEmpty()
                if (loopGuard.isStopped()) {
                    scratch.appendLine(ScreenAgentLoop.STOPPED_PROMPT_UZ)
                    break
                }
                when (val decision = JsonReplies.agentDecision(decisionRaw)) {
                    AgentPlanDecision.Final -> break
                    is AgentPlanDecision.UseTool -> {
                        val tool = toolMap[decision.call.name] ?: break
                        val stepNumber = stepIndex + 1
                        val toolGuard = SecurityGuardrails.scanToolCall(tool.name, decision.call.arguments)
                        if (!toolGuard.allowed) {
                            eventBus.publish(
                                type = JarvisEventType.TOOL_BLOCKED,
                                source = "ask_pipeline",
                                payload = mapOf("tool" to tool.name, "findings" to toolGuard.findings.joinToString(",")),
                            )
                            traceCollector.recordTool(tool.name, status = "BLOCKED", detail = toolGuard.findings.joinToString(","))
                            scratch.appendLine("[Qadam $stepNumber] ${tool.name} xavfsizlik tekshiruvida to'xtatildi.")
                            break
                        }
                        eventBus.publish(JarvisEventType.TOOL_CALLED, source = "ask_pipeline", payload = mapOf("tool" to tool.name))
                        val result = safe { tool.execute(decision.call.arguments) } ?: break
                        val baseInput = result.displayInput.ifBlank { decision.call.arguments.values.joinToString(", ") }
                        val step = ToolStep(
                            toolName = tool.name,
                            inputSummary = "#$stepNumber $baseInput",
                            outputSummary = result.displayOutput.ifBlank { result.output.take(180) },
                            actionType = result.actionType,
                            actionPayload = result.actionPayload,
                            id = "step_$stepNumber",
                        )
                        toolSteps += step
                        traceCollector.recordTool(tool.name, status = "OK", detail = step.outputSummary)
                        eventBus.publish(JarvisEventType.TOOL_COMPLETED, source = "ask_pipeline", payload = mapOf("tool" to tool.name))
                        emit(PipelineEvent.ToolExecuted(step))
                        scratch.appendLine("[Qadam $stepNumber] ${tool.name}: ${result.output.take(900)}")

                        // Wait for window content changed before reading screen again
                        if (tool.name in ScreenAgentLoop.SCREEN_TOOL_NAMES && tool.name != "screen_read") {
                            safe { awaitScreenChange() }
                        }

                        // Stop loop if dangerous action requires confirmation before proceeding
                        if (DangerousActionPolicy.isDangerous(step)) {
                            break
                        }

                        // Track element miss retries (max 3)
                        if (ScreenAgentLoop.isElementMiss(tool.name, result.output)) {
                            val target = decision.call.arguments["target"] ?: decision.call.arguments["field"].orEmpty()
                            if (loopGuard.recordElementMiss(target)) {
                                scratch.appendLine(ScreenAgentLoop.ELEMENT_NOT_FOUND_PROMPT_UZ)
                                break
                            }
                        } else if (tool.name in setOf("screen_tap", "screen_type")) {
                            loopGuard.clearElementMiss()
                        }
                        stepIndex++
                    }
                }
            }
        }

        val handledLocally = toolSteps.isNotEmpty() &&
            mode == SearchMode.QUICK &&
            toolSteps.none { it.toolName == "fetch_url" }

        var sources = emptyList<Source>()
        if (search != null && !handledLocally && !freeMode) {
            emit(PipelineEvent.Status(PipelineEvent.Step.REFORMULATING))
            val plan = planQueries(history, question, mode, ctx)
            if (plan.needsSearch && plan.queries.isNotEmpty()) {
                emit(PipelineEvent.Status(PipelineEvent.Step.SEARCHING))
                sources = gather(search, plan.queries, 6)
                if (sources.isNotEmpty()) emit(PipelineEvent.SourcesFound(sources))
            }
        }

        emit(PipelineEvent.Status(PipelineEvent.Step.ANSWERING))
        val baseSystem = SystemPrompts.main(ctx, mode, sources, toolSteps)
        val fullSystem = if (unifiedPlan.promptAugmentation.isNotBlank()) {
            "$baseSystem\n\n${unifiedPlan.promptAugmentation}"
        } else {
            baseSystem
        }
        val messages = buildList {
            add(ChatMessage(role = Role.SYSTEM, content = fullSystem))
            history.takeLast(12).forEach { msg ->
                val attachmentNote = msg.attachments
                    .filter { it.textContent.isNotBlank() || it.name.isNotBlank() }
                    .joinToString("\n") { att ->
                        val body = att.textContent.take(800)
                        if (body.isNotBlank()) "[${att.name}]: $body" else "[${att.name}]"
                    }
                val enriched = if (attachmentNote.isNotBlank()) {
                    "${msg.content}\n\n$attachmentNote"
                } else {
                    msg.content
                }
                add(
                    msg.copy(
                        content = enriched,
                        attachments = emptyList(),
                        sources = emptyList(),
                        related = emptyList(),
                        toolSteps = emptyList(),
                    ),
                )
            }
            add(ChatMessage(role = Role.USER, content = question, attachments = attachments))
        }
        val answer = StringBuilder()
        val tokenFlow = if (ai is NativeToolCallingProvider) {
            ai.streamWithTools(messages) { step ->
                toolSteps += step
                traceCollector.recordTool(step.toolName, status = "OK", detail = step.outputSummary)
                emit(PipelineEvent.ToolExecuted(step))
            }
        } else {
            ai.stream(messages)
        }
        tokenFlow.collect {
            answer.append(it)
            emit(PipelineEvent.Token(it))
        }
        if (answer.isNotBlank() && !freeMode) {
            val related = safe { relatedQuestions(question, answer.toString(), ctx) }.orEmpty()
            if (related.isNotEmpty()) emit(PipelineEvent.Related(related))
        }
        val trace = traceCollector.finish(succeeded = true)
        runCatching { traceStore?.save(trace) }
        eventBus.publish(
            type = JarvisEventType.REQUEST_COMPLETED,
            source = "ask_pipeline",
            payload = mapOf("latencyMs" to trace.latencyMs.toString(), "tools" to toolSteps.size.toString()),
        )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val failedTrace = traceCollector.finish(succeeded = false, errorSummary = e.message ?: "error")
            runCatching { traceStore?.save(failedTrace) }
            eventBus.publish(
                type = JarvisEventType.REQUEST_FAILED,
                source = "ask_pipeline",
                payload = mapOf("error" to (e.message ?: "unknown")),
            )
            throw e
        }
    }

    /** Suhbat uchun 3-6 so'zli sarlavha. Xato bo'lsa savolning boshi. */
    suspend fun title(question: String, ctx: PromptContext): String {
        if (ai is FreeAiProvider) return question.trim().take(40)
        val raw = safe {
            ai.complete(
                listOf(
                    ChatMessage(role = Role.SYSTEM, content = SystemPrompts.title(ctx.language)),
                    ChatMessage(role = Role.USER, content = question),
                ),
            )
        }.orEmpty()
        val cleaned = raw.trim().trim('"', '\'', '.', '«', '»').lines().firstOrNull().orEmpty().take(60)
        return cleaned.ifBlank { question.take(40) }
    }

    private suspend fun planQueries(
        history: List<ChatMessage>,
        question: String,
        mode: SearchMode,
        ctx: PromptContext,
    ): Reformulation {
        if (mode == SearchMode.DEEP) {
            val raw = ai.complete(
                listOf(
                    ChatMessage(role = Role.SYSTEM, content = SystemPrompts.plan(ctx.language)),
                    ChatMessage(role = Role.USER, content = question),
                ),
            )
            return JsonReplies.reformulation(raw, question, maxQueries = 8).copy(needsSearch = true)
        }
        val hist = history.takeLast(6).joinToString("\n") { "${it.role.name.lowercase()}: ${it.content.take(300)}" }
        val raw = ai.complete(
            listOf(
                ChatMessage(role = Role.SYSTEM, content = SystemPrompts.reformulate(ctx.language)),
                ChatMessage(role = Role.USER, content = if (hist.isEmpty()) "user: $question" else "$hist\nuser: $question"),
            ),
        )
        return JsonReplies.reformulation(raw, question)
    }

    private suspend fun gather(provider: SearchProvider, queries: List<String>, max: Int): List<Source> {
        val all = ArrayList<Source>()
        for (q in queries) {
            safe { provider.search(q, 6) }?.let { all += it }
        }
        return all.distinctBy { it.url }.take(max).mapIndexed { i, s -> s.copy(index = i + 1) }
    }

    private suspend fun relatedQuestions(question: String, answer: String, ctx: PromptContext): List<String> {
        val raw = ai.complete(
            listOf(
                ChatMessage(role = Role.SYSTEM, content = SystemPrompts.related(ctx.language)),
                ChatMessage(role = Role.USER, content = "Savol: $question\nJavob: ${answer.take(1500)}"),
            ),
        )
        return JsonReplies.related(raw)
    }

    private suspend fun <T> safe(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
