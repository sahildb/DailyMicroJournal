package com.alphaved.dailymicrojournal.ui

import android.app.Application
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alphaved.dailymicrojournal.JournalApp
import com.alphaved.dailymicrojournal.R
import com.alphaved.dailymicrojournal.data.EntryWithDetails
import com.alphaved.dailymicrojournal.data.toDraft
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The space between every screen's content and its side edges. */
val ScreenPadding = 15.dp

enum class Mood(val value: Int, val emoji: String, val label: String) {
    GREAT(5, "😄", "Great"),
    GOOD(4, "🙂", "Good"),
    OKAY(3, "😐", "Okay"),
    LOW(2, "😔", "Low"),
    BAD(1, "😣", "Bad");

    companion object {
        fun of(value: Int?) = entries.firstOrNull { it.value == value }
    }
}

/** A mood's pastel, the ink drawn on it and its edge. Circles and chips share them, so they always match. */
class MoodColors(val circle: Color, val face: Color, val border: Color)

/** Deep shades with pale ink in the dark theme, so that nothing glares. */
@Composable
fun Mood.colors(): MoodColors {
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    fun of(circle: Long, face: Long, border: Long) = MoodColors(Color(circle), Color(face), Color(border))
    return when (this) {
        Mood.GREAT -> if (light) of(0xFFEDF9DD, 0xFF3C4B2E, 0xFFBEDD96) else of(0xFF2A3822, 0xFFD9EFC4, 0xFF5B7A48)
        Mood.GOOD -> if (light) of(0xFFF5DACF, 0xFF412C1A, 0xFFE5AF98) else of(0xFF42291F, 0xFFF5DACF, 0xFF8A5542)
        Mood.OKAY -> if (light) of(0xFFF5EEFF, 0xFF393832, 0xFFCDB5F5) else of(0xFF2E2940, 0xFFE6DDF7, 0xFF61558A)
        Mood.LOW -> if (light) of(0xFFF2F1E6, 0xFF422A28, 0xFFD3D0A8) else of(0xFF33321F, 0xFFEAE8CF, 0xFF6E6C43)
        Mood.BAD -> if (light) of(0xFFFFF3FF, 0xFF322E41, 0xFFEDBBED) else of(0xFF3A2537, 0xFFF7D9F2, 0xFF7C4A74)
    }
}

fun formatDay(day: Long): String =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))

/** All entries, newest first, shared by the list screens. Null while loading. */
class JournalViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as JournalApp
    val entries = app.repository.entries.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun toggleFavorite(id: Long) {
        app.scope.launch { app.repository.toggleFavorite(id) }
    }

    fun setMood(day: Long, mood: Int) {
        app.scope.launch { app.repository.setMood(day, mood) }
    }
}

/** The app's own heart: filled for a favorite, only the outline otherwise. */
@Composable
fun heartPainter(filled: Boolean): Painter = painterResource(if (filled) R.drawable.ic_heart_filled else R.drawable.ic_heart)

/** The app's chevron, which points back unless [forward]. It turns round in right-to-left languages. */
@Composable
fun ChevronIcon(
    forward: Boolean,
    description: String?,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
) {
    val turned = forward == (LocalLayoutDirection.current == LayoutDirection.Ltr)
    Icon(
        painterResource(R.drawable.ic_chevron),
        contentDescription = description,
        Modifier.size(size).rotate(if (turned) 180f else 0f),
        tint = tint,
    )
}

/** A memory in the Calendar's day list. Home and the Timeline have their own cards. */
@Composable
fun EntryCard(item: EntryWithDetails, onClick: () -> Unit) {
    val entry = item.entry
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column {
            Row(
                Modifier.padding(16.dp)
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CardImage(item.toDraft().photos)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Mood.of(entry.mood)?.let { MoodChip(it) }
                    if (entry.title.isNotBlank()) Text(entry.title, style = heading(MaterialTheme.typography.titleMedium))
                    if (entry.content.isNotBlank()) {
                        Text(
                            entry.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (item.tags.isNotEmpty()) {
                        Text(
                            item.tags.joinToString(" ") { "#${it.name}" },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                        )
                    }
                }
            }
        }
    }
}

/**
 * A card's picture, as tall as the text beside it. Only the first one; the memory itself shows the rest.
 * Its Row needs `height(IntrinsicSize.Min)`.
 */
@Composable
fun CardImage(names: List<String>, width: Dp = 96.dp, corner: Dp = 12.dp, outlined: Boolean = false) {
    if (names.isEmpty()) return
    val shape = RoundedCornerShape(corner)
    val edge = if (outlined) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier
    // The picture only fills this box, so a tall photo cannot stretch the card.
    Box(Modifier.width(width).heightIn(min = 64.dp).fillMaxHeight()) {
        MediaCollage(
            names.take(1),
            Modifier.matchParentSize().clip(shape).then(edge),
        )
    }
}

@Composable
fun MoodChip(mood: Mood, face: Boolean = false) {
    val colors = mood.colors()
    Surface(
        color = colors.circle,
        contentColor = colors.face,
        shape = CircleShape,
    ) {
        Row(
            // The label with a face, on the memory cards, is taller.
            Modifier.padding(horizontal = 10.dp, vertical = if (face) 5.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (face) {
                Box(Modifier.size(14.dp).border(1.2.dp, colors.face, CircleShape)) {
                    MoodFace(mood, circle = Color.Transparent, line = colors.face, diameter = 14.dp)
                }
            }
            Text(mood.label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** A memory card's heart, in the theme's colour and filled for a favorite. */
@Composable
fun CardHeart(isFavorite: Boolean, onClick: () -> Unit) {
    // Not an IconButton, which would make its row taller. The touch area is still widened.
    Box(
        Modifier.requiredSize(28.dp).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            heartPainter(isFavorite),
            contentDescription = if (isFavorite) "Remove favorite" else "Mark as favorite",
            Modifier.size(24.dp),
            tint = accent().strong,
        )
    }
}

fun formatShortDay(day: Long): String =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
