package uz.assistent.domain

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.ai.ContactMatch
import uz.assistent.domain.ai.ContactSearchResult
import uz.assistent.domain.ai.ContactsGateway
import uz.assistent.domain.tools.DangerousActionPolicy
import uz.assistent.domain.tools.MakeCallTool
import uz.assistent.domain.tools.SearchContactsTool
import uz.assistent.domain.tools.SendSmsTool

class PhoneToolsTest {

    private class FakeContactsGateway(
        private val permitted: Boolean = true,
        private val result: ContactSearchResult = ContactSearchResult.Found(emptyList()),
    ) : ContactsGateway {
        override fun hasReadPermission(): Boolean = permitted
        override suspend fun searchByName(query: String): ContactSearchResult = result
    }

    @Test
    fun `search_contacts returns Uzbek message when permission denied`() = runTest {
        val tool = SearchContactsTool(FakeContactsGateway(permitted = false))
        val res = tool.execute(mapOf("name" to "Ali"))
        assertTrue(res.output.contains("ruxsat", ignoreCase = true))
        assertEquals("", res.actionType)
    }

    @Test
    fun `search_contacts returns single match cleanly`() = runTest {
        val tool = SearchContactsTool(
            FakeContactsGateway(
                result = ContactSearchResult.Found(
                    listOf(ContactMatch("Ali Valiyev", "+998901234567")),
                ),
            ),
        )
        val res = tool.execute(mapOf("name" to "Ali"))
        assertTrue(res.output.contains("Ali Valiyev"))
        assertFalse(res.displayOutput.contains("901234567"))
    }

    @Test
    fun `search_contacts asks user to clarify when multiple matches found`() = runTest {
        val tool = SearchContactsTool(
            FakeContactsGateway(
                result = ContactSearchResult.Found(
                    listOf(
                        ContactMatch("Ali Karimov", "+998901112233"),
                        ContactMatch("Ali Valiyev", "+998904445566"),
                    ),
                ),
            ),
        )
        val res = tool.execute(mapOf("name" to "Ali"))
        assertTrue(res.output.contains("bir nechta"))
        assertTrue(res.output.contains("Ali Karimov"))
        assertTrue(res.output.contains("Ali Valiyev"))
        assertTrue(res.output.contains("qaysi biri"))
    }

    @Test
    fun `send_sms prepares dangerous SMS draft with single contact`() = runTest {
        val tool = SendSmsTool(
            FakeContactsGateway(
                result = ContactSearchResult.Found(
                    listOf(ContactMatch("Ona", "+998909876543")),
                ),
            ),
        )
        val res = tool.execute(mapOf("to" to "Ona", "text" to "Salom, kechroq qaytaman"))
        assertEquals("SMS", res.actionType)
        assertTrue(res.output.contains(DangerousActionPolicy.CONFIRM_PROMPT_UZ))
        assertTrue(res.actionPayload.contains("+998909876543"))
        assertTrue(DangerousActionPolicy.isDangerous("SMS", res.actionPayload, tool.name, res.displayInput))
    }

    @Test
    fun `send_sms asks user when multiple contacts match and does not emit SMS action`() = runTest {
        val tool = SendSmsTool(
            FakeContactsGateway(
                result = ContactSearchResult.Found(
                    listOf(
                        ContactMatch("Akmal Ish", "+998901111111"),
                        ContactMatch("Akmal Uy", "+998902222222"),
                    ),
                ),
            ),
        )
        val res = tool.execute(mapOf("to" to "Akmal", "text" to "Salom"))
        assertEquals("", res.actionType)
        assertTrue(res.output.contains("qaysi biri"))
    }

    @Test
    fun `send_sms rejects blank text`() = runTest {
        val tool = SendSmsTool(FakeContactsGateway())
        val res = tool.execute(mapOf("to" to "+998901234567", "text" to "   "))
        assertEquals("", res.actionType)
        assertTrue(res.output.contains("bo'sh"))
    }

    @Test
    fun `send_sms handles permission denied gracefully for name lookup`() = runTest {
        val tool = SendSmsTool(FakeContactsGateway(permitted = false))
        val res = tool.execute(mapOf("to" to "Ali", "text" to "Salom"))
        assertEquals("", res.actionType)
        assertTrue(res.output.contains("ruxsat", ignoreCase = true))
    }

    @Test
    fun `make_call prepares dangerous CALL action for direct phone number`() = runTest {
        val tool = MakeCallTool(FakeContactsGateway(permitted = false))
        val res = tool.execute(mapOf("to" to "+998901234567"))
        assertEquals("CALL", res.actionType)
        assertTrue(res.output.contains(DangerousActionPolicy.CONFIRM_CALL_PROMPT_UZ))
        assertTrue(DangerousActionPolicy.isDangerous("CALL", res.actionPayload, tool.name, res.displayInput))
    }

    @Test
    fun `make_call asks user to clarify when multiple contacts match`() = runTest {
        val tool = MakeCallTool(
            FakeContactsGateway(
                result = ContactSearchResult.Found(
                    listOf(
                        ContactMatch("Bobur A", "+998901000001"),
                        ContactMatch("Bobur B", "+998901000002"),
                    ),
                ),
            ),
        )
        val res = tool.execute(mapOf("to" to "Bobur"))
        assertEquals("", res.actionType)
        assertTrue(res.output.contains("qaysi biri"))
    }
}
