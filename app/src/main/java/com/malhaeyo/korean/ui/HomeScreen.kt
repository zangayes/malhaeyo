package com.malhaeyo.korean.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.malhaeyo.korean.AppViewModel
import com.malhaeyo.korean.Screen
import com.malhaeyo.korean.data.Store
import com.malhaeyo.korean.logic.Direction
import com.malhaeyo.korean.logic.Mode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

fun modeGlyph(m: Mode): ImageVector = when (m) {
    Mode.MIX -> Glyphs.Shuffle
    Mode.CHOOSE -> Glyphs.Choose
    Mode.TYPE -> Glyphs.Pen
    Mode.LISTEN -> Glyphs.Ear
    Mode.SPEAK -> Glyphs.Mic
    Mode.CARDS -> Glyphs.Cards
}

fun words(n: Int) = if (n == 1) "1 word" else "$n words"

@Composable
fun HomeScreen(vm: AppViewModel, dark: Boolean) {
    @Suppress("UNUSED_VARIABLE") val t = vm.tick
    val s = vm.store

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SmallCaps(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)))
                Spacer(Modifier.height(2.dp))
                Text("말해요", style = MaterialTheme.typography.headlineMedium)
            }
            GlyphButton(
                if (dark) Glyphs.Sun else Glyphs.Moon,
                if (dark) "Light mode" else "Night mode",
                { vm.setTheme(if (dark) "light" else "dark") },
            )
            GlyphButton(Glyphs.Gear, "Settings", { vm.screen = Screen.SETTINGS })
        }

        if (vm.update is AppViewModel.UpdateState.Available || vm.update is AppViewModel.UpdateState.Downloading) {
            UpdatePanel(vm, showCheckButton = false)
        }

        StreakPanel(vm)
        PracticePanel(vm)
        if (vm.starred.isNotEmpty()) StarredRow(vm)
        TopicsPanel(vm)
    }
}

@Composable
private fun StreakPanel(vm: AppViewModel) {
    val s = vm.store
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    val streak = s.streak
    val doneToday = s.practicedToday()

    Panel(padding = 0.dp) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (streak > 0) Glyphs.Flame else Glyphs.FlameOutline, null,
                Modifier.size(44.dp), tint = if (streak > 0) acc.flame else cs.onSurfaceVariant,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$streak", style = MaterialTheme.typography.displayLarge, color = if (streak > 0) acc.flame else cs.onSurface)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (streak == 1) "day" else "days",
                        style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
                Text(
                    when {
                        doneToday -> "Done for today. 잘했어!"
                        streak > 0 -> "One round today keeps it going."
                        else -> "Finish one round to start a streak."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                )
            }
        }
        Hairline()
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            MiniStat("Best streak", if (s.bestStreak == 1) "1 day" else "${s.bestStreak} days", Modifier.weight(1f))
            VHairline()
            MiniStat("Streak savers", "${s.freezes}", Modifier.weight(1f), Glyphs.Snow)
            VHairline()
            MiniStat("Words today", "${s.answeredToday}", Modifier.weight(1f))
        }
        Hairline()
        WeekStrip(vm, Modifier.padding(horizontal = 20.dp, vertical = 16.dp))
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier, glyph: ImageVector? = null) {
    val acc = LocalAccents.current
    Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SmallCaps(label)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (glyph != null) {
                Icon(glyph, null, Modifier.size(16.dp), tint = acc.ice)
                Spacer(Modifier.width(4.dp))
            }
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun WeekStrip(vm: AppViewModel, modifier: Modifier) {
    val s = vm.store
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    val today = Store.today()
    val practiced = s.practicedDays
    val frozen = s.frozenDays
    val names = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
    val shape = RoundedCornerShape(6.dp)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (offset in 6 downTo 0) {
            val day = today - offset
            val dow = LocalDate.ofEpochDay(day).dayOfWeek.value - 1
            val done = day in practiced
            val froze = day in frozen
            val isToday = offset == 0
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                SmallCaps(names[dow], color = if (isToday) cs.onSurface else cs.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f).clip(shape)
                        .background(
                            when {
                                done -> acc.flame.copy(alpha = 0.16f)
                                froze -> acc.ice.copy(alpha = 0.14f)
                                else -> cs.surfaceVariant
                            }
                        )
                        .border(
                            if (isToday) 1.5.dp else 0.dp,
                            if (isToday) cs.onSurface.copy(alpha = 0.6f) else cs.surfaceVariant,
                            shape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        done -> Icon(Glyphs.Flame, null, Modifier.size(18.dp), tint = acc.flame)
                        froze -> Icon(Glyphs.Snow, null, Modifier.size(18.dp), tint = acc.ice)
                    }
                }
            }
        }
    }
}

@Composable
private fun PracticePanel(vm: AppViewModel) {
    val cs = MaterialTheme.colorScheme
    val s = vm.store
    var picking by remember { mutableStateOf(false) }
    val chosen = vm.practiceTopics()
    val pool = vm.practicePool(chosen)
    val topicsLabel = when {
        chosen.isEmpty() -> "All topics"
        chosen.size == 1 -> vm.deck.category(chosen.first())?.name ?: "1 topic"
        else -> "${chosen.size} topics"
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallCaps("Practise")
        Panel(padding = 0.dp) {
            NavRow("What: $topicsLabel", words(pool.size), { picking = true }, Glyphs.Choose, cs.primary)
            Hairline()
            ModeGrid(vm)
            if (vm.mode != Mode.LISTEN && vm.mode != Mode.SPEAK) {
                Hairline()
                Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallCaps("Direction")
                    Segmented(Direction.entries, vm.direction, { it.label }, { vm.chooseDirection(it) })
                }
            }
        }
    }
    PrimaryButton(
        text = (if (s.practicedToday()) "Another round" else "Start today's round") + " · ${minOf(s.dailyGoal, pool.size.coerceAtLeast(1))} words",
        onClick = { vm.startSession() },
        enabled = pool.isNotEmpty(),
    )
    if (picking) TopicPicker(vm) { picking = false }
}

@Composable
private fun ModeGrid(vm: AppViewModel) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Mode.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { m ->
                    val sel = vm.mode == m
                    Column(
                        Modifier.weight(1f).clip(Corner)
                            .background(if (sel) cs.primary.copy(alpha = 0.10f) else cs.surface)
                            .border(if (sel) 1.5.dp else 1.dp, if (sel) cs.primary else cs.outlineVariant, Corner)
                            .clickable { vm.chooseMode(m) }
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(modeGlyph(m), null, Modifier.size(24.dp), tint = if (sel) cs.primary else cs.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Text(m.title, style = MaterialTheme.typography.labelLarge, color = if (sel) cs.primary else cs.onSurface)
                    }
                }
            }
        }
        Text(
            vm.mode.desc, Modifier.fillMaxWidth().padding(top = 2.dp),
            style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
}

/** Multi-select of topics for practice; nothing ticked = all topics. */
@Composable
private fun TopicPicker(vm: AppViewModel, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var sel by remember { mutableStateOf(vm.practiceTopics()) }
    PaperDialog(onDismiss) {
        Column(Modifier.padding(vertical = 18.dp)) {
            Text("What do you want to practise?", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 22.dp))
            Spacer(Modifier.height(10.dp))
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                PickRow("All topics", "Random mix of everything", sel.isEmpty()) { sel = emptySet() }
                vm.deck.categories.forEach { c ->
                    Hairline()
                    PickRow(c.name, words(vm.deck.itemsOf(c.id).size), c.id in sel) {
                        sel = if (c.id in sel) sel - c.id else sel + c.id
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton("Done", { vm.store.practiceCats = sel; onDismiss() }, Modifier.padding(horizontal = 22.dp))
        }
    }
}

@Composable
private fun PickRow(title: String, detail: String, checked: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckSquare(checked)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StarredRow(vm: AppViewModel) {
    val cs = MaterialTheme.colorScheme
    val total = vm.starred.size
    val due = vm.dueStarCount()
    Panel(padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().height(68.dp).clickable { vm.startStarReview() }.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Glyphs.StarFilled, null, Modifier.size(24.dp), tint = cs.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Starred", style = MaterialTheme.typography.titleMedium)
                Text(
                    "$total saved" + if (due > 0) " · $due due now" else " · next reminder scheduled",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1,
                )
            }
            Text("Review", style = MaterialTheme.typography.labelLarge, color = cs.primary)
        }
    }
}

@Composable
private fun TopicsPanel(vm: AppViewModel) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallCaps("Your topics")
        if (vm.deck.categories.isNotEmpty()) {
            Panel(padding = 0.dp) {
                vm.deck.categories.forEachIndexed { i, c ->
                    if (i > 0) Hairline()
                    val items = vm.deck.itemsOf(c.id)
                    val known = vm.knownCount(items)
                    NavRow(c.name, "${words(items.size)} · $known known", { vm.openTopic(c.id) })
                }
            }
        } else {
            Note("No topics yet. What did you learn in class today?")
        }
        QuietButton("New topic", { vm.startNewTopic() }, Modifier.fillMaxWidth().height(52.dp), icon = Glyphs.Plus, color = cs.primary)
        Spacer(Modifier.height(8.dp))
    }
}
