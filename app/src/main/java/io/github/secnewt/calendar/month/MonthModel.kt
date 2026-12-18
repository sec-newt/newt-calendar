package io.github.secnewt.calendar.month

import io.github.secnewt.calendar.data.Occurrence
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

/**
 * One piece of a band: an all-day or multi-day event as it crosses one day. [startsHere] and
 * [endsHere] say whether the band's rounded ends fall on this day, so the bands of one event
 * join up across the week.
 */
data class BandPiece(val calendarId: Long, val startsHere: Boolean, val endsHere: Boolean)

/**
 * One cell of the month grid.
 * - [bands]: one slot per band lane in this week, so a band stays on the same line from day
 *   to day; null where this day has nothing in that lane. At most [MAX_BANDS] lanes.
 * - [bars]: one calendar id per single-day timed event, at most [MAX_MARKS] minus the lanes.
 * - [count]: every event on the day, drawn or not, for the tile's shade and TalkBack.
 */
data class GridDay(
    val date: LocalDate,
    val inMonth: Boolean,
    val isToday: Boolean,
    val bands: List<BandPiece?>,
    val bars: List<Long>,
    val count: Int,
)

/** Up to 2 band lanes a week, and 3 marks (bands and bars together) a day, so cells stay short. */
const val MAX_BANDS = 2
const val MAX_MARKS = 3

/** How busy a day looks: 0 = free, 1 = one event, 2 = two or three, 3 = four or more. */
fun busyLevel(count: Int): Int = when {
    count <= 0 -> 0
    count == 1 -> 1
    count <= 3 -> 2
    else -> 3
}

/** All-day events, and timed events that run past midnight, are drawn as bands. */
fun isBand(o: Occurrence, zone: ZoneId): Boolean = o.allDay || daysCovered(o, zone).let { it.start != it.endInclusive }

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
    return (0 until 6).flatMap { w -> weekCells(first.plusWeeks(w.toLong()), month, today, occ, zone) }
}

/**
 * One week of cells. Bands get lanes for the whole week, longest-running first, so an event
 * keeps its line from Sunday to Saturday; one that doesn't fit in [MAX_BANDS] lanes still
 * counts toward the day's shade.
 */
private fun weekCells(sunday: LocalDate, month: YearMonth, today: LocalDate, occ: List<Occurrence>, zone: ZoneId): List<GridDay> {
    val saturday = sunday.plusDays(6)
    val spans = occ.filter { isBand(it, zone) }
        .map { it to daysCovered(it, zone) }
        .filter { (_, r) -> r.start <= saturday && r.endInclusive >= sunday }
        .sortedWith(compareBy<Pair<Occurrence, ClosedRange<LocalDate>>> { it.second.start }.thenByDescending { it.second.endInclusive }.thenBy { it.first.eventId })
    val lanes = mutableListOf<MutableList<Pair<Occurrence, ClosedRange<LocalDate>>>>()
    for (span in spans) {
        val free = lanes.firstOrNull { lane -> lane.none { it.second.start <= span.second.endInclusive && it.second.endInclusive >= span.second.start } }
        when {
            free != null -> free += span
            lanes.size < MAX_BANDS -> lanes += mutableListOf(span)
        }
    }
    return (0 until 7).map { i ->
        val date = sunday.plusDays(i.toLong())
        val events = eventsOn(date, occ, zone)
        val bands = lanes.map { lane ->
            lane.firstOrNull { date in it.second }?.let { (o, r) -> BandPiece(o.calendarId, r.start == date, r.endInclusive == date) }
        }
        GridDay(
            date = date,
            inMonth = YearMonth.from(date) == month,
            isToday = date == today,
            bands = bands,
            bars = events.filter { !isBand(it, zone) }.take((MAX_MARKS - bands.size).coerceAtLeast(0)).map { it.calendarId },
            count = events.size,
        )
    }
}

/** The next timed event that hasn't started, and the one after it. All-day events are skipped. */
fun nextUp(now: Long, occ: List<Occurrence>): Pair<Occurrence, Occurrence?>? {
    val upcoming = occ.filter { !it.allDay && it.begin >= now }.sortedBy { it.begin }
    val first = upcoming.firstOrNull() ?: return null
    return first to upcoming.getOrNull(1)
}
