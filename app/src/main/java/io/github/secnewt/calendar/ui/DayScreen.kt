package io.github.secnewt.calendar.ui

import androidx.compose.ui.Alignment
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import io.github.secnewt.calendar.data.Occurrence
import io.github.secnewt.calendar.month.eventsOn
import io.github.secnewt.ui.NewtButton
import java.time.LocalDate
import java.time.ZoneId

/** One day's events as a list. ‹ › or a sideways swipe go to the day before and after. */
@Composable
fun DayScreen(
    store: CalendarStore,
    colors: Map<Long, Int>,
    date: LocalDate,
    today: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    onOpenEvent: (Occurrence) -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
    menu: @Composable () -> Unit = {},
) {
    var changes by remember { mutableIntStateOf(0) }
    DisposableEffect(store) {
        val watch = store.observe { changes++ }
        onDispose { watch.close() }
    }
    val calendars = remember(store, changes) { store.calendars().associateBy { it.id } }
    val before = date.minusDays(1)
    val after = date.plusDays(1)

    val turn = { forward: Boolean -> onDateChange(if (forward) after else before) }
    Column(
        Modifier.verticalScroll(rememberScrollState()).swipeToTurn(turn).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val title = when (date) {
            today -> "Today · ${Words.longDate(date)}"
            today.plusDays(1) -> "Tomorrow · ${Words.longDate(date)}"
            else -> Words.longDate(date)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            menu()
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Day before, ${Words.longDate(before)}", { turn(false) })
            RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Day after, ${Words.longDate(after)}", { turn(true) })
            if (date != today) {
                NewtButton("Today", { onDateChange(today) })
            }
        }
        // The day's events slide sideways when the day changes, like turning a page.
        AnimatedContent(
            targetState = date,
            transitionSpec = {
                val forward = targetState > initialState
                (slideInHorizontally { if (forward) it else -it } togetherWith slideOutHorizontally { if (forward) -it else it })
                    .using(SizeTransform(clip = true))
            },
            label = "day",
        ) { shown ->
            val events = remember(shown, changes) {
                val from = shown.atStartOfDay(zone).toInstant().toEpochMilli()
                val to = shown.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                // A day either side catches all-day events, which sit at midnight UTC.
                eventsOn(shown, store.occurrences(from - DAY_MILLIS, to + DAY_MILLIS), zone)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (events.isEmpty()) {
                    Text("✓ Free all day", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
                } else {
                    Text(Words.events(events.size).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
                }
                for (o in events) {
                    EventRow(o, shown, calendars[o.calendarId], colors[o.calendarId] ?: FALLBACK_COLOR, zone) { onOpenEvent(o) }
                }
            }
        }
        Spacer(Modifier.height(FAB_CLEARANCE))
    }
}

private const val DAY_MILLIS = 86_400_000L
