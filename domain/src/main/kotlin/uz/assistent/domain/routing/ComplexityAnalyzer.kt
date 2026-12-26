package uz.assistent.domain.routing

/**
 * So'rov murakkablik darajasi (OpenJarvis `learning/routing/complexity.py`).
 */
enum class ComplexityTier {
    TRIVIAL,
    SIMPLE,
    MODERATE,
    COMPLEX,
    EXPERT,
}

enum class QueryDomain {
    CONVERSATIONAL,
    GENERAL,
    CODE,
    REASONING,
    TOOL_ACTION,
    MULTIMODAL,
}

data class ComplexityAssessment(
    val score: Double,
    val tier: ComplexityTier,
    val domain: QueryDomain,
    val isCasualFastPath: Boolean,
    val estimatedTokens: Int,
    val signals: List<String> = emptyList(),
)

/**
 * O'zbek, rus va ingliz tillaridagi so'rovlar uchun sof Kotlin murakkablik tahlilchisi.
 */
object ComplexityAnalyzer {
    private val casualRegex = Regex(
        "^(salom+|assalomu?\\s+alaykum|va\\s+alaykum|qalesan|qalaysiz|yaxshimisiz|rahmat|katta\\s+rahmat|ok|okay|xo'?p|hop|ha|yo'?q|hello|hi|hey|thanks|привет|спасибо|пока|xayr|bye)[!?.\\s]*$",
        RegexOption.IGNORE_CASE,
    )

    private val codeKeywords = Regex(
        "(```|\\b(fun|class|interface|def|const|let|var|import|SELECT|INSERT|UPDATE|DELETE)\\b|kotlin|python|typescript|javascript|gradle|android|docker|sql|api|bug|error|exception|stacktrace|kod|dastur|skript|funksiy|xato|kompilyat|refactor|algorithm|рефактор|код|ошибк)",
        RegexOption.IGNORE_CASE,
    )

    private val reasoningKeywords = Regex(
        "(tahlil|solishtir|isbot|reja\\s*tuz|arxitektur|strategiy|nega|sabab|hisobla|tenglama|mantiq|analyze|compare|prove|architecture|trade-?off|step\\s+by\\s+step|math|equation|сравн|докаж|архитектур|стратег|вычисл)",
        RegexOption.IGNORE_CASE,
    )

    private val toolKeywords = Regex(
        "(ilovani\\s*och|ochib\\s*ber|qo'?ng'?iroq|sms|budilnik|eslatma|taymer|ekran|bos\\b|yoz\\b|skrinshot|qidir|fayl|rasm\\s*chiz|telegram|gmail|drive|calendar|open\\s+app|set\\s+alarm|reminder|screenshot|tap\\b|scroll\\b|открой|будильник|напомн|скриншот)",
        RegexOption.IGNORE_CASE,
    )

    fun analyze(
        prompt: String,
        hasImages: Boolean = false,
        hasDocuments: Boolean = false,
        historyTurns: Int = 0,
    ): ComplexityAssessment {
        val text = prompt.trim()
        val signals = mutableListOf<String>()
        val estimatedTokens = ((text.length / 4) + (if (hasDocuments) 600 else 0) + (if (hasImages) 256 else 0))
            .coerceAtLeast(1)

        if (!hasImages && !hasDocuments && text.length < 36 && casualRegex.matches(text)) {
            return ComplexityAssessment(
                score = 0.05,
                tier = ComplexityTier.TRIVIAL,
                domain = QueryDomain.CONVERSATIONAL,
                isCasualFastPath = true,
                estimatedTokens = estimatedTokens,
                signals = listOf("casual_greeting"),
            )
        }

        var score = 0.15
        if (text.length > 120) {
            score += 0.10
            signals += "medium_length"
        }
        if (text.length > 420) {
            score += 0.18
            signals += "long_prompt"
        }
        if (text.count { it == '\n' } >= 4) {
            score += 0.12
            signals += "multi_line"
        }
        if (historyTurns >= 6) {
            score += 0.08
            signals += "deep_history"
        }

        val hasCode = codeKeywords.containsMatchIn(text)
        val hasReasoning = reasoningKeywords.containsMatchIn(text)
        val hasTool = toolKeywords.containsMatchIn(text)

        if (hasCode) {
            score += 0.28
            signals += "code"
        }
        if (hasReasoning) {
            score += 0.24
            signals += "reasoning"
        }
        if (hasTool) {
            score += 0.18
            signals += "tool_action"
        }
        if (hasImages) {
            score += 0.20
            signals += "vision"
        }
        if (hasDocuments) {
            score += 0.22
            signals += "document_rag"
        }

        val clamped = score.coerceIn(0.0, 1.0)
        val tier = when {
            clamped < 0.20 -> ComplexityTier.TRIVIAL
            clamped < 0.38 -> ComplexityTier.SIMPLE
            clamped < 0.58 -> ComplexityTier.MODERATE
            clamped < 0.78 -> ComplexityTier.COMPLEX
            else -> ComplexityTier.EXPERT
        }
        val domain = when {
            hasImages -> QueryDomain.MULTIMODAL
            hasCode -> QueryDomain.CODE
            hasTool -> QueryDomain.TOOL_ACTION
            hasReasoning -> QueryDomain.REASONING
            else -> QueryDomain.GENERAL
        }

        return ComplexityAssessment(
            score = clamped,
            tier = tier,
            domain = domain,
            isCasualFastPath = false,
            estimatedTokens = estimatedTokens,
            signals = signals,
        )
    }
}
