package io.github.secnewt.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.secnewt.ui.newtGradient
import io.github.secnewt.ui.onNewtGradient
import io.github.secnewt.ui.newtContainerColor

enum class Tab(val label: String) { MONTH("Month"), AGENDA("Agenda"), DAY("Day") }

/**
 * The top bar: the three views as one slim switcher (words, since there is no universal
 * icon for each), and ⚙ for Settings. [fab] is the floating "+", bottom right.
 */
@Composable
fun AppFrame(
    tab: Tab,
    onTab: (Tab) -> Unit,
    onSettings: () -> Unit,
    fab: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Scaffold(
        containerColor = newtContainerColor(),
        floatingActionButton = fab,
        topBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
                        .padding(3.dp)
                        .selectableGroup(),
                ) {
                    for (t in Tab.entries) TabButton(t, t == tab, Modifier.weight(1f)) { onTab(t) }
                }
                RoundIconButton(Icons.Filled.Settings, "Settings", onSettings)
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) { content() }
    }
}

/** One view in the switcher: the word, filled with the Newt gradient when open. */
@Composable
private fun TabButton(t: Tab, isOpen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .then(if (isOpen) Modifier.background(newtGradient()) else Modifier)
            .selectable(selected = isOpen, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        // The words grow with the phone's text size up to 1.7×; past that, three of them and
        // the ⚙ can't share one line, and breaking "Agenda" is worse than stopping there.
        val scale = LocalDensity.current.fontScale
        Text(
            t.label,
            color = if (isOpen) onNewtGradient() else MaterialTheme.colorScheme.onSurface,
            fontSize = (17f * scale.coerceAtMost(TAB_MAX_GROWTH) / scale).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private const val TAB_MAX_GROWTH = 1.7f
