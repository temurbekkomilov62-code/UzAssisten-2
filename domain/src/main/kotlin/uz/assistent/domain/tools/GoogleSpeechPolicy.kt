package uz.assistent.domain.tools

/**
 * Google SpeechRecognizer (STT) va Google TextToSpeech (TTS) uchun til va dvigatel tanlash qoidalari.
 * Sof Kotlin moduli: Android SDK bog'liqligisiz unit test qilinadi.
 */
object GoogleSpeechPolicy {
    const val PRIMARY_STT_LOCALE = "uz-UZ"
    const val FALLBACK_STT_LOCALE = "ru-RU"
    const val GOOGLE_TTS_ENGINE_PACKAGE = "com.google.android.tts"

    const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
    const val ERROR_LANGUAGE_UNAVAILABLE = 13

    val GOOGLE_RECOGNITION_PACKAGES: List<String> = listOf(
        "com.google.android.tts",
        "com.google.android.as",
        "com.google.android.googlequicksearchbox",
    )

    val TTS_LOCALE_PRIORITY: List<String> = listOf(
        "uz-UZ",
        "uz",
        "ru-RU",
        "ru",
        "tr-TR",
        "tr",
        "en-US",
        "en",
    )

    fun normalizeLocaleTag(tag: String): String =
        tag.trim().replace('_', '-')

    /**
     * SpeechRecognizer til tanish zaxira tartibi:
     * avval `uz-UZ`, qo'llab-quvvatlanmasa `ru-RU`, so'ng `null` (tizim/cloud zaxira).
     */
    fun nextSttLocale(
        currentLocale: String = PRIMARY_STT_LOCALE,
        attemptedLocales: Set<String> = emptySet(),
    ): String? {
        val attempted = attemptedLocales.map { normalizeLocaleTag(it).lowercase() }.toSet()
        val normalizedCurrent = normalizeLocaleTag(currentLocale)
        if (normalizedCurrent.isNotBlank() && normalizedCurrent.lowercase() !in attempted) {
            return normalizedCurrent
        }
        val candidates = listOf(PRIMARY_STT_LOCALE, FALLBACK_STT_LOCALE)
        return candidates.firstOrNull { it.lowercase() !in attempted }
    }

    /** Til mavjud emas / qo'llab-quvvatlanmaydi xatolarini aniqlaydi (ERROR_LANGUAGE_NOT_SUPPORTED / UNAVAILABLE). */
    fun isLanguageError(errorCode: Int): Boolean =
        errorCode == ERROR_LANGUAGE_NOT_SUPPORTED || errorCode == ERROR_LANGUAGE_UNAVAILABLE

    /** Google TTS dvigateli o'rnatilgan bo'lsa uni qaytaradi, aks holda `null` (tizim standarti). */
    fun preferredGoogleTtsEngine(installedEnginePackages: Collection<String>): String? =
        installedEnginePackages.firstOrNull {
            it.trim().equals(GOOGLE_TTS_ENGINE_PACKAGE, ignoreCase = true)
        }?.trim()

    /**
     * Mavjud TTS tillaridan eng mosini tanlaydi:
     * 1) `uz-UZ` yoki har qanday `uz-*`
     * 2) Eng yaqin til: `ru-RU`/`ru`, `tr-TR`/`tr`, `en-US`/`en`
     * 3) Topilmasa `null`
     */
    fun selectBestTtsLocale(availableTags: Collection<String>): String? {
        val normalized = availableTags
            .map { normalizeLocaleTag(it) }
            .filter { it.isNotBlank() }
        if (normalized.isEmpty()) return null

        // Exact match priority
        for (preferred in TTS_LOCALE_PRIORITY) {
            val exact = normalized.firstOrNull { it.equals(preferred, ignoreCase = true) }
            if (exact != null) return exact
            // Language prefix match (masalan: uz-Cyrl-UZ, uz-Latn-UZ, ru-KZ)
            val lang = preferred.substringBefore('-').lowercase()
            val prefixMatch = normalized.firstOrNull {
                val lower = it.lowercase()
                lower == lang || lower.startsWith("$lang-")
            }
            if (prefixMatch != null) return prefixMatch
        }
        return null
    }

    fun friendlySttErrorUz(errorCode: Int): String = when (errorCode) {
        1, 2 -> "Internet aloqasi yo'q." // ERROR_NETWORK_TIMEOUT, ERROR_NETWORK
        3 -> "Mikrofon xatosi. Qayta urinib ko'ring." // ERROR_AUDIO
        6, 7 -> "Ovoz eshitilmadi. Yana gapiring." // ERROR_SPEECH_TIMEOUT, ERROR_NO_MATCH
        8 -> "Mikrofon band. Bir soniyadan keyin urinib ko'ring." // ERROR_RECOGNIZER_BUSY
        9 -> "Ovoz buyrug'i uchun mikrofon ruxsati kerak." // ERROR_INSUFFICIENT_PERMISSIONS
        ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE ->
            "O'zbek tili ovoz tanishda mavjud emas, rus tiliga o'tilmoqda."
        else -> "Google ovoz tanish xizmati vaqtincha mavjud emas."
    }
}
