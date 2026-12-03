package com.malhaeyo.korean.ai

import com.malhaeyo.korean.data.DeckIO
import com.malhaeyo.korean.data.Item
import com.malhaeyo.korean.data.isHangul
import com.malhaeyo.korean.data.newId
import com.malhaeyo.korean.logic.Matcher
import org.json.JSONArray
import org.json.JSONObject

/** One AI provider: sends a system + user prompt, returns the text answer. */
interface AiBackend {
    suspend fun complete(system: String, user: String, maxTokens: Long, longTask: Boolean): String
}

class AiException(message: String) : Exception(message)

/** The AI's view of an answer: understood = it counts. [natural] = a more natural way, if hers isn't. */
data class AiCheck(val understood: Boolean, val level: String, val feedback: String, val natural: String?)

/** What the AI proposed for a topic, before she reviews it. */
data class TopicDraft(val title: String, val items: List<Item>)

/** Prompts for topic generation – strict JSON in, validated items out. */
object Tutor {

    private val SYSTEM = """
        You create Korean practice items for a beginner (CEFR A1–A2) whose native language for the course is English.
        She is an exchange student living in Korea: she needs practical, natural spoken Korean for everyday life – the words and short phrases people really use. No rare words, no idioms, no textbook-only phrases.
        Default style: polite 해요체 (e.g. 감사해요, 주세요, 가요), unless the topic asks for another style (casual 반말, formal 합니다, honorific).
        Mostly single words and short, useful phrases; short sentences when the topic is a situation or a grammar point (e.g. "-고 싶어요": make short useful sentences that use it).
        Each item:
        - "ko": the Korean in Hangul (no romanization, no English inside)
        - "en": 1–3 accepted English meanings; the first one clear and specific. If two items of the topic would share a meaning, add a short hint in parentheses to tell them apart, e.g. "one (native Korean)" vs "one (Sino-Korean)".
        - "rom": Revised Romanization as it is pronounced (sound changes applied), lower case
        - "kind": "word", "phrase" or "sentence"
        - "note": one short English note only when it really helps (Sino-Korean vs native numbers, counters, honorific vs casual, irregular forms, pronunciation traps, when to use it); otherwise ""
        - "example": a short natural Korean example sentence using the item, or "" for full sentences
        - "exampleEn": English translation of the example, or ""
        Reply with ONLY a JSON object, no markdown fences:
        {"title":"short English topic title (max 4 words)","items":[{"ko":"…","en":["…"],"rom":"…","kind":"word","note":"","example":"","exampleEn":""}]}
    """.trimIndent()

    /**
     * Creates [count] items for [topic]. [existing] = items already in the target topic (never repeated).
     * [catId] = the topic the items will belong to (may be a new one).
     */
    suspend fun generate(ai: AiBackend, topic: String, count: Int, existing: List<Item>, catId: String): TopicDraft {
        val user = buildString {
            appendLine("Topic: ${topic.trim()}")
            appendLine("Create $count new items.")
            if (existing.isNotEmpty()) {
                appendLine("The topic already contains these – do NOT repeat them, add different useful ones:")
                existing.takeLast(120).forEach { appendLine("- ${it.ko} = ${it.meaning}") }
            }
        }
        val text = ai.complete(SYSTEM, user, 6000L, longTask = true)
        val o = extractJsonObject(text) ?: throw AiException("Couldn't read the AI's answer – try again.")
        val arr = o.optJSONArray("items") ?: JSONArray()
        val now = System.currentTimeMillis()
        val seen = existing.map { Matcher.normKo(it.ko) }.toMutableSet()
        val items = ArrayList<Item>()
        for (i in 0 until arr.length()) {
            val io = arr.optJSONObject(i) ?: continue
            io.remove("id"); io.remove("cat")
            val item = DeckIO.parseItem(io, idFallback = newId("i"), catFallback = catId)?.copy(created = now) ?: continue
            // validation: Hangul present, at least one meaning (parseItem), no duplicates
            if (!seen.add(Matcher.normKo(item.ko))) continue
            items += item
        }
        if (items.isEmpty()) throw AiException("The AI didn't return any usable items – try again or rephrase the topic.")
        val title = o.optString("title").trim().takeIf { it.isNotEmpty() && it != "null" } ?: topic.trim()
        return TopicDraft(title.take(40).replaceFirstChar { it.uppercase() }, items)
    }

    /**
     * Checks an answer that didn't match exactly. The goal is communication, not perfection:
     * would a Korean person understand her (or: does her English capture the meaning)?
     * [toKorean] = she answered in Korean (typed or spoken), else in English.
     */
    suspend fun check(ai: AiBackend, item: Item, answer: String, toKorean: Boolean): AiCheck {
        val system = if (toKorean) """
            You are a warm, encouraging Korean teacher for a beginner (A1–A2) living in Korea. Her goal is to be understood in everyday life – not to sound perfect.
            She was asked to say something in Korean and answered (typed or via speech recognition, so ignore spacing and punctuation).
            Judge her Korean:
            - "understood": would a Korean listener understand what she means in this situation? Be generous: small spelling, particle or ending mistakes, missing 요 or a different but valid wording are fine if the meaning comes across.
            - "level": "good" (correct, or a fully acceptable alternative), "small" (understandable but with a small mistake worth knowing), "unclear" (a Korean would probably not understand, or it means something else).
            Reply with ONLY a JSON object, no markdown fences:
            {"understood":true,"level":"good|small|unclear","feedback":"1–2 short, kind English sentences: what works and, if needed, the one thing to fix","natural":"how a native would naturally say it (polite 해요체), or empty string if hers is already natural"}
        """.trimIndent() else """
            You are a warm, encouraging Korean teacher for a beginner (A1–A2).
            She saw a Korean word or phrase and wrote its English meaning. Judge whether her English captures the meaning (synonyms, different wording and small spelling mistakes are fine).
            Reply with ONLY a JSON object, no markdown fences:
            {"understood":true,"level":"good|small|unclear","feedback":"1–2 short, kind English sentences","natural":""}
            "understood" = her meaning is right; "level": "good" = right, "small" = basically right but missing a nuance, "unclear" = wrong meaning.
        """.trimIndent()
        val user = buildString {
            appendLine("Korean: ${item.ko}")
            appendLine("Meaning: ${item.en.joinToString(" / ")}")
            item.note?.let { appendLine("Note: $it") }
            appendLine("Her answer: $answer")
        }
        val text = ai.complete(system, user, 1500L, longTask = false)
        val o = extractJsonObject(text) ?: throw AiException("Couldn't read the AI's answer.")
        val level = o.optString("level", "unclear").lowercase()
        return AiCheck(
            understood = o.optBoolean("understood", level != "unclear"),
            level = level,
            feedback = o.optString("feedback").trim(),
            // only Korean answers get a "natural way to say it", and only Korean text belongs there
            natural = o.optString("natural").trim().takeIf {
                toKorean && it.isNotEmpty() && it != "null" && it.any { ch -> ch.isHangul() } &&
                    Matcher.normKo(it) != Matcher.normKo(answer)
            },
        )
    }

    private fun extractJsonObject(text: String): JSONObject? {
        val s = text.indexOf('{'); val e = text.lastIndexOf('}')
        if (s < 0 || e <= s) return null
        return runCatching { JSONObject(text.substring(s, e + 1)) }.getOrNull()
    }
}
