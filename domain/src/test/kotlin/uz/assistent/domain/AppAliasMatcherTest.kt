package uz.assistent.domain

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.model.InstalledPhoneApp
import uz.assistent.domain.model.PhoneAppActionKind
import uz.assistent.domain.model.PhoneAppCategory
import uz.assistent.domain.tools.AppAliasMatcher
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.SmartOpenAppTool

class AppAliasMatcherTest {

    private val telegram = InstalledPhoneApp(
        packageName = "org.telegram.messenger",
        label = "Telegram",
        category = PhoneAppCategory.MESSAGING,
        supportedActions = listOf(PhoneAppActionKind.OPEN, PhoneAppActionKind.MESSAGE),
    )

    private val telegramX = InstalledPhoneApp(
        packageName = "org.thunderdog.challegram",
        label = "Telegram X",
        category = PhoneAppCategory.MESSAGING,
        supportedActions = listOf(PhoneAppActionKind.OPEN, PhoneAppActionKind.MESSAGE),
    )

    private val youtube = InstalledPhoneApp(
        packageName = "com.google.android.youtube",
        label = "YouTube",
        category = PhoneAppCategory.MEDIA,
        supportedActions = listOf(PhoneAppActionKind.OPEN, PhoneAppActionKind.SEARCH),
    )

    private val instagram = InstalledPhoneApp(
        packageName = "com.instagram.android",
        label = "Instagram",
        category = PhoneAppCategory.MESSAGING,
        supportedActions = listOf(PhoneAppActionKind.OPEN, PhoneAppActionKind.SHARE),
    )

    private class FakePhoneAppsGateway(private val apps: List<InstalledPhoneApp>) : PhoneAppsGateway {
        override suspend fun listInstalledApps(): List<InstalledPhoneApp> = apps
        override suspend fun resolveApp(query: String): InstalledPhoneApp? =
            AppAliasMatcher.findCandidates(apps, query).firstOrNull()?.first
    }

    @Test
    fun `fuzzy search matches typos and spaced names for Telegram`() {
        val apps = listOf(telegram, youtube, instagram)
        assertEquals(telegram, AppAliasMatcher.findCandidates(apps, "telegramm").firstOrNull()?.first)
        assertEquals(telegram, AppAliasMatcher.findCandidates(apps, "tele gram").firstOrNull()?.first)
        assertEquals(telegram, AppAliasMatcher.findCandidates(apps, "телеграм").firstOrNull()?.first)
        assertEquals(telegram, AppAliasMatcher.findCandidates(apps, "tg").firstOrNull()?.first)
    }

    @Test
    fun `fuzzy search matches Uzbek Russian and English aliases for YouTube and Instagram`() {
        val apps = listOf(telegram, youtube, instagram)
        assertEquals(youtube, AppAliasMatcher.findCandidates(apps, "youtub").firstOrNull()?.first)
        assertEquals(youtube, AppAliasMatcher.findCandidates(apps, "Ютуб").firstOrNull()?.first)
        assertEquals(youtube, AppAliasMatcher.findCandidates(apps, "ютьюб").firstOrNull()?.first)
        assertEquals(instagram, AppAliasMatcher.findCandidates(apps, "insta").firstOrNull()?.first)
        assertEquals(instagram, AppAliasMatcher.findCandidates(apps, "инста").firstOrNull()?.first)
    }

    @Test
    fun `multiple matching apps are flagged as ambiguous`() = runTest {
        val gateway = FakePhoneAppsGateway(listOf(telegram, telegramX))
        val tool = SmartOpenAppTool(gateway)
        val res = tool.execute(mapOf("app" to "tele"))
        assertEquals("", res.actionType)
        assertTrue(res.output.contains("bir nechta ilova", ignoreCase = true))
        assertTrue(res.output.contains("Telegram"))
        assertTrue(res.output.contains("Telegram X"))
    }

    @Test
    fun `uninstalled app suggests Play Market without launching`() = runTest {
        val gateway = FakePhoneAppsGateway(listOf(telegram))
        val tool = SmartOpenAppTool(gateway)
        val res = tool.execute(mapOf("app" to "WhatsApp"))
        assertEquals("", res.actionType)
        assertTrue(res.output.contains("o'rnatilmagan", ignoreCase = true))
        assertTrue(res.output.contains("play.google.com/store"))
    }

    @Test
    fun `SmartOpenAppTool blocks bank apps before opening`() = runTest {
        val gateway = FakePhoneAppsGateway(listOf(telegram))
        val tool = SmartOpenAppTool(gateway, BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES)
        val res = tool.execute(mapOf("app" to "Payme"))
        assertEquals(BlockedAppsPolicy.BLOCKED_MESSAGE_UZ, res.output)
        assertEquals(BlockedAppsPolicy.ACTION_TYPE_BLOCKED, res.actionType)
    }

    @Test
    fun `SmartOpenAppTool opens single matching app cleanly`() = runTest {
        val gateway = FakePhoneAppsGateway(listOf(telegram, youtube))
        val tool = SmartOpenAppTool(gateway)
        val res = tool.execute(mapOf("app" to "telegramm"))
        assertEquals("OPEN_APP", res.actionType)
        assertEquals("org.telegram.messenger", res.actionPayload)
        assertFalse(res.output.isBlank())
    }
}
