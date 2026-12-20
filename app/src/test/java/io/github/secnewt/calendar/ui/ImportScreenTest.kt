package io.github.secnewt.calendar.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.secnewt.calendar.data.FakeCalendarStore
import io.github.secnewt.calendar.importing.IcsImport
import io.github.secnewt.calendar.importing.IncomingEvent
import io.github.secnewt.test.newtScreenshot
import io.github.secnewt.ui.NewtTheme
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class ImportScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val store: FakeCalendarStore = SampleCalendar.store()
    private val now = LocalDateTime.parse("2026-12-17T13:00")
    private fun t(s: String) = LocalDateTime.parse(s)
    private val file = IcsImport(
        listOf(
            IncomingEvent("Choir rehearsal", "Example Church", "", t("2026-12-29T18:30"), t("2026-12-29T20:00")),
            IncomingEvent("Christmas Eve service", "", "", t("2026-12-24T17:00"), t("2026-12-24T18:15")),
            IncomingEvent("Holiday break", "", "", t("2026-12-24T00:00"), t("2026-12-27T00:00"), allDay = true, rrule = "FREQ=YEARLY"),
        ),
    )
    private var added: LocalDate? = null
    private var back = 0

    @Composable
    private fun Import(f: IcsImport = file, default: Long? = SampleCalendar.CHURCH) = OnBackground {
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val saver = androidx.compose.runtime.remember { io.github.secnewt.calendar.importing.BatchSaver(scope) }
        ImportScreen(store, f, sampleColors(), now, default, saver, onBack = { back++ }, onAdded = { added = it })
    }

    private fun show(content: @Composable () -> Unit) = composeRule.setContent { NewtTheme(darkTheme = true) { content() } }

    @Test fun importDark() = composeRule.newtScreenshot("import-dark", dark = true) { Import() }
    @Test fun importLight() = composeRule.newtScreenshot("import-light", dark = false) { Import() }
    @Test fun import200pct() = composeRule.newtScreenshot("import-200pct", dark = true, fontScale = 2f) { Import() }
    @Test fun importProblemDark() = composeRule.newtScreenshot("import-problem-dark", dark = true) {
        Import(IcsImport(emptyList(), "There are no events in this file."))
    }

    @Test fun addsEveryEventToThePickedCalendar() {
        show { Import() }
        composeRule.onNodeWithContentDescription("Calendar, Church").assertIsDisplayed()
        composeRule.onNodeWithText("Add 3 events").performClick()
        composeRule.waitUntil(5_000) { added != null }
        assertEquals(3, store.saved.size)
        assertEquals(setOf(SampleCalendar.CHURCH), store.saved.map { it.draft.calendarId }.toSet())
        assertEquals("FREQ=YEARLY", store.saved[2].draft.rrule)
        assertEquals(LocalDate.parse("2026-12-24"), added) // opens on the earliest one
    }

    @Test fun nothingToAddOffersAWayBack() {
        show { Import(IcsImport(emptyList(), "There are no events in this file.")) }
        composeRule.onNodeWithText("⚠ There are no events in this file.").assertIsDisplayed()
        composeRule.onNodeWithText("Back to the calendar").performClick()
        assertEquals(1, back)
        assertEquals(0, store.saved.size)
    }
}
