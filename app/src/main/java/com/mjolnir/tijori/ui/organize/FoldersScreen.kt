package com.mjolnir.tijori.ui.organize

import androidx.compose.foundation.layout.size
import com.mjolnir.tijori.ui.entries.shared.folderIcon
import com.mjolnir.tijori.ui.entries.shared.categoryColors
import com.mjolnir.tijori.ui.entries.shared.DEFAULT_FOLDER_COLOR_KEY
import com.mjolnir.tijori.ui.entries.shared.CategoryColorKeys
import com.mjolnir.tijori.ui.entries.shared.CategoryIconKeys
import com.mjolnir.tijori.ui.components.IconChip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.mjolnir.tijori.domain.rules.NameCheck
import com.mjolnir.tijori.domain.rules.NAME_PREFIX_MAX
import com.mjolnir.tijori.domain.model.Folder
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.ui.components.BackNavigationIcon
import com.mjolnir.tijori.ui.components.ConfirmDialog
import com.mjolnir.tijori.ui.components.DialogTone
import com.mjolnir.tijori.ui.components.SettingsRow
import com.mjolnir.tijori.ui.components.StatusMessage
import com.mjolnir.tijori.ui.components.TijoriTopBar
import com.mjolnir.tijori.ui.theme.TijoriTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FoldersViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pending by viewModel.pendingDelete.collectAsStateWithLifecycle()
    // Editing target: null = dialog closed, "" = new folder, otherwise the folder id.
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val spacing = TijoriTheme.spacing

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TijoriTopBar(
                title = { Text("Folders") },
                navigationIcon = { BackNavigationIcon(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { editingId = "" }) {
                Icon(Icons.Filled.Add, contentDescription = "Add folder")
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        val contentModifier = Modifier
            .padding(padding)
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
        when {
            !state.loaded -> Box(contentModifier)
            state.rows.isEmpty() -> StatusMessage(
                icon = Icons.Filled.Info,
                title = "No folders",
                modifier = contentModifier,
                supportingContent = { Text("Folders group related documents, like a trip or a tax year.") },
            )
            else -> LazyColumn(
                modifier = contentModifier,
                contentPadding = PaddingValues(bottom = spacing.xxl + spacing.xxl + spacing.lg),
            ) {
                items(state.rows, key = { it.folder.id }) { row ->
                    FolderListRow(
                        row = row,
                        onEdit = { editingId = row.folder.id },
                        onDelete = { viewModel.requestDelete(row) },
                    )
                }
            }
        }
    }

    editingId?.let { id ->
        val editing = state.rows.firstOrNull { it.folder.id == id }?.folder
        FolderDialog(
            title = if (editing == null) "New folder" else "Edit folder",
            initial = editing,
            validate = { raw -> validateFolderName(raw, state.rows.map { it.folder }, editing?.name) },
            onSave = { name, prefix, day, iconKey, colorKey ->
                viewModel.save(editing?.id, name, prefix, day, iconKey, colorKey)
                editingId = null
            },
            onDismiss = { editingId = null },
        )
    }

    (pending as? DeleteFlow.Confirm)?.let { confirm ->
        val count = state.rows.firstOrNull { it.folder.id == confirm.subject.id }?.entryCount ?: 0
        ConfirmDialog(
            title = "Delete folder?",
            text = {
                Text(
                    if (count == 0) {
                        "Delete \"${confirm.subject.name}\"? No entries are in it."
                    } else {
                        "Delete \"${confirm.subject.name}\"? $count ${entriesWord(count)} will no longer be " +
                            "in a folder. The ${entriesWord(count)} will not be deleted."
                    },
                )
            },
            confirmLabel = "Delete",
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::cancelDelete,
            tone = DialogTone.Destructive,
        )
    }
}

@Composable
private fun FolderListRow(
    row: FolderRow,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    SettingsRow(
        headlineContent = { Text(row.folder.name) },
        modifier = modifier,
        onClick = onEdit,
        supportingContent = {
            val reminder = row.folder.reminderDay?.let { " \u00B7 reminder on day $it" }.orEmpty()
            Text("${row.entryCount} ${entriesWord(row.entryCount)}$reminder")
        },
        leadingContent = {
            val colors = categoryColors(row.folder.colorKey.ifEmpty { DEFAULT_FOLDER_COLOR_KEY })
            IconChip(folderIcon(row.folder.iconKey), colors.container, colors.content, size = 40.dp)
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Actions for ${row.folder.name}")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        },
    )
}

/** Create/edit dialog of a folder: name, optional name prefix for generated document names, optional monthly reminder. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderDialog(
    title: String,
    initial: Folder?,
    validate: (String) -> NameCheck,
    onSave: (name: String, prefix: String, reminderDay: Int?, iconKey: String, colorKey: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var prefix by rememberSaveable { mutableStateOf(initial?.namePrefix.orEmpty()) }
    var dayText by rememberSaveable { mutableStateOf(initial?.reminderDay?.toString().orEmpty()) }
    var iconKey by rememberSaveable { mutableStateOf(initial?.iconKey.orEmpty()) }
    var colorKey by rememberSaveable { mutableStateOf(initial?.colorKey.orEmpty()) }
    var touched by rememberSaveable { mutableStateOf(false) }
    val check = validate(name)
    val day = dayText.toIntOrNull()
    val dayValid = dayText.isBlank() || day in 1..31
    val error = if (touched) nameErrorMessage(check) else null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(TijoriTheme.spacing.md),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; touched = true },
                    label = { Text("Name") },
                    singleLine = true,
                    isError = error != null,
                    // Always one line tall, so the error appearing does not move the dialog.
                    supportingText = { Text(error ?: " ") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Icon", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(TijoriTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(TijoriTheme.spacing.sm),
                ) {
                    listOf("") .plus(CategoryIconKeys.filter { it != "folder" }).forEach { key ->
                        PickerCell(selected = key == iconKey, description = key.ifEmpty { "folder" }.replace('_', ' '), onClick = { iconKey = key }) {
                            Icon(folderIcon(key), contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                Text("Colour", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(TijoriTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(TijoriTheme.spacing.sm),
                ) {
                    CategoryColorKeys.forEach { key ->
                        val colors = categoryColors(key)
                        val selectedKey = colorKey.ifEmpty { DEFAULT_FOLDER_COLOR_KEY }
                        PickerCell(selected = key == selectedKey, description = key.replace('_', ' '), onClick = { colorKey = key }) {
                            Box(Modifier.size(TijoriTheme.spacing.xl).clip(CircleShape).background(colors.container))
                        }
                    }
                }
                OutlinedTextField(
                    value = prefix,
                    onValueChange = { prefix = it.take(NAME_PREFIX_MAX) },
                    label = { Text("Name prefix (optional)") },
                    singleLine = true,
                    supportingText = { Text("Replaces the category's; {date} sets the date spot") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dayText,
                    onValueChange = { dayText = it.filter(Char::isDigit).take(2) },
                    label = { Text("Monthly reminder day (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = !dayValid,
                    supportingText = {
                        Text(if (dayValid) "Notifies you that day each month" else "Enter a day from 1 to 31")
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    touched = true
                    if (check is NameCheck.Valid && dayValid) onSave(check.name, prefix.trim(), day, iconKey, colorKey)
                },
                enabled = check is NameCheck.Valid && dayValid,
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
