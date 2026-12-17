package io.github.secnewt.calendar

import android.Manifest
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
import io.github.secnewt.calendar.colors.ColorPrefs
import io.github.secnewt.calendar.data.ProviderCalendarStore
import io.github.secnewt.calendar.ui.CalendarApp
import io.github.secnewt.ui.NewtLookTheme
import io.github.secnewt.ui.NewtTheme
import io.github.secnewt.ui.rememberFamilyLook
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val store by lazy { ProviderCalendarStore(this) }
    private val colorPrefs by lazy { ColorPrefs(this) }

    private var hasPermission by mutableStateOf(false)
    private var now by mutableLongStateOf(System.currentTimeMillis())

    private val askCalendar = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = canRead()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NewtTheme {
                NewtLookTheme(rememberFamilyLook()) {
                    CalendarApp(
                        store = store,
                        hasPermission = hasPermission,
                        onAskPermission = {
                            askCalendar.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                        },
                        today = LocalDate.now(),
                        now = now,
                        colorMode = colorPrefs.mode,
                        overrides = colorPrefs.overrides(),
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Coming back to the app: re-check access (it can be taken away in Settings) and the clock.
        hasPermission = canRead()
        now = System.currentTimeMillis()
    }

    private fun canRead() = checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
}
