package uz.assistent.domain.tools

/**
 * Katta hujjatlarni bo'laklarga ajratib, savolga eng mos qismlarni tanlovchi lokal RAG yordamchisi.
 */
object DocumentRag {

    fun splitIntoChunks(
        text: String,
        chunkSize: Int = 900,
        overlap: Int = 150,
    ): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= chunkSize) return listOf(clean)

        val chunks = ArrayList<String>()
        var start = 0
        val step = (chunkSize - overlap).coerceAtLeast(100)
        while (start < clean.length) {
            var end = (start + chunkSize).coerceAtMost(clean.length)
            if (end < clean.length) {
                val breakIdx = clean.lastIndexOf('\n', end).takeIf { it > start + chunkSize / 2 }
                    ?: clean.lastIndexOf(' ', end).takeIf { it > start + chunkSize / 2 }
                if (breakIdx != null) end = breakIdx
            }
            val piece = clean.substring(start, end).trim()
            if (piece.isNotEmpty()) chunks += piece
            if (end >= clean.length) break
            start = (end - overlap).coerceAtLeast(start + 1)
        }
        return chunks
    }

    fun selectRelevantContext(
        text: String,
        query: String,
        maxChars: Int = 12_000,
    ): String {
        val clean = text.trim()
        if (clean.length <= maxChars) return clean

        val chunks = splitIntoChunks(clean)
        if (chunks.isEmpty()) return ""

        val queryTokens = tokenize(query)
        val scored = chunks.mapIndexed { idx, chunk ->
            val chunkLower = chunk.lowercase()
            var score = if (idx == 0) 2.0 else 0.0
            for (token in queryTokens) {
                if (chunkLower.contains(token)) {
                    score += if (token.length >= 5) 3.0 else 1.5
                } else if (token.length >= 5 && chunkLower.contains(token.take(4))) {
                    score += 0.8
                }
            }
            Triple(idx, score, chunk)
        }

        val picked = ArrayList<Pair<Int, String>>()
        var used = 0
        for ((idx, _, chunk) in scored.sortedWith(compareByDescending<Triple<Int, Double, String>> { it.second }.thenBy { it.first })) {
            if (used + chunk.length + 20 > maxChars && picked.isNotEmpty()) continue
            picked += idx to chunk
            used += chunk.length + 20
            if (picked.size >= 10) break
        }

        val ordered = picked.sortedBy { it.first }
        return buildString {
            appendLine("[Hujjatdan eng mos ${ordered.size}/${chunks.size} ta bo'lak tanlandi]")
            ordered.forEach { (idx, chunk) ->
                appendLine("--- Bo'lak ${idx + 1} ---")
                appendLine(chunk)
            }
        }.trim()
    }

    private fun tokenize(input: String): List<String> = input
        .lowercase()
        .split(Regex("[^\\p{L}\\p{N}]+"))
        .map { it.trim() }
        .filter { it.length >= 3 }
        .distinct()
}
