package com.mjolnir.tijori.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.mjolnir.tijori.ui.theme.TijoriTheme

/** Semantic tone of a [ConfirmDialog]'s confirm button. */
enum class DialogTone { Default, Destructive }

@Composable
fun ConfirmDialog(
    title: String,
    text: @Composable () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissLabel: String = "Cancel",
    tone: DialogTone = DialogTone.Default,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(title) },
        text = text,
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = when (tone) {
                    DialogTone.Default -> ButtonDefaults.textButtonColors()
                    DialogTone.Destructive -> ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    )
                },
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel) } },
    )
}

@Preview
@Composable
private fun ConfirmDialogPreview() {
    TijoriTheme {
        ConfirmDialog(
            title = "Delete document?",
            text = { Text("This cannot be undone.") },
            confirmLabel = "Delete",
            onConfirm = {},
            onDismiss = {},
            tone = DialogTone.Destructive,
        )
    }
}
