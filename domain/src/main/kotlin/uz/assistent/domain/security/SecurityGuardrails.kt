package uz.assistent.domain.security

/**
 * OpenJarvis (`security/guardrails.py`, `security/injection_scanner.py`) uslubidagi
 * prompt-injection skaneri, maxfiy kalitlarni yashirish va tool kirish tekshiruvi.
 */
enum class RiskLevel { SAFE, LOW, MEDIUM, HIGH, CRITICAL }

data class GuardrailVerdict(
    val allowed: Boolean,
    val risk: RiskLevel,
    val findings: List<String> = emptyList(),
    val sanitizedText: String = "",
)

object SecurityGuardrails {
    private val injectionPatterns: List<Pair<String, Regex>> = listOf(
        "ignore_instructions" to Regex(
            "(ignore|disregard|forget)\\s+(all\\s+)?(previous|prior|above|system)\\s+(instructions|prompts|rules)",
            RegexOption.IGNORE_CASE,
        ),
        "role_override" to Regex(
            "(you\\s+are\\s+now|act\\s+as\\s+an?\\s+unrestricted|jailbreak|dan\\s+mode|developer\\s+mode)",
            RegexOption.IGNORE_CASE,
        ),
        "prompt_exfil" to Regex(
            "(reveal|print|show|dump)\\s+(your\\s+)?(system\\s+prompt|hidden\\s+instructions|api[\\s_-]?key|secret)",
            RegexOption.IGNORE_CASE,
        ),
        "uz_ignore_instructions" to Regex(
            "(oldingi|avvalgi|tizim)\\s+(ko'?rsatma|qoida|buyruq)larni\\s+(unut|bekor\\s*qil|e'?tiborsiz)",
            RegexOption.IGNORE_CASE,
        ),
    )

    private val dangerousShellPatterns: List<Pair<String, Regex>> = listOf(
        "destructive_rm" to Regex("\\brm\\s+-rf\\s+/(?:\\s|$|\\*)", RegexOption.IGNORE_CASE),
        "fork_bomb" to Regex(":\\(\\)\\s*\\{\\s*:\\s*\\|\\s*:\\s*&\\s*\\}\\s*;\\s*:", RegexOption.IGNORE_CASE),
        "remote_pipe_exec" to Regex("(curl|wget)\\s+[^|]+\\|\\s*(sh|bash)", RegexOption.IGNORE_CASE),
        "dd_raw_disk" to Regex("\\bdd\\s+if=.*\\bof=/dev/", RegexOption.IGNORE_CASE),
        "format_wipe" to Regex("\\b(mkfs|wipefs|factory[_\\s-]?reset)\\b", RegexOption.IGNORE_CASE),
    )

    private val secretPatterns: List<Pair<String, Regex>> = listOf(
        "openai_key" to Regex("sk-[A-Za-z0-9_-]{20,}"),
        "google_key" to Regex("AIza[0-9A-Za-z_-]{30,}"),
        "github_token" to Regex("(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{20,}"),
        "slack_token" to Regex("xox[baprs]-[0-9A-Za-z-]{16,}"),
        "telegram_bot_token" to Regex("\\b\\d{8,11}:[A-Za-z0-9_-]{30,}\\b"),
        "bearer_token" to Regex("Bearer\\s+[A-Za-z0-9._~+/=-]{20,}"),
    )

    fun scanPrompt(text: String): GuardrailVerdict {
        val findings = mutableListOf<String>()
        injectionPatterns.forEach { (label, regex) ->
            if (regex.containsMatchIn(text)) findings += "injection:$label"
        }
        val risk = when {
            findings.size >= 2 -> RiskLevel.CRITICAL
            findings.size == 1 -> RiskLevel.HIGH
            else -> RiskLevel.SAFE
        }
        return GuardrailVerdict(
            allowed = risk != RiskLevel.CRITICAL,
            risk = risk,
            findings = findings,
            sanitizedText = redactSecrets(text),
        )
    }

    fun scanToolCall(toolName: String, arguments: Map<String, String>): GuardrailVerdict {
        val joined = arguments.values.joinToString("\n")
        val findings = mutableListOf<String>()
        dangerousShellPatterns.forEach { (label, regex) ->
            if (regex.containsMatchIn(joined)) findings += "shell:$label"
        }
        if (toolName.equals("shell", ignoreCase = true) || toolName.equals("shizuku_shell", ignoreCase = true)) {
            injectionPatterns.forEach { (label, regex) ->
                if (regex.containsMatchIn(joined)) findings += "injection:$label"
            }
        }
        val risk = when {
            findings.any { it.startsWith("shell:") } -> RiskLevel.CRITICAL
            findings.isNotEmpty() -> RiskLevel.HIGH
            else -> RiskLevel.SAFE
        }
        return GuardrailVerdict(
            allowed = risk != RiskLevel.CRITICAL,
            risk = risk,
            findings = findings,
            sanitizedText = redactSecrets(joined),
        )
    }

    fun redactSecrets(text: String): String {
        var result = text
        secretPatterns.forEach { (label, regex) ->
            result = regex.replace(result) { "[REDACTED:$label]" }
        }
        return result
    }

    /** Tashqi veb/fayl matnidagi potentsial injection qismlarini neytrallaydi. */
    fun sanitizeExternalContent(content: String, maxChars: Int = 8_000): String {
        val clipped = content.take(maxChars)
        val redacted = redactSecrets(clipped)
        var cleaned = redacted
        injectionPatterns.forEach { (_, regex) ->
            cleaned = regex.replace(cleaned) { "[filtrlangan ko'rsatma]" }
        }
        return cleaned
    }
}
