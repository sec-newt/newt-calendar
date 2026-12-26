package io.github.secnewt.calendar.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.secnewt.calendar.data.FakeCalendarStore
import io.github.secnewt.calendar.data.SeriesScope
import io.github.secnewt.calendar.nav.Destination
import io.github.secnewt.test.newtScreenshot
import io.github.secnewt.ui.NewtTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class EventDetailsScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Composable
    private fun Details(
        title: String,
        store: FakeCalendarStore = SampleCalendar.store(),
        onEdit: () -> Unit = {},
        onBack: () -> Unit = {},
        onDuplicate: (Long?) -> Unit = {},
    ) = OnBackground {
        val o = SampleCalendar.occurrences.first { it.title == title }
        EventDetailsScreen(
            store, sampleColors(), o.eventId, o.begin, SampleCalendar.today, onBack, { _, _ -> onEdit() }, SampleCalendar.zone,
            onDuplicate = { e, _ -> onDuplicate(e.id) },
        )
    }

    private fun show(content: @Composable () -> Unit) = composeRule.setContent { NewtTheme(darkTheme = true) { content() } }

    @Test fun detailsDark() = composeRule.newtScreenshot("details-dark", dark = true) { Details("Dentist") }

    @Test fun detailsLight() = composeRule.newtScreenshot("details-light", dark = false) { Details("Dentist") }

    @Test fun details200pct() = composeRule.newtScreenshot("details-200pct", dark = true, fontScale = 2f) { Details("Dentist") }

    @Test fun detailsRepeatDark() = composeRule.newtScreenshot("details-repeat-dark", dark = true) { Details("5th Wed fellowship") }

    @Test fun detailsShowsEverything() {
        show { Details("Dentist") }
        composeRule.onNodeWithText("Fri 18 Dec, 09:15 – 10:00", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Medical").assertIsDisplayed()
        composeRule.onNodeWithText("Main St clinic", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("15 min before", substring = true).assertExists()
        composeRule.onNodeWithText("1 day before", substring = true).assertExists()
        composeRule.onNodeWithText("Bring the insurance card.", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test fun detailsShowsRepeatReadback() {
        show { Details("5th Wed fellowship") }
        composeRule.onNodeWithText("5th Wednesday of every month", substring = true).assertIsDisplayed()
        // Dates keep no-break spaces inside them, so none splits across two lines.
        val next = "Next: 30 Dec, 31 Mar 2027, 30 Jun, 29 Sep, 29 Dec".replace(' ', '\u00A0').replace(",\u00A0", ", ").replace("Next:\u00A0", "Next: ")
        composeRule.onNodeWithText(next, substring = true).assertIsDisplayed()
    }

    @Test fun detailsShowsCustomRule() {
        show { Details("Board games") }
        composeRule.onNodeWithText("Custom rule made in another app", substring = true).assertIsDisplayed()
    }

    @Test fun readOnlyCalendarHasNoEdit() {
        show { Details("Birthday party") }
        composeRule.onNodeWithText("Birthday party").assertIsDisplayed()
        composeRule.onNodeWithText("Fri 12 Dec, all day", substring = true).assertDoesNotExist() // the 12th is a Saturday
        composeRule.onNodeWithText("Sat 12 Dec, all day", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Edit").assertDoesNotExist()
        composeRule.onNodeWithText("can't be changed", substring = true).performScrollTo().assertIsDisplayed()
        // Other calendars can take a copy, so ⋮ offers Duplicate, but never Delete.
        composeRule.onNodeWithContentDescription("More actions for Birthday party").performClick()
        composeRule.onNodeWithText("Duplicate").assertIsDisplayed()
        composeRule.onNodeWithText("Delete").assertDoesNotExist()
    }

    @Test fun writableCalendarHasEdit() {
        var edits = 0
        show { Details("Dentist", onEdit = { edits++ }) }
        composeRule.onNodeWithText("Edit").assertIsDisplayed().performClick()
        assertEquals(1, edits)
    }

    @Test fun eachRowReadsAsOne() {
        show { Details("Dentist") }
        // The icon's name and the words are one TalkBack stop: "Where, Main St clinic".
        composeRule.onNode(hasContentDescription("Where") and hasText("Main St clinic")).assertIsDisplayed()
        composeRule.onNode(hasContentDescription("When") and hasText("09:15", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Calendar") and hasText("Medical")).assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Reminders") and hasText("15 min before", substring = true)).assertExists()
    }

    @Test fun deleteFromMenuAsksThenDeletes() {
        val store = SampleCalendar.store()
        var backs = 0
        show { Details("Dentist", store, onBack = { backs++ }) }
        composeRule.onNodeWithContentDescription("More actions for Dentist").performClick()
        composeRule.onNodeWithText("Delete").performClick()
        composeRule.onNodeWithText("Delete “Dentist”?").assertIsDisplayed()
        assertEquals(0, store.deleted.size) // nothing goes before the confirm
        composeRule.onNodeWithText("Delete").performClick()
        assertEquals(listOf(FakeCalendarStore.Deleted(SampleCalendar.id("Dentist"), SeriesScope.ALL, null)), store.deleted)
        assertEquals(1, backs)
    }

    @Test fun deleteRepeatingAsksWhichDates() {
        val store = SampleCalendar.store()
        show { Details("5th Wed fellowship", store) }
        composeRule.onNodeWithContentDescription("More actions for 5th Wed fellowship").performClick()
        composeRule.onNodeWithText("Delete").performClick()
        composeRule.onNodeWithText("Delete which dates?").assertIsDisplayed()
        composeRule.onNodeWithText("Only this one").performClick()
        val o = SampleCalendar.occurrences.first { it.title == "5th Wed fellowship" }
        assertEquals(listOf(FakeCalendarStore.Deleted(o.eventId, SeriesScope.ONLY_THIS, o.begin)), store.deleted)
    }

    @Test fun deleteSeriesOpenedWithoutADateSaysEveryDateGoes() {
        val store = SampleCalendar.store()
        show {
            OnBackground {
                EventDetailsScreen(store, sampleColors(), SampleCalendar.id("5th Wed fellowship"), null, SampleCalendar.today, {}, { _, _ -> }, SampleCalendar.zone)
            }
        }
        composeRule.onNodeWithContentDescription("More actions for 5th Wed fellowship").performClick()
        composeRule.onNodeWithText("Delete").performClick()
        composeRule.onNodeWithText("every date of it is removed", substring = true).assertIsDisplayed()
        assertEquals(0, store.deleted.size)
    }

    @Test fun duplicateOneDateOfASeriesIsASingleEvent() {
        val store = SampleCalendar.store()
        val o = SampleCalendar.occurrences.first { it.title == "5th Wed fellowship" }
        show {
            OnBackground {
                EditorScreen(store, o.eventId, o.begin, null, {}, sampleColors(), SampleCalendar.zone, java.time.LocalDateTime.parse("2026-12-17T13:00"), duplicate = true)
            }
        }
        composeRule.onNodeWithText("Save").performClick()
        val copy = store.saved.single().draft
        assertEquals(null, copy.id)
        assertEquals(null, copy.rrule)
        assertEquals(java.time.LocalDateTime.parse("2026-12-30T18:30"), copy.start)
    }

    @Test fun duplicateFromMenu() {
        var copied: Long? = null
        show { Details("Dentist", onDuplicate = { copied = it }) }
        composeRule.onNodeWithContentDescription("More actions for Dentist").performClick()
        composeRule.onNodeWithText("Duplicate").performClick()
        assertEquals(SampleCalendar.id("Dentist"), copied)
    }

    @Test fun duplicateOpensAFilledNewEventAndSavesACopy() {
        val store = SampleCalendar.store()
        show {
            CalendarApp(
                store,
                hasPermission = true,
                onAskPermission = {},
                today = SampleCalendar.today,
                now = SampleCalendar.now,
                zone = SampleCalendar.zone,
                destination = Destination.Event(SampleCalendar.id("Dentist"), null),
                destinationKey = 1,
            )
        }
        composeRule.onNodeWithContentDescription("More actions for Dentist").performClick()
        composeRule.onNodeWithText("Duplicate").performClick()
        composeRule.onNodeWithText("New event").assertIsDisplayed()
        composeRule.onNodeWithText("Save").performClick()
        val copy = store.saved.single().draft
        assertEquals(null, copy.id)
        assertEquals("Dentist", copy.title)
        assertEquals("Main St clinic", copy.location)
        assertEquals(SampleCalendar.MEDICAL, copy.calendarId)
        // Back on the details of the one it came from.
        composeRule.onNodeWithContentDescription("More actions for Dentist").assertIsDisplayed()
    }

    @Test fun deletedEventSaysSo() {
        show {
            OnBackground {
                EventDetailsScreen(SampleCalendar.store(), emptyMap(), 123_456, null, SampleCalendar.today, {}, { _, _ -> }, SampleCalendar.zone)
            }
        }
        composeRule.onNodeWithText("This event no longer exists.").assertIsDisplayed()
    }

    @Test fun tappingAnEventOpensDetailsAndBackReturns() {
        show {
            CalendarApp(
                SampleCalendar.store(),
                hasPermission = true,
                onAskPermission = {},
                today = SampleCalendar.today,
                now = SampleCalendar.now,
                zone = SampleCalendar.zone,
            )
        }
        composeRule.onNodeWithContentDescription("Friday 18 December, 4 events").performClick()
        composeRule.onNodeWithText("Dentist").performScrollTo().performClick()
        composeRule.onNodeWithText("Main St clinic", substring = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("December 2026").assertIsDisplayed()
    }

    @Test fun eventLinkOpensDetails() {
        show {
            CalendarApp(
                SampleCalendar.store(),
                hasPermission = true,
                onAskPermission = {},
                today = SampleCalendar.today,
                now = SampleCalendar.now,
                zone = SampleCalendar.zone,
                destination = Destination.Event(SampleCalendar.id("Dentist"), null),
                destinationKey = 1,
            )
        }
        composeRule.onNodeWithText("Main St clinic", substring = true).assertIsDisplayed()
    }

    @Test fun timeLinkOpensThatMonth() {
        show {
            CalendarApp(
                SampleCalendar.store(),
                hasPermission = true,
                onAskPermission = {},
                today = SampleCalendar.today,
                now = SampleCalendar.now,
                zone = SampleCalendar.zone,
                destination = Destination.Month(LocalDate.parse("2027-02-10")),
                destinationKey = 1,
            )
        }
        composeRule.onNodeWithText("February 2027").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Wednesday 10 February, no events").assertExists()
    }

    @Test fun dayTabFollowsTheChosenDay() {
        show {
            CalendarApp(
                SampleCalendar.store(),
                hasPermission = true,
                onAskPermission = {},
                today = SampleCalendar.today,
                now = SampleCalendar.now,
                zone = SampleCalendar.zone,
            )
        }
        composeRule.onNodeWithContentDescription("Wednesday 23 December, 1 event").performClick()
        composeRule.onNodeWithContentDescription("Menu, Month view").performClick()
        composeRule.onNodeWithText("Day").performClick()
        composeRule.onNodeWithText("Wed 23 Dec").assertIsDisplayed()
        composeRule.onNodeWithText("Bible study").assertIsDisplayed()
    }
}
