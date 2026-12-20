package com.mohammedibrahim.ai.domain

/** Arabic/English text normalisation used by every engine so matching is language-tolerant. */
object TextNorm {
    private val diacritics = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val spaces = Regex("\\s+")
    private val punct = Regex("[\\p{Punct}\\u060C\\u061B\\u061F«»\"“”‘’]")

    fun normalize(s: String): String = s.lowercase()
        .replace(diacritics, "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ى', 'ي').replace('ة', 'ه')
        .replace(spaces, " ").trim()

    fun tokens(s: String): List<String> =
        normalize(s).replace(punct, " ").split(' ').filter { it.length > 1 }

    /** Whole-word/phrase containment, punctuation-insensitive ("تم" must not match inside "تمرين"). */
    fun containsPhrase(text: String, phrase: String): Boolean {
        val t = " " + normalize(text).replace(punct, " ").replace(spaces, " ").trim() + " "
        val p = normalize(phrase).replace(punct, " ").replace(spaces, " ").trim()
        return p.isNotEmpty() && t.contains(" $p ")
    }

    /** 0..1 similarity between a wanted label and a candidate label. */
    fun similarity(wanted: String, candidate: String): Float {
        val w = normalize(wanted).replace(punct, " ").replace(spaces, " ").trim()
        val c = normalize(candidate).replace(punct, " ").replace(spaces, " ").trim()
        if (w.isEmpty() || c.isEmpty()) return 0f
        if (w == c) return 1f
        val wt = tokens(w).toSet()
        val ct = tokens(c).toSet()
        if (wt.isEmpty() || ct.isEmpty()) return 0f
        val inter = wt.intersect(ct).size.toFloat()
        val jaccard = inter / wt.union(ct).size
        val coverage = inter / wt.size
        val contains = if (c.contains(w) || w.contains(c)) 0.15f else 0f
        return (0.55f * coverage + 0.45f * jaccard + contains).coerceAtMost(0.99f)
    }
}
