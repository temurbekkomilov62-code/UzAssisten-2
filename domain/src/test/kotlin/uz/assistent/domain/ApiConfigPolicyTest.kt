package uz.assistent.domain

import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.tools.ApiConfigPolicy
import uz.assistent.domain.tools.NetworkErrorKind

class ApiConfigPolicyTest {

    @Test
    fun `maskApiKey keeps only last four chars`() {
        assertEquals("", ApiConfigPolicy.maskApiKey(""))
        assertEquals("••••", ApiConfigPolicy.maskApiKey("abc123"))
        assertEquals("••••••••wxyz", ApiConfigPolicy.maskApiKey("sk-test-secret-1234-wxyz"))
    }

    @Test
    fun `sanitizeErrorMessage redacts api keys and bearer tokens`() {
        val raw = "Failed auth for Bearer eyJhbGciOiJIUzI1NiJ9.abc and sk-1234567890abcdef and gsk_abcdefgh12345678"
        val clean = ApiConfigPolicy.sanitizeErrorMessage(raw)
        assertFalse(clean.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(clean.contains("sk-1234567890abcdef"))
        assertFalse(clean.contains("gsk_abcdefgh12345678"))
        assertTrue(clean.contains("••••"))
        assertTrue(clean.contains("cdef"))
    }

    @Test
    fun `friendlyHttpError returns exact uzbek messages`() {
        assertEquals("API kalit noto'g'ri.", ApiConfigPolicy.friendlyHttpError(401))
        assertEquals("API kalit noto'g'ri.", ApiConfigPolicy.friendlyHttpError(403))
        assertEquals("API kalit noto'g'ri.", ApiConfigPolicy.friendlyHttpError(400, "API_KEY_INVALID: bad key"))
        assertEquals("Model topilmadi.", ApiConfigPolicy.friendlyHttpError(404))
        assertEquals("Balans yoki limit tugagan.", ApiConfigPolicy.friendlyHttpError(402))
        assertEquals("Balans yoki limit tugagan.", ApiConfigPolicy.friendlyHttpError(429))
        assertEquals("Balans yoki limit tugagan.", ApiConfigPolicy.friendlyHttpError(429, "RESOURCE_EXHAUSTED: quota exceeded"))
        assertEquals("Provayder serverida xato. Keyinroq urinib ko'ring.", ApiConfigPolicy.friendlyHttpError(500))
        assertEquals("Provayder serverida xato. Keyinroq urinib ko'ring.", ApiConfigPolicy.friendlyHttpError(503))
    }

    @Test
    fun `friendlyNetworkError maps timeout and offline`() {
        assertEquals(NetworkErrorKind.TIMEOUT, ApiConfigPolicy.classifyThrowable(SocketTimeoutException("timed out")))
        assertEquals("Javob kelmadi. Internetni tekshiring.", ApiConfigPolicy.friendlyNetworkError(NetworkErrorKind.TIMEOUT))

        assertEquals(NetworkErrorKind.NO_INTERNET, ApiConfigPolicy.classifyThrowable(UnknownHostException("Unable to resolve host")))
        assertEquals("Internet aloqasi yo'q.", ApiConfigPolicy.friendlyNetworkError(NetworkErrorKind.NO_INTERNET))
    }

    @Test
    fun `presets mark unverified providers honestly`() {
        assertTrue(ApiConfigPolicy.isVerifiedUrl("https://api.openai.com/v1"))
        assertTrue(ApiConfigPolicy.isVerifiedUrl("https://openrouter.ai/api/v1"))
        assertTrue(ApiConfigPolicy.isVerifiedUrl("https://api.inceptionlabs.ai/v1"))
        assertFalse(ApiConfigPolicy.isVerifiedUrl("https://api.apinex.bond/v1"))
        assertFalse(ApiConfigPolicy.isVerifiedUrl("https://api.atria.ai/v1"))
        assertFalse(ApiConfigPolicy.isVerifiedUrl("https://api.dal.ai/v1"))
    }

    @Test
    fun `supportsToolCalling accurately distinguishes models`() {
        assertTrue(ApiConfigPolicy.supportsToolCalling("gpt-4o-mini", "https://api.openai.com/v1"))
        assertTrue(ApiConfigPolicy.supportsToolCalling("gemini-2.5-flash", "https://generativelanguage.googleapis.com/v1beta/openai"))
        assertTrue(ApiConfigPolicy.supportsToolCalling("mercury-2", "https://api.inceptionlabs.ai/v1"))
        assertTrue(ApiConfigPolicy.supportsToolCalling("free/deepseek-v4-flash", "https://api.apinex.bond/v1"))
        assertFalse(ApiConfigPolicy.supportsToolCalling("sonar", "https://api.perplexity.ai"))
        assertFalse(ApiConfigPolicy.supportsToolCalling("whisper-1", "https://api.openai.com/v1"))
        assertEquals("Bu model amallarni bajara olmaydi.", ApiConfigPolicy.NO_TOOL_CALLING_WARNING)
    }

    @Test
    fun `supportsRealtimeVoice honestly reports false for http stack`() {
        assertFalse(ApiConfigPolicy.supportsRealtimeVoice("gpt-4o-mini", "https://api.openai.com/v1"))
    }

    @Test
    fun `resolveToolCalling prefers api reported flag and falls back to heuristic`() {
        assertTrue(ApiConfigPolicy.resolveToolCalling("custom-model-x", "https://openrouter.ai/api/v1", true))
        assertFalse(ApiConfigPolicy.resolveToolCalling("gpt-4o-mini", "https://openrouter.ai/api/v1", false))
        assertTrue(ApiConfigPolicy.resolveToolCalling("gpt-4o-mini", "https://api.openai.com/v1", null))
        assertFalse(ApiConfigPolicy.resolveToolCalling("sonar", "https://api.perplexity.ai/orchestrator/v1", null))
    }

    @Test
    fun `perplexity preset uses official orchestrator v1 base url`() {
        val perplexity = ApiConfigPolicy.Presets.first { it.name == "Perplexity" }
        assertEquals("https://api.perplexity.ai/orchestrator/v1", perplexity.baseUrl)
        assertTrue(perplexity.verified)
        assertFalse(perplexity.toolCallingSupported)
    }
}
