package uz.assistent.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.ThemeStyle
import uz.assistent.domain.repository.SettingsRepository

private val Context.settingsStore by preferencesDataStore(name = "settings")

/** Sozlamalarni DataStore'da saqlaydi. Noma'lum qiymat bo'lsa, standart qiymat olinadi. */
@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : SettingsRepository {

    private object Keys {
        val theme = stringPreferencesKey("theme_style")
        val dark = stringPreferencesKey("dark_mode")
        val language = stringPreferencesKey("language")
        val agentTools = booleanPreferencesKey("agent_tools_enabled")
        val webFallback = booleanPreferencesKey("web_search_fallback_enabled")
        val streamAnimations = booleanPreferencesKey("stream_animations_enabled")
    }

    override val settings: Flow<AppSettings> = context.settingsStore.data.map { it.toSettings() }

    override suspend fun setThemeStyle(value: ThemeStyle) {
        context.settingsStore.edit { it[Keys.theme] = value.name }
    }

    override suspend fun setDarkMode(value: DarkMode) {
        context.settingsStore.edit { it[Keys.dark] = value.name }
    }

    override suspend fun setLanguage(value: AppLanguage) {
        context.settingsStore.edit { it[Keys.language] = value.name }
    }

    override suspend fun setAgentToolsEnabled(enabled: Boolean) {
        context.settingsStore.edit { it[Keys.agentTools] = enabled }
    }

    override suspend fun setWebSearchFallbackEnabled(enabled: Boolean) {
        context.settingsStore.edit { it[Keys.webFallback] = enabled }
    }

    override suspend fun setStreamAnimationsEnabled(enabled: Boolean) {
        context.settingsStore.edit { it[Keys.streamAnimations] = enabled }
    }

    private fun Preferences.toSettings() = AppSettings(
        themeStyle = enumOrDefault(this[Keys.theme], ThemeStyle.TEAL),
        darkMode = enumOrDefault(this[Keys.dark], DarkMode.SYSTEM),
        language = enumOrDefault(this[Keys.language], AppLanguage.SYSTEM),
        agentToolsEnabled = this[Keys.agentTools] ?: true,
        webSearchFallbackEnabled = this[Keys.webFallback] ?: true,
        streamAnimationsEnabled = this[Keys.streamAnimations] ?: true,
    )
}

internal inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default
