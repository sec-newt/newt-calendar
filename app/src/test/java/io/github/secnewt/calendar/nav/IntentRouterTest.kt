package io.github.secnewt.calendar.nav

import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.secnewt.calendar.importing.IncomingEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class IntentRouterTest {
    private val chicago = ZoneId.of("America/Chicago")
    private val today = Destination.Start

    @Test fun eventUriRoutesToEvent() {
        // Exactly what newt-home sends.
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/events/42"))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 1_798_000_000_000L)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, 1_798_003_600_000L)
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false)
        assertEquals(Destination.Event(42, 1_798_000_000_000L), route(intent, chicago))
    }

    @Test fun eventWithoutBeginStillOpens() = assertEquals(
        Destination.Event(42, null),
        route(Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/events/42")), chicago),
    )

    @Test fun timeUriRoutesToMonthAtThatDate() {
        // 02:00 UTC on 19 Dec is still 18 Dec in Chicago.
        val millis = LocalDateTime.parse("2026-12-18T20:00").atZone(chicago).toInstant().toEpochMilli()
        assertEquals(
            Destination.Month(LocalDate.parse("2026-12-18")),
            route(Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/$millis")), chicago),
        )
    }

    @Test fun insertFillsANewEvent() {
        val begin = LocalDateTime.parse("2026-12-22T10:00").atZone(chicago).toInstant().toEpochMilli()
        val intent = Intent(Intent.ACTION_INSERT).setType("vnd.android.cursor.dir/event")
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
            .putExtra(CalendarContract.Events.TITLE, "  Dentist  ")
            .putExtra(CalendarContract.Events.EVENT_LOCATION, "Example Dental")
            .putExtra(CalendarContract.Events.RRULE, "FREQ=WEEKLY")
        assertEquals(
            Destination.New(IncomingEvent("Dentist", "Example Dental", "", LocalDateTime.parse("2026-12-22T10:00"), LocalDateTime.parse("2026-12-22T11:00"), false, "FREQ=WEEKLY")),
            route(intent, chicago),
        )
    }

    @Test fun insertAllDayReadsUtcDates() {
        val begin = LocalDate.parse("2026-12-25").atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val intent = Intent(Intent.ACTION_INSERT)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
        val got = route(intent, chicago) as Destination.New
        assertEquals(LocalDateTime.parse("2026-12-25T00:00"), got.event.start)
        assertEquals(LocalDateTime.parse("2026-12-26T00:00"), got.event.end)
    }

    @Test fun insertAllDayAtLocalMidnightKeepsTheDay() {
        val begin = LocalDate.parse("2026-12-25").atStartOfDay(chicago).toInstant().toEpochMilli()
        val intent = Intent(Intent.ACTION_INSERT)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
        assertEquals(LocalDateTime.parse("2026-12-25T00:00"), (route(intent, chicago) as Destination.New).event.start)
    }

    @Test fun insertWithNothingIsABlankNewEvent() =
        assertEquals(Destination.New(IncomingEvent()), route(Intent(Intent.ACTION_INSERT), chicago))

    @Test fun editOfAnEventOpensTheEditor() = assertEquals(
        Destination.Edit(42),
        route(Intent(Intent.ACTION_EDIT, Uri.parse("content://com.android.calendar/events/42")), chicago),
    )

    @Test fun calendarFileOnlyFromOtherAppsContent() {
        val own = "io.github.secnewt.calendar"
        val download = Uri.parse("content://com.android.providers.downloads.documents/document/12")
        assertEquals(download, calendarFile(Intent(Intent.ACTION_VIEW).setDataAndType(download, "text/calendar"), own))
        assertEquals(download, calendarFile(Intent(Intent.ACTION_SEND).setType("text/calendar").putExtra(Intent.EXTRA_STREAM, download), own))
        listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("file:///data/data/$own/shared_prefs/x.xml")),
            Intent(Intent.ACTION_VIEW, Uri.parse("content://$own.provider/x")),
            Intent(Intent.ACTION_VIEW, Uri.parse("content://$own/x")),
            Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/events/4")),
            Intent(Intent.ACTION_INSERT, download),
            null,
        ).forEach { assertNull(it.toString(), calendarFile(it, own)) }
    }

    @Test fun garbageRoutesToToday() {
        listOf(
            null,
            Intent(Intent.ACTION_MAIN),
            Intent(Intent.ACTION_VIEW),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/events/42")),
            Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/events/abc")),
            Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/events/-3")),
            Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/reminders/4")),
            Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/events/4/extra")),
            Intent(Intent.ACTION_VIEW, Uri.parse("content://com.example.other/events/42")),
        ).forEach { assertEquals(it.toString(), today, route(it, chicago)) }
    }
}
