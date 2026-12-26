package uz.assistent.domain.core

import java.util.concurrent.ConcurrentHashMap

/**
 * OpenJarvis (`core/registry.py`) uslubidagi universal, oqimga xavfsiz plagin/komponent reestri.
 * Provayderlar, agentlar, toollar va MCP serverlarni bitta standart bilan boshqarish uchun.
 */
class Registry<T : Any>(val label: String) {
    data class Entry<T : Any>(
        val key: String,
        val value: T,
        val aliases: Set<String> = emptySet(),
        val metadata: Map<String, String> = emptyMap(),
    )

    private val entries = ConcurrentHashMap<String, Entry<T>>()
    private val aliasMap = ConcurrentHashMap<String, String>()

    fun register(
        key: String,
        value: T,
        aliases: Collection<String> = emptyList(),
        metadata: Map<String, String> = emptyMap(),
        replace: Boolean = true,
    ) {
        val canonical = normalize(key)
        require(canonical.isNotEmpty()) { "$label reestri kaliti bo'sh bo'lishi mumkin emas" }
        if (!replace && entries.containsKey(canonical)) {
            throw IllegalArgumentException("$label reestrida '$canonical' allaqachon mavjud")
        }
        val normalizedAliases = aliases.map(::normalize).filter { it.isNotEmpty() && it != canonical }.toSet()
        entries[canonical]?.aliases?.forEach { oldAlias ->
            if (aliasMap[oldAlias] == canonical) aliasMap.remove(oldAlias)
        }
        entries[canonical] = Entry(
            key = canonical,
            value = value,
            aliases = normalizedAliases,
            metadata = metadata,
        )
        normalizedAliases.forEach { alias -> aliasMap[alias] = canonical }
    }

    fun get(keyOrAlias: String): T? = resolveKey(keyOrAlias)?.let { entries[it]?.value }

    fun getEntry(keyOrAlias: String): Entry<T>? = resolveKey(keyOrAlias)?.let { entries[it] }

    fun require(keyOrAlias: String): T =
        get(keyOrAlias) ?: throw NoSuchElementException("$label reestrida topilmadi: '$keyOrAlias'")

    fun contains(keyOrAlias: String): Boolean = resolveKey(keyOrAlias) != null

    fun unregister(keyOrAlias: String): Boolean {
        val canonical = resolveKey(keyOrAlias) ?: return false
        val removed = entries.remove(canonical) ?: return false
        removed.aliases.forEach { alias ->
            if (aliasMap[alias] == canonical) aliasMap.remove(alias)
        }
        return true
    }

    fun keys(): List<String> = entries.keys.sorted()

    fun values(): List<T> = keys().mapNotNull { entries[it]?.value }

    fun allEntries(): List<Entry<T>> = keys().mapNotNull { entries[it] }

    fun size(): Int = entries.size

    fun clear() {
        entries.clear()
        aliasMap.clear()
    }

    private fun resolveKey(raw: String): String? {
        val norm = normalize(raw)
        if (entries.containsKey(norm)) return norm
        return aliasMap[norm]?.takeIf { entries.containsKey(it) }
    }

    private fun normalize(raw: String): String = raw.trim().lowercase()
}
