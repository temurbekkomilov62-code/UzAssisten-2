package uz.assistent.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.ai.ScreenNodeInfo
import uz.assistent.domain.ai.ScreenSnapshot
import uz.assistent.domain.core.EventBus
import uz.assistent.domain.core.JarvisEventType
import uz.assistent.domain.skydive.AnnotationStyle
import uz.assistent.domain.skydive.SkydiveActionKind
import uz.assistent.domain.skydive.SkydiveMode
import uz.assistent.domain.skydive.SkydiveReflexEngine
import uz.assistent.domain.skydive.SkydiveSessionCoordinator
import uz.assistent.domain.skydive.SkydiveTakeoverGuard
import uz.assistent.domain.skydive.SkydiveVisionGate
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.HighlightBounds

class SkydiveEngineTest {

    private fun sampleScreen(pkg: String = "com.android.settings") = ScreenSnapshot(
        activePackage = pkg,
        nodes = listOf(
            ScreenNodeInfo(
                index = 0,
                label = "Tungi rejim",
                className = "Switch",
                clickable = true,
                editable = false,
                scrollable = false,
                focused = false,
                viewId = "dark_mode_toggle",
                bounds = HighlightBounds(120, 300, 960, 420),
            ),
            ScreenNodeInfo(
                index = 1,
                label = "Wi-Fi",
                className = "TextView",
                clickable = true,
                editable = false,
                scrollable = false,
                focused = false,
                viewId = "wifi_row",
                bounds = HighlightBounds(120, 460, 960, 560),
            ),
        ),
    )

    @Test
    fun takeoverGuard_ignoresAgentActionsAndStopsOnUserTouchOrVoice() {
        var now = 1_000L
        val bus = EventBus()
        val events = mutableListOf<String>()
        bus.subscribe(JarvisEventType.CUSTOM) { ev ->
            events += ev.payload["event"].orEmpty()
        }
        val guard = SkydiveTakeoverGuard(
            eventBus = bus,
            agentGraceWindowMs = 500L,
            clockMs = { now },
        )

        guard.beginAgentAction()
        assertFalse(guard.onUserInteraction("agent_own_click"))
        guard.endAgentAction()
        now += 300L
        assertFalse(guard.onUserInteraction("still_in_grace"))

        now += 400L
        assertTrue(guard.onUserInteraction("user_screen_touch"))
        assertTrue(guard.takeoverActive.value)
        assertEquals("user_screen_touch", guard.lastInterruptReason.value)
        assertEquals(1L, guard.currentEpoch())

        guard.resumeControl()
        assertFalse(guard.takeoverActive.value)

        assertFalse(guard.onVoiceBargeIn("salom qandaysan"))
        assertTrue(guard.onVoiceBargeIn("to'xta!"))
        assertTrue(guard.takeoverActive.value)
        assertEquals("voice_barge_in", guard.lastInterruptReason.value)
        assertTrue(events.contains("takeover_triggered"))
        assertTrue(events.contains("control_resumed"))
    }

    @Test
    fun reflexEngine_handlesNavigationModesAndWhereIsAnnotation() {
        val screen = sampleScreen()

        val stop = SkydiveReflexEngine.evaluate("stop")
        assertNotNull(stop)
        assertEquals(SkydiveActionKind.STOP_TAKEOVER, stop!!.action)

        val back = SkydiveReflexEngine.evaluate("Ortga")
        assertEquals(SkydiveActionKind.BACK, back?.action)

        val down = SkydiveReflexEngine.evaluate("pastga aylantir")
        assertEquals(SkydiveActionKind.SCROLL, down?.action)
        assertTrue(down!!.scrollForward)

        val up = SkydiveReflexEngine.evaluate("вверх")
        assertEquals(SkydiveActionKind.SCROLL, up?.action)
        assertFalse(up!!.scrollForward)

        val modeSwitch = SkydiveReflexEngine.evaluate("faqat kuzat")
        assertEquals(SkydiveMode.OBSERVE_ONLY, modeSwitch?.newMode)

        val whereUz = SkydiveReflexEngine.evaluate("Tungi rejim qayerda?", screen)
        assertNotNull(whereUz)
        assertEquals(SkydiveActionKind.ANNOTATE, whereUz!!.action)
        assertNotNull(whereUz.annotation)
        assertEquals(AnnotationStyle.POINTER_ARROW, whereUz.annotation!!.style)
        assertEquals("Tungi rejim", whereUz.annotation!!.label)

        val whereEn = SkydiveReflexEngine.evaluate("where is Wi-Fi?", screen)
        assertNotNull(whereEn?.annotation)

        assertNull(SkydiveReflexEngine.evaluate("Bugun Toshkentda ob-havo qanday?"))
    }

    @Test
    fun sessionCoordinator_defaultsToReadOnlyAndSuggestsAnnotationsInsteadOfTapping() {
        val bus = EventBus()
        val coordinator = SkydiveSessionCoordinator(eventBus = bus)
        val screen = sampleScreen()

        assertEquals(SkydiveMode.OBSERVE_ONLY, coordinator.mode.value)

        val tapDecision = coordinator.evaluateAction(
            kind = SkydiveActionKind.TAP,
            snapshot = screen,
            targetQuery = "Tungi rejim",
        )
        assertFalse(tapDecision.allowed)
        assertTrue(tapDecision.executedAsAnnotation)
        assertNotNull(tapDecision.suggestedAnnotation)

        val readDecision = coordinator.evaluateAction(SkydiveActionKind.READ_SCREEN, screen)
        assertTrue(readDecision.allowed)

        coordinator.setMode(SkydiveMode.AUTOPILOT)
        val autopilotTap = coordinator.evaluateAction(SkydiveActionKind.TAP, screen, "Tungi rejim")
        assertTrue(autopilotTap.allowed)

        coordinator.takeoverGuard.triggerTakeover("user_screen_touch")
        val blockedByTakeover = coordinator.evaluateAction(SkydiveActionKind.TAP, screen, "Tungi rejim")
        assertFalse(blockedByTakeover.allowed)
    }

    @Test
    fun sessionCoordinator_buildsNumberedStepGuideAndBlocksSensitiveApps() {
        val coordinator = SkydiveSessionCoordinator(initialMode = SkydiveMode.ANNOTATE_GUIDE)
        val screen = sampleScreen()

        val steps = coordinator.buildGuideAnnotations(
            snapshot = screen,
            stepTargets = listOf(
                "Wi-Fi" to "1-qadam: Wi-Fi",
                "Tungi rejim" to "2-qadam: Tungi rejim",
            ),
        )
        assertEquals(2, steps.size)
        assertEquals(1, steps[0].stepNumber)
        assertEquals(2, steps[1].stepNumber)
        assertEquals(AnnotationStyle.STEP_BADGE, steps[0].style)

        val bankScreen = sampleScreen(pkg = "uz.dida.payme")
        coordinator.setMode(SkydiveMode.AUTOPILOT)
        val bankDecision = coordinator.evaluateAction(
            kind = SkydiveActionKind.TAP,
            snapshot = bankScreen,
            targetQuery = "Wi-Fi",
            blockedPackages = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
        )
        assertFalse(bankDecision.allowed)
    }

    @Test
    fun visionGate_throttlesUnchangedFramesAndBlocksOtpScreens() {
        val s1 = sampleScreen()
        val s2 = s1.copy(
            nodes = s1.nodes + ScreenNodeInfo(
                index = 2,
                label = "Yangi xabar",
                className = "TextView",
                clickable = false,
                editable = false,
                scrollable = false,
                focused = false,
            ),
        )
        val otp = ScreenSnapshot(
            activePackage = "org.telegram.messenger",
            nodes = listOf(
                ScreenNodeInfo(0, "SMS kod: 492817", "TextView", false, false, false, false),
            ),
        )

        assertTrue(SkydiveVisionGate.shouldSendFrame(null, s1, 0L, 1_000L))
        assertFalse(SkydiveVisionGate.shouldSendFrame(s1, s2, 1_000L, 1_500L, minIntervalMs = 1_200L))
        assertFalse(SkydiveVisionGate.shouldSendFrame(s1, s1, 1_000L, 5_000L, minIntervalMs = 1_200L))
        assertTrue(SkydiveVisionGate.shouldSendFrame(s1, s2, 1_000L, 5_000L, minIntervalMs = 1_200L))
        assertFalse(SkydiveVisionGate.shouldSendFrame(s1, otp, 1_000L, 5_000L, minIntervalMs = 1_200L))
    }
}
