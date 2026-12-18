package io.github.secnewt.calendar.nav

import android.content.Intent
import android.provider.CalendarContract
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Where the app should open. */
sealed interface Destination {
    /** No link: the app's own start, on the view picked in Settings ("Opens on"). */
    data object Start : Destination
    data class Month(val date: LocalDate) : Destination
    /** [begin] picks the occurrence of a repeating event, when the sender gave one. */
    data class Event(val id: Long, val begin: Long?) : Destination
}

/**
 * Reads the links other apps send (newt-home among them, with no changes there):
 * - `content://com.android.calendar/events/<id>`, with EXTRA_EVENT_BEGIN_TIME → that event;
 * - `content://com.android.calendar/time/<millis>` → the month, on that day.
 * Anything else, or nothing, is [Destination.Start].
 */
fun route(intent: Intent?, zone: ZoneId): Destination {
    val today = Destination.Start
    if (intent?.action != Intent.ACTION_VIEW) return today
    val uri = intent.data ?: return today
    if (uri.scheme != "content" || uri.authority != CalendarContract.AUTHORITY) return today
    val segments = uri.pathSegments
    if (segments.size != 2) return today
    val value = segments[1].toLongOrNull()?.takeIf { it >= 0 } ?: return today
    return when (segments[0]) {
        "events" -> Destination.Event(
            id = value,
            begin = intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0L).takeIf { it > 0 },
        )
        "time" -> Destination.Month(Instant.ofEpochMilli(value).atZone(zone).toLocalDate())
        else -> today
    }
}
