package com.mjolnir.tijori.ui.organize

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.mjolnir.tijori.domain.rules.NameCheck
import com.mjolnir.tijori.ui.components.BackNavigationIcon
import com.mjolnir.tijori.ui.components.SettingsRow
import com.mjolnir.tijori.ui.components.StatusMessage
import com.mjolnir.tijori.ui.components.TijoriTopBar
import com.mjolnir.tijori.ui.entries.shared.PersonAvatar
import com.mjolnir.tijori.ui.theme.TijoriTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PeopleViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val flow by viewModel.deleteFlow.collectAsStateWithLifecycle()
    // Editing target: null = dialog closed, "" = new person, otherwise the person id.
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val spacing = TijoriTheme.spacing

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TijoriTopBar(
                title = { Text("People") },
                navigationIcon = { BackNavigationIcon(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { editingId = "" }) {
                Icon(Icons.Filled.Add, contentDescription = "Add person")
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
                icon = Icons.Filled.Person,
                title = "No people",
                modifier = contentModifier,
                supportingContent = { Text("Add the people whose documents you keep.") },
            )
            else -> LazyColumn(
                modifier = contentModifier,
                contentPadding = PaddingValues(bottom = spacing.xxl + spacing.xxl + spacing.lg),
            ) {
                items(state.rows, key = { it.person.id }) { row ->
                    PersonListRow(
                        row = row,
                        onEdit = { editingId = row.person.id },
                        onDelete = { viewModel.requestDelete(row) },
                    )
                }
            }
        }
    }

    editingId?.let { id ->
        val editing = state.rows.firstOrNull { it.person.id == id }?.person
        NameDialog(
            title = if (editing == null) "New person" else "Rename person",
            initialName = editing?.name.orEmpty(),
            validate = { raw -> validatePersonName(raw, state.rows.map { it.person }, editing?.name) },
            onSave = { name ->
                viewModel.save(editing?.id, name)
                editingId = null
            },
            onDismiss = { editingId = null },
        )
    }

    val others = remember(state.rows, flow) {
        val subjectId = (flow as? DeleteFlow.PickTarget)?.subject?.id
        state.rows.filter { it.person.id != subjectId }.map { DeleteSubject(it.person.id, it.person.name) }
    }
    DeleteFlowDialogs(
        flow = flow,
        noun = "person",
        blockedText = { subject, count ->
            "${subject.name} owns $count ${entriesWord(count)}. Reassign them to someone else to delete this person."
        },
        confirmText = { "Delete \"${it.name}\"? This cannot be undone." },
        moveLabel = "Reassign all to",
        moveConfirmLabel = "Reassign and delete",
        targets = others,
        onConfirmDelete = viewModel::confirmDelete,
        onBeginMove = viewModel::beginMove,
        onSelectTarget = viewModel::selectTarget,
        onConfirmMove = viewModel::confirmMove,
        onCancel = viewModel::cancelDelete,
    )
}

@Composable
private fun PersonListRow(
    row: PersonRow,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val person = row.person
    var menuOpen by remember { mutableStateOf(false) }
    SettingsRow(
        headlineContent = { Text(person.name) },
        modifier = modifier,
        onClick = onEdit,
        supportingContent = {
            Text(
                buildString {
                    append(row.entryCount).append(' ').append(entriesWord(row.entryCount))
                    if (person.isMe) append(" - You, can't be deleted")
                },
            )
        },
        leadingContent = { PersonAvatar(name = person.name) },
        trailingContent = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Actions for ${person.name}")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        },
                    )
                    if (canDeletePerson(person)) {
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        },
    )
}

/** Add/rename dialog with live name validation; shared by People and Folders. */
@Composable
internal fun NameDialog(
    title: String,
    initialName: String,
    validate: (String) -> NameCheck,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var touched by rememberSaveable { mutableStateOf(false) }
    val check = validate(name)
    val error = if (touched) nameErrorMessage(check) else null
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    touched = true
                },
                label = { Text("Name") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    touched = true
                    if (check is NameCheck.Valid) onSave(check.name)
                },
                enabled = check is NameCheck.Valid,
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
