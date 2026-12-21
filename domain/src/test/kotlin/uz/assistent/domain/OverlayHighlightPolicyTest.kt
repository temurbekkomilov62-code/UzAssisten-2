package uz.assistent.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.HighlightBounds
import uz.assistent.domain.tools.HighlightTone
import uz.assistent.domain.tools.OverlayHighlightPolicy

class OverlayHighlightPolicyTest {

    @Test
    fun bounds_fromRawRejectsEmptyOrInvertedRects() {
        assertNull(HighlightBounds.fromRaw(10, 10, 10, 50))
        assertNull(HighlightBounds.fromRaw(10, 50, 50, 50))
        assertNull(HighlightBounds.fromRaw(80, 10, 20, 40))
        val valid = HighlightBounds.fromRaw(100, 200, 200, 300)
        assertNotNull(valid)
        assertEquals(100, valid!!.width)
        assertEquals(100, valid.height)
        assertEquals(150, valid.centerX)
        assertEquals(250, valid.centerY)
        assertTrue(valid.preferCircle)
    }

    @Test
    fun bounds_expandedAndClampedRespectsScreenEdgesAndShape() {
        val nearEdge = HighlightBounds(left = 2, top = 4, right = 300, bottom = 80)
        assertFalse(nearEdge.preferCircle) // Wide button -> rounded rect

        val clamped = nearEdge.expandedAndClamped(paddingPx = 12, screenWidth = 1080, screenHeight = 2400)
        assertEquals(0, clamped.left)
        assertEquals(0, clamped.top)
        assertEquals(312, clamped.right)
        assertEquals(92, clamped.bottom)

        val nearBottom = HighlightBounds(left = 400, top = 2320, right = 680, bottom = 2390)
        assertTrue(nearBottom.shouldPlaceLabelAbove(screenHeight = 2400, requiredLabelHeightPx = 100))
        assertFalse(clamped.shouldPlaceLabelAbove(screenHeight = 2400, requiredLabelHeightPx = 100))
    }

    @Test
    fun shouldShow_blocksOverlayOnBlockedAppsAndWhenDisabled() {
        val bounds = HighlightBounds(left = 100, top = 100, right = 220, bottom = 220)
        val blocked = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES

        // Normal app + enabled -> show
        assertTrue(
            OverlayHighlightPolicy.shouldShow(
                overlayEnabled = true,
                activePackage = "org.telegram.messenger",
                blockedPackages = blocked,
                bounds = bounds,
            ),
        )

        // Bank / payment apps -> never show
        assertFalse(
            OverlayHighlightPolicy.shouldShow(
                overlayEnabled = true,
                activePackage = "uz.dida.payme",
                blockedPackages = blocked,
                bounds = bounds,
            ),
        )
        assertFalse(
            OverlayHighlightPolicy.shouldShow(
                overlayEnabled = true,
                activePackage = "air.com.ssdsoftwaresolutions.clickuz",
                blockedPackages = blocked,
                bounds = bounds,
            ),
        )
        assertFalse(
            OverlayHighlightPolicy.shouldShow(
                overlayEnabled = true,
                activePackage = "uz.uzum.bank",
                blockedPackages = blocked,
                bounds = bounds,
            ),
        )

        // Disabled in settings -> never show
        assertFalse(
            OverlayHighlightPolicy.shouldShow(
                overlayEnabled = false,
                activePackage = "org.telegram.messenger",
                blockedPackages = blocked,
                bounds = bounds,
            ),
        )

        // Null / invalid bounds -> never show
        assertFalse(
            OverlayHighlightPolicy.shouldShow(
                overlayEnabled = true,
                activePackage = "org.telegram.messenger",
                blockedPackages = blocked,
                bounds = null,
            ),
        )
    }

    @Test
    fun resolveTone_returnsDangerousForRiskyButtonsAndNormalOtherwise() {
        assertEquals(HighlightTone.DANGEROUS, OverlayHighlightPolicy.resolveTone("Yuborish"))
        assertEquals(HighlightTone.DANGEROUS, OverlayHighlightPolicy.resolveTone("O'chirish"))
        assertEquals(HighlightTone.DANGEROUS, OverlayHighlightPolicy.resolveTone("To'lov"))
        assertEquals(HighlightTone.DANGEROUS, OverlayHighlightPolicy.resolveTone("Tasdiqlash"))
        assertEquals(HighlightTone.DANGEROUS, OverlayHighlightPolicy.resolveTone("Send"))
        assertEquals(HighlightTone.DANGEROUS, OverlayHighlightPolicy.resolveTone("Delete"))
        assertEquals(HighlightTone.DANGEROUS, OverlayHighlightPolicy.resolveTone("Confirm"))
        assertEquals(HighlightTone.DANGEROUS, OverlayHighlightPolicy.resolveTone("Qidirish", explicitDangerous = true))

        assertEquals(HighlightTone.NORMAL, OverlayHighlightPolicy.resolveTone("Qidirish"))
        assertEquals(HighlightTone.NORMAL, OverlayHighlightPolicy.resolveTone("Ochish"))
        assertEquals(HighlightTone.NORMAL, OverlayHighlightPolicy.resolveTone("Salom"))
    }

    @Test
    fun formatLabelAndDefaults_matchSpec() {
        assertEquals("Bosilmoqda: Yuborish", OverlayHighlightPolicy.formatLabel("Yuborish", HighlightTone.NORMAL))
        assertEquals("Tasdiq kerak: O'chirish", OverlayHighlightPolicy.formatLabel("O'chirish", HighlightTone.DANGEROUS))
        assertEquals(1_500L, OverlayHighlightPolicy.AUTO_HIDE_MS)
        assertEquals(300L, OverlayHighlightPolicy.PRE_TAP_DELAY_MS)
        assertTrue(AppSettings().screenIndicatorEnabled)
    }
}
