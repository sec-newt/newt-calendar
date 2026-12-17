package io.github.secnewt.calendar.month

import io.github.secnewt.calendar.data.Occurrence
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthModelTest {
    private val chicago = ZoneId.of("America/Chicago")
    private val today = LocalDate.parse("2026-12-17")
    private var nextId = 1L

    private fun at(s: String) = LocalDateTime.parse(s).atZone(chicago).toInstant().toEpochMilli()
    private fun utcMidnight(d: String) = LocalDate.parse(d).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun timed(title: String, begin: String, end: String, cal: Long = 1) =
        Occurrence(nextId++, cal, title, at(begin), at(end), false, "", null)

    private fun allDay(title: String, first: String, endExclusive: String, cal: Long = 1) =
        Occurrence(nextId++, cal, title, utcMidnight(first), utcMidnight(endExclusive), true, "", null)

    private fun grid(occ: List<Occurrence>) = monthGrid(YearMonth.of(2026, 12), today, occ, chicago)
    private fun List<GridDay>.on(d: String) = first { it.date == LocalDate.parse(d) }

    @Test fun december2026StartsOnTuesday() {
        val g = grid(emptyList())
        assertEquals(42, g.size)
        assertEquals(LocalDate.parse("2026-11-29"), g[0].date)
        assertEquals(LocalDate.parse("2026-12-01"), g[2].date)
        assertFalse(g[0].inMonth)
        assertTrue(g[2].inMonth)
    }

    @Test fun todayMarked() {
        val g = grid(emptyList())
        assertEquals(listOf(LocalDate.parse("2026-12-17")), g.filter { it.isToday }.map { it.date })
    }

    @Test fun oneDotPerEvent() {
        val g = grid(listOf(
            timed("Dentist", "2026-12-18T09:15", "2026-12-18T10:00", cal = 2),
            timed("Oil change", "2026-12-18T15:00", "2026-12-18T16:00", cal = 3),
        ))
        assertEquals(listOf(2L, 3L), g.on("2026-12-18").dots)
        assertFalse(g.on("2026-12-18").more)
        assertEquals(emptyList<Long>(), g.on("2026-12-19").dots)
    }

    @Test fun fiveEventsShowFourDotsAndMore() {
        val five = (8..12).map { timed("Event $it", "2026-12-18T%02d:00".format(it), "2026-12-18T%02d:30".format(it)) }
        val day = grid(five).on("2026-12-18")
        assertEquals(4, day.dots.size)
        assertTrue(day.more)
    }

    @Test fun allDayEventStaysOnItsDate() {
        // Stored at 2026-12-25 00:00 UTC, which is 18:00 on Christmas Eve in Chicago.
        val christmas = allDay("Christmas", "2026-12-25", "2026-12-26")
        val g = grid(listOf(christmas))
        assertEquals(1, g.on("2026-12-25").dots.size)
        assertEquals(0, g.on("2026-12-24").dots.size)
        assertEquals(0, g.on("2026-12-26").dots.size)
    }

    @Test fun multiDayEventDotsEachDay() {
        val g = grid(listOf(
            timed("Retreat", "2026-12-04T17:00", "2026-12-06T12:00"),
            allDay("Camp", "2026-12-14", "2026-12-17"),
        ))
        assertEquals(listOf(1, 1, 1, 0), listOf("04", "05", "06", "07").map { g.on("2026-12-$it").dots.size })
        assertEquals(listOf(1, 1, 1, 0), listOf("14", "15", "16", "17").map { g.on("2026-12-$it").dots.size })
    }

    @Test fun midnightEndNotNextDay() {
        val g = grid(listOf(timed("Watch night", "2026-12-20T22:00", "2026-12-21T00:00")))
        assertEquals(1, g.on("2026-12-20").dots.size)
        assertEquals(0, g.on("2026-12-21").dots.size)
    }

    @Test fun zeroLengthEventShowsOnItsDay() {
        val g = grid(listOf(timed("Call", "2026-12-22T00:00", "2026-12-22T00:00")))
        assertEquals(1, g.on("2026-12-22").dots.size)
    }

    @Test fun eventsOnPutsAllDayFirst() {
        val bible = timed("Bible study", "2026-12-23T19:00", "2026-12-23T20:30")
        val church = timed("Church", "2026-12-23T09:00", "2026-12-23T10:00")
        val party = allDay("Party", "2026-12-23", "2026-12-24")
        assertEquals(listOf("Party", "Church", "Bible study"),
            eventsOn(LocalDate.parse("2026-12-23"), listOf(bible, church, party), chicago).map { it.title })
    }

    @Test fun nextUpSkipsAllDayAndPast() {
        val now = at("2026-12-17T13:00")
        val started = timed("Lunch", "2026-12-17T12:30", "2026-12-17T13:30")
        val holiday = allDay("Holiday", "2026-12-17", "2026-12-18")
        val oil = timed("Oil change", "2026-12-17T15:00", "2026-12-17T16:00")
        assertEquals("Oil change", nextUp(now, listOf(started, holiday, oil))?.first?.title)
    }

    @Test fun nextUpGivesTheOneAfter() {
        val now = at("2026-12-17T13:00")
        val oil = timed("Oil change", "2026-12-17T15:00", "2026-12-17T16:00")
        val dentist = timed("Dentist", "2026-12-18T09:15", "2026-12-18T10:00")
        val got = nextUp(now, listOf(dentist, oil))!!
        assertEquals("Oil change", got.first.title)
        assertEquals("Dentist", got.second?.title)
        assertNull(nextUp(now, listOf(oil.copy(begin = at("2026-12-17T12:00"))))) // only past events
    }
}
