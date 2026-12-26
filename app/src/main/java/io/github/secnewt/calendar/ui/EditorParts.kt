package io.github.secnewt.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.secnewt.calendar.data.CalendarInfo
import io.github.secnewt.ui.NewtButton
import io.github.secnewt.ui.newtGradient
import io.github.secnewt.ui.onNewtGradient
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** A field's name, above it. */
@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier.semantics { heading() },
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.primary,
)

/**
 * A chip that is on or off. Filled with the Newt gradient when on. [spoken] is what TalkBack
 * says (a full weekday name where the chip shows "Wed"). With [single], it acts as one of a
 * group of choices instead of a check box.
 */
@Composable
fun ChoiceChip(
    text: String,
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    spoken: String = text,
    single: Boolean = false,
) {
    val shape = RoundedCornerShape(12.dp)
    val color = if (on) onNewtGradient() else MaterialTheme.colorScheme.onSurface
    val action = if (single) {
        Modifier.selectable(selected = on, role = Role.RadioButton, onClick = onClick)
    } else {
        Modifier.toggleable(value = on, role = Role.Checkbox, onValueChange = { onClick() })
    }
    Box(
        modifier
            .heightIn(min = 52.dp)
            .widthIn(min = 52.dp)
            .clip(shape)
            .then(if (on) Modifier.background(newtGradient()) else Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, shape))
            .then(action)
            .semantics { contentDescription = spoken }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, Modifier.clearAndSetSemantics { }, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

/** "−  Every 5 weeks  +": a number changed one step at a time with big buttons. */
@Composable
fun Stepper(
    text: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    what: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NewtButton("−", { if (value > range.first) onChange(value - 1) }, Modifier.semantics { contentDescription = "Fewer $what" })
        Text(
            text,
            Modifier.weight(1f).semantics { stateDescription = text },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        NewtButton("+", { if (value < range.last) onChange(value + 1) }, Modifier.semantics { contentDescription = "More $what" })
    }
}

/**
 * The event's calendar on one row, "● Medical ▾". Tapping it opens the list of calendars that
 * can take the event; picking one closes it.
 */
@Composable
fun CalendarField(calendars: List<CalendarInfo>, selected: Long, colors: Map<Long, Int>, onSelect: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val chosen = calendars.firstOrNull { it.id == selected }
    val name = chosen?.name ?: "Pick a calendar"
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = { open = true })
            .clearAndSetSemantics {
                contentDescription = "Calendar, $name"
                role = Role.Button
                onClick(label = "Change calendar") {
                    open = true
                    true
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (chosen != null) CalendarDot(colors[chosen.id] ?: FALLBACK_COLOR, MaterialTheme.colorScheme.surfaceContainerHigh, size = 20.dp)
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(32.dp))
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Calendar", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Box(Modifier.verticalScroll(rememberScrollState())) {
                    CalendarPicker(calendars, selected, colors) {
                        onSelect(it)
                        open = false
                    }
                }
            },
            confirmButton = {},
            dismissButton = { NewtButton("Cancel", { open = false }) },
        )
    }
}

/** The calendars that can take a new event, each with its color dot and name. */
@Composable
fun CalendarPicker(calendars: List<CalendarInfo>, selected: Long, colors: Map<Long, Int>, onSelect: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (c in calendars) {
            val chosen = c.id == selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .then(
                        if (chosen) {
                            Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                        } else {
                            Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        },
                    )
                    .selectable(selected = chosen, role = Role.RadioButton, onClick = { onSelect(c.id) })
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CalendarDot(colors[c.id] ?: FALLBACK_COLOR, MaterialTheme.colorScheme.surfaceContainerHigh, size = 20.dp)
                Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
                if (chosen) Text("✓", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** A button showing a date; tapping it opens a calendar to pick another. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateButton(date: LocalDate, what: String, onPick: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    NewtButton(Words.shortDate(date), { open = true }, modifier.semantics { contentDescription = "$what, ${Words.longDate(date)}" })
    if (open) {
        // The picker works in UTC midnights.
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                NewtButton("OK", {
                    state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                })
            },
            dismissButton = { NewtButton("Cancel", { open = false }) },
        ) { DatePicker(state) }
    }
}

/** A button showing a 24-hour time; tapping it opens big boxes to type the hour and minute. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeButton(time: LocalTime, what: String, onPick: (LocalTime) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val shown = "%02d:%02d".format(time.hour, time.minute)
    NewtButton(shown, { open = true }, modifier.semantics { contentDescription = "$what, $shown" })
    if (open) {
        val state = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(what, style = MaterialTheme.typography.headlineSmall) },
            text = { TimeInput(state) },
            confirmButton = {
                NewtButton("OK", {
                    onPick(LocalTime.of(state.hour, state.minute))
                    open = false
                })
            },
            dismissButton = { NewtButton("Cancel", { open = false }) },
        )
    }
}

/** A row that switches something on or off, with its words, like "All day". */
@Composable
fun SwitchRow(text: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        androidx.compose.material3.Switch(checked = on, onCheckedChange = null)
    }
}
