package com.malhaeyo.korean.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.malhaeyo.korean.AppViewModel
import com.malhaeyo.korean.CheckState
import com.malhaeyo.korean.Phase
import com.malhaeyo.korean.data.Item
import com.malhaeyo.korean.logic.Dir
import com.malhaeyo.korean.logic.ExType
import com.malhaeyo.korean.logic.Exercise
import com.malhaeyo.korean.logic.Verdict

@Composable
fun PracticeScreen(vm: AppViewModel) {
    val ex = vm.current ?: return
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val results = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
            if (results.isNotEmpty()) vm.submitSpeech(results)
        }
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) vm.message = "Without notifications I can't remind you of starred words."
    }
    val listen: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "한국어로 말해 보세요…")
        }
        try { speechLauncher.launch(intent) } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No speech recognition on this phone – install or enable the Google app.", Toast.LENGTH_LONG).show()
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        // ---- top bar
        Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyphs.Close, "Quit", { vm.quitSession() })
            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(cs.surfaceVariant)) {
                Box(
                    Modifier.fillMaxWidth(vm.index.toFloat() / vm.exercises.size).fillMaxHeight()
                        .clip(CircleShape).background(cs.primary)
                )
            }
            Spacer(Modifier.width(14.dp))
            Text("${vm.index + 1} / ${vm.exercises.size}", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            // the hint only makes sense while Korean text is on screen
            val koreanVisible = (ex.dir == Dir.KO_EN && ex.type != ExType.LISTEN) ||
                (ex.type == ExType.CHOICE) || vm.phase == Phase.FEEDBACK
            if (ex.item.rom.isNotBlank() && koreanVisible) {
                GlyphButton(
                    Glyphs.Eye, if (vm.hint) "Hide romanization" else "Show romanization",
                    { vm.hint = !vm.hint }, tint = if (vm.hint) cs.primary else cs.onSurfaceVariant,
                )
            }
            val starred = vm.isStarred(ex.item)
            GlyphButton(
                if (starred) Glyphs.StarFilled else Glyphs.Star,
                if (starred) "Remove star" else "Star – remind me later",
                {
                    if (vm.toggleStar(ex.item) && Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                tint = if (starred) cs.primary else cs.onSurfaceVariant,
            )
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            val topic = vm.deck.category(ex.item.cat)?.name ?: ""
            SmallCaps(
                (if (vm.starReview) "Starred" else topic) + "  ·  " + instruction(ex),
                color = if (vm.starReview) cs.primary else cs.onSurfaceVariant,
            )
            Prompt(vm, ex)
            when (ex.type) {
                ExType.CHOICE, ExType.LISTEN -> Options(vm, ex)
                ExType.TYPE -> if (vm.phase == Phase.ANSWER) TypeInput(vm, ex, listen)
                ExType.SPEAK -> if (vm.phase == Phase.ANSWER) SpeakInput(vm, ex, listen)
                ExType.CARD -> Unit
            }
            if (vm.phase == Phase.FEEDBACK) Feedback(vm, ex)
            Spacer(Modifier.height(4.dp))
        }
        BottomBar(vm, ex)
    }
}

private fun instruction(ex: Exercise): String = when (ex.type) {
    ExType.CHOICE -> if (ex.dir == Dir.EN_KO) "Choose the Korean" else "What does it mean?"
    ExType.TYPE -> if (ex.dir == Dir.EN_KO) "Write it in Korean" else "Write the meaning"
    ExType.LISTEN -> "Listen"
    ExType.SPEAK -> "Say it in Korean"
    ExType.CARD -> if (ex.dir == Dir.EN_KO) "How do you say it?" else "What does it mean?"
}

/** The question: English meaning, Korean text, or (listening) just the sound. */
@Composable
private fun Prompt(vm: AppViewModel, ex: Exercise) {
    val cs = MaterialTheme.colorScheme
    when {
        ex.type == ExType.LISTEN -> {
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(104.dp).clip(CircleShape).border(1.5.dp, cs.primary, CircleShape)
                        .background(cs.primary.copy(alpha = 0.07f)).clickable { vm.speak(ex.item.ko) },
                    contentAlignment = Alignment.Center,
                ) { Icon(Glyphs.Speaker, "Play again", Modifier.size(42.dp), tint = cs.primary) }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { vm.speak(ex.item.ko, slow = true) }) {
                    Text("Play slowly", color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                }
                if (vm.phase == Phase.ANSWER) {
                    Text("What does it mean?", style = MaterialTheme.typography.headlineSmall)
                }
            }
        }
        ex.dir == Dir.EN_KO -> Text(ex.item.meaning, style = MaterialTheme.typography.headlineMedium)
        else -> Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ex.item.ko, style = KoreanLarge, modifier = Modifier.weight(1f))
                GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(ex.item.ko) })
                SlowButton { vm.speak(ex.item.ko, slow = true) }
            }
            if (vm.hint && ex.item.rom.isNotBlank()) {
                Text(ex.item.rom, style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant, fontStyle = FontStyle.Italic)
            }
        }
    }
}

@Composable
private fun Options(vm: AppViewModel, ex: Exercise) {
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    val answered = vm.phase == Phase.FEEDBACK
    val showKorean = ex.dir == Dir.EN_KO
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ex.options.forEach { opt ->
            val isAnswer = opt.id == ex.item.id
            val isChosen = opt.id == vm.chosen?.id
            val tone = when {
                answered && isAnswer -> acc.good
                answered && isChosen -> acc.bad
                else -> null
            }
            Column(
                Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(Corner)
                    .background(tone?.copy(alpha = 0.12f) ?: cs.surface)
                    .border(if (tone != null) 1.5.dp else 1.dp, tone ?: cs.outline, Corner)
                    .clickable(enabled = !answered) { vm.choose(opt) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                if (showKorean) {
                    Text(opt.ko, style = KoreanSmall, color = tone ?: cs.onSurface)
                    if (vm.hint && opt.rom.isNotBlank()) {
                        Text(opt.rom, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                } else {
                    Text(opt.meaning, style = MaterialTheme.typography.titleLarge, color = tone ?: cs.onSurface)
                }
            }
        }
    }
}

@Composable
private fun TypeInput(vm: AppViewModel, ex: Exercise, listen: () -> Unit) {
    val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    val submit = { focusManager.clearFocus(); vm.submitTyped() }
    val korean = ex.dir == Dir.EN_KO
    OutlinedTextField(
        value = vm.input,
        onValueChange = { if (it.contains('\n')) { vm.input = it.replace("\n", " ").trim(); submit() } else vm.input = it },
        modifier = Modifier.fillMaxWidth().focusRequester(focus).submitOnEnter(submit),
        placeholder = { Text(if (korean) "한국어로…" else "In English…", fontStyle = FontStyle.Italic) },
        textStyle = if (korean) KoreanMedium else MaterialTheme.typography.titleLarge,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done, autoCorrectEnabled = !korean),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        shape = Corner,
        colors = inputColors(),
    )
    LaunchedEffect(ex) { runCatching { focus.requestFocus() } }
    if (korean) QuietButton("Say it instead", listen, Modifier.fillMaxWidth(), icon = Glyphs.Mic)
    TextButton(onClick = { vm.reveal() }, modifier = Modifier.fillMaxWidth()) {
        Text("I don't know – show me", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SpeakInput(vm: AppViewModel, ex: Exercise, listen: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(104.dp).clip(CircleShape).border(1.5.dp, cs.primary, CircleShape)
                .background(cs.primary.copy(alpha = 0.07f)).clickable { listen() },
            contentAlignment = Alignment.Center,
        ) { Icon(Glyphs.Mic, "Speak", Modifier.size(42.dp), tint = cs.primary) }
        Spacer(Modifier.height(10.dp))
        Text("Tap and say it out loud", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
    }
    OutlinedTextField(
        value = vm.input,
        onValueChange = { vm.input = it.replace("\n", " ") },
        modifier = Modifier.fillMaxWidth().submitOnEnter { focusManager.clearFocus(); vm.submitTyped() },
        placeholder = { Text("…or type it", fontStyle = FontStyle.Italic) },
        textStyle = KoreanMedium,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); vm.submitTyped() }),
        singleLine = true,
        shape = Corner,
        colors = inputColors(),
    )
    TextButton(onClick = { vm.reveal() }, modifier = Modifier.fillMaxWidth()) {
        Text("I don't know – show me", color = cs.onSurfaceVariant)
    }
}

@Composable
private fun Feedback(vm: AppViewModel, ex: Exercise) {
    val cs = MaterialTheme.colorScheme
    val m = vm.match
    when {
        ex.type == ExType.CARD -> ResultLine(Tone.NEUTRAL, "Did you know it?", "Be honest – it helps the app help you.")
        vm.gaveUp -> ResultLine(Tone.NEUTRAL, "Here it is.", "It'll come back soon – you'll get it next time.")
        ex.type == ExType.CHOICE || ex.type == ExType.LISTEN ->
            if (vm.counted == true) ResultLine(Tone.GOOD, "맞아요!", "That's right.")
            else ResultLine(Tone.BAD, "Not quite.", "No worries – it comes back at the end.")
        // the AI tutor's verdict replaces the strict matcher's
        vm.aiCheck is CheckState.Loading || vm.aiCheck is CheckState.Done -> Unit
        m != null -> when (m.verdict) {
            Verdict.CORRECT -> ResultLine(Tone.GOOD, "맞아요!", "That's right.")
            Verdict.CLOSE -> ResultLine(Tone.ALMOST, "Almost!", m.hint ?: "Does it count?")
            Verdict.WRONG -> ResultLine(Tone.BAD, "Not quite.", "Here's the answer.")
        }
    }
    if (m != null && vm.input.isNotBlank() && m.verdict != Verdict.CORRECT && !vm.gaveUp) {
        Labeled("You answered") {
            Text(vm.input, style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic, color = cs.onSurfaceVariant)
        }
    }
    AiCheckPanel(vm, ex)
    AnswerCard(vm, ex.item)
}

/** The AI's verdict on a typed/spoken answer: would people understand her? Plus the natural way to say it. */
@Composable
private fun AiCheckPanel(vm: AppViewModel, ex: Exercise) {
    val cs = MaterialTheme.colorScheme
    val toKorean = ex.dir == Dir.EN_KO
    when (val st = vm.aiCheck) {
        CheckState.Idle -> Unit
        CheckState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.primary)
            Spacer(Modifier.width(12.dp))
            Text(
                if (toKorean) "Checking if people would understand you…" else "Checking your meaning…",
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
        }
        is CheckState.Error -> Note(st.message, LocalAccents.current.bad)
        is CheckState.Done -> {
            val c = st.check
            val (tone, title) = when {
                c.level == "good" -> Tone.GOOD to if (toKorean) "People would understand you!" else "Right meaning!"
                c.understood -> Tone.ALMOST to if (toKorean) "Understandable – one small thing" else "Basically right"
                else -> Tone.BAD to if (toKorean) "Hard to understand" else "Not quite the meaning"
            }
            val color = toneColor(tone)
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Glyphs.Spark, null, Modifier.size(16.dp), tint = color)
                    Spacer(Modifier.width(8.dp))
                    SmallCaps("AI tutor", color = color)
                }
                Spacer(Modifier.height(6.dp))
                Text(title, style = MaterialTheme.typography.titleLarge, color = color)
                if (c.feedback.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(c.feedback, style = MaterialTheme.typography.bodyLarge)
                }
                c.natural?.let { n ->
                    Spacer(Modifier.height(12.dp)); Hairline(); Spacer(Modifier.height(10.dp))
                    SmallCaps("Natural way to say it")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(n, Modifier.weight(1f), style = KoreanMedium)
                        GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(n) })
                    }
                }
            }
        }
    }
}

/** The full answer: Hangul with audio, romanization, all meanings, note and example. */
@Composable
fun AnswerCard(vm: AppViewModel, item: Item) {
    val cs = MaterialTheme.colorScheme
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.ko, style = KoreanMedium, modifier = Modifier.weight(1f))
            GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(item.ko) })
            SlowButton { vm.speak(item.ko, slow = true) }
        }
        if (item.rom.isNotBlank()) Text(item.rom, style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant, fontStyle = FontStyle.Italic)
        Spacer(Modifier.height(6.dp))
        Text(item.en.joinToString(" · "), style = MaterialTheme.typography.titleLarge)
        item.note?.let {
            Spacer(Modifier.height(12.dp))
            Note(it)
        }
        item.example?.let { exKo ->
            Spacer(Modifier.height(12.dp)); Hairline(); Spacer(Modifier.height(10.dp))
            SmallCaps("Example")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(exKo, style = KoreanSmall)
                    item.exampleEn?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant) }
                }
                GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(exKo) })
            }
        }
    }
}

@Composable
private fun BottomBar(vm: AppViewModel, ex: Exercise) {
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    Column(Modifier.fillMaxWidth().background(cs.background)) {
        Hairline()
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            when {
                vm.phase == Phase.ANSWER && (ex.type == ExType.TYPE || ex.type == ExType.SPEAK) ->
                    PrimaryButton("Check", { vm.submitTyped() }, enabled = vm.input.isNotBlank())
                vm.phase == Phase.ANSWER && ex.type == ExType.CARD ->
                    PrimaryButton("Show answer", { vm.reveal() })
                vm.phase == Phase.ANSWER ->
                    Text("Tap the right answer.", Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                vm.counted == null -> {
                    val card = ex.type == ExType.CARD
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { vm.override(false); vm.next() },
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = Corner,
                            border = androidx.compose.foundation.BorderStroke(1.dp, acc.bad),
                        ) {
                            Icon(Glyphs.Cross, null, Modifier.size(18.dp), tint = acc.bad)
                            Spacer(Modifier.width(8.dp))
                            Text(if (card) "Not yet" else "Doesn't count", color = acc.bad, style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = { vm.override(true); vm.next() },
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = Corner,
                            elevation = null,
                            colors = ButtonDefaults.buttonColors(containerColor = acc.good, contentColor = cs.surface),
                        ) {
                            Icon(Glyphs.Check, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (card) "I knew it" else "Count it", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                else -> {
                    val ok = vm.counted == true
                    if ((ex.type == ExType.TYPE || ex.type == ExType.SPEAK) && !vm.gaveUp && vm.aiCheck != CheckState.Loading) {
                        TextButton(onClick = { vm.override(!ok) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Text(
                                if (ok) "Counts as correct · change" else "Counts as wrong · change",
                                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                            )
                        }
                    }
                    PrimaryButton(
                        if (vm.index + 1 >= vm.exercises.size) "Finish" else "Next",
                        { vm.next() },
                        color = if (ok) acc.good else cs.primary,
                    )
                }
            }
        }
    }
}

/** Replays the Korean more slowly. */
@Composable
private fun SlowButton(onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text("Slow", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
