package io.github.secnewt.calendar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.secnewt.calendar.data.CalendarStore
import io.github.secnewt.calendar.data.EventDraft
import io.github.secnewt.calendar.repeat.ParsedRule
import io.github.secnewt.calendar.repeat.datesWithYears
import io.github.secnewt.calendar.repeat.describe
import io.github.secnewt.calendar.repeat.occurrences
import io.github.secnewt.calendar.repeat.parseRrule
import io.github.secnewt.ui.NewtButton
import io.github.secnewt.ui.NewtPrimaryButton
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * One event: title, when, calendar, place, notes, repeat and reminders. The Edit button is
 * there only when the calendar can be written to. [occurrenceBegin] picks which date of a
 * repeating event is showing.
 */
@Composable
fun EventDetailsScreen(
    store: CalendarStore,
    colors: Map<Long, Int>,
    eventId: Long,
    occurrenceBegin: Long?,
    today: LocalDate,
    onBack: () -> Unit,
    onEdit: (EventDraft, Long?) -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    var changes by remember { mutableIntStateOf(0) }
    DisposableEffect(store) {
        val watch = store.observe { changes++ }
        onDispose { watch.close() }
    }
    val event = remember(eventId, changes) { store.event(eventId) }
    val calendar = remember(event, changes) { event?.let { e -> store.calendars().firstOrNull { it.id == e.calendarId } } }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        NewtButton("‹ Back", onBack, Modifier.semantics { contentDescription = "Back" })
        if (event == null) {
            Text("This event no longer exists.", style = MaterialTheme.typography.titleLarge)
            return@Column
        }
        Text(
            event.title.ifBlank { "(No title)" },
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        val (start, end) = shownTimes(event, occurrenceBegin, zone)
        Detail("When", timeRange(start, end, event.allDay, zone))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label("Calendar")
            CalendarTag(calendar?.name ?: "Unknown calendar", colors[event.calendarId] ?: FALLBACK_COLOR)
        }
        if (event.location.isNotBlank()) Detail("Where", event.location)
        event.rrule?.let { Detail("Repeats", repeatWords(it, event, zone, today)) }
        Detail("Reminders", if (event.reminderMinutes.isEmpty()) "None" else event.reminderMinutes.sorted().joinToString("\n") { reminderWords(it) })
        if (event.notes.isNotBlank()) Detail("Notes", event.notes)
        if (calendar?.writable == true) {
            NewtPrimaryButton("Edit", { onEdit(event, occurrenceBegin) }, Modifier.fillMaxWidth(), icon = Icons.Filled.Edit, large = true)
        } else {
            Text("This calendar can't be changed from this phone.", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Label(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

@Composable
private fun Detail(label: String, text: String) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Label(label)
        Text(text, style = MaterialTheme.typography.titleLarge)
    }
}

/** The occurrence's own start and end in millis; the series' first date when none was given. */
internal fun shownTimes(event: EventDraft, occurrenceBegin: Long?, zone: ZoneId): Pair<Long, Long> {
    val z = if (event.allDay) ZoneOffset.UTC else zone
    val start = event.start.atZone(z).toInstant().toEpochMilli()
    val length = event.end.atZone(z).toInstant().toEpochMilli() - start
    val begin = occurrenceBegin ?: start
    return begin to begin + length
}

/** "Fri 18 Dec, 09:15 – 10:00", "Fri 25 Dec, all day", "Fri 4 Dec 17:00 – Sun 6 Dec 12:00". */
internal fun timeRange(start: Long, end: Long, allDay: Boolean, zone: ZoneId): String {
    if (allDay) {
        val first = Instant.ofEpochMilli(start).atZone(ZoneOffset.UTC).toLocalDate()
        val last = maxOf(first, Instant.ofEpochMilli(end).atZone(ZoneOffset.UTC).toLocalDate().minusDays(1))
        return if (first == last) "${Words.shortDate(first)}, all day" else "${Words.shortDate(first)} – ${Words.shortDate(last)}, all day"
    }
    val a = Instant.ofEpochMilli(start).atZone(zone)
    val b = Instant.ofEpochMilli(end).atZone(zone)
    return if (a.toLocalDate() == b.toLocalDate() || (b.toLocalTime().toSecondOfDay() == 0 && b.toLocalDate() == a.toLocalDate().plusDays(1))) {
        "${Words.shortDate(a.toLocalDate())}, ${Words.time(start, zone)} – ${Words.time(end, zone)}"
    } else {
        "${Words.shortDate(a.toLocalDate())} ${Words.time(start, zone)} – ${Words.shortDate(b.toLocalDate())} ${Words.time(end, zone)}"
    }
}

/** The repeat in words, plus its next dates; a rule from another app the builder can't show is named as such. */
internal fun repeatWords(raw: String, event: EventDraft, zone: ZoneId, today: LocalDate): String =
    when (val parsed = parseRrule(raw, if (event.allDay) ZoneOffset.UTC else zone)) {
        is ParsedRule.Custom -> "Custom rule made in another app"
        is ParsedRule.Known -> {
            val next = parsed.rule.occurrences(event.start, zone, today, 5).map { it.toLocalDate() }
            // No-break spaces inside each date, so "29 Sep" never splits across two lines.
            val dates = datesWithYears(next, today).replace(' ', NBSP).replace(",$NBSP", ", ")
            parsed.rule.describe() + if (next.isEmpty()) "\nNo more dates" else "\nNext: $dates"
        }
    }

private const val NBSP = '\u00A0'

/** "At the start", "15 min before", "1 h before", "1 h 30 min before", "2 days before". */
internal fun reminderWords(minutes: Int): String = when {
    minutes <= 0 -> "At the start"
    minutes % 1440 == 0 -> (minutes / 1440).let { if (it == 1) "1 day before" else "$it days before" }
    minutes < 60 -> "$minutes min before"
    minutes % 60 == 0 -> "${minutes / 60} h before"
    else -> "${minutes / 60} h ${minutes % 60} min before"
}
