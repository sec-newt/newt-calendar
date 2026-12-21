package io.github.secnewt.calendar.editor

import android.content.Context

/** The calendar new events go in ("New events go in" in Settings). Kept on this phone only. */
class NewEventPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("new_events", Context.MODE_PRIVATE)

    /** Null until one is picked: then the first calendar that can take events is used. */
    var calendarId: Long?
        get() = prefs.getLong(KEY, -1L).takeIf { it >= 0 }
        set(value) = prefs.edit().apply { if (value == null) remove(KEY) else putLong(KEY, value) }.apply()

    private companion object {
        const val KEY = "calendar_id"
    }
}
