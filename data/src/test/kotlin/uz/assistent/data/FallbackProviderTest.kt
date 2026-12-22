package uz.assistent.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.data.ai.FallbackAiProvider
import uz.assistent.domain.ai.AiException
import uz.assistent.domain.ai.AiProvider
import uz.assistent.domain.model.ChatMessage
import uz.assistent.domain.model.Role

class FallbackProviderTest {

    private class FakeProvider(
        private val shouldFail: Boolean,
        private val reply: String,
    ) : AiProvider {
        override fun stream(messages: List<ChatMessage>): Flow<String> = flow {
            if (shouldFail) throw AiException(429, "Balans yoki limit tugagan.")
            emit(reply)
        }

        override suspend fun complete(messages: List<ChatMessage>): String {
            if (shouldFail) throw AiException(429, "Balans yoki limit tugagan.")
            return reply
        }
    }

    @Test
    fun `complete switches to fallback and reports active provider`() = runBlocking {
        var activeName = ""
        var usedFallback = false
        val provider = FallbackAiProvider(
            providers = listOf(
                FakeProvider(shouldFail = true, reply = "primary"),
                FakeProvider(shouldFail = false, reply = "fallback-ok"),
            ),
            providerNames = listOf("OpenAI · gpt-4o-mini", "Groq · llama-3.3-70b"),
            onProviderActive = { name, isFallback ->
                activeName = name
                usedFallback = isFallback
            },
        )
        val result = provider.complete(listOf(ChatMessage(role = Role.USER, content = "salom")))
        assertEquals("fallback-ok", result)
        assertEquals("Groq · llama-3.3-70b", activeName)
        assertTrue(usedFallback)
    }

    @Test
    fun `stream reports primary provider when primary succeeds`() = runBlocking {
        var activeName = ""
        var usedFallback = true
        val provider = FallbackAiProvider(
            providers = listOf(
                FakeProvider(shouldFail = false, reply = "primary-ok"),
                FakeProvider(shouldFail = false, reply = "fallback-ok"),
            ),
            providerNames = listOf("OpenRouter · gpt-4o-mini", "Groq · llama-3.3-70b"),
            onProviderActive = { name, isFallback ->
                activeName = name
                usedFallback = isFallback
            },
        )
        val chunks = provider.stream(listOf(ChatMessage(role = Role.USER, content = "salom"))).toList()
        assertEquals(listOf("primary-ok"), chunks)
        assertEquals("OpenRouter · gpt-4o-mini", activeName)
        assertFalse(usedFallback)
    }

    @Test
    fun `parseModelsResponse honors supported_parameters for tool calling`() {
        val raw = """
            {
              "data": [
                {
                  "id": "custom/tool-model",
                  "name": "Tool Model",
                  "supported_parameters": ["temperature", "tools"]
                },
                {
                  "id": "gpt-4o-mini-no-tools",
                  "name": "No Tools Model",
                  "supported_parameters": ["temperature", "max_tokens"]
                }
              ]
            }
        """.trimIndent()
        val caps = uz.assistent.data.ai.HttpProviderInspector.parseModelsResponse(
            raw = raw,
            config = uz.assistent.domain.model.AiConfig(
                baseUrl = "https://openrouter.ai/api/v1",
                apiKey = "sk-or-test-1234",
                model = "custom/tool-model",
            ),
        )
        val withTools = caps.models.first { it.id == "custom/tool-model" }
        val withoutTools = caps.models.first { it.id == "gpt-4o-mini-no-tools" }
        assertTrue(withTools.supportsToolCalling)
        assertFalse(withoutTools.supportsToolCalling)
        assertTrue(caps.toolCallingSupported)
    }
}
