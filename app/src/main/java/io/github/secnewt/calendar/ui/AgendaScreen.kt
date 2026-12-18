package io.github.secnewt.calendar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.secnewt.calendar.data.CalendarStore
import io.github.secnewt.calendar.data.Occurrence
import io.github.secnewt.calendar.month.eventsOn
import io.github.secnewt.ui.NewtButton
import java.time.LocalDate
import java.time.ZoneId

private const val AGENDA_STEP_DAYS = 60L

/** Every upcoming event, grouped under date headings ("Fri 18 Dec"), 60 days at a time. */
@Composable
fun AgendaScreen(
    store: CalendarStore,
    colors: Map<Long, Int>,
    today: LocalDate,
    onOpenEvent: (Occurrence) -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    var days by rememberSaveable { mutableIntStateOf(AGENDA_STEP_DAYS.toInt()) }
    var changes by remember { mutableIntStateOf(0) }
    DisposableEffect(store) {
        val watch = store.observe { changes++ }
        onDispose { watch.close() }
    }
    val calendars = remember(store, changes) { store.calendars().associateBy { it.id } }
    val groups = remember(today, days, changes) {
        val from = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = today.plusDays(days.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
        val occ = store.occurrences(from, to)
        (0 until days).map { today.plusDays(it.toLong()) }
            .map { it to eventsOn(it, occ, zone) }
            .filter { it.second.isNotEmpty() }
    }
    val lastDay = today.plusDays(days.toLong() - 1)

    LazyColumn(
        contentPadding = PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = FAB_CLEARANCE),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (groups.isEmpty()) {
            item {
                Text(
                    "Nothing on the calendar until ${Words.shortDate(lastDay)}.",
                    Modifier.padding(vertical = 12.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }
        for ((date, events) in groups) {
            item(key = "h$date") { DateHeading(date, today) }
            items(events, key = { "e$date-${it.eventId}-${it.begin}" }) { o ->
                EventRow(o, date, calendars[o.calendarId], colors[o.calendarId] ?: FALLBACK_COLOR, zone) { onOpenEvent(o) }
            }
        }
        item {
            NewtButton(
                "Show more, after ${Words.shortDate(lastDay)}",
                { days += AGENDA_STEP_DAYS.toInt() },
                Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

/** "Today · Thu 17 Dec", "Tomorrow · Fri 18 Dec", or "Sat 19 Dec". */
@Composable
internal fun DateHeading(date: LocalDate, today: LocalDate) {
    val words = when (date) {
        today -> "Today · ${Words.shortDate(date)}"
        today.plusDays(1) -> "Tomorrow · ${Words.shortDate(date)}"
        else -> Words.shortDate(date)
    }
    Text(
        words,
        Modifier.padding(top = 10.dp, bottom = 2.dp).semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

internal const val FALLBACK_COLOR = 0xFF85ABF8.toInt()
