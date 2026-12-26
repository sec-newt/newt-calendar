package io.github.secnewt.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.secnewt.calendar.colors.ColorMode
import io.github.secnewt.calendar.colors.needsRing
import io.github.secnewt.calendar.colors.resolveColors
import io.github.secnewt.calendar.colors.textOn
import io.github.secnewt.calendar.data.CalendarInfo
import io.github.secnewt.calendar.editor.pickCalendar
import io.github.secnewt.ui.NewtButton
import io.github.secnewt.ui.NewtChoice
import kotlin.math.max
import kotlin.math.min

private val ColorMode.label get() = when (this) {
    ColorMode.THEME_MATCHED -> "Match the theme"
    ColorMode.ORIGINAL -> "Original colors"
}

/**
 * Which view the app opens on, which calendar new events go in, and calendar colors: match the theme or keep each calendar's own color, and a pick per calendar
 * (the theme's colors plus the calendar's original). Picks stay on this phone only.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    calendars: List<CalendarInfo>,
    mode: ColorMode,
    overrides: Map<Long, Int>,
    onMode: (ColorMode) -> Unit,
    onOverride: (Long, Int?) -> Unit,
    onBack: () -> Unit,
    startTab: Tab = Tab.MONTH,
    onStartTab: (Tab) -> Unit = {},
    defaultCalendar: Long? = null,
    onDefaultCalendar: (Long) -> Unit = {},
) {
    val palette = themePalette()
    val resolved = resolveColors(calendars.associate { it.id to it.color }, mode, palette, overrides)
    // Top bar: ← and the title, staying put while the settings scroll.
    Column {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
            Text("Settings", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FieldLabel("Opens on")
            NewtChoice(
                Tab.entries,
                startTab,
                { it.label },
                onStartTab,
                Modifier.fillMaxWidth(),
                explanation = "The view the app shows when you open it.",
            )

            val writable = calendars.filter { it.writable }
            if (writable.size > 1) {
                FieldLabel("New events go in")
                CalendarField(writable, (pickCalendar(writable, defaultCalendar) ?: writable.first()).id, resolved, onDefaultCalendar)
                Text(
                    "The calendar a new event starts in, including events added from other apps and files. You can still change it on each event.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }

            FieldLabel("Calendar colors")
            NewtChoice(
                ColorMode.entries,
                mode,
                { it.label },
                onMode,
                Modifier.fillMaxWidth(),
                explanation = "Match the theme swaps each calendar's color for the nearest one that suits this theme.",
            )
            Text(
                "Pick a color for one calendar below. Picks are kept on this phone only.",
                style = MaterialTheme.typography.bodyLarge,
            )

            for (calendar in calendars) {
                val picked = overrides[calendar.id]
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CalendarTag(calendar.name, resolved[calendar.id] ?: calendar.color, Modifier.semantics { heading() })
                    FlowRow(
                        Modifier.selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val choices = (palette.map { it to colorName(it) } + (calendar.color to "original ${colorName(calendar.color)}"))
                        for ((color, name) in choices) {
                            Swatch(color, picked == color, "${calendar.name}: $name") { onOverride(calendar.id, color) }
                        }
                    }
                    if (picked != null) {
                        NewtButton(
                            "Reset",
                            { onOverride(calendar.id, null) },
                            Modifier.semantics { contentDescription = "Reset ${calendar.name} to the automatic color" },
                        )
                    }
                }
            }
        }
    }
}

/** A round color button, 52dp, with a check and a thick ring when picked. */
@Composable
private fun Swatch(color: Int, picked: Boolean, spoken: String, onPick: () -> Unit) {
    val background = MaterialTheme.colorScheme.background
    val ring = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .size(52.dp)
            .then(if (picked) Modifier.border(4.dp, ring, CircleShape) else Modifier)
            .padding(if (picked) 7.dp else 4.dp)
            .then(if (needsRing(color, background.toArgb())) Modifier.border(2.dp, ring, CircleShape) else Modifier)
            .background(Color(color), CircleShape)
            .selectable(selected = picked, role = Role.RadioButton, onClick = onPick)
            .semantics {
                contentDescription = spoken
                stateDescription = if (picked) "Picked" else "Not picked"
            },
        contentAlignment = Alignment.Center,
    ) {
        if (picked) Icon(Icons.Filled.Check, contentDescription = null, tint = Color(textOn(color)))
    }
}

/** A plain name for a color, by hue, so TalkBack can say which swatch is which. */
internal fun colorName(argb: Int): String {
    val r = (argb shr 16 and 0xFF) / 255f
    val g = (argb shr 8 and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val hi = max(r, max(g, b))
    val d = hi - min(r, min(g, b))
    if (d < 0.12f) return if (hi > 0.6f) "grey" else "dark grey"
    val hue = when (hi) {
        r -> 60 * (((g - b) / d + 6) % 6)
        g -> 60 * ((b - r) / d + 2)
        else -> 60 * ((r - g) / d + 4)
    }
    return when {
        hue < 15 -> "red"
        hue < 30 -> "orange"
        hue < 50 -> "amber"
        hue < 70 -> "yellow"
        hue < 165 -> "green"
        hue < 205 -> "cyan"
        hue < 255 -> "blue"
        hue < 295 -> "purple"
        hue < 335 -> "pink"
        else -> "red"
    }
}
