package com.alphaved.dailymicrojournal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.alphaved.dailymicrojournal.data.EntryWithDetails
import com.alphaved.dailymicrojournal.data.currentStreak
import com.alphaved.dailymicrojournal.data.isMoment
import com.alphaved.dailymicrojournal.data.longestStreak
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt

/** Stronger shades of each mood's pastel, so that the small calendar dots stay easy to see. */
internal val Mood.chartColor
    get() = when (this) {
        Mood.GREAT -> Color(0xFF8DB573)
        Mood.GOOD -> Color(0xFFE09A80)
        Mood.OKAY -> Color(0xFFA997D6)
        Mood.LOW -> Color(0xFFB5AE72)
        Mood.BAD -> Color(0xFFC084B4)
    }

/** One bar of the trend chart. [average] is null when no mood was picked in that time. */
private class Trend(val label: String, val name: String, val average: Double?)

@Composable
fun InsightsScreen(all: List<EntryWithDetails>) {
    val today = LocalDate.now()
    // Entries written ahead for a later day are not history yet.
    val entries = all.filter { it.entry.entryDate <= today.toEpochDay() }
    val locale = Locale.getDefault()
    var period by rememberSaveable { mutableIntStateOf(0) }
    var monthly by rememberSaveable { mutableStateOf(false) }

    val weekStart = today.with(TemporalAdjusters.previousOrSame(WeekFields.of(locale).firstDayOfWeek))
    val from = listOf(weekStart, today.withDayOfMonth(1), today.withDayOfYear(1))[period].toEpochDay()
    // The period applies to the mood ring. The totals and streaks cover the whole journal.
    val moods = entries.filter { it.entry.entryDate >= from }.mapNotNull { it.entry.mood }
    val moments = entries.filter { it.isMoment }
    val days = moments.map { it.entry.entryDate }.toSet()
    val rated = entries.filter { it.entry.mood != null }

    val months = (5L downTo 0L).map { YearMonth.from(today).minusMonths(it) }
    val perMonth = moments.groupingBy { YearMonth.from(LocalDate.ofEpochDay(it.entry.entryDate)) }.eachCount()

    val trends = if (monthly) {
        val byMonth = rated.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.entry.entryDate)) }
        months.map { month ->
            Trend(
                month.month.getDisplayName(TextStyle.SHORT, locale),
                month.month.getDisplayName(TextStyle.FULL, locale),
                byMonth[month]?.map { it.entry.mood!! }?.average(),
            )
        }
    } else {
        val byDay = rated.groupBy { it.entry.entryDate }
        (0L..6L).map { offset ->
            val date = weekStart.plusDays(offset)
            Trend(
                date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                date.dayOfWeek.getDisplayName(TextStyle.FULL, locale),
                byDay[date.toEpochDay()]?.map { it.entry.mood!! }?.average(),
            )
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 16.dp)
            .padding(bottom = LocalTabBarSpace.current),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Header(today.year) { period = 2 }
        Segments(listOf("This week", "Month", today.year.toString()), period, Modifier.fillMaxWidth(), equal = true) { period = it }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Total memories", moments.size.toString(), Modifier.weight(1f))
                StatTile("Current streak", dayCount(currentStreak(days, today.toEpochDay())), Modifier.weight(1f), accent().strong)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Best streak", dayCount(longestStreak(days)), Modifier.weight(1f))
                StatTile("Journaling days", days.size.toString(), Modifier.weight(1f))
            }
        }
        Section("Mood distribution") {
            if (moods.isEmpty()) Text("Pick a mood to see it here.") else Distribution(moods)
        }
        Section(
            "Mood trends",
            action = { Segments(listOf("Weekly", "Monthly"), if (monthly) 1 else 0) { monthly = it == 1 } },
        ) { TrendChart(trends) }
        Section("Monthly writing activity") {
            ActivityChart(months.map { it.month.getDisplayName(TextStyle.SHORT, locale) to (perMonth[it] ?: 0) })
        }
        // A pattern drawn from only a few days would be noise.
        if (rated.size >= 7) {
            val best: DayOfWeek = rated.groupBy { LocalDate.ofEpochDay(it.entry.entryDate).dayOfWeek }
                .maxBy { day -> day.value.map { it.entry.mood!! }.average() }.key
            Section("Your pattern") {
                Text("Your mood tends to be highest on ${best.getDisplayName(TextStyle.FULL, locale)}s.")
            }
        }
    }
}

@Composable
private fun Header(year: Int, onRecap: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Your little world", style = heading(MaterialTheme.typography.headlineSmall))
            Text("A look back at how you've been feeling.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Surface(onClick = onRecap, shape = CircleShape, color = accent().soft) {
            Text("$year Recap", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** A pill with one choice picked out. */
@Composable
private fun Segments(
    labels: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    equal: Boolean = false,
    onSelect: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.clip(CircleShape).background(colors.surfaceVariant.copy(alpha = 0.6f)).padding(4.dp)) {
        labels.forEachIndexed { index, label ->
            val chosen = index == selected
            Box(
                (if (equal) Modifier.weight(1f) else Modifier)
                    .clip(CircleShape)
                    .background(if (chosen) colors.surfaceContainerLow else Color.Transparent)
                    .selectable(selected = chosen, role = Role.Tab) { onSelect(index) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
private fun Panel(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier, color: Color = Color.Unspecified) {
    Panel(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = heading(MaterialTheme.typography.headlineMedium), color = color)
    }
}

@Composable
private fun Section(title: String, action: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = heading(MaterialTheme.typography.titleMedium))
            action()
        }
        content()
    }
}

/** A ring split by mood, with the share of each beside it. */
@Composable
private fun Distribution(moods: List<Int>) {
    // The same colors as the ring around a mood on Home. Read here, as the Canvas cannot read the theme.
    val colors = Mood.entries.associateWith { it.colors().border }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Canvas(Modifier.size(100.dp)) {
            val width = 14.dp.toPx()
            var start = -90f
            Mood.entries.forEach { mood ->
                val sweep = 360f * moods.count { it == mood.value } / moods.size
                drawArc(
                    colors.getValue(mood), start, sweep, useCenter = false,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(size.width - width, size.height - width),
                    style = Stroke(width),
                )
                start += sweep
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Mood.entries.forEach { mood ->
                val percent = (100.0 * moods.count { it == mood.value } / moods.size).roundToInt()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(8.dp).background(colors.getValue(mood), CircleShape))
                    Text(mood.label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text("$percent%", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** A bar per day or month, taller and coloured by the average mood. */
@Composable
private fun TrendChart(trends: List<Trend>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        trends.forEach { trend ->
            val mood = trend.average?.let { Mood.of(it.roundToInt()) }
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) {
                    contentDescription = "${trend.name}: ${mood?.label ?: "no mood"}"
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.height(72.dp).width(28.dp), contentAlignment = Alignment.BottomCenter) {
                    if (mood != null) {
                        Box(
                            Modifier.fillMaxWidth()
                                .fillMaxHeight((trend.average / 5).toFloat())
                                .background(mood.colors().border, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)),
                        )
                    }
                }
                Text(trend.label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** The number of entries written in each month. */
@Composable
private fun ActivityChart(months: List<Pair<String, Int>>) {
    val max = months.maxOf { it.second }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        months.forEach { (label, count) ->
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(count.toString(), style = MaterialTheme.typography.labelSmall)
                Box(Modifier.height(72.dp).width(28.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth()
                            .fillMaxHeight(count.toFloat() / max)
                            .background(accent().line, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)),
                    )
                }
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun dayCount(days: Int) = if (days == 1) "1 day" else "$days days"
