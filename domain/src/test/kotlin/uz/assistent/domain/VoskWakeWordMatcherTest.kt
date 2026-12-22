package uz.assistent.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.model.WakeWordConfig
import uz.assistent.domain.tools.MicOwner
import uz.assistent.domain.tools.VoskWakeWordMatcher
import uz.assistent.domain.tools.WakeWordMicQueue

class VoskWakeWordMatcherTest {

    @Test
    fun grammarJson_containsOnlyJarvisAndUnk() {
        assertEquals("""["jarvis", "[unk]"]""", VoskWakeWordMatcher.GRAMMAR_JSON)
    }

    @Test
    fun defaultConfig_usesVoskAsPrimaryEngine() {
        val cfg = WakeWordConfig()
        assertEquals(uz.assistent.domain.ai.WakeWordEngineType.VOSK, cfg.engineType)
        assertTrue(cfg.isConfigured)
        assertEquals(WakeWordConfig.DEFAULT_SENSITIVITY, cfg.sensitivity, 0.001f)
    }

    @Test
    fun matchesWakeWord_rejectsBlankUnkAndOtherWords() {
        assertFalse(VoskWakeWordMatcher.matchesWakeWord(null))
        assertFalse(VoskWakeWordMatcher.matchesWakeWord(""))
        assertFalse(VoskWakeWordMatcher.matchesWakeWord("""{"text": ""}"""))
        assertFalse(VoskWakeWordMatcher.matchesWakeWord("""{"text": "[unk]"}"""))
        assertFalse(VoskWakeWordMatcher.matchesWakeWord("""{"text": "salom dunyo"}"""))
        assertFalse(VoskWakeWordMatcher.matchesWakeWord("""{"text": "jarvisbek"}"""))
        assertFalse(VoskWakeWordMatcher.matchesWakeWord("""not valid json"""))
    }

    @Test
    fun matchesWakeWord_acceptsExactJarvisAndFiltersByConfidence() {
        val highConf = """{"result":[{"word":"jarvis","conf":0.92}],"text":"jarvis"}"""
        val midConf = """{"result":[{"word":"jarvis","conf":0.62}],"text":"jarvis"}"""
        val lowConf = """{"result":[{"word":"jarvis","conf":0.40}],"text":"jarvis"}"""

        // Low sensitivity (strict threshold ~0.90): only high confidence passes
        assertTrue(VoskWakeWordMatcher.matchesWakeWord(highConf, sensitivity = 0.1f))
        assertFalse(VoskWakeWordMatcher.matchesWakeWord(midConf, sensitivity = 0.1f))
        assertFalse(VoskWakeWordMatcher.matchesWakeWord(lowConf, sensitivity = 0.1f))

        // Default sensitivity (0.60, threshold ~0.59): mid & high pass, low rejected
        assertTrue(VoskWakeWordMatcher.matchesWakeWord(highConf, sensitivity = 0.6f))
        assertTrue(VoskWakeWordMatcher.matchesWakeWord(midConf, sensitivity = 0.6f))
        assertFalse(VoskWakeWordMatcher.matchesWakeWord(lowConf, sensitivity = 0.6f))

        // Max sensitivity (1.0, threshold 0.35): all pass
        assertTrue(VoskWakeWordMatcher.matchesWakeWord(lowConf, sensitivity = 1.0f))
    }

    @Test
    fun matchesWakeWord_gatesPartialResultsBySensitivity() {
        val partial = """{"partial":"jarvis"}"""
        assertFalse(VoskWakeWordMatcher.matchesWakeWord(partial, sensitivity = 0.5f, isPartial = true))
        assertFalse(VoskWakeWordMatcher.matchesWakeWord(partial, sensitivity = 0.6f, isPartial = true))
        assertTrue(VoskWakeWordMatcher.matchesWakeWord(partial, sensitivity = 0.7f, isPartial = true))
        assertTrue(VoskWakeWordMatcher.matchesWakeWord(partial, sensitivity = 0.9f, isPartial = true))
        assertFalse(VoskWakeWordMatcher.matchesWakeWord("""{"partial":"[unk]"}""", sensitivity = 0.9f, isPartial = true))
    }

    @Test
    fun minConfidence_decreasesMonotonicallyAsSensitivityIncreases() {
        val low = VoskWakeWordMatcher.minConfidenceForSensitivity(0.1f)
        val mid = VoskWakeWordMatcher.minConfidenceForSensitivity(0.6f)
        val high = VoskWakeWordMatcher.minConfidenceForSensitivity(1.0f)
        assertTrue(low > mid)
        assertTrue(mid > high)
    }

    @Test
    fun micQueue_enforcesSingleOwnerAcrossLoadingWakeWordAndVoiceCall() {
        val queue = WakeWordMicQueue()
        assertEquals(MicOwner.STOPPED, queue.currentOwner)

        assertTrue(queue.beginWakeWordLoading())
        assertEquals(MicOwner.LOADING, queue.currentOwner)
        assertTrue(queue.isWakeWordBusy)
        assertFalse(queue.isMicHeldByWakeWord)

        // VoiceCall interrupts model loading so wake word cannot grab mic later
        assertTrue(queue.acquireForVoiceCall())
        assertEquals(MicOwner.VOICE_CALL, queue.currentOwner)
        assertFalse(queue.markWakeWordListening())
        assertFalse(queue.beginWakeWordLoading())

        // Releasing call resumes wake word loading cleanly
        assertEquals(MicOwner.LOADING, queue.releaseVoiceCall(shouldResumeWakeWord = true))
        assertTrue(queue.markWakeWordListening())
        assertTrue(queue.isMicHeldByWakeWord)

        // Wake word detected -> voice call acquires mic -> exit with toggle off -> STOPPED
        assertTrue(queue.acquireForVoiceCall())
        assertFalse(queue.isMicHeldByWakeWord)
        assertEquals(MicOwner.STOPPED, queue.releaseVoiceCall(shouldResumeWakeWord = false))

        queue.stopAll()
        assertEquals(MicOwner.STOPPED, queue.currentOwner)
    }
}
