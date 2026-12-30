package com.alphaved.dailymicrojournal

import com.alphaved.dailymicrojournal.data.currentStreak
import com.alphaved.dailymicrojournal.data.fromThisDay
import com.alphaved.dailymicrojournal.data.longestStreak
import com.alphaved.dailymicrojournal.data.weekOf
import com.alphaved.dailymicrojournal.reminder.nextReminder
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.alphaved.dailymicrojournal.ui.CropView
import com.alphaved.dailymicrojournal.ui.Grip
import com.alphaved.dailymicrojournal.ui.dragged
import com.alphaved.dailymicrojournal.ui.gripAt
import com.alphaved.dailymicrojournal.voice.addWords
import com.alphaved.dailymicrojournal.voice.sentenceOf
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun currentStreakSurvivesUntilTheDayIsOver() {
        assertEquals(3, currentStreak(setOf(8L, 9L, 10L), today = 10))
        assertEquals(2, currentStreak(setOf(8L, 9L), today = 10))
        assertEquals(0, currentStreak(setOf(7L, 8L), today = 10))
        assertEquals(0, currentStreak(emptySet(), today = 10))
    }

    @Test
    fun longestStreakFindsTheLongestRun() {
        assertEquals(3, longestStreak(setOf(1L, 2L, 5L, 6L, 7L, 9L)))
        assertEquals(0, longestStreak(emptySet()))
    }

    @Test
    fun fromThisDayFindsTheSameDateInAnEarlierYear() {
        val today = LocalDate.of(2026, 12, 28)
        val days = listOf(today, today.minusDays(1), today.minusYears(1), today.minusYears(2)).map { it.toEpochDay() }
        assertEquals(today.minusYears(1).toEpochDay(), fromThisDay(days, today) { it })
        assertEquals(null, fromThisDay(days.take(2), today) { it })
    }

    @Test
    fun cropBoxIsHeldByACornerASideOrItsMiddle() {
        val box = Rect(100f, 100f, 500f, 400f)
        assertEquals(Grip(true, true, false, false), gripAt(box, Offset(90f, 110f), reach = 30f))
        assertEquals(Grip(false, false, true, false), gripAt(box, Offset(510f, 250f), reach = 30f))
        assertEquals(Grip(true, true, true, true), gripAt(box, Offset(300f, 250f), reach = 30f))
        assertEquals(null, gripAt(box, Offset(600f, 250f), reach = 30f))
    }

    @Test
    fun cropBoxStaysInThePhotoAndKeepsASize() {
        val frame = Rect(0f, 0f, 600f, 600f)
        val box = Rect(100f, 100f, 500f, 400f)
        val move = Grip(true, true, true, true)
        assertEquals(Rect(200f, 0f, 600f, 300f), box.dragged(move, Offset(900f, -900f), frame, least = 50f))
        val topLeft = Grip(true, true, false, false)
        assertEquals(Rect(450f, 350f, 500f, 400f), box.dragged(topLeft, Offset(900f, 900f), frame, least = 50f))
        assertEquals(Rect(0f, 0f, 500f, 400f), box.dragged(topLeft, Offset(-900f, -900f), frame, least = 50f))
    }

    @Test
    fun zoomingKeepsLessOfThePhotoAroundTheSameSpot() {
        val zoomed = CropView().zoomed(2f, Offset(0.5f, 0.5f))
        assertEquals(Rect(0.25f, 0.25f, 0.75f, 0.75f), zoomed.part)
        assertEquals(CropView(), zoomed.zoomed(0.1f, Offset(0.9f, 0.1f)))
    }

    @Test
    fun zoomedPhotoCanBeMovedUntilItsEdgeReachesTheBox() {
        val full = CropView().zoomed(2f, Offset(0.5f, 0.5f))
        assertEquals(Rect(0f, 0f, 0.5f, 0.5f), full.moved(Offset(9f, 9f)).part)
        assertEquals(Rect(0.5f, 0.5f, 1f, 1f), full.moved(Offset(-9f, -9f)).part)
        // A small box in the middle still reaches the photo's own edge.
        val small = CropView(Rect(0.25f, 0.25f, 0.75f, 0.75f)).zoomed(2f, Offset(0.5f, 0.5f))
        assertEquals(Rect(0f, 0f, 0.25f, 0.25f), small.moved(Offset(9f, 9f)).part)
        assertEquals(Rect(0.75f, 0.75f, 1f, 1f), small.moved(Offset(-9f, -9f)).part)
    }

    @Test
    fun heardPiecesBecomeOneSentence() {
        assertEquals("Had a lovely walk today", sentenceOf(listOf("had a lovely", "", "walk today")))
        assertEquals("", sentenceOf(listOf("")))
        assertEquals("Today I think I'm in", sentenceOf(listOf("today i think i'm in")))
    }

    @Test
    fun spokenWordsAreAddedAfterTheText() {
        assertEquals("Hello", addWords("", "Hello"))
        assertEquals("Hello How are you", addWords("Hello", "How are you"))
        assertEquals("Hello How are you", addWords("Hello ", "How are you"))
        assertEquals("Hello\nHow are you", addWords("Hello\n", "How are you"))
        assertEquals("Hello", addWords("Hello", ""))
    }

    @Test
    fun reminderStillComesTodayWhenItsTimeIsSecondsAway() {
        fun at(day: Int, hour: Int, minute: Int, second: Int = 0) =
            ZonedDateTime.of(2026, 12, day, hour, minute, second, 0, ZoneOffset.UTC)
        val quarterToFour = 15 * 60 + 45
        assertEquals(at(30, 15, 45), nextReminder(at(30, 15, 44, 2), quarterToFour))
        assertEquals(at(31, 15, 45), nextReminder(at(30, 15, 45), quarterToFour))
        assertEquals(at(31, 15, 45), nextReminder(at(30, 16, 0), quarterToFour))
    }

    @Test
    fun weekOfRunsFromMondayToSunday() {
        val monday = LocalDate.of(2026, 12, 28).toEpochDay()
        (0L..6L).forEach { assertEquals(monday..monday + 6, weekOf(monday + it)) }
        assertEquals(monday - 7..monday - 1, weekOf(monday - 1))
    }
}
