package uz.assistent.domain.repository

import kotlinx.coroutines.flow.Flow
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.ThemeStyle

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setThemeStyle(value: ThemeStyle)
    suspend fun setDarkMode(value: DarkMode)
    suspend fun setLanguage(value: AppLanguage)
    suspend fun setAgentToolsEnabled(enabled: Boolean)
    suspend fun setWebSearchFallbackEnabled(enabled: Boolean)
    suspend fun setStreamAnimationsEnabled(enabled: Boolean)
}
