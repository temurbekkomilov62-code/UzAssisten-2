package uz.assistent.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.tools.GoogleSpeechPolicy

class GoogleSpeechPolicyTest {

    @Test
    fun `nextSttLocale falls back from uz-UZ to ru-RU then null`() {
        assertEquals(
            "uz-UZ",
            GoogleSpeechPolicy.nextSttLocale(currentLocale = "uz-UZ", attemptedLocales = emptySet()),
        )
        assertEquals(
            "ru-RU",
            GoogleSpeechPolicy.nextSttLocale(currentLocale = "uz-UZ", attemptedLocales = setOf("uz-UZ")),
        )
        assertNull(
            GoogleSpeechPolicy.nextSttLocale(currentLocale = "ru-RU", attemptedLocales = setOf("uz-UZ", "ru-RU")),
        )
    }

    @Test
    fun `isLanguageError matches only language unavailable and unsupported codes`() {
        assertTrue(GoogleSpeechPolicy.isLanguageError(GoogleSpeechPolicy.ERROR_LANGUAGE_NOT_SUPPORTED))
        assertTrue(GoogleSpeechPolicy.isLanguageError(GoogleSpeechPolicy.ERROR_LANGUAGE_UNAVAILABLE))
        assertFalse(GoogleSpeechPolicy.isLanguageError(7)) // ERROR_NO_MATCH
        assertFalse(GoogleSpeechPolicy.isLanguageError(9)) // ERROR_INSUFFICIENT_PERMISSIONS
    }

    @Test
    fun `preferredGoogleTtsEngine selects Google TTS when installed`() {
        assertEquals(
            GoogleSpeechPolicy.GOOGLE_TTS_ENGINE_PACKAGE,
            GoogleSpeechPolicy.preferredGoogleTtsEngine(listOf("com.samsung.SMT", "com.google.android.tts")),
        )
        assertNull(
            GoogleSpeechPolicy.preferredGoogleTtsEngine(listOf("com.samsung.SMT", "com.example.tts")),
        )
    }

    @Test
    fun `selectBestTtsLocale prefers Uzbek then closest fallback language`() {
        assertEquals(
            "uz-UZ",
            GoogleSpeechPolicy.selectBestTtsLocale(listOf("en-US", "ru-RU", "uz-UZ")),
        )
        assertEquals(
            "uz-Cyrl-UZ",
            GoogleSpeechPolicy.selectBestTtsLocale(listOf("en-US", "uz_Cyrl_UZ")),
        )
        assertEquals(
            "ru-RU",
            GoogleSpeechPolicy.selectBestTtsLocale(listOf("en-US", "fr-FR", "ru-RU")),
        )
        assertEquals(
            "tr-TR",
            GoogleSpeechPolicy.selectBestTtsLocale(listOf("en-US", "tr-TR")),
        )
        assertEquals(
            "en-US",
            GoogleSpeechPolicy.selectBestTtsLocale(listOf("ja-JP", "en-US")),
        )
        assertNull(
            GoogleSpeechPolicy.selectBestTtsLocale(listOf("ja-JP", "ko-KR")),
        )
    }

    @Test
    fun `friendlySttErrorUz returns clear uzbek messages`() {
        assertEquals("Internet aloqasi yo'q.", GoogleSpeechPolicy.friendlySttErrorUz(2))
        assertEquals("Ovoz eshitilmadi. Yana gapiring.", GoogleSpeechPolicy.friendlySttErrorUz(7))
        assertEquals("Ovoz buyrug'i uchun mikrofon ruxsati kerak.", GoogleSpeechPolicy.friendlySttErrorUz(9))
        assertTrue(GoogleSpeechPolicy.friendlySttErrorUz(12).contains("rus tiliga"))
    }
}
