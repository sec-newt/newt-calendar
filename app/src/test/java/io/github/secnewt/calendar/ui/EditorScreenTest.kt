package io.github.secnewt.calendar.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.secnewt.calendar.data.FakeCalendarStore
import io.github.secnewt.calendar.data.SeriesScope
import io.github.secnewt.test.newtScreenshot
import io.github.secnewt.ui.NewtTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class EditorScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val store: FakeCalendarStore = SampleCalendar.store()
    private var done = 0
    private val now = LocalDateTime.parse("2026-12-17T13:00")

    @Composable
    private fun Editor(title: String? = null, opened: Boolean = false, date: LocalDate? = null) = OnBackground {
        val o = title?.let { t -> SampleCalendar.occurrences.first { it.title == t } }
        EditorScreen(store, o?.eventId, if (opened) o?.begin else null, date, { done++ }, sampleColors(), SampleCalendar.zone, now)
    }

    private fun show(content: @Composable () -> Unit) = composeRule.setContent { NewtTheme(darkTheme = true) { content() } }

    @Test fun editorDark() = composeRule.newtScreenshot("editor-dark", dark = true) { Editor("Dentist") }

    @Test fun editorLight() = composeRule.newtScreenshot("editor-light", dark = false) { Editor("Dentist") }

    @Test fun editor200pct() = composeRule.newtScreenshot("editor-200pct", dark = true, fontScale = 2f) { Editor("Dentist") }

    @Test fun prefilledEventSavesWhatWasSentInTheDefaultCalendar() {
        val sent = io.github.secnewt.calendar.importing.IncomingEvent(
            "Concert",
            "Example Hall",
            "",
            LocalDateTime.parse("2026-12-28T19:00"),
            LocalDateTime.parse("2026-12-28T22:00"),
        )
        show {
            OnBackground {
                EditorScreen(store, null, null, null, { done++ }, sampleColors(), SampleCalendar.zone, now, prefill = sent, defaultCalendarId = SampleCalendar.MOVIES)
            }
        }
        composeRule.onNodeWithText("New event").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Calendar, Movies").assertIsDisplayed()
        assertTrue(store.saved.isEmpty()) // nothing until Save
        composeRule.onNodeWithText("Save").performClick()
        val saved = store.saved.single().draft
        assertEquals("Concert", saved.title)
        assertEquals("Example Hall", saved.location)
        assertEquals(SampleCalendar.MOVIES, saved.calendarId)
        assertEquals(LocalDateTime.parse("2026-12-28T19:00"), saved.start)
        assertEquals(1, done)
    }

    @Test fun incomingRuleIsSavedAsSentUntilChanged() {
        val sent = io.github.secnewt.calendar.importing.IncomingEvent(
            "Class",
            start = LocalDateTime.parse("2026-12-18T19:00"),
            end = LocalDateTime.parse("2026-12-18T20:00"),
            rrule = "FREQ=DAILY;UNTIL=20261230T180000Z",
        )
        show { OnBackground { EditorScreen(store, null, null, null, { done++ }, sampleColors(), SampleCalendar.zone, now, prefill = sent) } }
        composeRule.onNodeWithText("Save").performClick()
        assertEquals("FREQ=DAILY;UNTIL=20261230T180000Z", store.saved.single().draft.rrule)
    }

    @Test fun titleOnlyEditKeepsTheRuleAsItWas() {
        store.events[999] = io.github.secnewt.calendar.data.EventDraft(
            999, SampleCalendar.CHURCH, "Daily class", "", "",
            LocalDateTime.parse("2026-12-22T09:00"), LocalDateTime.parse("2026-12-22T10:00"), false,
            "FREQ=DAILY;UNTIL=20261223T140000Z", listOf(15), timeZone = "UTC",
        )
        show { OnBackground { EditorScreen(store, 999, null, null, { done++ }, sampleColors(), SampleCalendar.zone, now) } }
        composeRule.onNodeWithContentDescription("Title").performTextReplacement("Daily class (room 4)")
        composeRule.onNodeWithText("Save").performClick()
        val saved = store.saved.single().draft
        assertEquals("FREQ=DAILY;UNTIL=20261223T140000Z", saved.rrule)
        assertEquals("UTC", saved.timeZone)
    }

    @Test fun incomingSeriesKeepsItsZone() {
        val sent = io.github.secnewt.calendar.importing.IncomingEvent(
            "Call",
            start = LocalDateTime.parse("2026-12-18T11:00"),
            end = LocalDateTime.parse("2026-12-18T12:00"),
            rrule = "FREQ=WEEKLY",
            timeZone = "America/Phoenix",
        )
        show { OnBackground { EditorScreen(store, null, null, null, { done++ }, sampleColors(), SampleCalendar.zone, now, prefill = sent) } }
        composeRule.onNodeWithText("Save").performClick()
        assertEquals("America/Phoenix", store.saved.single().draft.timeZone)
    }

    @Test fun hugeIntervalFromAnotherAppDoesntCrashTheEditor() {
        val sent = io.github.secnewt.calendar.importing.IncomingEvent(
            "Odd",
            start = LocalDateTime.parse("2026-12-18T19:00"),
            rrule = "FREQ=YEARLY;INTERVAL=1000000000",
        )
        show { OnBackground { EditorScreen(store, null, null, null, { done++ }, sampleColors(), SampleCalendar.zone, now, prefill = sent) } }
        composeRule.onNodeWithText("New event").assertIsDisplayed()
    }

    @Test fun customRuleUntouchedOnSave() {
        show { Editor("Board games") }
        composeRule.onNodeWithText("Custom rule made in another app", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Title").performTextReplacement("Game night")
        composeRule.onNodeWithText("Save").performClick()
        val saved = store.saved.single()
        assertEquals("Game night", saved.draft.title)
        assertEquals("FREQ=MONTHLY;BYDAY=MO,TU;BYSETPOS=-1", saved.draft.rrule)
        assertEquals(1, done)
    }

    @Test fun replaceCustomRule() {
        show { Editor("Board games") }
        composeRule.onNodeWithText("Replace this rule").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Weekly").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Save").performClick()
        assertEquals("FREQ=WEEKLY;BYDAY=MO", store.saved.single().draft.rrule) // 28 Dec is a Monday
    }

    @Test fun editingSeriesAsksScope() {
        show { Editor("5th Wed fellowship", opened = true) }
        composeRule.onNodeWithContentDescription("Title").performTextReplacement("Fellowship supper")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.onNodeWithText("Only this one").assertIsDisplayed()
        composeRule.onNodeWithText("This and following").assertIsDisplayed()
        composeRule.onNodeWithText("All").assertIsDisplayed()
        composeRule.onNodeWithText("Only this one").performClick()
        val saved = store.saved.single()
        assertEquals(SeriesScope.ONLY_THIS, saved.scope)
        assertEquals(SampleCalendar.at("2026-12-30T18:30"), saved.occurrenceBegin)
        assertEquals("Fellowship supper", saved.draft.title)
    }

    @Test fun skipOneDate() {
        show { Editor("5th Wed fellowship", opened = true) }
        composeRule.onNodeWithContentDescription("More actions").performClick()
        composeRule.onNodeWithText("Skip Wed 30 Dec only").performClick()
        assertEquals(listOf(SampleCalendar.id("5th Wed fellowship") to SampleCalendar.at("2026-12-30T18:30")), store.skipped)
        assertEquals(1, done)
    }

    @Test fun deleteAsksFirst() {
        show { Editor("Dentist") }
        composeRule.onNodeWithContentDescription("More actions").performClick()
        composeRule.onNodeWithText("Delete event").performClick()
        assertTrue(store.deleted.isEmpty())
        composeRule.onNodeWithText("Delete").performClick()
        assertEquals(SampleCalendar.id("Dentist"), store.deleted.single().eventId)
    }

    @Test fun newEventDefaultsToTappedDay() {
        show { Editor(date = LocalDate.parse("2026-12-22")) }
        composeRule.onNodeWithText("New event").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Start date, Tuesday 22 December").assertExists()
        composeRule.onNodeWithContentDescription("Start time, 09:00").assertExists()
        composeRule.onNodeWithText("15 min before").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Title").performTextReplacement("Haircut")
        composeRule.onNodeWithText("Save").performClick()
        val d = store.saved.single().draft
        assertEquals(null, d.id)
        assertEquals(LocalDateTime.parse("2026-12-22T09:00"), d.start)
        assertEquals(null, d.rrule)
    }

    @Test fun readOnlyCalendarsNotOffered() {
        show { Editor(date = LocalDate.parse("2026-12-22")) }
        composeRule.onNodeWithContentDescription("Calendar, Church").performClick()
        composeRule.onNodeWithText("Medical").assertIsDisplayed()
        composeRule.onNodeWithText("Birthdays").assertDoesNotExist()
    }

    @Test fun calendarIsOneRowThatOpensTheList() {
        show { Editor("Dentist") }
        composeRule.onNodeWithText("Church").assertDoesNotExist() // the list stays shut
        composeRule.onNodeWithContentDescription("Calendar, Medical").performClick()
        composeRule.onNodeWithText("Personal").performClick()
        composeRule.onNodeWithContentDescription("Calendar, Personal").assertIsDisplayed()
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(SampleCalendar.PERSONAL, store.saved.single().draft.calendarId)
    }

    @Test fun newEventHasNoMoreMenu() {
        show { Editor(date = LocalDate.parse("2026-12-22")) }
        composeRule.onNodeWithContentDescription("More actions").assertDoesNotExist()
    }

    @Test fun removeReminderByIcon() {
        show { Editor("Dentist") }
        composeRule.onNodeWithContentDescription("Remove reminder, 15 min before").performScrollTo().performClick()
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(listOf(1440), store.saved.single().draft.reminderMinutes)
    }

    @Test fun endBeforeStartIsRefused() {
        show { Editor("Dentist") }
        composeRule.onNodeWithText("All day").performScrollTo().performClick() // all day on…
        composeRule.onNodeWithText("All day").performClick() // …and off: 09:00–10:00, fine
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(1, store.saved.size)
    }
}
