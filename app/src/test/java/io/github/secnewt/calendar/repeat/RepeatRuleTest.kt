package io.github.secnewt.calendar.repeat

import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RepeatRuleTest {
    private val chicago = ZoneId.of("America/Chicago")
    private val fifthWed = RepeatRule(Freq.MONTHLY, nthWeekdays = listOf(NthWeekday(5, WEDNESDAY)))

    private fun roundTrips(rule: RepeatRule, rrule: String) {
        assertEquals(rrule, rule.toRrule())
        assertEquals(ParsedRule.Known(rule), parseRrule(rrule))
    }

    @Test fun fifthWednesdayRoundTrips() = roundTrips(fifthWed, "FREQ=MONTHLY;BYDAY=5WE")

    @Test fun everyFiveWeeksRoundTrips() =
        roundTrips(RepeatRule(Freq.WEEKLY, 5, setOf(WEDNESDAY)), "FREQ=WEEKLY;INTERVAL=5;BYDAY=WE")

    @Test fun secondAndFourthTuesday() = roundTrips(
        RepeatRule(Freq.MONTHLY, nthWeekdays = listOf(NthWeekday(2, TUESDAY), NthWeekday(4, TUESDAY))),
        "FREQ=MONTHLY;BYDAY=2TU,4TU",
    )

    @Test fun thanksgivingYearly() = roundTrips(
        RepeatRule(Freq.YEARLY, month = Month.NOVEMBER, nthWeekdays = listOf(NthWeekday(4, THURSDAY))),
        "FREQ=YEARLY;BYMONTH=11;BYDAY=4TH",
    )

    @Test fun lastFriday() = roundTrips(
        RepeatRule(Freq.MONTHLY, nthWeekdays = listOf(NthWeekday(-1, FRIDAY))),
        "FREQ=MONTHLY;BYDAY=-1FR",
    )

    @Test fun weekdaysWrittenSundayFirst() =
        assertEquals("FREQ=WEEKLY;BYDAY=SU,WE", RepeatRule(Freq.WEEKLY, weekdays = setOf(WEDNESDAY, SUNDAY)).toRrule())

    @Test fun monthDayRoundTrips() = roundTrips(RepeatRule(Freq.MONTHLY, monthDay = 15), "FREQ=MONTHLY;BYMONTHDAY=15")

    @Test fun unsupportedIsKeptRaw() {
        val raw = "FREQ=MONTHLY;BYDAY=MO,TU;BYSETPOS=-1"
        assertEquals(ParsedRule.Custom(raw), parseRrule(raw))
    }

    @Test fun shapesTheModelCantHoldAreCustom() {
        listOf(
            "FREQ=MONTHLY;BYDAY=MO",              // every Monday of the month
            "FREQ=MONTHLY;BYDAY=-2FR",            // second to last
            "FREQ=YEARLY;BYDAY=4TH",              // no month
            "FREQ=YEARLY;BYMONTHDAY=15",          // the 15th of every month
            "FREQ=WEEKLY;BYDAY=2WE",              // ordinal in a weekly rule
            "FREQ=DAILY;BYDAY=MO,TU",
            "FREQ=MONTHLY;BYMONTHDAY=-1",
            "FREQ=MONTHLY;BYMONTHDAY=1,15",
            "FREQ=MONTHLY;COUNT=3;UNTIL=20271231T235959Z",
            "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,TH;WKST=SU", // WKST changes which days pair up
            "FREQ=HOURLY",
            "INTERVAL=2",
            "garbage",
        ).forEach { assertEquals(it, ParsedRule.Custom(it), parseRrule(it)) }
    }

    @Test fun wkstIsDroppedOnlyWhenItChangesNothing() =
        assertEquals(
            ParsedRule.Known(RepeatRule(Freq.WEEKLY, weekdays = setOf(SUNDAY, WEDNESDAY))),
            parseRrule("FREQ=WEEKLY;WKST=SU;BYDAY=SU,WE"),
        )

    @Test fun untilAndCount() {
        roundTrips(RepeatRule(Freq.DAILY, end = End.Until(LocalDate.of(2027, 12, 31))), "FREQ=DAILY;UNTIL=20271231T235959Z")
        roundTrips(RepeatRule(Freq.DAILY, end = End.Count(10)), "FREQ=DAILY;COUNT=10")
        assertEquals(
            ParsedRule.Known(RepeatRule(Freq.DAILY, end = End.Until(LocalDate.of(2027, 12, 31)))),
            parseRrule("FREQ=DAILY;UNTIL=20271231"),
        )
    }

    @Test fun untilIsTheEndOfTheLocalDay() {
        // 23:59:59 in Chicago on 31 Dec is 05:59:59 UTC on 1 Jan, so a 19:00 event on the 31st still counts.
        val rule = RepeatRule(Freq.DAILY, end = End.Until(LocalDate.of(2027, 12, 31)))
        assertEquals("FREQ=DAILY;UNTIL=20280101T055959Z", rule.toRrule(chicago))
        assertEquals(ParsedRule.Known(rule), parseRrule("FREQ=DAILY;UNTIL=20280101T055959Z", chicago))
    }

    @Test fun fifthWednesdaySkipsShortMonths() = assertEquals(
        listOf("2026-12-30", "2027-03-31", "2027-06-30", "2027-09-29", "2027-12-29"),
        fifthWed.occurrences(LocalDateTime.parse("2026-12-30T18:30"), chicago, LocalDate.parse("2026-12-17"), 5)
            .map { it.toLocalDate().toString() },
    )

    @Test fun weeklyKeepsWallClockAcrossDst() {
        val weekly = RepeatRule(Freq.WEEKLY, weekdays = setOf(WEDNESDAY))
        val got = weekly.occurrences(LocalDateTime.parse("2027-03-10T19:00"), chicago, LocalDate.parse("2027-03-01"), 40)
        assertEquals(40, got.size)
        assertTrue(got.all { it.hour == 19 && it.minute == 0 })
        assertTrue(got.any { it.toLocalDate() == LocalDate.parse("2027-03-17") }) // after spring forward (14 Mar)
        assertTrue(got.any { it.toLocalDate() == LocalDate.parse("2027-11-10") }) // after fall back (7 Nov)
    }

    @Test fun countEndStopsExpansion() {
        val r = RepeatRule(Freq.DAILY, end = End.Count(3))
        assertEquals(3, r.occurrences(LocalDateTime.parse("2027-01-01T09:00"), chicago, LocalDate.parse("2027-01-01"), 5).size)
    }

    @Test fun countIsCountedFromTheStartNotFromToday() {
        val r = RepeatRule(Freq.DAILY, end = End.Count(3))
        assertEquals(
            listOf("2027-01-03"),
            r.occurrences(LocalDateTime.parse("2027-01-01T09:00"), chicago, LocalDate.parse("2027-01-03"), 5).map { it.toLocalDate().toString() },
        )
    }

    @Test fun untilIsInclusive() {
        val r = RepeatRule(Freq.DAILY, end = End.Until(LocalDate.parse("2027-01-03")))
        assertEquals(3, r.occurrences(LocalDateTime.parse("2027-01-01T09:00"), chicago, LocalDate.parse("2027-01-01"), 10).size)
    }

    @Test fun everyFiveWeeks() = assertEquals(
        listOf("2027-01-06", "2027-02-10", "2027-03-17"),
        RepeatRule(Freq.WEEKLY, 5, setOf(WEDNESDAY))
            .occurrences(LocalDateTime.parse("2027-01-06T19:00"), chicago, LocalDate.parse("2027-01-01"), 3)
            .map { it.toLocalDate().toString() },
    )

    @Test fun thirtyFirstSkipsShortMonths() = assertEquals(
        listOf("2027-01-31", "2027-03-31", "2027-05-31"),
        RepeatRule(Freq.MONTHLY)
            .occurrences(LocalDateTime.parse("2027-01-31T08:00"), chicago, LocalDate.parse("2027-01-01"), 3)
            .map { it.toLocalDate().toString() },
    )

    @Test fun thanksgivingDates() = assertEquals(
        listOf("2027-11-25", "2028-11-23"),
        RepeatRule(Freq.YEARLY, month = Month.NOVEMBER, nthWeekdays = listOf(NthWeekday(4, THURSDAY)))
            .occurrences(LocalDateTime.parse("2026-11-26T12:00"), chicago, LocalDate.parse("2026-12-17"), 2)
            .map { it.toLocalDate().toString() },
    )

    @Test fun lastFridayDates() = assertEquals(
        listOf("2026-12-25", "2027-01-29", "2027-02-26"),
        RepeatRule(Freq.MONTHLY, nthWeekdays = listOf(NthWeekday(-1, FRIDAY)))
            .occurrences(LocalDateTime.parse("2026-01-30T10:00"), chicago, LocalDate.parse("2026-12-17"), 3)
            .map { it.toLocalDate().toString() },
    )

    @Test fun secondAndFourthTuesdayDates() = assertEquals(
        listOf("2027-01-12", "2027-01-26", "2027-02-09"),
        RepeatRule(Freq.MONTHLY, nthWeekdays = listOf(NthWeekday(4, TUESDAY), NthWeekday(2, TUESDAY)))
            .occurrences(LocalDateTime.parse("2027-01-12T19:00"), chicago, LocalDate.parse("2027-01-01"), 3)
            .map { it.toLocalDate().toString() },
    )
}
