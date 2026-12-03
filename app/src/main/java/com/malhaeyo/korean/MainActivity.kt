package com.malhaeyo.korean

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.malhaeyo.korean.notify.Stars
import com.malhaeyo.korean.ui.HomeScreen
import com.malhaeyo.korean.ui.MalTheme
import com.malhaeyo.korean.ui.NewTopicScreen
import com.malhaeyo.korean.ui.PracticeScreen
import com.malhaeyo.korean.ui.SettingsScreen
import com.malhaeyo.korean.ui.SetupScreen
import com.malhaeyo.korean.ui.SummaryScreen
import com.malhaeyo.korean.ui.TopicScreen

class MainActivity : ComponentActivity() {
    /** Incremented whenever a starred-word notification opens the app. */
    private val starReviewRequests = mutableIntStateOf(0)

    private fun handle(intent: Intent?) {
        if (intent?.getBooleanExtra(Stars.EXTRA_REVIEW, false) == true) {
            intent.removeExtra(Stars.EXTRA_REVIEW)
            starReviewRequests.intValue++
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        setContent {
            val vm: AppViewModel = viewModel()
            val requests = starReviewRequests.intValue
            LaunchedEffect(requests) { if (requests > 0 && vm.store.setupDone) vm.startStarReview() }
            val dark = when (vm.themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            MalTheme(dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // a new day may have started while the app was in the background
                    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                        if (vm.store.refreshStreak() > 0) vm.message = "A streak saver protected your streak."
                        vm.bump()
                    }
                    LaunchedEffect(vm.message) {
                        vm.message?.let {
                            Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show()
                            vm.message = null
                        }
                    }
                    BackHandler(enabled = vm.screen != Screen.HOME && vm.screen != Screen.SETUP) {
                        when (vm.screen) {
                            Screen.PRACTICE -> vm.quitSession()
                            Screen.SUMMARY -> vm.afterSummary()
                            Screen.NEW_TOPIC -> vm.screen = if (vm.genTarget != null) Screen.TOPIC else Screen.HOME
                            else -> vm.screen = Screen.HOME
                        }
                    }
                    when (vm.screen) {
                        Screen.SETUP -> SetupScreen(vm)
                        Screen.HOME -> HomeScreen(vm, dark)
                        Screen.TOPIC -> TopicScreen(vm)
                        Screen.NEW_TOPIC -> NewTopicScreen(vm)
                        Screen.PRACTICE -> PracticeScreen(vm)
                        Screen.SUMMARY -> SummaryScreen(vm)
                        Screen.SETTINGS -> SettingsScreen(vm)
                    }
                }
            }
        }
    }
}
