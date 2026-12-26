package io.github.secnewt.calendar.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.secnewt.calendar.colors.ColorMode
import io.github.secnewt.calendar.colors.ColorPrefs
import io.github.secnewt.calendar.colors.Palettes
import io.github.secnewt.test.newtScreenshot
import io.github.secnewt.ui.NewtTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class SettingsScreenTest {
    @get:Rule val composeRule = createComposeRule()

    /** The screen with its state held here, like MainActivity holds it. */
    @Composable
    private fun Settings(start: Map<Long, Int> = emptyMap(), onSaved: (Long, Int?) -> Unit = { _, _ -> }) = OnBackground {
        var mode by remember { mutableStateOf(ColorMode.THEME_MATCHED) }
        var overrides by remember { mutableStateOf(start) }
        SettingsScreen(
            SampleCalendar.calendars,
            mode,
            overrides,
            { mode = it },
            { id, c ->
                overrides = if (c == null) overrides - id else overrides + (id to c)
                onSaved(id, c)
            },
            onBack = {},
        )
    }

    private fun show(content: @Composable () -> Unit) = composeRule.setContent { NewtTheme(darkTheme = true) { content() } }

    @Test fun settingsDark() = composeRule.newtScreenshot("settings-dark", dark = true) { Settings(mapOf(SampleCalendar.MEDICAL to Palettes.tokyoNight[0])) }

    @Test fun settingsLight() = composeRule.newtScreenshot("settings-light", dark = false) { Settings() }

    @Test fun settings200pct() = composeRule.newtScreenshot("settings-200pct", dark = true, fontScale = 2f) { Settings() }

    @Test fun pickingTheNewEventCalendarSavesIt() {
        var picked: Long? = null
        show {
            OnBackground {
                var current by remember { mutableStateOf<Long?>(null) }
                SettingsScreen(
                    SampleCalendar.calendars,
                    ColorMode.THEME_MATCHED,
                    emptyMap(),
                    {},
                    { _, _ -> },
                    onBack = {},
                    defaultCalendar = current,
                    onDefaultCalendar = {
                        current = it
                        picked = it
                    },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Calendar, Church").performScrollTo().performClick()
        composeRule.onNode(hasText("Personal") and isSelectable()).performClick()
        assertEquals(SampleCalendar.PERSONAL, picked)
        composeRule.onNodeWithContentDescription("Calendar, Personal").assertExists()
    }

    @Test fun settingsSwitchesColorMode() {
        show { Settings() }
        composeRule.onNodeWithText("Original colors").performClick()
        composeRule.onNodeWithText("Original colors").assertIsSelected()
    }

    @Test fun pickingASwatchSavesIt() {
        var saved: Pair<Long, Int?>? = null
        show { Settings(onSaved = { id, c -> saved = id to c }) }
        composeRule.onNodeWithContentDescription("Church: green").performScrollTo().performClick()
        assertEquals(SampleCalendar.CHURCH to Palettes.tokyoNight[3], saved)
        composeRule.onNodeWithContentDescription("Church: green").assertIsSelected()
    }

    @Test fun resetOverride() {
        var saved: Pair<Long, Int?>? = null
        show { Settings(start = mapOf(SampleCalendar.CHURCH to Palettes.tokyoNight[3]), onSaved = { id, c -> saved = id to c }) }
        composeRule.onNodeWithContentDescription("Reset Church to the automatic color").performScrollTo().performClick()
        assertEquals(SampleCalendar.CHURCH to null, saved)
        composeRule.onNodeWithContentDescription("Reset Church to the automatic color").assertDoesNotExist()
    }

    @Test fun overridePersists() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        ColorPrefs(context).apply {
            mode = ColorMode.ORIGINAL
            setOverride(SampleCalendar.CHURCH, Palettes.tokyoNight[3])
        }
        val again = ColorPrefs(context)
        assertEquals(ColorMode.ORIGINAL, again.mode)
        assertEquals(mapOf(SampleCalendar.CHURCH to Palettes.tokyoNight[3]), again.overrides())
        again.setOverride(SampleCalendar.CHURCH, null)
        assertNull(ColorPrefs(context).overrides()[SampleCalendar.CHURCH])
    }

    @Test fun everyThemeColorHasItsOwnName() {
        for (palette in listOf(Palettes.blackIce, Palettes.tokyoNight, Palettes.tokyoNightDay)) {
            assertEquals(palette.size, palette.map { colorName(it) }.toSet().size)
        }
    }
}
