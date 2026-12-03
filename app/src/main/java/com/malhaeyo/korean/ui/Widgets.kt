package com.malhaeyo.korean.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.malhaeyo.korean.data.Item

@Composable
fun inputColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
)

@Composable
fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboardOptions: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, fontStyle = FontStyle.Italic) },
        singleLine = singleLine,
        minLines = minLines,
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        shape = Corner,
        colors = inputColors(),
    )
}

/** A row with a title, optional detail and a switch on the right. */
@Composable
fun ToggleRow(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = cs.primary, checkedThumbColor = cs.onPrimary,
                uncheckedTrackColor = cs.surfaceVariant, uncheckedBorderColor = cs.outline, uncheckedThumbColor = cs.onSurfaceVariant,
            ),
        )
    }
}

/** Tappable list row inside a panel: glyph, title, detail, chevron. */
@Composable
fun NavRow(title: String, detail: String?, onClick: () -> Unit, glyph: ImageVector? = null, tint: Color? = null) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            Icon(glyph, null, Modifier.size(22.dp), tint = tint ?: cs.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 2) }
        }
        Icon(Glyphs.Chevron, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
    }
}

/** Paper-style dialog frame. */
@Composable
fun PaperDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.padding(20.dp).fillMaxWidth().clip(Corner)
                .background(MaterialTheme.colorScheme.background)
                .border(1.dp, MaterialTheme.colorScheme.outline, Corner),
        ) { content() }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = true) {
    PaperDialog(onDismiss) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuietButton("Cancel", onDismiss, Modifier.weight(1f))
                PrimaryButton(
                    confirm, { onConfirm(); onDismiss() }, Modifier.weight(1f).heightIn(max = 48.dp),
                    color = if (danger) LocalAccents.current.bad else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** Asks for one line of text (e.g. a topic name). */
@Composable
fun NameDialog(title: String, initial: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    PaperDialog(onDismiss) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            TextInput(text, { text = it }, "Name")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuietButton("Cancel", onDismiss, Modifier.weight(1f))
                PrimaryButton(confirm, { onConfirm(text); onDismiss() }, Modifier.weight(1f).heightIn(max = 48.dp), enabled = text.isNotBlank())
            }
        }
    }
}

/**
 * Add or edit one item. Meanings: one per line (the first is shown in practice).
 * [onDelete] = null hides the delete button (new item).
 */
@Composable
fun ItemEditor(
    initial: Item,
    title: String,
    onSave: (Item) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onListen: ((String) -> Unit)? = null,
) {
    var ko by remember { mutableStateOf(initial.ko) }
    var en by remember { mutableStateOf(initial.en.joinToString("\n")) }
    var rom by remember { mutableStateOf(initial.rom) }
    var note by remember { mutableStateOf(initial.note ?: "") }
    var example by remember { mutableStateOf(initial.example ?: "") }
    var exampleEn by remember { mutableStateOf(initial.exampleEn ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val meanings = en.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    val valid = ko.isNotBlank() && meanings.isNotEmpty()

    PaperDialog(onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                if (onListen != null && ko.isNotBlank()) GlyphButton(Glyphs.Speaker, "Listen", { onListen(ko.trim()) })
            }
            Labeled("Korean") { TextInput(ko, { ko = it }, "한국어", textStyle = KoreanSmall) }
            Labeled("English – one meaning per line") {
                TextInput(en, { en = it }, "thank you\nthanks", singleLine = false, minLines = 2)
            }
            Labeled("Romanization (optional)") {
                TextInput(rom, { rom = it }, "gamsahamnida", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None))
            }
            Labeled("Note (optional)") { TextInput(note, { note = it }, "When to use it, a trap to remember…", singleLine = false) }
            Labeled("Example (optional)") {
                TextInput(example, { example = it }, "Korean example sentence", textStyle = KoreanSmall)
                TextInput(exampleEn, { exampleEn = it }, "Its English meaning")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuietButton("Cancel", onDismiss, Modifier.weight(1f))
                PrimaryButton(
                    "Save",
                    {
                        val k = ko.trim()
                        val kind = when {
                            !k.contains(' ') -> "word"
                            k.count { it == ' ' } <= 1 && k.length <= 8 -> "phrase"
                            else -> "sentence"
                        }
                        onSave(
                            initial.copy(
                                ko = k, en = meanings, rom = rom.trim(),
                                note = note.trim().ifBlank { null },
                                example = example.trim().ifBlank { null },
                                exampleEn = exampleEn.trim().ifBlank { null },
                                kind = if (initial.ko.isBlank()) kind else initial.kind,
                            )
                        )
                    },
                    Modifier.weight(1f).heightIn(max = 48.dp), enabled = valid,
                )
            }
            if (onDelete != null) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Glyphs.Trash, null, Modifier.size(18.dp), tint = LocalAccents.current.bad)
                    Spacer(Modifier.width(8.dp))
                    Text("Delete this word", color = LocalAccents.current.bad)
                }
            }
        }
    }
    if (confirmDelete && onDelete != null) {
        ConfirmDialog("Delete \"${initial.ko}\"?", "Its progress is removed too.", "Delete", { onDelete() }, { confirmDelete = false })
    }
}

/**
 * A hardware Enter key submits on key-UP and both events are consumed. Submitting on key-down
 * removed the text field, and the leftover key-up then clicked whatever got focus next.
 */
fun Modifier.submitOnEnter(onSubmit: () -> Unit): Modifier = onPreviewKeyEvent { e ->
    if (e.key != Key.Enter && e.key != Key.NumPadEnter) return@onPreviewKeyEvent false
    if (e.type == KeyEventType.KeyUp) onSubmit()
    true
}
