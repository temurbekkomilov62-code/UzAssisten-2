package uz.assistent.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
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
import uz.assistent.domain.model.TokenUsageStats
import uz.assistent.domain.model.UserAccountProfile
import uz.assistent.domain.repository.SettingsRepository
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.tools.BlockedAppsRuntimeGuard
import uz.assistent.domain.tools.ScreenOverlayRuntimeGuard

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
        val responseLanguage = stringPreferencesKey("response_language")
        val agentTools = booleanPreferencesKey("agent_tools_enabled")
        val webFallback = booleanPreferencesKey("web_search_fallback_enabled")
        val streamAnimations = booleanPreferencesKey("stream_animations_enabled")
        val autoSpeakReplies = booleanPreferencesKey("auto_speak_replies")
        val multiAgentEnabled = booleanPreferencesKey("multi_agent_enabled")
        val connectedApps = stringSetPreferencesKey("connected_apps")
        val autoRunAppActions = booleanPreferencesKey("auto_run_app_actions")
        val wakeWordEnabled = booleanPreferencesKey("wake_word_enabled")
        val screenIndicatorEnabled = booleanPreferencesKey("screen_indicator_enabled")
        val blockedApps = stringSetPreferencesKey("blocked_apps")

        val promptTokens = longPreferencesKey("tok_prompt")
        val completionTokens = longPreferencesKey("tok_completion")
        val totalTokens = longPreferencesKey("tok_total")
        val requestCount = longPreferencesKey("tok_requests")
        val lastPromptTokens = longPreferencesKey("tok_last_prompt")
        val lastCompletionTokens = longPreferencesKey("tok_last_completion")
        val lastTotalTokens = longPreferencesKey("tok_last_total")
        val tokenBudget = longPreferencesKey("tok_budget")

        val profileName = stringPreferencesKey("profile_name")
        val profileEmail = stringPreferencesKey("profile_email")
        val profilePhone = stringPreferencesKey("profile_phone")
        val profileBio = stringPreferencesKey("profile_bio")
    }

    override val settings: Flow<AppSettings> = context.settingsStore.data.map { it.toSettings() }

    override val tokenUsage: Flow<TokenUsageStats> = context.settingsStore.data.map { it.toTokenUsage() }

    override val accountProfile: Flow<UserAccountProfile> = context.settingsStore.data.map { it.toAccountProfile() }

    override suspend fun setThemeStyle(value: ThemeStyle) {
        context.settingsStore.edit { it[Keys.theme] = value.name }
    }

    override suspend fun setDarkMode(value: DarkMode) {
        context.settingsStore.edit { it[Keys.dark] = value.name }
    }

    override suspend fun setLanguage(value: AppLanguage) {
        context.settingsStore.edit { it[Keys.language] = value.name }
    }

    override suspend fun setResponseLanguage(value: AppLanguage) {
        context.settingsStore.edit { it[Keys.responseLanguage] = value.name }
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

    override suspend fun setAutoSpeakReplies(enabled: Boolean) {
        context.settingsStore.edit { it[Keys.autoSpeakReplies] = enabled }
    }

    override suspend fun setMultiAgentEnabled(enabled: Boolean) {
        context.settingsStore.edit { it[Keys.multiAgentEnabled] = enabled }
    }

    override suspend fun setAppConnected(packageName: String, connected: Boolean) {
        val clean = packageName.trim()
        if (clean.isEmpty()) return
        context.settingsStore.edit { prefs ->
            val current = prefs[Keys.connectedApps].orEmpty().toMutableSet()
            if (connected) current.add(clean) else current.remove(clean)
            prefs[Keys.connectedApps] = current
        }
    }

    override suspend fun setAutoRunAppActions(enabled: Boolean) {
        context.settingsStore.edit { it[Keys.autoRunAppActions] = enabled }
    }

    override suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.settingsStore.edit { it[Keys.wakeWordEnabled] = enabled }
    }

    override suspend fun setScreenIndicatorEnabled(enabled: Boolean) {
        ScreenOverlayRuntimeGuard.enabled = enabled
        context.settingsStore.edit { it[Keys.screenIndicatorEnabled] = enabled }
    }

    override suspend fun setBlockedApp(packageName: String, blocked: Boolean) {
        val clean = packageName.trim()
        if (clean.isEmpty()) return
        context.settingsStore.edit { prefs ->
            val current = (prefs[Keys.blockedApps] ?: BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES).toMutableSet()
            if (blocked) {
                current.add(clean)
            } else {
                current.removeAll { it.equals(clean, ignoreCase = true) }
            }
            prefs[Keys.blockedApps] = current
            BlockedAppsRuntimeGuard.blockedPackages = current.toSet()
        }
    }

    override suspend fun resetBlockedApps() {
        context.settingsStore.edit { prefs ->
            prefs.remove(Keys.blockedApps)
            BlockedAppsRuntimeGuard.blockedPackages = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES
        }
    }

    override suspend fun saveAccountProfile(profile: UserAccountProfile) {
        context.settingsStore.edit { prefs ->
            prefs[Keys.profileName] = profile.displayName.trim()
            prefs[Keys.profileEmail] = profile.email.trim()
            prefs[Keys.profilePhone] = profile.phone.trim()
            prefs[Keys.profileBio] = profile.roleOrBio.trim()
        }
    }

    override suspend fun recordTokenUsage(promptTokens: Long, completionTokens: Long) {
        val safePrompt = promptTokens.coerceAtLeast(0L)
        val safeCompletion = completionTokens.coerceAtLeast(0L)
        val addedTotal = safePrompt + safeCompletion
        if (addedTotal <= 0L) return
        context.settingsStore.edit { prefs ->
            prefs[Keys.promptTokens] = (prefs[Keys.promptTokens] ?: 0L) + safePrompt
            prefs[Keys.completionTokens] = (prefs[Keys.completionTokens] ?: 0L) + safeCompletion
            prefs[Keys.totalTokens] = (prefs[Keys.totalTokens] ?: 0L) + addedTotal
            prefs[Keys.requestCount] = (prefs[Keys.requestCount] ?: 0L) + 1L
            prefs[Keys.lastPromptTokens] = safePrompt
            prefs[Keys.lastCompletionTokens] = safeCompletion
            prefs[Keys.lastTotalTokens] = addedTotal
        }
    }

    override suspend fun setTokenBudget(limit: Long) {
        context.settingsStore.edit { it[Keys.tokenBudget] = limit.coerceAtLeast(0L) }
    }

    override suspend fun resetTokenUsage() {
        context.settingsStore.edit { prefs ->
            prefs[Keys.promptTokens] = 0L
            prefs[Keys.completionTokens] = 0L
            prefs[Keys.totalTokens] = 0L
            prefs[Keys.requestCount] = 0L
            prefs[Keys.lastPromptTokens] = 0L
            prefs[Keys.lastCompletionTokens] = 0L
            prefs[Keys.lastTotalTokens] = 0L
        }
    }

    private fun Preferences.toSettings() = AppSettings(
        themeStyle = enumOrDefault(this[Keys.theme], ThemeStyle.MONO),
        darkMode = enumOrDefault(this[Keys.dark], DarkMode.DARK),
        language = enumOrDefault(this[Keys.language], AppLanguage.SYSTEM),
        responseLanguage = enumOrDefault(this[Keys.responseLanguage], AppLanguage.SYSTEM),
        agentToolsEnabled = this[Keys.agentTools] ?: true,
        webSearchFallbackEnabled = this[Keys.webFallback] ?: true,
        streamAnimationsEnabled = this[Keys.streamAnimations] ?: true,
        autoSpeakReplies = this[Keys.autoSpeakReplies] ?: false,
        multiAgentEnabled = this[Keys.multiAgentEnabled] ?: false,
        connectedApps = this[Keys.connectedApps].orEmpty(),
        autoRunAppActions = this[Keys.autoRunAppActions] ?: true,
        wakeWordEnabled = this[Keys.wakeWordEnabled] ?: false,
        blockedApps = (this[Keys.blockedApps] ?: BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES).also {
            BlockedAppsRuntimeGuard.blockedPackages = it
        },
        screenIndicatorEnabled = (this[Keys.screenIndicatorEnabled] ?: true).also {
            ScreenOverlayRuntimeGuard.enabled = it
        },
    )

    private fun Preferences.toTokenUsage() = TokenUsageStats(
        promptTokens = this[Keys.promptTokens] ?: 0L,
        completionTokens = this[Keys.completionTokens] ?: 0L,
        totalTokens = this[Keys.totalTokens] ?: 0L,
        requestCount = this[Keys.requestCount] ?: 0L,
        lastPromptTokens = this[Keys.lastPromptTokens] ?: 0L,
        lastCompletionTokens = this[Keys.lastCompletionTokens] ?: 0L,
        lastTotalTokens = this[Keys.lastTotalTokens] ?: 0L,
        tokenBudget = this[Keys.tokenBudget] ?: 0L,
    )

    private fun Preferences.toAccountProfile() = UserAccountProfile(
        displayName = this[Keys.profileName].orEmpty(),
        email = this[Keys.profileEmail].orEmpty(),
        phone = this[Keys.profilePhone].orEmpty(),
        roleOrBio = this[Keys.profileBio].orEmpty(),
    )
}

internal inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default
