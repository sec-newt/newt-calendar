package io.github.secnewt.calendar.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.secnewt.calendar.colors.ColorMode
import io.github.secnewt.calendar.colors.resolveColors
import io.github.secnewt.calendar.data.CalendarInfo
import io.github.secnewt.calendar.data.FakeCalendarStore
import io.github.secnewt.calendar.data.Occurrence
import io.github.secnewt.test.newtScreenshot
import io.github.secnewt.ui.NewtTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class MonthScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Composable
    private fun Month(store: FakeCalendarStore = SampleCalendar.store(), selected: LocalDate = LocalDate.parse("2026-12-18")) {
        val colors = resolveColors(
            SampleCalendar.calendars.associate { it.id to it.color },
            ColorMode.THEME_MATCHED,
            themePalette(),
            emptyMap(),
        )
        OnBackground {
            MonthScreen(
                store,
                colors,
                SampleCalendar.today,
                SampleCalendar.now,
                {},
                zone = SampleCalendar.zone,
                initialSelected = selected,
            )
        }
    }

    private fun show(fontScale: Float = 1f, content: @Composable () -> Unit) = composeRule.setContent {
        val d = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, fontScale),
        ) { NewtTheme(darkTheme = true) { content() } }
    }

    @Test fun monthDark() = composeRule.newtScreenshot("month-dark", dark = true) { Month() }

    @Test fun monthLight() = composeRule.newtScreenshot("month-light", dark = false) { Month() }

    @Test fun month200pct() = composeRule.newtScreenshot("month-200pct", dark = true, fontScale = 2f) { Month() }

    @Test fun monthFreeDayDark() =
        composeRule.newtScreenshot("month-free-day-dark", dark = true) { Month(selected = LocalDate.parse("2026-12-19")) }

    @Test fun nextUpShowsTimeAndCountdown() {
        show { Month() }
        composeRule.onNodeWithText("15:00 · Oil change").assertIsDisplayed()
        composeRule.onNodeWithText("Today, in 2 h", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("then Dentist Fri 09:15", substring = true).assertIsDisplayed()
    }

    @Test fun freeDaySaysFree() {
        show { Month() }
        composeRule.onNodeWithContentDescription("Saturday 19 December, no events").performClick()
        composeRule.onNodeWithText("✓ Free all day").performScrollTo().assertIsDisplayed()
    }

    @Test fun dayCellReadsOutCount() {
        show { Month() }
        composeRule.onNodeWithContentDescription("Friday 18 December, 4 events").assertExists()
        composeRule.onNodeWithContentDescription("Thursday 17 December, today, 1 event").assertExists()
    }

    @Test fun dayNumbersCappedAt200pct() {
        show(fontScale = 2f) { Month() }
        val sizes = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(DayNumberSize), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.config[DayNumberSize] }
        assertTrue("found ${sizes.size} day numbers", sizes.size == 42)
        assertTrue("sizes $sizes", sizes.all { it <= 21f * 1.3f + 0.01f })
        val root = composeRule.onRoot().fetchSemanticsNode().size.width
        val grid = composeRule.onNodeWithTag("month-grid").fetchSemanticsNode().size.width
        assertTrue("grid $grid wider than screen $root", grid <= root)
    }

    @Test fun dayListNamesCalendar() {
        show { Month() }
        composeRule.onNodeWithText("Dentist").performScrollTo().assertIsDisplayed()
        val row = composeRule.onNodeWithText("Dentist").fetchSemanticsNode()
        val texts = row.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        assertTrue("row reads $texts", "Medical" in texts && "09:15" in texts)
    }

    @Test fun swipingButtonsChangeMonth() {
        show { Month() }
        composeRule.onNodeWithContentDescription("Next month, January").performClick()
        composeRule.onNodeWithText("January 2027").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Previous month, December").performClick()
        composeRule.onNodeWithText("December 2026").assertIsDisplayed()
    }

    @Test fun swipingTheGridTurnsTheMonth() {
        show { Month() }
        composeRule.onNodeWithTag("month-grid").performTouchInput { swipeLeft() }
        composeRule.onNodeWithText("January 2027").assertIsDisplayed()
        composeRule.onNodeWithText("January 2027").performTouchInput { swipeRight() }
        composeRule.onNodeWithText("December 2026").assertIsDisplayed()
    }

    @Test fun multiDayEventReadsOnEachDay() {
        show { Month(selected = LocalDate.parse("2027-01-04")) }
        composeRule.onNodeWithContentDescription("Saturday 2 January, 1 event").assertExists()
        composeRule.onNodeWithContentDescription("Sunday 3 January, 1 event").assertExists()
        composeRule.onNodeWithContentDescription("Monday 4 January, 1 event").assertExists()
        composeRule.onNodeWithContentDescription("Tuesday 5 January, no events").assertExists()
    }

    @Test fun menuSwitchesViews() {
        show {
            CalendarApp(SampleCalendar.store(), hasPermission = true, onAskPermission = {}, today = SampleCalendar.today, now = SampleCalendar.now, zone = SampleCalendar.zone)
        }
        composeRule.onNodeWithContentDescription("Menu, Month view").performClick()
        composeRule.onNodeWithText("Agenda").performClick()
        composeRule.onNodeWithContentDescription("Menu, Agenda view").assertExists()
        composeRule.onNodeWithText("Today · Thu 17 Dec").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Menu, Agenda view").performClick()
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("Opens on").assertIsDisplayed()
    }

    @Test fun opensOnTheChosenView() {
        show {
            CalendarApp(
                SampleCalendar.store(),
                hasPermission = true,
                onAskPermission = {},
                today = SampleCalendar.today,
                now = SampleCalendar.now,
                zone = SampleCalendar.zone,
                startTab = Tab.DAY,
                destinationKey = 1,
            )
        }
        composeRule.onNodeWithContentDescription("Menu, Day view").assertExists()
        composeRule.onNodeWithText("Today · Thu 17 Dec").assertIsDisplayed()
    }

    @Test fun aLinkStillOpensTheMonth() {
        show {
            CalendarApp(
                SampleCalendar.store(), hasPermission = true, onAskPermission = {}, today = SampleCalendar.today, now = SampleCalendar.now,
                zone = SampleCalendar.zone, startTab = Tab.AGENDA,
                destination = io.github.secnewt.calendar.nav.Destination.Month(LocalDate.parse("2026-12-24")), destinationKey = 1,
            )
        }
        composeRule.onNodeWithContentDescription("Menu, Month view").assertExists()
    }

    @Test fun storeChangeReloads() {
        val store = SampleCalendar.store()
        show { Month(store) }
        composeRule.onNodeWithContentDescription("Saturday 19 December, no events").assertExists()
        store.occurrenceList = store.occurrenceList +
            Occurrence(999, SampleCalendar.HOUSEHOLD, "Yard work", SampleCalendar.at("2026-12-19T09:00"), SampleCalendar.at("2026-12-19T11:00"), false, "", null)
        store.notifyChanged()
        composeRule.onNodeWithContentDescription("Saturday 19 December, 1 event").assertExists()
    }

    @Test fun noPermissionShowsAsk() {
        composeRule.newtScreenshot("permission-dark", dark = true) {
            CalendarApp(SampleCalendar.store(), hasPermission = false, onAskPermission = {}, today = SampleCalendar.today, now = SampleCalendar.now)
        }
        composeRule.onNodeWithText("Allow calendar access").assertIsDisplayed()
    }

    @Test fun noCalendarsShowsHelp() {
        show { Month(FakeCalendarStore()) }
        composeRule.onNodeWithText("No calendars yet").assertIsDisplayed()
        composeRule.onNodeWithText("Add one in DAVx⁵", substring = true).assertIsDisplayed()
    }

    @Test fun appFrameDark() = composeRule.newtScreenshot("app-month-dark", dark = true) {
        CalendarApp(SampleCalendar.store(), hasPermission = true, onAskPermission = {}, today = SampleCalendar.today, now = SampleCalendar.now, zone = SampleCalendar.zone)
    }

    @Test fun appFrame200pct() = composeRule.newtScreenshot("app-month-200pct", dark = true, fontScale = 2f) {
        CalendarApp(SampleCalendar.store(), hasPermission = true, onAskPermission = {}, today = SampleCalendar.today, now = SampleCalendar.now, zone = SampleCalendar.zone)
    }
}
