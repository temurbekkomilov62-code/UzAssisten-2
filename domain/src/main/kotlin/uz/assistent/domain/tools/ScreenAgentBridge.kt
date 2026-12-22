package uz.assistent.domain.tools

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.assistent.domain.model.Attachment

data class ScreenUiElement(
    val text: String,
    val hint: String = "",
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val scrollable: Boolean = false,
)

data class ScreenSnapshot(
    val packageName: String = "",
    val summary: String = "",
    val elements: List<ScreenUiElement> = emptyList(),
    val updatedAt: Long = 0L,
)

interface ScreenAgentDriver {
    suspend fun readScreen(): ScreenSnapshot
    suspend fun captureScreenshot(): Attachment?
    suspend fun tap(query: String): Result<String>
    suspend fun inputText(target: String?, text: String): Result<String>
    suspend fun scroll(direction: String): Result<String>
    suspend fun navigate(action: String): Result<String>
}

/**
 * AccessibilityService (:app) va agent asboblari / ViewModel (:domain, :data, :feature-chat)
 * orasidagi xavfsiz ko'prik. Foydalanuvchi ruxsat bergandagina faol bo'ladi.
 */
object ScreenAgentBridge {
    private val _isServiceEnabled = MutableStateFlow(false)
    val isServiceEnabled: StateFlow<Boolean> = _isServiceEnabled.asStateFlow()

    private val _latestSnapshot = MutableStateFlow(ScreenSnapshot())
    val latestSnapshot: StateFlow<ScreenSnapshot> = _latestSnapshot.asStateFlow()

    @Volatile
    private var driver: ScreenAgentDriver? = null

    fun attachDriver(instance: ScreenAgentDriver) {
        driver = instance
        _isServiceEnabled.value = true
    }

    fun detachDriver(instance: ScreenAgentDriver? = null) {
        if (instance == null || driver === instance) {
            driver = null
            _isServiceEnabled.value = false
        }
    }

    fun publishSnapshot(snapshot: ScreenSnapshot) {
        _latestSnapshot.value = snapshot
    }

    suspend fun readScreen(): ScreenSnapshot {
        val d = driver ?: return ScreenSnapshot()
        return runCatching { d.readScreen() }
            .onSuccess { _latestSnapshot.value = it }
            .getOrDefault(_latestSnapshot.value)
    }

    suspend fun captureScreenshot(): Attachment? {
        val d = driver ?: return null
        return runCatching { d.captureScreenshot() }.getOrNull()
    }

    suspend fun tap(query: String): Result<String> {
        val d = driver ?: return Result.failure(IllegalStateException("Ekran boshqaruvi yoqilmagan"))
        return d.tap(query)
    }

    suspend fun inputText(target: String?, text: String): Result<String> {
        val d = driver ?: return Result.failure(IllegalStateException("Ekran boshqaruvi yoqilmagan"))
        return d.inputText(target, text)
    }

    suspend fun scroll(direction: String): Result<String> {
        val d = driver ?: return Result.failure(IllegalStateException("Ekran boshqaruvi yoqilmagan"))
        return d.scroll(direction)
    }

    suspend fun navigate(action: String): Result<String> {
        val d = driver ?: return Result.failure(IllegalStateException("Ekran boshqaruvi yoqilmagan"))
        return d.navigate(action)
    }
}
