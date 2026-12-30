package com.alphaved.dailymicrojournal.ui

import android.text.format.DateUtils
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.alphaved.dailymicrojournal.R
import com.alphaved.dailymicrojournal.voice.Dictation

/** Shown while listening. [onDone] adds the words to the entry and [onCancel] forgets them. */
@Composable
fun DictationDialog(dictation: Dictation, onDone: () -> Unit, onCancel: () -> Unit) {
    val activity = LocalActivity.current
    // The microphone is not left on once the app is off the screen. What was said so far is kept.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) onDone()
    }
    val colors = MaterialTheme.colorScheme
    val accent = accent()
    // Back keeps the words: losing them by accident is worse than having to delete some.
    Dialog(onDismissRequest = onDone, properties = DialogProperties(dismissOnClickOutside = false)) {
        val view = LocalView.current
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerLow) {
            Column(
                Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(64.dp).background(accent.soft, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_mic), contentDescription = null, Modifier.size(30.dp), tint = accent.strong)
                }
                Text("Speak now", style = heading(MaterialTheme.typography.titleMedium))
                Text(DateUtils.formatElapsedTime(dictation.seconds.toLong()), style = MaterialTheme.typography.headlineMedium)
                val scroll = rememberScrollState()
                // The newest words stay in view.
                LaunchedEffect(dictation.text) { scroll.animateScrollTo(scroll.maxValue) }
                Text(
                    if (dictation.failed) "Speech to text could not start on this phone."
                    else dictation.text.ifEmpty { "Listening…" },
                    Modifier.fillMaxWidth().heightIn(max = 160.dp).verticalScroll(scroll),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onCancel, Modifier.weight(1f)) { Text("Cancel", color = colors.onSurface) }
                    Button(
                        onClick = onDone,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = accent.strong, contentColor = accent.onStrong),
                    ) { Text("Done") }
                }
            }
        }
    }
}
