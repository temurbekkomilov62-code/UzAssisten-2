package uz.assistent.domain.ai

import uz.assistent.domain.model.InstalledPhoneApp

interface PhoneAppsGateway {
    suspend fun listInstalledApps(): List<InstalledPhoneApp>
    suspend fun resolveApp(query: String): InstalledPhoneApp?
}
