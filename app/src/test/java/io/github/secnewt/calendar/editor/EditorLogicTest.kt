package io.github.secnewt.calendar.editor

import io.github.secnewt.calendar.data.CalendarInfo
import io.github.secnewt.calendar.data.EventDraft
import io.github.secnewt.calendar.data.SeriesScope
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDate
import java.time.LocalDateTime
import io.github.secnewt.calendar.repeat.NthWeekday
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorLogicTest {
    private fun t(s: String) = LocalDateTime.parse(s)
    private val series = EventDraft(7, 1, "Bible study", "", "", t("2026-12-02T19:00"), t("2026-12-02T20:30"), false, "FREQ=WEEKLY;BYDAY=WE", listOf(15))

    @Test fun allMovesTheSeriesStartNotToTheOpenedDate() {
        // Opened the 23 Dec date and moved it to 19:30; "All" moves every date by 30 minutes.
        val opened = t("2026-12-23T19:00")
        val edited = series.copy(start = t("2026-12-23T19:30"), end = t("2026-12-23T21:00"))
        val got = applyScope(series, edited, opened, SeriesScope.ALL)
        assertEquals(t("2026-12-02T19:30"), got.start)
        assertEquals(t("2026-12-02T21:00"), got.end)
    }

    @Test fun onlyThisAndFollowingKeepTheOpenedDate() {
        val opened = t("2026-12-23T19:00")
        val edited = series.copy(start = t("2026-12-23T19:30"), end = t("2026-12-23T21:00"))
        assertEquals(edited, applyScope(series, edited, opened, SeriesScope.ONLY_THIS))
        assertEquals(edited, applyScope(series, edited, opened, SeriesScope.THIS_AND_FOLLOWING))
    }

    @Test fun newDraftOnAnotherDayStartsAtNine() {
        val cals = listOf(CalendarInfo(1, "Birthdays", 0, writable = false, visible = true), CalendarInfo(2, "Personal", 0, writable = true, visible = true))
        val d = newDraft(LocalDate.parse("2026-12-22"), cals, t("2026-12-17T13:20"))!!
        assertEquals(t("2026-12-22T09:00"), d.start)
        assertEquals(t("2026-12-22T10:00"), d.end)
        assertEquals(2L, d.calendarId) // never the read-only one
        assertEquals(listOf(DEFAULT_REMINDER), d.reminderMinutes)
    }

    @Test fun newDraftTodayStartsAtTheNextHour() =
        assertEquals(t("2026-12-17T14:00"), newDraft(LocalDate.parse("2026-12-17"), listOf(CalendarInfo(2, "Personal", 0, true, true)), t("2026-12-17T13:20"))!!.start)

    @Test fun noWritableCalendarMeansNoDraft() =
        assertNull(newDraft(LocalDate.parse("2026-12-17"), listOf(CalendarInfo(1, "Birthdays", 0, false, true)), t("2026-12-17T13:20")))

    @Test fun positionsAreEveryOrdinalWithEveryDayInOrder() =
        assertEquals(
            listOf(NthWeekday(2, TUESDAY), NthWeekday(2, THURSDAY), NthWeekday(-1, TUESDAY), NthWeekday(-1, THURSDAY)),
            positions(setOf(-1, 2), setOf(THURSDAY, TUESDAY)),
        )

    @Test fun positionInMonth() {
        assertEquals(3, positionInMonth(LocalDate.parse("2026-12-17")))
        assertEquals(5, positionInMonth(LocalDate.parse("2026-12-30")))
        assertEquals(1, positionInMonth(LocalDate.parse("2026-12-07")))
    }
}
