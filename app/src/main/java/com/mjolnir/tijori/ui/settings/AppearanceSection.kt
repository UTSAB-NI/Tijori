package com.mjolnir.tijori.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.ui.components.SettingsRow
import com.mjolnir.tijori.ui.components.SettingsSectionHeader
import com.mjolnir.tijori.ui.theme.Accent
import com.mjolnir.tijori.ui.theme.AppearancePrefs
import com.mjolnir.tijori.ui.theme.HomeSection
import com.mjolnir.tijori.ui.theme.ThemeMode
import com.mjolnir.tijori.ui.theme.accentSwatch
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AppearanceViewModel @Inject constructor(private val prefs: AppearancePrefs) : ViewModel() {
    val themeMode = prefs.themeMode
    val accent = prefs.accent
    val homeOrder = prefs.homeOrder
    val homeHidden = prefs.homeHidden

    fun setThemeMode(mode: ThemeMode) = prefs.setThemeMode(mode)
    fun setAccent(accent: Accent) = prefs.setAccent(accent)
    fun setHomeSectionHidden(section: HomeSection, hidden: Boolean) = prefs.setHomeSectionHidden(section, hidden)

    /** Moves [section] one place up or down in the Home order; a no-op at the ends. */
    fun moveHomeSection(section: HomeSection, delta: Int) {
        val order = homeOrder.value
        val from = order.indexOf(section)
        val to = from + delta
        if (from < 0 || to !in order.indices) return
        prefs.setHomeOrder(order.toMutableList().apply { add(to, removeAt(from)) })
    }
}

private enum class AppearanceDialog { Theme, Accent, Home }

/** Settings block: theme (system, light, dark, true black), accent colour, and which Home sections show and in what order. */
@Composable
fun AppearanceSection(viewModel: AppearanceViewModel = hiltViewModel()) {
    val mode by viewModel.themeMode.collectAsStateWithLifecycle()
    val accent by viewModel.accent.collectAsStateWithLifecycle()
    val order by viewModel.homeOrder.collectAsStateWithLifecycle()
    val hidden by viewModel.homeHidden.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<AppearanceDialog?>(null) }

    SettingsSectionHeader("Appearance")
    SettingsRow(
        headlineContent = { Text("Theme") },
        supportingContent = { Text(mode.label) },
        onClick = { dialog = AppearanceDialog.Theme },
    )
    SettingsRow(
        headlineContent = { Text("Accent colour") },
        supportingContent = { Text(accent.label) },
        trailingContent = { Swatch(accentSwatch(accent), selected = false) },
        onClick = { dialog = AppearanceDialog.Accent },
    )
    SettingsRow(
        headlineContent = { Text("Home layout") },
        supportingContent = {
            val shown = order.filter { it !in hidden }
            Text(if (shown.isEmpty()) "Only categories" else shown.joinToString(", ") { it.label })
        },
        onClick = { dialog = AppearanceDialog.Home },
    )

    when (dialog) {
        AppearanceDialog.Theme -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Theme") },
            text = {
                Column {
                    ThemeMode.entries.forEach { m ->
                        val select = { viewModel.setThemeMode(m); dialog = null }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().selectable(selected = m == mode, onClick = select, role = Role.RadioButton),
                        ) {
                            RadioButton(selected = m == mode, onClick = null, modifier = Modifier.padding(end = 12.dp))
                            Column(Modifier.padding(vertical = 8.dp)) {
                                Text(m.label)
                                if (m == ThemeMode.Black) {
                                    Text(
                                        "Pure black backgrounds, easier on OLED screens.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close") } },
        )
        AppearanceDialog.Accent -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Accent colour") },
            text = { AccentPicker(selected = accent, onSelect = { viewModel.setAccent(it); dialog = null }) },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close") } },
        )
        AppearanceDialog.Home -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Home layout") },
            text = {
                Column {
                    Text(
                        "Choose which blocks Home shows and their order. The category and person list is always there.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    order.forEachIndexed { index, section ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = section !in hidden,
                                onCheckedChange = { viewModel.setHomeSectionHidden(section, !it) },
                                modifier = Modifier.padding(end = 12.dp),
                            )
                            Text(section.label, modifier = Modifier.weight(1f))
                            IconButton(onClick = { viewModel.moveHomeSection(section, -1) }, enabled = index > 0) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move ${section.label} up")
                            }
                            IconButton(onClick = { viewModel.moveHomeSection(section, 1) }, enabled = index < order.lastIndex) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move ${section.label} down")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Done") } },
        )
        null -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentPicker(selected: Accent, onSelect: (Accent) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Accent.entries.forEach { a ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.RadioButton) { onSelect(a) }
                    .semantics { contentDescription = a.label + if (a == selected) ", selected" else "" }
                    .padding(8.dp),
            ) {
                Swatch(accentSwatch(a), selected = a == selected, size = 44.dp)
                Text(a.label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun Swatch(color: Color, selected: Boolean, size: androidx.compose.ui.unit.Dp = 24.dp) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
            .border(BorderStroke(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(size / 2))
    }
}
