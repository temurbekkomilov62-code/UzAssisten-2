package uz.assistent.domain.routing

import uz.assistent.domain.intelligence.ModelCapability
import uz.assistent.domain.intelligence.ModelSpec
import uz.assistent.domain.intelligence.ModelTier

data class RoutingDecision(
    val selected: ModelSpec,
    val score: Double,
    val reason: String,
    val assessment: ComplexityAssessment,
    val ranked: List<ModelSpec>,
)

/**
 * OpenJarvis (`learning/routing/router.py`) uslubidagi evristik model yo'naltiruvchi.
 * Energiya/narx/tezlikni hisobga oladi va kod vazifalarida ixtisoslashgan `coder`
 * modellarga umumiy `code` tegli modellardan ustunlik beradi.
 */
class HeuristicRouter(
    private val preferLocal: Boolean = false,
    private val preferLowCost: Boolean = true,
) {
    fun route(
        prompt: String,
        candidates: List<ModelSpec>,
        unhealthyIds: Set<String> = emptySet(),
        hasImages: Boolean = false,
        hasDocuments: Boolean = false,
        historyTurns: Int = 0,
    ): RoutingDecision? {
        if (candidates.isEmpty()) return null
        val assessment = ComplexityAnalyzer.analyze(
            prompt = prompt,
            hasImages = hasImages,
            hasDocuments = hasDocuments,
            historyTurns = historyTurns,
        )
        val healthy = candidates.filterNot { it.id in unhealthyIds }
        val pool = healthy.ifEmpty { candidates }

        val scored = pool.map { spec ->
            spec to scoreCandidate(spec, assessment, hasImages, hasDocuments)
        }.sortedByDescending { it.second }

        val best = scored.first()
        val reason = buildString {
            append(assessment.domain.name.lowercase())
            append("/")
            append(assessment.tier.name.lowercase())
            if (best.first.isLocal) append(" · local")
            if ("coder" in best.first.tags && assessment.domain == QueryDomain.CODE) {
                append(" · specialist_coder")
            }
        }
        return RoutingDecision(
            selected = best.first,
            score = best.second,
            reason = reason,
            assessment = assessment,
            ranked = scored.map { it.first },
        )
    }

    private fun scoreCandidate(
        spec: ModelSpec,
        assessment: ComplexityAssessment,
        hasImages: Boolean,
        hasDocuments: Boolean,
    ): Double {
        var score = 0.0

        // Vision requirement
        if (hasImages) {
            score += if (ModelCapability.VISION in spec.capabilities) 50.0 else -100.0
        }
        // Document / long-context requirement
        if (hasDocuments && ModelCapability.LONG_CONTEXT in spec.capabilities) {
            score += 18.0
        }

        // Domain specialization
        when (assessment.domain) {
            QueryDomain.CODE -> {
                val isDedicatedCoder = "coder" in spec.tags || spec.id.lowercase().contains("coder")
                if (isDedicatedCoder) {
                    // Specialist coder strictly outranks generic models that merely carry the "code" capability/tag
                    score += 42.0
                } else if (ModelCapability.CODE in spec.capabilities || "code" in spec.tags) {
                    score += 16.0
                }
            }
            QueryDomain.REASONING -> {
                if (ModelCapability.REASONING in spec.capabilities || "reasoning" in spec.tags) {
                    score += 30.0
                }
            }
            QueryDomain.TOOL_ACTION -> {
                if (ModelCapability.TOOLS in spec.capabilities) {
                    score += 24.0
                }
            }
            QueryDomain.CONVERSATIONAL -> {
                if (spec.tier == ModelTier.FAST) score += 28.0
                if (spec.isLocal) score += 12.0
            }
            else -> Unit
        }

        // Tier alignment with query complexity
        score += when (assessment.tier) {
            ComplexityTier.TRIVIAL, ComplexityTier.SIMPLE -> when (spec.tier) {
                ModelTier.FAST -> 22.0
                ModelTier.BALANCED -> 10.0
                ModelTier.SPECIALIST -> 4.0
                ModelTier.STRONG -> -6.0
            }
            ComplexityTier.MODERATE -> when (spec.tier) {
                ModelTier.BALANCED -> 20.0
                ModelTier.FAST -> 12.0
                ModelTier.SPECIALIST -> 14.0
                ModelTier.STRONG -> 10.0
            }
            ComplexityTier.COMPLEX, ComplexityTier.EXPERT -> when (spec.tier) {
                ModelTier.STRONG -> 26.0
                ModelTier.SPECIALIST -> if (assessment.domain == QueryDomain.CODE) 24.0 else 12.0
                ModelTier.BALANCED -> 14.0
                ModelTier.FAST -> -4.0
            }
        }

        // Local-first & cost efficiency preferences
        if (preferLocal && spec.isLocal) score += 16.0
        if (preferLowCost) {
            if (spec.isFreeOrLocal) {
                score += 8.0
            } else {
                val avgCost = (spec.inputCostPerMillion + spec.outputCostPerMillion) / 2.0
                score -= (avgCost * 1.2).coerceAtMost(10.0)
            }
        }
        return score
    }
}
