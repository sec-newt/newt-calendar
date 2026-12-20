package io.github.secnewt.calendar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.secnewt.calendar.data.CalendarStore
import io.github.secnewt.calendar.editor.draftFrom
import io.github.secnewt.calendar.editor.pickCalendar
import io.github.secnewt.calendar.importing.IcsImport
import io.github.secnewt.calendar.importing.IncomingEvent
import io.github.secnewt.ui.NewtButton
import io.github.secnewt.ui.NewtPrimaryButton
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A calendar file with several events: what's in it, which calendar they go in, and one
 * button to add them all. Nothing is added until that button. [onAdded] gets the first
 * event's day, so the month can open there.
 */
@Composable
fun ImportScreen(
    store: CalendarStore,
    file: IcsImport,
    colors: Map<Long, Int>,
    now: LocalDateTime,
    defaultCalendarId: Long?,
    onBack: () -> Unit,
    onAdded: (LocalDate) -> Unit,
) {
    val calendars = remember { store.calendars().filter { it.writable } }
    var calendarId by rememberSaveable { mutableStateOf(pickCalendar(calendars, defaultCalendarId)?.id) }
    var adding by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf(file.problem) }
    val scope = rememberCoroutineScope()
    val events = file.events
    val count = Words.events(events.size)

    fun add() {
        val target = calendarId ?: return
        if (adding) return
        adding = true
        scope.launch {
            val drafts = events.mapNotNull { draftFrom(it, calendars, now, target) }
            val saved = withContext(Dispatchers.IO) {
                runCatching { drafts.forEach { store.save(it) } }
            }
            adding = false
            if (saved.isSuccess) {
                onAdded(drafts.minOfOrNull { it.start }?.toLocalDate() ?: now.toLocalDate())
            } else {
                problem = "Couldn't add the events. Some of them may have been added; check the calendar."
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Cancel, don't add", onBack)
            Text("Add from file", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            problem?.let { Text("⚠ $it", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error) }
            if (events.isEmpty()) {
                NewtButton("Back to the calendar", onBack, Modifier.fillMaxWidth())
                return@Column
            }
            if (calendarId == null) {
                Text("None of your calendars can take new events. Add one in DAVx⁵ first.", style = MaterialTheme.typography.titleLarge)
                return@Column
            }
            Text("This file has $count.", style = MaterialTheme.typography.titleLarge)

            FieldLabel("Calendar")
            CalendarField(calendars, calendarId!!, colors) { calendarId = it }

            NewtPrimaryButton(if (adding) "Adding…" else "Add $count", ::add, Modifier.fillMaxWidth())

            FieldLabel("In the file")
            for (e in events) ImportRow(e)
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** One event from the file: its title, then when (and where). */
@Composable
private fun ImportRow(e: IncomingEvent) {
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(e.title.ifBlank { "(No title)" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(whenWords(e), style = MaterialTheme.typography.bodyLarge)
        if (e.location.isNotBlank()) Text(e.location, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun whenWords(e: IncomingEvent): String {
    val start = e.start ?: return ""
    val end = e.end ?: start
    val repeats = if (e.rrule != null) ", repeats" else ""
    return if (e.allDay) {
        val last = end.toLocalDate().minusDays(1)
        if (last <= start.toLocalDate()) "${Words.shortDate(start.toLocalDate())}, all day$repeats"
        else "${Words.shortDate(start.toLocalDate())} to ${Words.shortDate(last)}, all day$repeats"
    } else if (end.toLocalDate() == start.toLocalDate()) {
        "${Words.shortDate(start.toLocalDate())}, ${Words.time(start)} to ${Words.time(end)}$repeats"
    } else {
        "${Words.shortDate(start.toLocalDate())} ${Words.time(start)} to ${Words.shortDate(end.toLocalDate())} ${Words.time(end)}$repeats"
    }
}
