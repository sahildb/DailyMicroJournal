package com.alphaved.dailymicrojournal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.alphaved.dailymicrojournal.JournalApp
import com.alphaved.dailymicrojournal.R
import com.alphaved.dailymicrojournal.data.ColorTheme
import com.alphaved.dailymicrojournal.ui.theme.sample
import kotlinx.coroutines.launch

/** The colour themes side by side. Nothing changes until Apply. */
@Composable
fun ThemeScreen(current: ColorTheme, onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as JournalApp
    var chosen by rememberSaveable { mutableStateOf(current) }
    val accent = accent()

    Column(Modifier.fillMaxSize()) {
        // As wide as the back button, so the title sits in the middle of the screen.
        ListHeader("Theme selection", onBack) { Spacer(Modifier.size(40.dp)) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ColorTheme.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { theme -> ThemeCard(theme, theme == chosen, Modifier.weight(1f)) { chosen = theme } }
                }
            }
        }
        Button(
            onClick = {
                app.scope.launch { app.settings.setColor(chosen) }
                onBack()
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 16.dp).heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent.strong, contentColor = accent.onStrong),
        ) { Text("Apply theme") }
    }
}

@Composable
private fun ThemeCard(theme: ColorTheme, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sample = theme.sample
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier,
        shape = shape,
        color = colors.surfaceContainerLow,
        border = if (selected) BorderStroke(2.dp, accent().strong) else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            Modifier.clip(shape).selectable(selected = selected, role = Role.RadioButton, onClick = onClick).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // A tiny page in the theme's colours: its top bar over one card with two lines.
            Column(
                Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(12.dp)).background(sample.panel).padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                SampleLine(sample.bar, 44, 8)
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color.White).padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    SampleLine(sample.title, 52, 6)
                    SampleLine(sample.text, 36, 6)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(theme.label, style = heading(MaterialTheme.typography.titleSmall), maxLines = 1)
                    Text(
                        if (theme == ColorTheme.WARM_CREAM) "Default" else "Free",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                if (selected) {
                    Box(
                        Modifier.size(18.dp).border(1.5.dp, colors.onSurface, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(painterResource(R.drawable.ic_check), contentDescription = null, Modifier.size(11.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SampleLine(color: Color, width: Int, height: Int) {
    Box(Modifier.width(width.dp).height(height.dp).background(color, CircleShape))
}
