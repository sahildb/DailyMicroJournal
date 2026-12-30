package com.alphaved.dailymicrojournal.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** The days from Monday to Sunday of the week [today] is in. */
fun weekOf(today: Long): LongRange {
    val monday = LocalDate.ofEpochDay(today).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay()
    return monday..monday + 6
}

/** Consecutive days with an entry, ending today. A missing today does not break the streak yet. */
fun currentStreak(days: Set<Long>, today: Long): Int {
    var day = if (today in days) today else today - 1
    var count = 0
    while (day in days) {
        count++
        day--
    }
    return count
}

fun longestStreak(days: Set<Long>): Int =
    days.filter { it - 1 !in days }.maxOfOrNull { start ->
        generateSequence(start) { it + 1 }.takeWhile { it in days }.count()
    } ?: 0

/** The first of [items] written on this date in an earlier year. Pass them newest first. */
fun <T> fromThisDay(items: List<T>, today: LocalDate, day: (T) -> Long): T? = items.firstOrNull {
    val date = LocalDate.ofEpochDay(day(it))
    date.year < today.year && date.month == today.month && date.dayOfMonth == today.dayOfMonth
}
