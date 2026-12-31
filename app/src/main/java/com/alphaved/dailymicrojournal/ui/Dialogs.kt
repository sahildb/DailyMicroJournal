package com.alphaved.dailymicrojournal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth

/** The fill of a button that throws something away for good. */
val DangerRed = Color(0xFFA8322D)

/** Less than a button's usual room at the sides, so that two words fit in half a dialog. */
private val ChoicePadding = PaddingValues(horizontal = 8.dp)

/** A two-choice question, with the action that goes ahead filled in [confirmColor]. */
@Composable
fun ChoiceDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit,
    onClose: () -> Unit,
    confirmColor: Color,
    onConfirmColor: Color,
    confirmEnabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onClose,
        shape = RoundedCornerShape(24.dp),
        containerColor = colors.surfaceContainerLow,
        title = { Text(title, style = heading(MaterialTheme.typography.titleLarge).copy(color = colors.onSurface)) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        // Both buttons go in one slot, so that they can share the width equally.
        confirmButton = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(44.dp),
                    contentPadding = ChoicePadding,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceVariant, contentColor = colors.onSurface),
                ) { Text(dismissLabel) }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f).height(44.dp),
                    enabled = confirmEnabled,
                    contentPadding = ChoicePadding,
                    colors = ButtonDefaults.buttonColors(containerColor = confirmColor, contentColor = onConfirmColor),
                ) { Text(confirmLabel) }
            }
        },
    )
}

/** The date picker counts in milliseconds from the start of 1970, UTC. */
private const val MillisPerDay = 24L * 60 * 60 * 1000

private fun dateOf(millis: Long) = LocalDate.ofEpochDay(Math.floorDiv(millis, MillisPerDay))

/** A calendar to choose a date from, opened on [day] (LocalDate.toEpochDay()). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPickerDialog(day: Long, onPick: (Long) -> Unit, onClose: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = day * MillisPerDay)
    val colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    // By itself, choosing a year only turns the calendar to it. The date goes along, so the top
    // shows the new year and OK keeps it.
    LaunchedEffect(state) {
        var previous = YearMonth.from(dateOf(state.displayedMonthMillis))
        snapshotFlow { YearMonth.from(dateOf(state.displayedMonthMillis)) }.collect { shown ->
            // The list of years keeps the month; the arrows and swiping change it.
            val yearChosen = shown.month == previous.month && shown.year != previous.year
            previous = shown
            val selected = state.selectedDateMillis
            if (yearChosen && selected != null) {
                val dayOfMonth = minOf(dateOf(selected).dayOfMonth, shown.lengthOfMonth())
                state.selectedDateMillis = shown.atDay(dayOfMonth).toEpochDay() * MillisPerDay
            }
        }
    }
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onPick(dateOf(it).toEpochDay()) }
                    onClose()
                },
                enabled = state.selectedDateMillis != null,
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
        colors = colors,
    ) {
        // Scrolls where the screen is too short for the whole month, as in landscape.
        // Without the pencil that swaps the calendar for a box to type the date into.
        DatePicker(state, Modifier.verticalScroll(rememberScrollState()), colors = colors, showModeToggle = false)
    }
}
