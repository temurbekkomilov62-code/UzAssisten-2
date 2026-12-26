package uz.assistent.domain.repository

import kotlinx.coroutines.flow.Flow
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.ThemeStyle
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.UserAccountProfile

interface SettingsRepository {
    val settings: Flow<AppSettings>
    val tokenUsage: Flow<TokenUsageStats>
    val accountProfile: Flow<UserAccountProfile>
    suspend fun setThemeStyle(value: ThemeStyle)
    suspend fun setDarkMode(value: DarkMode)
    suspend fun setLanguage(value: AppLanguage)
    suspend fun setResponseLanguage(value: AppLanguage) = Unit
    suspend fun setAgentToolsEnabled(enabled: Boolean)
    suspend fun setWebSearchFallbackEnabled(enabled: Boolean)
    suspend fun setStreamAnimationsEnabled(enabled: Boolean)
    suspend fun setAutoSpeakReplies(enabled: Boolean) = Unit
    suspend fun setMultiAgentEnabled(enabled: Boolean) = Unit
    suspend fun setAppConnected(packageName: String, connected: Boolean)
    suspend fun setAutoRunAppActions(enabled: Boolean)
    suspend fun setWakeWordEnabled(enabled: Boolean)
    suspend fun setScreenIndicatorEnabled(enabled: Boolean) = Unit
    suspend fun setBlockedApp(packageName: String, blocked: Boolean)
    suspend fun resetBlockedApps()
    suspend fun saveAccountProfile(profile: UserAccountProfile)
    suspend fun recordTokenUsage(promptTokens: Long, completionTokens: Long)
    suspend fun setTokenBudget(limit: Long)
    suspend fun resetTokenUsage()
}
