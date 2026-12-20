package com.mohammedibrahim.ai.browser

import android.content.Context
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.mohammedibrahim.ai.ai.EngagementPolicy
import com.mohammedibrahim.ai.domain.AgentAction
import com.mohammedibrahim.ai.domain.TextNorm
import kotlinx.coroutines.delay

data class ExecResult(val performed: Boolean, val detail: String = "")

/**
 * Performs ONE action through the accessibility API. "performed = true" only means the system accepted
 * the action; whether it had the desired effect is decided later by comparing page state and by the
 * Verification Engine. No coordinates, no gesture injection: only semantic node actions.
 */
class ActionExecutor(private val context: Context, private val reader: PageReader) {

    suspend fun execute(a: AgentAction): ExecResult = when (a) {
        is AgentAction.Click -> click(a)
        is AgentAction.TypeText -> type(a)
        is AgentAction.Scroll -> scroll()
        is AgentAction.OpenUrl -> if (ChromeLauncher.open(context, a.url)) ExecResult(true) else ExecResult(false, "Chrome could not be launched")
        is AgentAction.Wait -> { delay(a.millis); ExecResult(true) }
        is AgentAction.MarkDone -> ExecResult(true)
        is AgentAction.Finish, is AgentAction.AskUser, is AgentAction.Abort -> ExecResult(false, "Not an executable action")
    }

    private fun click(a: AgentAction.Click): ExecResult {
        // Last line of defence, independent of the planner.
        if (EngagementPolicy.isForbiddenControl(a.node.label)) return ExecResult(false, "Policy: engagement control refused")
        val n = reader.node(a.node.id) ?: return ExecResult(false, "Node is no longer available")
        if (!n.refresh()) return ExecResult(false, "Node disappeared")
        val current = n.text?.toString().orEmpty().ifBlank { n.contentDescription?.toString().orEmpty() }
        if (TextNorm.similarity(a.node.label, current) < 0.8f) return ExecResult(false, "Control changed before the click")
        var target: AccessibilityNodeInfo? = n
        var hops = 0
        while (target != null && !target.isClickable && hops < 6) { target = target.parent; hops++ }
        val ok = target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
        return ExecResult(ok, if (ok) "" else "No clickable element accepted the click")
    }

    private fun type(a: AgentAction.TypeText): ExecResult {
        val n = reader.node(a.node.id) ?: return ExecResult(false, "Field is no longer available")
        if (n.isPassword) return ExecResult(false, "Refused: password fields are never filled by the agent")
        if (!n.refresh()) return ExecResult(false, "Field disappeared")
        n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, a.text) }
        val ok = n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return ExecResult(ok, if (ok) "" else "Field rejected the text")
    }

    private fun scroll(): ExecResult {
        val n = reader.largestScrollable() ?: return ExecResult(false, "Nothing scrollable")
        val ok = n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        return ExecResult(ok, if (ok) "" else "Already at the end")
    }
}
