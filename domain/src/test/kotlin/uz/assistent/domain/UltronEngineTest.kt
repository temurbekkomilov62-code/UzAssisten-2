package uz.assistent.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.ai.ScreenNodeInfo
import uz.assistent.domain.ai.ScreenSnapshot
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.HighlightBounds
import uz.assistent.domain.ultron.UltronNodeGrounder
import uz.assistent.domain.ultron.UltronSafetyShield
import uz.assistent.domain.ultron.UltronScreenVerifier
import uz.assistent.domain.ultron.UltronTreePruner

class UltronEngineTest {

    private fun node(
        index: Int,
        label: String,
        className: String = "TextView",
        clickable: Boolean = false,
        editable: Boolean = false,
        scrollable: Boolean = false,
        focused: Boolean = false,
        viewId: String = "",
        bounds: HighlightBounds? = null,
    ) = ScreenNodeInfo(
        index = index,
        label = label,
        className = className,
        clickable = clickable,
        editable = editable,
        scrollable = scrollable,
        focused = focused,
        viewId = viewId,
        bounds = bounds,
    )

    @Test
    fun safetyShield_blocksBankAppAndSensitiveScreens() {
        val bankSnapshot = ScreenSnapshot(
            activePackage = "uz.dida.payme",
            nodes = listOf(node(0, "Asosiy")),
        )
        val bankRisk = UltronSafetyShield.inspect(bankSnapshot, BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES)
        assertTrue(bankRisk.isBlockedApp)
        assertTrue(bankRisk.requireHumanApproval)
        assertFalse(UltronSafetyShield.shouldAllowScreenshot(bankSnapshot, BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES))

        val otpSnapshot = ScreenSnapshot(
            activePackage = "org.telegram.messenger",
            nodes = listOf(node(0, "Tasdiqlash kodi: 123456")),
        )
        val otpRisk = UltronSafetyShield.inspect(otpSnapshot)
        assertFalse(otpRisk.isBlockedApp)
        assertTrue(otpRisk.isSensitiveScreen)
        assertTrue(otpRisk.matchedSignals.contains("otp_code"))
        assertFalse(UltronSafetyShield.shouldAllowScreenshot(otpSnapshot))

        val cardSnapshot = ScreenSnapshot(
            activePackage = "com.example.shop",
            nodes = listOf(node(0, "Karta: 8600 1234 5678 9012"), node(1, "CVV kiriting")),
        )
        val cardRisk = UltronSafetyShield.inspect(cardSnapshot)
        assertTrue(cardRisk.isSensitiveScreen)
        assertTrue(cardRisk.matchedSignals.contains("card_number_pattern"))
        assertTrue(cardRisk.matchedSignals.contains("card_secret"))

        val passwordNodeSnapshot = ScreenSnapshot(
            activePackage = "com.example.app",
            nodes = listOf(node(0, "Kiritish", className = "PasswordEditText", editable = true)),
        )
        assertTrue(UltronSafetyShield.inspect(passwordNodeSnapshot).matchedSignals.contains("password_node"))
    }

    @Test
    fun safetyShield_allowsNormalScreen() {
        val normal = ScreenSnapshot(
            activePackage = "com.android.settings",
            nodes = listOf(
                node(0, "Wi-Fi", clickable = true),
                node(1, "Bluetooth", clickable = true),
            ),
        )
        val risk = UltronSafetyShield.inspect(normal)
        assertFalse(risk.isBlockedApp)
        assertFalse(risk.isSensitiveScreen)
        assertFalse(risk.requireHumanApproval)
        assertTrue(UltronSafetyShield.shouldAllowScreenshot(normal))
    }

    @Test
    fun screenVerifier_detectsUnchangedPackageChangeAndContentChange() {
        val before = ScreenSnapshot(
            activePackage = "com.example.a",
            nodes = listOf(node(0, "Ochish", clickable = true)),
        )
        val same = before.copy(nodes = listOf(node(0, "Ochish", clickable = true)))
        val unchanged = UltronScreenVerifier.verifyActionEffect(before, same)
        assertFalse(unchanged.changed)
        assertFalse(unchanged.packageChanged)

        val contentChanged = before.copy(
            nodes = listOf(node(0, "Ochish", clickable = true), node(1, "Yuklandi")),
        )
        val vContent = UltronScreenVerifier.verifyActionEffect(before, contentChanged)
        assertTrue(vContent.changed)
        assertFalse(vContent.packageChanged)
        assertEquals(1, vContent.nodeCountDelta)

        val switched = ScreenSnapshot(
            activePackage = "com.example.b",
            nodes = listOf(node(0, "Tayyor")),
        )
        val vSwitch = UltronScreenVerifier.verifyActionEffect(before, switched, expectedPackage = "com.example.b")
        assertTrue(vSwitch.changed)
        assertTrue(vSwitch.packageChanged)
        assertTrue(vSwitch.summary.contains("com.example.b"))
    }

    @Test
    fun nodeGrounder_prefersIndexExactMatchAndClickableWithBounds() {
        val snap = ScreenSnapshot(
            activePackage = "com.example.app",
            nodes = listOf(
                node(0, "Saqlash haqida", clickable = false),
                node(1, "Saqlash", clickable = true, bounds = HighlightBounds(100, 200, 300, 280)),
                node(2, "Bekor qilish", clickable = true, viewId = "btn_cancel"),
            ),
        )

        val byIndex = UltronNodeGrounder.ground(snap, "#2")
        assertNotNull(byIndex)
        assertEquals("Bekor qilish", byIndex!!.node.label)
        assertEquals("exact_index", byIndex.matchReason)

        val byLabel = UltronNodeGrounder.ground(snap, "saqlash")
        assertNotNull(byLabel)
        assertEquals(1, byLabel!!.node.index)
        assertEquals(200, byLabel.centerX)
        assertEquals(240, byLabel.centerY)

        val byId = UltronNodeGrounder.ground(snap, "btn_cancel")
        assertNotNull(byId)
        assertEquals(2, byId!!.node.index)

        assertNull(UltronNodeGrounder.ground(snap, "mavjud_emas"))
        assertTrue(snap.toPromptText().contains("@(200,240)"))
    }

    @Test
    fun treePruner_deduplicatesStaticTextAndKeepsInteractiveIndices() {
        val snap = ScreenSnapshot(
            activePackage = "com.example.app",
            nodes = listOf(
                node(0, "Sarlavha"),
                node(1, "Sarlavha"),
                node(2, "Yuborish", clickable = true),
                node(3, "Yuborish", clickable = true),
                node(4, "Batafsil"),
            ),
        )

        val pruned = UltronTreePruner.prune(snap, maxNodes = 10)
        assertEquals(listOf(0, 2, 3, 4), pruned.nodes.map { it.index })

        val capped = UltronTreePruner.prune(snap, maxNodes = 2)
        assertEquals(2, capped.nodes.size)
    }
}
