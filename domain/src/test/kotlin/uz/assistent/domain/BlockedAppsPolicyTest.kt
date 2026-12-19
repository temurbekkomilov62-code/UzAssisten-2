package uz.assistent.domain

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.ai.AgentTool
import uz.assistent.domain.ai.ToolResult
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.guardBlockedApps

class BlockedAppsPolicyTest {

    private class FakeTool(override val name: String) : AgentTool {
        override val description = "fake"
        override val parametersHint = "{}"
        var executedCount = 0

        override suspend fun execute(args: Map<String, String>): ToolResult {
            executedCount++
            return ToolResult(output = "OK:$name", displayInput = name, displayOutput = "OK")
        }
    }

    @Test
    fun `default bank and payment packages are blocked`() {
        val defaults = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES
        assertTrue(BlockedAppsPolicy.isBlockedPackage("air.com.ssdsoftwaresolutions.clickuz", defaults))
        assertTrue(BlockedAppsPolicy.isBlockedPackage("uz.dida.payme", defaults))
        assertTrue(BlockedAppsPolicy.isBlockedPackage("uz.uzum.bank", defaults))
        assertTrue(BlockedAppsPolicy.isBlockedPackage("uz.uzcard.mobile", defaults))
        assertTrue(BlockedAppsPolicy.isBlockedPackage("uz.humo.app", defaults))
        assertTrue(BlockedAppsPolicy.isBlockedPackage("uz.paynet.android", defaults))
        assertTrue(BlockedAppsPolicy.isBlockedPackage("uz.tbc.mobile", defaults))
    }

    @Test
    fun `normal apps are allowed`() {
        val defaults = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES
        assertFalse(BlockedAppsPolicy.isBlockedPackage("org.telegram.messenger", defaults))
        assertFalse(BlockedAppsPolicy.isBlockedPackage("com.google.android.youtube", defaults))
        assertFalse(BlockedAppsPolicy.isBlockedAppQuery("Telegram", "org.telegram.messenger", defaults))
    }

    @Test
    fun `removing default package unblocks both package and name query`() {
        val updated = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES - "uz.dida.payme"
        assertFalse(BlockedAppsPolicy.isBlockedPackage("uz.dida.payme", updated))
        assertFalse(BlockedAppsPolicy.isBlockedAppQuery("Payme", null, updated))
        assertFalse(BlockedAppsPolicy.isBlockedTapTarget("Payme", updated))
    }

    @Test
    fun `adding custom package blocks it`() {
        val updated = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES + "uz.custom.bankapp"
        assertTrue(BlockedAppsPolicy.isBlockedPackage("uz.custom.bankapp", updated))
        assertTrue(BlockedAppsPolicy.isBlockedAppQuery("uz.custom.bankapp", null, updated))
    }

    @Test
    fun `open_app guard blocks Payme and Click without invoking delegate`() = runTest {
        val fake = FakeTool("open_app")
        val guarded = fake.guardBlockedApps(
            blockedPackages = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
            resolvePackage = { query ->
                when (query.lowercase()) {
                    "click" -> "air.com.ssdsoftwaresolutions.clickuz"
                    "payme" -> "uz.dida.payme"
                    else -> null
                }
            },
            activePackageProvider = { null },
        )

        val resClick = guarded.execute(mapOf("app" to "Click"))
        assertEquals(BlockedAppsPolicy.BLOCKED_MESSAGE_UZ, resClick.output)
        assertEquals(BlockedAppsPolicy.ACTION_TYPE_BLOCKED, resClick.actionType)
        assertEquals(0, fake.executedCount)

        val resPayme = guarded.execute(mapOf("app" to "Payme"))
        assertEquals(BlockedAppsPolicy.BLOCKED_MESSAGE_UZ, resPayme.output)
        assertEquals(BlockedAppsPolicy.ACTION_TYPE_BLOCKED, resPayme.actionType)
        assertEquals(0, fake.executedCount)
    }

    @Test
    fun `open_app guard delegates when app is allowed`() = runTest {
        val fake = FakeTool("open_app")
        val guarded = fake.guardBlockedApps(
            blockedPackages = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
            resolvePackage = { "org.telegram.messenger" },
            activePackageProvider = { null },
        )

        val res = guarded.execute(mapOf("app" to "Telegram"))
        assertEquals("OK:open_app", res.output)
        assertEquals(1, fake.executedCount)
    }

    @Test
    fun `screen_navigate screen_tap and screen_type block when active app is blocked`() = runTest {
        val blocked = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES
        val tools = listOf("screen_navigate", "screen_tap", "screen_type")
        for (toolName in tools) {
            val fake = FakeTool(toolName)
            val guarded = fake.guardBlockedApps(
                blockedPackages = blocked,
                resolvePackage = { null },
                activePackageProvider = { "uz.dida.payme" },
            )
            val res = guarded.execute(mapOf("target" to "OK", "text" to "1000", "action" to "back"))
            assertEquals("Expected block for $toolName", BlockedAppsPolicy.BLOCKED_MESSAGE_UZ, res.output)
            assertEquals(BlockedAppsPolicy.ACTION_TYPE_BLOCKED, res.actionType)
            assertEquals(0, fake.executedCount)
        }
    }

    @Test
    fun `screen_tap blocks tapping blocked app icon label on home screen`() = runTest {
        val fake = FakeTool("screen_tap")
        val guarded = fake.guardBlockedApps(
            blockedPackages = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
            resolvePackage = { null },
            activePackageProvider = { "com.android.launcher3" },
        )

        val res = guarded.execute(mapOf("target" to "Payme"))
        assertEquals(BlockedAppsPolicy.BLOCKED_MESSAGE_UZ, res.output)
        assertEquals(BlockedAppsPolicy.ACTION_TYPE_BLOCKED, res.actionType)
        assertEquals(0, fake.executedCount)
    }

    @Test
    fun `screen tools delegate normally when foreground app is allowed`() = runTest {
        val fake = FakeTool("screen_type")
        val guarded = fake.guardBlockedApps(
            blockedPackages = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
            resolvePackage = { null },
            activePackageProvider = { "org.telegram.messenger" },
        )

        val res = guarded.execute(mapOf("text" to "Salom"))
        assertEquals("OK:screen_type", res.output)
        assertEquals(1, fake.executedCount)
    }

    @Test
    fun `run_app_action guard blocks resolved bank package`() = runTest {
        val fake = FakeTool("run_app_action")
        val guarded = fake.guardBlockedApps(
            blockedPackages = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
            resolvePackage = { "uz.uzum.bank" },
            activePackageProvider = { null },
        )

        val res = guarded.execute(mapOf("app" to "Uzum Bank", "action" to "open"))
        assertEquals(BlockedAppsPolicy.BLOCKED_MESSAGE_UZ, res.output)
        assertEquals(BlockedAppsPolicy.ACTION_TYPE_BLOCKED, res.actionType)
        assertEquals(0, fake.executedCount)
    }

    @Test
    fun `payment domains and subdomains are detected by isBlockedPaymentUrl`() {
        assertTrue(BlockedAppsPolicy.isBlockedPaymentUrl("https://click.uz/pay"))
        assertTrue(BlockedAppsPolicy.isBlockedPaymentUrl("https://my.payme.uz/checkout?id=1"))
        assertTrue(BlockedAppsPolicy.isBlockedPaymentUrl("http://www.uzumbank.uz"))
        assertTrue(BlockedAppsPolicy.isBlockedPaymentUrl("humocard.uz:443/transfer"))
        assertFalse(BlockedAppsPolicy.isBlockedPaymentUrl("https://example.com/news"))
        assertFalse(BlockedAppsPolicy.isBlockedPaymentUrl("https://notpayme.uz"))
        assertFalse(BlockedAppsPolicy.isBlockedPaymentUrl(""))
    }

    @Test
    fun `open_url and fetch_url guard blocks banking payment URLs and allows normal URLs`() = runTest {
        for (toolName in listOf("open_url", "fetch_url")) {
            val fake = FakeTool(toolName)
            val guarded = fake.guardBlockedApps(
                blockedPackages = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
                resolvePackage = { null },
                activePackageProvider = { null },
            )
            val blockedRes = guarded.execute(mapOf("url" to "https://checkout.payme.uz/123"))
            assertEquals("Expected block for $toolName", BlockedAppsPolicy.BLOCKED_MESSAGE_UZ, blockedRes.output)
            assertEquals(BlockedAppsPolicy.ACTION_TYPE_BLOCKED, blockedRes.actionType)
            assertEquals(0, fake.executedCount)

            val okRes = guarded.execute(mapOf("url" to "https://wikipedia.org/wiki/Tashkent"))
            assertEquals("OK:$toolName", okRes.output)
            assertEquals(1, fake.executedCount)
        }
    }

    @Test
    fun `run_app_action blocks browser target pointing to banking domain`() = runTest {
        val fake = FakeTool("run_app_action")
        val guarded = fake.guardBlockedApps(
            blockedPackages = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
            resolvePackage = { "com.android.chrome" },
            activePackageProvider = { null },
        )
        val res = guarded.execute(mapOf("app" to "Chrome", "action" to "open", "target" to "https://click.uz"))
        assertEquals(BlockedAppsPolicy.BLOCKED_MESSAGE_UZ, res.output)
        assertEquals(BlockedAppsPolicy.ACTION_TYPE_BLOCKED, res.actionType)
        assertEquals(0, fake.executedCount)
    }
}
