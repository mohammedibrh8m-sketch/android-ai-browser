package com.mohammedibrahim.ai.ai

import com.mohammedibrahim.ai.ai.llm.LlmClient
import com.mohammedibrahim.ai.domain.*
import kotlinx.coroutines.delay

/** What the orchestrator accumulated while working. Verification judges this, not the agent's own claims. */
data class RunTrace(
    val steps: MutableList<StepRecord> = mutableListOf(),
    var lastPageBeforeFinalAction: Int? = null,
    val requirementsDone: MutableSet<Int> = mutableSetOf()
)

/**
 * Proof object. The ScreenshotCapturer demands one, and it can only be issued from a VERIFIED result,
 * so "screenshot without verification" is not expressible in the code.
 */
class VerifiedProof private constructor(val result: VerificationResult) {
    companion object {
        fun issue(result: VerificationResult): VerifiedProof? =
            if (result.verdict == Verdict.VERIFIED) VerifiedProof(result) else null
    }
}

/**
 * D. Verification Engine — separates "I tried" from "it worked".
 *
 * Independent signals are evaluated against freshly re-read page state (never against the agent's
 * intent). The optional LLM is a VETO ONLY: it can downgrade a verdict, never upgrade it.
 */
class VerificationEngine(
    private val visual: VisualUnderstandingEngine,
    private val llm: LlmClient?,
    private val allowPageToLlm: Boolean,
    private val strict: Boolean
) {
    private val failurePhrases = listOf(
        "failed", "error", "try again", "invalid", "incorrect", "wrong", "not allowed", "unable to", "expired",
        "فشل", "خطا", "حاول مره", "غير صحيح", "غير صالح", "خاطئ", "منتهي"
    )

    suspend fun verify(
        analysis: TaskAnalysis,
        trace: RunTrace,
        readPage: suspend () -> PageSnapshot?
    ): VerificationResult {
        val signals = mutableListOf<VerificationSignal>()

        // 1. Every requirement was acted on / confirmed, and every dispatched action was really performed.
        val reqCount = analysis.requirements.size
        val allDone = trace.requirementsDone.size >= reqCount && reqCount > 0
        val failedActions = trace.steps.filter { !it.performed }
        signals += VerificationSignal("requirements", allDone && failedActions.isEmpty(),
            "${trace.requirementsDone.size}/$reqCount done, ${failedActions.size} failed action(s)")

        // 2. Stability: read the page twice with a gap so a transient toast/spinner is not mistaken for the result.
        val first = readPage()
        delay(1500)
        val second = readPage()
        if (first == null || second == null) {
            signals += VerificationSignal("page_readable", false, "Chrome page could not be read")
            return finish(Verdict.FAILED, 0.0f, signals, "Could not re-read the page to verify the outcome.")
        }
        signals += VerificationSignal("stable", first.fingerprint == second.fingerprint,
            if (first.fingerprint == second.fingerprint) "Page settled" else "Page still changing")

        val u = visual.understand(second, null)

        // 3. Page is healthy.
        val healthy = u.kind == PageKind.CONTENT
        signals += VerificationSignal("page_healthy", healthy, "Page kind: ${u.kind}")

        // 4. Contradictions: visible failure text.
        val normText = TextNorm.normalize(u.visibleText)
        val failureHit = failurePhrases.firstOrNull { normText.contains(TextNorm.normalize(it)) }
        signals += VerificationSignal("no_failure_text", failureHit == null, failureHit?.let { "Page contains \"$it\"" } ?: "No failure wording")

        // 5. Positive evidence on the page.
        val expected = analysis.requirements.filter { it.kind == RequirementKind.EXPECT_TEXT }
        val expectedOk = expected.isNotEmpty() && expected.all { visual.containsText(u, it.value) }
        val genericHit = analysis.successSignals.firstOrNull { visual.containsText(u, it) }
        val successText = if (expected.isNotEmpty()) expectedOk else genericHit != null
        signals += VerificationSignal("success_text", successText,
            if (expected.isNotEmpty()) "Expected text ${if (expectedOk) "present" else "missing"}"
            else genericHit?.let { "Found \"$it\"" } ?: "No success wording on page")

        // 6. The last action actually changed the page (attempted != completed).
        val effect = trace.steps.lastOrNull { it.performed && !it.action.startsWith("Wait") }?.pageChanged
        signals += VerificationSignal("action_effect", effect != false, if (effect == false) "Last action had no visible effect" else "Page reacted to actions")

        val hardFail = !healthy || failureHit != null || failedActions.isNotEmpty() || effect == false
        val core = allDone && signals.first { it.name == "stable" }.passed
        val verdict = when {
            hardFail -> Verdict.FAILED
            core && successText -> Verdict.VERIFIED
            core && !strict && effect == true -> Verdict.VERIFIED
            else -> Verdict.INCONCLUSIVE
        }
        var confidence = when (verdict) {
            Verdict.VERIFIED -> if (successText) 0.9f else 0.6f
            Verdict.INCONCLUSIVE -> 0.4f
            Verdict.FAILED -> 0.1f
        }
        var summary = when (verdict) {
            Verdict.VERIFIED -> "All requirements done, page stable and healthy" + if (successText) ", success text present." else " (effect-only; strict mode off)."
            Verdict.FAILED -> "Outcome not achieved: " + signals.filter { !it.passed }.joinToString { it.name }
            Verdict.INCONCLUSIVE -> "Actions ran but the page shows no explicit proof of success. Not reporting success."
        }

        // 7. LLM veto (never an approval).
        var finalVerdict = verdict
        if (verdict == Verdict.VERIFIED && llm != null && allowPageToLlm) {
            val j = llm.chatJson(
                "You audit whether a web task was truly completed. JSON only: {\"completed\":boolean,\"reason\":string}. Be skeptical.",
                "TASK: ${analysis.originalText}\nFINAL PAGE TEXT: ${u.visibleText.replace('\n', ' ').take(1200)}", 150
            )
            if (j != null && !j.optBoolean("completed", true)) {
                finalVerdict = Verdict.INCONCLUSIVE
                confidence = 0.3f
                summary = "AI auditor vetoed success: ${j.optString("reason")}"
                signals += VerificationSignal("ai_audit", false, j.optString("reason"))
            } else if (j != null) signals += VerificationSignal("ai_audit", true, "Auditor agrees")
        }
        return finish(finalVerdict, confidence, signals, summary)
    }

    /** Cheap re-check right before the screenshot so we never photograph a page that already moved on. */
    fun stillShowsSuccess(analysis: TaskAnalysis, snap: PageSnapshot?): Boolean {
        snap ?: return false
        val u = visual.understand(snap, null)
        if (u.kind != PageKind.CONTENT) return false
        val expected = analysis.requirements.filter { it.kind == RequirementKind.EXPECT_TEXT }
        return if (expected.isNotEmpty()) expected.all { visual.containsText(u, it.value) }
        else if (strict) analysis.successSignals.any { visual.containsText(u, it) } else true
    }

    private fun finish(v: Verdict, c: Float, s: List<VerificationSignal>, summary: String) = VerificationResult(v, c, s, summary)
}
