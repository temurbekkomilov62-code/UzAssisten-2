package uz.assistent.domain.freebuff

import uz.assistent.domain.core.EventBus
import uz.assistent.domain.core.JarvisEventType
import uz.assistent.domain.core.SharedEventBus
import uz.assistent.domain.intelligence.ModelTier
import uz.assistent.domain.security.RiskLevel
import uz.assistent.domain.security.SecurityGuardrails

/**
 * Codebuff / FreeBuff ko'p agentli dasturlash arxitekturasi rollari.
 */
enum class FreeBuffRole(val id: String, val labelUz: String, val preferredTier: ModelTier) {
    FILE_PICKER("file-picker", "Fayl tanlagich", ModelTier.FAST),
    THINKER("thinker", "Tahlilchi", ModelTier.STRONG),
    PLANNER("planner", "Rejalashtiruvchi", ModelTier.BALANCED),
    EDITOR("editor", "Kod tahrirlovchi", ModelTier.SPECIALIST),
    COMMANDER("commander", "Buyruq ijrochisi", ModelTier.FAST),
    REVIEWER("reviewer", "Sifat tekshiruvchi", ModelTier.STRONG),
    ORCHESTRATOR("orchestrator", "Boshqaruvchi", ModelTier.STRONG),
}

data class FreeBuffAgentSpec(
    val role: FreeBuffRole,
    val goalUz: String,
    val allowedTools: List<String>,
    val preferredTier: ModelTier = role.preferredTier,
)

data class FreeBuffTaskStep(
    val order: Int,
    val role: FreeBuffRole,
    val titleUz: String,
    val inputSummary: String,
    val targetFiles: List<String> = emptyList(),
)

data class FreeBuffExecutionPlan(
    val task: String,
    val selectedFiles: List<PickedFile>,
    val steps: List<FreeBuffTaskStep>,
    val estimatedTokenBudget: Int,
)

data class FileCandidate(
    val path: String,
    val sizeBytes: Long = 0L,
    val snippet: String = "",
)

data class PickedFile(
    val path: String,
    val score: Int,
    val estimatedTokens: Int,
    val reasons: List<String>,
)

/**
 * Repo fayllarini vazifaga eng mosligi va token byudjeti bo'yicha saralovchi
 * (`file-picker` sub-agenti uchun sof Kotlin algoritmi).
 */
object FreeBuffFilePicker {
    private val ignoredPathParts = listOf(
        "/build/",
        "/node_modules/",
        "/.git/",
        "/.gradle/",
        "/dist/",
        "/.playwright-cli/",
    )

    private val blockedSecretPatterns = listOf(
        Regex("(^|/)\\.env(\\.|$)", RegexOption.IGNORE_CASE),
        Regex("local\\.properties$", RegexOption.IGNORE_CASE),
        Regex("google-services\\.json$", RegexOption.IGNORE_CASE),
        Regex("keystore", RegexOption.IGNORE_CASE),
        Regex("\\.jks$", RegexOption.IGNORE_CASE),
        Regex("secret", RegexOption.IGNORE_CASE),
    )

    private val preferredExtensions = setOf(
        "kt", "kts", "java", "ts", "tsx", "js", "mjs", "py", "xml", "json", "toml", "md", "yml", "yaml",
    )

    private val stopWords = setOf(
        "va", "yoki", "uchun", "bilan", "qil", "qilish", "qo'sh", "qosh", "tuzat", "yangila",
        "the", "and", "for", "with", "add", "fix", "update", "make", "from", "into", "this", "that",
    )

    fun isBlockedSecretPath(path: String): Boolean {
        val norm = path.replace('\\', '/')
        return blockedSecretPatterns.any { it.containsMatchIn(norm) }
    }

    fun isIgnoredPath(path: String): Boolean {
        val norm = "/" + path.replace('\\', '/').trimStart('/')
        return ignoredPathParts.any { norm.contains(it, ignoreCase = true) }
    }

    fun pickFiles(
        query: String,
        candidates: List<FileCandidate>,
        maxFiles: Int = 8,
        tokenBudget: Int = 12_000,
    ): List<PickedFile> {
        if (candidates.isEmpty() || maxFiles <= 0 || tokenBudget <= 0) return emptyList()

        val tokens = tokenize(query)
        val ranked = candidates.mapNotNull { candidate ->
            val normPath = candidate.path.replace('\\', '/')
            if (isBlockedSecretPath(normPath) || isIgnoredPath(normPath)) return@mapNotNull null

            val fileName = normPath.substringAfterLast('/').lowercase()
            val pathLower = normPath.lowercase()
            val ext = fileName.substringAfterLast('.', "")
            val snippetLower = candidate.snippet.lowercase()

            var score = 0
            val reasons = mutableListOf<String>()

            if (ext in preferredExtensions) {
                score += 6
            }

            if (fileName.contains("test.") || pathLower.contains("/src/test/")) {
                if (tokens.any { it.contains("test") || it.contains("tekshir") }) {
                    score += 20
                    reasons += "test_match"
                } else {
                    score -= 4
                }
            }

            tokens.forEach { tok ->
                when {
                    fileName == tok || fileName.substringBeforeLast('.') == tok -> {
                        score += 40
                        reasons += "exact_name:$tok"
                    }
                    fileName.contains(tok) -> {
                        score += 25
                        reasons += "name:$tok"
                    }
                    pathLower.contains(tok) -> {
                        score += 12
                        reasons += "path:$tok"
                    }
                }
                if (snippetLower.isNotEmpty() && snippetLower.contains(tok)) {
                    score += 10
                    reasons += "content:$tok"
                }
            }

            if (tokens.isNotEmpty() && score <= 6) return@mapNotNull null

            val estTokens = when {
                candidate.snippet.isNotEmpty() -> (candidate.snippet.length / 4).coerceAtLeast(30)
                candidate.sizeBytes > 0L -> (candidate.sizeBytes / 4L).toInt().coerceIn(40, 4_000)
                else -> 250
            }
            PickedFile(
                path = normPath,
                score = score,
                estimatedTokens = estTokens,
                reasons = reasons.distinct(),
            )
        }.sortedWith(compareByDescending<PickedFile> { it.score }.thenBy { it.path })

        val chosen = mutableListOf<PickedFile>()
        var usedTokens = 0
        for (item in ranked) {
            if (chosen.size >= maxFiles) break
            if (usedTokens + item.estimatedTokens > tokenBudget && chosen.isNotEmpty()) continue
            chosen += item
            usedTokens += item.estimatedTokens
        }
        return chosen
    }

    private fun tokenize(text: String): List<String> =
        text.lowercase()
            .split(Regex("[^a-z0-9_]+"))
            .filter { it.length >= 2 && it !in stopWords }
            .distinct()
}

/**
 * Standart `<<<<<<< SEARCH / ======= / >>>>>>> REPLACE` blok modeli.
 */
data class SearchReplaceBlock(
    val search: String,
    val replace: String,
)

enum class PatchStatus {
    APPLIED,
    NOT_FOUND,
    AMBIGUOUS_MATCH,
    INVALID_BLOCK,
}

data class PatchResult(
    val status: PatchStatus,
    val updatedContent: String,
    val unifiedDiff: String = "",
    val addedLines: Int = 0,
    val removedLines: Int = 0,
    val repairUsed: Boolean = false,
    val messageUz: String,
)

data class DiffHunk(
    val oldStart: Int,
    val oldCount: Int,
    val newStart: Int,
    val newCount: Int,
    val lines: List<String>,
)

data class UnifiedDiffSummary(
    val oldPath: String,
    val newPath: String,
    val hunks: List<DiffHunk>,
    val addedLines: Int,
    val removedLines: Int,
)

/**
 * Strict uniqueness `str_replace` patcher, `SEARCH/REPLACE` blok parseri,
 * va unified diff generator/parser dvigateli.
 */
object FreeBuffPatchEngine {
    private val blockRegex = Regex(
        "<{5,9}\\s*SEARCH\\r?\\n([\\s\\S]*?)\\r?\\n={5,9}\\r?\\n([\\s\\S]*?)\\r?\\n>{5,9}\\s*REPLACE",
    )

    fun parseSearchReplaceBlocks(rawText: String): List<SearchReplaceBlock> =
        blockRegex.findAll(rawText).map { match ->
            SearchReplaceBlock(
                search = match.groupValues[1],
                replace = match.groupValues[2],
            )
        }.toList()

    fun applyStrictReplace(
        original: String,
        search: String,
        replace: String,
        filePath: String = "file",
    ): PatchResult {
        if (search.isEmpty()) {
            return PatchResult(
                status = PatchStatus.INVALID_BLOCK,
                updatedContent = original,
                messageUz = "Qidiriladigan matn (SEARCH) bo'sh bo'lishi mumkin emas.",
            )
        }

        val exactCount = countOccurrences(original, search)
        if (exactCount > 1) {
            return PatchResult(
                status = PatchStatus.AMBIGUOUS_MATCH,
                updatedContent = original,
                messageUz = "Qidirilgan blok faylda $exactCount marta uchradi. Kengroq kontekst bering.",
            )
        }
        if (exactCount == 1) {
            val idx = original.indexOf(search)
            val updated = original.substring(0, idx) + replace + original.substring(idx + search.length)
            val diff = createUnifiedDiff(filePath, original, updated)
            val (added, removed) = countDiffChanges(diff)
            return PatchResult(
                status = PatchStatus.APPLIED,
                updatedContent = updated,
                unifiedDiff = diff,
                addedLines = added,
                removedLines = removed,
                repairUsed = false,
                messageUz = "O'zgarish aniq qo'llandi (+$added / -$removed).",
            )
        }

        // Xavfsiz tuzatish zaxirasi: har bir satr oxiridagi ortiqcha bo'sh joylarni normallab yagona moslikni qidiramiz.
        val normOrigLines = original.lines().map { it.trimEnd() }
        val normSearchLines = search.lines().map { it.trimEnd() }
        val matchIndices = findLineSequenceMatches(normOrigLines, normSearchLines)
        if (matchIndices.size > 1) {
            return PatchResult(
                status = PatchStatus.AMBIGUOUS_MATCH,
                updatedContent = original,
                messageUz = "Normallangan qidiruvda ham ${matchIndices.size} ta o'xshash joy topildi.",
            )
        }
        if (matchIndices.size == 1) {
            val startLine = matchIndices.first()
            val origLines = original.lines().toMutableList()
            val replaceLines = replace.lines()
            repeat(normSearchLines.size) { origLines.removeAt(startLine) }
            origLines.addAll(startLine, replaceLines)
            val eol = if (original.contains("\r\n")) "\r\n" else "\n"
            val updated = origLines.joinToString(eol)
            val diff = createUnifiedDiff(filePath, original, updated)
            val (added, removed) = countDiffChanges(diff)
            return PatchResult(
                status = PatchStatus.APPLIED,
                updatedContent = updated,
                unifiedDiff = diff,
                addedLines = added,
                removedLines = removed,
                repairUsed = true,
                messageUz = "O'zgarish bo'sh joylar normallanib qo'llandi (+$added / -$removed).",
            )
        }

        return PatchResult(
            status = PatchStatus.NOT_FOUND,
            updatedContent = original,
            messageUz = "Qidirilgan blok faylda topilmadi.",
        )
    }

    fun applyBlocks(
        original: String,
        blocks: List<SearchReplaceBlock>,
        filePath: String = "file",
    ): PatchResult {
        if (blocks.isEmpty()) {
            return PatchResult(
                status = PatchStatus.INVALID_BLOCK,
                updatedContent = original,
                messageUz = "Hech qanday SEARCH/REPLACE blok topilmadi.",
            )
        }
        var current = original
        var anyRepair = false
        for ((idx, block) in blocks.withIndex()) {
            val res = applyStrictReplace(current, block.search, block.replace, filePath)
            if (res.status != PatchStatus.APPLIED) {
                return res.copy(
                    updatedContent = original,
                    messageUz = "${idx + 1}-blokda xato: ${res.messageUz}",
                )
            }
            current = res.updatedContent
            anyRepair = anyRepair || res.repairUsed
        }
        val diff = createUnifiedDiff(filePath, original, current)
        val (added, removed) = countDiffChanges(diff)
        return PatchResult(
            status = PatchStatus.APPLIED,
            updatedContent = current,
            unifiedDiff = diff,
            addedLines = added,
            removedLines = removed,
            repairUsed = anyRepair,
            messageUz = "${blocks.size} ta blok muvaffaqiyatli qo'llandi (+$added / -$removed).",
        )
    }

    fun createUnifiedDiff(
        filePath: String,
        before: String,
        after: String,
        contextLines: Int = 3,
    ): String {
        if (before == after) return ""
        val oldLines = if (before.isEmpty()) emptyList() else before.split(Regex("\\r?\\n"))
        val newLines = if (after.isEmpty()) emptyList() else after.split(Regex("\\r?\\n"))

        // Kichik/o'rta fayllar uchun aniq diff ops; katta fayllarda umumiy prefiks/suffiks bilan qisqartiramiz.
        val ops = buildDiffOps(oldLines, newLines)
        val changeIndices = ops.indices.filter { ops[it].first != ' ' }
        if (changeIndices.isEmpty()) return ""

        val ctx = contextLines.coerceAtLeast(0)
        val ranges = mutableListOf<IntRange>()
        var rStart = (changeIndices.first() - ctx).coerceAtLeast(0)
        var rEnd = (changeIndices.first() + ctx).coerceAtMost(ops.lastIndex)
        for (i in 1 until changeIndices.size) {
            val idx = changeIndices[i]
            val cStart = (idx - ctx).coerceAtLeast(0)
            val cEnd = (idx + ctx).coerceAtMost(ops.lastIndex)
            if (cStart <= rEnd + 1) {
                rEnd = cEnd
            } else {
                ranges += rStart..rEnd
                rStart = cStart
                rEnd = cEnd
            }
        }
        ranges += rStart..rEnd

        return buildString {
            appendLine("--- a/$filePath")
            appendLine("+++ b/$filePath")
            for (range in ranges) {
                var oldLineNum = 1
                var newLineNum = 1
                for (i in 0 until range.first) {
                    when (ops[i].first) {
                        ' ' -> { oldLineNum++; newLineNum++ }
                        '-' -> oldLineNum++
                        '+' -> newLineNum++
                    }
                }
                val slice = ops.subList(range.first, range.last + 1)
                val oldCount = slice.count { it.first == ' ' || it.first == '-' }
                val newCount = slice.count { it.first == ' ' || it.first == '+' }
                val oldHeaderStart = if (oldCount == 0) oldLineNum - 1 else oldLineNum
                val newHeaderStart = if (newCount == 0) newLineNum - 1 else newLineNum
                appendLine("@@ -$oldHeaderStart,$oldCount +$newHeaderStart,$newCount @@")
                for ((kind, text) in slice) {
                    append(kind)
                    appendLine(text)
                }
            }
        }.trimEnd()
    }

    fun parseUnifiedDiff(diff: String): UnifiedDiffSummary {
        var oldPath = ""
        var newPath = ""
        val hunks = mutableListOf<DiffHunk>()
        var curHeader: MatchResult? = null
        var curLines = mutableListOf<String>()
        var added = 0
        var removed = 0
        val hunkRegex = Regex("^@@ -(\\d+)(?:,(\\d+))? \\+(\\d+)(?:,(\\d+))? @@")

        fun flush() {
            val h = curHeader ?: return
            hunks += DiffHunk(
                oldStart = h.groupValues[1].toInt(),
                oldCount = h.groupValues[2].toIntOrNull() ?: 1,
                newStart = h.groupValues[3].toInt(),
                newCount = h.groupValues[4].toIntOrNull() ?: 1,
                lines = curLines.toList(),
            )
            curLines = mutableListOf()
            curHeader = null
        }

        for (line in diff.lines()) {
            when {
                line.startsWith("--- ") -> oldPath = line.removePrefix("--- ").removePrefix("a/").trim()
                line.startsWith("+++ ") -> newPath = line.removePrefix("+++ ").removePrefix("b/").trim()
                hunkRegex.containsMatchIn(line) -> {
                    flush()
                    curHeader = hunkRegex.find(line)
                }
                curHeader != null && (line.startsWith("+") || line.startsWith("-") || line.startsWith(" ")) -> {
                    curLines += line
                    if (line.startsWith("+")) added++
                    if (line.startsWith("-")) removed++
                }
            }
        }
        flush()
        return UnifiedDiffSummary(
            oldPath = oldPath,
            newPath = newPath,
            hunks = hunks,
            addedLines = added,
            removedLines = removed,
        )
    }

    private fun countOccurrences(haystack: String, needle: String): Int {
        var count = 0
        var idx = 0
        while (true) {
            val found = haystack.indexOf(needle, idx)
            if (found < 0) break
            count++
            idx = found + needle.length
        }
        return count
    }

    private fun findLineSequenceMatches(haystack: List<String>, needle: List<String>): List<Int> {
        if (needle.isEmpty() || needle.size > haystack.size) return emptyList()
        val matches = mutableListOf<Int>()
        for (i in 0..(haystack.size - needle.size)) {
            var ok = true
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) {
                    ok = false
                    break
                }
            }
            if (ok) matches += i
        }
        return matches
    }

    private fun countDiffChanges(diff: String): Pair<Int, Int> {
        var added = 0
        var removed = 0
        for (line in diff.lines()) {
            if (line.startsWith("+") && !line.startsWith("+++")) added++
            if (line.startsWith("-") && !line.startsWith("---")) removed++
        }
        return added to removed
    }

    private fun buildDiffOps(oldLines: List<String>, newLines: List<String>): List<Pair<Char, String>> {
        var prefix = 0
        while (prefix < oldLines.size && prefix < newLines.size && oldLines[prefix] == newLines[prefix]) {
            prefix++
        }
        var oldEnd = oldLines.size
        var newEnd = newLines.size
        while (oldEnd > prefix && newEnd > prefix && oldLines[oldEnd - 1] == newLines[newEnd - 1]) {
            oldEnd--
            newEnd--
        }

        val ops = mutableListOf<Pair<Char, String>>()
        for (i in 0 until prefix) ops += ' ' to oldLines[i]

        val midOld = oldLines.subList(prefix, oldEnd)
        val midNew = newLines.subList(prefix, newEnd)

        if (midOld.size * midNew.size <= 40_000) {
            val n = midOld.size
            val m = midNew.size
            val dp = Array(n + 1) { IntArray(m + 1) }
            for (i in n - 1 downTo 0) {
                for (j in m - 1 downTo 0) {
                    dp[i][j] = if (midOld[i] == midNew[j]) {
                        dp[i + 1][j + 1] + 1
                    } else {
                        maxOf(dp[i + 1][j], dp[i][j + 1])
                    }
                }
            }
            var i = 0
            var j = 0
            while (i < n && j < m) {
                when {
                    midOld[i] == midNew[j] -> {
                        ops += ' ' to midOld[i]
                        i++
                        j++
                    }
                    dp[i + 1][j] >= dp[i][j + 1] -> {
                        ops += '-' to midOld[i]
                        i++
                    }
                    else -> {
                        ops += '+' to midNew[j]
                        j++
                    }
                }
            }
            while (i < n) ops += '-' to midOld[i++]
            while (j < m) ops += '+' to midNew[j++]
        } else {
            midOld.forEach { ops += '-' to it }
            midNew.forEach { ops += '+' to it }
        }

        for (i in oldEnd until oldLines.size) ops += ' ' to oldLines[i]
        return ops
    }
}

data class ReviewIssue(
    val code: String,
    val severity: RiskLevel,
    val messageUz: String,
)

data class ReviewReport(
    val approved: Boolean,
    val riskLevel: RiskLevel,
    val issues: List<ReviewIssue>,
    val summaryUz: String,
)

/**
 * Kod o'zgarishlarini qabul qilishdan oldin tekshiruvchi `reviewer` sub-agent qoidalar to'plami:
 * maxfiy kalitlar, "qolgan qism o'zgarmagan" degan dangasa joylar, buzilgan qavslar,
 * xavfli shell buyruqlar va haddan tashqari katta o'chirishlarni aniqlaydi.
 */
object FreeBuffReviewer {
    private val omissionPatterns = listOf(
        Regex("(?://|#)\\s*\\.{3}\\s*(rest|existing|unchanged|same|more|qolgan)", RegexOption.IGNORE_CASE),
        Regex("/\\*\\s*\\.{3}\\s*(rest|existing|unchanged|qolgan).*?\\*/", RegexOption.IGNORE_CASE),
    )

    private val codeExtensions = setOf("kt", "kts", "java", "ts", "tsx", "js", "mjs", "json")

    fun reviewPatch(
        filePath: String,
        original: String,
        updated: String,
        unifiedDiff: String = FreeBuffPatchEngine.createUnifiedDiff(filePath, original, updated),
    ): ReviewReport {
        val issues = mutableListOf<ReviewIssue>()
        val addedLines = unifiedDiff.lines()
            .filter { it.startsWith("+") && !it.startsWith("+++") }
            .map { it.removePrefix("+") }
        val addedText = addedLines.joinToString("\n")

        if (SecurityGuardrails.redactSecrets(addedText) != addedText) {
            issues += ReviewIssue(
                code = "secret_leak",
                severity = RiskLevel.CRITICAL,
                messageUz = "Yangi kod ichida API kalit yoki maxfiy token aniqlandi.",
            )
        }

        if (omissionPatterns.any { it.containsMatchIn(addedText) }) {
            issues += ReviewIssue(
                code = "lazy_omission",
                severity = RiskLevel.HIGH,
                messageUz = "Kodda tushirib qoldirilgan joy ('... existing/rest ...') bor — to'liq kod kerak.",
            )
        }

        val shellVerdict = SecurityGuardrails.scanToolCall("shell", mapOf("cmd" to addedText))
        if (!shellVerdict.allowed) {
            issues += ReviewIssue(
                code = "dangerous_shell",
                severity = RiskLevel.CRITICAL,
                messageUz = "Xavfli shell buyruq aniqlandi: ${shellVerdict.findings.joinToString(", ")}",
            )
        }

        val ext = filePath.substringAfterLast('.', "").lowercase()
        if (ext in codeExtensions) {
            val cleaned = stripStringsAndComments(updated)
            for ((open, close) in listOf('{' to '}', '(' to ')', '[' to ']')) {
                val oc = cleaned.count { it == open }
                val cc = cleaned.count { it == close }
                if (oc != cc) {
                    issues += ReviewIssue(
                        code = "unbalanced_brackets",
                        severity = RiskLevel.HIGH,
                        messageUz = "Qavslar muvozanati buzilgan: '$open'=$oc, '$close'=$cc.",
                    )
                }
            }
        }

        if (original.length >= 200 && updated.length < original.length * 0.2) {
            issues += ReviewIssue(
                code = "massive_deletion",
                severity = RiskLevel.MEDIUM,
                messageUz = "Fayl hajmining 80% dan ortig'i o'chirilmoqda — tasdiqlash tavsiya etiladi.",
            )
        }

        val maxRisk = issues.maxByOrNull { it.severity.ordinal }?.severity ?: RiskLevel.SAFE
        val approved = issues.none { it.severity == RiskLevel.CRITICAL || it.severity == RiskLevel.HIGH }
        val summary = if (approved && issues.isEmpty()) {
            "Tekshiruvdan toza o'tdi."
        } else if (approved) {
            "Ogohlantirishlar bilan qabul qilindi: ${issues.size} ta."
        } else {
            "Rad etildi (${issues.size} ta muammo): ${issues.first().messageUz}"
        }
        return ReviewReport(
            approved = approved,
            riskLevel = maxRisk,
            issues = issues,
            summaryUz = summary,
        )
    }

    private fun stripStringsAndComments(src: String): String =
        src
            .replace(Regex("\"\"\"[\\s\\S]*?\"\"\""), "\"\"")
            .replace(Regex("\"(?:\\\\.|[^\"\\\\\\n])*\""), "\"\"")
            .replace(Regex("'(?:\\\\.|[^'\\\\\\n])'"), "''")
            .replace(Regex("//.*"), "")
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
}

/**
 * Codebuff/FreeBuff ko'p agentli jamoa boshqaruvchisi:
 * vazifani `file-picker -> thinker/planner -> editor -> reviewer -> commander`
 * bosqichlariga bo'lib, EventBus orqali kuzatuv hodisalarini yuboradi.
 */
class FreeBuffOrchestrator(
    private val eventBus: EventBus = SharedEventBus.instance,
) {
    val team: List<FreeBuffAgentSpec> = listOf(
        FreeBuffAgentSpec(
            role = FreeBuffRole.FILE_PICKER,
            goalUz = "Vazifaga eng mos fayllarni tanlash va kontekstni tejash",
            allowedTools = listOf("freebuff_pick_files", "search_files", "read_file"),
        ),
        FreeBuffAgentSpec(
            role = FreeBuffRole.THINKER,
            goalUz = "Arxitektura va xavflarni chuqur tahlil qilish",
            allowedTools = listOf("read_file", "github_read_file"),
        ),
        FreeBuffAgentSpec(
            role = FreeBuffRole.PLANNER,
            goalUz = "Faylma-fayl aniq tahrir rejasini tuzish",
            allowedTools = listOf("freebuff_plan", "read_file"),
        ),
        FreeBuffAgentSpec(
            role = FreeBuffRole.EDITOR,
            goalUz = "Strict str_replace va unified diff bilan aniq tahrir qilish",
            allowedTools = listOf("freebuff_patch", "freebuff_diff"),
        ),
        FreeBuffAgentSpec(
            role = FreeBuffRole.REVIEWER,
            goalUz = "Maxfiy kalit, dangasa qisqartma va qavslarni tekshirish",
            allowedTools = listOf("freebuff_diff"),
        ),
        FreeBuffAgentSpec(
            role = FreeBuffRole.COMMANDER,
            goalUz = "Xavfsiz build va test tekshiruvlarini ishga tushirish",
            allowedTools = listOf("shell"),
        ),
    )

    fun createPlan(
        task: String,
        candidates: List<FileCandidate>,
        maxFiles: Int = 8,
        tokenBudget: Int = 12_000,
    ): FreeBuffExecutionPlan {
        val picked = FreeBuffFilePicker.pickFiles(
            query = task,
            candidates = candidates,
            maxFiles = maxFiles,
            tokenBudget = tokenBudget,
        )
        val filePaths = picked.map { it.path }
        val steps = listOf(
            FreeBuffTaskStep(
                order = 1,
                role = FreeBuffRole.FILE_PICKER,
                titleUz = "Tegishli fayllarni tanlash",
                inputSummary = "${picked.size} ta fayl tanlandi (byudjet: $tokenBudget token)",
                targetFiles = filePaths,
            ),
            FreeBuffTaskStep(
                order = 2,
                role = FreeBuffRole.PLANNER,
                titleUz = "O'zgarishlar rejasini tuzish",
                inputSummary = task.take(120),
                targetFiles = filePaths,
            ),
            FreeBuffTaskStep(
                order = 3,
                role = FreeBuffRole.EDITOR,
                titleUz = "Aniq patch va unified diff yaratish",
                inputSummary = "Strict str_replace orqali tahrirlash",
                targetFiles = filePaths,
            ),
            FreeBuffTaskStep(
                order = 4,
                role = FreeBuffRole.REVIEWER,
                titleUz = "Xavfsizlik va sifat tekshiruvi",
                inputSummary = "Secret leak, qavslar va o'chirilgan qismlarni tekshirish",
                targetFiles = filePaths,
            ),
            FreeBuffTaskStep(
                order = 5,
                role = FreeBuffRole.COMMANDER,
                titleUz = "Statik va unit testlarni bajarish",
                inputSummary = "Xavfsiz tekshiruv buyruqlari",
                targetFiles = filePaths.filter { it.contains("/test/") },
            ),
        )

        eventBus.publish(
            JarvisEventType.CUSTOM,
            source = "freebuff",
            payload = mapOf(
                "event" to "plan_created",
                "files" to picked.size.toString(),
                "task" to task.take(80),
            ),
        )

        return FreeBuffExecutionPlan(
            task = task,
            selectedFiles = picked,
            steps = steps,
            estimatedTokenBudget = picked.sumOf { it.estimatedTokens },
        )
    }
}
