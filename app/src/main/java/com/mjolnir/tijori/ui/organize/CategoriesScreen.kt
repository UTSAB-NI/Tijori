package com.mjolnir.tijori.ui.organize

import com.mjolnir.tijori.domain.rules.NAME_PREFIX_MAX
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.rules.NameCheck
import com.mjolnir.tijori.ui.components.BackNavigationIcon
import com.mjolnir.tijori.ui.components.ConfirmDialog
import com.mjolnir.tijori.ui.components.DialogTone
import com.mjolnir.tijori.ui.components.SettingsRow
import com.mjolnir.tijori.ui.components.StatusMessage
import com.mjolnir.tijori.ui.components.SwitchSettingsRow
import com.mjolnir.tijori.ui.components.TijoriTopBar
import com.mjolnir.tijori.ui.entries.shared.CategoryColorKeys
import com.mjolnir.tijori.ui.entries.shared.CategoryIconKeys
import com.mjolnir.tijori.ui.entries.shared.SelectField
import com.mjolnir.tijori.ui.entries.shared.categoryColors
import com.mjolnir.tijori.ui.entries.shared.categoryIcon
import com.mjolnir.tijori.ui.theme.TijoriTheme

private const val HiddenAlpha = 0.6f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    onFieldsClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val flow by viewModel.deleteFlow.collectAsStateWithLifecycle()
    // Editing target: null = dialog closed, "" = new category, otherwise the category id.
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val spacing = TijoriTheme.spacing

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TijoriTopBar(
                title = { Text("Categories") },
                navigationIcon = { BackNavigationIcon(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { editingId = "" }) {
                Icon(Icons.Filled.Add, contentDescription = "Add category")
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
                title = "No categories",
                modifier = contentModifier,
                supportingContent = { Text("Add a category to organize your documents.") },
            )
            else -> LazyColumn(
                modifier = contentModifier,
                // Leave room so the last row can scroll clear of the FAB.
                contentPadding = PaddingValues(bottom = spacing.xxl + spacing.xxl + spacing.lg),
            ) {
                items(state.rows, key = { it.category.id }) { row ->
                    CategoryListRow(
                        row = row,
                        onEdit = { editingId = row.category.id },
                        onFieldsClick = { onFieldsClick(row.category.id) },
                        onSetHidden = { hidden -> viewModel.setHidden(row.category, hidden) },
                        onDelete = { viewModel.requestDelete(row) },
                    )
                }
            }
        }
    }

    editingId?.let { id ->
        val editing = state.rows.firstOrNull { it.category.id == id }?.category
        CategoryEditDialog(
            initial = editing?.let(CategoryEditState::of) ?: CategoryEditState(),
            otherNames = state.rows.map { it.category.name },
            ownName = editing?.name,
            title = if (editing == null) "New category" else "Edit category",
            onSave = { edited ->
                viewModel.save(editing?.id, edited)
                editingId = null
            },
            onDismiss = { editingId = null },
        )
    }

    val otherCategories = remember(state.rows, flow) {
        val subjectId = (flow as? DeleteFlow.PickTarget)?.subject?.id
        state.rows.filter { it.category.id != subjectId }.map { DeleteSubject(it.category.id, it.category.name) }
    }
    DeleteFlowDialogs(
        flow = flow,
        noun = "category",
        blockedText = { subject, count ->
            "$count ${entriesWord(count)} use \"${subject.name}\". Move them to another category to delete it."
        },
        confirmText = { "Delete \"${it.name}\"? This cannot be undone." },
        moveLabel = "Move all to",
        moveConfirmLabel = "Move and delete",
        targets = otherCategories,
        onConfirmDelete = viewModel::confirmDelete,
        onBeginMove = viewModel::beginMove,
        onSelectTarget = viewModel::selectTarget,
        onConfirmMove = viewModel::confirmMove,
        onCancel = viewModel::cancelDelete,
    )
}

internal fun entriesWord(count: Int): String = if (count == 1) "entry" else "entries"

@Composable
private fun CategoryListRow(
    row: CategoryRow,
    onEdit: () -> Unit,
    onFieldsClick: () -> Unit,
    onSetHidden: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val category = row.category
    val colors = categoryColors(category.colorKey)
    var menuOpen by remember { mutableStateOf(false) }
    val rowAlpha = if (category.hidden) HiddenAlpha else 1f
    SettingsRow(
        headlineContent = { Text(category.name) },
        modifier = modifier.alpha(rowAlpha),
        onClick = onEdit,
        supportingContent = { Text(categorySupportingText(category, row.entryCount)) },
        leadingContent = {
            Box(
                Modifier
                    .size(TijoriTheme.spacing.xxl + TijoriTheme.spacing.sm)
                    .clip(CircleShape)
                    .background(colors.container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(categoryIcon(category.iconKey), contentDescription = null, tint = colors.content)
            }
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Actions for ${category.name}")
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
                        text = { Text("Fields") },
                        onClick = {
                            menuOpen = false
                            onFieldsClick()
                        },
                    )
                    if (canHideCategory(category)) {
                        DropdownMenuItem(
                            text = { Text(if (category.hidden) "Unhide" else "Hide") },
                            onClick = {
                                menuOpen = false
                                onSetHidden(!category.hidden)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        enabled = canDeleteCategory(category),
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

private fun categorySupportingText(category: Category, entryCount: Int): String = buildString {
    append(entryCount).append(' ').append(entriesWord(entryCount))
    if (category.hidden) append(" - Hidden")
    if (category.isFallback) append(" - Always visible, can't be deleted")
    else if (category.isDefault) append(" - Built in, can't be deleted")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditDialog(
    initial: CategoryEditState,
    otherNames: List<String>,
    ownName: String?,
    title: String,
    onSave: (CategoryEditState) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var iconKey by rememberSaveable { mutableStateOf(initial.iconKey) }
    var colorKey by rememberSaveable { mutableStateOf(initial.colorKey) }
    var keepsOne by rememberSaveable { mutableStateOf(initial.keepsOne) }
    var namePrefix by rememberSaveable { mutableStateOf(initial.namePrefix) }
    var touched by rememberSaveable { mutableStateOf(false) }

    val edited = CategoryEditState(name, iconKey, colorKey, keepsOne, initial.groupByFolder, namePrefix).withIcon(iconKey).withColor(colorKey)
    val check = edited.validate(otherNames, ownName)
    val error = if (touched) nameErrorMessage(check) else null

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        touched = true
                    },
                    label = { Text("Name") },
                    singleLine = true,
                    isError = error != null,
                    // Always one line tall, so the error appearing does not move the dialog.
                    supportingText = { Text(error ?: " ") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = namePrefix,
                    onValueChange = { namePrefix = it.take(NAME_PREFIX_MAX) },
                    label = { Text("Name prefix (optional)") },
                    singleLine = true,
                    // One short line: a wrapping hint changes the dialog height on every keystroke.
                    supportingText = { Text("Date is added; or put {date} where it goes") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Icon", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    CategoryIconKeys.forEach { key ->
                        PickerCell(
                            selected = key == iconKey,
                            description = key.replace('_', ' '),
                            onClick = { iconKey = key },
                        ) {
                            Icon(categoryIcon(key), contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                Text("Colour", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    CategoryColorKeys.forEach { key ->
                        val colors = categoryColors(key)
                        PickerCell(
                            selected = key == colorKey,
                            description = key.replace('_', ' '),
                            onClick = { colorKey = key },
                        ) {
                            Box(
                                Modifier
                                    .size(spacing.xl)
                                    .clip(CircleShape)
                                    .background(colors.container),
                            )
                        }
                    }
                }
                SwitchSettingsRow(
                    title = "Keeps one current entry",
                    subtitle = "When you add a new entry of this category for the same person, " +
                        "offer to archive the older one.",
                    checked = keepsOne,
                    onCheckedChange = { keepsOne = it },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    touched = true
                    if (check is NameCheck.Valid) onSave(edited.copy(name = check.name))
                },
                enabled = check is NameCheck.Valid,
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A selectable circular cell in the icon and colour grids. */
@Composable
internal fun PickerCell(
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val spacing = TijoriTheme.spacing
    val ring = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = modifier
            .size(spacing.xxl + spacing.sm)
            .clip(CircleShape)
            .border(if (selected) spacing.xs else spacing.xs / 4, ring, CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * The shared dialogs of the delete flow: confirm, blocked (with "move all"), and target picker.
 * Idle and Done render nothing.
 */
@Composable
internal fun DeleteFlowDialogs(
    flow: DeleteFlow,
    noun: String,
    blockedText: (DeleteSubject, Int) -> String,
    confirmText: (DeleteSubject) -> String,
    moveLabel: String,
    moveConfirmLabel: String,
    targets: List<DeleteSubject>,
    onConfirmDelete: () -> Unit,
    onBeginMove: () -> Unit,
    onSelectTarget: (String) -> Unit,
    onConfirmMove: () -> Unit,
    onCancel: () -> Unit,
) {
    when (flow) {
        DeleteFlow.Idle, DeleteFlow.Done -> Unit
        is DeleteFlow.Confirm -> ConfirmDialog(
            title = "Delete $noun?",
            text = { Text(confirmText(flow.subject)) },
            confirmLabel = "Delete",
            onConfirm = onConfirmDelete,
            onDismiss = onCancel,
            tone = DialogTone.Destructive,
        )
        is DeleteFlow.Blocked -> ConfirmDialog(
            title = "Can't delete yet",
            text = { Text(blockedText(flow.subject, flow.count)) },
            confirmLabel = "$moveLabel...",
            onConfirm = onBeginMove,
            onDismiss = onCancel,
        )
        is DeleteFlow.PickTarget -> AlertDialog(
            onDismissRequest = onCancel,
            title = { Text("$moveLabel...") },
            text = {
                SelectField(
                    label = "Destination",
                    options = targets,
                    selected = targets.firstOrNull { it.id == flow.targetId },
                    onSelected = { onSelectTarget(it.id) },
                    optionLabel = { it.name },
                    placeholder = "Choose $noun",
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmMove, enabled = DeleteFlows.canConfirmMove(flow)) {
                    Text(moveConfirmLabel)
                }
            },
            dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
        )
    }
}
