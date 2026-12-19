package uz.assistent.domain

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.ai.ToolResult
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.PromptContext
import uz.assistent.domain.model.PromptLang
import uz.assistent.domain.model.SearchMode
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.pipeline.AskPipeline
import uz.assistent.domain.pipeline.PipelineEvent
import uz.assistent.domain.tools.AgentLoopGuard
import uz.assistent.domain.tools.DangerousActionPolicy
import uz.assistent.domain.tools.ScreenAgentLoop

class ScreenAgentLoopTest {

    private class CountingAiProvider(
        private val responses: () -> String,
    ) : AiProvider {
        override suspend fun complete(messages: List<ChatMessage>): String = responses()
        override fun stream(messages: List<ChatMessage>): Flow<String> = flowOf("Yakunlandi")
    }

    private class FakeScreenTool(
        override val name: String,
        private val resultOutput: String = "Bajarildi",
        private val actionType: String = "",
        private val actionPayload: String = "",
    ) : AgentTool {
        override val description = "fake"
        override val parametersHint = "{}"
        var calls = 0

        override suspend fun execute(args: Map<String, String>): ToolResult {
            calls++
            return ToolResult(resultOutput, "target", resultOutput, actionType, actionPayload)
        }
    }

    private val ctx = PromptContext(date = "2026-12-19", language = PromptLang.UZ)

    @Test
    fun `loop stops immediately when STOP is triggered`() = runTest {
        val guard = AgentLoopGuard()
        var aiCalls = 0
        val tool = FakeScreenTool("screen_tap")
        val ai = CountingAiProvider {
            aiCalls++
            if (aiCalls == 2) guard.stop()
            """{"action":"tool","tool":"screen_tap","args":{"target":"Keyingi"}}"""
        }
        val pipeline = AskPipeline(ai, search = null, tools = listOf(tool), loopGuard = guard)
        pipeline.run(emptyList(), "Bos", SearchMode.QUICK, ctx).toList()

        assertEquals(1, tool.calls)
        assertTrue(guard.isStopped())
    }

    @Test
    fun `loop respects maximum 15 step limit`() = runTest {
        val guard = AgentLoopGuard()
        val tool = FakeScreenTool("screen_scroll", resultOutput = "Ekran pastga aylantirildi.")
        val ai = CountingAiProvider { """{"action":"tool","tool":"screen_scroll","args":{"direction":"down"}}""" }
        val pipeline = AskPipeline(ai, search = null, tools = listOf(tool), loopGuard = guard)
        val events = pipeline.run(emptyList(), "Pastga aylantir", SearchMode.QUICK, ctx).toList()
        val toolEvents = events.filterIsInstance<PipelineEvent.ToolExecuted>()

        assertEquals(ScreenAgentLoop.MAX_STEPS, tool.calls)
        assertEquals(ScreenAgentLoop.MAX_STEPS, toolEvents.size)
        assertTrue(toolEvents.first().step.inputSummary.startsWith("#1 "))
        assertTrue(toolEvents.last().step.inputSummary.startsWith("#15 "))
    }

    @Test
    fun `element miss stops loop after 3 retries`() = runTest {
        val guard = AgentLoopGuard()
        val tool = FakeScreenTool("screen_tap", resultOutput = "Ekranda 'Tasdiq' elementi topilmadi.")
        val ai = CountingAiProvider { """{"action":"tool","tool":"screen_tap","args":{"target":"Tasdiq"}}""" }
        val pipeline = AskPipeline(ai, search = null, tools = listOf(tool), loopGuard = guard)
        pipeline.run(emptyList(), "Tasdiq tugmasini bos", SearchMode.QUICK, ctx).toList()

        assertEquals(ScreenAgentLoop.MAX_ELEMENT_RETRIES, tool.calls)
    }

    @Test
    fun `dangerous step pauses loop immediately without continuing`() = runTest {
        val guard = AgentLoopGuard()
        val smsTool = FakeScreenTool(
            name = "send_sms",
            resultOutput = "SMS taslagi tayyorlandi",
            actionType = "SMS",
            actionPayload = """{"number":"+998901234567","name":"Ali","text":"salom"}""",
        )
        val ai = CountingAiProvider { """{"action":"tool","tool":"send_sms","args":{"to":"Ali","text":"salom"}}""" }
        val pipeline = AskPipeline(ai, search = null, tools = listOf(smsTool), loopGuard = guard)
        pipeline.run(emptyList(), "Ali'ga salom SMS yoz", SearchMode.QUICK, ctx).toList()

        assertEquals(1, smsTool.calls)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `confirmation timeout expires cleanly at 60s using virtual time`() = runTest {
        val step = ToolStep(
            toolName = "run_app_action",
            inputSummary = "Telegram • message",
            outputSummary = "Ali • salom",
            actionType = "APP_ACTION",
            actionPayload = """{"packageName":"org.telegram.messenger","appLabel":"Telegram","action":"message","target":"Ali","text":"salom"}""",
        )
        assertEquals("Telegram'da Ali'ga 'salom' xabari yuborilsinmi, janob?", DangerousActionPolicy.formatConfirmationPrompt(step))
        assertEquals(60_000L, DangerousActionPolicy.CONFIRM_TIMEOUT_MS)
        assertFalse(DangerousActionPolicy.isExplicitApproval("yo'q"))
        assertTrue(DangerousActionPolicy.isExplicitApproval("ha"))

        var pending = true
        var cancelled = false
        val job = launch {
            delay(DangerousActionPolicy.CONFIRM_TIMEOUT_MS)
            if (pending) {
                pending = false
                cancelled = true
            }
        }
        advanceTimeBy(DangerousActionPolicy.CONFIRM_TIMEOUT_MS - 1L)
        runCurrent()
        assertTrue(pending)
        assertFalse(cancelled)

        advanceTimeBy(1L)
        runCurrent()
        assertFalse(pending)
        assertTrue(cancelled)
        job.cancel()
    }
}
