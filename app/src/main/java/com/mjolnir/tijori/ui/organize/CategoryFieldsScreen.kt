package com.mjolnir.tijori.ui.organize

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.domain.model.CategoryField
import com.mjolnir.tijori.domain.model.FieldKind
import com.mjolnir.tijori.domain.rules.FieldRules
import com.mjolnir.tijori.ui.components.BackNavigationIcon
import com.mjolnir.tijori.ui.components.ConfirmDialog
import com.mjolnir.tijori.ui.components.DialogTone
import com.mjolnir.tijori.ui.components.StatusMessage
import com.mjolnir.tijori.ui.components.TijoriTopBar
import com.mjolnir.tijori.ui.components.VaultCard
import com.mjolnir.tijori.ui.theme.TijoriTheme

fun fieldKindLabel(kind: FieldKind): String = when (kind) {
    FieldKind.Text -> "Text"
    FieldKind.Number -> "Number or code"
    FieldKind.Date -> "Date"
}

/** The fields a category asks for on its documents: add, rename, change type, reorder, delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryFieldsScreen(
    categoryId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoryFieldsViewModel = hiltViewModel<CategoryFieldsViewModel, CategoryFieldsViewModel.Factory>(
        key = categoryId,
        creationCallback = { it.create(categoryId) },
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val spacing = TijoriTheme.spacing
    // Editing target: null = closed, "" = new field, otherwise the field id.
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TijoriTopBar(
                title = { Text(state.categoryName?.let { "$it fields" } ?: "Fields", maxLines = 1) },
                navigationIcon = { BackNavigationIcon(onBack) },
            )
        },
        floatingActionButton = {
            if (state.canAdd) {
                ExtendedFloatingActionButton(
                    onClick = { editingId = "" },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Add field") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                !state.loaded -> Unit
                state.fields.isEmpty() -> StatusMessage(
                    icon = Icons.Filled.Add,
                    title = "No fields yet",
                    modifier = Modifier.fillMaxSize().padding(spacing.xxl),
                    supportingContent = {
                        Text(
                            "Fields appear on every new document of this category, for example a licence number.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(spacing.lg, spacing.sm, spacing.lg, 96.dp()),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    items(state.fields, key = { it.id }) { field ->
                        FieldRow(
                            field = field,
                            isFirst = field.id == state.fields.first().id,
                            isLast = field.id == state.fields.last().id,
                            onEdit = { editingId = field.id },
                            onMove = { delta -> viewModel.move(field.id, delta) },
                            onDelete = { deleting = field.id },
                        )
                    }
                }
            }
        }
    }

    editingId?.let { id ->
        val editing = state.fields.firstOrNull { it.id == id }
        FieldDialog(
            initialLabel = editing?.label.orEmpty(),
            initialKind = editing?.kind ?: FieldKind.Text,
            otherLabels = state.fields.filter { it.id != id }.map { it.label },
            onSave = { label, kind ->
                viewModel.save(editing?.id, label, kind)
                editingId = null
            },
            onDismiss = { editingId = null },
        )
    }
    deleting?.let { id ->
        val field = state.fields.firstOrNull { it.id == id }
        if (field == null) deleting = null else ConfirmDialog(
            title = "Delete \"${field.label}\"?",
            text = { Text("Documents lose the value they hold for this field. The documents themselves stay.") },
            confirmLabel = "Delete",
            onConfirm = { viewModel.delete(field.id); deleting = null },
            onDismiss = { deleting = null },
            tone = DialogTone.Destructive,
        )
    }
    error?.let { message ->
        ConfirmDialog(
            title = "Field",
            text = { Text(message) },
            confirmLabel = "OK",
            onConfirm = viewModel::dismissError,
            onDismiss = viewModel::dismissError,
        )
    }
}

private fun Int.dp() = androidx.compose.ui.unit.Dp(this.toFloat())

@Composable
private fun FieldRow(
    field: CategoryField,
    isFirst: Boolean,
    isLast: Boolean,
    onEdit: () -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
) {
    val spacing = TijoriTheme.spacing
    VaultCard(onClick = onEdit, modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = false) {}) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = spacing.lg, top = spacing.xs, bottom = spacing.xs, end = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(field.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    fieldKindLabel(field.kind),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onMove(-1) }, enabled = !isFirst) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move ${field.label} up")
            }
            IconButton(onClick = { onMove(1) }, enabled = !isLast) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move ${field.label} down")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete ${field.label}")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldDialog(
    initialLabel: String,
    initialKind: FieldKind,
    otherLabels: List<String>,
    onSave: (String, FieldKind) -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = TijoriTheme.spacing
    var label by rememberSaveable { mutableStateOf(initialLabel) }
    var kind by rememberSaveable { mutableStateOf(initialKind.name) }
    var touched by rememberSaveable { mutableStateOf(false) }
    val check = checkFieldLabel(label, otherLabels)
    val error = if (touched) when (check) {
        FieldLabelCheck.Blank -> "Enter a name"
        FieldLabelCheck.TooLong -> "At most ${FieldRules.MAX_LABEL} characters"
        FieldLabelCheck.Duplicate -> "This category already has that field"
        is FieldLabelCheck.Valid -> null
    } else null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialLabel.isEmpty()) "New field" else "Edit field") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it; touched = true },
                    label = { Text("Name") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { Text(error ?: " ") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    FieldKind.entries.forEach { k ->
                        FilterChip(selected = kind == k.name, onClick = { kind = k.name }, label = { Text(fieldKindLabel(k)) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { touched = true; if (check is FieldLabelCheck.Valid) onSave(check.label, FieldKind.parse(kind)) },
                enabled = check is FieldLabelCheck.Valid,
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
