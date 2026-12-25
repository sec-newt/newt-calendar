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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import io.github.secnewt.calendar.colors.ColorMode
import io.github.secnewt.calendar.colors.ColorPrefs
import io.github.secnewt.calendar.data.ProviderCalendarStore
import io.github.secnewt.calendar.editor.NewEventPrefs
import io.github.secnewt.calendar.importing.IncomingModel
import io.github.secnewt.calendar.nav.StartPrefs
import io.github.secnewt.calendar.nav.calendarFile
import io.github.secnewt.calendar.nav.route
import io.github.secnewt.calendar.ui.CalendarApp
import io.github.secnewt.calendar.ui.Tab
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
    private val incoming by lazy { ViewModelProvider(this)[IncomingModel::class.java] }
    private var colorMode by mutableStateOf(ColorMode.THEME_MATCHED)
    private var overrides by mutableStateOf<Map<Long, Int>>(emptyMap())

    private val askCalendar = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = canRead()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A fresh start reads the link. After turning the phone the model still has it; after
        // Android closed the app in the background, the saved key stops the link opening again.
        if (!incoming.started) {
            incoming.started = true
            if (savedInstanceState == null) open(intent) else incoming.key = savedInstanceState.getInt(KEY_DESTINATION)
        }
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
                        destination = incoming.destination,
                        destinationKey = incoming.key,
                        saver = incoming.saver,
                        onColorMode = {
                            colorPrefs.mode = it
                            colorMode = it
                        },
                        onOverride = { id, color ->
                            colorPrefs.setOverride(id, color)
                            overrides = colorPrefs.overrides()
                        },
                        startTab = startTab,
                        onStartTab = {
                            startPrefs.startTab = it
                            startTab = it
                        },
                        defaultCalendar = defaultCalendar,
                        onDefaultCalendar = {
                            newEventPrefs.calendarId = it
                            defaultCalendar = it
                        },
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
        val zone = ZoneId.systemDefault()
        val file = calendarFile(intent, packageName)
        if (file != null) incoming.read(file, contentResolver, zone) else incoming.show(route(intent, zone))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_DESTINATION, incoming.key)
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
    }
}
