package uz.assistent.data.tools

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow
import uz.assistent.domain.ai.ScreenAgentBridge
import uz.assistent.domain.ai.ScreenAgentController
import uz.assistent.domain.ai.ScreenSnapshot

@Singleton
class AndroidScreenAgentController @Inject constructor(
    @ApplicationContext private val context: Context,
) : ScreenAgentController {

    override val isActive: StateFlow<Boolean> = ScreenAgentBridge.connected

    override fun isEnabled(): Boolean {
        if (ScreenAgentBridge.current() != null) return true
        return runCatching {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
            val expected = ComponentName(context.packageName, "uz.assistent.app.accessibility.UzScreenAgentService")
                .flattenToString()
            enabled.split(':').any { it.equals(expected, ignoreCase = true) }
        }.getOrDefault(false)
    }

    override fun readScreen(): ScreenSnapshot? = ScreenAgentBridge.current()?.readScreen()

    override fun highlightTarget(query: String, dangerous: Boolean): Boolean =
        ScreenAgentBridge.current()?.highlightTarget(query, dangerous) ?: false

    override fun hideHighlight() {
        ScreenAgentBridge.current()?.hideHighlight()
    }

    override fun tap(query: String): Boolean = ScreenAgentBridge.current()?.tap(query) ?: false

    override fun typeText(text: String, targetFieldQuery: String, submitAfter: Boolean): Boolean =
        ScreenAgentBridge.current()?.typeText(text, targetFieldQuery, submitAfter) ?: false

    override fun scroll(forward: Boolean): Boolean =
        ScreenAgentBridge.current()?.scroll(forward) ?: false

    override fun pressBack(): Boolean = ScreenAgentBridge.current()?.pressBack() ?: false

    override fun pressHome(): Boolean = ScreenAgentBridge.current()?.pressHome() ?: false

    override suspend fun captureScreenshot(): uz.assistent.domain.model.Attachment? =
        ScreenAgentBridge.current()?.captureScreenshot()
}
