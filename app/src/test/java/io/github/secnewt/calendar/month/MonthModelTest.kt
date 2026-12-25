package io.github.secnewt.calendar.month

import io.github.secnewt.calendar.data.Occurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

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

    private fun GridDay.marks() = bands.count { it != null } + bars.size

    @Test fun oneBarPerTimedEvent() {
        val g = grid(
            listOf(
                timed("Dentist", "2026-12-18T09:15", "2026-12-18T10:00", cal = 2),
                timed("Oil change", "2026-12-18T15:00", "2026-12-18T16:00", cal = 3),
            ),
        )
        assertEquals(listOf(2L, 3L), g.on("2026-12-18").bars)
        assertEquals(2, g.on("2026-12-18").count)
        assertEquals(emptyList<Long>(), g.on("2026-12-19").bars)
        assertEquals(0, g.on("2026-12-19").count)
    }

    @Test fun fiveEventsShowThreeBarsButCountFive() {
        val five = (8..12).map { timed("Event $it", "2026-12-18T%02d:00".format(it), "2026-12-18T%02d:30".format(it)) }
        val day = grid(five).on("2026-12-18")
        assertEquals(3, day.bars.size)
        assertEquals(5, day.count)
        assertEquals(3, busyLevel(day.count))
    }

    @Test fun busyLevels() {
        assertEquals(listOf(0, 1, 2, 2, 3, 3), listOf(0, 1, 2, 3, 4, 9).map { busyLevel(it) })
    }

    @Test fun allDayEventStaysOnItsDate() {
        // Stored at 2026-12-25 00:00 UTC, which is 18:00 on Christmas Eve in Chicago.
        val christmas = allDay("Christmas", "2026-12-25", "2026-12-26")
        val g = grid(listOf(christmas))
        assertEquals(listOf(BandPiece(1, startsHere = true, endsHere = true)), g.on("2026-12-25").bands)
        assertEquals(emptyList<Long>(), g.on("2026-12-25").bars)
        assertEquals(0, g.on("2026-12-24").count)
        assertEquals(0, g.on("2026-12-26").count)
    }

    @Test fun multiDayEventsAreOneJoinedBand() {
        val g = grid(
            listOf(
                timed("Retreat", "2026-12-04T17:00", "2026-12-06T12:00"),
                allDay("Camp", "2026-12-14", "2026-12-17"),
            ),
        )
        // Fri 4 to Sun 6 crosses the week break: open at Saturday's edge, picked up on Sunday.
        assertEquals(BandPiece(1, startsHere = true, endsHere = false), g.on("2026-12-04").bands[0])
        assertEquals(BandPiece(1, startsHere = false, endsHere = false), g.on("2026-12-05").bands[0])
        assertEquals(BandPiece(1, startsHere = false, endsHere = true), g.on("2026-12-06").bands[0])
        assertEquals(listOf(1, 1, 1, 0), listOf("14", "15", "16", "17").map { g.on("2026-12-$it").marks() })
        assertEquals(emptyList<Long>(), g.on("2026-12-05").bars)
    }

    @Test fun bandsKeepTheirLaneAcrossTheWeek() {
        val g = grid(
            listOf(
                allDay("Trip", "2026-12-14", "2026-12-18"),
                allDay("Holiday", "2026-12-16", "2026-12-17", cal = 2),
            ),
        )
        // The trip holds lane 0 all week; the holiday takes lane 1, and lane 1 is empty around it.
        assertEquals(listOf(1L, 1L, 1L), listOf("14", "15", "16").map { g.on("2026-12-$it").bands[0]!!.calendarId })
        assertEquals(null, g.on("2026-12-15").bands[1])
        assertEquals(2L, g.on("2026-12-16").bands[1]!!.calendarId)
    }

    @Test fun thirdOverlappingBandIsCountedNotDrawn() {
        val g = grid(
            listOf(
                allDay("A", "2026-12-16", "2026-12-17"),
                allDay("B", "2026-12-16", "2026-12-17"),
                allDay("C", "2026-12-16", "2026-12-17"),
                timed("Lunch", "2026-12-16T12:00", "2026-12-16T13:00"),
            ),
        )
        val day = g.on("2026-12-16")
        assertEquals(2, day.bands.size)
        assertEquals(1, day.bars.size)
        assertEquals(4, day.count)
    }

    @Test fun midnightEndNotNextDay() {
        val g = grid(listOf(timed("Watch night", "2026-12-20T22:00", "2026-12-21T00:00")))
        assertEquals(1, g.on("2026-12-20").bars.size)
        assertEquals(0, g.on("2026-12-21").count)
    }

    @Test fun zeroLengthEventShowsOnItsDay() {
        val g = grid(listOf(timed("Call", "2026-12-22T00:00", "2026-12-22T00:00")))
        assertEquals(1, g.on("2026-12-22").bars.size)
    }

    @Test fun eventsOnPutsAllDayFirst() {
        val bible = timed("Bible study", "2026-12-23T19:00", "2026-12-23T20:30")
        val church = timed("Church", "2026-12-23T09:00", "2026-12-23T10:00")
        val party = allDay("Party", "2026-12-23", "2026-12-24")
        assertEquals(
            listOf("Party", "Church", "Bible study"),
            eventsOn(LocalDate.parse("2026-12-23"), listOf(bible, church, party), chicago).map { it.title },
        )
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
