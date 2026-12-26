package io.github.secnewt.calendar.importing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

class IcsTest {
    private val chicago = ZoneId.of("America/Chicago")
    private fun t(s: String) = LocalDateTime.parse(s)
    private fun cal(vararg body: String) = (listOf("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Example//EN") + body + "END:VCALENDAR").joinToString("\r\n")

    @Test fun utcTimeComesOutInThePhonesZone() {
        val got = parseIcs(
            cal(
                "BEGIN:VEVENT",
                "UID:1@example.com",
                "SUMMARY:Ticket: Movie night",
                "DTSTART:20261226T013000Z",
                "DTEND:20261226T040000Z",
                "LOCATION:Example Cinema\\, Screen 4",
                "END:VEVENT",
            ),
            chicago,
        )
        val e = got.events.single()
        assertNull(got.problem)
        assertEquals("Ticket: Movie night", e.title)
        assertEquals("Example Cinema, Screen 4", e.location)
        assertEquals(t("2026-12-25T19:30"), e.start)
        assertEquals(t("2026-12-25T22:00"), e.end)
        assertEquals(false, e.allDay)
        assertNull(e.reminders) // none in the file: the app's usual one
    }

    @Test fun tzidTimeIsConverted() {
        val e = parseIcs(cal("BEGIN:VEVENT", "DTSTART;TZID=America/New_York:20261222T100000", "DURATION:PT1H30M", "END:VEVENT"), chicago).events.single()
        assertEquals(t("2026-12-22T09:00"), e.start)
        assertEquals(t("2026-12-22T10:30"), e.end)
    }

    @Test fun repeatingEventKeepsItsOwnZone() {
        val phoenix = parseIcs(
            cal(
                "BEGIN:VEVENT",
                "DTSTART;TZID=America/Phoenix:20261222T100000",
                "RRULE:FREQ=WEEKLY",
                "END:VEVENT",
            ),
            chicago,
        ).events.single()
        assertEquals("America/Phoenix", phoenix.timeZone)
        assertEquals(t("2026-12-22T11:00"), phoenix.start) // still shown in the phone's time
        // A single event, or one already in the phone's zone, needs no zone of its own.
        assertNull(parseIcs(cal("BEGIN:VEVENT", "DTSTART;TZID=America/Phoenix:20261222T100000", "END:VEVENT"), chicago).events.single().timeZone)
        assertNull(parseIcs(cal("BEGIN:VEVENT", "DTSTART;TZID=America/Chicago:20261222T100000", "RRULE:FREQ=DAILY", "END:VEVENT"), chicago).events.single().timeZone)
        // A series written in UTC (Z) repeats in UTC, as the file says.
        assertEquals("UTC", parseIcs(cal("BEGIN:VEVENT", "DTSTART:20261222T150000Z", "RRULE:FREQ=WEEKLY", "END:VEVENT"), chicago).events.single().timeZone)
    }

    @Test fun unknownTzidAndFloatingTimesUseThePhonesZone() {
        val e = parseIcs(cal("BEGIN:VEVENT", "DTSTART;TZID=\"Central Standard Time\":20261222T100000", "END:VEVENT"), chicago).events.single()
        assertEquals(t("2026-12-22T10:00"), e.start)
        assertEquals(t("2026-12-22T11:00"), e.end) // no end: an hour
    }

    @Test fun allDayAndFoldedEscapedText() {
        val e = parseIcs(
            cal(
                "BEGIN:VEVENT",
                "DTSTART;VALUE=DATE:20261231",
                "DTEND;VALUE=DATE:20270102",
                "SUMMARY:New Year",
                "DESCRIPTION:Line one\\nline two\\; and a long",
                "  folded tail",
                "RRULE:FREQ=YEARLY",
                "END:VEVENT",
            ),
            chicago,
        ).events.single()
        assertTrue(e.allDay)
        assertEquals(t("2026-12-31T00:00"), e.start)
        assertEquals(t("2027-01-02T00:00"), e.end)
        assertEquals("Line one\nline two; and a long folded tail", e.notes)
        assertEquals("FREQ=YEARLY", e.rrule)
    }

    @Test fun alarmsBecomeReminders() {
        val e = parseIcs(
            cal(
                "BEGIN:VEVENT", "DTSTART:20261222T150000Z",
                "BEGIN:VALARM", "ACTION:DISPLAY", "TRIGGER:-PT30M", "END:VALARM",
                "BEGIN:VALARM", "ACTION:DISPLAY", "TRIGGER;RELATED=START:-P1D", "END:VALARM",
                "BEGIN:VALARM", "ACTION:DISPLAY", "TRIGGER;VALUE=DATE-TIME:20261222T140000Z", "END:VALARM",
                "SUMMARY:After the alarms", "END:VEVENT",
            ),
            chicago,
        ).events.single()
        assertEquals(listOf(30, 1440), e.reminders)
        assertEquals("After the alarms", e.title) // an alarm's own properties don't leak into the event
    }

    @Test fun alarmsThisAppCantUseFallBackToTheUsualReminder() = assertNull(
        parseIcs(
            cal(
                "BEGIN:VEVENT",
                "DTSTART:20261222T150000Z",
                "BEGIN:VALARM",
                "TRIGGER;VALUE=DATE-TIME:20261222T140000Z",
                "END:VALARM",
                "END:VEVENT",
            ),
            chicago,
        ).events.single().reminders,
    )

    @Test fun oneBrokenEventDoesntSinkTheFile() = assertEquals(
        listOf("ok"),
        parseIcs(
            cal(
                "BEGIN:VEVENT", "SUMMARY:huge", "DTSTART:20261222T150000Z", "DURATION:P999999999999D", "END:VEVENT",
                "BEGIN:VEVENT", "SUMMARY:ok", "DTSTART:20261222T150000Z", "END:VEVENT",
            ),
            chicago,
        ).events.map { it.title },
    )

    @Test fun unreadableDurationDropsTheEventInsteadOfGuessing() = assertEquals(
        listOf("ok"),
        parseIcs(
            cal(
                "BEGIN:VEVENT", "SUMMARY:bad", "DTSTART:20261222T150000Z", "DURATION:P99999999999999999D", "END:VEVENT",
                "BEGIN:VEVENT", "SUMMARY:ok", "DTSTART:20261222T150000Z", "END:VEVENT",
            ),
            chicago,
        ).events.map { it.title },
    )

    @Test fun cancelledAndChangedDatesAreSkipped() {
        val got = parseIcs(
            cal(
                "BEGIN:VEVENT",
                "DTSTART:20261222T150000Z",
                "STATUS:CANCELLED",
                "END:VEVENT",
                "BEGIN:VEVENT",
                "DTSTART:20261229T150000Z",
                "RECURRENCE-ID:20261229T150000Z",
                "END:VEVENT",
            ),
            chicago,
        )
        assertTrue(got.events.isEmpty())
        assertNotNull(got.problem)
    }

    @Test fun severalEvents() = assertEquals(
        listOf("A", "B"),
        parseIcs(
            cal(
                "BEGIN:VTIMEZONE", "TZID:America/Chicago", "BEGIN:STANDARD", "DTSTART:19701101T020000", "END:STANDARD", "END:VTIMEZONE",
                "BEGIN:VEVENT", "SUMMARY:A", "DTSTART:20261222T150000Z", "END:VEVENT",
                "BEGIN:VEVENT", "SUMMARY:B", "DTSTART:20261223T150000Z", "END:VEVENT",
            ),
            chicago,
        ).events.map { it.title },
    )

    @Test fun tooManyEventsAreCapped() {
        val body = (1..MAX_IMPORT_EVENTS + 5).flatMap { listOf("BEGIN:VEVENT", "DTSTART:20261222T150000Z", "END:VEVENT") }
        val got = parseIcs(cal(*body.toTypedArray()), chicago)
        assertEquals(MAX_IMPORT_EVENTS, got.events.size)
        assertNotNull(got.problem)
    }

    @Test fun notACalendar() {
        val got = parseIcs("hello", chicago)
        assertTrue(got.events.isEmpty())
        assertEquals("That isn't a calendar file.", got.problem)
    }

    @Test fun eventWithoutStartIsDroppedAndSaid() =
        assertEquals("The events in this file couldn't be read.", parseIcs(cal("BEGIN:VEVENT", "SUMMARY:x", "END:VEVENT"), chicago).problem)

    @Test fun leftOutEventsAreCounted() = assertEquals(
        "1 event in this file couldn't be read and was left out.",
        parseIcs(
            cal(
                "BEGIN:VEVENT", "SUMMARY:bad", "DTSTART:20261222T150000Z", "DURATION:PT1H30", "END:VEVENT",
                "BEGIN:VEVENT", "SUMMARY:ok", "DTSTART:20261222T150000Z", "END:VEVENT",
            ),
            chicago,
        ).problem,
    )

    @Test fun noEventsAtAll() = assertEquals("There are no events in this file.", parseIcs(cal(), chicago).problem)

    @Test fun durations() {
        assertEquals(Duration.ofMinutes(-15), icsDuration("-PT15M"))
        assertEquals(Duration.ofDays(14), icsDuration("P2W"))
        assertEquals(Duration.ofDays(1).plusHours(2), icsDuration("P1DT2H"))
        assertNull(icsDuration("P"))
        assertNull(icsDuration("soon"))
        assertNull(icsDuration("P99999999999999999D"))
        assertNull(icsDuration("P999999999999999999999W"))
    }
}
