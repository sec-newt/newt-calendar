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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.secnewt.calendar.data.CalendarStore
import io.github.secnewt.calendar.data.EventDraft
import io.github.secnewt.calendar.data.SeriesScope
import io.github.secnewt.calendar.editor.REMINDER_CHOICES
import io.github.secnewt.calendar.editor.applyScope
import io.github.secnewt.calendar.editor.draftFrom
import io.github.secnewt.calendar.editor.newDraft
import io.github.secnewt.calendar.importing.IncomingEvent
import io.github.secnewt.calendar.repeat.ParsedRule
import io.github.secnewt.calendar.repeat.parseRrule
import io.github.secnewt.calendar.repeat.toRrule
import io.github.secnewt.ui.NewtButton
import io.github.secnewt.ui.NewtPickList
import io.github.secnewt.ui.NewtPrimaryButton
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Adds or changes an event. With [eventId] null it starts a new one on [initialDate].
 * For one date of a repeating event ([occurrenceBegin]), it shows that date's times and asks
 * which dates a change applies to; "Skip this date" removes just that one. With [duplicate],
 * it starts a new event filled in from [eventId] (the date opened, for a repeating one).
 * With [prefill], a new event starts from what another app or a calendar file sent. New
 * events go in [defaultCalendarId] when it can take them.
 */
@Composable
fun EditorScreen(
    store: CalendarStore,
    eventId: Long?,
    occurrenceBegin: Long?,
    initialDate: LocalDate?,
    onDone: () -> Unit,
    colors: Map<Long, Int> = emptyMap(),
    zone: ZoneId = ZoneId.systemDefault(),
    now: LocalDateTime = LocalDateTime.now(zone),
    duplicate: Boolean = false,
    prefill: IncomingEvent? = null,
    defaultCalendarId: Long? = null,
) {
    val source = remember(eventId) { eventId?.let(store::event) }
    // A copy is a new event: nothing in the editor points back at the one it came from.
    val original = if (duplicate) null else source
    val calendars = remember { store.calendars().filter { it.writable } }
    val repeating = original?.rrule != null && occurrenceBegin != null
    // What the editor starts from: a copy, the opened date of a series, the event itself, or a new one.
    val startDraft = remember(source, prefill) {
        when {
            duplicate && source != null -> copyOf(source, occurrenceBegin, calendars, zone)
            original == null && prefill != null -> draftFrom(prefill, calendars, now, defaultCalendarId)
            original == null -> newDraft(initialDate ?: now.toLocalDate(), calendars, now, defaultCalendarId)
            repeating -> {
                val (b, e) = shownTimes(original, occurrenceBegin, zone)
                val z = if (original.allDay) ZoneOffset.UTC else zone
                original.copy(start = local(b, z), end = local(e, z))
            }
            else -> original
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (startDraft == null) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onDone)
                Text("None of your calendars can take new events. Add one in DAVx⁵ first.", style = MaterialTheme.typography.titleLarge)
            }
            return@Column
        }
        EditorForm(store, original, startDraft, calendars, colors, zone, now.toLocalDate(), repeating, occurrenceBegin, onDone)
    }
}

/**
 * [event] as a new event, in its own calendar or the first one that can take it. One date of
 * a repeating event ([occurrenceBegin]) is copied as a single event on that date; without a
 * date, the whole series is copied as it is.
 */
private fun copyOf(event: EventDraft, occurrenceBegin: Long?, calendars: List<io.github.secnewt.calendar.data.CalendarInfo>, zone: ZoneId): EventDraft? {
    val calendar = calendars.firstOrNull { it.id == event.calendarId } ?: calendars.firstOrNull() ?: return null
    val (b, e) = shownTimes(event, occurrenceBegin, zone)
    val z = if (event.allDay) ZoneOffset.UTC else zone
    val rrule = if (occurrenceBegin != null) null else event.rrule
    return event.copy(id = null, calendarId = calendar.id, start = local(b, z), end = local(e, z), rrule = rrule)
}

private fun local(millis: Long, z: ZoneId): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), z)

@Composable
private fun EditorForm(
    store: CalendarStore,
    original: EventDraft?,
    from: EventDraft,
    calendars: List<io.github.secnewt.calendar.data.CalendarInfo>,
    colors: Map<Long, Int>,
    zone: ZoneId,
    today: LocalDate,
    repeating: Boolean,
    occurrenceBegin: Long?,
    onDone: () -> Unit,
) {
    var title by remember { mutableStateOf(from.title) }
    var location by remember { mutableStateOf(from.location) }
    var notes by remember { mutableStateOf(from.notes) }
    var calendarId by remember { mutableStateOf(from.calendarId) }
    var allDay by remember { mutableStateOf(from.allDay) }
    var start by remember { mutableStateOf(from.start) }
    var end by remember { mutableStateOf(from.end) }
    val firstRepeat = remember { from.rrule?.let { parseRrule(it, if (from.allDay) ZoneOffset.UTC else zone) } }
    var repeat by remember { mutableStateOf(firstRepeat) }
    val reminders = remember { mutableStateListOf<Int>().apply { addAll(from.reminderMinutes.sorted()) } }
    var asking by remember { mutableStateOf<Ask?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }

    val customDates = remember(original) {
        if (original == null || repeat !is ParsedRule.Custom) {
            emptyList()
        } else {
            val from0 = today.atStartOfDay(zone).toInstant().toEpochMilli()
            store.occurrences(from0, from0 + Duration.ofDays(800).toMillis())
                .filter { it.eventId == original.id }.take(5)
                .map { Instant.ofEpochMilli(it.begin).atZone(if (it.allDay) ZoneOffset.UTC else zone).toLocalDate() }
        }
    }

    fun edited(): EventDraft = EventDraft(
        id = original?.id, calendarId = calendarId, title = title.trim(), location = location.trim(), notes = notes.trim(),
        start = start, end = end, allDay = allDay,
        rrule = when (val r = repeat) {
            null -> null
            // A rule is saved exactly as it came (from the calendar, another app or a file) until
            // the repeat controls change it: rebuilding it could move an UNTIL to the end of that day.
            firstRepeat if allDay == from.allDay -> from.rrule
            is ParsedRule.Custom -> r.raw // never rewritten unless replaced
            is ParsedRule.Known -> r.rule.toRrule(if (allDay) ZoneOffset.UTC else zone)
        },
        reminderMinutes = reminders.toList(),
        // The file's zone goes with the file's rule: once the repeat is changed here (its weekdays
        // and end come from the phone's calendar), the whole event moves to the phone's zone.
        timeZone = from.timeZone.takeIf { !allDay && repeat != null && repeat == firstRepeat },
    )

    // Other apps and files can send a repeat rule Android's calendar won't take: say so, don't crash.
    fun trySave(write: () -> Unit): Boolean = try {
        write()
        true
    } catch (_: IllegalArgumentException) {
        problem = "Couldn't save. Android's calendar didn't accept this event; try changing how it repeats."
        false
    }

    fun save() {
        if (!end.isAfter(start)) {
            problem = "The end is before the start. Change one of them."
            return
        }
        if (original != null && repeating) {
            asking = Ask.SAVE_SCOPE
        } else {
            if (trySave { store.save(edited()) }) onDone()
        }
    }

    // Top bar: ← (leave without saving), the title, ⋮ for Skip and Delete, and Save. Stays put while the form scrolls.
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Cancel, don't save", onDone)
        Text(
            if (original == null) "New event" else "Edit event",
            Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        if (original != null) {
            MoreMenu(
                "More actions",
                buildList {
                    if (repeating && occurrenceBegin != null) {
                        add(
                            MoreAction("Skip ${Words.shortDate(from.start.toLocalDate())} only", null) {
                                store.skip(original.id!!, occurrenceBegin)
                                onDone()
                            },
                        )
                    }
                    add(MoreAction("Delete event", Icons.Filled.Delete) { asking = if (repeating) Ask.DELETE_SCOPE else Ask.DELETE })
                },
            )
        }
        NewtPrimaryButton("Save", ::save)
    }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        problem?.let { Text("⚠ $it", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error) }

        FieldLabel("Title")
        BigField(title, { title = it }, "Title", singleLine = true)

        FieldLabel("Calendar")
        CalendarField(calendars, calendarId, colors) { calendarId = it }

        SwitchRow("All day", allDay) { on ->
            allDay = on
            if (on) {
                val first = start.toLocalDate()
                val last = maxOf(first, end.toLocalDate().let { if (end.toLocalTime() == LocalTime.MIDNIGHT && it > first) it.minusDays(1) else it })
                start = first.atStartOfDay()
                end = last.plusDays(1).atStartOfDay()
            } else {
                start = start.toLocalDate().atTime(9, 0)
                end = start.plusHours(1)
            }
        }

        FieldLabel(if (allDay) "First day" else "Starts")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateButton(start.toLocalDate(), if (allDay) "First day" else "Start date", { d ->
                val length = Duration.between(start, end)
                start = d.atTime(start.toLocalTime())
                end = start.plus(length)
            })
            if (!allDay) {
                TimeButton(start.toLocalTime(), "Start time", { t ->
                    val length = Duration.between(start, end)
                    start = start.toLocalDate().atTime(t)
                    end = start.plus(length)
                })
            }
        }
        FieldLabel(if (allDay) "Last day" else "Ends")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val lastDay = if (allDay) end.toLocalDate().minusDays(1) else end.toLocalDate()
            DateButton(lastDay, if (allDay) "Last day" else "End date", { d ->
                end = if (allDay) maxOf(d, start.toLocalDate()).plusDays(1).atStartOfDay() else d.atTime(end.toLocalTime())
            })
            if (!allDay) TimeButton(end.toLocalTime(), "End time", { t -> end = end.toLocalDate().atTime(t) })
        }

        FieldLabel("Where")
        BigField(location, { location = it }, "Where", singleLine = true)

        RepeatBuilder(repeat, start, { repeat = it }, zone, today, customDates)

        FieldLabel("Reminders")
        if (reminders.isEmpty()) Text("None", style = MaterialTheme.typography.titleLarge)
        for (m in reminders.toList()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(reminderWords(m), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                RoundIconButton(Icons.Filled.Delete, "Remove reminder, ${reminderWords(m)}", { reminders.remove(m) })
            }
        }
        NewtButton("Add reminder", { asking = Ask.REMINDER }, Modifier.fillMaxWidth())

        FieldLabel("Notes")
        BigField(notes, { notes = it }, "Notes", singleLine = false)

        // Room to scroll the last field clear of the bottom edge.
        Spacer(Modifier.height(24.dp))
    }

    val dateWords = Words.shortDate(from.start.toLocalDate())
    when (asking) {
        Ask.SAVE_SCOPE -> SeriesScopeDialog(dateWords, deleting = false, onPick = { scope ->
            asking = null
            if (trySave { store.save(applyScope(original!!, edited(), from.start, scope), scope, occurrenceBegin) }) onDone()
        }, onCancel = { asking = null })
        Ask.DELETE_SCOPE -> SeriesScopeDialog(dateWords, deleting = true, onPick = { scope ->
            store.delete(original!!.id!!, scope, occurrenceBegin)
            asking = null
            onDone()
        }, onCancel = { asking = null })
        Ask.DELETE -> ConfirmDeleteDialog(title, onDelete = {
            store.delete(original!!.id!!, SeriesScope.ALL, null)
            asking = null
            onDone()
        }, onCancel = { asking = null }, repeats = original?.rrule != null)
        Ask.REMINDER -> AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text("Remind me", style = MaterialTheme.typography.headlineSmall) },
            text = {
                NewtPickList(REMINDER_CHOICES.filter { it !in reminders }, null, { reminderWords(it) }, { null }, { m ->
                    reminders.add(m)
                    reminders.sort()
                    asking = null
                }, Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = {},
            dismissButton = { NewtButton("Cancel", { asking = null }) },
        )
        null -> Unit
    }
}

private enum class Ask { SAVE_SCOPE, DELETE_SCOPE, DELETE, REMINDER }

/** A text box with large text; [name] is what TalkBack calls it. */
@Composable
private fun BigField(value: String, onChange: (String) -> Unit, name: String, singleLine: Boolean) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = name },
        textStyle = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
    )
}
