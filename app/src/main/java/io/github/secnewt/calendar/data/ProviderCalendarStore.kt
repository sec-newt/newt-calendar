package io.github.secnewt.calendar.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.CalendarContract.Reminders
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * The real store: Android's calendar database. A sync app (DAVx⁵) moves the data to and
 * from the CalDAV server; this app has no network code. The provider can't run under
 * Robolectric, so this is checked by hand on the phone (plan Task 8).
 */
class ProviderCalendarStore(
    context: Context,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) : CalendarStore {
    private val resolver: ContentResolver = context.contentResolver

    override fun calendars(): List<CalendarInfo> = resolver.query(
        Calendars.CONTENT_URI,
        arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.CALENDAR_COLOR, Calendars.CALENDAR_ACCESS_LEVEL, Calendars.VISIBLE),
        null,
        null,
        "${Calendars.CALENDAR_DISPLAY_NAME} ASC",
    ).orEmpty { c ->
        CalendarInfo(
            id = c.getLong(0),
            name = c.getString(1).orEmpty(),
            color = c.getInt(2),
            writable = c.getInt(3) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
            visible = c.getInt(4) == 1,
        )
    }

    override fun occurrences(from: Long, to: Long): List<Occurrence> {
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()
        return resolver.query(
            uri,
            arrayOf(
                Instances.EVENT_ID,
                Instances.CALENDAR_ID,
                Instances.TITLE,
                Instances.BEGIN,
                Instances.END,
                Instances.ALL_DAY,
                Instances.EVENT_LOCATION,
                Instances.RRULE,
            ),
            "${Instances.VISIBLE} = 1",
            null,
            "${Instances.BEGIN} ASC",
        ).orEmpty { c ->
            Occurrence(
                eventId = c.getLong(0),
                calendarId = c.getLong(1),
                title = c.getString(2).orEmpty(),
                begin = c.getLong(3),
                end = c.getLong(4),
                allDay = c.getInt(5) == 1,
                location = c.getString(6).orEmpty(),
                rrule = c.getString(7)?.takeIf { it.isNotBlank() },
            )
        }
    }

    override fun event(id: Long): EventDraft? {
        val draft = resolver.query(
            ContentUris.withAppendedId(Events.CONTENT_URI, id),
            arrayOf(
                Events.CALENDAR_ID, Events.TITLE, Events.EVENT_LOCATION, Events.DESCRIPTION,
                Events.DTSTART, Events.DTEND, Events.DURATION, Events.ALL_DAY, Events.RRULE, Events.EVENT_TIMEZONE,
            ),
            null,
            null,
            null,
        ).orEmpty { c ->
            val allDay = c.getInt(7) == 1
            val start = c.getLong(4)
            val end = if (!c.isNull(5)) {
                c.getLong(5)
            } else {
                start + (ProviderRules.durationMillis(c.getString(6)) ?: if (allDay) DAY else HOUR)
            }
            val z = if (allDay) ZoneOffset.UTC else zone()
            EventDraft(
                id = id,
                calendarId = c.getLong(0),
                title = c.getString(1).orEmpty(),
                location = c.getString(2).orEmpty(),
                notes = c.getString(3).orEmpty(),
                start = local(start, z),
                end = local(end, z),
                allDay = allDay,
                rrule = c.getString(8)?.takeIf { it.isNotBlank() },
                reminderMinutes = emptyList(),
                // Kept so a change here doesn't move a series that repeats in another zone.
                timeZone = if (allDay) null else c.getString(9)?.takeIf { it.isNotBlank() && it != zone().id },
            )
        }.firstOrNull() ?: return null
        return draft.copy(reminderMinutes = reminders(id))
    }

    override fun save(draft: EventDraft, scope: SeriesScope, occurrenceBegin: Long?): Long {
        val id = draft.id
        if (id == null) return insertEvent(draft)
        val original = event(id)
        val repeating = original?.rrule != null
        return when {
            !repeating || scope == SeriesScope.ALL || occurrenceBegin == null -> {
                resolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, id), eventValues(draft), null, null)
                setReminders(id, draft.reminderMinutes)
                id
            }
            scope == SeriesScope.ONLY_THIS -> {
                // An exception row: this one date, with the new fields and no repeat of its own.
                val values = eventValues(draft.copy(rrule = null)).apply {
                    put(Events.ORIGINAL_INSTANCE_TIME, occurrenceBegin)
                }
                val newId = insertException(id, values)
                setReminders(newId, draft.reminderMinutes)
                newId
            }
            else -> { // THIS_AND_FOLLOWING
                val firstBegin = millis(original!!.start, original.allDay)
                if (occurrenceBegin <= firstBegin) return save(draft, SeriesScope.ALL, null)
                endSeriesBefore(id, original, occurrenceBegin)
                insertEvent(draft.copy(id = null))
            }
        }
    }

    override fun skip(eventId: Long, occurrenceBegin: Long) {
        insertException(
            eventId,
            ContentValues().apply {
                put(Events.ORIGINAL_INSTANCE_TIME, occurrenceBegin)
                put(Events.STATUS, Events.STATUS_CANCELED)
            },
        )
    }

    override fun delete(eventId: Long, scope: SeriesScope, occurrenceBegin: Long?) {
        val original = event(eventId)
        when {
            original?.rrule == null || scope == SeriesScope.ALL || occurrenceBegin == null ->
                resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), null, null)
            scope == SeriesScope.ONLY_THIS -> skip(eventId, occurrenceBegin)
            else -> {
                if (occurrenceBegin <= millis(original.start, original.allDay)) {
                    resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), null, null)
                } else {
                    endSeriesBefore(eventId, original, occurrenceBegin)
                }
            }
        }
    }

    override fun observe(onChange: () -> Unit): AutoCloseable {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = onChange()
        }
        resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        return AutoCloseable { resolver.unregisterContentObserver(observer) }
    }

    // ---- Writing -------------------------------------------------------------------

    private fun insertEvent(draft: EventDraft): Long {
        val uri = resolver.insert(Events.CONTENT_URI, eventValues(draft))
            ?: error("The calendar database refused the new event")
        val id = ContentUris.parseId(uri)
        setReminders(id, draft.reminderMinutes)
        return id
    }

    private fun insertException(eventId: Long, values: ContentValues): Long {
        val uri = resolver.insert(ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, eventId), values)
            ?: error("The calendar database refused the change to one date")
        return ContentUris.parseId(uri)
    }

    private fun endSeriesBefore(id: Long, original: EventDraft, occurrenceBegin: Long) {
        val rule = ProviderRules.endBefore(original.rrule!!, occurrenceBegin, original.allDay)
        resolver.update(
            ContentUris.withAppendedId(Events.CONTENT_URI, id),
            ContentValues().apply { put(Events.RRULE, rule) },
            null,
            null,
        )
    }

    /**
     * The provider's rules: all-day events sit at midnight UTC with the UTC zone; a repeating
     * event has a DURATION and no DTEND; a single event has a DTEND and no DURATION.
     */
    private fun eventValues(d: EventDraft) = ContentValues().apply {
        val start = millis(d.start, d.allDay)
        val end = millis(d.end, d.allDay)
        put(Events.CALENDAR_ID, d.calendarId)
        put(Events.TITLE, d.title)
        put(Events.EVENT_LOCATION, d.location)
        put(Events.DESCRIPTION, d.notes)
        put(Events.ALL_DAY, if (d.allDay) 1 else 0)
        put(Events.EVENT_TIMEZONE, if (d.allDay) "UTC" else d.timeZone ?: zone().id)
        put(Events.DTSTART, start)
        if (d.rrule != null) {
            put(Events.RRULE, d.rrule)
            put(Events.DURATION, ProviderRules.durationFor(end - start, d.allDay))
            putNull(Events.DTEND)
        } else {
            putNull(Events.RRULE)
            putNull(Events.DURATION)
            put(Events.DTEND, end)
        }
    }

    private fun reminders(eventId: Long): List<Int> = resolver.query(
        Reminders.CONTENT_URI,
        arrayOf(Reminders.MINUTES),
        "${Reminders.EVENT_ID} = ?",
        arrayOf(eventId.toString()),
        "${Reminders.MINUTES} ASC",
    ).orEmpty { it.getInt(0) }

    private fun setReminders(eventId: Long, minutes: List<Int>) {
        resolver.delete(Reminders.CONTENT_URI, "${Reminders.EVENT_ID} = ?", arrayOf(eventId.toString()))
        for (m in minutes.distinct()) {
            resolver.insert(
                Reminders.CONTENT_URI,
                ContentValues().apply {
                    put(Reminders.EVENT_ID, eventId)
                    put(Reminders.MINUTES, m)
                    put(Reminders.METHOD, Reminders.METHOD_ALERT)
                },
            )
        }
    }

    private fun millis(t: LocalDateTime, allDay: Boolean): Long =
        t.atZone(if (allDay) ZoneOffset.UTC else zone()).toInstant().toEpochMilli()

    private fun local(millis: Long, z: ZoneId): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), z)

    private companion object {
        const val HOUR = 3_600_000L
        const val DAY = 86_400_000L
    }
}

/** Reads every row and closes the cursor; a null cursor (no permission, no provider) is empty. */
private inline fun <T> Cursor?.orEmpty(row: (Cursor) -> T): List<T> =
    this?.use { c -> buildList { while (c.moveToNext()) add(row(c)) } } ?: emptyList()
