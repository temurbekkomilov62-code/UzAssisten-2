package uz.assistent.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.ai.SearchProvider
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.PromptContext
import uz.assistent.domain.model.PromptLang
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.Source
import uz.assistent.domain.pipeline.AskPipeline
import uz.assistent.domain.pipeline.JsonReplies
import uz.assistent.domain.pipeline.PipelineEvent
import uz.assistent.domain.prompts.SystemPrompts

private class FakeAi(replies: List<String>, private val tokens: List<String>) : AiProvider {
    private val queue = ArrayDeque(replies)
    var streamMessages: List<ChatMessage> = emptyList()
    override fun stream(messages: List<ChatMessage>): Flow<String> = flow {
        streamMessages = messages
        tokens.forEach { emit(it) }
    }
    override suspend fun complete(messages: List<ChatMessage>): String = queue.removeFirstOrNull().orEmpty()
}

private class FakeSearch : SearchProvider {
    var calls = 0
    val queries = mutableListOf<String>()
    override suspend fun search(query: String, limit: Int): List<Source> {
        calls++
        queries += query
        return listOf(
            Source(1, "Birinchi", "https://a.com/x", "matn A", "a.com"),
            Source(2, "Ikkinchi", "https://b.com/y", "matn B", "b.com"),
        )
    }
}

class PipelineTest {
    private val ctx = PromptContext(date = "2026-12-13")

    @Test
    fun greetingSkipsSearch() = runBlocking {
        val ai = FakeAi(listOf("""{"queries":[],"needs_search":false,"language":"uz"}""", """{"related":["a","b","c"]}"""), listOf("Sa", "lom!"))
        val search = FakeSearch()
        val events = AskPipeline(ai, search).run(emptyList(), "Salom", SearchMode.QUICK, ctx).toList()
        assertEquals(0, search.calls)
        assertTrue(events.none { it is PipelineEvent.SourcesFound })
        assertEquals("Salom!", events.filterIsInstance<PipelineEvent.Token>().joinToString("") { it.text })
        assertEquals(listOf("a", "b", "c"), events.filterIsInstance<PipelineEvent.Related>().single().questions)
    }

    @Test
    fun searchDedupesAndNumbersSources() = runBlocking {
        val ai = FakeAi(listOf("""{"queries":["q1","q2"],"needs_search":true}""", """{"related":[]}"""), listOf("Javob [1]"))
        val search = FakeSearch()
        val events = AskPipeline(ai, search).run(emptyList(), "savol", SearchMode.PRO, ctx).toList()
        assertEquals(listOf("q1", "q2"), search.queries)
        val sources = events.filterIsInstance<PipelineEvent.SourcesFound>().single().sources
        assertEquals(listOf(1, 2), sources.map { it.index })
        assertEquals(2, sources.size)
        val system = ai.streamMessages.first().content
        assertTrue(system.contains("https://a.com/x".substringAfter("//").substringBefore("/")))
        assertTrue(system.contains("[2] Ikkinchi"))
    }

    @Test
    fun brokenJsonFallsBackToQuestion() = runBlocking {
        val ai = FakeAi(listOf("bu JSON emas", "ham emas"), listOf("ok"))
        val search = FakeSearch()
        AskPipeline(ai, search).run(emptyList(), "Toshkent aholisi", SearchMode.QUICK, ctx).toList()
        assertEquals(listOf("Toshkent aholisi"), search.queries)
    }

    @Test
    fun parsersAreSafe() {
        assertEquals(listOf("x"), JsonReplies.reformulation("```json\n{\"queries\":[\" x \"],\"needs_search\":true}\n```", "f").queries)
        assertFalse(JsonReplies.reformulation("{\"queries\":[],\"needs_search\":false}", "f").needsSearch)
        assertEquals(emptyList<String>(), JsonReplies.related("{buzuq"))
        assertEquals(3, JsonReplies.related("{\"related\":[\"1\",\"2\",\"3\",\"4\"]}").size)
    }

    @Test
    fun promptsHaveNoUnresolvedPlaceholders() {
        val placeholder = Regex("\\{[a-z_]+\\}")
        for (lang in PromptLang.entries) {
            for (mode in SearchMode.entries) {
                val p = SystemPrompts.main(ctx.copy(language = lang, memory = "m"), mode, listOf(Source(1, "T", "https://a.com", "s", "a.com")))
                assertFalse("$lang $mode", placeholder.containsMatchIn(p))
                assertTrue(p.contains("2026-12-13"))
                assertTrue(p.contains("[1] T"))
            }
        }
    }

    @Test
    fun noSourcesPromptSaysSo() {
        val p = SystemPrompts.main(ctx, SearchMode.QUICK, emptyList())
        assertTrue(p.contains("Manbalar berilmagan"))
    }

    @Test
    fun mathEvaluatorAndAgentToolWork() = runBlocking {
        assertEquals("1470", uz.assistent.domain.tools.MathEvaluator.format(uz.assistent.domain.tools.MathEvaluator.evaluate("245 * 18 / 3")))
        assertEquals("5", uz.assistent.domain.tools.MathEvaluator.format(uz.assistent.domain.tools.MathEvaluator.evaluate("sqrt(16) + 1")))

        val calcTool = object : uz.assistent.domain.ai.AgentTool {
            override val name = "calculate"
            override val description = "calc"
            override val parametersHint = "{}"
            override suspend fun execute(args: Map<String, String>): uz.assistent.domain.ai.ToolResult {
                val expr = args["expression"].orEmpty()
                val res = uz.assistent.domain.tools.MathEvaluator.format(uz.assistent.domain.tools.MathEvaluator.evaluate(expr))
                return uz.assistent.domain.ai.ToolResult(res, expr, res)
            }
        }
        val ai = FakeAi(
            listOf(
                """{"action":"tool","tool":"calculate","args":{"expression":"12 * 15"}}""",
                """{"action":"final"}""",
                """{"related":[]}""",
            ),
            listOf("180"),
        )
        val events = AskPipeline(ai, null, listOf(calcTool)).run(emptyList(), "12 * 15?", SearchMode.QUICK, ctx).toList()
        val toolEvent = events.filterIsInstance<PipelineEvent.ToolExecuted>().single()
        assertEquals("calculate", toolEvent.step.toolName)
        assertEquals("180", toolEvent.step.outputSummary)
    }

    @Test
    fun toolPlannerReceivesHistoryAndPastAttachmentsStayInContext() = runBlocking {
        val capturedComplete = mutableListOf<List<ChatMessage>>()
        val ai = object : AiProvider {
            override fun stream(messages: List<ChatMessage>): Flow<String> = flow {
                capturedComplete.add(messages)
                emit("Tayyor")
            }

            override suspend fun complete(messages: List<ChatMessage>): String {
                capturedComplete.add(messages)
                return if (messages.first().content.contains("agent", ignoreCase = true) ||
                    messages.first().content.contains("rejalashtiruvchi", ignoreCase = true)
                ) {
                    """{"action":"final"}"""
                } else {
                    """{"related":[]}"""
                }
            }
        }
        val calcTool = object : uz.assistent.domain.ai.AgentTool {
            override val name = "calculate"
            override val description = "calc"
            override val parametersHint = "{}"
            override suspend fun execute(args: Map<String, String>) =
                uz.assistent.domain.ai.ToolResult("0", "", "0")
        }
        val pastAttachment = uz.assistent.domain.model.Attachment(
            id = "att1",
            name = "hisobot.pdf",
            mimeType = "application/pdf",
            kind = uz.assistent.domain.model.AttachmentKind.DOCUMENT,
            textContent = "Oylik daromad 12000 USD",
        )
        val history = listOf(
            ChatMessage(
                role = uz.assistent.domain.model.Role.USER,
                content = "Mana fayl",
                attachments = listOf(pastAttachment),
            ),
            ChatMessage(
                role = uz.assistent.domain.model.Role.ASSISTANT,
                content = "Faylni ko'rdim",
            ),
        )

        AskPipeline(ai, null, listOf(calcTool)).run(history, "Shuni hisobla", SearchMode.QUICK, ctx).toList()

        val plannerPrompt = capturedComplete.first()
        assertTrue(plannerPrompt.any { it.content.contains("Faylni ko'rdim") })
        val streamPrompt = capturedComplete[1]
        assertTrue(streamPrompt.any { it.content.contains("hisobot.pdf") && it.content.contains("12000 USD") })
    }

    @Test
    fun localEndpointDetectionSupportsLoopbackEmulatorAndLan() {
        assertTrue(uz.assistent.domain.model.AiConfig(baseUrl = "http://127.0.0.1:11434/v1").isUsable)
        assertTrue(uz.assistent.domain.model.AiConfig(baseUrl = "http://10.0.2.2:11434/v1").isUsable)
        assertTrue(uz.assistent.domain.model.AiConfig(baseUrl = "http://192.168.1.42:11434/v1").isUsable)
        assertTrue(uz.assistent.domain.model.AiConfig(baseUrl = "http://172.16.0.5:8000/v1").isUsable)
        assertTrue(uz.assistent.domain.model.AiConfig(baseUrl = "http://ollama.local:11434/v1").isUsable)
        assertFalse(uz.assistent.domain.model.AiConfig(baseUrl = "https://api.openai.com/v1").isUsable)
    }
}
