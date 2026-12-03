package com.malhaeyo.korean.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.malhaeyo.korean.AppViewModel

/** First start: her nickname (stored only on this phone) and the notification permission. */
@Composable
fun SetupScreen(vm: AppViewModel) {
    val cs = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(vm.store.nickname) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.finishSetup(name) }
    val start = {
        if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.finishSetup(name)
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(40.dp))
        Icon(Glyphs.HeartFilled, null, Modifier.size(56.dp), tint = cs.primary)
        Text("안녕하세요!", style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
        Text(
            "Welcome to 말해요 – your little Korean practice book, made with love.",
            style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Labeled("What should I call you?") {
            TextInput(
                name, { name = it }, "Your nickname",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                textStyle = MaterialTheme.typography.titleLarge,
            )
        }
        Text(
            "Saved only on this phone. Every day you'll get a gentle reminder – change the time in Settings.",
            style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        PrimaryButton("Let's start", start, enabled = name.isNotBlank())
    }
}
