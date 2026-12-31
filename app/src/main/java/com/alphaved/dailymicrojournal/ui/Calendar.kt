package com.alphaved.dailymicrojournal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.alphaved.dailymicrojournal.R
import com.alphaved.dailymicrojournal.data.EntryWithDetails
import com.alphaved.dailymicrojournal.data.isMoment
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** A month of days, with the memories of the chosen day underneath. */
@Composable
fun CalendarScreen(
    entries: List<EntryWithDetails>?,
    onTimeline: () -> Unit,
    onNew: (Long) -> Unit,
    onOpen: (EntryWithDetails) -> Unit,
) {
    val today = LocalDate.now()
    var selectedDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    // 0 shows every mood.
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val selected = LocalDate.ofEpochDay(selectedDay)
    // The month on show is always the one the chosen day is in.
    val month = YearMonth.from(selected)
    val byDay = entries.orEmpty().groupBy { it.entry.entryDate }
    val shown = byDay[selectedDay].orEmpty().filter { it.isMoment && (filter == 0 || it.entry.mood == filter) }
    val colors = MaterialTheme.colorScheme
    val accent = accent()

    fun show(target: YearMonth) {
        selectedDay = target.atDay(minOf(selected.dayOfMonth, target.lengthOfMonth())).toEpochDay()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)
            .padding(bottom = LocalTabBarSpace.current),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.padding(horizontal = ScreenPadding), verticalAlignment = Alignment.CenterVertically) {
            Text("Your memories", Modifier.weight(1f), style = heading(MaterialTheme.typography.headlineSmall))
            Surface(onClick = onTimeline, shape = CircleShape, color = colors.surfaceContainerLow) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.Menu, contentDescription = null, Modifier.size(16.dp))
                    Text("Timeline", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Pill("All moods", filter == 0, accent.strong, accent.onStrong) { filter = 0 }
            Mood.entries.forEach {
                Pill(it.label, filter == it.value, accent.strong, accent.onStrong) {
                    filter = if (filter == it.value) 0 else it.value
                }
            }
        }
        MonthCard(
            month = month,
            selected = selected,
            today = today,
            // The years worth jumping to: all the journal covers, and a few ahead for planning.
            firstYear = minOf(today.year, byDay.keys.minOfOrNull { LocalDate.ofEpochDay(it).year } ?: today.year),
            lastYear = maxOf(today.year + 5, byDay.keys.maxOfOrNull { LocalDate.ofEpochDay(it).year } ?: today.year),
            dot = { day ->
                val items = byDay[day].orEmpty()
                val mood = if (filter != 0) {
                    Mood.of(filter).takeIf { items.any { it.entry.mood == filter } }
                } else {
                    Mood.of(items.firstNotNullOfOrNull { it.entry.mood })
                }
                // A memory without a feeling still gets a dot.
                mood?.chartColor ?: accent.line.takeIf { filter == 0 && items.any { it.isMoment } }
            },
            onMonth = ::show,
            onDay = { selectedDay = it.toEpochDay() },
        )
        Column(Modifier.padding(horizontal = ScreenPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    selected.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)),
                    Modifier.weight(1f),
                    style = heading(MaterialTheme.typography.titleMedium),
                )
                Text(
                    if (shown.size == 1) "1 memory" else "${shown.size} memories",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            // Nothing is shown until entries load, so a written day never flashes as empty.
            if (entries != null) {
                val add = { onNew(selectedDay) }
                if (shown.isEmpty()) {
                    NoMemory(add)
                } else {
                    shown.forEach { EntryCard(it) { onOpen(it) } }
                    // A day can hold several memories.
                    AddMomentButton(add, Modifier.fillMaxWidth().height(48.dp))
                }
            }
        }
    }
}

@Composable
private fun MonthCard(
    month: YearMonth,
    selected: LocalDate,
    today: LocalDate,
    firstYear: Int,
    lastYear: Int,
    dot: (Long) -> Color?,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val accent = accent()
    var years by remember { mutableStateOf(false) }
    val locale = Locale.getDefault()
    val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek
    val blanks = (month.atDay(1).dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    val cells: List<Int?> = List(blanks) { null } + (1..month.lengthOfMonth()).toList()

    Surface(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircleButton({ onMonth(month.minusMonths(1)) }, fill = colors.surfaceVariant) {
                    ChevronIcon(forward = false, "Previous month")
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                        Modifier.clip(CircleShape).clickable(onClickLabel = "Choose year") { years = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        style = heading(MaterialTheme.typography.titleMedium),
                    )
                    DropdownMenu(
                        years,
                        onDismissRequest = { years = false },
                        shadowElevation = 0.dp,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        (lastYear downTo firstYear).forEach { year ->
                            DropdownMenuItem(
                                text = { Text(year.toString()) },
                                onClick = {
                                    years = false
                                    onMonth(month.withYear(year))
                                },
                            )
                        }
                    }
                }
                CircleButton({ onMonth(month.plusMonths(1)) }, fill = colors.surfaceVariant) {
                    ChevronIcon(forward = true, "Next month")
                }
            }
            Row(Modifier.padding(top = 8.dp)) {
                (0L..6L).forEach {
                    Text(
                        firstDayOfWeek.plus(it).getDisplayName(TextStyle.SHORT, locale),
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            cells.chunked(7).forEach { week ->
                Row {
                    repeat(7) { column ->
                        val number = week.getOrNull(column)
                        Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                            if (number == null) return@Box
                            val date = month.atDay(number)
                            val chosen = date == selected
                            val shape = RoundedCornerShape(12.dp)
                            val mark = dot(date.toEpochDay())
                            val description = date.format(DateTimeFormatter.ofPattern("d MMMM"))
                            Box(
                                Modifier
                                    .size(width = 36.dp, height = 40.dp)
                                    .clip(shape)
                                    .background(if (chosen) accent.strong else Color.Transparent)
                                    .then(if (date == today && !chosen) Modifier.border(1.dp, accent.line, shape) else Modifier)
                                    .selectable(selected = chosen, role = Role.Tab) { onDay(date) }
                                    .semantics {
                                        contentDescription = if (mark == null) description else "$description, has a mark"
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    number.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (chosen) accent.onStrong else colors.onSurface,
                                )
                                if (mark != null) {
                                    Box(
                                        Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(5.dp)
                                            .background(mark, CircleShape),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddMomentButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = accent().soft,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Icon(painterResource(R.drawable.ic_plus), contentDescription = null, Modifier.size(18.dp))
        Text("Add a moment", Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun NoMemory(onAdd: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(
            Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(40.dp).background(colors.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_sprout), contentDescription = null, Modifier.size(20.dp))
            }
            Text(
                "No memory recorded on this day yet.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            AddMomentButton(onAdd)
        }
    }
}
