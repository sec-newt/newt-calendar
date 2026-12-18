package io.github.secnewt.calendar.colors

import android.content.Context

/**
 * The color mode and per-calendar overrides. Kept on this phone only and never written to
 * the calendar provider, so two people sharing the same calendars can each pick their own.
 */
class ColorPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("calendar_colors", Context.MODE_PRIVATE)

    var mode: ColorMode
        get() = prefs.getString(KEY_MODE, null)?.let { s -> ColorMode.entries.firstOrNull { it.name == s } }
            ?: ColorMode.THEME_MATCHED
        set(value) = prefs.edit().putString(KEY_MODE, value.name).apply()

    fun overrides(): Map<Long, Int> = prefs.all.mapNotNull { (key, value) ->
        val id = key.removePrefix(OVERRIDE).takeIf { key.startsWith(OVERRIDE) }?.toLongOrNull()
        if (id != null && value is Int) id to value else null
    }.toMap()

    /** [argb] null removes the override (back to the mode's color). */
    fun setOverride(id: Long, argb: Int?) {
        prefs.edit().apply { if (argb == null) remove("$OVERRIDE$id") else putInt("$OVERRIDE$id", argb) }.apply()
    }

    private companion object {
        const val KEY_MODE = "mode"
        const val OVERRIDE = "override."
    }
}
