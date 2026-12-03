package com.malhaeyo.korean.notify

import com.malhaeyo.korean.data.Store
import kotlin.random.Random

/**
 * The warm, supportive messages – written from him to her. Never guilt-tripping.
 *
 * These texts are public (the repo is public), so they stay generic: {name} is replaced on her
 * phone with the nickname entered in the app (or "love" when none is set). Emoji are fine here –
 * they are personal messages – but in-app lines ([summary]) stay emoji-free like the rest of the UI.
 */
object Love {
    /** A notification: one short line + optional longer text. */
    data class Msg(val title: String, val text: String)

    private val DAILY = listOf(
        Msg("Hey {name} 💕", "Five minutes of Korean with me? 화이팅!"),
        Msg("Hey pretty, time to quiz 😊", "One small round and today is done."),
        Msg("One small round today?", "I'll be cheering for you, {name}."),
        Msg("Psst, {name}…", "한국어 공부할 시간이에요! (time for Korean)"),
        Msg("Little reminder", "You're beautiful, and so is your Korean 😊"),
        Msg("Ready to impress the café today? ☕", "A quick round and you'll order like a local."),
        Msg("Your words miss you, {name}", "Just five minutes? I believe in you 💕"),
        Msg("Hey love, quick Korean break?", "A few words a day – you'll be chatting with everyone soon."),
        Msg("You're doing so well, {name}", "I'm really proud of you. One round today?"),
        Msg("Time for a tiny quiz 📚", "Short and sweet, just like you."),
    )

    private val STREAK = listOf(
        Msg("{streak} days in a row! 🔥", "Keep it going, {name} – 최고야!"),
        Msg("Day {streak} is waiting for you 🔥", "Just one round, pretty."),
        Msg("{streak} days strong 💕", "I'm so proud of you. One more round today?"),
        Msg("Don't let the flame go out 🔥", "{streak} days – one quick round keeps it alive."),
        Msg("Hey {name}, {streak} days!", "Your Korean is growing every day, just like my love for you."),
    )

    private val COMEBACK = listOf(
        Msg("Missed you here 💕", "No pressure – just come back whenever you're ready. 보고 싶어."),
        Msg("Hey {name}", "Today is a fresh start, and I believe in you 😊"),
        Msg("Your words are still here", "Waiting for you, {name}. Five relaxed minutes?"),
        Msg("No streak needed to be amazing", "Want to do one easy round together?"),
    )

    private val SURPRISE = listOf(
        Msg("사랑해 (saranghae) 💕", "= I love you. Just wanted you to know."),
        Msg("보고 싶어 (bogo sipeo)", "= I miss you. Thinking of you, {name}."),
        Msg("최고야 (choegoya)", "= you're the best. Because you are."),
        Msg("화이팅! (hwaiting)", "= you can do it! Good luck today, pretty."),
        Msg("예뻐 (yeppeo) 😊", "= pretty. Like someone I know."),
        Msg("잘했어 (jalhaesseo)", "= well done. You've been working so hard, {name}."),
        Msg("귀여워 (gwiyeowo)", "= cute. No reason, just thinking of you."),
        Msg("행복해 (haengbokae)", "= I'm happy. You make me happy, {name}."),
        Msg("힘내 (himnae) 💪", "= hang in there. I'm always on your side."),
        Msg("오늘도 수고했어 (oneuldo sugohaesseo)", "= you worked hard today. Rest well, love 💕"),
    )

    /** Streak milestones: celebrated on the summary screen and with a notification. */
    val MILESTONES = mapOf(
        3 to Msg("3 days in a row!", "That's how habits start, {name}. 잘했어!"),
        7 to Msg("A whole week!", "You earned a streak saver – and a hug from me."),
        14 to Msg("Two weeks of Korean!", "정말 잘했어! I'm so proud of you."),
        30 to Msg("30 days!", "A whole month – you're amazing, {name}. 최고야!"),
        50 to Msg("50 days!", "Your Korean is growing every day, just like my love for you."),
        100 to Msg("100 days! 백 일!", "I can't stop smiling. 사랑해."),
    )

    private val SUMMARY_GREAT = listOf(
        "잘했어! I'm so proud of you, {name}.",
        "Look at you go – 최고야!",
        "Amazing round. Your Korean is growing every day.",
        "Perfect-ish! You're getting so good at this.",
    )
    private val SUMMARY_OK = listOf(
        "Every round makes it stick. 화이팅!",
        "Good work, pretty – the tricky ones will come back soon.",
        "Nice! A little better every day.",
    )
    private val SUMMARY_HARD = listOf(
        "Hard ones today – that's exactly how you learn. I believe in you.",
        "Tough round, but you showed up. That's what counts, {name}.",
        "Don't worry – they'll come back, and next time you'll know them.",
    )

    fun fill(s: String, store: Store, streak: Int = store.streak): String =
        s.replace("{name}", store.nickname.ifBlank { "love" }).replace("{streak}", streak.toString())

    private fun fill(m: Msg, store: Store) = Msg(fill(m.title, store), fill(m.text, store))

    /** Picks from [pool] avoiding the last few used ones of the same [kind]. */
    private fun <T> rotate(store: Store, kind: String, pool: List<T>): T {
        val recent = store.recentMessages(kind)
        val keep = (pool.size / 2).coerceAtLeast(1)
        val choices = pool.indices.filter { it !in recent.take(keep) }.ifEmpty { pool.indices.toList() }
        val i = choices[Random.nextInt(choices.size)]
        store.rememberMessage(kind, i, keep)
        return pool[i]
    }

    /** Daily reminder: welcome back after a break, streak-aware, or a plain sweet nudge. */
    fun daily(store: Store): Msg {
        val today = Store.today()
        val last = store.lastRealDay
        return when {
            last != Long.MIN_VALUE && today - last >= 3 -> fill(rotate(store, "comeback", COMEBACK), store)
            store.streak >= 2 && Random.nextInt(100) < 60 -> fill(rotate(store, "streak", STREAK), store)
            else -> fill(rotate(store, "daily", DAILY), store)
        }
    }

    fun surprise(store: Store): Msg = fill(rotate(store, "surprise", SURPRISE), store)

    fun milestone(store: Store, streak: Int): Msg? = MILESTONES[streak]?.let { Msg(fill(it.title, store, streak), fill(it.text, store, streak)) }

    /** In-app line for the end-of-round summary (no emoji). */
    fun summary(store: Store, pct: Int): String {
        val pool = when {
            pct >= 85 -> SUMMARY_GREAT
            pct >= 55 -> SUMMARY_OK
            else -> SUMMARY_HARD
        }
        return fill(pool[Random.nextInt(pool.size)], store)
    }

    /** Starred-item reminder, in the same loving voice. */
    fun star(store: Store, en: String, ko: String): Msg {
        val name = store.nickname.ifBlank { "love" }
        return if (Random.nextBoolean()) Msg("Remember this one, $name? 💕", "How do you say \"$en\" in Korean?")
        else Msg("Do you still know this one?", "$ko – tap and show me how much you know 😊")
    }
}
