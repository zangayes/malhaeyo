package com.malhaeyo.korean.logic

import java.text.Normalizer

enum class Verdict { CORRECT, CLOSE, WRONG }

data class MatchResult(
    val verdict: Verdict,
    /** The accepted answer closest to what she answered. */
    val best: String,
    /** Short explanation for CLOSE answers. */
    val hint: String? = null,
)

/** Lenient answer checking for Korean (Hangul) and English answers. */
object Matcher {

    // ------------------------------------------------------------------ Korean

    /** Composed Hangul, no punctuation, no spaces (spacing mistakes don't count). */
    fun normKo(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFC).lowercase()
            .replace(Regex("[\\s\\p{P}\\p{S}]+"), "")

    /** Splits syllables into their letters, so 가 vs 거 is one letter apart, not a whole syllable. */
    fun jamo(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD)

    fun checkKorean(attempt: String, accepted: List<String>): MatchResult {
        val a = normKo(attempt)
        var best = accepted.first()
        var bestDist = Int.MAX_VALUE
        for (ref in accepted) {
            val r = normKo(ref)
            if (a == r) return MatchResult(Verdict.CORRECT, ref)
            val d = levenshtein(jamo(a), jamo(r))
            if (d < bestDist) { bestDist = d; best = ref }
        }
        // politeness: 고마워 vs 고마워요 means the same, it's just less (or more) polite
        for (ref in accepted) {
            val r = normKo(ref)
            if (a.isNotEmpty() && a.removeSuffix("요") == r.removeSuffix("요")) {
                val hint = if (r.endsWith("요")) "Add 요 at the end to keep it polite." else "Without 요 – this one is casual."
                return MatchResult(Verdict.CLOSE, ref, hint)
            }
        }
        val len = jamo(normKo(best)).length
        val allowed = when {
            len >= 12 -> 2
            len >= 4 -> 1
            else -> 0
        }
        return if (a.isNotEmpty() && bestDist <= allowed) MatchResult(Verdict.CLOSE, best, "Almost – check the spelling.")
        else MatchResult(Verdict.WRONG, best)
    }

    // ------------------------------------------------------------------ English

    private val CONTRACTIONS = listOf(
        "i'm" to "i am", "you're" to "you are", "it's" to "it is", "that's" to "that is", "what's" to "what is",
        "where's" to "where is", "how's" to "how is", "there's" to "there is", "let's" to "let us",
        "don't" to "do not", "doesn't" to "does not", "didn't" to "did not", "can't" to "can not",
        "cannot" to "can not", "won't" to "will not", "isn't" to "is not", "aren't" to "are not",
        "i'd" to "i would", "i'll" to "i will", "i've" to "i have", "we're" to "we are", "they're" to "they are",
    )
    private val FILLER = setOf("a", "an", "the", "please", "to")

    /** Lower case, no parenthesised hints, contractions expanded, no articles / "to" / "please". */
    fun normEn(s: String): String {
        var t = s.lowercase().replace('’', '\'').replace('`', '\'')
            .replace(Regex("\\([^)]*\\)"), " ")
        for ((short, long) in CONTRACTIONS) t = t.replace(Regex("\\b" + Regex.escape(short) + "\\b"), long)
        t = t.replace(Regex("[^a-z0-9 ]"), " ")
        return t.split(' ').filter { it.isNotBlank() && it !in FILLER }.joinToString(" ")
    }

    fun checkEnglish(attempt: String, accepted: List<String>): MatchResult {
        val a = normEn(attempt)
        var best = accepted.first()
        var bestScore = -1.0
        for (ref in accepted) {
            val r = normEn(ref)
            if (a == r) return MatchResult(Verdict.CORRECT, ref)
            val d = levenshtein(a, r)
            // small typos are fine in English – it's the Korean she's learning
            val typos = when {
                r.length >= 9 -> 2
                r.length >= 4 -> 1
                else -> 0
            }
            if (a.isNotEmpty() && d <= typos) return MatchResult(Verdict.CORRECT, ref)
            val score = 1.0 - d.toDouble() / maxOf(a.length, r.length, 1)
            if (score > bestScore) { bestScore = score; best = ref }
        }
        return if (a.isNotEmpty() && bestScore >= 0.7) MatchResult(Verdict.CLOSE, best, "Close – does your answer mean the same?")
        else MatchResult(Verdict.WRONG, best)
    }

    /** Meaning without the parenthesised hint, for spotting items that mean the same. */
    fun plainMeaning(s: String): String = normEn(s)

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev; prev = cur; cur = tmp
        }
        return prev[b.length]
    }
}
