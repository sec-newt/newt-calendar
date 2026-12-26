package io.github.secnewt.calendar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.secnewt.calendar.colors.ColorMode
import io.github.secnewt.calendar.colors.resolveColors
import io.github.secnewt.calendar.data.CalendarStore
import io.github.secnewt.calendar.data.EventDraft
import io.github.secnewt.calendar.data.Occurrence
import io.github.secnewt.calendar.importing.BatchSaver
import io.github.secnewt.calendar.nav.Destination
import io.github.secnewt.ui.NewtButton
import io.github.secnewt.ui.newtContainerColor
import java.time.LocalDate
import java.time.ZoneId

/**
 * The whole app under the theme: the permission ask, or the frame with its views and event
 * details on top. MainActivity passes the real store, clock and incoming link ([destination],
 * re-applied whenever [destinationKey] changes); tests pass a fake store and a fixed time.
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
    destination: Destination = Destination.Start,
    destinationKey: Int = 0,
    onColorMode: (ColorMode) -> Unit = {},
    onOverride: (Long, Int?) -> Unit = { _, _ -> },
    startTab: Tab = Tab.MONTH,
    onStartTab: (Tab) -> Unit = {},
    defaultCalendar: Long? = null,
    onDefaultCalendar: (Long) -> Unit = {},
    saver: BatchSaver? = null,
) {
    if (!hasPermission) {
        PermissionScreen(onAskPermission)
        return
    }
    var tab by rememberSaveable { mutableStateOf(startTab) }
    var focus by rememberSaveable { mutableStateOf(today) }
    var monthVersion by rememberSaveable { mutableIntStateOf(0) }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var openBegin by rememberSaveable { mutableStateOf<Long?>(null) }
    // The editor, on top of everything: a new event (no id, a date) or a change (id, and the date opened).
    var editing by rememberSaveable { mutableStateOf(false) }
    var editId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editBegin by rememberSaveable { mutableStateOf<Long?>(null) }
    var editDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var duplicating by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    // What another app or a calendar file sent stays in [destination] (MainActivity keeps it
    // while the phone turns); these say whether it is still on screen.
    var editIncoming by rememberSaveable { mutableStateOf(false) }
    var showingImport by rememberSaveable { mutableStateOf(false) }
    val prefill = if (editIncoming) (destination as? Destination.New)?.event else null
    val importing = if (showingImport) (destination as? Destination.Import)?.file else null
    // Bumped each time the editor opens, so it starts fresh even if it was already open.
    var editSession by rememberSaveable { mutableIntStateOf(0) }
    val ownSaver = rememberCoroutineScope().let { scope -> remember { BatchSaver(scope) } }
    val batch = saver ?: ownSaver

    // Each link is applied once: turning the phone or coming back to the app keeps where you were.
    var appliedKey by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(destinationKey) {
        if (destinationKey == appliedKey) return@LaunchedEffect
        appliedKey = destinationKey
        showingImport = false
        when (destination) {
            Destination.Start -> {
                tab = startTab
                focus = today
                monthVersion++
                openId = null
                settings = false
            }
            is Destination.Month -> {
                tab = Tab.MONTH
                focus = destination.date
                monthVersion++
                openId = null
                settings = false
            }
            is Destination.Event -> {
                settings = false
                openId = destination.id
                openBegin = destination.begin
            }
            is Destination.New -> {
                settings = false
                editId = null
                editBegin = null
                editDate = null
                duplicating = false
                editIncoming = true
                editSession++
                editing = true
            }
            is Destination.Edit -> {
                settings = false
                // Gone or read-only: just the views (closing any editor already open). Otherwise the editor on the whole event.
                editing = false
                val event = store.event(destination.id)
                if (event != null && store.calendars().any { it.id == event.calendarId && it.writable }) {
                    editId = destination.id
                    editBegin = null
                    editDate = null
                    duplicating = false
                    editIncoming = false
                    editSession++
                    editing = true
                }
            }
            is Destination.Import -> {
                settings = false
                editing = false
                showingImport = true
            }
        }
    }

    val palette = themePalette()
    val calendars = remember(store) { store.calendars() }
    val colors = remember(calendars, colorMode, palette, overrides) {
        resolveColors(calendars.associate { it.id to it.color }, colorMode, palette, overrides)
    }

    val onNewEvent = { date: LocalDate ->
        editSession++
        editIncoming = false
        editId = null
        editBegin = null
        editDate = date
        duplicating = false
        editing = true
    }
    val onEdit = { event: EventDraft, begin: Long? ->
        editSession++
        editIncoming = false
        editId = event.id
        editBegin = begin
        editDate = null
        duplicating = false
        editing = true
    }
    val onDuplicate = { event: EventDraft, begin: Long? ->
        editSession++
        editIncoming = false
        editId = event.id
        editBegin = begin
        editDate = null
        duplicating = true
        editing = true
    }

    // A file's events still being added after its screen was left: say how it ended if it failed.
    // (Its own screen, still open, handles its result itself.)
    val done = batch.done
    var addFailed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(done, importing, appliedKey) {
        if (done == null || (importing != null && done.session == appliedKey)) return@LaunchedEffect
        batch.consume()
        if (done.result.isFailure) addFailed = true
    }
    if (addFailed) {
        AlertDialog(
            onDismissRequest = { addFailed = false },
            title = { Text("Couldn't add the events", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    "Some of the events from the file may have been added. Check the calendar before adding the file again.",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            confirmButton = { NewtButton("OK", { addFailed = false }) },
        )
    }

    if (editing) {
        val close = {
            editing = false
            editIncoming = false
            // A deleted event, or one date of a series that became its own event: back to the views.
            // A copy leaves the event it came from as it was, so its details stay open.
            val shown = openId
            if (shown != null && !duplicating && (editBegin != null || store.event(shown) == null)) openId = null
        }
        BackHandler { close() }
        Surface(Modifier.fillMaxSize(), color = newtContainerColor(), contentColor = MaterialTheme.colorScheme.onBackground) {
            Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                key(editSession) {
                    EditorScreen(
                        store, editId, editBegin, editDate, close, colors, zone,
                        java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone), duplicating,
                        prefill = prefill, defaultCalendarId = defaultCalendar,
                    )
                }
            }
        }
        return
    }

    val file = importing
    if (file != null) {
        BackHandler { showingImport = false }
        Surface(Modifier.fillMaxSize(), color = newtContainerColor(), contentColor = MaterialTheme.colorScheme.onBackground) {
            Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                // One import per link: a new file starts with its own warning and its own result.
                key(appliedKey) {
                    ImportScreen(
                        store, file, colors, java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone), defaultCalendar, batch,
                        session = appliedKey,
                        onBack = { showingImport = false },
                        onAdded = { day ->
                            showingImport = false
                            openId = null
                            tab = Tab.MONTH
                            focus = day
                            monthVersion++
                        },
                    )
                }
            }
        }
        return
    }

    if (settings) {
        BackHandler { settings = false }
        Surface(Modifier.fillMaxSize(), color = newtContainerColor(), contentColor = MaterialTheme.colorScheme.onBackground) {
            Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                SettingsScreen(
                    calendars, colorMode, overrides, onColorMode, onOverride, onBack = { settings = false }, startTab = startTab, onStartTab = onStartTab,
                    defaultCalendar = defaultCalendar, onDefaultCalendar = onDefaultCalendar,
                )
            }
        }
        return
    }

    val shownId = openId
    if (shownId != null) {
        BackHandler { openId = null }
        Surface(Modifier.fillMaxSize(), color = newtContainerColor(), contentColor = MaterialTheme.colorScheme.onBackground) {
            Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                EventDetailsScreen(store, colors, shownId, openBegin, today, onBack = { openId = null }, onEdit = onEdit, zone = zone, onDuplicate = onDuplicate)
            }
        }
        return
    }

    val open = { o: Occurrence ->
        openId = o.eventId
        openBegin = o.begin
    }
    val menu = @Composable {
        ViewMenu(
            tab,
            { tab = it },
            onToday = {
                focus = today
                monthVersion++
            },
            onSettings = { settings = true },
        )
    }
    AppFrame(
        fab = {
            val day = if (tab == Tab.AGENDA) today else focus
            AddEventButton(day) { onNewEvent(day) }
        },
    ) {
        when (tab) {
            Tab.MONTH -> key(monthVersion) {
                MonthScreen(store, colors, today, now, open, zone, initialSelected = focus, onSelectDay = { focus = it }, menu = menu)
            }
            Tab.AGENDA -> key(monthVersion) { AgendaScreen(store, colors, today, open, zone, menu = menu) }
            Tab.DAY -> DayScreen(store, colors, focus, today, { focus = it }, open, zone, menu = menu)
        }
    }
}
