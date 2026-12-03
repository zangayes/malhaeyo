package com.malhaeyo.korean

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.malhaeyo.korean.ai.AiBackend
import com.malhaeyo.korean.ai.AiException
import com.malhaeyo.korean.ai.AzureOpenAiBackend
import com.malhaeyo.korean.ai.Tutor
import com.malhaeyo.korean.data.Category
import com.malhaeyo.korean.data.Deck
import com.malhaeyo.korean.data.DeckIO
import com.malhaeyo.korean.data.Item
import com.malhaeyo.korean.data.Store
import com.malhaeyo.korean.data.newId
import com.malhaeyo.korean.logic.AzureVoice
import com.malhaeyo.korean.logic.AzureVoiceConfig
import com.malhaeyo.korean.logic.Dir
import com.malhaeyo.korean.logic.Direction
import com.malhaeyo.korean.logic.ExType
import com.malhaeyo.korean.logic.Exercise
import com.malhaeyo.korean.logic.MatchResult
import com.malhaeyo.korean.logic.Matcher
import com.malhaeyo.korean.logic.Mode
import com.malhaeyo.korean.logic.SessionBuilder
import com.malhaeyo.korean.logic.Speaker
import com.malhaeyo.korean.logic.Verdict
import com.malhaeyo.korean.notify.Love
import com.malhaeyo.korean.notify.Milestone
import com.malhaeyo.korean.notify.Reminder
import com.malhaeyo.korean.notify.Stars
import com.malhaeyo.korean.notify.Surprise
import com.malhaeyo.korean.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class Screen { SETUP, HOME, TOPIC, NEW_TOPIC, PRACTICE, SUMMARY, SETTINGS }
enum class Phase { ANSWER, FEEDBACK }

data class Summary(
    val correct: Int,
    val total: Int,
    val streak: Int,
    val newDay: Boolean,
    val earnedFreeze: Boolean,
    val line: String,
    val milestone: Love.Msg? = null,
    val starReview: Boolean = false,
)

/** An AI-proposed item in the preview list; [keep] = ticked. */
data class Draft(val item: Item, val keep: Boolean = true)

sealed interface CheckState {
    data object Idle : CheckState
    data object Loading : CheckState
    data class Done(val check: com.malhaeyo.korean.ai.AiCheck) : CheckState
    data class Error(val message: String) : CheckState
}

sealed interface GenState {
    data object Idle : GenState
    data object Loading : GenState
    data class Error(val message: String) : GenState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val store = Store(app)
    val speaker = Speaker(app, store.ttsEngine, store.ttsVoice, store.ttsRate).also { sp ->
        sp.onError = { msg -> message = msg }
    }

    var screen by mutableStateOf(if (store.setupDone) Screen.HOME else Screen.SETUP)
    var message by mutableStateOf<String?>(null)
    var themeMode by mutableStateOf(store.themeMode); private set
    /** Bumped when something outside the observable store changed. */
    var tick by mutableIntStateOf(0); private set
    fun bump() { tick++ }

    fun setTheme(mode: String) { themeMode = mode; store.themeMode = mode }

    // ================================================================ topics

    var deck by mutableStateOf(Deck.EMPTY); private set

    init {
        var d = DeckIO.load(app)
        if (d == null) {
            d = if (!store.starterAdded) runCatching { DeckIO.starter(app) }.getOrDefault(Deck.EMPTY) else Deck.EMPTY
            store.starterAdded = true
            DeckIO.save(app, d)
        }
        deck = d
    }

    private fun saveDeck(d: Deck) {
        deck = d
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try { DeckIO.save(app, d) } catch (e: Exception) {
                withContext(Dispatchers.Main) { message = "Couldn't save: ${e.message}" }
            }
        }
    }

    /** The topic shown on the topic screen. */
    var openTopicId by mutableStateOf<String?>(null); private set
    val openTopic: Category? get() = openTopicId?.let { deck.category(it) }

    fun openTopic(id: String) { openTopicId = id; screen = Screen.TOPIC }

    fun createTopic(name: String): String {
        val c = Category(newId("c"), name.trim().ifBlank { "New topic" }, System.currentTimeMillis())
        saveDeck(deck.copy(categories = deck.categories + c))
        return c.id
    }

    fun renameTopic(id: String, name: String) {
        if (name.isBlank()) return
        saveDeck(deck.copy(categories = deck.categories.map { if (it.id == id) it.copy(name = name.trim()) else it }))
    }

    fun deleteTopic(id: String) {
        val gone = deck.itemsOf(id).map { it.id }
        saveDeck(Deck(deck.categories.filter { it.id != id }, deck.items.filter { it.cat != id }))
        store.forget(gone)
        store.practiceCats = store.practiceCats - id
        starred = store.stars()
        Stars.schedule(getApplication())
        if (openTopicId == id) { openTopicId = null; screen = Screen.HOME }
        message = "Topic deleted."
    }

    /** Adds or replaces an item (same id = edit). Returns false when Hangul or meaning is missing. */
    fun saveItem(item: Item): Boolean {
        if (item.ko.isBlank() || item.en.isEmpty()) return false
        val exists = deck.items.any { it.id == item.id }
        saveDeck(deck.copy(items = if (exists) deck.items.map { if (it.id == item.id) item else it } else deck.items + item))
        return true
    }

    fun deleteItem(id: String) {
        saveDeck(deck.copy(items = deck.items.filter { it.id != id }))
        store.forget(listOf(id))
        starred = store.stars()
        Stars.schedule(getApplication())
    }

    fun knownCount(items: List<Item>): Int {
        val srs = store.srs()
        return items.count { (srs[it.id]?.box ?: 0) >= Store.KNOWN_BOX }
    }

    // ================================================================ AI topic creation

    /** Target topic for "Add more with AI"; null = create a new topic. */
    var genTarget by mutableStateOf<String?>(null); private set
    var genTopic by mutableStateOf("")
    var genCount by mutableIntStateOf(12)
    var genState by mutableStateOf<GenState>(GenState.Idle); private set
    var draftTitle by mutableStateOf("")
    val drafts = mutableStateListOf<Draft>()
    private var draftCatId: String = ""

    fun aiBackend(): AiBackend? =
        if (store.azureConfigured) AzureOpenAiBackend(store.azureEndpoint, store.azureKey, store.azureDeployment) else null

    val hasAi: Boolean get() = store.azureConfigured

    /** Opens the "new topic" screen; with [target], new items go into that topic. */
    fun startNewTopic(target: String? = null) {
        genTarget = target
        genTopic = target?.let { deck.category(it)?.name } ?: ""
        genState = GenState.Idle
        drafts.clear(); draftTitle = ""
        screen = Screen.NEW_TOPIC
    }

    fun generate() {
        val backend = aiBackend() ?: run { genState = GenState.Error("Add the Azure key in Settings to create topics with AI."); return }
        if (genTopic.isBlank() || genState == GenState.Loading) return
        genState = GenState.Loading
        val target = genTarget
        draftCatId = target ?: newId("c")
        val existing = target?.let { deck.itemsOf(it) } ?: emptyList()
        viewModelScope.launch {
            genState = try {
                val d = Tutor.generate(backend, genTopic, genCount, existing, draftCatId)
                drafts.clear(); drafts.addAll(d.items.map { Draft(it) })
                draftTitle = target?.let { deck.category(it)?.name } ?: d.title
                GenState.Idle
            } catch (e: AiException) {
                GenState.Error(e.message ?: "Something went wrong.")
            } catch (e: Exception) {
                GenState.Error("Something went wrong: ${e.javaClass.simpleName}")
            }
        }
    }

    fun toggleDraft(i: Int) { drafts.getOrNull(i)?.let { drafts[i] = it.copy(keep = !it.keep) } }
    fun editDraft(i: Int, item: Item) { drafts.getOrNull(i)?.let { drafts[i] = it.copy(item = item) } }

    /** Saves the ticked items: into the target topic, or as a new topic. */
    fun saveDrafts() {
        val kept = drafts.filter { it.keep }.map { it.item.copy(cat = draftCatId) }
        if (kept.isEmpty()) { message = "Tick at least one item."; return }
        val target = genTarget
        val cats = if (target == null) {
            deck.categories + Category(draftCatId, draftTitle.trim().ifBlank { genTopic.trim() }, System.currentTimeMillis())
        } else deck.categories
        saveDeck(Deck(cats, deck.items + kept))
        drafts.clear()
        message = if (target == null) "New topic saved – ${kept.size} items." else "Added ${kept.size} items."
        openTopic(draftCatId)
    }

    // ================================================================ practice

    var mode by mutableStateOf(runCatching { Mode.valueOf(store.lastMode) }.getOrDefault(Mode.MIX))
    var direction by mutableStateOf(runCatching { Direction.valueOf(store.direction) }.getOrDefault(Direction.MIXED))

    fun chooseMode(m: Mode) { mode = m; store.lastMode = m.name }
    fun chooseDirection(d: Direction) { direction = d; store.direction = d.name }

    /** Topics chosen on Home (empty = all), limited to topics that still exist. */
    fun practiceTopics(): Set<String> {
        val ids = deck.categories.map { it.id }.toSet()
        return store.practiceCats.intersect(ids)
    }

    fun practicePool(cats: Set<String> = practiceTopics()): List<Item> =
        if (cats.isEmpty()) deck.items else deck.items.filter { it.cat in cats }

    val exercises = mutableStateListOf<Exercise>()
    var index by mutableIntStateOf(0); private set
    var phase by mutableStateOf(Phase.ANSWER); private set
    var input by mutableStateOf("")
    var match by mutableStateOf<MatchResult?>(null); private set
    var chosen by mutableStateOf<Item?>(null); private set
    /** Whether the current answer counts as correct; null = she decides. */
    var counted by mutableStateOf<Boolean?>(null); private set
    var gaveUp by mutableStateOf(false); private set
    /** AI check of a typed/spoken answer that didn't match exactly. */
    var aiCheck by mutableStateOf<CheckState>(CheckState.Idle); private set
    private var overridden = false
    /** Romanization visible on the current card. */
    var hint by mutableStateOf(false)
    var summary by mutableStateOf<Summary?>(null); private set
    var starReview by mutableStateOf(false); private set
    private var sessionCorrect = 0
    private var sessionTotal = 0
    private var requeued = 0
    private var returnTo = Screen.HOME

    val current: Exercise? get() = exercises.getOrNull(index)

    /** Starts a round; [cats] = these topics only (from a topic screen), else the Home selection. */
    fun startSession(cats: Set<String>? = null) {
        val pool = practicePool(cats ?: practiceTopics())
        val list = SessionBuilder.build(pool, deck.items, store.srs(), mode, direction, store.dailyGoal, Store.today())
        if (list.isEmpty()) { message = "No words yet – create a topic first."; return }
        returnTo = if (cats != null) Screen.TOPIC else Screen.HOME
        exercises.clear(); exercises.addAll(list)
        index = 0; sessionCorrect = 0; sessionTotal = 0; requeued = 0
        starReview = false
        resetItemState()
        screen = Screen.PRACTICE
    }

    private fun resetItemState() {
        phase = Phase.ANSWER; input = ""; match = null; chosen = null; counted = null; gaveUp = false
        aiCheck = CheckState.Idle; overridden = false
        hint = store.showRomanization
        speaker.stop()
        val ex = current ?: return
        speaker.prefetch(ex.item.ko)
        if (ex.type == ExType.LISTEN) speaker.speak(ex.item.ko)
    }

    private fun afterAnswer() {
        phase = Phase.FEEDBACK
        val ex = current ?: return
        // hear the Korean after every answer (the listen exercise already played it)
        if (store.autoSpeak && ex.type != ExType.LISTEN) speaker.speak(ex.item.ko)
    }

    fun choose(option: Item) {
        val ex = current ?: return
        if (phase != Phase.ANSWER) return
        chosen = option
        counted = option.id == ex.item.id
        afterAnswer()
    }

    fun submitTyped() {
        val ex = current ?: return
        if (input.isBlank() || phase != Phase.ANSWER) return
        val res = if (ex.dir == Dir.EN_KO) Matcher.checkKorean(input, listOf(ex.item.ko))
        else Matcher.checkEnglish(input, ex.item.en)
        grade(res)
    }

    /** Speech is graded on the first result; if only an alternative is right, it becomes "close". */
    fun submitSpeech(results: List<String>) {
        val ex = current ?: return
        val clean = results.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty() || phase != Phase.ANSWER) return
        input = clean.first()
        var res = Matcher.checkKorean(clean.first(), listOf(ex.item.ko))
        if (res.verdict != Verdict.CORRECT && clean.drop(1).any { Matcher.checkKorean(it, listOf(ex.item.ko)).verdict == Verdict.CORRECT }) {
            res = res.copy(verdict = Verdict.CLOSE, hint = "The recogniser wasn't sure – did you say it right?")
        }
        grade(res)
    }

    private fun grade(res: MatchResult) {
        match = res
        counted = when (res.verdict) {
            Verdict.CORRECT -> true
            Verdict.CLOSE -> null
            Verdict.WRONG -> false
        }
        afterAnswer()
        // not an exact match: let the AI judge whether people would understand her
        if (res.verdict != Verdict.CORRECT && hasAi) askAi()
    }

    fun askAi() {
        val ex = current ?: return
        val answer = input.trim().ifEmpty { return }
        val backend = aiBackend() ?: return
        aiCheck = CheckState.Loading
        val idx = index
        viewModelScope.launch {
            val result = try {
                CheckState.Done(Tutor.check(backend, ex.item, answer, toKorean = ex.dir == Dir.EN_KO))
            } catch (e: AiException) {
                CheckState.Error(e.message ?: "The AI couldn't check this one.")
            } catch (e: Exception) {
                CheckState.Error("The AI couldn't check this one (${e.javaClass.simpleName}).")
            }
            if (index != idx || phase != Phase.FEEDBACK) return@launch // she moved on
            aiCheck = result
            if (result is CheckState.Done && !overridden) counted = result.check.understood
        }
    }

    /** "Show answer": flashcards flip (she grades herself); other types count as not known. */
    fun reveal() {
        val ex = current ?: return
        if (phase != Phase.ANSWER) return
        if (ex.type == ExType.CARD) { counted = null } else { gaveUp = true; counted = false }
        afterAnswer()
    }

    fun override(correct: Boolean) { counted = correct; overridden = true }

    fun next() {
        val ex = current ?: return
        val ok = counted ?: return
        store.record(ex.item.id, ok)
        if (ex.item.id in starred) {
            Stars.reviewed(getApplication(), ex.item.id, ok)
            starred = store.stars()
        }
        sessionTotal++
        if (ok) sessionCorrect++
        else if (requeued < 3) {
            // once more at the end of the round, possibly as another exercise type
            exercises.add(SessionBuilder.make(ex.item, deck.items, if (starReview) Mode.CHOOSE else mode, direction, 0))
            requeued++
        }
        if (index + 1 >= exercises.size) finish() else { index++; resetItemState() }
    }

    private fun finish() {
        speaker.stop()
        val pct = if (sessionTotal > 0) 100 * sessionCorrect / sessionTotal else 0
        val line = Love.summary(store, pct)
        summary = if (starReview) {
            Summary(sessionCorrect, sessionTotal, store.streak, false, false, line, starReview = true)
        } else {
            val r = store.completeDay()
            val milestone = if (r.newDay) Love.milestone(store, r.streak) else null
            if (milestone != null) Milestone.show(getApplication(), r.streak)
            Summary(sessionCorrect, sessionTotal, r.streak, r.newDay, r.earnedFreeze, line, milestone)
        }
        bump()
        screen = Screen.SUMMARY
    }

    fun quitSession() {
        speaker.stop()
        bump()
        screen = if (returnTo == Screen.TOPIC && openTopic != null) Screen.TOPIC else Screen.HOME
    }

    fun afterSummary() {
        screen = if (returnTo == Screen.TOPIC && openTopic != null) Screen.TOPIC else Screen.HOME
    }

    fun anotherRound() {
        if (returnTo == Screen.TOPIC && openTopicId != null) startSession(setOf(openTopicId!!)) else startSession()
    }

    fun speak(text: String, slow: Boolean = false) = speaker.speak(text, slow)

    // ================================================================ starred

    var starred by mutableStateOf(store.stars()); private set

    fun isStarred(item: Item) = item.id in starred

    /** Returns true if the item is now starred. */
    fun toggleStar(item: Item): Boolean {
        val app = getApplication<Application>()
        val now = item.id !in starred
        if (now) Stars.star(app, item.id) else Stars.unstar(app, item.id)
        starred = store.stars()
        message = if (now) "Starred – it will come back as a reminder in about 2 hours." else "Removed from starred."
        return now
    }

    fun dueStarCount(): Int {
        val now = System.currentTimeMillis()
        return starred.values.count { it.nextAt <= now }
    }

    /** Round made of starred items: due ones first, at most 20 (doesn't count as the daily round). */
    fun startStarReview() {
        Stars.cancelNotification(getApplication())
        starred = store.stars()
        val byId = deck.items.associateBy { it.id }
        val now = System.currentTimeMillis()
        val ids = starred.entries.sortedWith(compareBy({ it.value.nextAt > now }, { it.value.nextAt })).map { it.key }
        val items = ids.mapNotNull { byId[it] }.take(20)
        if (items.isEmpty()) { message = "No starred words yet – tap the star on a tricky one."; return }
        val srs = store.srs()
        val m = if (mode == Mode.MIX) Mode.CHOOSE else mode
        exercises.clear()
        exercises.addAll(items.map { SessionBuilder.make(it, deck.items, m, direction, srs[it.id]?.box ?: 0) })
        index = 0; sessionCorrect = 0; sessionTotal = 0; requeued = 0
        starReview = true
        returnTo = Screen.HOME
        resetItemState()
        screen = Screen.PRACTICE
    }

    // ================================================================ setup & settings

    fun finishSetup(name: String) {
        store.nickname = name
        store.setupDone = true
        Reminder.sync(getApplication())
        Surprise.sync(getApplication())
        screen = Screen.HOME
    }

    fun syncReminder() = Reminder.sync(getApplication())
    fun syncSurprise() = Surprise.sync(getApplication())
    fun syncStars() = Stars.schedule(getApplication())

    fun resetProgress() {
        store.resetProgress()
        bump()
        message = "Progress reset. Your topics are still here."
    }

    // ---------------- voices

    fun applyVoiceSettings() {
        val useAzure = store.ttsSource == "azure" && store.azureConfigured
        speaker.configureAzure(if (useAzure) AzureVoiceConfig(store.azureKey, store.azureEndpoint, store.azureVoice) else null)
    }

    private val sample = "안녕하세요! 오늘도 화이팅!"

    fun chooseAzureVoice(name: String) {
        store.ttsSource = "azure"
        store.azureVoice = name
        applyVoiceSettings()
        speaker.speak(sample)
    }

    fun usePhoneVoice() {
        store.ttsSource = "phone"
        applyVoiceSettings()
        speaker.speak(sample)
    }

    fun choosePhoneVoice(name: String?) {
        store.ttsVoice = name
        speaker.setVoice(name)
        speaker.speak(sample)
    }

    fun choosePhoneEngine(pkg: String) {
        store.ttsEngine = pkg; store.ttsVoice = null
        speaker.setEngine(pkg)
    }

    fun chooseRate(rate: Float) {
        store.ttsRate = rate
        speaker.setRate(rate)
        speaker.speak("천천히 말해 주세요.")
    }

    data class AzureTest(val aiOk: Boolean, val aiMessage: String, val voiceOk: Boolean, val voiceMessage: String)

    var azureTest by mutableStateOf<AzureTest?>(null); private set
    var azureTesting by mutableStateOf(false); private set

    /** Checks the Azure endpoint + key: one tiny AI request and one voice clip. */
    fun testAzure() {
        if (!store.azureConfigured) return
        azureTesting = true; azureTest = null
        applyVoiceSettings()
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ai = try {
                AzureOpenAiBackend(store.azureEndpoint, store.azureKey, store.azureDeployment)
                    .complete("Reply with exactly: OK", "Connection test", 200, longTask = false)
                true to "AI works (model \"${store.azureDeployment}\")."
            } catch (e: Exception) { false to (e.message ?: "AI test failed.") }
            val voice = try {
                AzureVoice(app).audio(store.azureKey, store.azureEndpoint, store.azureVoice, store.ttsRate, sample)
                if (store.ttsSource == "azure") speaker.speak(sample)
                true to "Natural voices work."
            } catch (e: Exception) { false to (e.message ?: "Voice test failed.") }
            azureTest = AzureTest(ai.first, ai.second, voice.first, voice.second)
            azureTesting = false
        }
    }

    // ---------------- export / import

    fun exportTo(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                val json = DeckIO.toJson(deck).put("progress", store.progressJson()).toString(2)
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
                message = "Saved ${deck.categories.size} topics and ${deck.items.size} words."
            } catch (e: Exception) {
                message = "Export failed: ${e.message}"
            }
        }
    }

    /** Adds the file's topics and words; same ids are replaced by the file's version. Nothing is deleted. */
    fun importFrom(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                }
                val o = JSONObject(text)
                val incoming = DeckIO.fromJson(o)
                if (incoming.categories.isEmpty()) { message = "This file has no topics."; return@launch }
                val cats = LinkedHashMap<String, Category>()
                deck.categories.forEach { cats[it.id] = it }
                incoming.categories.forEach { cats[it.id] = it }
                val items = LinkedHashMap<String, Item>()
                deck.items.forEach { items[it.id] = it }
                incoming.items.forEach { items[it.id] = it }
                saveDeck(Deck(cats.values.toList(), items.values.toList()))
                o.optJSONObject("progress")?.let { store.mergeProgress(it) }
                starred = store.stars()
                Stars.schedule(app)
                bump()
                message = "Imported ${incoming.categories.size} topics and ${incoming.items.size} words."
            } catch (e: Exception) {
                message = "Couldn't read this file (${e.javaClass.simpleName})."
            }
        }
    }

    // ================================================================ app updates

    sealed interface UpdateState {
        data object Idle : UpdateState
        data object Checking : UpdateState
        data class Done(val message: String) : UpdateState
        data class Available(val release: Updater.Release) : UpdateState
        data class Downloading(val progress: Float) : UpdateState
        data class Error(val message: String) : UpdateState
    }

    var update by mutableStateOf<UpdateState>(UpdateState.Idle); private set

    init {
        val used = store.refreshStreak()
        if (used > 0) message = "A streak saver protected your streak."
        if (store.setupDone) {
            Reminder.sync(app)
            Surprise.sync(app)
        }
        Stars.schedule(app)
        applyVoiceSettings()
        // quiet background check, at most every 6 hours
        if (Updater.configured && System.currentTimeMillis() - store.lastUpdateCheck > 6 * 3600_000L) {
            checkForUpdates(manual = false)
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (!Updater.configured) {
            if (manual) update = UpdateState.Error("Updates aren't set up for this build.")
            return
        }
        if (update is UpdateState.Checking || update is UpdateState.Downloading) return
        if (manual) update = UpdateState.Checking
        viewModelScope.launch {
            val release = try { Updater.checkApp() } catch (e: Exception) {
                if (manual) update = UpdateState.Error("Couldn't check for updates (${e.message}).")
                return@launch
            }
            store.lastUpdateCheck = System.currentTimeMillis()
            update = when {
                release != null -> UpdateState.Available(release)
                !manual -> UpdateState.Idle
                else -> UpdateState.Done("Everything is up to date.")
            }
        }
    }

    fun installUpdate() {
        val st = update as? UpdateState.Available ?: return
        val app = getApplication<Application>()
        if (!Updater.canInstall(app)) {
            message = "Allow 'Install unknown apps' for 말해요, then come back and tap Update again."
            Updater.openInstallPermissionSettings(app)
            return
        }
        update = UpdateState.Downloading(0f)
        viewModelScope.launch {
            try {
                val file = Updater.download(app, st.release) { p -> update = UpdateState.Downloading(p) }
                update = st
                Updater.install(app, file)
            } catch (e: Exception) {
                update = UpdateState.Error("Download failed: ${e.message}")
            }
        }
    }

    override fun onCleared() {
        speaker.shutdown()
    }
}
