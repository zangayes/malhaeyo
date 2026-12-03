package com.malhaeyo.korean.logic

import com.malhaeyo.korean.data.Item
import com.malhaeyo.korean.data.Srs
import kotlin.random.Random

/** How she wants to practise this round. */
enum class Mode(val title: String, val desc: String) {
    MIX("Mix", "Choose, type and listen"),
    CHOOSE("Choose", "Pick the right answer"),
    TYPE("Type", "Write the answer"),
    LISTEN("Listen", "Hear it, pick the meaning"),
    SPEAK("Speak", "Say it in Korean"),
    CARDS("Flashcards", "Think, flip, be honest"),
}

/** Direction setting for a round. */
enum class Direction(val label: String) {
    MIXED("Both"),
    EN_KO("EN → KO"),
    KO_EN("KO → EN"),
}

/** Direction of one exercise: what is shown → what she answers. */
enum class Dir { EN_KO, KO_EN }

enum class ExType { CHOICE, TYPE, LISTEN, SPEAK, CARD }

data class Exercise(
    val item: Item,
    val type: ExType,
    val dir: Dir,
    /** Answer options for CHOICE / LISTEN, including [item]. */
    val options: List<Item> = emptyList(),
)

object SessionBuilder {

    /**
     * Picks [size] items: due reviews first (up to 60 %), then new ones, then the weakest known ones.
     * [pool] = items of the chosen topics, [all] = every item (for answer options).
     */
    fun pick(pool: List<Item>, srs: Map<String, Srs>, size: Int, today: Long, rnd: Random = Random.Default): List<Item> {
        if (pool.isEmpty()) return emptyList()
        val due = pool.filter { srs[it.id]?.let { s -> s.due <= today } == true }
            .sortedBy { srs[it.id]!!.due }
            .take((size * 0.6).toInt().coerceAtLeast(1))
        val chosen = LinkedHashSet<Item>(due)
        // new items: oldest topics first, so she meets words roughly in the order she learned them
        val fresh = pool.filter { it.id !in srs }.shuffled(rnd).sortedBy { it.created / (24 * 3600_000L) }
        for (c in fresh) { if (chosen.size >= size) break; chosen += c }
        if (chosen.size < size) {
            val rest = pool.filter { it !in chosen }
                .sortedWith(compareBy<Item> { srs[it.id]?.box ?: 0 }.thenBy { rnd.nextInt() })
            for (c in rest) { if (chosen.size >= size) break; chosen += c }
        }
        return chosen.shuffled(rnd)
    }

    fun build(
        pool: List<Item>, all: List<Item>, srs: Map<String, Srs>, mode: Mode, direction: Direction,
        size: Int, today: Long, rnd: Random = Random.Default,
    ): List<Exercise> = pick(pool, srs, size, today, rnd).map { make(it, all, mode, direction, srs[it.id]?.box ?: 0, rnd) }

    fun make(item: Item, all: List<Item>, mode: Mode, direction: Direction, box: Int, rnd: Random = Random.Default): Exercise {
        fun dir() = when (direction) {
            Direction.EN_KO -> Dir.EN_KO
            Direction.KO_EN -> Dir.KO_EN
            Direction.MIXED -> if (rnd.nextBoolean()) Dir.EN_KO else Dir.KO_EN
        }
        val canChoose = distractors(item, all, rnd).size >= 2
        var type = when (mode) {
            Mode.CHOOSE -> ExType.CHOICE
            Mode.TYPE -> ExType.TYPE
            Mode.LISTEN -> ExType.LISTEN
            Mode.SPEAK -> ExType.SPEAK
            Mode.CARDS -> ExType.CARD
            // new words are recognised first; typing comes once she has seen them a few times
            Mode.MIX -> {
                val r = rnd.nextInt(100)
                if (box <= 1) {
                    if (r < 65) ExType.CHOICE else ExType.LISTEN
                } else when {
                    r < 35 -> ExType.CHOICE
                    r < 70 -> ExType.TYPE
                    else -> ExType.LISTEN
                }
            }
        }
        if ((type == ExType.CHOICE || type == ExType.LISTEN) && !canChoose) type = ExType.CARD
        val d = when (type) {
            ExType.LISTEN -> Dir.KO_EN
            ExType.SPEAK -> Dir.EN_KO
            else -> dir()
        }
        val options = if (type == ExType.CHOICE || type == ExType.LISTEN) {
            (distractors(item, all, rnd).take(3) + item).shuffled(rnd)
        } else emptyList()
        return Exercise(item, type, d, options)
    }

    /**
     * Wrong options: same topic and same kind (word/phrase/sentence) first, so they look alike.
     * Never items that mean the same or are written the same – that would make two answers right.
     */
    fun distractors(item: Item, all: List<Item>, rnd: Random = Random.Default): List<Item> {
        val meanings = item.en.map { Matcher.plainMeaning(it) }.toSet()
        val ko = Matcher.normKo(item.ko)
        val candidates = all.filter { o ->
            o.id != item.id && Matcher.normKo(o.ko) != ko && o.en.none { Matcher.plainMeaning(it) in meanings }
        }.distinctBy { Matcher.normKo(it.ko) }.distinctBy { Matcher.plainMeaning(it.meaning) }
        return candidates.shuffled(rnd).sortedBy { o ->
            (if (o.cat == item.cat) 0 else 2) + (if (o.kind == item.kind) 0 else 1)
        }
    }
}
