package com.mjolnir.tijori.ui.entries.editor

import com.mjolnir.tijori.domain.rules.SuggestionTarget
import com.mjolnir.tijori.domain.rules.Suggestions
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
import com.mjolnir.tijori.domain.model.CategoryField
import com.mjolnir.tijori.domain.model.FieldKind
import androidx.compose.runtime.key
import androidx.compose.foundation.text.KeyboardOptions as FieldKeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import java.time.LocalDate
import com.mjolnir.tijori.domain.model.Folder
import com.mjolnir.tijori.domain.model.Person
import com.mjolnir.tijori.domain.model.SupersedeDecision
import com.mjolnir.tijori.domain.rules.EntryLimits
import com.mjolnir.tijori.domain.rules.FileLabels
import com.mjolnir.tijori.reminders.rememberNotificationPermissionRequester
import com.mjolnir.tijori.ui.components.ConfirmDialog
import com.mjolnir.tijori.ui.components.SectionLabel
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
    val categoryFields by viewModel.categoryFields.collectAsStateWithLifecycle()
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
    val loadForEdit = remember(viewModel) { viewModel::loadForEdit }
    val onPageEdited = remember(viewModel) { viewModel::onPageEdited }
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
        bottomBar = {
            if (!state.isLoading && state.ownerId != null) {
                SaveBar(
                    message = state.message,
                    saving = state.isSaving,
                    canSave = state.canSave,
                    onSave = onSave,
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    ),
                )
            }
        },
    ) { padding ->
        val contentModifier = Modifier
            .padding(padding)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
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
                categoryFields = categoryFields,
                onFieldChange = viewModel::onFieldChange,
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
                onUseAutomaticName = viewModel::onUseAutomaticName,
                onHideSuggestions = viewModel::onHideSuggestions,
                onSavePrefix = viewModel::savePrefix,
                onLabelChange = viewModel::onLabelChange,
                onMoveFile = viewModel::onMoveFile,
                onRemoveFile = viewModel::onRemoveFile,
                loadThumbnail = loadThumbnail,
                loadForEdit = loadForEdit,
                onPageEdited = onPageEdited,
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
    categoryFields: List<CategoryField>,
    onFieldChange: (String, String) -> Unit,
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
    onUseAutomaticName: () -> Unit,
    onHideSuggestions: () -> Unit,
    onSavePrefix: (PrefixKind, String) -> Unit,
    loadThumbnail: suspend (String, String) -> android.graphics.Bitmap?,
    loadForEdit: suspend (String) -> android.graphics.Bitmap?,
    onPageEdited: (Int, android.graphics.Bitmap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    var prefixDialog by rememberSaveable { mutableStateOf(false) }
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

    val source = remember(folder, category) { prefixSource(folder, category) }
    val prefixTarget = remember(folder, category) {
        when {
            folder != null -> PrefixTarget(PrefixKind.Folder, folder.name, folder.namePrefix)
            category != null -> PrefixTarget(PrefixKind.Category, category.name, category.namePrefix)
            else -> null
        }
    }
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        FilesSection(
            state = state,
            scannerAvailable = scannerAvailable,
            presets = presets,
            onPickFiles = onPickFiles,
            onScan = onScan,
            onLabelChange = onLabelChange,
            onMoveFile = onMoveFile,
            onRemoveFile = onRemoveFile,
            loadThumbnail = loadThumbnail,
            loadForEdit = loadForEdit,
            onPageEdited = onPageEdited,
        )

        val fieldsForSuggestions = remember(categoryFields, state.categoryId) {
            categoryFields.filter { it.categoryId == state.categoryId }.sortedBy { it.sortOrder }
        }
        val allSuggestions = remember(state.ocr, fieldsForSuggestions) { Suggestions.build(state.ocr, fieldsForSuggestions) }
        val suggestions = remember(state, allSuggestions) { visibleSuggestions(state, allSuggestions) }
        SuggestionsSection(
            reading = state.isReading,
            suggestions = suggestions,
            onApply = { target ->
                when (target) {
                    is SuggestionTarget.DocDate -> onDocDayChange(target.date.toEpochDay())
                    is SuggestionTarget.ExpiryDate -> onExpiryChange(target.date.toEpochDay())
                    is SuggestionTarget.Amount -> onAmountChange(DocumentNames.amountToInput(target.minor))
                    is SuggestionTarget.Field -> onFieldChange(target.fieldId, target.value)
                }
            },
            onHide = onHideSuggestions,
        )

        SectionLabel("Where it goes")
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
            optionSupporting = { f -> f?.namePrefix?.takeIf { it.isNotBlank() }?.let { "Prefix: $it" } },
            placeholder = NO_FOLDER,
            onCreateNew = { onCreate(CreateKind.Folder) },
            createNewLabel = "Add folder...",
            modifier = Modifier.fillMaxWidth(),
        )

        SectionLabel("Name")
        TitleSection(
            state = state,
            source = source,
            onTitleChange = onTitleChange,
            onUseAutomaticName = onUseAutomaticName,
            onEditPrefix = { prefixDialog = true },
        )

        val fieldsOfCategory = remember(categoryFields, state.categoryId) {
            categoryFields.filter { it.categoryId == state.categoryId }.sortedBy { it.sortOrder }
        }
        if (fieldsOfCategory.isNotEmpty()) {
            SectionLabel("${category?.name ?: "Document"} details")
            fieldsOfCategory.forEach { field ->
                key(field.id) {
                    CategoryFieldInput(
                        field = field,
                        value = state.fieldValues[field.id].orEmpty(),
                        onChange = { onFieldChange(field.id, it) },
                    )
                }
            }
        }

        SectionLabel("Details")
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
    }

    if (prefixDialog && prefixTarget != null) {
        PrefixDialog(
            target = prefixTarget,
            onSave = { prefix ->
                onSavePrefix(prefixTarget.kind, prefix)
                prefixDialog = false
            },
            onDismiss = { prefixDialog = false },
        )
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

/** One category field: a text/code field, or a date picker for date fields (stored as ISO text). */
@Composable
private fun CategoryFieldInput(field: CategoryField, value: String, onChange: (String) -> Unit) {
    if (field.kind == FieldKind.Date) {
        val epochDay = remember(value) { runCatching { LocalDate.parse(value).toEpochDay() }.getOrNull() }
        DatePickerField(
            label = field.label,
            epochDay = epochDay,
            onEpochDayChange = { day -> onChange(day?.let { LocalDate.ofEpochDay(it).toString() }.orEmpty()) },
        )
    } else {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(field.label) },
            singleLine = true,
            keyboardOptions = FieldKeyboardOptions(
                capitalization = if (field.kind == FieldKind.Number) KeyboardCapitalization.Characters else KeyboardCapitalization.Sentences,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
