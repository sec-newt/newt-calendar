package io.github.secnewt.calendar.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.secnewt.calendar.colors.ColorMode
import io.github.secnewt.calendar.colors.resolveColors
import io.github.secnewt.calendar.data.CalendarStore
import io.github.secnewt.calendar.data.Occurrence
import java.time.LocalDate
import java.time.ZoneId

/**
 * The whole app under the theme: the permission ask, or the frame with its views.
 * MainActivity passes the real store and clock; tests pass a fake store and a fixed time.
 */
@Composable
fun CalendarApp(
    store: CalendarStore,
    hasPermission: Boolean,
    onAskPermission: () -> Unit,
    today: LocalDate,
    now: Long,
    colorMode: ColorMode = ColorMode.THEME_MATCHED,
    overrides: Map<Long, Int> = emptyMap(),
    zone: ZoneId = ZoneId.systemDefault(),
    onOpenEvent: (Occurrence) -> Unit = {},
    onNewEvent: (LocalDate) -> Unit = {},
) {
    if (!hasPermission) {
        PermissionScreen(onAskPermission)
        return
    }
    var tab by rememberSaveable { mutableStateOf(Tab.MONTH) }
    val palette = themePalette()
    val calendars = remember(store) { store.calendars() }
    val colors = remember(calendars, colorMode, palette, overrides) {
        resolveColors(calendars.associate { it.id to it.color }, colorMode, palette, overrides)
    }
    AppFrame(tab, { tab = it }) {
        when (tab) {
            Tab.MONTH -> MonthScreen(store, colors, today, now, onOpenEvent, onNewEvent, zone)
            // Agenda and Day arrive in the next step of the plan.
            else -> Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("${tab.label} view is coming in the next update.", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
