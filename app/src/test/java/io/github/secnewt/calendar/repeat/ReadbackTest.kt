package io.github.secnewt.calendar.repeat

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneId

class ReadbackTest {
    private val chicago = ZoneId.of("America/Chicago")
    private val fifthWed = RepeatRule(Freq.MONTHLY, nthWeekdays = listOf(NthWeekday(5, WEDNESDAY)))

    @Test fun fifthWednesday() = assertEquals("5th Wednesday of every month", fifthWed.describe())

    @Test fun everyFiveWeeks() =
        assertEquals("Every 5 weeks on Wednesday", RepeatRule(Freq.WEEKLY, 5, setOf(WEDNESDAY)).describe())

    @Test fun secondAndFourthTuesday() = assertEquals(
        "2nd and 4th Tuesday of every month",
        RepeatRule(Freq.MONTHLY, nthWeekdays = listOf(NthWeekday(2, TUESDAY), NthWeekday(4, TUESDAY))).describe(),
    )

    @Test fun mixedPositionsNameEachDay() = assertEquals(
        "2nd Tuesday and Last Thursday of every month",
        RepeatRule(Freq.MONTHLY, nthWeekdays = listOf(NthWeekday(2, TUESDAY), NthWeekday(-1, THURSDAY))).describe(),
    )

    @Test fun lastFriday() = assertEquals(
        "Last Friday of every month",
        RepeatRule(Freq.MONTHLY, nthWeekdays = listOf(NthWeekday(-1, FRIDAY))).describe(),
    )

    @Test fun thanksgiving() = assertEquals(
        "4th Thursday of November, every year",
        RepeatRule(Freq.YEARLY, month = Month.NOVEMBER, nthWeekdays = listOf(NthWeekday(4, THURSDAY))).describe(),
    )

    @Test fun daily() {
        assertEquals("Every day", RepeatRule(Freq.DAILY).describe())
        assertEquals("Every 2 days", RepeatRule(Freq.DAILY, 2).describe())
    }

    @Test fun twoWeekdays() = assertEquals(
        "Every week on Sunday and Wednesday",
        RepeatRule(Freq.WEEKLY, weekdays = setOf(WEDNESDAY, SUNDAY)).describe(),
    )

    @Test fun threeWeekdays() = assertEquals(
        "Every week on Sunday, Wednesday and Friday",
        RepeatRule(Freq.WEEKLY, weekdays = setOf(FRIDAY, WEDNESDAY, SUNDAY)).describe(),
    )

    @Test fun monthDay() {
        assertEquals("On the 15th of every month", RepeatRule(Freq.MONTHLY, monthDay = 15).describe())
        assertEquals("On the 1st of every 3 months", RepeatRule(Freq.MONTHLY, 3, monthDay = 1).describe())
        assertEquals("On the 22nd of every month", RepeatRule(Freq.MONTHLY, monthDay = 22).describe())
        assertEquals("On the 13th of every month", RepeatRule(Freq.MONTHLY, monthDay = 13).describe())
    }

    @Test fun yearlyByDate() =
        assertEquals("On 4 July, every 2 years", RepeatRule(Freq.YEARLY, 2, month = Month.JULY, monthDay = 4).describe())

    @Test fun endClauses() {
        assertEquals("Every day, until 31 Dec 2027", RepeatRule(Freq.DAILY, end = End.Until(LocalDate.of(2027, 12, 31))).describe())
        assertEquals("Every day, 10 times", RepeatRule(Freq.DAILY, end = End.Count(10)).describe())
        assertEquals("Every day, once", RepeatRule(Freq.DAILY, end = End.Count(1)).describe())
    }

    @Test fun fullReadback() = assertEquals(
        "5th Wednesday of every month: 30 Dec, 31 Mar 2027, 30 Jun, 29 Sep, 29 Dec",
        readback(fifthWed, LocalDateTime.parse("2026-12-30T18:30"), chicago, LocalDate.parse("2026-12-17")),
    )

    @Test fun readbackAddsYearWhenTheFirstDateIsNextYear() = assertEquals(
        "Every week on Wednesday: 6 Jan 2027, 13 Jan, 20 Jan, 27 Jan, 3 Feb",
        readback(RepeatRule(Freq.WEEKLY, weekdays = setOf(WEDNESDAY)), LocalDateTime.parse("2027-01-06T19:00"), chicago, LocalDate.parse("2026-12-20")),
    )

    @Test fun readbackWithNoDatesLeft() = assertEquals(
        "Every day, until 1 Jan 2026: no more dates",
        readback(RepeatRule(Freq.DAILY, end = End.Until(LocalDate.of(2026, 1, 1))), LocalDateTime.parse("2025-12-01T09:00"), chicago, LocalDate.parse("2026-12-17")),
    )
}
