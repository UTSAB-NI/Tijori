package com.mjolnir.tijori.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.theme.TijoriTheme

private const val DisabledAlpha = 0.38f

@Composable
fun SettingsSectionHeader(text: String, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    Text(
        text,
        modifier = modifier.padding(horizontal = spacing.lg, vertical = spacing.sm),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

/**
 * A settings list row. When [onClick] is non-null the whole row is clickable while [enabled].
 * A disabled row fades to a dimmed alpha; the alpha is read in the graphics layer, so the
 * animation does not recompose.
 */
@Composable
fun SettingsRow(
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val alpha = animateFloatAsState(
        targetValue = if (enabled) 1f else DisabledAlpha,
        animationSpec = TijoriMotion.effects(),
        label = "settingsRowAlpha",
    )
    ListItem(
        headlineContent = headlineContent,
        modifier = modifier
            .graphicsLayer { this.alpha = alpha.value }
            .then(
                if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier,
            ),
        supportingContent = supportingContent,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

/** A row that toggles as a single switch: one semantics node with [Role.Switch]. */
@Composable
fun SwitchSettingsRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    SettingsRow(
        headlineContent = { Text(title) },
        modifier = modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        ),
        supportingContent = { Text(subtitle) },
        // The row owns interactivity, disabled semantics and the single dimming (animated alpha),
        // so the visual Switch stays enabled to avoid being dimmed a second time.
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        enabled = enabled,
    )
}

@Preview(showBackground = true)
@Composable
private fun SettingsRowPreview() {
    TijoriTheme {
        Column {
            SettingsSectionHeader("Security")
            SwitchSettingsRow(
                title = "Block screenshots",
                subtitle = "Hide content in recents",
                checked = true,
                onCheckedChange = {},
            )
            SettingsRow(
                headlineContent = { Text("Change PIN") },
                onClick = {},
                supportingContent = { Text("Update your unlock PIN") },
                enabled = false,
            )
        }
    }
}
