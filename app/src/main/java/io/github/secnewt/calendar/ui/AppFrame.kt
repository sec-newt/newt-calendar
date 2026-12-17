package io.github.secnewt.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.secnewt.ui.newtGradient
import io.github.secnewt.ui.onNewtGradient
import io.github.secnewt.ui.newtContainerColor

enum class Tab(val label: String) { MONTH("Month"), AGENDA("Agenda"), DAY("Day") }

/** The top bar's three views, each a word plus an icon; the open one is filled. */
@Composable
fun AppFrame(tab: Tab, onTab: (Tab) -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        containerColor = newtContainerColor(),
        topBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (t in Tab.entries) TabButton(t, t == tab, Modifier.weight(1f)) { onTab(t) }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) { content() }
    }
}

/**
 * One view's button: the icon above the word, so each word gets the button's full width and
 * never breaks at big text sizes. The open view is filled with the Newt gradient.
 */
@Composable
private fun TabButton(t: Tab, isOpen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val content = if (isOpen) onNewtGradient() else MaterialTheme.colorScheme.onSurface
    Column(
        modifier
            .heightIn(min = 56.dp)
            .clip(shape)
            .then(
                if (isOpen) Modifier.background(newtGradient())
                else Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, shape),
            )
            .selectable(selected = isOpen, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(t.icon(), contentDescription = null, tint = content)
        Text(
            t.label,
            color = content,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private fun Tab.icon(): ImageVector = when (this) {
    Tab.MONTH -> Icons.Filled.DateRange
    Tab.AGENDA -> Icons.AutoMirrored.Filled.List
    Tab.DAY -> DayIcon
}

/** A calendar page with one day filled in (material-icons-core has no "today" icon). */
private val DayIcon: ImageVector = ImageVector.Builder("Day", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
        // Page with binding tabs
        moveTo(7f, 2f); lineTo(9f, 2f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 2f); lineTo(17f, 2f); lineTo(17f, 4f)
        lineTo(19f, 4f); curveTo(20.1f, 4f, 21f, 4.9f, 21f, 6f); lineTo(21f, 20f); curveTo(21f, 21.1f, 20.1f, 22f, 19f, 22f)
        lineTo(5f, 22f); curveTo(3.9f, 22f, 3f, 21.1f, 3f, 20f); lineTo(3f, 6f); curveTo(3f, 4.9f, 3.9f, 4f, 5f, 4f); lineTo(7f, 4f); close()
        // Hollow page body (even-odd cut) with a filled day square
        moveTo(5f, 9f); lineTo(5f, 20f); lineTo(19f, 20f); lineTo(19f, 9f); close()
        moveTo(8f, 11f); lineTo(13f, 11f); lineTo(13f, 16f); lineTo(8f, 16f); close()
    }
}.build()
