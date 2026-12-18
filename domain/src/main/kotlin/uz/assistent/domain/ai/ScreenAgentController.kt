package uz.assistent.domain.ai

import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenNodeInfo(
    val index: Int,
    val label: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val focused: Boolean,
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
                    appendLine("#${node.index}: ${node.label}$tag")
                }
            }
        }.trim()
    }
}

interface ScreenAgentDriver {
    fun readScreen(): ScreenSnapshot
    fun tap(query: String): Boolean
    fun typeText(text: String, targetFieldQuery: String = "", submitAfter: Boolean = false): Boolean
    fun scroll(forward: Boolean = true): Boolean
    fun pressBack(): Boolean
    fun pressHome(): Boolean
}

object ScreenAgentBridge {
    private val driverRef = AtomicReference<ScreenAgentDriver?>(null)
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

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
}

interface ScreenAgentController {
    val isActive: StateFlow<Boolean>
    fun isEnabled(): Boolean
    fun readScreen(): ScreenSnapshot?
    fun tap(query: String): Boolean
    fun typeText(text: String, targetFieldQuery: String = "", submitAfter: Boolean = false): Boolean
    fun scroll(forward: Boolean = true): Boolean
    fun pressBack(): Boolean
    fun pressHome(): Boolean
}
