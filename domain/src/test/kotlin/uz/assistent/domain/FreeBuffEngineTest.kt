package uz.assistent.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.core.EventBus
import uz.assistent.domain.core.JarvisEventType
import uz.assistent.domain.freebuff.FileCandidate
import uz.assistent.domain.freebuff.FreeBuffFilePicker
import uz.assistent.domain.freebuff.FreeBuffOrchestrator
import uz.assistent.domain.freebuff.FreeBuffPatchEngine
import uz.assistent.domain.freebuff.FreeBuffReviewer
import uz.assistent.domain.freebuff.FreeBuffRole
import uz.assistent.domain.freebuff.PatchStatus
import uz.assistent.domain.security.RiskLevel

class FreeBuffEngineTest {

    @Test
    fun filePicker_ranksRelevantFilesBlocksSecretsAndRespectsBudget() {
        val candidates = listOf(
            FileCandidate("app/build/generated/Noise.kt", sizeBytes = 500),
            FileCandidate(".env", sizeBytes = 100),
            FileCandidate("domain/src/main/kotlin/uz/assistent/domain/auth/AuthPolicy.kt", sizeBytes = 1_600),
            FileCandidate("app/src/main/kotlin/uz/assistent/app/auth/AuthViewModel.kt", sizeBytes = 2_400),
            FileCandidate("app/src/main/kotlin/uz/assistent/app/widget/Widget.kt", sizeBytes = 2_000),
            FileCandidate("local.properties", sizeBytes = 200),
        )

        val picked = FreeBuffFilePicker.pickFiles(
            query = "auth login viewmodel",
            candidates = candidates,
            maxFiles = 5,
            tokenBudget = 2_000,
        )

        assertTrue(picked.isNotEmpty())
        assertTrue(picked.none { it.path.contains(".env") || it.path.contains("local.properties") || it.path.contains("/build/") })
        assertEquals("app/src/main/kotlin/uz/assistent/app/auth/AuthViewModel.kt", picked.first().path)
    }

    @Test
    fun patchEngine_enforcesStrictUniquenessAndBuildsUnifiedDiff() {
        val source = """
            fun greet(name: String): String {
                val prefix = "Salom"
                return "${'$'}prefix, ${'$'}name!"
            }
        """.trimIndent()

        val applied = FreeBuffPatchEngine.applyStrictReplace(
            original = source,
            search = "val prefix = \"Salom\"",
            replace = "val prefix = \"Assalomu alaykum\"",
            filePath = "Greet.kt",
        )
        assertEquals(PatchStatus.APPLIED, applied.status)
        assertEquals(1, applied.addedLines)
        assertEquals(1, applied.removedLines)
        assertTrue(applied.unifiedDiff.contains("--- a/Greet.kt"))
        assertTrue(applied.unifiedDiff.contains("+++ b/Greet.kt"))
        assertTrue(applied.unifiedDiff.contains("-    val prefix = \"Salom\""))
        assertTrue(applied.unifiedDiff.contains("+    val prefix = \"Assalomu alaykum\""))

        val parsed = FreeBuffPatchEngine.parseUnifiedDiff(applied.unifiedDiff)
        assertEquals("Greet.kt", parsed.newPath)
        assertEquals(1, parsed.hunks.size)
        assertEquals(1, parsed.addedLines)
        assertEquals(1, parsed.removedLines)

        val dup = "x = 1\nx = 1\n"
        val ambiguous = FreeBuffPatchEngine.applyStrictReplace(dup, "x = 1", "x = 2", "Dup.kt")
        assertEquals(PatchStatus.AMBIGUOUS_MATCH, ambiguous.status)

        val missing = FreeBuffPatchEngine.applyStrictReplace(source, "yoq_narsa", "boshqa", "Greet.kt")
        assertEquals(PatchStatus.NOT_FOUND, missing.status)
    }

    @Test
    fun patchEngine_parsesAndAppliesSearchReplaceBlocksWithTrailingSpaceRepair() {
        val original = "val a = 1  \nval b = 2\nval c = 3"
        val llmBlocks = """
            <<<<<<< SEARCH
            val a = 1
            val b = 2
            =======
            val a = 10
            val b = 20
            >>>>>>> REPLACE
        """.trimIndent()

        val parsed = FreeBuffPatchEngine.parseSearchReplaceBlocks(llmBlocks)
        assertEquals(1, parsed.size)

        val res = FreeBuffPatchEngine.applyBlocks(original, parsed, "Nums.kt")
        assertEquals(PatchStatus.APPLIED, res.status)
        assertTrue(res.repairUsed)
        assertTrue(res.updatedContent.contains("val a = 10"))
        assertTrue(res.updatedContent.contains("val b = 20"))
        assertTrue(res.updatedContent.contains("val c = 3"))
    }

    @Test
    fun reviewer_catchesSecretsLazyOmissionUnbalancedBracketsAndApprovesCleanCode() {
        val cleanBefore = "fun sum(a: Int, b: Int): Int {\n    return a + b\n}"
        val cleanAfter = "fun sum(a: Int, b: Int): Int {\n    return a + b + 0\n}"
        val cleanReport = FreeBuffReviewer.reviewPatch("Math.kt", cleanBefore, cleanAfter)
        assertTrue(cleanReport.approved)
        assertEquals(RiskLevel.SAFE, cleanReport.riskLevel)

        val secretAfter = "fun key() = \"AIzaSyDummySecretKeyForUnitTest1234567890\""
        val secretReport = FreeBuffReviewer.reviewPatch("Cfg.kt", cleanBefore, secretAfter)
        assertFalse(secretReport.approved)
        assertTrue(secretReport.issues.any { it.code == "secret_leak" })

        val lazyAfter = "fun sum(a: Int, b: Int): Int {\n    // ... existing code unchanged\n    return a + b\n}"
        val lazyReport = FreeBuffReviewer.reviewPatch("Math.kt", cleanBefore, lazyAfter)
        assertFalse(lazyReport.approved)
        assertTrue(lazyReport.issues.any { it.code == "lazy_omission" })

        val brokenAfter = "fun sum(a: Int, b: Int): Int {\n    return a + b\n"
        val bracketReport = FreeBuffReviewer.reviewPatch("Math.kt", cleanBefore, brokenAfter)
        assertFalse(bracketReport.approved)
        assertTrue(bracketReport.issues.any { it.code == "unbalanced_brackets" })
    }

    @Test
    fun orchestrator_buildsMultiAgentPlanAndPublishesEvent() {
        val bus = EventBus()
        val events = mutableListOf<String>()
        bus.subscribe(JarvisEventType.CUSTOM) { events += it.payload["event"].orEmpty() }

        val orchestrator = FreeBuffOrchestrator(eventBus = bus)
        val plan = orchestrator.createPlan(
            task = "Ultron screenshot shield qo'shish va test yozish",
            candidates = listOf(
                FileCandidate("domain/src/main/kotlin/uz/assistent/domain/ultron/UltronEngine.kt", 6_000),
                FileCandidate("domain/src/test/kotlin/uz/assistent/domain/UltronEngineTest.kt", 4_000),
                FileCandidate("app/src/main/kotlin/uz/assistent/app/widget/Other.kt", 2_000),
            ),
        )

        assertEquals(5, plan.steps.size)
        assertEquals(FreeBuffRole.FILE_PICKER, plan.steps[0].role)
        assertEquals(FreeBuffRole.PLANNER, plan.steps[1].role)
        assertEquals(FreeBuffRole.EDITOR, plan.steps[2].role)
        assertEquals(FreeBuffRole.REVIEWER, plan.steps[3].role)
        assertEquals(FreeBuffRole.COMMANDER, plan.steps[4].role)
        assertTrue(plan.selectedFiles.isNotEmpty())
        assertTrue(events.contains("plan_created"))
    }
}
