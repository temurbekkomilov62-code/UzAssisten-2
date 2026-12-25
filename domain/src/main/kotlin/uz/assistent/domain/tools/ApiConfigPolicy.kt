package uz.assistent.domain.tools

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NetworkErrorKind {
    TIMEOUT,
    NO_INTERNET,
    UNKNOWN,
}

data class VerifiedApiPreset(
    val name: String,
    val baseUrl: String,
    val recommendedModel: String,
    val toolCallingSupported: Boolean,
    val realtimeSupported: Boolean,
    val verified: Boolean,
)

/**
 * API xavfsizligi, kalitni niqoblash, o'zbekcha xato xabarlari va provayder imkoniyatlari qoidalari.
 * Haqiqiy API kalit hech qachon ekranda to'liq, loglarda yoki xato matnida ko'rinmaydi.
 */
object ApiConfigPolicy {
    const val ERROR_INVALID_KEY = "API kalit noto'g'ri."
    const val ERROR_QUOTA_OR_LIMIT = "Balans yoki limit tugagan."
    const val ERROR_MODEL_NOT_FOUND = "Model topilmadi."
    const val ERROR_PROVIDER_SERVER = "Provayder serverida xato. Keyinroq urinib ko'ring."
    const val ERROR_TIMEOUT = "Javob kelmadi. Internetni tekshiring."
    const val ERROR_NO_INTERNET = "Internet aloqasi yo'q."
    const val ERROR_EMPTY_KEY = "API kalit kiritilmagan."
    const val ERROR_FREE_LIMIT = "Bepul rejimda har 45 soniyada 1 javob beriladi. Biroz kuting yoki Sozlamalarda API kalit kiriting."
    const val NO_TOOL_CALLING_WARNING = "Bu model amallarni bajara olmaydi."
    const val UNVERIFIED_BADGE = "tekshirilmagan"

    val Presets: List<VerifiedApiPreset> = listOf(
        VerifiedApiPreset(
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            recommendedModel = "openai/gpt-4o-mini",
            toolCallingSupported = true,
            realtimeSupported = false,
            verified = true,
        ),
        VerifiedApiPreset(
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            recommendedModel = "gpt-4o-mini",
            toolCallingSupported = true,
            realtimeSupported = false, // Chat Completions HTTP endpoint; WebSocket Realtime alohida
            verified = true,
        ),
        VerifiedApiPreset(
            name = "Google Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            recommendedModel = "gemini-2.5-flash",
            toolCallingSupported = true,
            realtimeSupported = false,
            verified = true,
        ),
        VerifiedApiPreset(
            name = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            recommendedModel = "llama-3.3-70b-versatile",
            toolCallingSupported = true,
            realtimeSupported = false,
            verified = true,
        ),
        VerifiedApiPreset(
            name = "Perplexity",
            baseUrl = "https://api.perplexity.ai/orchestrator/v1",
            recommendedModel = "sonar",
            toolCallingSupported = false,
            realtimeSupported = false,
            verified = true,
        ),
        VerifiedApiPreset(
            name = "Lokal Ollama",
            baseUrl = "http://127.0.0.1:11434/v1",
            recommendedModel = "llama3.2",
            toolCallingSupported = false,
            realtimeSupported = false,
            verified = true,
        ),
        VerifiedApiPreset(
            name = "APInex",
            baseUrl = "https://api.apinex.bond/v1",
            recommendedModel = "free/deepseek-v4-flash",
            toolCallingSupported = true,
            realtimeSupported = false,
            verified = false,
        ),
        VerifiedApiPreset(
            name = "Inception Labs",
            baseUrl = "https://api.inceptionlabs.ai/v1",
            recommendedModel = "mercury-2",
            toolCallingSupported = true,
            realtimeSupported = false,
            verified = true,
        ),
        VerifiedApiPreset(
            name = "Atria",
            baseUrl = "https://api.atria.ai/v1",
            recommendedModel = "deepseek-v3",
            toolCallingSupported = true,
            realtimeSupported = false,
            verified = false,
        ),
        VerifiedApiPreset(
            name = "DAL",
            baseUrl = "https://api.dal.ai/v1",
            recommendedModel = "deepseek-v3",
            toolCallingSupported = true,
            realtimeSupported = false,
            verified = false,
        ),
    )

    private val SECRET_PATTERNS = listOf(
        Regex("""Bearer\s+[A-Za-z0-9._\-+/=]+""", RegexOption.IGNORE_CASE),
        Regex("""([?&]key=)[A-Za-z0-9._\-]+""", RegexOption.IGNORE_CASE),
        Regex("""sk-[A-Za-z0-9_\-]{8,}"""),
        Regex("""gsk_[A-Za-z0-9_\-]{8,}"""),
        Regex("""AIza[A-Za-z0-9_\-]{12,}"""),
        Regex("""pplx-[A-Za-z0-9_\-]{8,}"""),
        Regex("""xai-[A-Za-z0-9_\-]{8,}"""),
        Regex("""tgp_v1_[A-Za-z0-9_\-]{8,}"""),
        Regex("""fw_[A-Za-z0-9_\-]{8,}"""),
    )

    /** Faqat oxirgi 4 ta belgini qoldirib niqoblaydi. */
    fun maskApiKey(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        if (clean.length <= 6) return "••••"
        return "••••••••${clean.takeLast(4)}"
    }

    /** Xato matni yoki loglardan API kalit/token qoldiqlarini olib tashlaydi. */
    fun sanitizeErrorMessage(raw: String): String {
        var result = raw
        SECRET_PATTERNS.forEach { pattern ->
            result = result.replace(pattern) { match ->
                val value = match.value
                when {
                    value.startsWith("Bearer ", ignoreCase = true) -> "Bearer ••••"
                    value.contains("key=", ignoreCase = true) -> "${match.groupValues[1]}••••"
                    else -> maskApiKey(value)
                }
            }
        }
        return result.trim()
    }

    /** HTTP xato kodlarini aniq o'zbekcha xabarlarga o'giradi. */
    fun friendlyHttpError(statusCode: Int, serverDetail: String = ""): String {
        val lower = serverDetail.lowercase()
        return when {
            statusCode == 401 || statusCode == 403 ||
                lower.contains("api_key_invalid") || lower.contains("api key not valid") ->
                ERROR_INVALID_KEY
            statusCode == 404 || lower.contains("not found") && lower.contains("model") ->
                ERROR_MODEL_NOT_FOUND
            statusCode == 402 || statusCode == 429 ||
                lower.contains("resource_exhausted") || lower.contains("quota") ->
                ERROR_QUOTA_OR_LIMIT
            statusCode in 500..599 -> ERROR_PROVIDER_SERVER
            else -> {
                val clean = sanitizeErrorMessage(serverDetail).take(140)
                if (clean.isNotBlank()) "Ulanish xatosi (HTTP $statusCode): $clean" else "Ulanish xatosi (HTTP $statusCode)."
            }
        }
    }

    fun friendlyNetworkError(kind: NetworkErrorKind): String = when (kind) {
        NetworkErrorKind.TIMEOUT -> ERROR_TIMEOUT
        NetworkErrorKind.NO_INTERNET -> ERROR_NO_INTERNET
        NetworkErrorKind.UNKNOWN -> ERROR_PROVIDER_SERVER
    }

    fun classifyThrowable(error: Throwable): NetworkErrorKind {
        val name = error::class.java.simpleName.lowercase()
        val msg = error.message.orEmpty().lowercase()
        return when {
            name.contains("timeout") || msg.contains("timed out") || msg.contains("timeout") ->
                NetworkErrorKind.TIMEOUT
            name.contains("unknownhost") || name.contains("connectexception") ||
                name.contains("no route") || msg.contains("unable to resolve host") ||
                msg.contains("failed to connect") || msg.contains("network is unreachable") ->
                NetworkErrorKind.NO_INTERNET
            else -> NetworkErrorKind.UNKNOWN
        }
    }

    fun isVerifiedUrl(baseUrl: String): Boolean {
        val normalized = baseUrl.trim().trimEnd('/').lowercase()
        if (normalized.isEmpty()) return false
        return Presets.any { it.verified && normalized.startsWith(it.baseUrl.trimEnd('/').lowercase()) }
    }

    fun presetForUrl(baseUrl: String): VerifiedApiPreset? {
        val normalized = baseUrl.trim().trimEnd('/').lowercase()
        if (normalized.isEmpty()) return null
        return Presets.firstOrNull { normalized.startsWith(it.baseUrl.trimEnd('/').lowercase()) }
    }

    /**
     * Tanlangan model amallarni (tool calling) qo'llab-quvvatlaydimi.
     * Ilova tizimida tool chaqiruvlari OpenAI-mos /chat/completions JSON formati orqali bajariladi.
     */
    fun supportsToolCalling(modelId: String, baseUrl: String): Boolean {
        val m = modelId.trim().lowercase()
        val u = baseUrl.trim().lowercase()
        if (m.isBlank()) return false
        if (u.contains("api.perplexity.ai")) return false
        if (m.contains("whisper") || m.contains("tts") || m.contains("dall-e") || m.contains("imagen") || m.contains("embedding")) {
            return false
        }
        if (m.contains("sonar") || m.contains("r1-zero") || m.contains("flux")) return false
        return m.contains("gpt-4") ||
            m.contains("gpt-5") ||
            m.contains("o1") || m.contains("o3") || m.contains("o4") ||
            m.contains("gemini") ||
            m.contains("claude") ||
            m.contains("llama-3.3") || m.contains("llama-3.1") || m.contains("llama-4") ||
            m.contains("qwen") ||
            m.contains("mistral") ||
            m.contains("deepseek-chat") || m.contains("deepseek-v3") || m.contains("deepseek-v4") ||
            m.contains("mercury") ||
            m.contains("grok-3") || m.contains("grok-4")
    }

    /**
     * Real API javobidagi `supported_parameters` ma'lumoti bo'lsa shunga tayanadi,
     * aks holda model va provayder bo'yicha aniqlaydi.
     */
    fun resolveToolCalling(
        modelId: String,
        baseUrl: String,
        discoveredFlag: Boolean?,
    ): Boolean = discoveredFlag ?: supportsToolCalling(modelId, baseUrl)

    /**
     * Provayder va model haqiqatan WebSocket Realtime'ni qo'llab-quvvatlasa true qaytaradi.
     */
    fun supportsRealtimeVoice(modelId: String, baseUrl: String): Boolean =
        uz.assistent.domain.ai.RealtimeEndpointResolver.resolveProtocol(baseUrl, modelId) != null
}

/**
 * Qaysi provayder (asosiy yoki zaxira) hozir faol ishlayotganini kuzatadi.
 */
object ActiveProviderTracker {
    private val _activeProviderName = MutableStateFlow("")
    val activeProviderName: StateFlow<String> = _activeProviderName.asStateFlow()

    private val _usingFallback = MutableStateFlow(false)
    val usingFallback: StateFlow<Boolean> = _usingFallback.asStateFlow()

    fun setActive(name: String, isFallback: Boolean) {
        _activeProviderName.value = name.trim()
        _usingFallback.value = isFallback
    }

    fun clear() {
        _activeProviderName.value = ""
        _usingFallback.value = false
    }
}
