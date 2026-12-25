package io.github.secnewt.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.secnewt.calendar.colors.Palettes
import io.github.secnewt.calendar.colors.holdsText
import io.github.secnewt.calendar.colors.needsRing
import io.github.secnewt.calendar.colors.textOn
import io.github.secnewt.ui.terminalLook
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Fixed English words and 24-hour times, the same on every phone. */
object Words {
    private val TIME = DateTimeFormatter.ofPattern("HH:mm")

    fun time(millis: Long, zone: ZoneId): String = Instant.ofEpochMilli(millis).atZone(zone).format(TIME)
    fun time(t: LocalDateTime): String = t.format(TIME)

    fun day(d: DayOfWeek): String = d.getDisplayName(TextStyle.FULL, Locale.US)
    fun shortDay(d: DayOfWeek): String = d.getDisplayName(TextStyle.SHORT, Locale.US)
    fun month(d: LocalDate): String = d.month.getDisplayName(TextStyle.FULL, Locale.US)
    fun shortMonth(d: LocalDate): String = d.month.getDisplayName(TextStyle.SHORT, Locale.US)

    /** "Fri 18 Dec". */
    fun shortDate(d: LocalDate): String = "${shortDay(d.dayOfWeek)} ${d.dayOfMonth} ${shortMonth(d)}"

    /** "Friday 18 December". */
    fun longDate(d: LocalDate): String = "${day(d.dayOfWeek)} ${d.dayOfMonth} ${month(d)}"

    fun events(n: Int): String = when (n) {
        0 -> "no events";
        1 -> "1 event";
        else -> "$n events"
    }
}

/** The calendar colors that fit the theme showing: Black ICE, Tokyo Night, or Tokyo Night Day. */
@Composable
fun themePalette(): List<Int> = when {
    terminalLook() -> Palettes.blackIce
    MaterialTheme.colorScheme.background.luminance() < 0.5f -> Palettes.tokyoNight
    else -> Palettes.tokyoNightDay
}

/** A solid dot in a calendar's color, ringed when it would vanish into [on]. */
@Composable
fun CalendarDot(color: Int, on: Color, size: Dp = 12.dp, modifier: Modifier = Modifier) {
    val ring = needsRing(color, on.toArgb())
    Box(
        modifier
            .size(size)
            .then(if (ring) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
            .background(Color(color), CircleShape),
    )
}

/**
 * A calendar's name with its color. Filled when black or white text reaches 7:1 on the
 * color; otherwise a dot and the name in the normal text color, so the name always reads.
 */
@Composable
fun CalendarTag(name: String, color: Int, modifier: Modifier = Modifier) {
    if (holdsText(color)) {
        Text(
            name,
            modifier = modifier
                .background(Color(color), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            color = Color(textOn(color)),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
        )
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CalendarDot(color, MaterialTheme.colorScheme.background, size = 14.dp)
            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/** A round 56dp icon button for universal icons (‹ › ⚙ +); TalkBack reads [description]. */
@Composable
fun RoundIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Box(
        modifier
            .size(56.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
            .clip(CircleShape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = null, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(28.dp))
    }
}

/** The floating "+" that adds an event, filled with the Newt gradient. */
@Composable
fun AddEventButton(date: LocalDate, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    androidx.compose.foundation.layout.Box(
        Modifier
            .size(64.dp)
            .shadow(6.dp, shape)
            .clip(shape)
            .background(io.github.secnewt.ui.newtGradient())
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics { contentDescription = "Add event on ${Words.longDate(date)}" },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Filled.Add,
            contentDescription = null,
            tint = io.github.secnewt.ui.onNewtGradient(),
            modifier = Modifier.size(34.dp),
        )
    }
}

/** Room at the end of a scrolling view so the last row can scroll clear of the "+" button. */
internal val FAB_CLEARANCE = 88.dp
