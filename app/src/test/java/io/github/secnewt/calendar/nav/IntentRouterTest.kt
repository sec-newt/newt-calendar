package io.github.secnewt.calendar.nav

import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class IntentRouterTest {
    private val chicago = ZoneId.of("America/Chicago")
    private val today get() = Destination.Month(LocalDate.now(chicago))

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
