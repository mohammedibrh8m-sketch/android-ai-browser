package com.mohammedibrahim.ai.browser

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.mohammedibrahim.ai.domain.PageSnapshot
import com.mohammedibrahim.ai.domain.UiNode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Turns Chrome's accessibility tree into a [PageSnapshot]. Password fields are flagged and their text is
 * never read. Returns null when Chrome is not the active window (or the service is not enabled).
 */
class PageReader {
    private val refs = HashMap<Int, AccessibilityNodeInfo>()

    private class ReadState { var url: String? = null; var title: String? = null }

    fun node(id: Int): AccessibilityNodeInfo? = refs[id]

    fun largestScrollable(): AccessibilityNodeInfo? = refs.values
        .filter { it.isScrollable }
        .maxByOrNull { n -> Rect().also { n.getBoundsInScreen(it) }.let { it.width() * it.height() } }

    fun read(): PageSnapshot? {
        val svc = AgentAccessibilityService.instance ?: return null
        val root = svc.rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg != ChromeLauncher.PKG) return null

        refs.clear()
        val nodes = ArrayList<UiNode>()
        val st = ReadState()
        walk(root, 0, false, nodes, st)
        return PageSnapshot(pkg, st.url, st.title, nodes, System.currentTimeMillis())
    }

    /**
     * Event-driven settle: wait until Chrome has been quiet for [quietMs] (max [maxWaitMs]) and then read once.
     * No timers polling the screen, no screenshots.
     */
    suspend fun readSettled(maxWaitMs: Long = 6000, quietMs: Long = 600): PageSnapshot? {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < maxWaitMs) {
            val changed = withTimeoutOrNull(quietMs) { AgentAccessibilityService.events.first() }
            if (changed == null) break
        }
        return read()
    }

    private fun walk(n: AccessibilityNodeInfo, depth: Int, underClickable: Boolean, out: MutableList<UiNode>, st: ReadState) {
        if (out.size >= MAX_NODES || depth > MAX_DEPTH) return
        if (!n.isVisibleToUser) return

        val sensitive = n.isPassword
        val text = if (sensitive) "" else n.text?.toString().orEmpty().take(300)
        val desc = n.contentDescription?.toString().orEmpty().take(300)
        val viewId = n.viewIdResourceName
        val cls = n.className?.toString().orEmpty()

        if (viewId == "com.android.chrome:id/url_bar" && st.url == null) st.url = text
        if (cls == "android.webkit.WebView" && st.title == null && text.isNotBlank()) st.title = text

        val ownClickable = n.isClickable
        val hasLabel = text.isNotBlank() || desc.isNotBlank()
        val keep = hasLabel || ownClickable || n.isEditable || n.isScrollable
        if (keep) {
            val r = Rect()
            n.getBoundsInScreen(r)
            val id = out.size
            out += UiNode(
                id = id, text = text, desc = desc, viewId = viewId, className = cls,
                clickable = ownClickable || (underClickable && hasLabel), editable = n.isEditable,
                scrollable = n.isScrollable, enabled = n.isEnabled, sensitive = sensitive,
                left = r.left, top = r.top, right = r.right, bottom = r.bottom
            )
            refs[id] = n
        }
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            walk(c, depth + 1, underClickable || ownClickable, out, st)
        }
    }

    companion object {
        private const val MAX_NODES = 500
        private const val MAX_DEPTH = 70
    }
}
