package com.mohammedibrahim.ai.ai

import com.mohammedibrahim.ai.ai.llm.LlmClient
import com.mohammedibrahim.ai.domain.*

/**
 * A. Task Understanding Engine.
 *
 * Local-first: a deterministic, bilingual (EN/AR) analyser produces the analysis for free and offline.
 * If an LLM is configured it may *refine* the interpretation (summary / requirements), but the policy
 * decision always stays local and can never be relaxed by the model.
 */
class TaskUnderstandingEngine {

    private val urlRegex = Regex("https?://[^\\s\"'«»<>]+")
    private val quoted = Regex("[\"“«‘']([^\"”»’']{2,60})[\"”»’']")
    private val waitRegex = Regex("(?:wait|انتظر)\\D{0,15}(\\d{1,3})\\s*(?:s|sec|secs|seconds?|ثانيه|ثواني|ثانية)", RegexOption.IGNORE_CASE)
    private val expectRegex = Regex(
        "(?:until you see|you (?:will|should) see|should (?:say|show|display)|message(?: saying)?|حتى تظهر|ستظهر|ستري|يجب ان تظهر|رساله)\\s*[:\\-]?\\s*[\"“«']?([^\"”»'.\\n]{3,60})",
        RegexOption.IGNORE_CASE
    )

    private val tapVerbs = listOf("click", "tap", "press", "select", "choose", "open", "اضغط", "انقر", "اختر", "افتح", "حدد")
    private val typeVerbs = listOf("enter", "type", "write", "fill", "input", "ادخل", "اكتب", "املا", "ادخال")
    private val readVerbs = listOf("read", "confirm", "agree", "accept", "اقرا", "اقرأ", "وافق", "اوافق")
    private val searchVerbs = listOf("search", "find", "look for", "ابحث", "جد")
    private val claimVerbs = listOf("claim", "collect", "withdraw", "receive reward", "احصل", "استلم", "اجمع", "سحب")
    private val quizWords = listOf("answer", "quiz", "question", "survey", "اجب", "سوال", "استبيان", "اختبار")
    private val navWords = listOf("go to", "navigate", "section", "tab", "menu", "اذهب", "انتقل", "قسم", "قائمه")

    private val stop = setOf(
        "the", "and", "for", "you", "your", "with", "then", "that", "this", "from", "into", "are", "will",
        "على", "الى", "من", "في", "ثم", "هذه", "هذا", "التي", "الذي"
    )

    fun analyze(raw: String): TaskAnalysis {
        val text = raw.trim()
        val norm = TextNorm.normalize(text)
        val policy = EngagementPolicy.evaluate(text)

        val reqs = mutableListOf<Requirement>()
        val ambiguities = mutableListOf<String>()

        urlRegex.findAll(text).forEach {
            val url = it.value.trimEnd('.', ',', ')', ';')
            reqs += Requirement(RequirementKind.OPEN_URL, "Open $url in Chrome", url)
        }

        val expected = expectRegex.findAll(text).map { it.groupValues[1].trim() }.filter { it.length >= 3 }.toList()
        val hasTap = tapVerbs.any { norm.contains(TextNorm.normalize(it)) }
        val hasType = typeVerbs.any { norm.contains(TextNorm.normalize(it)) }
        val quotes = quoted.findAll(text).map { it.groupValues[1].trim() }.filter { q -> !urlRegex.containsMatchIn(q) && expected.none { e -> e.contains(q) || q.contains(e) } }.toList()

        when {
            hasType && quotes.size >= 2 -> {
                // The quote right after the verb is the text to type; the other one names the field.
                val idx = quotes.take(2).indexOfFirst { q ->
                    Regex("(?:enter|type|write|fill|input|ادخل|اكتب|املا)\\s*[\"“«‘']" + Regex.escape(q), RegexOption.IGNORE_CASE).containsMatchIn(text)
                }
                val value = if (idx >= 0) quotes[idx] else quotes[1]
                val target = if (idx >= 0) quotes[1 - idx] else quotes[0]
                reqs += Requirement(RequirementKind.ENTER_TEXT, "Enter \"$value\" in the field \"$target\"", value, target)
            }
            hasType && quotes.size == 1 ->
                reqs += Requirement(RequirementKind.ENTER_TEXT, "Enter \"${quotes[0]}\" in the only/selected input field", quotes[0], "")
            hasType -> ambiguities += "The task asks to enter text but does not say which text."
        }
        if (hasTap && !(hasType && quotes.size >= 2)) {
            val labels = if (hasType) emptyList() else quotes
            labels.forEach { reqs += Requirement(RequirementKind.TAP_LABEL, "Tap the control labelled \"$it\"", it) }
            if (labels.isEmpty() && !hasType && reqs.none { it.kind == RequirementKind.OPEN_URL }) {
                ambiguities += "The task asks to tap something but does not name the control in quotes."
            }
        }
        waitRegex.find(text)?.let {
            val s = it.groupValues[1].toInt().coerceAtMost(120)
            reqs += Requirement(RequirementKind.WAIT_SECONDS, "Wait $s seconds for the page to unlock the next step", s.toString())
        }

        expected.forEach { reqs += Requirement(RequirementKind.EXPECT_TEXT, "Page must show \"$it\"", it) }

        val category = when {
            !policy.allowed -> TaskCategory.ARTIFICIAL_ENGAGEMENT
            claimVerbs.any { norm.contains(TextNorm.normalize(it)) } -> TaskCategory.CLAIM_REWARD
            quizWords.any { norm.contains(TextNorm.normalize(it)) } -> TaskCategory.QUIZ
            hasType -> TaskCategory.FORM_INPUT
            searchVerbs.any { norm.contains(TextNorm.normalize(it)) } -> TaskCategory.SEARCH
            navWords.any { norm.contains(TextNorm.normalize(it)) } -> TaskCategory.NAVIGATE
            readVerbs.any { norm.contains(TextNorm.normalize(it)) } -> TaskCategory.READ_AND_CONFIRM
            else -> TaskCategory.UNKNOWN
        }

        if (text.length < 8) ambiguities += "The instruction is very short."
        if (Regex("\\b(above|below|following|same as before)\\b|اعلاه|ادناه").containsMatchIn(norm) && reqs.isEmpty()) {
            ambiguities += "The task refers to content ('above/below/following') that I cannot resolve from the text alone."
        }
        if (reqs.isEmpty() && ambiguities.isEmpty()) ambiguities += "No concrete, checkable action was found in the instruction."

        val successSignals = (expected + defaultSuccess).distinct()
        val confidence = (0.35f + 0.18f * reqs.size - 0.2f * ambiguities.size +
            (if (category != TaskCategory.UNKNOWN) 0.1f else 0f)).coerceIn(0.05f, 0.95f)

        val keywords = TextNorm.tokens(text).filter { it !in stop && it.length > 3 }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8).map { it.key }

        val summary = if (!policy.allowed) "Blocked: ${policy.matched.joinToString(", ")}."
        else "Category ${category.name.lowercase().replace('_', ' ')}; " +
            if (reqs.isEmpty()) "no concrete steps recognised." else "${reqs.size} step(s) to perform and verify."

        return TaskAnalysis(
            originalText = text, category = category, summary = summary, keywords = keywords,
            requirements = reqs, ambiguities = ambiguities, successSignals = successSignals,
            explicitSuccess = expected.isNotEmpty(), policy = policy, confidence = confidence
        )
    }

    /** Optional cloud refinement. Policy and success signals stay as computed locally unless the model adds to them. */
    suspend fun refine(local: TaskAnalysis, llm: LlmClient): TaskAnalysis {
        if (!local.policy.allowed) return local
        val system = "You analyse a web task for an Android browser agent. Reply with JSON only: " +
            "{\"summary\":string,\"requirements\":[{\"kind\":\"OPEN_URL|NAVIGATE_TO|TAP_LABEL|ENTER_TEXT|WAIT_SECONDS|EXPECT_TEXT\"," +
            "\"description\":string,\"value\":string,\"target\":string}],\"ambiguities\":[string],\"successSignals\":[string]}. " +
            "Never include requirements to like, follow, subscribe, watch, comment, review or rate. Do not invent steps that are not in the text."
        val json = llm.chatJson(system, local.originalText) ?: return local
        val reqs = mutableListOf<Requirement>()
        val arr = json.optJSONArray("requirements")
        if (arr != null) for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val kind = runCatching { RequirementKind.valueOf(o.optString("kind")) }.getOrNull() ?: continue
            val value = o.optString("value")
            if (value.isBlank()) continue
            reqs += Requirement(kind, o.optString("description", value), value, o.optString("target"))
        }
        val amb = json.optJSONArray("ambiguities")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: local.ambiguities
        val extra = json.optJSONArray("successSignals")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
        // Re-check every model-proposed requirement against the policy.
        val safe = reqs.filter { EngagementPolicy.evaluate(it.description + " " + it.value).allowed }
        return local.copy(
            summary = json.optString("summary").ifBlank { local.summary },
            requirements = if (safe.isNotEmpty()) safe else local.requirements,
            ambiguities = if (safe.isNotEmpty()) amb else local.ambiguities,
            successSignals = (local.successSignals + extra).distinct(),
            confidence = if (safe.isNotEmpty()) maxOf(local.confidence, 0.7f) else local.confidence
        )
    }

    companion object {
        val defaultSuccess = listOf(
            "success", "successfully", "completed", "complete", "done", "reward", "credited", "thank you",
            "تم", "بنجاح", "مكتمل", "اكتمل", "تمت", "شكرا", "تم اضافه"
        )
    }
}
