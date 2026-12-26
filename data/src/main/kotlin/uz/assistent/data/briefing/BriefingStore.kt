package uz.assistent.data.briefing

import android.content.Context
import android.content.SharedPreferences
import uz.assistent.domain.model.BriefingConfig

class BriefingStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun get(): BriefingConfig {
        return BriefingConfig(
            enabled = prefs.getBoolean("enabled", false),
            hour = prefs.getInt("hour", 8),
            minute = prefs.getInt("minute", 0),
            city = prefs.getString("city", "Tashkent").orEmpty().ifBlank { "Tashkent" },
            includeNews = prefs.getBoolean("includeNews", false),
            lastGeneratedDate = prefs.getString("lastGeneratedDate", "").orEmpty(),
            lastSummary = prefs.getString("lastSummary", "").orEmpty(),
            lastGeneratedAt = prefs.getLong("lastGeneratedAt", 0L),
        )
    }

    fun save(cfg: BriefingConfig) {
        prefs.edit()
            .putBoolean("enabled", cfg.enabled)
            .putInt("hour", cfg.hour)
            .putInt("minute", cfg.minute)
            .putString("city", cfg.city)
            .putBoolean("includeNews", cfg.includeNews)
            .putString("lastGeneratedDate", cfg.lastGeneratedDate)
            .putString("lastSummary", cfg.lastSummary)
            .putLong("lastGeneratedAt", cfg.lastGeneratedAt)
            .apply()
    }

    companion object {
        const val PREFS = "daily_briefing"
    }
}
