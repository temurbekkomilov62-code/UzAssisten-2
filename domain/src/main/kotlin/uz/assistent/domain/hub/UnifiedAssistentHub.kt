package uz.assistent.domain.hub

import uz.assistent.domain.ai.ScreenSnapshot
import uz.assistent.domain.core.EventBus
import uz.assistent.domain.core.JarvisEventType
import uz.assistent.domain.core.SharedEventBus
import uz.assistent.domain.freebuff.FileCandidate
import uz.assistent.domain.freebuff.FreeBuffExecutionPlan
import uz.assistent.domain.freebuff.FreeBuffOrchestrator
import uz.assistent.domain.intelligence.ModelCatalog
import uz.assistent.domain.intelligence.ModelSpec
import uz.assistent.domain.routing.ComplexityAssessment
import uz.assistent.domain.routing.ComplexityAnalyzer
import uz.assistent.domain.routing.HeuristicRouter
import uz.assistent.domain.routing.QueryDomain
import uz.assistent.domain.routing.RoutingDecision
import uz.assistent.domain.security.GuardrailVerdict
import uz.assistent.domain.security.RiskLevel
import uz.assistent.domain.security.SecurityGuardrails
import uz.assistent.domain.skydive.ReflexMatch
import uz.assistent.domain.skydive.SkydiveMode
import uz.assistent.domain.skydive.SkydiveReflexEngine
import uz.assistent.domain.skydive.SkydiveRuntime
import uz.assistent.domain.tools.BlockedAppsPolicy
import uz.assistent.domain.ultron.ScreenRiskAssessment
import uz.assistent.domain.ultron.UltronSafetyShield

/**
 * 4 ta tizimni alohida bo'lib qo'ymasdan, bitta yagona miyaga birlashtiruvchi imkoniyatlar:
 * - [JARVIS_CORE]: OpenJarvis (tahlil, routing, xavfsizlik, trace, MCP)
 * - [ULTRON_DEVICE]: Ultron (ekran himoyasi, grounding, koordinata bosish, Shizuku)
 * - [SKYDIVE_LIVE]: Skydive (refleks, read-only kuzatish, vizual strelka/qadam, takeover)
 * - [FREEBUFF_CODE]: FreeBuff (ko'p agentli reja, fayl tanlagich, str_replace, diff review)
 */
enum class UnifiedCapability(val tag: String, val labelUz: String) {
    JARVIS_CORE("JARVIS", "OpenJarvis"),
    ULTRON_DEVICE("ULTRON", "Ultron"),
    SKYDIVE_LIVE("SKYDIVE", "Skydive"),
    FREEBUFF_CODE("FREEBUFF", "FreeBuff"),
}

data class ThinkingTraceStep(
    val engine: UnifiedCapability,
    val titleUz: String,
    val detailUz: String,
    val status: String = "ok",
)

data class UnifiedDispatchPlan(
    val prompt: String,
    val complexity: ComplexityAssessment,
    val routing: RoutingDecision?,
    val promptGuard: GuardrailVerdict,
    val activeCapabilities: Set<UnifiedCapability>,
    val thinkingSteps: List<ThinkingTraceStep>,
    val reflexMatch: ReflexMatch? = null,
    val screenRisk: ScreenRiskAssessment? = null,
    val codingPlan: FreeBuffExecutionPlan? = null,
    val skydiveMode: SkydiveMode = SkydiveMode.OBSERVE_ONLY,
    val takeoverActive: Boolean = false,
    val promptAugmentation: String = "",
)

/**
 * OpenJarvis + Ultron + Skydive + FreeBuff ni bitta yagona kirish nuqtasiga
 * birlashtiruvchi markaziy koordinator.
 */
class UnifiedAssistentCoordinator(
    private val eventBus: EventBus = SharedEventBus.instance,
    private val freeBuffOrchestrator: FreeBuffOrchestrator = FreeBuffOrchestrator(eventBus),
    private val availableModels: List<ModelSpec> = ModelCatalog.defaults,
) {
    fun dispatch(
        prompt: String,
        screenSnapshot: ScreenSnapshot? = null,
        repoCandidates: List<FileCandidate> = emptyList(),
        hasImages: Boolean = false,
        hasDocuments: Boolean = false,
        historyTurns: Int = 0,
        blockedPackages: Set<String> = BlockedAppsPolicy.DEFAULT_BLOCKED_PACKAGES,
        localAvailable: Boolean = false,
    ): UnifiedDispatchPlan {
        val steps = mutableListOf<ThinkingTraceStep>()
        val activeCaps = linkedSetOf(UnifiedCapability.JARVIS_CORE)

        // 1) OpenJarvis: murakkablik tahlili, xavfsizlik va model routing
        val complexity = ComplexityAnalyzer.analyze(
            prompt = prompt,
            hasImages = hasImages,
            hasDocuments = hasDocuments,
            historyTurns = historyTurns,
        )
        val promptGuard = SecurityGuardrails.scanPrompt(prompt)
        val routing = if (availableModels.isNotEmpty()) {
            HeuristicRouter(preferLocal = localAvailable).route(
                prompt = prompt,
                candidates = availableModels,
                hasImages = hasImages,
                hasDocuments = hasDocuments,
                historyTurns = historyTurns,
            )
        } else {
            null
        }
        steps += ThinkingTraceStep(
            engine = UnifiedCapability.JARVIS_CORE,
            titleUz = "So'rov tahlili (${complexity.domain.name} · ${complexity.tier.name})",
            detailUz = routing?.let { "Model: ${it.selected.displayName}" } ?: "Asosiy model tanlandi",
            status = if (promptGuard.risk == RiskLevel.SAFE) "ok" else "warn",
        )
        if (promptGuard.risk != RiskLevel.SAFE) {
            steps += ThinkingTraceStep(
                engine = UnifiedCapability.JARVIS_CORE,
                titleUz = "Xavfsizlik tekshiruvi (${promptGuard.risk.name})",
                detailUz = promptGuard.findings.joinToString(", ").ifBlank { "Tekshirildi" },
                status = if (promptGuard.allowed) "warn" else "blocked",
            )
        }

        // 2) Skydive: jonli refleks va takeover nazorati
        val skydiveCoordinator = SkydiveRuntime.coordinator
        val skydiveMode = skydiveCoordinator.mode.value
        val takeoverBefore = skydiveCoordinator.takeoverGuard.takeoverActive.value
        val reflex = SkydiveReflexEngine.evaluate(prompt, screenSnapshot)
        if (reflex != null) {
            activeCaps += UnifiedCapability.SKYDIVE_LIVE
            steps += ThinkingTraceStep(
                engine = UnifiedCapability.SKYDIVE_LIVE,
                titleUz = "Tezkor refleks: ${reflex.action.name}",
                detailUz = reflex.replyUz,
                status = "ok",
            )
        } else if (screenSnapshot != null || hasImages) {
            activeCaps += UnifiedCapability.SKYDIVE_LIVE
            steps += ThinkingTraceStep(
                engine = UnifiedCapability.SKYDIVE_LIVE,
                titleUz = "Skydive rejim: ${skydiveMode.name}",
                detailUz = if (takeoverBefore) "Foydalanuvchi boshqaruvda" else "Ekran kuzatuvi tayyor",
                status = if (takeoverBefore) "warn" else "ok",
            )
        }

        // 3) Ultron: ekran/qurilma xavfsizligi va grounding
        var screenRisk: ScreenRiskAssessment? = null
        if (screenSnapshot != null) {
            activeCaps += UnifiedCapability.ULTRON_DEVICE
            screenRisk = UltronSafetyShield.inspect(screenSnapshot, blockedPackages)
            val status = when {
                screenRisk.isBlockedApp || screenRisk.isSensitiveScreen -> "blocked"
                else -> "ok"
            }
            val detail = when {
                screenRisk.isBlockedApp -> "Bloklangan bank/to'lov ilovasi: ${screenSnapshot.activePackage}"
                screenRisk.isSensitiveScreen -> "Maxfiy ekran (${screenRisk.matchedSignals.joinToString(", ")})"
                else -> "${screenSnapshot.nodes.size} ta element tahlil qilindi"
            }
            steps += ThinkingTraceStep(
                engine = UnifiedCapability.ULTRON_DEVICE,
                titleUz = "Ultron ekran qalqoni",
                detailUz = detail,
                status = status,
            )
        }

        // 4) FreeBuff: kod/tahrir/diff vazifalari uchun ko'p agentli reja
        val isCodingTask = complexity.domain == QueryDomain.CODE || looksLikeCodingRequest(prompt)
        var codingPlan: FreeBuffExecutionPlan? = null
        if (isCodingTask && promptGuard.allowed) {
            activeCaps += UnifiedCapability.FREEBUFF_CODE
            codingPlan = freeBuffOrchestrator.createPlan(
                task = prompt,
                candidates = repoCandidates,
            )
            steps += ThinkingTraceStep(
                engine = UnifiedCapability.FREEBUFF_CODE,
                titleUz = "FreeBuff jamoa rejasi (${codingPlan.steps.size} bosqich)",
                detailUz = if (codingPlan.selectedFiles.isNotEmpty()) {
                    "Fayllar: ${codingPlan.selectedFiles.joinToString(", ") { it.path.substringAfterLast('/') }}"
                } else {
                    "file-picker → planner → editor → reviewer → commander"
                },
                status = "ok",
            )
        }

        val augmentation = buildString {
            appendLine("[YAGONA TIZIM: ${activeCaps.joinToString(" + ") { it.tag }}]")
            appendLine("Rejim: ${skydiveMode.name}${if (takeoverBefore) " (TAKEOVER_FAOL)" else ""}")
            if (screenRisk != null && (screenRisk.isBlockedApp || screenRisk.isSensitiveScreen)) {
                appendLine("XAVFSIZLIK: Maxfiy yoki bloklangan ekran — avto-bosish va skrinshotni to'xtat.")
            }
            if (reflex != null) {
                appendLine("SKYDIVE REFLEKS: ${reflex.action.name} -> ${reflex.replyUz}")
            }
            if (codingPlan != null) {
                appendLine("FREEBUFF: O'zgarishlarni strict str_replace yoki unified diff shaklida taqdim et, secret va dangasa qisqartma qoldirma.")
            }
        }.trim()

        eventBus.publish(
            type = JarvisEventType.ROUTING_DECIDED,
            source = "unified_hub",
            payload = mapOf(
                "engines" to activeCaps.joinToString(",") { it.tag },
                "domain" to complexity.domain.name,
                "tier" to complexity.tier.name,
                "blocked" to (!promptGuard.allowed).toString(),
            ),
        )

        return UnifiedDispatchPlan(
            prompt = prompt,
            complexity = complexity,
            routing = routing,
            promptGuard = promptGuard,
            activeCapabilities = activeCaps,
            thinkingSteps = steps,
            reflexMatch = reflex,
            screenRisk = screenRisk,
            codingPlan = codingPlan,
            skydiveMode = skydiveMode,
            takeoverActive = takeoverBefore,
            promptAugmentation = augmentation,
        )
    }

    private fun looksLikeCodingRequest(text: String): Boolean {
        val lower = text.lowercase()
        val keywords = listOf(
            "refactor", "diff", "patch", "bug", "xato tuzat", "kod yoz", "fayl tahrir",
            "kotlin", "compose", "typescript", "python", "gradle", "unit test", "pull request",
        )
        return keywords.any { lower.contains(it) }
    }
}

object UnifiedAssistentHub {
    val instance: UnifiedAssistentCoordinator = UnifiedAssistentCoordinator()
}

/**
 * Claude Artifacts / Gemini Canvas / Unified Diff uchun javob matnidan
 * alohida ochiladigan artifaktlarni ajratuvchi parser.
 */
enum class ExtractedArtifactKind {
    HTML,
    SVG,
    DIFF,
    CODE,
    MARKDOWN,
}

data class ExtractedArtifact(
    val title: String,
    val language: String,
    val content: String,
    val kind: ExtractedArtifactKind,
)

object ArtifactExtractor {
    private val fenceRegex = Regex("```([a-zA-Z0-9_+-]*)\\r?\\n([\\s\\S]*?)```")

    fun extract(markdown: String, minLines: Int = 3): List<ExtractedArtifact> {
        if (markdown.isBlank()) return emptyList()
        val found = mutableListOf<ExtractedArtifact>()
        fenceRegex.findAll(markdown).forEachIndexed { idx, match ->
            val rawLang = match.groupValues[1].trim().lowercase()
            val body = match.groupValues[2].trimEnd()
            val lineCount = body.lines().size
            val kind = when {
                rawLang == "html" || rawLang == "htm" || body.contains("<html", ignoreCase = true) ->
                    ExtractedArtifactKind.HTML
                rawLang == "svg" || (body.contains("<svg", ignoreCase = true) && body.contains("</svg>", ignoreCase = true)) ->
                    ExtractedArtifactKind.SVG
                rawLang == "diff" || rawLang == "patch" || (body.contains("--- ") && body.contains("+++ ") && body.contains("@@ ")) ->
                    ExtractedArtifactKind.DIFF
                rawLang == "markdown" || rawLang == "md" ->
                    ExtractedArtifactKind.MARKDOWN
                else ->
                    ExtractedArtifactKind.CODE
            }
            if (lineCount >= minLines || kind == ExtractedArtifactKind.HTML || kind == ExtractedArtifactKind.SVG || kind == ExtractedArtifactKind.DIFF) {
                val label = when (kind) {
                    ExtractedArtifactKind.HTML -> "Web Preview #${idx + 1}"
                    ExtractedArtifactKind.SVG -> "SVG Grafika #${idx + 1}"
                    ExtractedArtifactKind.DIFF -> "Kod Diff #${idx + 1}"
                    ExtractedArtifactKind.MARKDOWN -> "Hujjat #${idx + 1}"
                    ExtractedArtifactKind.CODE -> "${rawLang.uppercase().ifBlank { "KOD" }} #${idx + 1}"
                }
                found += ExtractedArtifact(
                    title = label,
                    language = rawLang.ifBlank { kind.name.lowercase() },
                    content = body,
                    kind = kind,
                )
            }
        }
        return found
    }
}
