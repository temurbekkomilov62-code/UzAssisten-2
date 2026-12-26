package uz.assistent.core.ui

import kotlinx.serialization.Serializable

data class DiffLine(
    val kind: String, // context/add/remove
    val oldLine: Int? = null,
    val newLine: Int? = null,
    val text: String,
)

data class DiffStats(val added: Int, val removed: Int, val unchanged: Int)

sealed class DiffRow {
    data class Line(val line: DiffLine) : DiffRow()
    data class Hunk(val label: String) : DiffRow()
}

object DiffUtils {
    private const val MAX_LCS_LINES = 360

    private fun splitLines(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        return text.replace("\r\n", "\n").split("\n")
    }

    fun computeLineDiff(oldText: String, newText: String): List<DiffLine> {
        val a = splitLines(oldText)
        val b = splitLines(newText)
        if (a.isEmpty() && b.isEmpty()) return emptyList()
        if (a.isEmpty()) return b.mapIndexed { idx, t -> DiffLine("add", null, idx + 1, t) }
        if (b.isEmpty()) return a.mapIndexed { idx, t -> DiffLine("remove", idx + 1, null, t) }

        var prefix = 0
        while (prefix < a.size && prefix < b.size && a[prefix] == b[prefix]) prefix++

        var suffix = 0
        while (suffix < a.size - prefix && suffix < b.size - prefix &&
            a[a.size - 1 - suffix] == b[b.size - 1 - suffix]) suffix++

        val out = mutableListOf<DiffLine>()
        for (i in 0 until prefix) out.add(DiffLine("context", i + 1, i + 1, a[i]))

        val midA = a.subList(prefix, a.size - suffix)
        val midB = b.subList(prefix, b.size - suffix)

        if (midA.isNotEmpty() || midB.isNotEmpty()) {
            if (midA.size > MAX_LCS_LINES || midB.size > MAX_LCS_LINES) {
                midA.forEachIndexed { idx, t -> out.add(DiffLine("remove", prefix + idx + 1, null, t)) }
                midB.forEachIndexed { idx, t -> out.add(DiffLine("add", null, prefix + idx + 1, t)) }
            } else {
                val m = midA.size
                val n = midB.size
                val dp = Array(m + 1) { IntArray(n + 1) }
                for (i in m - 1 downTo 0) {
                    for (j in n - 1 downTo 0) {
                        dp[i][j] = if (midA[i] == midB[j]) dp[i + 1][j + 1] + 1
                        else maxOf(dp[i][j + 1], dp[i + 1][j])
                    }
                }
                var i = 0
                var j = 0
                while (i < m && j < n) {
                    if (midA[i] == midB[j]) {
                        out.add(DiffLine("context", prefix + i + 1, prefix + j + 1, midA[i]))
                        i++; j++
                    } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                        out.add(DiffLine("remove", prefix + i + 1, null, midA[i]))
                        i++
                    } else {
                        out.add(DiffLine("add", null, prefix + j + 1, midB[j]))
                        j++
                    }
                }
                while (i < m) { out.add(DiffLine("remove", prefix + i + 1, null, midA[i])); i++ }
                while (j < n) { out.add(DiffLine("add", null, prefix + j + 1, midB[j])); j++ }
            }
        }

        val tailStartA = a.size - suffix
        val tailStartB = b.size - suffix
        for (k in 0 until suffix) {
            out.add(DiffLine("context", tailStartA + k + 1, tailStartB + k + 1, a[tailStartA + k]))
        }
        return out
    }

    fun countDiffStats(lines: List<DiffLine>): DiffStats {
        var added = 0; var removed = 0; var unchanged = 0
        for (l in lines) when (l.kind) {
            "add" -> added++
            "remove" -> removed++
            else -> unchanged++
        }
        return DiffStats(added, removed, unchanged)
    }

    fun collapseDiffContext(lines: List<DiffLine>, contextRadius: Int = 3): List<DiffRow> {
        if (lines.isEmpty()) return emptyList()
        val changedIndices = mutableSetOf<Int>()
        lines.forEachIndexed { idx, line ->
            if (line.kind != "context") {
                for (d in -contextRadius..contextRadius) {
                    val t = idx + d
                    if (t in lines.indices) changedIndices.add(t)
                }
            }
        }
        if (changedIndices.isEmpty()) return lines.take(12).map { DiffRow.Line(it) }

        val result = mutableListOf<DiffRow>()
        var skipping = false
        var skippedCount = 0
        for (i in lines.indices) {
            if (changedIndices.contains(i)) {
                if (skipping && skippedCount > 0) result.add(DiffRow.Hunk("... $skippedCount qator o‘zgarishsiz ..."))
                skipping = false
                skippedCount = 0
                result.add(DiffRow.Line(lines[i]))
            } else {
                skipping = true
                skippedCount++
            }
        }
        if (skipping && skippedCount > 0) result.add(DiffRow.Hunk("... $skippedCount qator o‘zgarishsiz ..."))
        return result
    }
}

