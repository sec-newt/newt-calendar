package io.github.secnewt.calendar.importing

import java.io.Serializable
import java.time.LocalDateTime

/**
 * An event another app or a calendar file asked us to add. Nothing is saved until the person
 * taps Save (one event) or Add (a file of several). Times are local wall-clock times in the
 * phone's zone; for an all-day event, [start] is midnight on its first day and [end] is
 * midnight after its last day, as in EventDraft. A missing [start] means "the editor's usual
 * next hour"; missing [reminders] means the usual reminder.
 *
 * Serializable so the open editor and the import list survive turning the phone.
 */
data class IncomingEvent(
    val title: String = "",
    val location: String = "",
    val notes: String = "",
    val start: LocalDateTime? = null,
    val end: LocalDateTime? = null,
    val allDay: Boolean = false,
    val rrule: String? = null,
    val reminders: List<Int>? = null,
    /**
     * The zone a repeating event's times were written in, when it isn't the phone's. Android
     * repeats an event in its own zone, so a weekly 10:00 in New York stays 10:00 there when
     * only one of the two zones changes its clocks (Arizona, Hawaii, Europe).
     */
    val timeZone: String? = null,
) : Serializable

/** What came out of a calendar file: its events, or a plain sentence saying why there are none. */
data class IcsImport(val events: List<IncomingEvent>, val problem: String? = null) : Serializable
