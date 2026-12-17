package io.github.secnewt.calendar.month

import io.github.secnewt.calendar.data.Occurrence
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

/** One cell of the month grid. [dots] holds one calendar id per event, at most 4. */
data class GridDay(
    val date: LocalDate,
    val inMonth: Boolean,
    val isToday: Boolean,
    val dots: List<Long>,
    val more: Boolean,
)

const val MAX_DOTS = 4

private fun dateOf(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

/**
 * The first and last date an occurrence shows on. All-day events are stored at midnight UTC,
 * so their dates are read in UTC (the same rule as newt-home); otherwise a Christmas all-day
 * event would land on Christmas Eve in Chicago. A timed event ending exactly at midnight
 * does not show on the next day.
 */
fun daysCovered(o: Occurrence, zone: ZoneId): ClosedRange<LocalDate> =
    if (o.allDay) {
        val first = dateOf(o.begin, ZoneOffset.UTC)
        val endExclusive = dateOf(o.end, ZoneOffset.UTC)
        first..maxOf(first, endExclusive.minusDays(1))
    } else {
        val first = dateOf(o.begin, zone)
        first..maxOf(first, dateOf(o.end - 1, zone))
    }

/** One day's events: all-day first, then by start time. */
fun eventsOn(date: LocalDate, occ: List<Occurrence>, zone: ZoneId): List<Occurrence> =
    occ.filter { date in daysCovered(it, zone) }
        .sortedWith(compareByDescending<Occurrence> { it.allDay }.thenBy { it.begin })

/** Six weeks (42 days), Sunday first, covering [month]. */
fun monthGrid(month: YearMonth, today: LocalDate, occ: List<Occurrence>, zone: ZoneId): List<GridDay> {
    val first = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    return (0 until 42).map { i ->
        val date = first.plusDays(i.toLong())
        val events = eventsOn(date, occ, zone)
        GridDay(
            date = date,
            inMonth = YearMonth.from(date) == month,
            isToday = date == today,
            dots = events.take(MAX_DOTS).map { it.calendarId },
            more = events.size > MAX_DOTS,
        )
    }
}

/** The next timed event that hasn't started, and the one after it. All-day events are skipped. */
fun nextUp(now: Long, occ: List<Occurrence>): Pair<Occurrence, Occurrence?>? {
    val upcoming = occ.filter { !it.allDay && it.begin >= now }.sortedBy { it.begin }
    val first = upcoming.firstOrNull() ?: return null
    return first to upcoming.getOrNull(1)
}
