package io.github.secnewt.calendar.editor

import io.github.secnewt.calendar.data.CalendarInfo
import io.github.secnewt.calendar.data.EventDraft
import io.github.secnewt.calendar.data.SeriesScope
import io.github.secnewt.calendar.importing.IncomingEvent
import io.github.secnewt.calendar.repeat.Freq
import io.github.secnewt.calendar.repeat.NthWeekday
import io.github.secnewt.calendar.repeat.RepeatRule
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** The reminder a new event starts with, in minutes before. */
const val DEFAULT_REMINDER = 15

/** The reminder times offered, in minutes before. */
val REMINDER_CHOICES = listOf(0, 5, 10, 15, 30, 60, 120, 1440, 2880)

/**
 * The calendar new events go in: the one picked in Settings ([preferred]) while it can still
 * take events, else the first one that can and is shown, else the first one that can.
 */
fun pickCalendar(calendars: List<CalendarInfo>, preferred: Long? = null): CalendarInfo? =
    calendars.firstOrNull { it.id == preferred && it.writable }
        ?: calendars.firstOrNull { it.writable && it.visible }
        ?: calendars.firstOrNull { it.writable }

/**
 * A new event on [date]: 09:00 on another day, or the next whole hour today, one hour long,
 * in the calendar from [pickCalendar]. Null when no calendar can take it.
 */
fun newDraft(date: LocalDate, calendars: List<CalendarInfo>, now: LocalDateTime, preferred: Long? = null): EventDraft? {
    val calendar = pickCalendar(calendars, preferred) ?: return null
    val start = if (date == now.toLocalDate() && now.hour < 23) {
        now.toLocalDate().atTime(now.hour + 1, 0)
    } else {
        date.atTime(LocalTime.of(9, 0))
    }
    return EventDraft(
        id = null, calendarId = calendar.id, title = "", location = "", notes = "",
        start = start, end = start.plusHours(1), allDay = false, rrule = null,
        reminderMinutes = listOf(DEFAULT_REMINDER),
    )
}

/**
 * A new event filled in from what another app or a file sent. Times it left out are the
 * usual ones from [newDraft] (today's next hour, or the whole of today for an all-day event).
 */
fun draftFrom(incoming: IncomingEvent, calendars: List<CalendarInfo>, now: LocalDateTime, preferred: Long? = null): EventDraft? {
    val base = newDraft(now.toLocalDate(), calendars, now, preferred) ?: return null
    val (start, end) = when {
        incoming.start != null -> incoming.start to (
            incoming.end?.takeIf { it.isAfter(incoming.start) }
                ?: if (incoming.allDay) incoming.start.plusDays(1) else incoming.start.plusHours(1)
            )
        incoming.allDay -> now.toLocalDate().atStartOfDay().let { it to it.plusDays(1) }
        else -> base.start to base.end
    }
    return base.copy(
        title = incoming.title, location = incoming.location, notes = incoming.notes,
        start = start, end = end, allDay = incoming.allDay, rrule = incoming.rrule,
        reminderMinutes = incoming.reminders ?: base.reminderMinutes,
        timeZone = incoming.timeZone,
    )
}

/**
 * What to save for a change to a repeating event. The editor shows the occurrence that was
 * opened ([occurrenceStart]); for "All", the same move is applied to the series' own first
 * date, so editing the 3rd date's time doesn't make the 3rd date the series' start.
 */
fun applyScope(original: EventDraft, edited: EventDraft, occurrenceStart: LocalDateTime, scope: SeriesScope): EventDraft =
    when (scope) {
        SeriesScope.ONLY_THIS, SeriesScope.THIS_AND_FOLLOWING -> edited
        SeriesScope.ALL -> {
            val start = original.start.plus(Duration.between(occurrenceStart, edited.start))
            edited.copy(start = start, end = start.plus(Duration.between(edited.start, edited.end)))
        }
    }

/** Where [date] sits in its month: 1..4, or 5 for a 5th one (the last one counts as 5th if it is). */
fun positionInMonth(date: LocalDate): Int = (date.dayOfMonth - 1) / 7 + 1

/** A sensible rule for [freq], starting from the event's own date. */
fun defaultRule(freq: Freq, start: LocalDate, interval: Int = 1): RepeatRule = when (freq) {
    Freq.DAILY -> RepeatRule(Freq.DAILY, interval)
    Freq.WEEKLY -> RepeatRule(Freq.WEEKLY, interval, weekdays = setOf(start.dayOfWeek))
    Freq.MONTHLY -> RepeatRule(Freq.MONTHLY, interval, monthDay = start.dayOfMonth)
    Freq.YEARLY -> RepeatRule(Freq.YEARLY, interval, month = start.month, monthDay = start.dayOfMonth)
}

/** Switches a monthly/yearly rule to "the 2nd Tuesday" style, starting from the event's date. */
fun byPosition(rule: RepeatRule, start: LocalDate): RepeatRule =
    rule.copy(monthDay = null, nthWeekdays = listOf(NthWeekday(positionInMonth(start), start.dayOfWeek)))

/** Switches a monthly/yearly rule to "on the 15th" style. */
fun byDay(rule: RepeatRule, start: LocalDate): RepeatRule =
    rule.copy(nthWeekdays = emptyList(), monthDay = start.dayOfMonth)

/**
 * The positions picked as every chosen ordinal with every chosen weekday ("2nd and 4th" ×
 * "Tuesday"). Ordinals are kept in 1..5 then Last order, so the RRULE comes out the same way.
 */
fun positions(ordinals: Set<Int>, days: Set<java.time.DayOfWeek>): List<NthWeekday> {
    val ordinalOrder = listOf(1, 2, 3, 4, 5, -1).filter { it in ordinals }
    val dayOrder = SUNDAY_FIRST.filter { it in days }
    return ordinalOrder.flatMap { n -> dayOrder.map { NthWeekday(n, it) } }
}

val SUNDAY_FIRST: List<java.time.DayOfWeek> =
    listOf(java.time.DayOfWeek.SUNDAY) + java.time.DayOfWeek.entries.filter { it != java.time.DayOfWeek.SUNDAY }
