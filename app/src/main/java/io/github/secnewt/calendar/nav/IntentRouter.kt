package io.github.secnewt.calendar.nav

import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import io.github.secnewt.calendar.importing.IcsImport
import io.github.secnewt.calendar.importing.IncomingEvent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Where the app should open. */
sealed interface Destination {
    /** No link: the app's own start, on the view picked in Settings ("Opens on"). */
    data object Start : Destination
    data class Month(val date: LocalDate) : Destination

    /** [begin] picks the occurrence of a repeating event, when the sender gave one. */
    data class Event(val id: Long, val begin: Long?) : Destination

    /** The editor, filled in with what another app sent ("Add to calendar"). Nothing is saved until Save. */
    data class New(val event: IncomingEvent) : Destination

    /** The editor on an event that is already in the calendar. */
    data class Edit(val id: Long) : Destination

    /** A calendar file with several events (or none): the list to add, or why there's nothing. */
    data class Import(val file: IcsImport) : Destination
}

private const val MAX_TEXT = 10_000
private const val DAY_MILLIS = 86_400_000L

/**
 * Reads the links other apps send (newt-home among them, with no changes there):
 * - VIEW `content://com.android.calendar/events/<id>`, with EXTRA_EVENT_BEGIN_TIME → that event;
 * - VIEW `content://com.android.calendar/time/<millis>` → the month, on that day;
 * - INSERT (or EDIT with no event) with the usual CalendarContract extras → a filled-in new event;
 * - EDIT `content://com.android.calendar/events/<id>` → the editor on that event.
 * Calendar files are read by MainActivity (see [calendarFile]), off the main thread.
 * Anything else, or nothing, is [Destination.Start].
 */
fun route(intent: Intent?, zone: ZoneId): Destination {
    val today = Destination.Start
    val action = intent?.action ?: return today
    val eventId = calendarPath(intent.data)?.takeIf { it.first == "events" }?.second
    when (action) {
        Intent.ACTION_INSERT -> return Destination.New(incoming(intent, zone))
        Intent.ACTION_EDIT -> return if (eventId != null) Destination.Edit(eventId) else Destination.New(incoming(intent, zone))
        Intent.ACTION_VIEW -> Unit
        else -> return today
    }
    val (kind, value) = calendarPath(intent.data) ?: return today
    return when (kind) {
        "events" -> Destination.Event(
            id = value,
            begin = intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0L).takeIf { it > 0 },
        )
        "time" -> Destination.Month(Instant.ofEpochMilli(value).atZone(zone).toLocalDate())
        else -> today
    }
}

/** `content://com.android.calendar/<kind>/<number>` → (kind, number); anything else is null. */
private fun calendarPath(uri: Uri?): Pair<String, Long>? {
    if (uri == null || uri.scheme != "content" || uri.authority != CalendarContract.AUTHORITY) return null
    val segments = uri.pathSegments
    if (segments.size != 2) return null
    val value = segments[1].toLongOrNull()?.takeIf { it >= 0 } ?: return null
    return segments[0] to value
}

/**
 * The calendar file in a VIEW or SEND of text/calendar, if it's one we may read: only
 * `content://` from another app. A `file://` path, or one of our own providers, could point
 * at this app's private files, so those are refused.
 */
fun calendarFile(intent: Intent?, ownPackage: String): Uri? {
    val uri: Uri? = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND ->
            @Suppress("DEPRECATION")
            (intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)
        else -> null
    }
    if (uri == null || uri.scheme != "content") return null
    val authority = uri.authority ?: return null
    if (authority == CalendarContract.AUTHORITY || authority == ownPackage || authority.startsWith("$ownPackage.")) return null
    return uri
}

/** The CalendarContract extras an "Add to calendar" sends, as a new event. */
private fun incoming(intent: Intent, zone: ZoneId): IncomingEvent {
    val allDay = intent.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false)
    fun time(key: String): LocalDateTime? = intent.getLongExtra(key, 0L).takeIf { it > 0 }?.let { millis ->
        // All-day times should be midnight UTC, like the calendar provider keeps them; some apps
        // send the phone's own midnight instead, so anything else is read in the phone's zone.
        val z = if (allDay && millis % DAY_MILLIS == 0L) ZoneOffset.UTC else zone
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), z)
    }
    var start = time(CalendarContract.EXTRA_EVENT_BEGIN_TIME)
    var end = time(CalendarContract.EXTRA_EVENT_END_TIME)
    if (allDay && start != null) {
        start = start.toLocalDate().atStartOfDay()
        end = end?.toLocalDate()?.atStartOfDay()?.takeIf { it.isAfter(start) } ?: start.plusDays(1)
    } else if (start != null && (end == null || !end.isAfter(start))) {
        end = start.plusHours(1)
    }
    fun text(key: String) = intent.getStringExtra(key)?.trim()?.take(MAX_TEXT).orEmpty()
    return IncomingEvent(
        title = text(Events.TITLE),
        location = text(Events.EVENT_LOCATION),
        notes = text(Events.DESCRIPTION),
        start = start,
        end = if (start == null) null else end,
        allDay = allDay,
        rrule = text(Events.RRULE).removePrefix("RRULE:").takeIf { it.isNotEmpty() },
    )
}
