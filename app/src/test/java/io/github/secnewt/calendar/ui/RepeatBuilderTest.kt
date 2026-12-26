package io.github.secnewt.calendar.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.secnewt.calendar.repeat.ParsedRule
import io.github.secnewt.calendar.repeat.parseRrule
import io.github.secnewt.calendar.repeat.toRrule
import io.github.secnewt.test.newtScreenshot
import io.github.secnewt.ui.NewtTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class RepeatBuilderTest {
    @get:Rule val composeRule = createComposeRule()

    /** Thursday 17 Dec at 19:00: the 3rd Thursday, so every test has to move off the defaults. */
    private val start = LocalDateTime.parse("2026-12-17T19:00")
    private var latest: ParsedRule? = null

    @Composable
    private fun Builder(initial: ParsedRule? = null, startAt: LocalDateTime = start) = OnBackground {
        var value by remember { mutableStateOf(initial) }
        androidx.compose.foundation.layout.Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
            RepeatBuilder(value, startAt, {
                value = it
                latest = it
            }, SampleCalendar.zone, SampleCalendar.today)
        }
    }

    private fun show(initial: ParsedRule? = null) = composeRule.setContent { NewtTheme(darkTheme = true) { Builder(initial) } }
    private fun tap(spoken: String) = composeRule.onNodeWithContentDescription(spoken).performScrollTo().performClick()
    private fun rrule() = ((latest as ParsedRule.Known).rule).toRrule()
    private fun readback(): String = composeRule.onNodeWithTag("readback").fetchSemanticsNode()
        .config[SemanticsProperties.Text].joinToString { it.text }.replace(' ', ' ')

    @Test fun buildFifthWednesday() {
        show()
        tap("Monthly")
        composeRule.onNodeWithText("On the…").performScrollTo().performClick()
        tap("5th")
        tap("3rd") // 5th, not the start's own 3rd
        tap("Wednesday")
        tap("Thursday") // Wednesday, not the start's own Thursday
        assertEquals("FREQ=MONTHLY;BYDAY=5WE", rrule())
        assertEquals("5th Wednesday of every month: 30 Dec, 31 Mar 2027, 30 Jun, 29 Sep, 29 Dec", readback())
        composeRule.onNodeWithText("Months without a 5th one are skipped.").assertExists()
    }

    @Test fun buildEveryFiveWeeks() {
        show()
        tap("Weekly")
        repeat(4) { tap("More weeks between") }
        tap("Wednesday")
        tap("Thursday")
        assertEquals("FREQ=WEEKLY;INTERVAL=5;BYDAY=WE", rrule())
        assertEquals("Every 5 weeks on Wednesday", readback().substringBefore(":"))
    }

    @Test fun pickTwoPositions() {
        show()
        tap("Monthly")
        composeRule.onNodeWithText("On the…").performScrollTo().performClick()
        tap("2nd")
        tap("4th")
        tap("3rd")
        tap("Tuesday")
        tap("Thursday")
        assertEquals("FREQ=MONTHLY;BYDAY=2TU,4TU", rrule())
        assertEquals("2nd and 4th Tuesday of every month", readback().substringBefore(":"))
    }

    @Test fun untilAfterTimes() {
        show(ParsedRule.Known(io.github.secnewt.calendar.repeat.RepeatRule(io.github.secnewt.calendar.repeat.Freq.DAILY)))
        composeRule.onNodeWithText("After N times").performScrollTo().performClick()
        assertEquals("FREQ=DAILY;COUNT=10", rrule())
        assertEquals("Every day, 10 times", readback().substringBefore(":"))
    }

    @Test fun lastWeekdayCannotBeEmptied() {
        show()
        tap("Weekly")
        tap("Thursday") // the only day: stays on
        assertEquals("FREQ=WEEKLY;BYDAY=TH", rrule())
    }

    @Test fun doesNotRepeat() {
        show(parseRrule("FREQ=DAILY"))
        tap("Doesn't repeat")
        assertEquals(null, latest)
    }

    private val fifth = parseRrule("FREQ=MONTHLY;BYDAY=5WE")
    private val fellowshipStart = LocalDateTime.parse("2026-12-30T18:30")

    @Test fun builderDark() = composeRule.newtScreenshot("builder-dark", dark = true) { Builder(fifth, fellowshipStart) }

    @Test fun builderLight() = composeRule.newtScreenshot("builder-light", dark = false) { Builder(fifth, fellowshipStart) }

    @Test fun builder200pct() = composeRule.newtScreenshot("builder-200pct", dark = true, fontScale = 2f) { Builder(fifth, fellowshipStart) }
}
