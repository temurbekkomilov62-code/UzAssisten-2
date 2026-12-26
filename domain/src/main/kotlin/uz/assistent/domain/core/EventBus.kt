package uz.assistent.domain.core

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * OpenJarvis (`core/events.py`) uslubidagi markaziy hodisalar turlari.
 */
enum class JarvisEventType {
    REQUEST_STARTED,
    REQUEST_COMPLETED,
    REQUEST_FAILED,
    ROUTING_DECIDED,
    TOOL_CALLED,
    TOOL_COMPLETED,
    TOOL_BLOCKED,
    SECURITY_ALERT,
    LOOP_GUARD_TRIPPED,
    TRACE_RECORDED,
    MCP_CONNECTED,
    MCP_TOOL_INVOKED,
    MEMORY_UPDATED,
    CUSTOM,
}

data class JarvisEvent(
    val type: JarvisEventType,
    val source: String = "core",
    val payload: Map<String, String> = emptyMap(),
    val timestampMs: Long = System.currentTimeMillis(),
)

typealias JarvisEventHandler = (JarvisEvent) -> Unit

/**
 * Oqimga xavfsiz (thread-safe) ichki EventBus:
 * ham sinxron handlerlar, ham Compose/Coroutines uchun [events] SharedFlow beradi.
 */
class EventBus(
    extraBufferCapacity: Int = 64,
) {
    private val handlers = ConcurrentHashMap<JarvisEventType, CopyOnWriteArrayList<JarvisEventHandler>>()
    private val wildcardHandlers = CopyOnWriteArrayList<JarvisEventHandler>()
    private val _events = MutableSharedFlow<JarvisEvent>(extraBufferCapacity = extraBufferCapacity)

    val events: SharedFlow<JarvisEvent> = _events.asSharedFlow()

    fun subscribe(type: JarvisEventType, handler: JarvisEventHandler): () -> Unit {
        val list = handlers.computeIfAbsent(type) { CopyOnWriteArrayList() }
        list += handler
        return { list.remove(handler) }
    }

    fun subscribeAll(handler: JarvisEventHandler): () -> Unit {
        wildcardHandlers += handler
        return { wildcardHandlers.remove(handler) }
    }

    fun publish(event: JarvisEvent) {
        _events.tryEmit(event)
        handlers[event.type]?.forEach { handler ->
            runCatching { handler(event) }
        }
        wildcardHandlers.forEach { handler ->
            runCatching { handler(event) }
        }
    }

    fun publish(
        type: JarvisEventType,
        source: String = "core",
        payload: Map<String, String> = emptyMap(),
    ) {
        publish(JarvisEvent(type = type, source = source, payload = payload))
    }

    fun clear() {
        handlers.clear()
        wildcardHandlers.clear()
    }
}

object SharedEventBus {
    val instance: EventBus = EventBus()
}
