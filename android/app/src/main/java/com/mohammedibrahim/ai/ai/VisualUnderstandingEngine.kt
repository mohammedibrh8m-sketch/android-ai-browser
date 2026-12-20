package com.mohammedibrahim.ai.ai

import com.mohammedibrahim.ai.domain.PageSnapshot
import com.mohammedibrahim.ai.domain.TextNorm
import com.mohammedibrahim.ai.domain.UiNode

enum class PageKind { LOADING, ERROR, LOGIN_REQUIRED, CAPTCHA, CONTENT, EMPTY }

data class ScoredNode(val node: UiNode, val score: Float)

data class PageUnderstanding(
    val kind: PageKind,
    val url: String?,
    val title: String?,
    val interactive: List<UiNode>,
    val editable: List<UiNode>,
    val visibleText: String,
    val changedFromPrevious: Boolean,
    val detail: String?
)

/**
 * B. Visual (structural) Understanding Engine.
 *
 * It "sees" the page through Chrome's accessibility tree — text, roles, states, bounds — NOT through
 * screenshots. It classifies the page, ranks controls against a wanted label and reports when it
 * cannot identify an element reliably so the reasoning engine can ask the user instead of guessing.
 */
class VisualUnderstandingEngine {

    private val errorMarkers = listOf(
        "err_", "this site can't be reached", "this site can’t be reached", "no internet", "dns_probe",
        "your connection was interrupted", "page not found", "404", "502 bad gateway", "503 service",
        "لا يمكن الوصول", "لا يوجد اتصال", "الصفحه غير موجوده", "تعذر الوصول"
    )
    private val captchaMarkers = listOf("captcha", "i'm not a robot", "i am not a robot", "verify you are human", "لست روبوت", "كابتشا", "تحقق انك انسان")
    private val loginMarkers = listOf("sign in", "log in", "login", "تسجيل الدخول", "سجل الدخول")

    fun understand(snap: PageSnapshot, previous: PageSnapshot?): PageUnderstanding {
        val content = snap.nodes.filter { !it.isBrowserChrome }
        val text = snap.visibleText
        val norm = TextNorm.normalize(text)
        val interactive = content.filter { it.clickable && it.enabled && it.label.isNotBlank() && !it.sensitive }
        val editable = content.filter { it.editable && it.enabled }

        val loading = snap.nodes.any { it.className.contains("ProgressBar") } && content.size < 6 ||
            norm.contains("loading") && content.size < 8 || norm.contains("جاري التحميل") && content.size < 8

        val (kind, detail) = when {
            errorMarkers.any { norm.contains(TextNorm.normalize(it)) } && content.size < 25 ->
                PageKind.ERROR to "Chrome is showing a load/network error page."
            captchaMarkers.any { norm.contains(TextNorm.normalize(it)) } ->
                PageKind.CAPTCHA to "A human-verification challenge is shown. I will not attempt to solve it."
            loading -> PageKind.LOADING to "The page is still loading."
            content.isEmpty() -> PageKind.EMPTY to "No readable web content (page may be blank or not exposed to accessibility)."
            editable.any { it.sensitive } && loginMarkers.any { norm.contains(TextNorm.normalize(it)) } ->
                PageKind.LOGIN_REQUIRED to "A login form is shown and needs your credentials."
            else -> PageKind.CONTENT to null
        }

        return PageUnderstanding(
            kind = kind, url = snap.url, title = snap.title, interactive = interactive, editable = editable,
            visibleText = text, changedFromPrevious = previous == null || previous.fingerprint != snap.fingerprint,
            detail = detail
        )
    }

    /** Ranks clickable controls by similarity to [wanted]; also considers non-clickable text whose clickable ancestor is unknown. */
    fun rank(wanted: String, u: PageUnderstanding): List<ScoredNode> =
        u.interactive.map { ScoredNode(it, TextNorm.similarity(wanted, it.label) + if (it.className.contains("Button")) 0.03f else 0f) }
            .filter { it.score >= 0.5f }
            .sortedByDescending { it.score }

    /** A match is reliable when it is strong and clearly better than the runner-up. */
    fun isReliable(ranked: List<ScoredNode>): Boolean {
        if (ranked.isEmpty()) return false
        val top = ranked[0].score
        val second = ranked.getOrNull(1)?.score ?: 0f
        return top >= 0.7f && (top - second >= 0.12f || ranked[0].node.label == ranked.getOrNull(1)?.node?.label)
    }

    fun findField(target: String, u: PageUnderstanding): UiNode? {
        val fields = u.editable.filter { !it.sensitive }
        if (target.isBlank()) return fields.singleOrNull()
        val scored = fields.map { it to TextNorm.similarity(target, it.label) }.filter { it.second >= 0.5f }.sortedByDescending { it.second }
        return scored.firstOrNull()?.first
    }

    fun containsText(u: PageUnderstanding, expected: String): Boolean =
        TextNorm.containsPhrase(u.visibleText, expected)

    /** Compact, privacy-reduced description used only when the user allowed sending page text to an LLM. */
    fun compactForLlm(u: PageUnderstanding, maxItems: Int = 40): String = buildString {
        appendLine("URL: ${u.url ?: "?"}")
        appendLine("Title: ${u.title ?: "?"}")
        appendLine("Page kind: ${u.kind}")
        appendLine("Text (truncated): ${u.visibleText.replace('\n', ' ').take(900)}")
        appendLine("Controls:")
        u.interactive.take(maxItems).forEach { appendLine("[${it.id}] click \"${it.label.take(60)}\"") }
        u.editable.take(10).forEach { appendLine("[${it.id}] input \"${it.label.take(40)}\"") }
    }
}
