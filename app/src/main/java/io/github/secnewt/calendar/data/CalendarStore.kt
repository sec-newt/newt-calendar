package io.github.secnewt.calendar.data

import java.time.LocalDateTime

data class CalendarInfo(val id: Long, val name: String, val color: Int, val writable: Boolean, val visible: Boolean)

/** One occurrence of an event, as the provider's Instances table gives it. Times are epoch millis. */
data class Occurrence(
    val eventId: Long,
    val calendarId: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val location: String,
    val rrule: String?,
)

/**
 * An event as the editor sees it. Times are local wall-clock times in the system zone. For an
 * all-day event, [start] is midnight on its first day and [end] is midnight after its last day.
 */
data class EventDraft(
    val id: Long?,
    val calendarId: Long,
    val title: String,
    val location: String,
    val notes: String,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val allDay: Boolean,
    val rrule: String?,
    val reminderMinutes: List<Int>,
    /** The zone Android should repeat the event in; null is the phone's. Ignored for all-day events. */
    val timeZone: String? = null,
)

enum class SeriesScope { ONLY_THIS, THIS_AND_FOLLOWING, ALL }

/** Everything the screens need from the calendar database. UI tests use a fake. */
interface CalendarStore {
    fun calendars(): List<CalendarInfo>

    /** Occurrences overlapping [from, to), from visible calendars, sorted by begin. */
    fun occurrences(from: Long, to: Long): List<Occurrence>

    fun event(id: Long): EventDraft?

    /**
     * Saves [draft] and returns its event id. For a repeating event, [scope] says which part
     * of the series changes and [occurrenceBegin] says which occurrence was being edited.
     */
    fun save(draft: EventDraft, scope: SeriesScope = SeriesScope.ALL, occurrenceBegin: Long? = null): Long

    /** Removes one date from a repeating event. */
    fun skip(eventId: Long, occurrenceBegin: Long)

    fun delete(eventId: Long, scope: SeriesScope, occurrenceBegin: Long?)

    /** Calls [onChange] whenever the calendar data changes (a sync, another app). */
    fun observe(onChange: () -> Unit): AutoCloseable
}
