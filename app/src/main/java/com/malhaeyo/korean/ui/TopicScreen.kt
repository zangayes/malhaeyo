package com.malhaeyo.korean.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.malhaeyo.korean.AppViewModel
import com.malhaeyo.korean.Screen
import com.malhaeyo.korean.data.Item
import com.malhaeyo.korean.data.newId

@Composable
fun TopicScreen(vm: AppViewModel) {
    @Suppress("UNUSED_VARIABLE") val t = vm.tick
    val topic = vm.openTopic ?: run {
        androidx.compose.runtime.LaunchedEffect(Unit) { vm.screen = Screen.HOME }
        return
    }
    val cs = MaterialTheme.colorScheme
    val items = vm.deck.itemsOf(topic.id)
    val known = vm.knownCount(items)
    var editing by remember { mutableStateOf<Item?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyphs.Back, "Back", { vm.screen = Screen.HOME })
            Spacer(Modifier.weight(1f))
            GlyphButton(Glyphs.Pen, "Rename topic", { renaming = true })
        }
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SmallCaps("Topic")
                    Text(topic.name, style = MaterialTheme.typography.headlineMedium)
                    Text("${words(items.size)} · $known known", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Practise this topic · ${vm.mode.title}", { vm.startSession(setOf(topic.id)) }, enabled = items.isNotEmpty())
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuietButton("More with AI", { vm.startNewTopic(topic.id) }, Modifier.weight(1f), icon = Glyphs.Spark, color = cs.primary)
                        QuietButton("Add a word", {
                            editing = Item(newId("i"), topic.id, "", emptyList(), created = System.currentTimeMillis())
                        }, Modifier.weight(1f), icon = Glyphs.Plus, color = cs.primary)
                    }
                }
            }
            if (items.isEmpty()) {
                item { Note("No words yet. Add them yourself, or let the AI suggest some.") }
            } else {
                item { SmallCaps("Words · tap to edit") }
                itemsIndexed(items, key = { _, it -> it.id }) { _, item ->
                    ItemRow(vm, item) { editing = item }
                }
            }
            item {
                TextButton(onClick = { deleting = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Glyphs.Trash, null, Modifier.size(18.dp), tint = LocalAccents.current.bad)
                    Spacer(Modifier.width(8.dp))
                    Text("Delete this topic", color = LocalAccents.current.bad)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    editing?.let { item ->
        val isNew = vm.deck.items.none { it.id == item.id }
        ItemEditor(
            initial = item,
            title = if (isNew) "Add a word" else "Edit",
            onSave = { if (vm.saveItem(it)) editing = null },
            onDismiss = { editing = null },
            onDelete = if (isNew) null else ({ vm.deleteItem(item.id); editing = null }),
            onListen = { vm.speak(it) },
        )
    }
    if (renaming) NameDialog("Rename topic", topic.name, "Save", { vm.renameTopic(topic.id, it) }, { renaming = false })
    if (deleting) ConfirmDialog(
        "Delete \"${topic.name}\"?",
        "All ${words(items.size)} in it and their progress are removed. Tip: Export in Settings keeps a copy.",
        "Delete", { vm.deleteTopic(topic.id) }, { deleting = false },
    )
}

/** One word in a list: Hangul, romanization, meaning, listen button. */
@Composable
fun ItemRow(vm: AppViewModel, item: Item, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Panel(padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.ko, style = KoreanSmall)
                    if (vm.isStarred(item)) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Glyphs.StarFilled, null, Modifier.size(14.dp), tint = cs.primary)
                    }
                }
                if (item.rom.isNotBlank()) Text(item.rom, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                Text(
                    item.en.joinToString(" · "), style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(item.ko) })
        }
    }
}
