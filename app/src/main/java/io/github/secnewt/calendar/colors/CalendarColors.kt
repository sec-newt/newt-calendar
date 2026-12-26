package io.github.secnewt.calendar.colors

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class ColorMode { THEME_MATCHED, ORIGINAL }

/**
 * Each theme's calendar colors. The first entry is the blue/cyan that grey calendars get.
 * Which one applies: Black ICE with the terminal look, Tokyo Night when clean and dark,
 * Tokyo Night Day when the phone is light.
 */
object Palettes {
    /** From the Black ICE design table. Violet and magenta can't hold 7:1 text; see [holdsText]. */
    val blackIce: List<Int> = listOf(
        0xFF00F0FF,
        0xFF39FF5A,
        0xFFA855FF,
        0xFFFF2BD6,
        0xFFFFB340,
        0xFFFF8494,
        0xFFF5E900,
    ).map { it.toInt() }

    val tokyoNight: List<Int> = listOf(
        0xFF85ABF8,
        0xFFBB9AF7,
        0xFF7DCFFF,
        0xFF9ECE6A,
        0xFFFF7A93,
        0xFFE0AF68,
        0xFFFF9E64,
    ).map { it.toInt() }

    /**
     * NewtDay's blue, purple, teal and red, plus a green, amber and orange darkened to match.
     * Every one holds white text at 7:1 or more and stands out from the light background.
     */
    val tokyoNightDay: List<Int> = listOf(
        0xFF1A43A3,
        0xFF5E33B0,
        0xFF00597A,
        0xFF2F5E14,
        0xFF94102A,
        0xFF6E4C00,
        0xFF8F3A00,
    ).map { it.toInt() }
}

private const val GREY_SATURATION = 0.15f

/** Hue in degrees (0..360) and saturation (0..1), HSV style. */
private fun hueSat(argb: Int): Pair<Float, Float> {
    val r = (argb shr 16 and 0xFF) / 255f
    val g = (argb shr 8 and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val hi = max(r, max(g, b))
    val lo = min(r, min(g, b))
    val d = hi - lo
    val sat = if (hi == 0f) 0f else d / hi
    if (d == 0f) return 0f to sat
    val hue = when (hi) {
        r -> 60f * (((g - b) / d) % 6f)
        g -> 60f * ((b - r) / d + 2f)
        else -> 60f * ((r - g) / d + 4f)
    }
    return (if (hue < 0) hue + 360f else hue) to sat
}

private fun hueDistance(a: Float, b: Float): Float = abs(a - b).let { min(it, 360f - it) }

/** The palette, nearest first: smallest hue distance, ties broken by saturation distance. */
private fun ranked(color: Int, palette: List<Int>): List<Int> {
    val (hue, sat) = hueSat(color)
    if (sat < GREY_SATURATION) return listOf(palette.first()) + ranked(palette.first(), palette).filter { it != palette.first() }
    return palette.sortedWith(
        compareBy<Int> { hueDistance(hueSat(it).first, hue) }.thenBy { abs(hueSat(it).second - sat) },
    )
}

/**
 * Maps each calendar (id → its own color) to the nearest palette color. Calendars are taken
 * in id order, so the result is stable; when the nearest color is taken, the next-nearest
 * unused one is used. With more calendars than colors, the rest share their nearest.
 */
fun themeMatch(originals: Map<Long, Int>, palette: List<Int>): Map<Long, Int> {
    val used = mutableSetOf<Int>()
    return originals.keys.sorted().associateWith { id ->
        val order = ranked(originals.getValue(id), palette)
        val pick = order.firstOrNull { it !in used } ?: order.first()
        used += pick
        pick
    }
}

fun resolveColors(originals: Map<Long, Int>, mode: ColorMode, palette: List<Int>, overrides: Map<Long, Int>): Map<Long, Int> {
    val base = when (mode) {
        ColorMode.THEME_MATCHED -> themeMatch(originals, palette)
        ColorMode.ORIGINAL -> originals
    }
    return base + overrides.filterKeys { it in originals }
}

private fun channel(c: Int): Double {
    val s = c / 255.0
    return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
}

private fun luminance(argb: Int): Double =
    0.2126 * channel(argb shr 16 and 0xFF) + 0.7152 * channel(argb shr 8 and 0xFF) + 0.0722 * channel(argb and 0xFF)

/** WCAG contrast ratio, 1..21. */
fun contrast(a: Int, b: Int): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

private val BLACK = 0xFF000000.toInt()
private val WHITE = 0xFFFFFFFF.toInt()

/** Black or white, whichever has the higher contrast on [background]. */
fun textOn(background: Int): Int = if (contrast(BLACK, background) >= contrast(WHITE, background)) BLACK else WHITE

/**
 * Whether [color] can be a tag's fill with text on it at 7:1. Mid-tones can't (no text color
 * gets past about 4.6:1 on them), so the tag shows a dot and the name in the normal text color.
 */
fun holdsText(color: Int): Boolean = contrast(textOn(color), color) >= 7.0

/** A dot this close to the background gets an outline ring. */
fun needsRing(dot: Int, background: Int): Boolean = contrast(dot, background) < 3.0
