package io.github.secnewt.calendar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.secnewt.calendar.data.CalendarStore
import io.github.secnewt.calendar.data.EventDraft
import io.github.secnewt.calendar.data.SeriesScope
import io.github.secnewt.calendar.repeat.ParsedRule
import io.github.secnewt.calendar.repeat.datesWithYears
import io.github.secnewt.calendar.repeat.describe
import io.github.secnewt.calendar.repeat.occurrences
import io.github.secnewt.calendar.repeat.parseRrule
import io.github.secnewt.ui.NewtPrimaryButton
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * One event: a top bar with ← and the ⋮ menu (Duplicate, Delete), then the title and one row
 * per detail, each led by a small icon in place of a heading. TalkBack reads each row whole,
 * "Where, Main St clinic". The floating Edit button is there only when the calendar can be
 * written to. [occurrenceBegin] picks which date of a repeating event is showing.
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
    onDuplicate: (EventDraft, Long?) -> Unit = { _, _ -> },
) {
    var changes by remember { mutableIntStateOf(0) }
    DisposableEffect(store) {
        val watch = store.observe { changes++ }
        onDispose { watch.close() }
    }
    val event = remember(eventId, changes) { store.event(eventId) }
    val calendars = remember(changes) { store.calendars() }
    val calendar = event?.let { e -> calendars.firstOrNull { it.id == e.calendarId } }
    val writable = calendar?.writable == true
    val canDuplicate = calendars.any { it.writable }
    var asking by remember { mutableStateOf<DetailsAsk?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Top bar: stays put while the details scroll.
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                Spacer(Modifier.weight(1f))
                if (event != null && (writable || canDuplicate)) {
                    MoreMenu(
                        "More actions for ${event.title.ifBlank { "this event" }}",
                        buildList {
                            if (canDuplicate) add(MoreAction("Duplicate", null) { onDuplicate(event, occurrenceBegin) })
                            if (writable) {
                                add(
                                    MoreAction("Delete", Icons.Filled.Delete) {
                                        asking = if (event.rrule != null && occurrenceBegin != null) DetailsAsk.DELETE_SCOPE else DetailsAsk.DELETE
                                    },
                                )
                            }
                        },
                    )
                }
            }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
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
                Detail(Icons.Filled.DateRange, "When", timeRange(start, end, event.allDay, zone))
                DetailRow("Calendar", { CalendarDot(colors[event.calendarId] ?: FALLBACK_COLOR, MaterialTheme.colorScheme.background, size = 20.dp) }) {
                    Text(calendar?.name ?: "Unknown calendar", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                if (event.location.isNotBlank()) Detail(Icons.Filled.Place, "Where", event.location)
                event.rrule?.let { Detail(Icons.Filled.Refresh, "Repeats", repeatWords(it, event, zone, today)) }
                Detail(
                    Icons.Filled.Notifications,
                    "Reminders",
                    if (event.reminderMinutes.isEmpty()) "None" else event.reminderMinutes.sorted().joinToString("\n") { reminderWords(it) },
                )
                if (event.notes.isNotBlank()) Detail(Icons.AutoMirrored.Filled.List, "Notes", event.notes)
                if (!writable) {
                    Text("This calendar can't be changed from this phone.", style = MaterialTheme.typography.titleMedium)
                }
                // Room for the last row to scroll clear of the Edit button.
                // The Edit button grows with the text size, so the room under the list does too.
                Spacer(Modifier.height(FAB_CLEARANCE * maxOf(1f, LocalDensity.current.fontScale)))
            }
        }
        if (event != null && writable) {
            NewtPrimaryButton(
                "Edit",
                { onEdit(event, occurrenceBegin) },
                Modifier.align(Alignment.BottomEnd).padding(16.dp),
                icon = Icons.Filled.Edit,
                large = true,
            )
        }
    }

    if (event != null) {
        val dateWords = Words.shortDate(Instant.ofEpochMilli(shownTimes(event, occurrenceBegin, zone).first).atZone(if (event.allDay) ZoneOffset.UTC else zone).toLocalDate())
        when (asking) {
            DetailsAsk.DELETE_SCOPE -> SeriesScopeDialog(dateWords, deleting = true, onPick = { scope ->
                store.delete(event.id!!, scope, occurrenceBegin)
                asking = null
                onBack()
            }, onCancel = { asking = null })
            DetailsAsk.DELETE -> ConfirmDeleteDialog(event.title, onDelete = {
                store.delete(event.id!!, SeriesScope.ALL, null)
                asking = null
                onBack()
            }, onCancel = { asking = null }, repeats = event.rrule != null)
            null -> Unit
        }
    }
}

private enum class DetailsAsk { DELETE_SCOPE, DELETE }

/** One detail: a small icon that TalkBack calls [label], then the words. */
@Composable
private fun Detail(icon: ImageVector, label: String, text: String) =
    DetailRow(label, { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp)) }) {
        Text(text, style = MaterialTheme.typography.titleLarge)
    }

/**
 * An icon column and the detail beside it, read by TalkBack as one item: "[label], words".
 * The label rides on the icon box so the words read after it.
 */
@Composable
private fun DetailRow(label: String, icon: @Composable () -> Unit, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Top) {
        Box(Modifier.width(44.dp).padding(top = 2.dp).semantics { contentDescription = label }, contentAlignment = Alignment.TopStart) { icon() }
        Box(Modifier.weight(1f)) { content() }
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
            parsed.rule.describe() + if (next.isEmpty()) "\nNo more dates" else keepDatesWhole("\nNext: " + datesWithYears(next, today))
        }
    }

/** "At the start", "15 min before", "1 h before", "1 h 30 min before", "2 days before". */
internal fun reminderWords(minutes: Int): String = when {
    minutes <= 0 -> "At the start"
    minutes % 1440 == 0 -> (minutes / 1440).let { if (it == 1) "1 day before" else "$it days before" }
    minutes < 60 -> "$minutes min before"
    minutes % 60 == 0 -> "${minutes / 60} h before"
    else -> "${minutes / 60} h ${minutes % 60} min before"
}
