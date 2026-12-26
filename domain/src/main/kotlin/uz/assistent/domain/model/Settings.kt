package uz.assistent.domain.model

import uz.assistent.domain.tools.BlockedAppsPolicy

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
    val themeStyle: ThemeStyle = ThemeStyle.MONO,
    val darkMode: DarkMode = DarkMode.DARK,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val responseLanguage: AppLanguage = AppLanguage.SYSTEM,
    val agentToolsEnabled: Boolean = true,
    val webSearchFallbackEnabled: Boolean = true,
    val streamAnimationsEnabled: Boolean = true,
    val autoSpeakReplies: Boolean = false,
    val multiAgentEnabled: Boolean = false,
    val connectedApps: Set<String> = emptySet(),
    val autoRunAppActions: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val blockedApps: Set<String> = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
    val screenIndicatorEnabled: Boolean = true,
)

data class TokenUsageStats(
    val promptTokens: Long = 0L,
    val completionTokens: Long = 0L,
    val totalTokens: Long = 0L,
    val requestCount: Long = 0L,
    val lastPromptTokens: Long = 0L,
    val lastCompletionTokens: Long = 0L,
    val lastTotalTokens: Long = 0L,
    val tokenBudget: Long = 0L,
) {
    val isBudgetExceeded: Boolean
        get() = tokenBudget > 0L && totalTokens >= tokenBudget
}

data class UserAccountProfile(
    val displayName: String = "",
    val email: String = "",
    val phone: String = "",
    val roleOrBio: String = "",
) {
    val isConfigured: Boolean
        get() = displayName.isNotBlank() || email.isNotBlank() || phone.isNotBlank() || roleOrBio.isNotBlank()

    fun toPromptSummary(): String = listOfNotNull(
        displayName.takeIf { it.isNotBlank() }?.let { "Ism: $it" },
        email.takeIf { it.isNotBlank() }?.let { "Email: $it" },
        phone.takeIf { it.isNotBlank() }?.let { "Telefon: $it" },
        roleOrBio.takeIf { it.isNotBlank() }?.let { "Soha/Izoh: $it" },
    ).joinToString(" | ")
}
