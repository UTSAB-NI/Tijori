package com.mjolnir.tijori.ui.entries.editor

import com.mjolnir.tijori.domain.rules.DocumentNames
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.Folder
import com.mjolnir.tijori.domain.model.Person
import com.mjolnir.tijori.domain.model.SupersedeDecision
import com.mjolnir.tijori.domain.rules.EntryLimits
import com.mjolnir.tijori.domain.rules.FileLabels
import com.mjolnir.tijori.reminders.rememberNotificationPermissionRequester
import com.mjolnir.tijori.ui.components.ConfirmDialog
import com.mjolnir.tijori.ui.components.StatusMessage
import com.mjolnir.tijori.ui.components.TijoriTopBar
import com.mjolnir.tijori.ui.entries.shared.DatePickerField
import com.mjolnir.tijori.ui.entries.shared.PersonAvatar
import com.mjolnir.tijori.ui.entries.shared.SelectField
import com.mjolnir.tijori.ui.entries.shared.categoryIcon
import com.mjolnir.tijori.ui.format.formatFileSize
import com.mjolnir.tijori.ui.motion.FabSharedKey
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.motion.documentSharedBounds
import com.mjolnir.tijori.ui.theme.TijoriTheme

private val ThumbSize = 56.dp
private val SpinnerSize = 20.dp
private val SpinnerStroke = 2.dp
private const val NoteMinLines = 3
private const val NEW_ENTRY_KEY = "new-entry"
private const val NO_FOLDER = "No folder"

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EntryEditorScreen(
    entryId: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    /** Initial category/owner for a new entry; ignored when editing. */
    preset: EditorPreset = EditorPreset(),
    viewModel: EntryEditorViewModel = hiltViewModel<EntryEditorViewModel, EntryEditorViewModel.Factory>(
        key = entryId ?: "$NEW_ENTRY_KEY:${preset.categoryId}:${preset.ownerId}:${preset.folderId}",
        creationCallback = { it.create(entryId, preset) },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val persons by viewModel.persons.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val foldersInCategory by viewModel.foldersInCategory.collectAsStateWithLifecycle()
    val scannerAvailable by viewModel.scannerAvailable.collectAsStateWithLifecycle()

    val currentOnDone by rememberUpdatedState(onDone)
    // Back while a save is running would clear the editor mid-commit; wait for the result.
    BackHandler(enabled = state.isSaving) {}
    LaunchedEffect(state.saved) { if (state.saved) currentOnDone() }

    val pickFiles = rememberFilePicker(
        appLockManager = viewModel.appLockManager,
        onPicked = viewModel::onFilesPicked,
        onLaunchFailed = viewModel::onPickerFailed,
    )
    val scanner = rememberScannerLauncher(
        appLockManager = viewModel.appLockManager,
        session = viewModel.scannerSession,
        onPages = viewModel::onScanned,
        onNoPages = viewModel::onScannerNoPages,
        onUnavailable = viewModel::onScannerUnavailable,
    )
    val notificationRequester = rememberNotificationPermissionRequester()

    val onExpiryChange = remember(viewModel, notificationRequester) {
        { day: Long? -> if (viewModel.onExpiryChange(day)) notificationRequester.request() }
    }
    val onScan = remember(scanner) { scanner::launch }
    val loadThumbnail = remember(viewModel) { viewModel::loadThumbnail }
    val onSave = remember(viewModel) { { viewModel.save() } }

    var createKind by rememberSaveable { mutableStateOf<CreateKind?>(null) }
    val shared = if (entryId == null) {
        Modifier.documentSharedBounds(
            FabSharedKey,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipShape = MaterialTheme.shapes.large,
        )
    } else {
        Modifier
    }

    Scaffold(
        modifier = modifier.then(shared).fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TijoriTopBar(
                title = { Text(if (entryId == null) "New entry" else "Edit entry") },
                navigationIcon = {
                    IconButton(onClick = onDone, enabled = !state.isSaving) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        val contentModifier = Modifier
            .padding(padding)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
        if (state.isLoading) {
            Box(contentModifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (state.ownerId == null) {
            StatusMessage(
                icon = Icons.Filled.Info,
                title = state.message ?: "Nothing to edit",
                modifier = contentModifier.fillMaxSize(),
            )
        } else {
            EditorContent(
                state = state,
                persons = persons,
                categories = categories,
                folders = folders,
                foldersInCategory = foldersInCategory,
                scannerAvailable = scannerAvailable,
                onTitleChange = viewModel::onTitleChange,
                onNoteChange = viewModel::onNoteChange,
                onAmountChange = viewModel::onAmountChange,
                onOwnerChange = viewModel::onOwnerChange,
                onCategoryChange = viewModel::onCategoryChange,
                onFolderChange = viewModel::onFolderChange,
                onDocDayChange = viewModel::onDocDayChange,
                onExpiryChange = onExpiryChange,
                onCreate = { createKind = it },
                onPickFiles = pickFiles,
                onScan = onScan,
                onLabelChange = viewModel::onLabelChange,
                onMoveFile = viewModel::onMoveFile,
                onRemoveFile = viewModel::onRemoveFile,
                loadThumbnail = loadThumbnail,
                onSave = onSave,
                modifier = contentModifier,
            )
        }
    }

    createKind?.let { kind ->
        CreateDialog(
            kind = kind,
            onCreate = viewModel::create,
            onDismiss = { createKind = null },
        )
    }
    if (state.supersedeOffer != null) {
        SupersedeDialog(
            onArchiveOld = { viewModel.save(SupersedeDecision.ArchiveOld) },
            onKeepBoth = { viewModel.save(SupersedeDecision.KeepBoth) },
            onCancel = viewModel::dismissSupersedeOffer,
        )
    }
}



@Composable
private fun EditorContent(
    state: EntryEditorState,
    persons: List<Person>,
    categories: List<Category>,
    folders: List<Folder>,
    foldersInCategory: Set<String>,
    scannerAvailable: Boolean,
    onTitleChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onOwnerChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onFolderChange: (String?) -> Unit,
    onDocDayChange: (Long?) -> Unit,
    onExpiryChange: (Long?) -> Unit,
    onCreate: (CreateKind) -> Unit,
    onPickFiles: () -> Unit,
    onScan: () -> Unit,
    onLabelChange: (Int, String?) -> Unit,
    onMoveFile: (Int, Int) -> Unit,
    onRemoveFile: (Int) -> Unit,
    loadThumbnail: suspend (String, String) -> android.graphics.Bitmap?,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    val owner = remember(persons, state.ownerId) { persons.firstOrNull { it.id == state.ownerId } }
    val folder = remember(folders, state.folderId) { folders.firstOrNull { it.id == state.folderId } }
    val visibleCategories = remember(categories, state.categoryId) {
        categories.filter { !it.hidden || it.id == state.categoryId }
    }
    val category = remember(categories, state.categoryId) { categories.firstOrNull { it.id == state.categoryId } }
    val folderOptions = remember(folders, foldersInCategory) {
        listOf<Folder?>(null) + orderedFolders(folders, foldersInCategory)
    }
    val presets = remember(category, state.files.size) { labelPresets(category, state.files.size) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        OutlinedTextField(
            value = state.title,
            onValueChange = onTitleChange,
            label = { Text("Title") },
            placeholder = { if (state.autoTitle.isNotEmpty()) Text(state.autoTitle) },
            singleLine = true,
            supportingText = {
                if (state.title.isBlank() && state.autoTitle.isNotEmpty()) {
                    Text("Leave empty to name it automatically")
                } else {
                    Text("${state.title.length}/${EntryLimits.MAX_TITLE}")
                }
            },
            isError = state.title.length > EntryLimits.MAX_TITLE,
            modifier = Modifier.fillMaxWidth(),
        )
        SelectField(
            label = "Owner",
            options = persons,
            selected = owner,
            onSelected = { onOwnerChange(it.id) },
            optionLabel = { it.name },
            onCreateNew = { onCreate(CreateKind.Person) },
            createNewLabel = "Add person...",
            modifier = Modifier.fillMaxWidth(),
        )
        CategoryChips(
            categories = visibleCategories,
            selectedId = state.categoryId,
            onSelected = onCategoryChange,
            onCreate = { onCreate(CreateKind.Category) },
        )
        SelectField(
            label = "Folder",
            options = folderOptions,
            selected = folder,
            onSelected = { onFolderChange(it?.id) },
            optionLabel = { it?.name ?: NO_FOLDER },
            placeholder = NO_FOLDER,
            onCreateNew = { onCreate(CreateKind.Folder) },
            createNewLabel = "Add folder...",
            modifier = Modifier.fillMaxWidth(),
        )
        DatePickerField(label = "Document date", epochDay = state.docDay, onEpochDayChange = onDocDayChange)
        DatePickerField(label = "Expiry date", epochDay = state.expiryDay, onEpochDayChange = onExpiryChange)
        OutlinedTextField(
            value = state.amountText,
            onValueChange = onAmountChange,
            label = { Text("Amount (optional)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            isError = !DocumentNames.isAmountInputValid(state.amountText),
            supportingText = {
                if (!DocumentNames.isAmountInputValid(state.amountText)) Text("Enter a number, for example 1250.50")
            },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.note,
            onValueChange = onNoteChange,
            label = { Text("Note") },
            minLines = NoteMinLines,
            supportingText = { Text("${state.note.length}/${EntryLimits.MAX_NOTE}") },
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            "Files (${state.files.size}/${EntryLimits.MAX_FILES})",
            style = MaterialTheme.typography.titleMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            OutlinedButton(onClick = onPickFiles, enabled = !state.isImporting && !state.isSaving) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text("Add files", modifier = Modifier.padding(start = spacing.sm))
            }
            if (scannerAvailable) {
                OutlinedButton(onClick = onScan, enabled = !state.isImporting && !state.isSaving) {
                    Text("Scan")
                }
            }
            if (state.isImporting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(SpinnerSize).align(Alignment.CenterVertically),
                    strokeWidth = SpinnerStroke,
                )
            }
        }
        Text(
            "Tijori stores an encrypted copy. Originals stay where you picked them from, " +
                "so delete them yourself if you no longer need an unprotected copy.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.files.forEachIndexed { index, file ->
            androidx.compose.runtime.key(file.fileId) {
                FileRow(
                    file = file,
                    index = index,
                    isFirst = index == 0,
                    isLast = index == state.files.lastIndex,
                    enabled = !state.isSaving,
                    presets = presets,
                    onLabelChange = onLabelChange,
                    onMove = onMoveFile,
                    onRemove = onRemoveFile,
                    loadThumbnail = loadThumbnail,
                )
            }
        }

        MessageText(message = state.message)

        Button(onClick = onSave, enabled = state.canSave, modifier = Modifier.fillMaxWidth()) {
            AnimatedContent(
                targetState = state.isSaving,
                transitionSpec = { TijoriMotion.fadeThrough() },
                label = "saveContent",
            ) { saving ->
                if (saving) {
                    CircularProgressIndicator(modifier = Modifier.size(SpinnerSize), strokeWidth = SpinnerStroke)
                } else {
                    Text("Save")
                }
            }
        }
    }
}



@Composable
private fun CategoryChips(
    categories: List<Category>,
    selectedId: String?,
    onSelected: (String) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Text("Category", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            categories.forEach { c ->
                FilterChip(
                    selected = c.id == selectedId,
                    onClick = { onSelected(c.id) },
                    label = { Text(c.name) },
                    leadingIcon = { Icon(categoryIcon(c.iconKey), contentDescription = null) },
                )
            }
            AssistChip(
                onClick = onCreate,
                label = { Text("New") },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
            )
        }
    }
}

@Composable
private fun FileRow(
    file: EditorFile,
    index: Int,
    isFirst: Boolean,
    isLast: Boolean,
    enabled: Boolean,
    presets: List<String>,
    onLabelChange: (Int, String?) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    loadThumbnail: suspend (String, String) -> android.graphics.Bitmap?,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    OutlinedCard(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(modifier = Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                FileThumbnail(file = file, loadThumbnail = loadThumbnail)
                Column(modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = file.label.orEmpty(),
                        onValueChange = { onLabelChange(index, it.take(FileLabels.MAX_LENGTH)) },
                        label = { Text("Label") },
                        singleLine = true,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        formatFileSize(file.sizeBytes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column {
                    IconButton(onClick = { onMove(index, -1) }, enabled = enabled && !isFirst) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move file up")
                    }
                    IconButton(onClick = { onMove(index, 1) }, enabled = enabled && !isLast) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move file down")
                    }
                }
                IconButton(onClick = { onRemove(index) }, enabled = enabled) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove file")
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                presets.forEach { preset ->
                    FilterChip(
                        selected = file.label == preset,
                        onClick = { onLabelChange(index, preset) },
                        enabled = enabled,
                        label = { Text(preset) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FileThumbnail(
    file: EditorFile,
    loadThumbnail: suspend (String, String) -> android.graphics.Bitmap?,
    modifier: Modifier = Modifier,
) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file.fileId, loadThumbnail) {
        value = loadThumbnail(file.fileId, file.mimeType)?.asImageBitmap()
    }
    Box(
        modifier = modifier
            .size(ThumbSize)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MessageText(message: String?, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = message,
        modifier = modifier,
        transitionSpec = { TijoriMotion.fadeThrough() },
        contentKey = { it != null },
        label = "editorMessage",
    ) { text ->
        if (text != null) Text(text, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun CreateDialog(
    kind: CreateKind,
    onCreate: (CreateKind, String) -> String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val title = when (kind) {
        CreateKind.Person -> "New person"
        CreateKind.Category -> "New category"
        CreateKind.Folder -> "New folder"
    }
    ConfirmDialog(
        title = title,
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    error = null
                },
                label = { Text("Name") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { message -> { Text(message) } },
            )
        },
        confirmLabel = "Create",
        onConfirm = {
            error = onCreate(kind, name)
            if (error == null) onDismiss()
        },
        onDismiss = onDismiss,
        modifier = modifier,
    )
}

/** Soft "keeps one current entry" offer: archive the old one, keep both, or cancel. Never a hard block. */
@Composable
private fun SupersedeDialog(
    onArchiveOld: () -> Unit,
    onKeepBoth: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = modifier,
        title = { Text("Replace the current entry?") },
        text = {
            Text("You already have a current entry in this category. Archive it and save this one, or keep both?")
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onArchiveOld) { Text("Archive old and save") }
                TextButton(onClick = onKeepBoth) { Text("Keep both") }
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
        },
    )
}
