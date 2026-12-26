package uz.assistent.domain.agents

import kotlinx.coroutines.flow.Flow
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.PromptContext
import uz.assistent.domain.model.Role
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.pipeline.AskPipeline
import uz.assistent.domain.pipeline.PipelineEvent
import uz.assistent.domain.prompts.SystemPrompts
import uz.assistent.domain.routing.ComplexityAnalyzer

/**
 * OpenJarvis (`agents/`) uslubidagi modulli agent ierarxiyasi.
 */
enum class AgentKind {
    SIMPLE,
    ORCHESTRATOR,
    OPERATIVE,
}

data class AgentRequest(
    val history: List<ChatMessage>,
    val question: String,
    val mode: SearchMode,
    val ctx: PromptContext,
    val attachments: List<Attachment> = emptyList(),
)

interface JarvisAgent {
    val name: String
    val kind: AgentKind
    fun run(request: AgentRequest): Flow<PipelineEvent>
}

/** Oddiy salomlashuv va qisqa savollar uchun asbobsiz tezkor agent (token tejaydi). */
class SimpleAgent(
    private val ai: AiProvider,
    override val name: String = "simple_agent",
) : JarvisAgent {
    override val kind: AgentKind = AgentKind.SIMPLE

    override fun run(request: AgentRequest): Flow<PipelineEvent> = kotlinx.coroutines.flow.flow {
        emit(PipelineEvent.Status(PipelineEvent.Step.ANSWERING))
        val messages = buildList {
            add(ChatMessage(role = Role.SYSTEM, content = SystemPrompts.main(request.ctx, SearchMode.QUICK, emptyList(), emptyList())))
            addAll(request.history.takeLast(8).map {
                it.copy(attachments = emptyList(), sources = emptyList(), related = emptyList(), toolSteps = emptyList())
            })
            add(ChatMessage(role = Role.USER, content = request.question, attachments = request.attachments))
        }
        ai.stream(messages).collect { token ->
            emit(PipelineEvent.Token(token))
        }
    }
}

/** Ko'p bosqichli tool, qidiruv va xavfsizlik siklini boshqaruvchi asosiy agent. */
class OrchestratorAgent(
    private val pipeline: AskPipeline,
    override val name: String = "orchestrator_agent",
) : JarvisAgent {
    override val kind: AgentKind = AgentKind.ORCHESTRATOR

    override fun run(request: AgentRequest): Flow<PipelineEvent> = pipeline.run(
        history = request.history,
        question = request.question,
        mode = request.mode,
        ctx = request.ctx,
        attachments = request.attachments,
    )
}

/** So'rov murakkabligiga qarab eng yengil yetarli agentni tanlaydi. */
object JarvisAgentSelector {
    fun selectKind(
        question: String,
        hasAttachments: Boolean,
        mode: SearchMode,
    ): AgentKind {
        if (mode == SearchMode.DEEP || hasAttachments) return AgentKind.ORCHESTRATOR
        val assessment = ComplexityAnalyzer.analyze(prompt = question)
        return if (assessment.isCasualFastPath) AgentKind.SIMPLE else AgentKind.ORCHESTRATOR
    }
}
