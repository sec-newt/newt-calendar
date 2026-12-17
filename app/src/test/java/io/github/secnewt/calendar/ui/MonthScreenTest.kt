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
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.secnewt.calendar.colors.ColorMode
import io.github.secnewt.calendar.colors.resolveColors
import io.github.secnewt.calendar.data.CalendarInfo
import io.github.secnewt.calendar.data.FakeCalendarStore
import io.github.secnewt.calendar.data.Occurrence
import io.github.secnewt.test.newtScreenshot
import io.github.secnewt.ui.NewtTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Made-up December 2026 events, matching the approved mockup. */
object SampleCalendar {
    val zone: ZoneId = ZoneId.of("America/Chicago")
    val today: LocalDate = LocalDate.parse("2026-12-17")
    val now: Long = at("2026-12-17T13:00")

    const val CHURCH = 1L
    const val MEDICAL = 2L
    const val MOVIES = 3L
    const val HOUSEHOLD = 4L
    const val TODO = 5L
    const val BIRTHDAYS = 6L
    const val PERSONAL = 7L

    val calendars = listOf(
        CalendarInfo(CHURCH, "Church", 0xFF8E24AA.toInt(), writable = true, visible = true),
        CalendarInfo(MEDICAL, "Medical", 0xFFD50000.toInt(), writable = true, visible = true),
        CalendarInfo(MOVIES, "Movies", 0xFFF4511E.toInt(), writable = true, visible = true),
        CalendarInfo(HOUSEHOLD, "Household", 0xFF33B679.toInt(), writable = true, visible = true),
        CalendarInfo(TODO, "To-do-go-to", 0xFFF6BF26.toInt(), writable = true, visible = true),
        CalendarInfo(BIRTHDAYS, "Birthdays", 0xFFE67C73.toInt(), writable = false, visible = true),
        CalendarInfo(PERSONAL, "Personal", 0xFF039BE5.toInt(), writable = true, visible = true),
    )

    fun at(s: String): Long = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private fun utc(d: String): Long = LocalDate.parse(d).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

    private var id = 100L
    private fun timed(cal: Long, title: String, start: String, minutes: Long = 60, rrule: String? = null) =
        Occurrence(id++, cal, title, at(start), at(start) + minutes * 60_000, false, "", rrule)
    private fun allDay(cal: Long, title: String, date: String) =
        Occurrence(id++, cal, title, utc(date), utc(date) + 86_400_000, true, "", null)

    val occurrences: List<Occurrence> = buildList {
        for (d in listOf("06", "13", "20", "27")) add(timed(CHURCH, "Church", "2026-12-${d}T10:30", 90))
        for (d in listOf("09", "16", "23")) add(timed(CHURCH, "Bible study", "2026-12-${d}T19:00", 90))
        add(timed(MOVIES, "Movie night", "2026-12-12T13:00", 150))
        add(allDay(BIRTHDAYS, "Birthday party", "2026-12-12"))
        add(timed(HOUSEHOLD, "Oil change", "2026-12-17T15:00"))
        add(timed(MEDICAL, "Dentist", "2026-12-18T09:15", 45))
        add(timed(MOVIES, "Movie", "2026-12-18T19:40", 150))
        add(timed(PERSONAL, "Call back", "2026-12-18T21:00", 15))
        add(allDay(TODO, "Pick up meds", "2026-12-18"))
        add(timed(CHURCH, "Eve service", "2026-12-24T18:00"))
        add(allDay(PERSONAL, "Christmas", "2026-12-25"))
        add(timed(CHURCH, "5th Wed fellowship", "2026-12-30T18:30", 120, "FREQ=MONTHLY;BYDAY=5WE"))
    }

    fun store() = FakeCalendarStore(calendars, occurrences)
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class MonthScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Composable
    private fun Month(store: FakeCalendarStore = SampleCalendar.store(), selected: LocalDate = LocalDate.parse("2026-12-18")) {
        val colors = resolveColors(
            SampleCalendar.calendars.associate { it.id to it.color }, ColorMode.THEME_MATCHED, themePalette(), emptyMap(),
        )
        // In the app the frame gives the background and text color; on its own the screen needs them.
        androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
            MonthScreen(
                store, colors, SampleCalendar.today, SampleCalendar.now, {}, {},
                zone = SampleCalendar.zone, initialSelected = selected,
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
