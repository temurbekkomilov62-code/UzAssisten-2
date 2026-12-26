package uz.assistent.domain.ai

import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
import uz.assistent.domain.model.Attachment
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uz.assistent.domain.skydive.SkydiveAnnotation
import uz.assistent.domain.tools.HighlightBounds

data class ScreenNodeInfo(
    val index: Int,
    val label: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val focused: Boolean,
    val viewId: String = "",
    val bounds: HighlightBounds? = null,
)

data class ScreenSnapshot(
    val activePackage: String = "",
    val nodes: List<ScreenNodeInfo> = emptyList(),
) {
    fun toPromptText(): String {
        if (activePackage.isBlank() && nodes.isEmpty()) {
            return "Ekranda faol ilova ma'lumoti topilmadi."
        }
        return buildString {
            appendLine("Faol ilova paketi: ${activePackage.ifBlank { "noma'lum" }}")
            if (nodes.isEmpty()) {
                appendLine("Elementlar topilmadi.")
            } else {
                nodes.take(45).forEach { node ->
                    val flags = buildList {
                        if (node.editable) add("yozish_maydoni")
                        if (node.clickable) add("bosiladigan")
                        if (node.scrollable) add("aylanadigan")
                        if (node.focused) add("fokusda")
                    }.joinToString(",")
                    val tag = if (flags.isNotBlank()) " [$flags]" else ""
                    val idTag = if (node.viewId.isNotBlank()) " (id=${node.viewId})" else ""
                    val coordTag = node.bounds?.takeIf { it.isValid }?.let { " @(${it.centerX},${it.centerY})" }.orEmpty()
                    appendLine("#${node.index}: ${node.label}$idTag$coordTag$tag")
                }
            }
        }.trim()
    }
}

interface ScreenAgentDriver {
    fun readScreen(): ScreenSnapshot
    fun highlightTarget(query: String, dangerous: Boolean = false): Boolean = false
    fun showAnnotation(annotation: SkydiveAnnotation): Boolean =
        showAnnotations(listOf(annotation))
    fun showAnnotations(annotations: List<SkydiveAnnotation>, durationMs: Long = 3_500L): Boolean = false
    fun hideHighlight() = Unit
    fun tap(query: String): Boolean
    fun tapAt(x: Float, y: Float): Boolean = false
    fun typeText(text: String, targetFieldQuery: String = "", submitAfter: Boolean = false): Boolean
    fun scroll(forward: Boolean = true): Boolean
    fun pressBack(): Boolean
    fun pressHome(): Boolean
    suspend fun captureScreenshot(): Attachment? = null
}

object ScreenAgentBridge {
    private val driverRef = AtomicReference<ScreenAgentDriver?>(null)
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _screenVersion = MutableStateFlow(0L)
    val screenVersion: StateFlow<Long> = _screenVersion.asStateFlow()

    fun notifyScreenChanged() {
        _screenVersion.value = _screenVersion.value + 1L
    }

    fun attach(driver: ScreenAgentDriver) {
        driverRef.set(driver)
        _connected.value = true
    }

    fun detach(driver: ScreenAgentDriver) {
        if (driverRef.compareAndSet(driver, null)) {
            _connected.value = false
        }
    }

    fun current(): ScreenAgentDriver? = driverRef.get()

    fun hideHighlight() {
        driverRef.get()?.hideHighlight()
    }
}

interface ScreenAgentController {
    val isActive: StateFlow<Boolean>
    fun isEnabled(): Boolean
    fun readScreen(): ScreenSnapshot?
    fun highlightTarget(query: String, dangerous: Boolean = false): Boolean = false
    fun showAnnotation(annotation: SkydiveAnnotation): Boolean =
        showAnnotations(listOf(annotation))
    fun showAnnotations(annotations: List<SkydiveAnnotation>, durationMs: Long = 3_500L): Boolean = false
    fun hideHighlight() = Unit
    fun tap(query: String): Boolean
    fun tapAt(x: Float, y: Float): Boolean = false
    fun typeText(text: String, targetFieldQuery: String = "", submitAfter: Boolean = false): Boolean
    fun scroll(forward: Boolean = true): Boolean
    fun pressBack(): Boolean
    fun pressHome(): Boolean
    suspend fun captureScreenshot(): Attachment? = null
}
