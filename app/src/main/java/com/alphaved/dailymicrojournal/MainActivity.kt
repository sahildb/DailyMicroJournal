package com.alphaved.dailymicrojournal

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.alphaved.dailymicrojournal.data.ColorTheme
import com.alphaved.dailymicrojournal.data.ThemeMode
import com.alphaved.dailymicrojournal.ui.AppNavigation
import com.alphaved.dailymicrojournal.ui.LockScreen
import com.alphaved.dailymicrojournal.ui.LockViewModel
import com.alphaved.dailymicrojournal.ui.SplashScreen
import com.alphaved.dailymicrojournal.ui.theme.DailyMicroJournalTheme
import kotlinx.coroutines.Job

// FragmentActivity is required by BiometricPrompt.
class MainActivity : FragmentActivity() {
    private val lock: LockViewModel by viewModels()
    private val media = MediaImporter(this)
    private val files = JournalFiles(this)
    // Done once Android's start screen no longer lies over the app.
    private val uncovered = Job()

    override fun onCreate(savedInstanceState: Bundle?) {
        // The splash theme only dresses the window until the app draws.
        setTheme(R.style.Theme_DailyMicroJournal)
        super.onCreate(savedInstanceState)
        // Android's start screen already shows what the app draws first, so it can simply go. Its
        // usual fade would make the diary blink. There is none when the activity is made again.
        if (Build.VERSION.SDK_INT >= 31 && savedInstanceState == null) {
            splashScreen.setOnExitAnimationListener {
                it.remove()
                uncovered.complete()
            }
        } else {
            uncovered.complete()
        }
        media.restore()
        enableEdgeToEdge()
        setContent {
            val settings by (application as JournalApp).settings.settings
                .collectAsStateWithLifecycle(initialValue = null)
            val current = settings
            val dark = when (current?.theme) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                else -> isSystemInDarkTheme()
            }
            // Played when the app is opened fresh, not when Android brings back one it had closed.
            var splash by rememberSaveable { mutableStateOf(true) }
            var splashPlayed by remember { mutableStateOf(false) }
            // Status bar icons must follow the in-app theme, not only the system one. The splash is
            // always light.
            val darkBars = dark && !splash
            LaunchedEffect(darkBars) {
                val clear = androidx.compose.ui.graphics.Color.Transparent.toArgb()
                val style = if (darkBars) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            // Keeps the journal out of screenshots and the recent-apps preview while a PIN is set.
            LaunchedEffect(current?.pinHash != null) {
                if (current?.pinHash != null) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            DailyMicroJournalTheme(dark, current?.color ?: ColorTheme.WARM_CREAM) {
                // The lock screen replaces the app, so the open screens are saved here meanwhile.
                // Otherwise rotating twice while locked loses them, along with unsaved text.
                val screens = rememberSaveableStateHolder()
                Surface {
                    // Nothing is drawn until we know whether a PIN is set. The app is built behind the
                    // splash once that has played. The lock screen waits for it to go, so that its
                    // fingerprint prompt does not open over the splash.
                    if (current != null && (splashPlayed || !splash)) {
                        if (current.pinHash != null && !lock.unlocked) {
                            if (!splash) LockScreen(current, lock)
                        } else screens.SaveableStateProvider("app") {
                            AppNavigation(rememberNavController(), current, lock, media, files)
                        }
                    }
                }
                AnimatedVisibility(splash, enter = EnterTransition.None, exit = fadeOut(tween(300))) {
                    SplashScreen(
                        ready = current != null,
                        uncovered = uncovered,
                        onPlayed = { splashPlayed = true },
                        onDone = { splash = false },
                    )
                }
            }
        }
    }
}
