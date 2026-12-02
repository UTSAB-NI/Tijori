package com.mjolnir.tijori.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import com.mjolnir.tijori.ui.theme.TijoriTheme

/**
 * Centered empty/error/status message. The caller supplies size (typically `fillMaxSize()`).
 * An absent slot emits no node and no spacing.
 */
@Composable
fun StatusMessage(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    supportingContent: (@Composable () -> Unit)? = null,
    actionContent: (@Composable () -> Unit)? = null,
) {
    val spacing = TijoriTheme.spacing
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            title,
            modifier = Modifier.padding(top = spacing.md),
            style = MaterialTheme.typography.titleMedium,
        )
        if (supportingContent != null) {
            Column(
                modifier = Modifier.padding(top = spacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { supportingContent() }
        }
        if (actionContent != null) {
            Column(
                modifier = Modifier.padding(top = spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { actionContent() }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StatusMessagePreview() {
    TijoriTheme {
        StatusMessage(
            icon = Icons.Filled.Lock,
            title = "Nothing here yet",
            modifier = Modifier.fillMaxSize(),
            supportingContent = { Text("Add your first document.") },
            actionContent = { Button(onClick = {}) { Text("Add") } },
        )
    }
}
