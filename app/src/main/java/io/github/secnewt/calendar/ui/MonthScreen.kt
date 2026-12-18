package io.github.secnewt.calendar.ui

import androidx.compose.ui.draw.drawBehind
import io.github.secnewt.ui.newtGradient
import io.github.secnewt.ui.onNewtGradient
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.secnewt.calendar.data.CalendarInfo
import io.github.secnewt.calendar.data.CalendarStore
import io.github.secnewt.calendar.data.Occurrence
import io.github.secnewt.calendar.month.GridDay
import io.github.secnewt.calendar.month.daysCovered
import io.github.secnewt.calendar.month.eventsOn
import io.github.secnewt.calendar.month.monthGrid
import io.github.secnewt.calendar.month.nextUp
import io.github.secnewt.ui.NewtButton
import io.github.secnewt.ui.neonOutline
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs

/** The day number's size as it shows on screen, in sp, after the cap (for tests). */
val DayNumberSize = SemanticsPropertyKey<Float>("DayNumberSize")
private var SemanticsPropertyReceiver.dayNumberSize by DayNumberSize

/** Day numbers are 21sp and may grow to 1.3× with the phone's text size, never more,
 *  so the grid always fits 7 columns across a phone. Everything else grows freely. */
private const val DAY_NUMBER_SP = 21f
private const val DAY_NUMBER_MAX_GROWTH = 1.3f
private const val NEXT_UP_DAYS = 90L

/**
 * The opening screen: Next Up, the month grid with one dot per event, and the chosen day's
 * events below it. [colors] maps calendar id to the color to show.
 */
@Composable
fun MonthScreen(
    store: CalendarStore,
    colors: Map<Long, Int>,
    today: LocalDate,
    now: Long,
    onOpenEvent: (Occurrence) -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
    initialSelected: LocalDate = today,
    onSelectDay: (LocalDate) -> Unit = {},
) {
    var month by rememberSaveable { mutableStateOf(YearMonth.from(initialSelected)) }
    var selected by rememberSaveable { mutableStateOf(initialSelected) }
    var changes by remember { mutableIntStateOf(0) }

    DisposableEffect(store) {
        val watch = store.observe { changes++ }
        onDispose { watch.close() }
    }

    val calendars = remember(store, changes) { store.calendars() }
    if (calendars.isEmpty()) {
        NoCalendarsMessage()
        return
    }
    val byId = remember(calendars) { calendars.associateBy { it.id } }

    // The grid's six weeks, plus Next Up's window: small queries, read when the month or data changes.
    val gridStart = month.atDay(1).minusDays(7)
    val gridEnd = month.atEndOfMonth().plusDays(15)
    val gridOcc = remember(month, changes) {
        store.occurrences(gridStart.atStartOfDay(zone).toInstant().toEpochMilli(), gridEnd.atStartOfDay(zone).toInstant().toEpochMilli())
    }
    val upcoming = remember(now / 60_000, changes) {
        store.occurrences(now, now + Duration.ofDays(NEXT_UP_DAYS).toMillis())
    }
    val grid = remember(gridOcc, month, today) { monthGrid(month, today, gridOcc, zone) }

    fun select(d: LocalDate) {
        selected = d
        onSelectDay(d)
    }

    fun goTo(m: YearMonth) {
        month = m
        select(if (YearMonth.from(today) == m) today else m.atDay(1))
    }

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NextUpCard(nextUp(now, upcoming), today, now, zone)
        MonthHeader(month, onPrevious = { goTo(month.minusMonths(1)) }, onNext = { goTo(month.plusMonths(1)) })
        WeekdayRow()
        MonthGrid(
            grid = grid,
            selected = selected,
            colors = colors,
            onSelect = { select(it) },
            onSwipe = { forward -> goTo(if (forward) month.plusMonths(1) else month.minusMonths(1)) },
        )
        DayPanel(
            date = selected,
            events = eventsOn(selected, gridOcc, zone),
            calendars = byId,
            colors = colors,
            zone = zone,
            onOpenEvent = onOpenEvent,
        )
        Spacer(Modifier.height(FAB_CLEARANCE))
    }
}

@Composable
private fun NextUpCard(next: Pair<Occurrence, Occurrence?>?, today: LocalDate, now: Long, zone: ZoneId) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(accent, size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height)) }
            .padding(start = 14.dp, top = 4.dp, bottom = 4.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("NEXT UP", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        if (next == null) {
            Text("Nothing in the next $NEXT_UP_DAYS days", style = MaterialTheme.typography.titleLarge)
            return@Column
        }
        val (first, second) = next
        Text(
            "${Words.time(first.begin, zone)} · ${first.title}",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        val then = second?.let { " · then ${it.title} ${whenShort(it.begin, today, zone)}" }.orEmpty()
        Text(whenLong(first.begin, today, now, zone) + then, style = MaterialTheme.typography.titleMedium)
    }
}

/** "Today, in 2 h", "Today, in 45 min", "Tomorrow", "Fri 18 Dec". */
internal fun whenLong(begin: Long, today: LocalDate, now: Long, zone: ZoneId): String {
    val date = Instant.ofEpochMilli(begin).atZone(zone).toLocalDate()
    return when (date) {
        today -> {
            val minutes = (begin - now) / 60_000
            val h = minutes / 60
            val m = minutes % 60
            "Today, in " + when {
                h == 0L -> "$m min"
                m == 0L -> "$h h"
                else -> "$h h $m min"
            }
        }
        today.plusDays(1) -> "Tomorrow"
        else -> Words.shortDate(date)
    }
}

/** "15:00" today, "Fri 09:15" this week, "Fri 8 Jan 09:15" later. */
internal fun whenShort(begin: Long, today: LocalDate, zone: ZoneId): String {
    val date = Instant.ofEpochMilli(begin).atZone(zone).toLocalDate()
    val time = Words.time(begin, zone)
    return when {
        date == today -> time
        date < today.plusDays(7) -> "${Words.shortDay(date.dayOfWeek)} $time"
        else -> "${Words.shortDate(date)} $time"
    }
}

@Composable
private fun MonthHeader(month: YearMonth, onPrevious: () -> Unit, onNext: () -> Unit) {
    val previous = month.minusMonths(1).atDay(1)
    val next = month.plusMonths(1).atDay(1)
    val big = largeText()
    // Big text: "Dec 2026", so the title and both arrows still share one line.
    val name = if (big) Words.shortMonth(month.atDay(1)) else Words.month(month.atDay(1))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "$name ${month.year}",
            Modifier
                .weight(1f)
                .padding(start = 4.dp)
                .semantics {
                    heading()
                    contentDescription = "${Words.month(month.atDay(1))} ${month.year}"
                },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
        RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month, ${Words.month(previous)}", onPrevious)
        RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month, ${Words.month(next)}", onNext)
    }
}

/** True when the phone's text size is big enough that side-by-side layouts get squeezed. */
@Composable
internal fun largeText(): Boolean = LocalDensity.current.fontScale > 1.3f

private val SUNDAY_FIRST = listOf(DayOfWeek.SUNDAY) + DayOfWeek.entries.filter { it != DayOfWeek.SUNDAY }

@Composable
private fun WeekdayRow() {
    // One letter each on screen; the full name for TalkBack, so "S" and "S" don't read the same.
    Row(Modifier.fillMaxWidth()) {
        for (d in SUNDAY_FIRST) {
            Text(
                Words.day(d).take(1),
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = Words.day(d) },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MonthGrid(
    grid: List<GridDay>,
    selected: LocalDate,
    colors: Map<Long, Int>,
    onSelect: (LocalDate) -> Unit,
    onSwipe: (forward: Boolean) -> Unit,
) {
    val swipeDistance = with(LocalDensity.current) { 80.dp.toPx() }
    val fontScale = LocalDensity.current.fontScale
    // What the number should measure on screen, then turned back into sp for this font scale.
    val shownSp = DAY_NUMBER_SP * fontScale.coerceAtMost(DAY_NUMBER_MAX_GROWTH)
    val numberSize = (shownSp / fontScale).sp
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("month-grid")
            .pointerInput(Unit) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (abs(dragged) > swipeDistance) onSwipe(dragged < 0) },
                    onHorizontalDrag = { _, amount -> dragged += amount },
                )
            },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for (week in grid.chunked(7)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (day in week) {
                    DayCell(day, day.date == selected, colors, numberSize, shownSp, Modifier.weight(1f)) { onSelect(day.date) }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: GridDay,
    isSelected: Boolean,
    colors: Map<Long, Int>,
    numberSize: androidx.compose.ui.unit.TextUnit,
    shownSp: Float,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val textColor = when {
        day.isToday -> onNewtGradient()
        day.inMonth -> scheme.onSurface
        else -> scheme.onSurfaceVariant
    }
    val count = day.dots.size + if (day.more) 1 else 0
    val description = buildString {
        append(Words.longDate(day.date))
        if (day.isToday) append(", today")
        append(", ")
        append(if (day.more) "more than ${day.dots.size} events" else Words.events(count))
    }
    // Today is a filled circle; the picked day gets a ring. No box around the other days.
    val circle = (shownSp * 1.65f).dp
    val gap = 4.dp
    Column(
        modifier
            .heightIn(min = 50.dp)
            .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
            .clearAndSetSemantics { contentDescription = description }
            .padding(top = 2.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            Modifier
                .size(circle + gap * 2)
                .then(if (isSelected) Modifier.border(2.5.dp, scheme.onSurface, CircleShape) else Modifier)
                .padding(gap)
                .then(if (day.isToday) Modifier.background(newtGradient(), CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.date.dayOfMonth.toString(),
                Modifier.semantics { dayNumberSize = shownSp },
                fontSize = numberSize,
                lineHeight = numberSize * 1.1f,
                fontWeight = if (day.inMonth) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                softWrap = false,
            )
        }
        Dots(day, colors, scheme.background, scheme.onSurface, numberSize)
    }
}

/** Up to 4 dots, 2 by 2, and a "+" when there are more. */
@Composable
private fun Dots(day: GridDay, colors: Map<Long, Int>, on: Color, textColor: Color, plusSize: androidx.compose.ui.unit.TextUnit) {
    if (day.dots.isEmpty()) {
        Spacer(Modifier.height(12.dp))
        return
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (pair in day.dots.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (cal in pair) CalendarDot(colors[cal] ?: FALLBACK_DOT, on)
            }
        }
        if (day.more) {
            Text("+", fontSize = plusSize * 0.8f, lineHeight = plusSize * 0.8f, fontWeight = FontWeight.Black, color = textColor)
        }
    }
}

private const val FALLBACK_DOT = 0xFF85ABF8.toInt()

@Composable
private fun DayPanel(
    date: LocalDate,
    events: List<Occurrence>,
    calendars: Map<Long, CalendarInfo>,
    colors: Map<Long, Int>,
    zone: ZoneId,
    onOpenEvent: (Occurrence) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val heading = if (events.isEmpty()) Words.shortDate(date) else "${Words.shortDate(date)} · ${Words.events(events.size)}"
        Text(
            heading,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        if (events.isEmpty()) {
            Text("✓ Free all day", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 8.dp))
        }
        for (o in events) EventRow(o, date, calendars[o.calendarId], colors[o.calendarId] ?: FALLBACK_DOT, zone) { onOpenEvent(o) }
    }
}

/** "09:15  Dentist  [Medical]": 24h time (or "All day"), title, and the calendar's name. */
@Composable
internal fun EventRow(o: Occurrence, date: LocalDate, calendar: CalendarInfo?, color: Int, zone: ZoneId, onClick: () -> Unit) {
    val time = when {
        o.allDay -> "All day"
        daysCovered(o, zone).start < date -> "Cont."
        else -> Words.time(o.begin, zone)
    }
    val calendarName = calendar?.name ?: "Calendar"
    val timeText = @Composable { modifier: Modifier ->
        Text(
            time,
            modifier,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.tertiary,
        )
    }
    val rowModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(8.dp))
        .clickable(onClickLabel = "Open event", onClick = onClick)
        // The date first, so a weekly event's rows in the Agenda never read out the same.
        .semantics(mergeDescendants = true) { contentDescription = Words.longDate(date) }
        .padding(horizontal = 10.dp, vertical = 8.dp)
    if (largeText()) {
        // Big text: time and calendar on one line, the title on its own line below.
        Column(rowModifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                timeText(Modifier.weight(1f))
                CalendarTag(calendarName, color, Modifier.semantics { contentDescription = "$calendarName calendar" })
            }
            Text(o.title, style = MaterialTheme.typography.titleMedium)
        }
    } else {
        Row(rowModifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            timeText(Modifier.widthIn(min = 60.dp))
            Text(o.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            CalendarTag(calendarName, color, Modifier.semantics { contentDescription = "$calendarName calendar" })
        }
    }
}

/** Shown when the phone has no calendars: the sync app hasn't been set up yet. */
@Composable
fun NoCalendarsMessage() {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("No calendars yet", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Add one in DAVx⁵ (or another sync app), and it shows up here.",
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
