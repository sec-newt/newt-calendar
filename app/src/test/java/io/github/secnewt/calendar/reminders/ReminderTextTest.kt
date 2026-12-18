package io.github.secnewt.calendar.reminders

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderTextTest {
    private val zone = ZoneId.of("America/Chicago")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private fun utcMidnight(d: String) = LocalDate.parse(d).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test fun reminderTextUses24h() {
        val (title, body) = reminderText("Dentist", at("2026-12-18T09:15"), "Main St clinic", at("2026-12-18T09:00"), zone)
        assertEquals("Dentist", title)
        assertEquals("09:15 · in 15 min · Main St clinic", body)
    }

    @Test fun afternoonIsNotAmPm() {
        val (_, body) = reminderText("Church", at("2026-12-20T19:00"), "", at("2026-12-20T17:00"), zone)
        assertEquals("19:00 · in 2 h", body)
    }

    @Test fun reminderTextAllDay() {
        // 22:00 on the 17th in Dallas is already the 18th in UTC; the event is still "today" on the 18th.
        val (_, today) = reminderText("Trash day", utcMidnight("2026-12-18"), "", at("2026-12-18T08:00"), zone, allDay = true)
        assertEquals("All day today", today)
        val (_, tomorrow) = reminderText("Trash day", utcMidnight("2026-12-18"), "", at("2026-12-17T22:00"), zone, allDay = true)
        assertEquals("All day tomorrow", tomorrow)
    }

    @Test fun dayBeforeNamesTheDay() {
        val (_, body) = reminderText("Dentist", at("2026-12-18T09:15"), "", at("2026-12-17T09:15"), zone)
        assertEquals("Tomorrow 09:15 · in 24 h", body)
    }

    @Test fun lateOrNow() {
        assertEquals("now", untilWords(20_000))
        assertEquals("started 5 min ago", untilWords(-5 * 60_000))
        assertEquals("in 1 h 30 min", untilWords(90 * 60_000))
    }

    @Test fun blankTitle() {
        assertEquals("(No title)", reminderText(" ", at("2026-12-18T09:15"), "", at("2026-12-18T09:00"), zone).first)
    }
}
