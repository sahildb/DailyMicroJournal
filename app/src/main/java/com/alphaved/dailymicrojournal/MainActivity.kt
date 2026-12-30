package com.alphaved.dailymicrojournal

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.graphics.toArgb
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.alphaved.dailymicrojournal.data.ColorTheme
import com.alphaved.dailymicrojournal.data.ThemeMode
import com.alphaved.dailymicrojournal.ui.AppNavigation
import com.alphaved.dailymicrojournal.ui.LockScreen
import com.alphaved.dailymicrojournal.ui.LockViewModel
import com.alphaved.dailymicrojournal.ui.theme.DailyMicroJournalTheme

// FragmentActivity is required by BiometricPrompt.
class MainActivity : FragmentActivity() {
    private val lock: LockViewModel by viewModels()
    private val media = MediaImporter(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            // Status bar icons must follow the in-app theme, not only the system one.
            LaunchedEffect(dark) {
                val clear = androidx.compose.ui.graphics.Color.Transparent.toArgb()
                val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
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
                    // Nothing is drawn until we know whether a PIN is set.
                    if (current != null) {
                        if (current.pinHash != null && !lock.unlocked) LockScreen(current, lock)
                        else screens.SaveableStateProvider("app") {
                            AppNavigation(rememberNavController(), current, lock, media)
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) lock.onLeave()
    }

    override fun onStart() {
        super.onStart()
        lock.onReturn()
    }
}
