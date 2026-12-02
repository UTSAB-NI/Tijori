package com.mjolnir.tijori.ui.organize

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
        NameDialog(
            title = if (editing == null) "New folder" else "Rename folder",
            initialName = editing?.name.orEmpty(),
            validate = { raw -> validateFolderName(raw, state.rows.map { it.folder }, editing?.name) },
            onSave = { name ->
                viewModel.save(editing?.id, name)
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
        supportingContent = { Text("${row.entryCount} ${entriesWord(row.entryCount)}") },
        leadingContent = {
            Icon(
                Icons.Filled.Place,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Actions for ${row.folder.name}")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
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
