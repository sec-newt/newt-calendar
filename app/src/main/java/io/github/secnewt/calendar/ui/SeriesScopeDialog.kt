package io.github.secnewt.calendar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.secnewt.calendar.data.SeriesScope
import io.github.secnewt.ui.NewtButton
import io.github.secnewt.ui.NewtPrimaryButton
import io.github.secnewt.ui.NewtTone

/**
 * For a repeating event: which dates a change (or a delete, when [deleting]) applies to.
 * The buttons say it in words; there is no default, so nothing happens to the whole series by accident.
 */
@Composable
fun SeriesScopeDialog(date: String, deleting: Boolean, onPick: (SeriesScope) -> Unit, onCancel: () -> Unit) {
    val verb = if (deleting) "Delete" else "Change"
    val tone = if (deleting) NewtTone.Danger else NewtTone.Info
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("$verb which dates?", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("This event repeats. You opened the one on $date.", style = MaterialTheme.typography.titleMedium)
                NewtPrimaryButton("Only this one", { onPick(SeriesScope.ONLY_THIS) }, Modifier.fillMaxWidth(), tone = tone)
                NewtPrimaryButton("This and following", { onPick(SeriesScope.THIS_AND_FOLLOWING) }, Modifier.fillMaxWidth(), tone = tone)
                NewtPrimaryButton("All", { onPick(SeriesScope.ALL) }, Modifier.fillMaxWidth(), tone = tone)
            }
        },
        confirmButton = {},
        dismissButton = { NewtButton("Cancel", onCancel) },
    )
}

/**
 * "Delete Dentist?" for an event that doesn't repeat, or for a whole series opened without
 * a date ([repeats]), when the dialog says every date goes.
 */
@Composable
fun ConfirmDeleteDialog(title: String, onDelete: () -> Unit, onCancel: () -> Unit, repeats: Boolean = false) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Delete “${title.ifBlank { "this event" }}”?", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Text(
                (if (repeats) "This event repeats: every date of it is removed. " else "") +
                    "It is removed from the calendar on every device that syncs it.",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        confirmButton = { NewtPrimaryButton("Delete", onDelete, tone = NewtTone.Danger) },
        dismissButton = { NewtButton("Cancel", onCancel) },
    )
}
