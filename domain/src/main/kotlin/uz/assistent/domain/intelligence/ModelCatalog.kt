package uz.assistent.domain.intelligence

/**
 * Model imkoniyatlari va narx/tezlik profili (OpenJarvis `intelligence/model_catalog.py`).
 */
enum class ModelTier { FAST, BALANCED, STRONG, SPECIALIST }

enum class ModelCapability {
    CHAT,
    TOOLS,
    VISION,
    CODE,
    REASONING,
    LONG_CONTEXT,
    LOCAL,
}

data class ModelSpec(
    val id: String,
    val provider: String,
    val displayName: String,
    val tier: ModelTier,
    val contextWindow: Int = 32_000,
    val capabilities: Set<ModelCapability> = setOf(ModelCapability.CHAT),
    val tags: Set<String> = emptySet(),
    val inputCostPerMillion: Double = 0.0,
    val outputCostPerMillion: Double = 0.0,
    val isLocal: Boolean = false,
) {
    val isFreeOrLocal: Boolean
        get() = isLocal || (inputCostPerMillion == 0.0 && outputCostPerMillion == 0.0)
}

/**
 * Keng tarqalgan lokal (Ollama/Termux) va bulut modellarining tayyor katalogi.
 */
object ModelCatalog {
    val defaults: List<ModelSpec> = listOf(
        ModelSpec(
            id = "gemini-2.5-flash",
            provider = "google",
            displayName = "Gemini 2.5 Flash",
            tier = ModelTier.FAST,
            contextWindow = 1_000_000,
            capabilities = setOf(
                ModelCapability.CHAT,
                ModelCapability.TOOLS,
                ModelCapability.VISION,
                ModelCapability.CODE,
                ModelCapability.LONG_CONTEXT,
            ),
            tags = setOf("fast", "multimodal", "general"),
            inputCostPerMillion = 0.15,
            outputCostPerMillion = 0.60,
        ),
        ModelSpec(
            id = "gemini-2.5-pro",
            provider = "google",
            displayName = "Gemini 2.5 Pro",
            tier = ModelTier.STRONG,
            contextWindow = 1_000_000,
            capabilities = setOf(
                ModelCapability.CHAT,
                ModelCapability.TOOLS,
                ModelCapability.VISION,
                ModelCapability.CODE,
                ModelCapability.REASONING,
                ModelCapability.LONG_CONTEXT,
            ),
            tags = setOf("reasoning", "code", "general"),
            inputCostPerMillion = 1.25,
            outputCostPerMillion = 10.0,
        ),
        ModelSpec(
            id = "gpt-4o-mini",
            provider = "openai",
            displayName = "GPT-4o mini",
            tier = ModelTier.FAST,
            contextWindow = 128_000,
            capabilities = setOf(ModelCapability.CHAT, ModelCapability.TOOLS, ModelCapability.VISION, ModelCapability.CODE),
            tags = setOf("fast", "general"),
            inputCostPerMillion = 0.15,
            outputCostPerMillion = 0.60,
        ),
        ModelSpec(
            id = "gpt-4o",
            provider = "openai",
            displayName = "GPT-4o",
            tier = ModelTier.STRONG,
            contextWindow = 128_000,
            capabilities = setOf(ModelCapability.CHAT, ModelCapability.TOOLS, ModelCapability.VISION, ModelCapability.CODE),
            tags = setOf("general", "multimodal"),
            inputCostPerMillion = 2.50,
            outputCostPerMillion = 10.0,
        ),
        ModelSpec(
            id = "claude-3-7-sonnet",
            provider = "anthropic",
            displayName = "Claude 3.7 Sonnet",
            tier = ModelTier.STRONG,
            contextWindow = 200_000,
            capabilities = setOf(
                ModelCapability.CHAT,
                ModelCapability.TOOLS,
                ModelCapability.VISION,
                ModelCapability.CODE,
                ModelCapability.REASONING,
            ),
            tags = setOf("reasoning", "code", "agent"),
            inputCostPerMillion = 3.00,
            outputCostPerMillion = 15.0,
        ),
        ModelSpec(
            id = "qwen2.5-coder:7b",
            provider = "ollama",
            displayName = "Qwen 2.5 Coder 7B (Local)",
            tier = ModelTier.SPECIALIST,
            contextWindow = 32_768,
            capabilities = setOf(ModelCapability.CHAT, ModelCapability.CODE, ModelCapability.LOCAL),
            tags = setOf("coder", "code", "local"),
            isLocal = true,
        ),
        ModelSpec(
            id = "llama3.2:3b",
            provider = "ollama",
            displayName = "Llama 3.2 3B (Local)",
            tier = ModelTier.FAST,
            contextWindow = 128_000,
            capabilities = setOf(ModelCapability.CHAT, ModelCapability.LOCAL),
            tags = setOf("fast", "local", "general"),
            isLocal = true,
        ),
        ModelSpec(
            id = "deepseek-r1:8b",
            provider = "ollama",
            displayName = "DeepSeek R1 8B (Local)",
            tier = ModelTier.BALANCED,
            contextWindow = 64_000,
            capabilities = setOf(ModelCapability.CHAT, ModelCapability.REASONING, ModelCapability.CODE, ModelCapability.LOCAL),
            tags = setOf("reasoning", "local"),
            isLocal = true,
        ),
    )

    fun lookup(modelId: String): ModelSpec? {
        val norm = modelId.trim().lowercase().substringAfterLast('/')
        return defaults.firstOrNull { spec ->
            spec.id.lowercase() == norm || norm.startsWith(spec.id.lowercase().substringBefore(':'))
        }
    }

    fun inferFromId(modelId: String, provider: String = "custom"): ModelSpec {
        lookup(modelId)?.let { return it }
        val lower = modelId.trim().lowercase()
        val isLocal = provider.equals("ollama", ignoreCase = true) ||
            provider.equals("termux", ignoreCase = true) ||
            lower.contains("llama.cpp")
        val isCoder = Regex("coder|codestral|devstral|starcoder|deepseek-coder").containsMatchIn(lower)
        val isReasoning = Regex("\\br1\\b|\\bo1\\b|\\bo3\\b|reason|thinking").containsMatchIn(lower)
        val isFast = Regex("flash|mini|nano|haiku|instant|tiny|3b|4b").containsMatchIn(lower)
        val isStrong = Regex("\\bpro\\b|opus|sonnet|gpt-5|gpt-4o(?!-mini)|70b|405b").containsMatchIn(lower)

        val caps = buildSet {
            add(ModelCapability.CHAT)
            if (isLocal) add(ModelCapability.LOCAL)
            if (isCoder) add(ModelCapability.CODE)
            if (isReasoning) add(ModelCapability.REASONING)
            if (isStrong || lower.contains("flash") || lower.contains("mini")) add(ModelCapability.TOOLS)
        }
        val tags = buildSet {
            if (isCoder) {
                add("coder")
                add("code")
            }
            if (isReasoning) add("reasoning")
            if (isFast) add("fast")
            if (isLocal) add("local")
            if (!isCoder) add("general")
        }
        val tier = when {
            isCoder -> ModelTier.SPECIALIST
            isStrong -> ModelTier.STRONG
            isFast -> ModelTier.FAST
            else -> ModelTier.BALANCED
        }
        return ModelSpec(
            id = modelId,
            provider = provider,
            displayName = modelId.substringAfterLast('/'),
            tier = tier,
            capabilities = caps,
            tags = tags,
            isLocal = isLocal,
        )
    }
}
