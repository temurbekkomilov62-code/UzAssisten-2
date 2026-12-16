package uz.assistent.domain.model

/** Ilova mavzusi uslubi. */
enum class ThemeStyle { TEAL, MONO, DYNAMIC }

/** Yorug'/qorong'i rejim. */
enum class DarkMode { SYSTEM, LIGHT, DARK }

/** Ilova tili. [tag] bo'sh bo'lsa, tizim tili ishlatiladi. */
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    UZ("uz"),
    RU("ru"),
    EN("en"),
}

/** Qidiruv rejimi (3.4-B bo'limi). */
enum class SearchMode { QUICK, PRO, DEEP }

data class AppSettings(
    val themeStyle: ThemeStyle = ThemeStyle.TEAL,
    val darkMode: DarkMode = DarkMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val agentToolsEnabled: Boolean = true,
    val webSearchFallbackEnabled: Boolean = true,
    val streamAnimationsEnabled: Boolean = true,
)
