package uz.assistent.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.model.PhoneAppActionKind
import uz.assistent.domain.model.ToolStep
import uz.assistent.domain.tools.DangerousActionPolicy

class DangerousActionPolicyTest {

    @Test
    fun `dangerous action types require confirmation`() {
        listOf("SMS", "CALL", "COMPOSE_EMAIL", "SETTINGS", "SHARE_TEXT", "DELETE", "PAYMENT").forEach { type ->
            val step = ToolStep(
                toolName = "test_tool",
                inputSummary = "test",
                outputSummary = "ok",
                actionType = type,
                actionPayload = "payload",
            )
            assertTrue("Expected $type to be dangerous", DangerousActionPolicy.isDangerous(step))
        }
    }

    @Test
    fun `safe action types do not require confirmation`() {
        assertFalse(
            DangerousActionPolicy.isDangerous(
                actionType = "WEB_SEARCH",
                actionPayload = "ob havo toshkent",
                toolName = "web_search",
                inputSummary = "ob havo",
            ),
        )
        assertFalse(
            DangerousActionPolicy.isDangerous(
                actionType = "OPEN_APP",
                actionPayload = "org.telegram.messenger",
                toolName = "open_app",
                inputSummary = "Telegram",
            ),
        )
    }

    @Test
    fun `app action payloads distinguish dangerous and safe kinds`() {
        listOf("sms", "call", "message", "email", "settings", "share").forEach { action ->
            assertTrue(
                "Expected APP_ACTION '$action' to be dangerous",
                DangerousActionPolicy.isDangerous(
                    actionType = "APP_ACTION",
                    actionPayload = """{"packageName":"com.example","action":"$action","target":"test"}""",
                ),
            )
        }
        listOf("open", "search", "navigate").forEach { action ->
            assertFalse(
                "Expected APP_ACTION '$action' to be safe",
                DangerousActionPolicy.isDangerous(
                    actionType = "APP_ACTION",
                    actionPayload = """{"packageName":"com.google.android.apps.maps","action":"$action","target":"Toshkent"}""",
                ),
            )
        }
    }

    @Test
    fun `open app settings is flagged as dangerous`() {
        assertTrue(
            DangerousActionPolicy.isDangerous(
                actionType = "OPEN_APP",
                actionPayload = "com.android.settings",
                toolName = "open_app",
                inputSummary = "Sozlamalar",
            ),
        )
    }

    @Test
    fun `app action kind helper classifies correctly`() {
        assertTrue(DangerousActionPolicy.isDangerousAppAction(PhoneAppActionKind.SMS))
        assertTrue(DangerousActionPolicy.isDangerousAppAction(PhoneAppActionKind.CALL))
        assertTrue(DangerousActionPolicy.isDangerousAppAction(PhoneAppActionKind.SETTINGS))
        assertFalse(DangerousActionPolicy.isDangerousAppAction(PhoneAppActionKind.OPEN))
        assertFalse(DangerousActionPolicy.isDangerousAppAction(PhoneAppActionKind.SEARCH))
    }

    @Test
    fun `screen tap and type guards block dangerous interactions`() {
        assertTrue(DangerousActionPolicy.isDangerousScreenTap("Yuborish"))
        assertTrue(DangerousActionPolicy.isDangerousScreenTap("Delete chat"))
        assertTrue(DangerousActionPolicy.isDangerousScreenTap("To'lash"))
        assertFalse(DangerousActionPolicy.isDangerousScreenTap("Qidirish"))

        assertTrue(DangerousActionPolicy.isDangerousScreenType("Xabar", submit = true))
        assertFalse(DangerousActionPolicy.isDangerousScreenType("Xabar", submit = false))
        assertFalse(DangerousActionPolicy.isDangerousScreenType("Search", submit = true))
    }

    @Test
    fun `explicit approval requires clear yes without negation`() {
        assertTrue(DangerousActionPolicy.isExplicitApproval("Ha"))
        assertTrue(DangerousActionPolicy.isExplicitApproval("ha, yubor"))
        assertTrue(DangerousActionPolicy.isExplicitApproval("Xo'p"))
        assertTrue(DangerousActionPolicy.isExplicitApproval("Yes, go ahead"))
        assertTrue(DangerousActionPolicy.isExplicitApproval("Да"))

        assertFalse(DangerousActionPolicy.isExplicitApproval("Yo'q"))
        assertFalse(DangerousActionPolicy.isExplicitApproval("Yo‘q, kerak emas"))
        assertFalse(DangerousActionPolicy.isExplicitApproval("ha, yo'q"))
        assertFalse(DangerousActionPolicy.isExplicitApproval("stop"))
        assertFalse(DangerousActionPolicy.isExplicitApproval(""))
        assertFalse(DangerousActionPolicy.isExplicitApproval("   "))
        assertFalse(DangerousActionPolicy.isExplicitApproval("keyinroq ko'ramiz"))
    }

    @Test
    fun `confirm prompt distinguishes calls from SMS and other actions`() {
        val callStep = ToolStep("make_call", "Ali", "Qo'ng'iroq", "CALL", """{"number":"+998901234567"}""")
        val smsStep = ToolStep("send_sms", "Ali", "Salom", "SMS", """{"number":"+998901234567","text":"Salom"}""")
        assertEquals(DangerousActionPolicy.CONFIRM_CALL_PROMPT_UZ, DangerousActionPolicy.confirmPromptFor(callStep))
        assertEquals(DangerousActionPolicy.CONFIRM_PROMPT_UZ, DangerousActionPolicy.confirmPromptFor(smsStep))
    }

    @Test
    fun `log redaction masks phone numbers and shortens SMS text`() {
        val rawPayload = """{"number":"+998901234567","name":"Ali","text":"Salom, ertaga soat 10 da ofisda uchrashamiz"}"""
        val redacted = DangerousActionPolicy.redactPayloadForLog(rawPayload)
        assertFalse(redacted.contains("901234567"))
        assertTrue(redacted.contains("+998***4567"))
        assertFalse(redacted.contains("ofisda uchrashamiz"))
        assertTrue(redacted.contains("belgi"))

        val rawSummary = "Ali (+998901234567)"
        val redactedSummary = DangerousActionPolicy.redactSummaryForLog(rawSummary)
        assertFalse(redactedSummary.contains("901234567"))
        assertTrue(redactedSummary.contains("+998***4567"))
    }

    @Test
    fun `centralized dangerousToolNames classifies dangerous and safe tools correctly`() {
        listOf(
            "send_sms",
            "make_call",
            "compose_email",
            "share_to_app",
            "send_message",
            "delete_file",
            "delete_memory",
            "clear_memory",
            "make_payment",
            "change_settings",
        ).forEach { toolName ->
            assertTrue("Expected $toolName in dangerousToolNames", toolName in DangerousActionPolicy.dangerousToolNames)
            assertTrue(
                "Expected tool $toolName to be dangerous",
                DangerousActionPolicy.isDangerous(actionType = "", actionPayload = "", toolName = toolName),
            )
        }

        listOf(
            "open_app",
            "screen_read",
            "get_time",
            "device_status",
            "set_timer",
            "set_alarm",
            "schedule_reminder",
            "media_control",
            "calculate",
            "web_search",
            "weather",
            "currency",
        ).forEach { safeTool ->
            assertFalse(
                "Expected tool $safeTool to be safe",
                DangerousActionPolicy.isDangerous(actionType = "", actionPayload = "", toolName = safeTool),
            )
        }
    }

    @Test
    fun `formatConfirmationPrompt produces short uzbek confirmation messages`() {
        val smsStep = ToolStep("send_sms", "Ali (+998901234567)", "Salom", "SMS", """{"name":"Ali","number":"+998901234567","text":"Salom"}""")
        assertEquals("Ali'ga SMS yuborilsinmi?", DangerousActionPolicy.formatConfirmationPrompt(smsStep))

        val callStep = ToolStep("make_call", "Ali (+998901234567)", "Qo'ng'iroq", "CALL", """{"name":"Ali","number":"+998901234567"}""")
        assertEquals("Ali'ga qo'ng'iroq qilinsinmi?", DangerousActionPolicy.formatConfirmationPrompt(callStep))

        val msgStep = ToolStep(
            "run_app_action",
            "Telegram • Ali",
            "Xabar",
            "APP_ACTION",
            """{"packageName":"org.telegram.messenger","appLabel":"Telegram","action":"message","target":"Ali","text":"Salom"}""",
        )
        assertEquals("Telegram'da Ali'ga xabar yuborilsinmi?", DangerousActionPolicy.formatConfirmationPrompt(msgStep))
    }
}

