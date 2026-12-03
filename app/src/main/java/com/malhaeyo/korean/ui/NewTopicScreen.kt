package com.malhaeyo.korean.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.malhaeyo.korean.AppViewModel
import com.malhaeyo.korean.GenState
import com.malhaeyo.korean.Screen
import com.malhaeyo.korean.data.Item

private val EXAMPLES = listOf(
    "numbers 11–20", "family members", "ordering food", "telling the time",
    "-고 싶어요 (I want to…)", "days of the week", "at the convenience store", "making plans with friends",
)

/**
 * The main flow: she types what she learned, the AI proposes items, she unticks or edits them and saves.
 * Also used for "More with AI" on an existing topic ([AppViewModel.genTarget]).
 */
@Composable
fun NewTopicScreen(vm: AppViewModel) {
    val target = vm.genTarget?.let { vm.deck.category(it) }
    val back = { vm.screen = if (target != null) Screen.TOPIC else Screen.HOME }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyphs.Back, "Back", back)
        }
        if (vm.drafts.isEmpty()) AskStep(vm, target?.name) else PreviewStep(vm, target?.name)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AskStep(vm: AppViewModel, targetName: String?) {
    val cs = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val loading = vm.genState == GenState.Loading
    var manualName by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SmallCaps(if (targetName != null) "More for “$targetName”" else "New topic")
                Text(
                    if (targetName != null) "What else should it include?" else "What did you learn today?",
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    "Type it in plain words – a theme, a situation or a grammar point.",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                )
            }
        }
        item {
            OutlinedTextField(
                value = vm.genTopic,
                onValueChange = { vm.genTopic = it.replace("\n", " ") },
                modifier = Modifier.fillMaxWidth().submitOnEnter { focus.clearFocus(); vm.generate() },
                placeholder = { Text("e.g. family members", fontStyle = FontStyle.Italic) },
                textStyle = MaterialTheme.typography.titleLarge,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { focus.clearFocus(); vm.generate() }),
                minLines = 2,
                shape = Corner,
                colors = inputColors(),
                enabled = !loading,
            )
        }
        if (targetName == null) item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EXAMPLES.forEach { ex ->
                    Text(
                        ex,
                        Modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, cs.outline, RoundedCornerShape(16.dp))
                            .background(cs.surface).clickable(enabled = !loading) { vm.genTopic = ex }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.bodyMedium, color = cs.onSurface,
                    )
                }
            }
        }
        item {
            Labeled("How many") {
                Segmented(listOf(8, 12, 15), vm.genCount, { "$it" }, { vm.genCount = it })
            }
        }
        item {
            when (val g = vm.genState) {
                GenState.Loading -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 14.dp)) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = cs.primary)
                    Spacer(Modifier.width(12.dp))
                    Text("Writing your words…", color = cs.onSurfaceVariant)
                }
                is GenState.Error -> Note(g.message, LocalAccents.current.bad)
                GenState.Idle -> Unit
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Create with AI", { focus.clearFocus(); vm.generate() }, enabled = vm.genTopic.isNotBlank() && !loading && vm.hasAi)
                if (!vm.hasAi) Note("The AI needs the Azure key – add it in Settings. You can still add words yourself.")
                if (targetName == null) {
                    QuietButton("Add words myself instead", { manualName = true }, Modifier.fillMaxWidth(), icon = Glyphs.Pen)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
    if (manualName) NameDialog("Name your topic", vm.genTopic, "Create", { vm.openTopic(vm.createTopic(it)) }, { manualName = false })
}

@Composable
private fun PreviewStep(vm: AppViewModel, targetName: String?) {
    val cs = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf<Int?>(null) }
    val kept = vm.drafts.count { it.keep }
    val loading = vm.genState == GenState.Loading

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallCaps("Check the list")
                    if (targetName == null) {
                        Labeled("Topic name") {
                            TextInput(vm.draftTitle, { vm.draftTitle = it }, "Topic name", textStyle = MaterialTheme.typography.titleLarge)
                        }
                    } else {
                        Text("Adding to “$targetName”", style = MaterialTheme.typography.headlineSmall)
                    }
                    Text(
                        "Untick what you don't want, tap a word to change it.",
                        style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(vm.drafts) { i, d ->
                DraftRow(vm, d.item, d.keep, onToggle = { vm.toggleDraft(i) }, onEdit = { editing = i })
            }
            item {
                if (vm.genState is GenState.Error) Note((vm.genState as GenState.Error).message, LocalAccents.current.bad)
                Spacer(Modifier.height(8.dp))
            }
        }
        Column(Modifier.fillMaxWidth().background(cs.background)) {
            Hairline()
            Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuietButton(if (loading) "Writing…" else "Try again", { vm.generate() }, Modifier.weight(1f).height(52.dp), enabled = !loading)
                PrimaryButton("Save $kept", { vm.saveDrafts() }, Modifier.weight(1f), enabled = kept > 0 && !loading)
            }
        }
    }
    editing?.let { i ->
        val d = vm.drafts.getOrNull(i) ?: return@let
        ItemEditor(
            initial = d.item, title = "Edit",
            onSave = { vm.editDraft(i, it); editing = null },
            onDismiss = { editing = null },
            onListen = { vm.speak(it) },
        )
    }
}

@Composable
private fun DraftRow(vm: AppViewModel, item: Item, keep: Boolean, onToggle: () -> Unit, onEdit: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Panel(padding = 0.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.clickable(onClick = onToggle).padding(start = 14.dp, end = 10.dp, top = 18.dp, bottom = 18.dp),
            ) { CheckSquare(keep) }
            Column(Modifier.weight(1f).clickable(onClick = onEdit).padding(vertical = 10.dp)) {
                Text(item.ko, style = KoreanSmall, color = if (keep) cs.onSurface else cs.onSurfaceVariant)
                if (item.rom.isNotBlank()) Text(item.rom, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                Text(item.en.joinToString(" · "), style = MaterialTheme.typography.bodyLarge, color = if (keep) cs.onSurface else cs.onSurfaceVariant)
                item.note?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = cs.onSurfaceVariant)
                }
            }
            GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(item.ko) })
        }
    }
}
