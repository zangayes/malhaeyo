package com.malhaeyo.korean.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONObject
import java.time.LocalDate

/** Spaced-repetition state of one item. box 0 = new/failed, higher = better known. */
data class Srs(val box: Int, val due: Long)

/**
 * Settings, streak and progress, backed by SharedPreferences (her topics live in [DeckIO]).
 *
 * Every read goes through [p], which also reads a Compose state counter, and every write bumps that
 * counter, so any screen showing a stored value redraws as soon as it changes – no manual refresh.
 *
 * Her name is only ever stored here, on her phone – never in the code or the repo.
 */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("malhaeyo", Context.MODE_PRIVATE)
    private val changes = mutableIntStateOf(0)
    // kept as a field: SharedPreferences only holds listeners weakly
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> changes.intValue++ }
    private val p: SharedPreferences
        get() { changes.intValue; return prefs }

    init { prefs.registerOnSharedPreferenceChangeListener(listener) }

    companion object {
        /** Days until the next review, indexed by box after a correct answer. */
        val INTERVALS = intArrayOf(1, 1, 3, 7, 14, 30, 60, 120)
        const val MAX_FREEZES = 2
        const val DEFAULT_DEPLOYMENT = "gpt-4.1-mini"
        /** Box from which an item counts as "known". */
        const val KNOWN_BOX = 3

        fun fixDeployment(raw: String): String {
            val t = raw.trim().replace(" ", "")
            return Regex("""^(gpt|GPT)(\d)""").replace(t) { "gpt-" + it.groupValues[2] }
        }
        fun today(): Long = LocalDate.now().toEpochDay()
    }

    // ---------- Personal (entered on the phone) ----------
    var nickname: String
        get() = p.getString("nickname", "") ?: ""
        set(v) = p.edit().putString("nickname", v.trim()).apply()

    var setupDone: Boolean
        get() = p.getBoolean("setup_done", false)
        set(v) = p.edit().putBoolean("setup_done", v).apply()

    // ---------- Settings ----------
    var dailyGoal: Int
        get() = p.getInt("goal", 10)
        set(v) = p.edit().putInt("goal", v).apply()

    /** Topics chosen for practice; empty = all topics. */
    var practiceCats: Set<String>
        get() = p.getStringSet("practice_cats", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("practice_cats", v).apply()

    var direction: String
        get() = p.getString("direction", "MIXED") ?: "MIXED"
        set(v) = p.edit().putString("direction", v).apply()

    var lastMode: String
        get() = p.getString("last_mode", "MIX") ?: "MIX"
        set(v) = p.edit().putString("last_mode", v).apply()

    var showRomanization: Boolean
        get() = p.getBoolean("romanization", false)
        set(v) = p.edit().putBoolean("romanization", v).apply()

    var reminderOn: Boolean
        get() = p.getBoolean("rem_on", true)
        set(v) = p.edit().putBoolean("rem_on", v).apply()

    var reminderHour: Int
        get() = p.getInt("rem_h", 19)
        set(v) = p.edit().putInt("rem_h", v).apply()

    var reminderMinute: Int
        get() = p.getInt("rem_m", 0)
        set(v) = p.edit().putInt("rem_m", v).apply()

    /** Occasional sweet surprise notifications (at most about one a week). */
    var surprisesOn: Boolean
        get() = p.getBoolean("surprises", true)
        set(v) = p.edit().putBoolean("surprises", v).apply()

    var nextSurprise: Long
        get() = p.getLong("next_surprise", 0)
        set(v) = p.edit().putLong("next_surprise", v).apply()

    var autoSpeak: Boolean
        get() = p.getBoolean("auto_speak", true)
        set(v) = p.edit().putBoolean("auto_speak", v).apply()

    /** Phone text-to-speech engine package and voice name (null = default). */
    var ttsEngine: String?
        get() = p.getString("tts_engine", null)
        set(v) = p.edit().putString("tts_engine", v).apply()

    var ttsVoice: String?
        get() = p.getString("tts_voice", null)
        set(v) = p.edit().putString("tts_voice", v).apply()

    var ttsRate: Float
        get() = p.getFloat("tts_rate", 0.9f)
        set(v) = p.edit().putFloat("tts_rate", v).apply()

    // ---------- Azure (Microsoft Foundry): one endpoint + key for the AI and the voices ----------
    var azureEndpoint: String
        get() = p.getString("az_endpoint", "") ?: ""
        set(v) = p.edit().putString("az_endpoint", v.trim()).apply()

    var azureKey: String
        get() = p.getString("az_key", "") ?: ""
        set(v) = p.edit().putString("az_key", v.trim()).apply()

    val azureConfigured: Boolean get() = azureEndpoint.isNotBlank() && azureKey.isNotBlank()

    var azureDeployment: String
        get() = fixDeployment(p.getString("az_deployment", "") ?: "").ifBlank { DEFAULT_DEPLOYMENT }
        set(v) = p.edit().putString("az_deployment", v.trim()).apply()

    /** "azure" (natural neural voices) or "phone". Azure by default once set up. */
    var ttsSource: String
        get() = p.getString("tts_source", null) ?: if (azureConfigured) "azure" else "phone"
        set(v) = p.edit().putString("tts_source", v).apply()

    var azureVoice: String
        get() = p.getString("az_voice", null)
            ?.takeIf { v -> com.malhaeyo.korean.logic.AzureVoices.options.any { it.first == v } }
            ?: com.malhaeyo.korean.logic.AzureVoices.DEFAULT
        set(v) = p.edit().putString("az_voice", v).apply()

    /** "system", "light" or "dark". */
    var themeMode: String
        get() = p.getString("theme", "system") ?: "system"
        set(v) = p.edit().putString("theme", v).apply()

    var lastUpdateCheck: Long
        get() = p.getLong("last_update_check", 0)
        set(v) = p.edit().putLong("last_update_check", v).apply()

    /** Whether the starter topics were added (only once, so deleting them is permanent). */
    var starterAdded: Boolean
        get() = p.getBoolean("starter_added", false)
        set(v) = p.edit().putBoolean("starter_added", v).apply()

    // ---------- Streak ----------
    val streak: Int get() = p.getInt("streak", 0)
    val bestStreak: Int get() = p.getInt("best", 0)
    val freezes: Int get() = p.getInt("freezes", 0)
    val lastDay: Long get() = p.getLong("last_day", Long.MIN_VALUE)
    val practicedDays: Set<Long> get() = p.getStringSet("days", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
    val frozenDays: Set<Long> get() = p.getStringSet("frozen", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()

    /** Last day she really practised (freezes don't count), for "welcome back" messages. */
    val lastRealDay: Long get() = practicedDays.maxOrNull() ?: Long.MIN_VALUE

    fun practicedToday(): Boolean = lastDay == today()

    /**
     * Called on app start. If days were missed, spend freezes to bridge them,
     * otherwise reset the streak. Returns the number of freezes consumed.
     */
    fun refreshStreak(): Int {
        val t = today()
        val last = lastDay
        if (last == Long.MIN_VALUE || streak == 0) return 0
        val missed = (t - last - 1).toInt()
        if (missed <= 0) return 0
        return if (missed <= freezes) {
            val frozen = frozenDays.map { it.toString() }.toMutableSet()
            for (d in 1..missed) frozen += (last + d).toString()
            p.edit()
                .putInt("freezes", freezes - missed)
                .putLong("last_day", t - 1)
                .putStringSet("frozen", frozen)
                .apply()
            missed
        } else {
            p.edit().putInt("streak", 0).apply()
            0
        }
    }

    data class DayResult(val newDay: Boolean, val streak: Int, val earnedFreeze: Boolean)

    /** Marks today as practised. */
    fun completeDay(): DayResult {
        val t = today()
        if (lastDay == t) return DayResult(false, streak, false)
        val newStreak = if (lastDay == t - 1) streak + 1 else 1
        val earn = newStreak % 7 == 0 && freezes < MAX_FREEZES
        val days = p.getStringSet("days", emptySet())!!.toMutableSet().apply { add(t.toString()) }
        val trimmed = days.filter { (it.toLongOrNull() ?: 0) > t - 400 }.toSet()
        p.edit()
            .putInt("streak", newStreak)
            .putInt("best", maxOf(bestStreak, newStreak))
            .putLong("last_day", t)
            .putInt("freezes", if (earn) freezes + 1 else freezes)
            .putStringSet("days", trimmed)
            .apply()
        return DayResult(true, newStreak, earn)
    }

    // ---------- Daily counters & stats ----------
    val answeredToday: Int
        get() = if (p.getLong("count_day", -1) == today()) p.getInt("count_today", 0) else 0

    val totalAnswered: Int get() = p.getInt("total", 0)
    val totalCorrect: Int get() = p.getInt("total_ok", 0)

    // ---------- Spaced repetition ----------
    private var srsCache: MutableMap<String, Srs>? = null

    fun srs(): Map<String, Srs> {
        changes.intValue
        srsCache?.let { return it }
        val map = HashMap<String, Srs>()
        val raw = prefs.getString("srs", null)
        if (raw != null) {
            val o = JSONObject(raw)
            o.keys().forEach { k ->
                val parts = o.getString(k).split(",")
                if (parts.size == 2) map[k] = Srs(parts[0].toInt(), parts[1].toLong())
            }
        }
        srsCache = map
        return map
    }

    private fun saveSrs(map: Map<String, Srs>, edit: SharedPreferences.Editor) {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, "${v.box},${v.due}") }
        edit.putString("srs", o.toString())
    }

    fun record(itemId: String, correct: Boolean) {
        val map = HashMap(srs())
        val t = today()
        val old = map[itemId]
        val newBox = if (correct) ((old?.box ?: 0) + 1).coerceAtMost(INTERVALS.size - 1) else 0
        val due = if (correct) t + INTERVALS[newBox] else t + 1
        map[itemId] = Srs(newBox, due)
        srsCache = map
        val e = p.edit()
        saveSrs(map, e)
        e.putLong("count_day", t)
            .putInt("count_today", answeredToday + 1)
            .putInt("total", totalAnswered + 1)
            .putInt("total_ok", totalCorrect + if (correct) 1 else 0)
            .apply()
    }

    /** Drops progress of deleted items. */
    fun forget(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val map = HashMap(srs()); ids.forEach { map.remove(it) }
        srsCache = map
        val e = p.edit(); saveSrs(map, e); e.apply()
        val st = stars().toMutableMap(); var changed = false
        ids.forEach { if (st.remove(it) != null) changed = true }
        if (changed) saveStars(st)
    }

    /** Progress as JSON, for Export. */
    fun progressJson(): JSONObject = JSONObject()
        .put("srs", JSONObject(prefs.getString("srs", "{}") ?: "{}"))
        .put("stars", JSONObject(prefs.getString("stars", "{}") ?: "{}"))

    /** Restores exported progress (entries in the file win). */
    fun mergeProgress(o: JSONObject) {
        val srs = o.optJSONObject("srs") ?: JSONObject()
        val cur = JSONObject(prefs.getString("srs", "{}") ?: "{}")
        srs.keys().forEach { cur.put(it, srs.get(it)) }
        val stars = o.optJSONObject("stars") ?: JSONObject()
        val curStars = JSONObject(prefs.getString("stars", "{}") ?: "{}")
        stars.keys().forEach { curStars.put(it, stars.get(it)) }
        srsCache = null
        p.edit().putString("srs", cur.toString()).putString("stars", curStars.toString()).apply()
    }

    // ---------- Starred items (reminder notifications) ----------
    /** stage = index into the reminder intervals, nextAt = epoch millis of the next reminder. */
    data class Star(val stage: Int, val nextAt: Long)

    var starReminders: Boolean
        get() = p.getBoolean("star_reminders", true)
        set(v) = p.edit().putBoolean("star_reminders", v).apply()

    fun stars(): Map<String, Star> {
        val raw = p.getString("stars", null) ?: return emptyMap()
        val o = JSONObject(raw)
        return o.keys().asSequence().mapNotNull { k ->
            val parts = o.getString(k).split(",")
            if (parts.size == 2) k to Star(parts[0].toInt(), parts[1].toLong()) else null
        }.toMap()
    }

    private fun saveStars(m: Map<String, Star>) {
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, "${v.stage},${v.nextAt}") }
        p.edit().putString("stars", o.toString()).apply()
    }

    fun setStar(id: String, star: Star?) {
        val m = stars().toMutableMap()
        if (star == null) m.remove(id) else m[id] = star
        saveStars(m)
    }

    // ---------- Love-message rotation (avoid repeats) ----------
    fun recentMessages(kind: String): List<Int> =
        (p.getString("recent_$kind", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }

    fun rememberMessage(kind: String, index: Int, keep: Int) {
        val list = (listOf(index) + recentMessages(kind)).take(keep)
        p.edit().putString("recent_$kind", list.joinToString(",")).apply()
    }

    fun resetProgress() {
        srsCache = null
        p.edit()
            .remove("srs").remove("streak").remove("best").remove("freezes")
            .remove("last_day").remove("days").remove("frozen")
            .remove("count_day").remove("count_today").remove("total").remove("total_ok")
            .apply()
    }
}
