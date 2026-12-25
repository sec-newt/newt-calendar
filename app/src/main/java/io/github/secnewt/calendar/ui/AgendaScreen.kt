package io.github.secnewt.calendar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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

/** A stretch of the Agenda: a day with events, or one or more days in a row with none. */
sealed interface AgendaEntry {
    data class Busy(val date: LocalDate, val events: List<Occurrence>) : AgendaEntry
    data class Free(val first: LocalDate, val last: LocalDate) : AgendaEntry
}

/** Days in order, with each run of empty days folded into one [AgendaEntry.Free]. */
fun agendaEntries(days: List<Pair<LocalDate, List<Occurrence>>>): List<AgendaEntry> {
    val out = mutableListOf<AgendaEntry>()
    for ((date, events) in days) {
        val last = out.lastOrNull()
        when {
            events.isNotEmpty() -> out += AgendaEntry.Busy(date, events)
            last is AgendaEntry.Free -> out[out.size - 1] = last.copy(last = date)
            else -> out += AgendaEntry.Free(date, date)
        }
    }
    return out
}

/**
 * Every day from today, 60 at a time: each day's events under a date heading ("Fri 18 Dec"),
 * and the days in between as one "free" line, so open days show up too.
 */
@Composable
fun AgendaScreen(
    store: CalendarStore,
    colors: Map<Long, Int>,
    today: LocalDate,
    onOpenEvent: (Occurrence) -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
    menu: @Composable () -> Unit = {},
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
        agendaEntries((0 until days).map { today.plusDays(it.toLong()) }.map { it to eventsOn(it, occ, zone) })
    }
    val lastDay = today.plusDays(days.toLong() - 1)

    LazyColumn(
        contentPadding = PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = FAB_CLEARANCE),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "title") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                menu()
                Text("Agenda", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }
        for (entry in groups) {
            when (entry) {
                is AgendaEntry.Busy -> {
                    item(key = "h${entry.date}") { DateHeading(entry.date, today) }
                    items(entry.events, key = { "e${entry.date}-${it.eventId}-${it.begin}" }) { o ->
                        EventRow(o, entry.date, calendars[o.calendarId], colors[o.calendarId] ?: FALLBACK_COLOR, zone) { onOpenEvent(o) }
                    }
                }
                is AgendaEntry.Free -> item(key = "f${entry.first}") { FreeLine(entry, today) }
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

/** "Mon 14 Dec · free", "Today · Thu 17 Dec · free", or "Mon 14 Dec – Wed 16 Dec · 3 days free". */
internal fun freeWords(entry: AgendaEntry.Free, today: LocalDate): String {
    val first = Words.shortDate(entry.first)
    if (entry.first == entry.last) {
        val prefix = when (entry.first) {
            today -> "Today · "
            today.plusDays(1) -> "Tomorrow · "
            else -> ""
        }
        return "$prefix$first · free"
    }
    val days = java.time.temporal.ChronoUnit.DAYS.between(entry.first, entry.last) + 1
    return "$first – ${Words.shortDate(entry.last)} · $days days free"
}

/** A run of open days: "✓" and the dates, quieter than a heading, with a line down the left. */
@Composable
private fun FreeLine(entry: AgendaEntry.Free, today: LocalDate) {
    val line = MaterialTheme.colorScheme.outline
    Text(
        "✓ " + freeWords(entry, today),
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .drawBehind { drawRect(line, size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)) }
            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
