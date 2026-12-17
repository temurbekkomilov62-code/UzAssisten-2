package uz.assistent.domain.pipeline

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.ai.SearchProvider
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.PromptContext
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.Source
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.prompts.SystemPrompts

sealed interface PipelineEvent {
    enum class Step { USING_TOOLS, REFORMULATING, SEARCHING, ANSWERING }

    data class Status(val step: Step) : PipelineEvent
    data class ToolExecuted(val step: ToolStep) : PipelineEvent
    data class SourcesFound(val sources: List<Source>) : PipelineEvent
    data class Token(val text: String) : PipelineEvent
    data class Related(val questions: List<String>) : PipelineEvent
}

/**
 * Savol -> agent asboblari -> qayta shakllantirish -> qidiruv -> manbalar bilan javob -> keyingi savollar.
 * [search] null bo'lsa, qidiruvsiz javob beradi.
 */
class AskPipeline(
    private val ai: AiProvider,
    private val search: SearchProvider?,
    private val tools: List<AgentTool> = emptyList(),
) {
    fun run(
        history: List<ChatMessage>,
        question: String,
        mode: SearchMode,
        ctx: PromptContext,
        attachments: List<Attachment> = emptyList(),
        includeRelated: Boolean = true,
        isVoiceLive: Boolean = false,
    ): Flow<PipelineEvent> = flow {
        val toolSteps = ArrayList<ToolStep>()
        val qLower = question.lowercase()
        val isConversational = qLower.length < 35 && (
            qLower.contains("salom") || qLower.contains("hello") || qLower.contains("hi") ||
            qLower.contains("привет") || qLower.contains("rahmat") || qLower.contains("qale") ||
            qLower.contains("qalay") || qLower.contains("kim") || qLower.contains("assalom") ||
            qLower.contains("ha") || qLower.contains("yoq")
        )

        val toolMap = tools.associateBy { it.name }
        val fastMatch = uz.assistent.domain.tools.FastCommandMatcher.match(question)
        if (fastMatch != null && toolMap.containsKey(fastMatch.call.name)) {
            emit(PipelineEvent.Status(PipelineEvent.Step.USING_TOOLS))
            val tool = toolMap.getValue(fastMatch.call.name)
            val result = safe { tool.execute(fastMatch.call.arguments) }
            if (result != null) {
                val step = ToolStep(
                    toolName = tool.name,
                    inputSummary = result.displayInput.ifBlank { fastMatch.call.arguments.values.joinToString(", ") },
                    outputSummary = result.displayOutput.ifBlank { result.output.take(180) },
                    actionType = result.actionType,
                    actionPayload = result.actionPayload,
                )
                toolSteps += step
                emit(PipelineEvent.ToolExecuted(step))
            }
        }

        if (fastMatch == null && tools.isNotEmpty() && attachments.none { it.base64Data.isNotEmpty() } && !isConversational) {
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
            // Single pass for tool planning if needed
            for (stepIndex in 0 until 1) {
                val prompt = buildList {
                    add(ChatMessage(role = Role.SYSTEM, content = SystemPrompts.toolPlanner(ctx.language, tools, ctx.date)))
                    addAll(recentHistory)
                    val userPrompt = if (scratch.isEmpty()) question else "$question\n\nOldingi natijalar:\n$scratch"
                    add(ChatMessage(role = Role.USER, content = userPrompt))
                }
                val decisionRaw = safe { ai.complete(prompt) }.orEmpty()
                when (val decision = JsonReplies.agentDecision(decisionRaw)) {
                    AgentPlanDecision.Final -> break
                    is AgentPlanDecision.UseTool -> {
                        val tool = toolMap[decision.call.name] ?: break
                        val result = safe { tool.execute(decision.call.arguments) } ?: break
                        val step = ToolStep(
                            toolName = tool.name,
                            inputSummary = result.displayInput.ifBlank { decision.call.arguments.values.joinToString(", ") },
                            outputSummary = result.displayOutput.ifBlank { result.output.take(180) },
                            actionType = result.actionType,
                            actionPayload = result.actionPayload,
                        )
                        toolSteps += step
                        emit(PipelineEvent.ToolExecuted(step))
                        scratch.appendLine("${tool.name}: ${result.output.take(800)}")
                    }
                }
            }
        }

        val enrichedCtx = if (
            ctx.screenContext.isBlank() &&
            uz.assistent.domain.tools.ScreenAgentBridge.isServiceEnabled.value &&
            (qLower.contains("ekran") || qLower.contains("screen") || qLower.contains("экран") || qLower.contains("buni") || qLower.contains("bos"))
        ) {
            val snap = safe { uz.assistent.domain.tools.ScreenAgentBridge.readScreen() }
            if (snap != null && snap.summary.isNotBlank()) ctx.copy(screenContext = snap.summary) else ctx
        } else {
            ctx
        }

        val handledLocally = (fastMatch?.skipWebSearch == true && toolSteps.isNotEmpty()) ||
            (toolSteps.isNotEmpty() && mode == SearchMode.QUICK && toolSteps.none { it.toolName == "fetch_url" })

        var sources = emptyList<Source>()
        if (search != null && !handledLocally && !isConversational && mode != SearchMode.QUICK && !isVoiceLive) {
            emit(PipelineEvent.Status(PipelineEvent.Step.REFORMULATING))
            val plan = planQueries(history, question, mode, enrichedCtx)
            if (plan.needsSearch && plan.queries.isNotEmpty()) {
                emit(PipelineEvent.Status(PipelineEvent.Step.SEARCHING))
                sources = gather(search, plan.queries, 6)
                if (sources.isNotEmpty()) emit(PipelineEvent.SourcesFound(sources))
            }
        }

        emit(PipelineEvent.Status(PipelineEvent.Step.ANSWERING))
        val messages = buildList {
            add(ChatMessage(role = Role.SYSTEM, content = SystemPrompts.main(enrichedCtx, mode, sources, toolSteps)))
            history.takeLast(if (isVoiceLive) 6 else 12).forEach { msg ->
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
        ai.stream(messages).collect {
            answer.append(it)
            emit(PipelineEvent.Token(it))
        }
        if (includeRelated && !isVoiceLive && fastMatch == null && answer.isNotBlank()) {
            val related = safe { relatedQuestions(question, answer.toString(), enrichedCtx) }.orEmpty()
            if (related.isNotEmpty()) emit(PipelineEvent.Related(related))
        }
    }

    /** Suhbat uchun 3-6 so'zli sarlavha. Xato bo'lsa savolning boshi. */
    suspend fun title(question: String, ctx: PromptContext): String {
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
