package com.mohammedibrahim.ai

import com.mohammedibrahim.ai.ai.*
import com.mohammedibrahim.ai.domain.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class EnginesTest {

    private val understanding = TaskUnderstandingEngine()
    private val visual = VisualUnderstandingEngine()

    private fun node(id: Int, text: String, clickable: Boolean = true, editable: Boolean = false, viewId: String? = null) =
        UiNode(id, text, "", viewId, "android.widget.Button", clickable, editable, false, true, false, 0, id * 100, 500, id * 100 + 80)

    private fun snap(vararg nodes: UiNode, url: String = "https://example.com/task") =
        PageSnapshot("com.android.chrome", url, "t", nodes.toList(), 0)

    // ---- Policy -------------------------------------------------------------------------------------------------

    @Test fun blocksLikesFollowsSubscribes() {
        listOf(
            "Like the post on Facebook", "Subscribe to our YouTube channel", "Follow the account on Instagram",
            "Watch the video and leave a comment", "اشترك في القناة", "ضع إعجاب على المنشور"
        ).forEach { assertFalse(it, EngagementPolicy.evaluate(it).allowed) }
    }

    @Test fun blocksTimedVisitTraffic() {
        assertFalse(EngagementPolicy.evaluate("Visit the page and stay for 30 seconds").allowed)
    }

    @Test fun allowsOrdinaryTasks() {
        listOf(
            "Open the Settings tab and press \"Save\"",
            "Enter the code like ABC123 in the field \"Code\"",
            "Follow the instructions below and press \"Continue\"",
            "اضغط على زر \"حفظ\""
        ).forEach { assertTrue(it, EngagementPolicy.evaluate(it).allowed) }
    }

    @Test fun neverClicksForbiddenControls() {
        assertTrue(EngagementPolicy.isForbiddenControl("Subscribe"))
        assertTrue(EngagementPolicy.isForbiddenControl("اشترك"))
        assertFalse(EngagementPolicy.isForbiddenControl("Save"))
    }

    // ---- Task understanding -------------------------------------------------------------------------------------

    @Test fun extractsUrlAndTapAndExpectedText() {
        val a = understanding.analyze("Open https://example.com/tasks then press \"Submit\" until you see \"Task completed\"")
        assertEquals(listOf(RequirementKind.OPEN_URL, RequirementKind.TAP_LABEL, RequirementKind.EXPECT_TEXT), a.requirements.map { it.kind })
        assertTrue(a.explicitSuccess)
    }

    @Test fun flagsAmbiguousInstructions() {
        val a = understanding.analyze("Do it")
        assertTrue(a.requirements.isEmpty())
        assertTrue(a.ambiguities.isNotEmpty())
    }

    // ---- Visual understanding -----------------------------------------------------------------------------------

    @Test fun ranksExactLabelFirstAndIsReliable() {
        val u = visual.understand(snap(node(1, "Cancel"), node(2, "Submit answer"), node(3, "Submit")), null)
        val ranked = visual.rank("Submit", u)
        assertEquals("Submit", ranked.first().node.label)
        assertTrue(visual.isReliable(ranked))
    }

    @Test fun ambiguousMatchesAreNotReliable() {
        val u = visual.understand(snap(node(1, "Submit form A"), node(2, "Submit form B")), null)
        assertFalse(visual.isReliable(visual.rank("Submit form", u)))
    }

    @Test fun detectsErrorAndCaptchaPages() {
        val err = visual.understand(snap(node(1, "This site can't be reached", false)), null)
        assertEquals(PageKind.ERROR, err.kind)
        val cap = visual.understand(snap(node(1, "I'm not a robot", false), node(2, "Verify", true)), null)
        assertEquals(PageKind.CAPTCHA, cap.kind)
    }

    // ---- Reasoning ----------------------------------------------------------------------------------------------

    @Test fun reasoningClicksBestMatchAndRefusesForbidden() = runBlocking {
        val r = ReasoningEngine(visual, null, false)
        val a = understanding.analyze("Press \"Save\"")
        val u = visual.understand(snap(node(1, "Save"), node(2, "Menu")), null)
        val act = r.nextAction(ReasoningContext(a, u, emptySet(), emptyList(), 0, emptySet()))
        assertTrue(act is AgentAction.Click && act.node.label == "Save")

        val b = understanding.analyze("Press \"Subscribe\"") // also blocked at policy level
        assertFalse(b.policy.allowed)
    }

    @Test fun reasoningStopsOnCaptcha() = runBlocking {
        val r = ReasoningEngine(visual, null, false)
        val a = understanding.analyze("Press \"Save\"")
        val u = visual.understand(snap(node(1, "I am not a robot", false)), null)
        assertTrue(r.nextAction(ReasoningContext(a, u, emptySet(), emptyList(), 0, emptySet())) is AgentAction.AskUser)
    }

    // ---- Verification -------------------------------------------------------------------------------------------

    private fun trace(done: Int, changed: Boolean = true) = RunTrace().apply {
        repeat(done) { requirementsDone += it }
        steps += StepRecord(1, "Click \"Submit\"", true, changed, "")
    }

    @Test fun verifiedOnlyWithSuccessTextAndEffect() = runBlocking {
        val v = VerificationEngine(visual, null, false, true)
        val a = understanding.analyze("Press \"Submit\" until you see \"Task completed\"")
        val page = snap(node(1, "Task completed", false))
        val res = v.verify(a, trace(a.requirements.size)) { page }
        assertEquals(Verdict.VERIFIED, res.verdict)
        assertNotNull(VerifiedProof.issue(res))
    }

    @Test fun neverVerifiedWhenClickHadNoEffect() = runBlocking {
        val v = VerificationEngine(visual, null, false, true)
        val a = understanding.analyze("Press \"Submit\" until you see \"Task completed\"")
        val res = v.verify(a, trace(a.requirements.size, changed = false)) { snap(node(1, "Task completed", false)) }
        assertNotEquals(Verdict.VERIFIED, res.verdict)
        assertNull(VerifiedProof.issue(res))
    }

    @Test fun failureWordingBlocksSuccess() = runBlocking {
        val v = VerificationEngine(visual, null, false, true)
        val a = understanding.analyze("Press \"Submit\" until you see \"Task completed\"")
        val res = v.verify(a, trace(a.requirements.size)) { snap(node(1, "Task completed", false), node(2, "Error: try again", false)) }
        assertEquals(Verdict.FAILED, res.verdict)
    }

    @Test fun strictModeRejectsEffectOnly() = runBlocking {
        val v = VerificationEngine(visual, null, false, true)
        val a = understanding.analyze("Press \"Continue\"")
        val res = v.verify(a, trace(a.requirements.size)) { snap(node(1, "Welcome", false)) }
        assertEquals(Verdict.INCONCLUSIVE, res.verdict)
    }
}
