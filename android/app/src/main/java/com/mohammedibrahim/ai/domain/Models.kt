package com.mohammedibrahim.ai.domain

import org.json.JSONArray
import org.json.JSONObject

enum class TaskCategory {
    READ_AND_CONFIRM, NAVIGATE, FORM_INPUT, SEARCH, QUIZ, CLAIM_REWARD,
    ARTIFICIAL_ENGAGEMENT, UNKNOWN
}

enum class TaskStatus {
    QUEUED, ANALYZING, RUNNING, VERIFYING, COMPLETED, COMPLETED_NO_EVIDENCE,
    FAILED, BLOCKED_POLICY, NEEDS_USER, CANCELLED
}

enum class RequirementKind { OPEN_URL, NAVIGATE_TO, TAP_LABEL, ENTER_TEXT, WAIT_SECONDS, EXPECT_TEXT }

/** One atomic, checkable thing the task asks for. */
data class Requirement(
    val kind: RequirementKind,
    val description: String,
    /** URL, label, text to type, seconds or expected text depending on [kind]. */
    val value: String,
    /** For ENTER_TEXT: the label of the field (may be blank). */
    val target: String = ""
)

data class PolicyDecision(
    val allowed: Boolean,
    val matched: List<String> = emptyList(),
    val explanation: String? = null
)

data class TaskAnalysis(
    val originalText: String,
    val category: TaskCategory,
    val summary: String,
    val keywords: List<String>,
    val requirements: List<Requirement>,
    val ambiguities: List<String>,
    val successSignals: List<String>,
    /** True when the task text itself named what success looks like. */
    val explicitSuccess: Boolean,
    val policy: PolicyDecision,
    val confidence: Float
) {
    fun toJson(): String = JSONObject().apply {
        put("category", category.name)
        put("summary", summary)
        put("confidence", confidence.toDouble())
        put("keywords", JSONArray(keywords))
        put("ambiguities", JSONArray(ambiguities))
        put("successSignals", JSONArray(successSignals))
        put("policyAllowed", policy.allowed)
        put("policyExplanation", policy.explanation ?: "")
        put("requirements", JSONArray().apply {
            requirements.forEach {
                put(JSONObject().put("kind", it.kind.name).put("description", it.description).put("value", it.value))
            }
        })
    }.toString()

    /** Human readable interpretation stored in history. */
    fun readable(): String = buildString {
        appendLine("Type: ${category.name} (confidence ${(confidence * 100).toInt()}%)")
        appendLine(summary)
        if (requirements.isNotEmpty()) {
            appendLine("Requirements:")
            requirements.forEachIndexed { i, r -> appendLine(" ${i + 1}. ${r.description}") }
        }
        if (ambiguities.isNotEmpty()) {
            appendLine("Unclear:")
            ambiguities.forEach { appendLine(" - $it") }
        }
        if (!policy.allowed) appendLine("Policy: ${policy.explanation}")
    }.trim()
}

/** A node read from Chrome's accessibility tree. Never contains password content. */
data class UiNode(
    val id: Int,
    val text: String,
    val desc: String,
    val viewId: String?,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val enabled: Boolean,
    val sensitive: Boolean,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val label: String get() = text.ifBlank { desc }
    val isBrowserChrome: Boolean get() = viewId?.startsWith("com.android.chrome:id/") == true
}

data class PageSnapshot(
    val packageName: String,
    val url: String?,
    val title: String?,
    val nodes: List<UiNode>,
    val readAtMs: Long
) {
    val visibleText: String by lazy {
        nodes.filter { !it.isBrowserChrome && !it.sensitive }
            .map { it.label }.filter { it.isNotBlank() }.joinToString("\n")
    }

    /** Digits are masked so countdown timers do not look like page changes. */
    val fingerprint: Int by lazy {
        (url.orEmpty() + "||" + nodes.filter { !it.isBrowserChrome || it.viewId?.endsWith("url_bar") == true }
            .joinToString("|") { it.label.replace(Regex("\\d+"), "#") }).hashCode()
    }
}

sealed class AgentAction {
    abstract val reason: String
    /** Index into TaskAnalysis.requirements this action works toward (if any). */
    open val reqIndex: Int? = null

    data class Click(val node: UiNode, override val reason: String, override val reqIndex: Int? = null) : AgentAction()
    data class TypeText(val node: UiNode, val text: String, override val reason: String, override val reqIndex: Int? = null) : AgentAction()
    data class Scroll(override val reason: String) : AgentAction()
    data class OpenUrl(val url: String, override val reason: String, override val reqIndex: Int? = null) : AgentAction()
    data class Wait(val millis: Long, override val reason: String, override val reqIndex: Int? = null) : AgentAction()
    data class MarkDone(override val reqIndex: Int?, override val reason: String) : AgentAction()
    data class Finish(val claim: String, override val reason: String) : AgentAction()
    data class AskUser(val question: String) : AgentAction() { override val reason get() = question }
    data class Abort(override val reason: String) : AgentAction()

    fun describe(): String = when (this) {
        is Click -> "Click \"${node.label.take(40)}\""
        is TypeText -> "Type into \"${node.label.take(30)}\""
        is Scroll -> "Scroll"
        is OpenUrl -> "Open $url"
        is Wait -> "Wait ${millis}ms"
        is MarkDone -> "Requirement already satisfied"
        is Finish -> "Finish: $claim"
        is AskUser -> "Ask user: $question"
        is Abort -> "Abort: $reason"
    }
}

enum class Verdict { VERIFIED, FAILED, INCONCLUSIVE }

data class VerificationSignal(val name: String, val passed: Boolean, val detail: String)

data class VerificationResult(
    val verdict: Verdict,
    val confidence: Float,
    val signals: List<VerificationSignal>,
    val summary: String
) {
    fun toText(): String = buildString {
        appendLine("$verdict (${(confidence * 100).toInt()}%): $summary")
        signals.forEach { appendLine(" [${if (it.passed) "x" else " "}] ${it.name}: ${it.detail}") }
    }.trim()
}

/** One executed step, kept for history and loop detection. */
data class StepRecord(
    val step: Int,
    val action: String,
    val performed: Boolean,
    val pageChanged: Boolean,
    val detail: String
) {
    fun line() = "#$step $action → ${if (performed) "dispatched" else "NOT performed"}, " +
        "${if (pageChanged) "page changed" else "no page change"}${if (detail.isNotBlank()) " ($detail)" else ""}"
}
