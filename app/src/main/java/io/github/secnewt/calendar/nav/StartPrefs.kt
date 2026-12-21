package io.github.secnewt.calendar.nav

import android.content.Context
import io.github.secnewt.calendar.ui.Tab

/** The view the app opens on ("Opens on" in Settings). Kept on this phone only. */
class StartPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("app_view", Context.MODE_PRIVATE)

    var startTab: Tab
        get() = prefs.getString(KEY, null)?.let { s -> Tab.entries.firstOrNull { it.name == s } } ?: Tab.MONTH
        set(value) = prefs.edit().putString(KEY, value.name).apply()

    private companion object {
        const val KEY = "start_tab"
    }
}
