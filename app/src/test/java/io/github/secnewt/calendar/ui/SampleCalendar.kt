package io.github.secnewt.calendar.ui

import io.github.secnewt.calendar.data.CalendarInfo
import io.github.secnewt.calendar.data.EventDraft
import io.github.secnewt.calendar.data.FakeCalendarStore
import io.github.secnewt.calendar.data.Occurrence
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Made-up December 2026 events, matching the approved mockup. */
object SampleCalendar {
    val zone: ZoneId = ZoneId.of("America/Chicago")
    val today: LocalDate = LocalDate.parse("2026-12-17")
    val now: Long = at("2026-12-17T13:00")

    const val CHURCH = 1L
    const val MEDICAL = 2L
    const val MOVIES = 3L
    const val HOUSEHOLD = 4L
    const val TODO = 5L
    const val BIRTHDAYS = 6L
    const val PERSONAL = 7L

    val calendars = listOf(
        CalendarInfo(CHURCH, "Church", 0xFF8E24AA.toInt(), writable = true, visible = true),
        CalendarInfo(MEDICAL, "Medical", 0xFFD50000.toInt(), writable = true, visible = true),
        CalendarInfo(MOVIES, "Movies", 0xFFF4511E.toInt(), writable = true, visible = true),
        CalendarInfo(HOUSEHOLD, "Household", 0xFF33B679.toInt(), writable = true, visible = true),
        CalendarInfo(TODO, "To-do-go-to", 0xFFF6BF26.toInt(), writable = true, visible = true),
        CalendarInfo(BIRTHDAYS, "Birthdays", 0xFFE67C73.toInt(), writable = false, visible = true),
        CalendarInfo(PERSONAL, "Personal", 0xFF039BE5.toInt(), writable = true, visible = true),
    )

    fun at(s: String): Long = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private fun utc(d: String): Long = LocalDate.parse(d).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

    private var id = 100L
    private fun timed(cal: Long, title: String, start: String, minutes: Long = 60, rrule: String? = null, location: String = "") =
        Occurrence(id++, cal, title, at(start), at(start) + minutes * 60_000, false, location, rrule)
    private fun allDay(cal: Long, title: String, date: String) =
        Occurrence(id++, cal, title, utc(date), utc(date) + 86_400_000, true, "", null)

    val occurrences: List<Occurrence> = buildList {
        for (d in listOf("06", "13", "20", "27")) add(timed(CHURCH, "Church", "2026-12-${d}T10:30", 90))
        for (d in listOf("09", "16", "23")) add(timed(CHURCH, "Bible study", "2026-12-${d}T19:00", 90))
        add(timed(MOVIES, "Movie night", "2026-12-12T13:00", 150))
        add(allDay(BIRTHDAYS, "Birthday party", "2026-12-12"))
        add(timed(HOUSEHOLD, "Oil change", "2026-12-17T15:00"))
        add(timed(MEDICAL, "Dentist", "2026-12-18T09:15", 45, location = "Main St clinic"))
        add(timed(MOVIES, "Movie", "2026-12-18T19:40", 150))
        add(timed(PERSONAL, "Call back", "2026-12-18T21:00", 15))
        add(allDay(TODO, "Pick up meds", "2026-12-18"))
        add(timed(CHURCH, "Eve service", "2026-12-24T18:00"))
        add(allDay(PERSONAL, "Christmas", "2026-12-25"))
        add(timed(CHURCH, "5th Wed fellowship", "2026-12-30T18:30", 120, "FREQ=MONTHLY;BYDAY=5WE"))
        add(timed(PERSONAL, "Board games", "2026-12-28T19:00", 120, "FREQ=MONTHLY;BYDAY=MO,TU;BYSETPOS=-1"))
        // Three days, Saturday to Monday: a band that crosses the week break.
        add(Occurrence(id++, HOUSEHOLD, "Family visit", utc("2027-01-02"), utc("2027-01-05"), true, "", null))
    }

    fun id(title: String): Long = occurrences.first { it.title == title }.eventId

    /** The event behind each occurrence, as the editor and details screen see it. */
    private fun draftOf(o: Occurrence): EventDraft {
        val z = if (o.allDay) ZoneOffset.UTC else zone
        return EventDraft(
            id = o.eventId, calendarId = o.calendarId, title = o.title, location = o.location,
            notes = if (o.title == "Dentist") "Bring the insurance card." else "",
            start = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(o.begin), z),
            end = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(o.end), z),
            allDay = o.allDay, rrule = o.rrule,
            reminderMinutes = if (o.title == "Dentist") listOf(15, 1440) else emptyList(),
        )
    }

    fun store() = FakeCalendarStore(calendars, occurrences, occurrences.associate { it.eventId to draftOf(it) }.toMutableMap())
}
