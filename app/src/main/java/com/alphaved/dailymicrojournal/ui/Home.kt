package com.alphaved.dailymicrojournal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alphaved.dailymicrojournal.R
import com.alphaved.dailymicrojournal.data.EntryWithDetails
import com.alphaved.dailymicrojournal.data.fromThisDay
import com.alphaved.dailymicrojournal.data.isMoment
import com.alphaved.dailymicrojournal.data.toDraft
import com.alphaved.dailymicrojournal.data.weekOf
import com.alphaved.dailymicrojournal.ui.theme.LocalThemeShades
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** The accent shades the screens are built from, taken from the theme. */
internal class Accent(val strong: Color, val onStrong: Color, val soft: Color, val line: Color)

@Composable
internal fun accent() = MaterialTheme.colorScheme.let { Accent(it.primary, it.onPrimary, it.primaryContainer, LocalThemeShades.current.line) }

@Composable
fun HomeScreen(
    entries: List<EntryWithDetails>?,
    onMood: (Long, Int) -> Unit,
    onNew: (Long) -> Unit,
    onOpen: (EntryWithDetails) -> Unit,
    onFavorite: (EntryWithDetails) -> Unit,
    onInsights: () -> Unit,
    onPrompt: (Long, String) -> Unit,
    onTimeline: () -> Unit,
    showPrompts: Boolean,
) {
    val today = LocalDate.now().toEpochDay()
    val todays = entries.orEmpty().filter { it.entry.entryDate == today }
    val mood = todays.firstNotNullOfOrNull { it.entry.mood }
    // Entries written ahead for a later day wait for it.
    val moments = entries.orEmpty().filter { it.isMoment && it.entry.entryDate <= today }
    val momentDays = moments.map { it.entry.entryDate }.toSet()
    val recent = moments.take(3)
    val memory = fromThisDay(moments, LocalDate.ofEpochDay(today)) { it.entry.entryDate }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            // The extra bottom space lets the last card scroll clear of the New Entry button.
            contentPadding = PaddingValues(start = ScreenPadding, top = 16.dp, end = ScreenPadding, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { Header(today) }
            item { MoodCard("How are you feeling today?", mood) { onMood(today, it.value) } }
            item { TodayCard(onWrite = { onNew(today) }) }
            item { HabitCard(today, momentDays, onInsights) }
            if (showPrompts) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PromptCard(
                            painterResource(R.drawable.ic_question), "Daily Question", "A prompt for today",
                            Modifier.weight(1f),
                        ) { onPrompt(today, PROMPT_QUESTION) }
                        PromptCard(
                            heartPainter(false), "Gratitude", "Three little things",
                            Modifier.weight(1f),
                        ) { onPrompt(today, PROMPT_GRATITUDE) }
                    }
                }
            }
            if (memory != null) {
                item { MemoryCard(memory, today) { onOpen(memory) } }
            }
            // One item, so the heading and cards sit closer together than the sections do.
            if (recent.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Recent memories", Modifier.weight(1f), style = heading(MaterialTheme.typography.titleMedium))
                            // Plain text, so it ends exactly at the cards' edge. A button would pad it inwards.
                            Text(
                                "See timeline",
                                Modifier.clickable(role = Role.Button, onClick = onTimeline).padding(vertical = 4.dp),
                                style = heading(MaterialTheme.typography.labelLarge),
                                color = accent().strong,
                                textDecoration = TextDecoration.Underline,
                            )
                        }
                        recent.forEach { RecentCard(it, onFavorite = { onFavorite(it) }) { onOpen(it) } }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { onNew(today) },
            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(horizontal = ScreenPadding, vertical = 16.dp),
            shape = CircleShape,
            containerColor = accent().strong,
            contentColor = accent().onStrong,
        ) { Icon(painterResource(R.drawable.ic_plus), contentDescription = "New Entry", Modifier.size(24.dp)) }
    }
}

internal fun heading(style: androidx.compose.ui.text.TextStyle) =
    style.copy(fontWeight = FontWeight.SemiBold)

/** App name, motto and date. */
@Composable
private fun Header(today: Long) {
    val accent = accent()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.padding(start = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(R.drawable.ic_clover), contentDescription = null, Modifier.size(20.dp), tint = accent.strong)
            Text(
                "Moment",
                style = heading(MaterialTheme.typography.titleLarge).copy(fontSize = 20.sp, lineHeight = 24.sp),
                color = accent.strong,
            )
        }
        Text("One day. One moment. One memory.", style = heading(MaterialTheme.typography.titleMedium))
        Text(
            formatDay(today),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The mood picker in its white card, on Home and in the entry form. */
@Composable
internal fun MoodCard(title: String, chosen: Int?, modifier: Modifier = Modifier, onSelect: (Mood) -> Unit) {
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                title,
                Modifier.padding(horizontal = 20.dp),
                style = heading(MaterialTheme.typography.titleMedium).copy(fontSize = 17.sp),
            )
            MoodRow(chosen, onSelect)
        }
    }
}

/** The five moods side by side. */
@Composable
private fun MoodRow(chosen: Int?, onSelect: (Mood) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Mood.entries.forEach { mood ->
            MoodOption(mood, chosen = mood.value == chosen, Modifier.weight(1f)) { onSelect(mood) }
        }
    }
}

@Composable
private fun MoodOption(mood: Mood, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tones = mood.colors()
    Column(
        modifier
            // No indication, so a tap only changes the ring, without a ripple.
            .selectable(selected = chosen, interactionSource = null, indication = null, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Always as tall as the ringed circle, so choosing does not move anything.
        Box(Modifier.height(56.dp), contentAlignment = Alignment.Center) {
            // Only the chosen mood has a ring.
            if (chosen) Box(Modifier.size(56.dp).border(3.dp, tones.border, CircleShape))
            MoodFace(mood, circle = tones.circle, line = tones.face, diameter = if (chosen) 50.dp else 48.dp)
        }
        Text(
            mood.label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
            color = if (chosen) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** Two eyes and a mouth on the mood's circle. */
@Composable
internal fun MoodFace(mood: Mood, circle: Color, line: Color, diameter: Dp = 48.dp) {
    Canvas(Modifier.size(diameter)) {
        drawCircle(circle)
        // Drawn on a 48 unit grid. Small circles keep a face big enough to read.
        val u = maxOf(size.minDimension, 38.dp.toPx()) / 48f
        fun at(x: Float, y: Float) = Offset(center.x + (x - 24f) * u, center.y + (y - 24f) * u)
        fun mouth(halfWidth: Float, y: Float, bend: Float) {
            val from = at(24f - halfWidth, y)
            val to = at(24f + halfWidth, y)
            val control = at(24f, y + bend)
            val path = Path().apply {
                moveTo(from.x, from.y)
                quadraticTo(control.x, control.y, to.x, to.y)
            }
            drawPath(path, line, style = Stroke(1.75f * u, cap = StrokeCap.Round))
        }

        drawCircle(line, radius = 1.6f * u, center = at(20.75f, 22f))
        drawCircle(line, radius = 1.6f * u, center = at(27.25f, 22f))
        when (mood) {
            Mood.GREAT -> mouth(halfWidth = 4.3f, y = 26.5f, bend = 5f)
            Mood.GOOD -> mouth(halfWidth = 3.2f, y = 26.7f, bend = 3.2f)
            Mood.OKAY -> mouth(halfWidth = 3f, y = 27f, bend = 0f)
            Mood.LOW -> mouth(halfWidth = 3.2f, y = 28f, bend = -3.2f)
            Mood.BAD -> mouth(halfWidth = 3.6f, y = 28.7f, bend = -5f)
        }
    }
}

/** This week, Monday to Sunday, with today ringed. Leads to Insights. */
@Composable
private fun HabitCard(today: Long, momentDays: Set<Long>, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = accent()
    val week = weekOf(today)
    val count = week.count { it in momentDays }
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = accent.soft) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Your little habit", style = heading(MaterialTheme.typography.titleMedium))
                    Text(
                        when (count) {
                            0 -> "Write a memory to start"
                            1 -> "1 day of making memories"
                            else -> "$count days of making memories"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                Box(
                    Modifier.size(44.dp).background(colors.background, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(R.drawable.ic_flame), contentDescription = null, Modifier.size(22.dp), tint = accent.strong) }
            }
            // The count above already says this to a screen reader.
            Row(Modifier.clearAndSetSemantics {}) {
                week.forEach { day ->
                    val done = day in momentDays
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                            if (day == today) Box(Modifier.fillMaxSize().border(2.dp, accent.strong, CircleShape))
                            // Lightened, so the dark tick stands out on it.
                            val ticked = lerp(accent.line, Color.White, 0.4f)
                            Box(
                                Modifier.size(28.dp)
                                    .background(if (done) ticked else colors.surfaceContainerLow, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (done) Icon(painterResource(R.drawable.ic_check), contentDescription = null, Modifier.size(16.dp), tint = LocalThemeShades.current.deep)
                            }
                        }
                        Text(
                            LocalDate.ofEpochDay(day).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (day == today) colors.onSurface else colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** A shortcut to a new entry with something to start from. */
@Composable
private fun PromptCard(icon: Painter, title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, Modifier.size(20.dp), tint = accent().strong)
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A memory from today's date in an earlier year. */
@Composable
private fun MemoryCard(item: EntryWithDetails, today: Long, onClick: () -> Unit) {
    val entry = item.entry
    val colors = MaterialTheme.colorScheme
    val accent = accent()
    val years = LocalDate.ofEpochDay(today).year - LocalDate.ofEpochDay(entry.entryDate).year
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            if (years == 1) "A moment from last year" else "A moment from $years years ago",
            style = heading(MaterialTheme.typography.titleMedium),
        )
        Surface(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceContainerLow,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Column {
                // One picture across the top, all of it. The card's shape rounds its corners.
                item.toDraft().photos.firstOrNull()?.let { name ->
                    val picture = rememberPicture(name)
                    MediaBanner(name, picture, Modifier.fillMaxWidth().aspectRatio(pictureRatio(picture)))
                }
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            LocalDate.ofEpochDay(entry.entryDate).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Mood.of(entry.mood)?.let { MoodChip(it) }
                    }
                    if (entry.title.isNotBlank()) Text(entry.title, style = heading(MaterialTheme.typography.titleMedium))
                    if (entry.content.isNotBlank()) {
                        Text(
                            entry.content,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        Modifier.padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "Revisit memory",
                            style = heading(MaterialTheme.typography.labelLarge),
                            color = accent.strong,
                            textDecoration = TextDecoration.Underline,
                        )
                        val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
                        Icon(
                            painterResource(R.drawable.ic_arrow_forward),
                            contentDescription = null,
                            // Lowered to the middle of the small letters, which sit below the middle of the line.
                            Modifier.offset(y = 1.dp).size(16.dp).rotate(if (rightToLeft) 180f else 0f),
                            tint = accent.strong,
                        )
                    }
                }
            }
        }
    }
}

/** A memory on Home: its first picture, beside when it was, how it felt, its heart and the words. */
@Composable
private fun RecentCard(item: EntryWithDetails, onFavorite: () -> Unit, onClick: () -> Unit) {
    val entry = item.entry
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            Modifier.padding(16.dp).height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CardImage(item.toDraft().photos, width = 80.dp, corner = 16.dp, outlined = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Weighted, so that large text wraps the date instead of pushing the heart off the card.
                    Row(
                        Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            formatShortDay(entry.entryDate),
                            Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Mood.of(entry.mood)?.let { MoodChip(it, face = true) }
                    }
                    CardHeart(entry.isFavorite, onFavorite)
                }
                if (entry.title.isNotBlank()) {
                    Text(
                        entry.title,
                        style = heading(MaterialTheme.typography.titleMedium),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (entry.content.isNotBlank()) {
                    Text(
                        entry.content,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** The invitation to write. */
@Composable
private fun TodayCard(onWrite: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = accent()
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Box {
            Leaf(Modifier.align(Alignment.TopEnd).size(52.dp), fill = accent.soft, vein = accent.line.copy(alpha = 0.5f))
            Column(Modifier.padding(16.dp)) {
                Row(
                    Modifier.background(accent.soft, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_open_book),
                        contentDescription = null,
                        Modifier.size(16.dp),
                        tint = colors.onPrimaryContainer,
                    )
                    Text(
                        "TODAY'S LITTLE MOMENT",
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.5.sp),
                        color = colors.onPrimaryContainer,
                    )
                }
                Text(
                    "What made today special?",
                    Modifier.fillMaxWidth().padding(top = 12.dp).clickable(onClick = onWrite),
                    style = heading(MaterialTheme.typography.titleLarge),
                )
                Text(
                    "Every little moment matters. Capture a quiet thought or small joy from today.",
                    Modifier.padding(top = 6.dp, bottom = 18.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                    color = colors.onSurfaceVariant,
                )
                Button(
                    onClick = onWrite,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent.strong, contentColor = accent.onStrong),
                ) {
                    Icon(painterResource(R.drawable.ic_pencil), contentDescription = null, Modifier.size(18.dp))
                    Text("Write today's memory", Modifier.padding(start = 10.dp))
                }
            }
        }
    }
}

/** The leaf tucked into the card's top corner. Points are dp from that corner. */
@Composable
private fun Leaf(modifier: Modifier, fill: Color, vein: Color) {
    Canvas(modifier) {
        fun x(dp: Float) = size.width + dp.dp.toPx()
        fun y(dp: Float) = dp.dp.toPx()
        val leaf = Path().apply {
            moveTo(x(-41f), y(45f))
            quadraticTo(x(-32f), y(12f), x(2f), y(-4f))
            quadraticTo(x(-6f), y(40f), x(-41f), y(45f))
            close()
        }
        val curve = Path().apply {
            moveTo(x(-46f), y(38f))
            quadraticTo(x(-40f), y(19f), x(-25f), y(12f))
        }
        drawPath(leaf, fill)
        drawPath(curve, vein, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
    }
}
