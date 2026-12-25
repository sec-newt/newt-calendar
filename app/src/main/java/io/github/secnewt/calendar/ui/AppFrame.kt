package io.github.secnewt.calendar.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.secnewt.ui.newtContainerColor
import kotlin.math.abs

enum class Tab(val label: String) { MONTH("Month"), AGENDA("Agenda"), DAY("Day") }

/**
 * The frame around the views: just the floating "+" ([fab]). Each view draws its own title
 * row and puts the ☰ menu ([ViewMenu]) at its start, so no row is spent on a tab bar.
 */
@Composable
fun AppFrame(fab: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Scaffold(containerColor = newtContainerColor(), floatingActionButton = fab) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) { content() }
    }
}

/**
 * ☰, the app's menu: the three views (the open one ticked), Go to today, and Settings.
 * TalkBack reads it as "Menu, Month view".
 */
@Composable
fun ViewMenu(tab: Tab, onTab: (Tab) -> Unit, onToday: () -> Unit, onSettings: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        RoundIconButton(Icons.Filled.Menu, "Menu, ${tab.label} view", { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (t in Tab.entries) {
                MenuItem(t.label, if (t == tab) Icons.Filled.Check else null, Modifier.semantics { selected = t == tab }) {
                    open = false
                    onTab(t)
                }
            }
            HorizontalDivider()
            MenuItem("Go to today", Icons.Filled.DateRange) {
                open = false
                onToday()
            }
            MenuItem("Settings", Icons.Filled.Settings) {
                open = false
                onSettings()
            }
        }
    }
}

@Composable
internal fun MenuItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        // A blank space where there's no icon, so the words line up.
        leadingIcon = { if (icon != null) Icon(icon, null) else Box(Modifier.padding(12.dp)) },
    )
}

/** One item of a ⋮ menu: its words, and a standard icon when one fits. */
class MoreAction(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector?, val onClick: () -> Unit)

/** ⋮, a screen's less-used actions. [description] is what TalkBack calls the button. */
@Composable
fun MoreMenu(description: String, actions: List<MoreAction>) {
    var open by remember { mutableStateOf(false) }
    Box {
        RoundIconButton(Icons.Filled.MoreVert, description, { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (a in actions) {
                MenuItem(a.label, a.icon) {
                    open = false
                    a.onClick()
                }
            }
        }
    }
}

/**
 * Left/right swipe: a drag of 80dp or more calls [onSwipe] with forward = true for a swipe
 * to the left (the next month or day), the way a page turns.
 */
@Composable
fun Modifier.swipeToTurn(onSwipe: (forward: Boolean) -> Unit): Modifier {
    val distance = with(LocalDensity.current) { 80.dp.toPx() }
    return pointerInput(Unit) {
        var dragged = 0f
        detectHorizontalDragGestures(
            onDragStart = { dragged = 0f },
            onDragEnd = { if (abs(dragged) > distance) onSwipe(dragged < 0) },
            onHorizontalDrag = { _, amount -> dragged += amount },
        )
    }
}
