package com.mohammedibrahim.ai.ai

import com.mohammedibrahim.ai.domain.PolicyDecision
import com.mohammedibrahim.ai.domain.TextNorm

/**
 * Hard safety rule, enforced in code (not by prompt) in THREE places:
 *  1. TaskUnderstandingEngine — the whole task is refused.
 *  2. ReasoningEngine — a proposed click/type on a forbidden control is refused.
 *  3. ActionExecutor — last line of defence before touching the screen.
 * An LLM can never override it.
 */
object EngagementPolicy {

    private data class Rule(val name: String, val pattern: Regex)

    private val rules = listOf(
        Rule("artificial likes", Regex("\\b(like|likes|upvote)\\b\\s+(the |this |our |my |a |an )?(post|video|page|photo|picture|comment|reel|tweet|status|article|link|facebook|instagram|youtube|tiktok)|\\b(click|press|hit|tap) (the )?like\\b|\\blike button\\b|thumbs? up|اعجاب|لايك")),
        Rule("artificial follows", Regex("\\bfollow\\b\\s+(the |this |our |my |us |him |her |them )?(account|page|channel|profile|user|instagram|facebook|twitter|tiktok|youtube)|\\b(click|press|hit|tap) (the )?follow\\b|تابع\\s+(ال)?(حساب|قناه|صفحه|مستخدم)|متابعه\\s+(ال)?(حساب|قناه|صفحه)|فولو")),
        Rule("artificial subscriptions", Regex("\\b(subscribe|subscription|join (the )?channel)\\b|اشترك|اشتراك|سبسكرايب")),
        Rule("artificial views / watch-time", Regex("\\b(watch|views?|viewing)\\b.{0,30}\\b(video|stream|reel|short|ad|ads|clip)\\b|\\bwatch\\b|شاهد|مشاهده الفيديو|مشاهدات")),
        Rule("fake comments / reviews / ratings", Regex("\\b(comment|review|rate (us|the|this)|rating|5 stars?|five stars?)\\b|تعليق|(^|\\s)علق(\\s|$)|(^|\\s)قيم(\\s|$)|تقييم|مراجعه")),
        Rule("ad clicks", Regex("\\bclick (on )?(the |an? )?(ads?|advert\\w*|banner)\\b|اضغط على الاعلان|انقر على الاعلان")),
        Rule("timed visit traffic", Regex(
            "\\b(visit|surf|browse|stay|remain)\\b.{0,60}\\b(for|during)?\\s*\\d+\\s*(s|sec|secs|seconds?|min|mins|minutes?)\\b" +
                "|(زياره|تصفح|ابق).{0,60}\\d+\\s*(ثانيه|ثواني|دقيقه|دقائق)"
        )),
        Rule("captcha / protection bypass", Regex("\\b(bypass|solve|crack)\\b.{0,20}\\b(captcha|recaptcha|protection)\\b|تجاوز.{0,15}(كابتشا|الحمايه)"))
    )

    private val forbiddenLabels = listOf(
        Regex("^(like|unlike|follow|subscribe|subscribed|upvote|comment|post comment|rate|review)$"),
        Regex("^(اعجاب|لايك|تابع|متابعه|اشترك|اشتراك|تعليق|قيم|تقييم)$")
    )

    fun evaluate(taskText: String): PolicyDecision {
        val t = TextNorm.normalize(taskText)
        val hits = rules.filter { it.pattern.containsMatchIn(t) }.map { it.name }
        return if (hits.isEmpty()) PolicyDecision(true)
        else PolicyDecision(
            allowed = false,
            matched = hits,
            explanation = "Refused: this task asks for ${hits.joinToString(", ")}. " +
                "The agent never automates engagement or traffic intended to manipulate platform metrics. " +
                "You can still do it manually."
        )
    }

    /** Controls that must never be clicked by the agent, whatever the task says. */
    fun isForbiddenControl(label: String): Boolean {
        val t = TextNorm.normalize(label).replace(Regex("[\\p{Punct}]"), "").trim()
        return forbiddenLabels.any { it.matches(t) }
    }
}
