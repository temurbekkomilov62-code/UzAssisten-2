package uz.assistent.data.ai

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import uz.assistent.domain.ai.ProviderInspector
import uz.assistent.domain.model.AiConfig
import uz.assistent.domain.model.DetectedProvider
import uz.assistent.domain.model.DiscoveredModel
import uz.assistent.domain.model.ProviderCapabilities
import uz.assistent.domain.tools.ApiConfigPolicy

/**
 * Asosiy AI provayderining `/models` endpointini tekshirib, mavjud modellar va ularning
 * imkoniyatlarini (Vision, Image Gen, Whisper STT, TTS, Fayl tahlili) avtomatik aniqlaydi.
 */
@Singleton
class HttpProviderInspector @Inject constructor(
    private val client: OkHttpClient,
) : ProviderInspector {

    private val json = Json { ignoreUnknownKeys = true }
    private val _capabilities = MutableStateFlow(ProviderCapabilities())
    override val capabilities: StateFlow<ProviderCapabilities> = _capabilities

    override fun detectByKey(apiKey: String): DetectedProvider? = detectProviderByKey(apiKey)

    override fun displayNameForUrl(baseUrl: String): String = providerDisplayName(baseUrl)

    override suspend fun inspect(config: AiConfig): ProviderCapabilities {
        val baseUrl = config.baseUrl.trim().trimEnd('/')
        val activeModel = config.model.trim()
        if (!config.isUsable) {
            val result = ProviderCapabilities(
                tested = true,
                isLoading = false,
                reachable = false,
                providerName = providerDisplayName(baseUrl),
                baseUrl = baseUrl,
                activeModel = activeModel,
                errorMessage = ApiConfigPolicy.ERROR_EMPTY_KEY,
            )
            _capabilities.value = result
            return result
        }

        _capabilities.value = _capabilities.value.copy(
            isLoading = true,
            providerName = providerDisplayName(baseUrl),
            baseUrl = baseUrl,
            activeModel = activeModel,
            errorMessage = "",
        )

        val inspected = withContext(Dispatchers.IO) {
            val lowerUrl = baseUrl.lowercase()
            val isGemini = GeminiCodec.isGeminiUrl(baseUrl)
            val modelsUrl = when {
                isGemini -> "${GeminiCodec.normalizeBaseUrl(baseUrl)}/models"
                lowerUrl.contains("openrouter.ai") -> "$baseUrl/models?output_modalities=all"
                else -> "$baseUrl/models"
            }

            runCatching {
                val req = Request.Builder()
                    .url(modelsUrl)
                    .apply {
                        if (config.apiKey.isNotBlank()) {
                            if (isGemini) {
                                header("x-goog-api-key", config.apiKey.trim())
                            } else {
                                header("Authorization", "Bearer ${config.apiKey.trim()}")
                            }
                        }
                        if (lowerUrl.contains("openrouter.ai")) {
                            header("X-Title", "UzAssistent")
                        }
                    }
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val serverDetail = extractErrorMessage(raw)
                        val errMsg = ApiConfigPolicy.friendlyHttpError(resp.code, serverDetail)
                        return@use ProviderCapabilities(
                            tested = true,
                            isLoading = false,
                            reachable = false,
                            providerName = providerDisplayName(baseUrl),
                            baseUrl = baseUrl,
                            activeModel = activeModel,
                            visionSupported = looksLikeVisionModel(activeModel, baseUrl),
                            toolCallingSupported = ApiConfigPolicy.supportsToolCalling(activeModel, baseUrl),
                            realtimeSupported = ApiConfigPolicy.supportsRealtimeVoice(activeModel, baseUrl),
                            imageGenModel = fallbackImageModelForHost(baseUrl),
                            sttModel = fallbackSttModelForHost(baseUrl),
                            ttsModel = fallbackTtsModelForHost(baseUrl),
                            errorMessage = errMsg,
                        )
                    }
                    parseModelsResponse(raw, config, json)
                }
            }.getOrElse { err ->
                val kind = ApiConfigPolicy.classifyThrowable(err)
                ProviderCapabilities(
                    tested = true,
                    isLoading = false,
                    reachable = false,
                    providerName = providerDisplayName(baseUrl),
                    baseUrl = baseUrl,
                    activeModel = activeModel,
                    visionSupported = looksLikeVisionModel(activeModel, baseUrl),
                    toolCallingSupported = ApiConfigPolicy.supportsToolCalling(activeModel, baseUrl),
                    realtimeSupported = ApiConfigPolicy.supportsRealtimeVoice(activeModel, baseUrl),
                    imageGenModel = fallbackImageModelForHost(baseUrl),
                    sttModel = fallbackSttModelForHost(baseUrl),
                    ttsModel = fallbackTtsModelForHost(baseUrl),
                    errorMessage = ApiConfigPolicy.friendlyNetworkError(kind),
                )
            }
        }

        _capabilities.value = inspected
        return inspected
    }

    private fun extractErrorMessage(raw: String): String = runCatching {
        val obj = json.parseToJsonElement(raw).jsonObject
        obj["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            ?: obj["message"]?.jsonPrimitive?.contentOrNull
            ?: ""
    }.getOrDefault("")

    companion object {
        fun detectProviderByKey(apiKey: String): DetectedProvider? {
            val k = apiKey.trim()
            if (k.isEmpty()) return null
            return when {
                k.startsWith("sk-apx-") -> DetectedProvider("APInex", "https://api.apinex.bond/v1", "free/deepseek-v4-flash")
                k.startsWith("sk-inc-") -> DetectedProvider("Inception Labs", "https://api.inceptionlabs.ai/v1", "mercury-2")
                k.startsWith("sk-atr-") -> DetectedProvider("Atria", "https://api.atria.ai/v1", "deepseek-v3")
                k.startsWith("sk-dal-") -> DetectedProvider("DAL", "https://api.dal.ai/v1", "deepseek-v3")
                k.startsWith("sk-or-") -> DetectedProvider("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini")
                k.startsWith("AIza") -> DetectedProvider("Google Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash")
                k.startsWith("gsk_") -> DetectedProvider("Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile")
                k.startsWith("pplx-") -> DetectedProvider("Perplexity", "https://api.perplexity.ai", "sonar")
                k.startsWith("xai-") -> DetectedProvider("xAI Grok", "https://api.x.ai/v1", "grok-3-mini")
                k.startsWith("tgp_v1_") -> DetectedProvider("Together AI", "https://api.together.xyz/v1", "meta-llama/Llama-3.3-70B-Instruct-Turbo")
                k.startsWith("fw_") -> DetectedProvider("Fireworks AI", "https://api.fireworks.ai/inference/v1", "accounts/fireworks/models/llama-v3p3-70b-instruct")
                k.startsWith("sk-") -> DetectedProvider("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini")
                else -> null
            }
        }

        fun providerDisplayName(baseUrl: String): String {
            val lower = baseUrl.lowercase()
            return when {
                lower.contains("apinex.") -> "APInex"
                lower.contains("inceptionlabs.") -> "Inception Labs"
                lower.contains("atria.") -> "Atria"
                lower.contains("dal.ai") -> "DAL"
                lower.contains("openrouter.ai") -> "OpenRouter"
                lower.contains("generativelanguage.googleapis.com") -> "Google Gemini"
                lower.contains("api.groq.com") -> "Groq"
                lower.contains("api.perplexity.ai") -> "Perplexity"
                lower.contains("api.x.ai") -> "xAI Grok"
                lower.contains("api.together.xyz") -> "Together AI"
                lower.contains("api.fireworks.ai") -> "Fireworks AI"
                lower.contains("api.openai.com") -> "OpenAI"
                uz.assistent.domain.model.VoiceConfig.isLocalUrl(baseUrl) -> "Lokal Server"
                baseUrl.isNotBlank() -> runCatching { java.net.URI(baseUrl).host }.getOrNull() ?: "Custom API"
                else -> ""
            }
        }

        fun parseModelsResponse(
            raw: String,
            config: AiConfig,
            json: Json = Json { ignoreUnknownKeys = true },
        ): ProviderCapabilities {
            val baseUrl = config.baseUrl.trim().trimEnd('/')
            val activeModel = config.model.trim()
            val lowerUrl = baseUrl.lowercase()
            val root = json.parseToJsonElement(raw).jsonObject
            val arr: JsonArray = root["data"]?.jsonArray
                ?: root["models"]?.jsonArray
                ?: JsonArray(emptyList())

            val models = arr.mapNotNull { el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                parseModelItem(obj, lowerUrl)
            }.distinctBy { it.id }

            val recommended = pickBestChatModel(models, activeModel, baseUrl)
            val activeEntry = models.firstOrNull {
                it.id.equals(recommended, ignoreCase = true) ||
                    it.id.removePrefix("models/").equals(recommended.removePrefix("models/"), ignoreCase = true)
            }

            val visionSupported = activeEntry?.supportsVision ?: looksLikeVisionModel(recommended, baseUrl)

            val imageGenModel = pickBestImageModel(models, recommended, baseUrl)
            val sttModel = pickBestSttModel(models, baseUrl)
            val ttsModel = pickBestTtsModel(models, baseUrl)

            val toolCallingSupported = activeEntry?.supportsToolCalling
                ?: ApiConfigPolicy.supportsToolCalling(recommended, baseUrl)
            val realtimeSupported = activeEntry?.supportsRealtime
                ?: ApiConfigPolicy.supportsRealtimeVoice(recommended, baseUrl)

            return ProviderCapabilities(
                tested = true,
                isLoading = false,
                reachable = true,
                providerName = providerDisplayName(baseUrl),
                baseUrl = baseUrl,
                activeModel = recommended,
                recommendedChatModel = recommended,
                visionSupported = visionSupported,
                fileReadingSupported = true,
                toolCallingSupported = toolCallingSupported,
                realtimeSupported = realtimeSupported,
                imageGenModel = imageGenModel,
                sttModel = sttModel,
                ttsModel = ttsModel,
                models = sortModelsForDisplay(models, recommended),
                errorMessage = "",
            )
        }

        private fun pickBestChatModel(
            models: List<DiscoveredModel>,
            currentModel: String,
            baseUrl: String,
        ): String {
            if (models.isEmpty()) return currentModel
            val existing = models.firstOrNull {
                it.id.equals(currentModel, ignoreCase = true) ||
                    it.id.removePrefix("models/").equals(currentModel.removePrefix("models/"), ignoreCase = true)
            }
            if (existing != null && !existing.isAudioStt && !existing.isAudioTts) {
                return existing.id
            }
            val chatCandidates = models.filter { !it.isAudioStt && !it.isAudioTts }
            if (chatCandidates.isEmpty()) return currentModel
            val preferred = listOf(
                "free/deepseek-v4-flash",
                "deepseek-v4-flash",
                "mercury-2",
                "openai/gpt-4o-mini",
                "gpt-4o-mini",
                "gemini-2.5-flash",
                "llama-3.3-70b-versatile",
                "sonar",
                "grok-3-mini",
                "claude-3.5-sonnet",
                "gpt-4o",
            )
            for (pattern in preferred) {
                chatCandidates.firstOrNull { it.id.contains(pattern, ignoreCase = true) }?.let { return it.id }
            }
            return chatCandidates.firstOrNull { it.supportsVision }?.id ?: chatCandidates.first().id
        }

        private fun parseModelItem(obj: JsonObject, lowerBaseUrl: String): DiscoveredModel? {
            val isGemini = lowerBaseUrl.contains("generativelanguage.googleapis.com")
            if (isGemini) {
                val methods = obj["supportedGenerationMethods"]?.let { el ->
                    runCatching { el.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull } }.getOrNull()
                }
                if (!methods.isNullOrEmpty() && methods.none {
                        it.equals("generateContent", ignoreCase = true) ||
                            it.equals("bidiGenerateContent", ignoreCase = true)
                    }
                ) {
                    return null
                }
            }
            val rawId = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifBlank { obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty() }
            if (rawId.isEmpty()) return null
            val cleanId = if (isGemini) {
                rawId.removePrefix("models/")
            } else {
                rawId
            }
            val displayName = obj["displayName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifBlank { obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty() }
                .ifBlank { cleanId }

            val arch = runCatching { obj["architecture"]?.jsonObject }.getOrNull()
            val topInputModalities = obj["input_modalities"]?.let { el ->
                runCatching { el.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull?.lowercase() } }.getOrNull()
            }.orEmpty()
            val archInputModalities = arch?.get("input_modalities")?.let { el ->
                runCatching { el.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull?.lowercase() } }.getOrNull()
            }.orEmpty()
            val inputModalities = archInputModalities.ifEmpty { topInputModalities }

            val topOutputModalities = obj["output_modalities"]?.let { el ->
                runCatching { el.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull?.lowercase() } }.getOrNull()
            }.orEmpty()
            val archOutputModalities = arch?.get("output_modalities")?.let { el ->
                runCatching { el.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull?.lowercase() } }.getOrNull()
            }.orEmpty()
            val outputModalities = archOutputModalities.ifEmpty { topOutputModalities }
            val modalityStr = arch?.get("modality")?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()

            val lowerId = cleanId.lowercase()

            val supportsVision = "image" in inputModalities ||
                modalityStr.substringBefore("->", "").contains("image") ||
                looksLikeVisionModel(cleanId, lowerBaseUrl)

            val supportsImageOutput = "image" in outputModalities ||
                modalityStr.substringAfter("->", "").contains("image") ||
                looksLikeImageGenModel(lowerId)

            val isAudioStt = looksLikeSttModel(lowerId)
            val isAudioTts = looksLikeTtsModel(lowerId)
            val supportsFileInput = "file" in inputModalities
            val supportedParams = obj["supported_parameters"]?.let { el ->
                runCatching { el.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull?.lowercase() } }.getOrNull()
            }.orEmpty()
            val supportedFeatures = obj["supported_features"]?.let { el ->
                runCatching { el.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull?.lowercase() } }.getOrNull()
            }.orEmpty()
            val combinedParams = supportedParams + supportedFeatures
            val apiReportedTools = if (combinedParams.isNotEmpty()) {
                "tools" in combinedParams || "function_calling" in combinedParams
            } else {
                null
            }
            val supportsToolCalling = ApiConfigPolicy.resolveToolCalling(cleanId, lowerBaseUrl, apiReportedTools)
            val supportsRealtime = ApiConfigPolicy.supportsRealtimeVoice(cleanId, lowerBaseUrl)

            return DiscoveredModel(
                id = cleanId,
                name = displayName,
                supportsVision = supportsVision,
                supportsImageOutput = supportsImageOutput,
                isAudioStt = isAudioStt,
                isAudioTts = isAudioTts,
                supportsFileInput = supportsFileInput,
                supportsToolCalling = supportsToolCalling,
                supportsRealtime = supportsRealtime,
            )
        }

        private fun sortModelsForDisplay(
            models: List<DiscoveredModel>,
            activeModel: String,
        ): List<DiscoveredModel> = models.sortedWith(
            compareByDescending<DiscoveredModel> { it.id.equals(activeModel, ignoreCase = true) }
                .thenByDescending { it.supportsImageOutput }
                .thenByDescending { it.supportsVision }
                .thenBy { it.name.lowercase() },
        )

        private fun pickBestImageModel(
            models: List<DiscoveredModel>,
            activeModel: String,
            baseUrl: String,
        ): String? {
            val imageModels = models.filter { it.supportsImageOutput }
            if (imageModels.isEmpty()) return fallbackImageModelForHost(baseUrl)

            imageModels.firstOrNull { it.id.equals(activeModel, ignoreCase = true) }?.let { return it.id }

            val preferredPatterns = listOf(
                "gemini-2.5-flash-image",
                "gemini-2.0-flash-exp-image",
                "gpt-image-1",
                "dall-e-3",
                "flux",
                "imagen",
                "grok-2-image",
            )
            for (pattern in preferredPatterns) {
                imageModels.firstOrNull { it.id.contains(pattern, ignoreCase = true) }?.let { return it.id }
            }
            return imageModels.first().id
        }

        private fun pickBestSttModel(models: List<DiscoveredModel>, baseUrl: String): String? {
            val sttModels = models.filter { it.isAudioStt }
            if (sttModels.isEmpty()) return fallbackSttModelForHost(baseUrl)
            return sttModels.firstOrNull { it.id.contains("whisper-large-v3-turbo", ignoreCase = true) }?.id
                ?: sttModels.firstOrNull { it.id.equals("whisper-1", ignoreCase = true) }?.id
                ?: sttModels.first().id
        }

        private fun pickBestTtsModel(models: List<DiscoveredModel>, baseUrl: String): String? {
            val ttsModels = models.filter { it.isAudioTts }
            if (ttsModels.isEmpty()) return fallbackTtsModelForHost(baseUrl)
            return ttsModels.firstOrNull { it.id.equals("tts-1", ignoreCase = true) }?.id
                ?: ttsModels.firstOrNull { it.id.contains("gpt-4o-mini-tts", ignoreCase = true) }?.id
                ?: ttsModels.first().id
        }

        fun looksLikeVisionModel(modelId: String, baseUrl: String = ""): Boolean {
            val m = modelId.lowercase()
            if (m.isBlank()) return false
            if (looksLikeSttModel(m) || looksLikeTtsModel(m)) return false
            if (looksLikeImageGenModel(m) && !m.contains("gemini")) return false
            return m.contains("gpt-4o") ||
                m.contains("gpt-4.1") ||
                m.contains("gpt-4-turbo") ||
                m.contains("gpt-5") ||
                m.startsWith("o1") || m.contains("/o1") ||
                m.startsWith("o3") || m.contains("/o3") ||
                m.startsWith("o4") || m.contains("/o4") ||
                m.contains("gemini") ||
                m.contains("claude-3") ||
                m.contains("claude-sonnet-4") ||
                m.contains("claude-opus-4") ||
                m.contains("claude-haiku-4") ||
                m.contains("vision") ||
                m.contains("-vl") ||
                m.contains("pixtral") ||
                m.contains("llava") ||
                m.contains("minicpm-v") ||
                m.contains("llama-4") ||
                m.contains("llama-3.2-11b") ||
                m.contains("llama-3.2-90b") ||
                m.contains("gemma-3") ||
                m.contains("grok-2-vision") ||
                m.contains("grok-3") ||
                m.contains("grok-4") ||
                baseUrl.lowercase().contains("generativelanguage.googleapis.com")
        }

        fun looksLikeImageGenModel(lowerId: String): Boolean =
            lowerId.contains("dall-e") ||
                lowerId.contains("gpt-image") ||
                lowerId.contains("flux") ||
                lowerId.contains("imagen") ||
                lowerId.contains("stable-diffusion") ||
                lowerId.contains("sdxl") ||
                lowerId.contains("grok-2-image") ||
                lowerId.contains("recraft") ||
                lowerId.contains("ideogram") ||
                lowerId.contains("seedream") ||
                lowerId.contains("riverflow") ||
                lowerId.contains("flash-image") ||
                lowerId.contains("image-preview")

        fun looksLikeSttModel(lowerId: String): Boolean =
            lowerId.contains("whisper") ||
                lowerId.contains("transcribe") ||
                lowerId.endsWith("-stt") ||
                lowerId.contains("/stt") ||
                lowerId.contains("asr")

        fun looksLikeTtsModel(lowerId: String): Boolean =
            lowerId.startsWith("tts-") ||
                lowerId.contains("/tts") ||
                lowerId.endsWith("-tts") ||
                lowerId.contains("kokoro") ||
                lowerId.contains("xtts") ||
                lowerId.contains("fish-speech")

        fun fallbackImageModelForHost(baseUrl: String): String? {
            val lower = baseUrl.lowercase()
            return when {
                lower.contains("openrouter.ai") -> "google/gemini-2.5-flash-image"
                lower.contains("api.openai.com") -> "dall-e-3"
                lower.contains("api.together.xyz") -> "black-forest-labs/FLUX.1-schnell"
                lower.contains("api.siliconflow.cn") -> "black-forest-labs/FLUX.1-schnell"
                lower.contains("api.fireworks.ai") -> "accounts/fireworks/models/flux-1-schnell-fp8"
                lower.contains("api.x.ai") -> "grok-2-image"
                lower.contains("generativelanguage.googleapis.com") -> "gemini-2.5-flash-image"
                else -> null
            }
        }

        fun fallbackSttModelForHost(baseUrl: String): String? {
            val lower = baseUrl.lowercase()
            return when {
                lower.contains("api.groq.com") -> "whisper-large-v3-turbo"
                lower.contains("api.openai.com") -> "whisper-1"
                else -> null
            }
        }

        fun fallbackTtsModelForHost(baseUrl: String): String? {
            val lower = baseUrl.lowercase()
            return when {
                lower.contains("api.openai.com") -> "tts-1"
                else -> null
            }
        }
    }
}
