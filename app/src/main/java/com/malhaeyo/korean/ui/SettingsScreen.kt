package com.malhaeyo.korean.ui

import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.malhaeyo.korean.AppViewModel
import com.malhaeyo.korean.Screen
import com.malhaeyo.korean.logic.AzureVoices
import com.malhaeyo.korean.logic.Speaker
import com.malhaeyo.korean.logic.Speeds
import java.time.LocalDate

@Composable
fun SettingsScreen(vm: AppViewModel) {
    @Suppress("UNUSED_VARIABLE") val t = vm.tick
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyphs.Back, "Back", { vm.screen = Screen.HOME })
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            YouSection(vm)
            DailySection(vm)
            PracticeSection(vm)
            VoiceSection(vm)
            AzureSection(vm)
            AppearanceSection(vm)
            BackupSection(vm)
            Section("App") { UpdatePanel(vm, showCheckButton = true) }
            ResetSection(vm)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallCaps(title)
        Panel(padding = 16.dp, content = content)
    }
}

@Composable
private fun YouSection(vm: AppViewModel) {
    var name by remember { mutableStateOf(vm.store.nickname) }
    Section("You") {
        Labeled("Your name in the app") {
            TextInput(
                name, { name = it; vm.store.nickname = it }, "Nickname",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text("Only saved on this phone.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DailySection(vm: AppViewModel) {
    val s = vm.store
    val context = LocalContext.current
    Section("Every day") {
        Labeled("Words per round") {
            Segmented(listOf(5, 10, 15, 20), s.dailyGoal, { "$it" }, { s.dailyGoal = it })
        }
        Spacer(Modifier.height(10.dp))
        ToggleRow("Daily reminder", "Only if you haven't practised yet", s.reminderOn) { s.reminderOn = it; vm.syncReminder() }
        if (s.reminderOn) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                    TimePickerDialog(context, { _, h, m ->
                        s.reminderHour = h; s.reminderMinute = m; vm.syncReminder()
                    }, s.reminderHour, s.reminderMinute, true).show()
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Reminder time", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("%02d:%02d".format(s.reminderHour, s.reminderMinute), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        Hairline()
        ToggleRow("Sweet surprises", "A little message with a Korean word, about once a week", s.surprisesOn) {
            s.surprisesOn = it; vm.syncSurprise()
        }
        Hairline()
        ToggleRow("Starred-word reminders", "Starred words come back after 2 h, 1 day, 3 days…", s.starReminders) {
            s.starReminders = it; vm.syncStars()
        }
    }
}

@Composable
private fun PracticeSection(vm: AppViewModel) {
    val s = vm.store
    Section("Practice") {
        ToggleRow("Show romanization", "Off = read the Hangul; tap the eye on a card for a hint", s.showRomanization) { s.showRomanization = it }
        Hairline()
        ToggleRow("Play the Korean after each answer", null, s.autoSpeak) { s.autoSpeak = it }
    }
}

@Composable
private fun VoiceSection(vm: AppViewModel) {
    val s = vm.store
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    var phoneOpen by remember { mutableStateOf(false) }
    val azure = s.ttsSource == "azure" && s.azureConfigured
    Section("Voice") {
        if (s.azureConfigured) {
            AzureVoices.options.forEach { (name, label) ->
                VoiceRow(label, "Natural voice · female", azure && s.azureVoice == name) { vm.chooseAzureVoice(name) }
            }
        }
        VoiceRow("Phone voice", if (s.azureConfigured) "Works offline" else "Add the Azure key below for natural voices", !azure) { vm.usePhoneVoice() }
        if (!azure) {
            TextButton(onClick = { phoneOpen = !phoneOpen }) {
                Text(if (phoneOpen) "Hide phone voices" else "Choose a phone voice", color = cs.primary)
            }
            if (phoneOpen) {
                val voices = vm.speaker.voices
                if (voices.isEmpty()) Note("No Korean phone voice found. Install one in the phone's text-to-speech settings.")
                voices.forEach { v ->
                    VoiceRow(v.label, v.detail.ifBlank { null }, s.ttsVoice == v.name) { vm.choosePhoneVoice(v.name) }
                }
                QuietButton("Phone speech settings", { Speaker.openSystemSettings(context) }, Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(10.dp))
        Labeled("Speed") {
            val current = Speeds.options.minByOrNull { kotlin.math.abs(it.first - s.ttsRate) }!!.first
            Segmented(Speeds.options.map { it.first }, current, { r -> Speeds.options.first { it.first == r }.second }, { vm.chooseRate(it) })
        }
    }
}

@Composable
private fun VoiceRow(title: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioDot(selected)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Icon(Glyphs.Speaker, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AzureSection(vm: AppViewModel) {
    val s = vm.store
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    var endpoint by remember { mutableStateOf(s.azureEndpoint) }
    var key by remember { mutableStateOf(s.azureKey) }
    var model by remember { mutableStateOf(s.azureDeployment) }
    Section("AI & natural voices (Azure)") {
        Text(
            "Creates topics with AI and speaks with natural voices. Everything else works without it.",
            style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Labeled("Endpoint") {
            TextInput(endpoint, { endpoint = it; s.azureEndpoint = it; vm.applyVoiceSettings() }, "https://….cognitiveservices.azure.com",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Uri))
        }
        Spacer(Modifier.height(8.dp))
        Labeled("Key") {
            OutlinedTextField(
                value = key, onValueChange = { key = it; s.azureKey = it; vm.applyVoiceSettings() },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Azure key", fontStyle = FontStyle.Italic) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = Corner, colors = inputColors(),
            )
        }
        Spacer(Modifier.height(8.dp))
        Labeled("Model") {
            TextInput(model, { model = it; s.azureDeployment = it }, "gpt-4.1-mini",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None))
        }
        Spacer(Modifier.height(12.dp))
        if (vm.azureTesting) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.primary)
                Spacer(Modifier.width(12.dp))
                Text("Testing…", color = cs.onSurfaceVariant)
            }
        } else {
            QuietButton("Test connection", { vm.testAzure() }, Modifier.fillMaxWidth(), enabled = s.azureConfigured)
        }
        vm.azureTest?.let { r ->
            Spacer(Modifier.height(10.dp))
            Note(r.aiMessage, if (r.aiOk) acc.good else acc.bad)
            Spacer(Modifier.height(6.dp))
            Note(r.voiceMessage, if (r.voiceOk) acc.good else acc.bad)
        }
    }
}

@Composable
private fun AppearanceSection(vm: AppViewModel) {
    Section("Appearance") {
        Segmented(listOf("system", "light", "dark"), vm.themeMode, {
            when (it) { "light" -> "Light"; "dark" -> "Night"; else -> "System" }
        }, { vm.setTheme(it) })
    }
}

@Composable
private fun BackupSection(vm: AppViewModel) {
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.exportTo(it) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importFrom(it) }
    }
    Section("Your topics") {
        Text(
            "Your topics are saved on the phone and in Android's backup. Export keeps an extra copy as a file.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton("Export", { exportLauncher.launch("malhaeyo-${LocalDate.now()}.json") }, Modifier.weight(1f))
            QuietButton("Import", { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ResetSection(vm: AppViewModel) {
    var confirm by remember { mutableStateOf(false) }
    TextButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) {
        Text("Reset progress and streak", color = LocalAccents.current.bad)
    }
    if (confirm) ConfirmDialog(
        "Reset progress?", "Streak, statistics and what the app knows you've learned start from zero. Your topics stay.",
        "Reset", { vm.resetProgress() }, { confirm = false },
    )
}
