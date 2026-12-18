package uz.assistent.data.tools

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import uz.assistent.domain.ai.PhoneAppsGateway
import uz.assistent.domain.model.InstalledPhoneApp
import uz.assistent.domain.model.PhoneAppCatalog
import uz.assistent.domain.repository.SettingsRepository

@Singleton
class AndroidPhoneAppsGateway @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
) : PhoneAppsGateway {

    override suspend fun listInstalledApps(): List<InstalledPhoneApp> = withContext(Dispatchers.IO) {
        val connectedSet = runCatching { settingsRepository.settings.first().connectedApps }.getOrDefault(emptySet())
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())

        val byPkg = LinkedHashMap<String, InstalledPhoneApp>()
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || byPkg.containsKey(pkg)) continue
            val label = runCatching { info.loadLabel(pm).toString().trim() }
                .getOrDefault("")
                .ifBlank { pkg.substringAfterLast('.') }
            val (category, actions) = PhoneAppCatalog.classify(pkg, label)
            byPkg[pkg] = InstalledPhoneApp(
                packageName = pkg,
                label = label,
                category = category,
                supportedActions = actions,
                isConnected = pkg in connectedSet,
            )
        }

        byPkg.values.sortedWith(
            compareByDescending<InstalledPhoneApp> { it.isConnected }
                .thenByDescending { it.supportedActions.size }
                .thenBy { it.label.lowercase() },
        )
    }

    override suspend fun resolveApp(query: String): InstalledPhoneApp? {
        val clean = query.trim()
        if (clean.isEmpty()) return null
        val apps = listInstalledApps()
        return apps
            .map { app -> app to PhoneAppCatalog.matchScore(app, clean) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first
    }
}
