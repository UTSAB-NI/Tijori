package com.mjolnir.tijori.ui.entries.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import com.mjolnir.tijori.data.export.Watermark
import com.mjolnir.tijori.ui.theme.TijoriTheme
import java.time.LocalDate

/**
 * Asks how to share: a watermarked copy (default) saying who it is for and why, or the plain decrypted copy.
 * [onConfirm] gets the watermark purpose text, or null for a plain copy.
 */
@Composable
internal fun ShareOptionsDialog(
    title: String,
    confirmLabel: String,
    extraNote: String?,
    onConfirm: (purpose: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = TijoriTheme.spacing
    var watermark by rememberSaveable { mutableStateOf(true) }
    var purpose by rememberSaveable { mutableStateOf("") }
    val preview = remember(purpose) { Watermark.label(purpose, LocalDate.now()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = watermark, role = Role.Switch, onValueChange = { watermark = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Add a watermark", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Writes who the copy is for across every page and removes file details.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = watermark, onCheckedChange = null)
                }
                if (watermark) {
                    OutlinedTextField(
                        value = purpose,
                        onValueChange = { purpose = it.take(Watermark.MAX_TEXT) },
                        label = { Text("Who is it for, and why?") },
                        placeholder = { Text("For Bank X, loan application") },
                        singleLine = true,
                        supportingText = { Text("Appears as: $preview", maxLines = 2) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    "The copy is readable outside Tijori and Tijori can't protect it once it leaves the app." +
                        (extraNote?.let { " $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(if (watermark) purpose else null) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
