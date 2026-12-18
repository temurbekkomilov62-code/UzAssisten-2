package uz.assistent.domain.repository

import kotlinx.coroutines.flow.Flow
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.ThemeStyle
import uz.assistent.domain.model.TokenUsageStats

interface SettingsRepository {
    val settings: Flow<AppSettings>
    val tokenUsage: Flow<TokenUsageStats>
    suspend fun setThemeStyle(value: ThemeStyle)
    suspend fun setDarkMode(value: DarkMode)
    suspend fun setLanguage(value: AppLanguage)
    suspend fun setAgentToolsEnabled(enabled: Boolean)
    suspend fun setWebSearchFallbackEnabled(enabled: Boolean)
    suspend fun setStreamAnimationsEnabled(enabled: Boolean)
    suspend fun setAppConnected(packageName: String, connected: Boolean)
    suspend fun setAutoRunAppActions(enabled: Boolean)
    suspend fun recordTokenUsage(promptTokens: Long, completionTokens: Long)
    suspend fun setTokenBudget(limit: Long)
    suspend fun resetTokenUsage()
}
