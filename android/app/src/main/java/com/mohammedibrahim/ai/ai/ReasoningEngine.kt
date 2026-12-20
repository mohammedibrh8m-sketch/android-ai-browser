package com.mohammedibrahim.ai.ai

import com.mohammedibrahim.ai.ai.llm.LlmClient
import com.mohammedibrahim.ai.domain.*

data class ReasoningContext(
    val analysis: TaskAnalysis,
    val understanding: PageUnderstanding,
    val done: Set<Int>,
    val history: List<StepRecord>,
    val scrollsSoFar: Int,
    val waitedSoFar: Set<Int>
)

/**
 * C. Reasoning Engine — decides the single next action.
 *
 * Local-first planner (free, offline, deterministic). The LLM is consulted ONLY when the local planner
 * is stuck (needs the user / ambiguous) or the task had no recognisable steps, and ONLY if the user
 * allowed page text to be sent. This keeps API cost and latency low. Whatever the model proposes is
 * validated against real nodes and the engagement policy before it becomes an action.
 */
class ReasoningEngine(
    private val visual: VisualUnderstandingEngine,
    private val llm: LlmClient?,
    private val allowPageToLlm: Boolean
) {
    suspend fun nextAction(ctx: ReasoningContext): AgentAction {
        val local = planLocally(ctx)
        val stuck = local is AgentAction.AskUser || (ctx.analysis.requirements.isEmpty() && local is AgentAction.Finish)
        if (llm != null && allowPageToLlm && stuck && ctx.understanding.kind == PageKind.CONTENT) {
            askLlm(ctx)?.let { return it }
        }
        if (ctx.analysis.requirements.isEmpty() && local is AgentAction.Finish) {
            return AgentAction.AskUser("I could not extract concrete steps from this task. Please rewrite the instruction with the exact button names in quotes.")
        }
        return local
    }

    private fun planLocally(ctx: ReasoningContext): AgentAction {
        val u = ctx.understanding
        when (u.kind) {
            PageKind.ERROR -> return AgentAction.Abort(u.detail ?: "Page error")
            PageKind.CAPTCHA, PageKind.LOGIN_REQUIRED -> return AgentAction.AskUser(u.detail ?: "User action required")
            PageKind.LOADING -> return AgentAction.Wait(1500, "Page is loading; waiting instead of acting.")
            PageKind.EMPTY -> {
                return if (ctx.history.takeLast(3).count { it.action.startsWith("Wait") } >= 3)
                    AgentAction.AskUser("The page exposes no readable content to the accessibility service. Chrome integration cannot see this page.")
                else AgentAction.Wait(1500, "No readable content yet; waiting.")
            }
            PageKind.CONTENT -> Unit
        }

        val reqs = ctx.analysis.requirements
        for ((i, r) in reqs.withIndex()) {
            if (i in ctx.done) continue
            when (r.kind) {
                RequirementKind.OPEN_URL -> {
                    val host = runCatching { java.net.URI(r.value).host }.getOrNull().orEmpty()
                    return if (host.isNotBlank() && (u.url ?: "").contains(host, ignoreCase = true))
                        AgentAction.MarkDone(i, "Already on $host.")
                    else AgentAction.OpenUrl(r.value, "Task requires opening ${r.value}.", i)
                }
                RequirementKind.TAP_LABEL, RequirementKind.NAVIGATE_TO -> {
                    val ranked = visual.rank(r.value, u)
                    return when {
                        visual.isReliable(ranked) -> guarded(AgentAction.Click(ranked[0].node, "Best match for \"${r.value}\" (score ${"%.2f".format(ranked[0].score)}).", i))
                        ranked.size > 1 -> AgentAction.AskUser("Several controls look like \"${r.value}\": ${ranked.take(3).joinToString { "\"${it.node.label.take(30)}\"" }}. Which one?")
                        ctx.scrollsSoFar < 6 -> AgentAction.Scroll("\"${r.value}\" is not visible yet; scrolling to look for it.")
                        else -> AgentAction.AskUser("I cannot find a control labelled \"${r.value}\" on this page.")
                    }
                }
                RequirementKind.ENTER_TEXT -> {
                    val field = visual.findField(r.target, u)
                        ?: return if (ctx.scrollsSoFar < 4) AgentAction.Scroll("Input field not visible; scrolling.")
                        else AgentAction.AskUser("I cannot identify the input field${if (r.target.isNotBlank()) " \"${r.target}\"" else ""}.")
                    return AgentAction.TypeText(field, r.value, "Fill field \"${field.label.take(30)}\".", i)
                }
                RequirementKind.WAIT_SECONDS -> {
                    if (i in ctx.waitedSoFar) return AgentAction.MarkDone(i, "Wait finished.")
                    return AgentAction.Wait(r.value.toLong() * 1000, "Task says to wait ${r.value}s.", i)
                }
                RequirementKind.EXPECT_TEXT -> {
                    if (visual.containsText(u, r.value)) return AgentAction.MarkDone(i, "Expected text \"${r.value}\" is on the page.")
                    // Not there yet: it may need the previous actions to take effect.
                    val waits = ctx.history.takeLast(4).count { it.action.startsWith("Wait") }
                    return if (waits < 3) AgentAction.Wait(2000, "Waiting for \"${r.value}\" to appear.")
                    else AgentAction.Finish("All steps executed", "Expected text never appeared; verification will decide.")
                }
            }
        }
        return AgentAction.Finish("All ${reqs.size} requirement(s) executed", "Every requirement has been performed; handing over to verification.")
    }

    private fun guarded(a: AgentAction.Click): AgentAction =
        if (EngagementPolicy.isForbiddenControl(a.node.label))
            AgentAction.Abort("Refused to press \"${a.node.label}\": engagement controls are never automated.")
        else a

    private suspend fun askLlm(ctx: ReasoningContext): AgentAction? {
        val system = "You control an Android Chrome agent via accessibility nodes. Choose ONE next action for the task. " +
            "Reply JSON only: {\"action\":\"click|type|scroll|wait|finish|ask_user\",\"node\":number,\"text\":string,\"reason\":string}. " +
            "Use only node ids listed. Never click like/follow/subscribe/comment/rate controls. If unsure choose ask_user. " +
            "Choose finish only if the task's outcome is already visible on the page."
        val user = "TASK: ${ctx.analysis.originalText}\nRECENT STEPS: ${ctx.history.takeLast(4).joinToString(" | ") { it.action }}\n" +
            "PAGE:\n${visual.compactForLlm(ctx.understanding)}"
        val j = llm?.chatJson(system, user, 200) ?: return null
        val reason = j.optString("reason", "LLM decision")
        val all = ctx.understanding.interactive + ctx.understanding.editable
        val node = all.firstOrNull { it.id == j.optInt("node", -1) }
        return when (j.optString("action")) {
            "click" -> node?.let { guarded(AgentAction.Click(it, "LLM: $reason")) }
            "type" -> node?.takeIf { it.editable && !it.sensitive }?.let { AgentAction.TypeText(it, j.optString("text"), "LLM: $reason") }
            "scroll" -> AgentAction.Scroll("LLM: $reason")
            "wait" -> AgentAction.Wait(2000, "LLM: $reason")
            "finish" -> AgentAction.Finish("LLM judged the outcome visible", reason)
            "ask_user" -> AgentAction.AskUser(reason)
            else -> null
        }
    }
}
