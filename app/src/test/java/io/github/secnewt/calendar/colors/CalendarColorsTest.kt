package io.github.secnewt.calendar.colors

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CalendarColorsTest {
    private fun argb(hex: Long) = hex.toInt()

    @Test fun reddishMapsToRed() =
        assertEquals(argb(0xFFFF8494), themeMatch(mapOf(1L to argb(0xFFD50000)), Palettes.blackIce)[1L])

    @Test fun blueMapsToCyan() =
        assertEquals(argb(0xFF00F0FF), themeMatch(mapOf(1L to argb(0xFF1E88E5)), Palettes.blackIce)[1L])

    @Test fun collisionTakesNextNearest() {
        // Listed out of order on purpose: the lower id keeps the nearest color, every time.
        val got = themeMatch(mapOf(7L to argb(0xFFE53935), 3L to argb(0xFFD50000)), Palettes.blackIce)
        assertEquals(argb(0xFFFF8494), got[3L])
        assertEquals(argb(0xFFFFB340), got[7L]) // amber (37°) is nearer red than magenta (309°)
    }

    @Test fun greyMapsToTheFirstColor() {
        assertEquals(argb(0xFF00F0FF), themeMatch(mapOf(1L to argb(0xFF9E9E9E)), Palettes.blackIce)[1L])
        assertEquals(argb(0xFF85ABF8), themeMatch(mapOf(1L to argb(0xFF9E9E9E)), Palettes.tokyoNight)[1L])
    }

    @Test fun moreCalendarsThanColorsStillGetAColor() {
        val many = (1L..10L).associateWith { argb(0xFFD50000) }
        assertEquals(10, themeMatch(many, Palettes.tokyoNight).size)
    }

    @Test fun originalModeKeepsColors() {
        val originals = mapOf(1L to argb(0xFFD50000), 2L to argb(0xFF1E88E5))
        assertEquals(originals, resolveColors(originals, ColorMode.ORIGINAL, Palettes.blackIce, emptyMap()))
    }

    @Test fun overrideWinsInBothModes() {
        val originals = mapOf(1L to argb(0xFFD50000), 2L to argb(0xFF1E88E5))
        val overrides = mapOf(2L to argb(0xFF39FF5A))
        for (mode in ColorMode.entries) {
            val got = resolveColors(originals, mode, Palettes.blackIce, overrides)
            assertEquals(mode.name, argb(0xFF39FF5A), got[2L])
        }
    }

    @Test fun textOnPicksTheHigherContrast() {
        assertEquals(argb(0xFF000000), textOn(argb(0xFF00F0FF)))
        assertEquals(argb(0xFFFFFFFF), textOn(argb(0xFF1A43A3)))
    }

    @Test fun textOnIsSevenToOne() {
        for (c in Palettes.tokyoNight + Palettes.tokyoNightDay) {
            assertTrue("%08X".format(c), contrast(textOn(c), c) >= 7.0)
            assertTrue(holdsText(c))
        }
    }

    @Test fun blackIceVioletAndMagentaCantHoldText() {
        // No text color reaches 7:1 on these two, so their tags fall back to dot + name.
        assertFalse(holdsText(argb(0xFFA855FF)))
        assertFalse(holdsText(argb(0xFFFF2BD6)))
        assertEquals(5, Palettes.blackIce.count { holdsText(it) })
    }

    @Test fun midToneProviderColorCantHoldText() = assertFalse(holdsText(argb(0xFF2E7DE9)))

    @Test fun darkNavyNeedsRing() = assertTrue(needsRing(argb(0xFF0A1020), argb(0xFF05070C)))

    @Test fun brightDotNeedsNoRing() = assertFalse(needsRing(argb(0xFF00F0FF), argb(0xFF05070C)))

    @Test fun prefsPersistModeAndOverrides() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ColorPrefs(context)
        assertEquals(ColorMode.THEME_MATCHED, prefs.mode)
        prefs.mode = ColorMode.ORIGINAL
        prefs.setOverride(5L, argb(0xFF39FF5A))
        val again = ColorPrefs(context)
        assertEquals(ColorMode.ORIGINAL, again.mode)
        assertEquals(mapOf(5L to argb(0xFF39FF5A)), again.overrides())
        again.setOverride(5L, null)
        assertEquals(emptyMap<Long, Int>(), ColorPrefs(context).overrides())
    }
}
