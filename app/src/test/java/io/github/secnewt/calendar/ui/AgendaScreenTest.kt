package io.github.secnewt.calendar.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.secnewt.calendar.colors.ColorMode
import io.github.secnewt.calendar.colors.resolveColors
import io.github.secnewt.calendar.data.FakeCalendarStore
import io.github.secnewt.test.newtScreenshot
import io.github.secnewt.ui.NewtTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A screen on its own, with the background and text color the app frame would give it. */
@Composable
fun OnBackground(content: @Composable () -> Unit) =
    Surface(color = MaterialTheme.colorScheme.background, content = content)

@Composable
fun sampleColors(): Map<Long, Int> = resolveColors(
    SampleCalendar.calendars.associate { it.id to it.color }, ColorMode.THEME_MATCHED, themePalette(), emptyMap(),
)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class AgendaScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Composable
    private fun Agenda(store: FakeCalendarStore = SampleCalendar.store()) = OnBackground {
        AgendaScreen(store, sampleColors(), SampleCalendar.today, {}, SampleCalendar.zone)
    }

    @Composable
    private fun Day(date: String = "2026-12-18") = OnBackground {
        DayScreen(SampleCalendar.store(), sampleColors(), LocalDate.parse(date), SampleCalendar.today, {}, {}, {}, SampleCalendar.zone)
    }

    @Test fun agendaDark() = composeRule.newtScreenshot("agenda-dark", dark = true) { Agenda() }
    @Test fun agendaLight() = composeRule.newtScreenshot("agenda-light", dark = false) { Agenda() }
    @Test fun agenda200pct() = composeRule.newtScreenshot("agenda-200pct", dark = true, fontScale = 2f) { Agenda() }

    @Test fun dayDark() = composeRule.newtScreenshot("day-dark", dark = true) { Day() }
    @Test fun dayLight() = composeRule.newtScreenshot("day-light", dark = false) { Day() }
    @Test fun day200pct() = composeRule.newtScreenshot("day-200pct", dark = true, fontScale = 2f) { Day() }

    @Test fun agendaGroupsByDay() {
        composeRule.setContent { NewtTheme(darkTheme = true) { Agenda() } }
        composeRule.onNodeWithText("Today · Thu 17 Dec").assertIsDisplayed()
        composeRule.onNodeWithText("Tomorrow · Fri 18 Dec").assertIsDisplayed()
        composeRule.onNodeWithText("Oil change").assertIsDisplayed()
        composeRule.onNodeWithText("Thu 24 Dec").performScrollTo().assertIsDisplayed()
        // Past events (Church on the 13th) are not in the agenda.
        composeRule.onNodeWithText("Sun 13 Dec").assertDoesNotExist()
    }

    @Test fun agendaEmpty() {
        composeRule.setContent { NewtTheme(darkTheme = true) { Agenda(FakeCalendarStore(SampleCalendar.calendars)) } }
        composeRule.onNodeWithText("Nothing on the calendar", substring = true).assertIsDisplayed()
    }

    @Test fun dayButtonsMoveTheDay() {
        var asked: LocalDate? = null
        composeRule.setContent {
            NewtTheme(darkTheme = true) {
                OnBackground {
                    DayScreen(SampleCalendar.store(), sampleColors(), LocalDate.parse("2026-12-18"), SampleCalendar.today, { asked = it }, {}, {}, SampleCalendar.zone)
                }
            }
        }
        composeRule.onNodeWithText("Tomorrow · Friday 18 December").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Day after, Saturday 19 December").performClick()
        assert(asked == LocalDate.parse("2026-12-19"))
        composeRule.onNodeWithText("Today").performClick()
        assert(asked == SampleCalendar.today)
    }

    @Test fun freeDaySaysFree() {
        composeRule.setContent { NewtTheme(darkTheme = true) { Day("2026-12-19") } }
        composeRule.onNodeWithText("✓ Free all day").assertIsDisplayed()
    }
}
