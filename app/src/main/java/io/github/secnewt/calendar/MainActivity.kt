package io.github.secnewt.calendar

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.secnewt.calendar.colors.ColorMode
import io.github.secnewt.calendar.colors.ColorPrefs
import io.github.secnewt.calendar.data.ProviderCalendarStore
import io.github.secnewt.calendar.nav.Destination
import io.github.secnewt.calendar.nav.StartPrefs
import io.github.secnewt.calendar.ui.Tab
import io.github.secnewt.calendar.nav.route
import io.github.secnewt.calendar.nav.calendarFile
import io.github.secnewt.calendar.editor.NewEventPrefs
import io.github.secnewt.calendar.importing.IcsImport
import io.github.secnewt.calendar.importing.parseIcs
import android.net.Uri
import kotlin.concurrent.thread
import io.github.secnewt.calendar.ui.CalendarApp
import io.github.secnewt.ui.NewtLookTheme
import io.github.secnewt.ui.NewtTheme
import io.github.secnewt.ui.rememberFamilyLook
import java.time.LocalDate
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    private val store by lazy { ProviderCalendarStore(this) }
    private val colorPrefs by lazy { ColorPrefs(this) }
    private val startPrefs by lazy { StartPrefs(this) }
    private val newEventPrefs by lazy { NewEventPrefs(this) }
    private var startTab by mutableStateOf(Tab.MONTH)
    private var defaultCalendar by mutableStateOf<Long?>(null)

    private var hasPermission by mutableStateOf(false)
    private var now by mutableLongStateOf(System.currentTimeMillis())
    private var destination by mutableStateOf<Destination>(Destination.Start)
    private var destinationKey by mutableIntStateOf(0)
    private var colorMode by mutableStateOf(ColorMode.THEME_MATCHED)
    private var overrides by mutableStateOf<Map<Long, Int>>(emptyMap())

    private val askCalendar = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = canRead()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A fresh start reads the link; after a rotation the app keeps where it was.
        if (savedInstanceState == null) open(intent) else destinationKey = savedInstanceState.getInt(KEY_DESTINATION)
        startTab = startPrefs.startTab
        defaultCalendar = newEventPrefs.calendarId
        colorMode = colorPrefs.mode
        overrides = colorPrefs.overrides()
        setContent {
            NewtTheme {
                NewtLookTheme(rememberFamilyLook()) {
                    CalendarApp(
                        store = store,
                        hasPermission = hasPermission,
                        onAskPermission = {
                            askCalendar.launch(
                                arrayOf(
                                    Manifest.permission.READ_CALENDAR,
                                    Manifest.permission.WRITE_CALENDAR,
                                    // Asked at the same time, so reminders work without a second prompt later.
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ),
                            )
                        },
                        today = LocalDate.now(),
                        now = now,
                        colorMode = colorMode,
                        overrides = overrides,
                        destination = destination,
                        destinationKey = destinationKey,
                        onColorMode = { colorPrefs.mode = it; colorMode = it },
                        onOverride = { id, color -> colorPrefs.setOverride(id, color); overrides = colorPrefs.overrides() },
                        startTab = startTab,
                        onStartTab = { startPrefs.startTab = it; startTab = it },
                        defaultCalendar = defaultCalendar,
                        onDefaultCalendar = { newEventPrefs.calendarId = it; defaultCalendar = it },
                    )
                }
            }
        }
    }

    /** A link from another app (newt-home's event or "today", "Add to calendar", a file) while the app is already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        open(intent)
    }

    private fun open(intent: Intent?) {
        val file = calendarFile(intent, packageName)
        if (file == null) {
            show(route(intent, ZoneId.systemDefault()))
            return
        }
        // Another app's file can be slow to read (a download, a cloud folder): off the main thread.
        val zone = ZoneId.systemDefault()
        thread(name = "read-ics") {
            val read = readCalendarFile(file, zone)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                show(if (read.events.size == 1 && read.problem == null) Destination.New(read.events.single()) else Destination.Import(read))
            }
        }
    }

    private fun show(to: Destination) {
        destination = to
        destinationKey++
    }

    /** The events in a calendar file another app handed over; a plain problem if it can't be read. */
    private fun readCalendarFile(uri: Uri, zone: ZoneId): IcsImport = try {
        val bytes = contentResolver.openInputStream(uri)?.use { it.readNBytes(MAX_FILE_BYTES + 1) }
        when {
            bytes == null -> IcsImport(emptyList(), "Couldn't open that file.")
            bytes.size > MAX_FILE_BYTES -> IcsImport(emptyList(), "That file is too big to be one calendar invite.")
            else -> parseIcs(bytes.toString(Charsets.UTF_8), zone)
        }
    } catch (_: Exception) {
        // A file gone, a permission taken back, a provider that throws: all the same to the person.
        IcsImport(emptyList(), "Couldn't open that file.")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_DESTINATION, destinationKey)
    }

    override fun onResume() {
        super.onResume()
        // Coming back to the app: re-check access (it can be taken away in Settings) and the clock.
        hasPermission = canRead()
        now = System.currentTimeMillis()
    }

    private fun canRead() = checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val KEY_DESTINATION = "destination_key"
        /** A real invite is a few KB; this leaves room for a big series and keeps saved state small. */
        const val MAX_FILE_BYTES = 512 * 1024
    }
}
