package com.mjolnir.tijori.ui.entries.editor

import com.mjolnir.tijori.domain.rules.SuggestionTarget
import com.mjolnir.tijori.domain.rules.Suggestion
import androidx.compose.material3.AssistChip
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mjolnir.tijori.domain.rules.EntryLimits
import com.mjolnir.tijori.domain.rules.FileLabels
import com.mjolnir.tijori.domain.rules.NAME_PREFIX_MAX
import com.mjolnir.tijori.ui.components.IconChip
import com.mjolnir.tijori.ui.components.SectionLabel
import com.mjolnir.tijori.ui.components.VaultCard
import com.mjolnir.tijori.ui.format.formatFileSize
import com.mjolnir.tijori.ui.theme.TijoriTheme

private val FileCardWidth = 148.dp
private val SpinnerSize = 20.dp
private val SpinnerStroke = 2.dp

/**
 * The files of the entry, first on the screen: a big "add" panel while empty, then a row of thumbnail cards
 * (the row scrolls to a newly added file, so it is never half hidden below the fold).
 */
@Composable
internal fun FilesSection(
    state: EntryEditorState,
    scannerAvailable: Boolean,
    presets: List<String>,
    onPickFiles: () -> Unit,
    onScan: () -> Unit,
    onLabelChange: (Int, String?) -> Unit,
    onMoveFile: (Int, Int) -> Unit,
    onRemoveFile: (Int) -> Unit,
    loadThumbnail: suspend (String, String) -> android.graphics.Bitmap?,
    loadForEdit: suspend (String) -> android.graphics.Bitmap?,
    onPageEdited: (Int, android.graphics.Bitmap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    var editingIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val busy = state.isImporting || state.isSaving
    var labelIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        SectionLabel("Files · ${state.files.size}/${EntryLimits.MAX_FILES}")
        if (state.files.isEmpty()) {
            VaultCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(spacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    IconChip(
                        Icons.Filled.Add,
                        container = MaterialTheme.colorScheme.primaryContainer,
                        content = MaterialTheme.colorScheme.primary,
                        size = 56.dp,
                    )
                    Text("Add your document", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Scan it with the camera or pick photos and PDFs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AddButtons(scannerAvailable, busy, state.isImporting, onPickFiles, onScan, filledFirst = true)
                }
            }
        } else {
            val listState = rememberLazyListState()
            var lastCount by remember { mutableIntStateOf(state.files.size) }
            LaunchedEffect(state.files.size) {
                if (state.files.size > lastCount) listState.animateScrollToItem(state.files.lastIndex)
                lastCount = state.files.size
            }
            LazyRow(
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                contentPadding = PaddingValues(end = spacing.lg),
            ) {
                itemsIndexed(state.files, key = { _, f -> f.fileId }, contentType = { _, _ -> "file" }) { index, file ->
                    FileCard(
                        file = file,
                        index = index,
                        isFirst = index == 0,
                        isLast = index == state.files.lastIndex,
                        enabled = !state.isSaving,
                        onEditLabel = { labelIndex = index },
                        onEditPage = { editingIndex = index },
                        onMove = onMoveFile,
                        onRemove = onRemoveFile,
                        loadThumbnail = loadThumbnail,
                    )
                }
            }
            AddButtons(scannerAvailable, busy, state.isImporting, onPickFiles, onScan, filledFirst = false)
        }
        Text(
            "Tijori stores an encrypted copy. Originals stay where you picked them from, " +
                "so delete them yourself if you no longer need an unprotected copy.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    editingIndex?.let { index ->
        val file = state.files.getOrNull(index)
        if (file == null) {
            editingIndex = null
        } else {
            val source by produceState<android.graphics.Bitmap?>(null, file.fileId) { value = loadForEdit(file.fileId) }
            source?.let { bmp ->
                PageEditorDialog(
                    source = bmp,
                    onApply = { edited ->
                        // An unchanged page keeps its file; only a real edit replaces it.
                        if (edited !== bmp) onPageEdited(index, edited)
                        editingIndex = null
                    },
                    onDismiss = { editingIndex = null },
                )
            }
        }
    }
    labelIndex?.let { index ->
        state.files.getOrNull(index)?.let { file ->
            LabelDialog(
                initial = file.label.orEmpty(),
                presets = presets,
                onSave = { label -> onLabelChange(index, label); labelIndex = null },
                onDismiss = { labelIndex = null },
            )
        } ?: run { labelIndex = null }
    }
}

@Composable
private fun AddButtons(
    scannerAvailable: Boolean,
    busy: Boolean,
    importing: Boolean,
    onPickFiles: () -> Unit,
    onScan: () -> Unit,
    filledFirst: Boolean,
) {
    val spacing = TijoriTheme.spacing
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        if (scannerAvailable) {
            if (filledFirst) {
                Button(onClick = onScan, enabled = !busy) { Text("Scan") }
            } else {
                OutlinedButton(onClick = onScan, enabled = !busy) { Text("Scan") }
            }
        }
        if (filledFirst && !scannerAvailable) {
            Button(onClick = onPickFiles, enabled = !busy) { Text("Choose files") }
        } else {
            OutlinedButton(onClick = onPickFiles, enabled = !busy) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(if (filledFirst) "Choose files" else "Add files", modifier = Modifier.padding(start = spacing.sm))
            }
        }
        if (importing) {
            CircularProgressIndicator(modifier = Modifier.size(SpinnerSize), strokeWidth = SpinnerStroke)
        }
    }
}

@Composable
private fun FileCard(
    file: EditorFile,
    index: Int,
    isFirst: Boolean,
    isLast: Boolean,
    enabled: Boolean,
    onEditLabel: () -> Unit,
    onEditPage: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    loadThumbnail: suspend (String, String) -> android.graphics.Bitmap?,
) {
    val spacing = TijoriTheme.spacing
    val scheme = MaterialTheme.colorScheme
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file.fileId, loadThumbnail) {
        value = loadThumbnail(file.fileId, file.mimeType)?.asImageBitmap()
    }
    VaultCard(modifier = Modifier.width(FileCardWidth)) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f).background(scheme.surfaceContainerHigh),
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
                Text(
                    if (file.mimeType == "application/pdf") "PDF" else "",
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.onSurfaceVariant,
                )
            }
            Surface(
                color = scheme.surface.copy(alpha = 0.85f),
                shape = CircleShape,
                modifier = Modifier.align(Alignment.TopStart).padding(spacing.sm),
            ) {
                Text(
                    "${index + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                )
            }
            if (file.mimeType.startsWith("image/")) {
                Surface(
                    color = scheme.surface.copy(alpha = 0.85f),
                    shape = CircleShape,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(spacing.xs).size(32.dp),
                ) {
                    IconButton(onClick = onEditPage, enabled = enabled, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Edit, contentDescription = "Rotate or crop page ${index + 1}", modifier = Modifier.size(18.dp))
                    }
                }
            }
            Surface(
                color = scheme.surface.copy(alpha = 0.85f),
                shape = CircleShape,
                modifier = Modifier.align(Alignment.TopEnd).padding(spacing.xs).size(32.dp),
            ) {
                IconButton(onClick = { onRemove(index) }, enabled = enabled, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove file ${index + 1}", modifier = Modifier.size(18.dp))
                }
            }
        }
        Column(Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)) {
            TextButton(onClick = onEditLabel, enabled = enabled, contentPadding = PaddingValues(horizontal = spacing.xs)) {
                Text(
                    file.label?.takeIf { it.isNotBlank() } ?: "Add label",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.padding(start = spacing.xs).size(14.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onMove(index, -1) }, enabled = enabled && !isFirst, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Move file earlier")
                }
                Text(
                    formatFileSize(file.sizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton(onClick = { onMove(index, 1) }, enabled = enabled && !isLast, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Move file later")
                }
            }
        }
    }
}

/** Edit one file's label: free text, or one of the category's presets (Front, Back, Page 2, ...). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelDialog(
    initial: String,
    presets: List<String>,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = TijoriTheme.spacing
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("File label") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(FileLabels.MAX_LENGTH) },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    presets.forEach { preset ->
                        FilterChip(selected = text == preset, onClick = { text = preset }, label = { Text(preset) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text.ifBlank { null }) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Title field plus one line saying where the name comes from, with the matching shortcut: change the prefix
 * in force, set one if there is none, or switch back to the automatic name after typing over it.
 */
@Composable
internal fun TitleSection(
    state: EntryEditorState,
    source: PrefixSource?,
    onTitleChange: (String) -> Unit,
    onUseAutomaticName: () -> Unit,
    onEditPrefix: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        OutlinedTextField(
            value = state.title,
            onValueChange = onTitleChange,
            label = { Text("Title") },
            singleLine = true,
            supportingText = { Text("${state.title.length}/${EntryLimits.MAX_TITLE}") },
            isError = state.title.length > EntryLimits.MAX_TITLE,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            val info: String
            val action: String
            val onAction: () -> Unit
            when {
                state.titleEdited && state.autoTitle.isNotEmpty() && state.title != state.autoTitle -> {
                    info = "Named by you"
                    action = "Use automatic name"
                    onAction = onUseAutomaticName
                }
                source != null -> {
                    val where = if (source.kind == PrefixKind.Folder) "folder ${source.name}" else "category ${source.name}"
                    info = "Automatic name from $where"
                    action = "Change prefix"
                    onAction = onEditPrefix
                }
                else -> {
                    info = "No automatic name yet"
                    action = "Set a prefix"
                    onAction = onEditPrefix
                }
            }
            Text(
                info,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = spacing.xs),
            )
            TextButton(onClick = onAction) { Text(action, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

/** Edit the name prefix of the folder (when one is chosen) or the category, right from the entry screen. */
@Composable
internal fun PrefixDialog(
    target: PrefixTarget,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(target.prefix) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Name prefix") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(NAME_PREFIX_MAX) },
                label = { Text(if (target.kind == PrefixKind.Folder) "Folder ${target.name}" else "Category ${target.name}") },
                singleLine = true,
                supportingText = { Text("Date is added; or put {date} where it goes") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Which prefix the shortcut edits: the folder's if a folder is chosen, else the category's. */
data class PrefixTarget(val kind: PrefixKind, val name: String, val prefix: String)

/** Always-visible bottom bar with the error (if any) and the Save button. */
@Composable
internal fun SaveBar(
    message: String?,
    saving: Boolean,
    canSave: Boolean,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                Modifier.padding(horizontal = spacing.lg, vertical = spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                if (message != null) {
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = onSave, enabled = canSave, modifier = Modifier.fillMaxWidth()) {
                    if (saving) {
                        CircularProgressIndicator(modifier = Modifier.size(SpinnerSize), strokeWidth = SpinnerStroke)
                    } else {
                        Text("Save")
                    }
                }
            }
        }
    }
}

/** Reading progress, then tap-to-apply chips for what was read from the added files. Nothing is applied by itself. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SuggestionsSection(
    reading: Boolean,
    suggestions: List<Suggestion>,
    onApply: (SuggestionTarget) -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    if (!reading && suggestions.isEmpty()) return
    VaultCard(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (reading) "Reading the document\u2026" else "Found in your document",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                if (reading) {
                    CircularProgressIndicator(modifier = Modifier.size(SpinnerSize), strokeWidth = SpinnerStroke)
                } else {
                    TextButton(onClick = onHide) { Text("Hide") }
                }
            }
            if (suggestions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    suggestions.forEach { s ->
                        AssistChip(onClick = { onApply(s.target) }, label = { Text(suggestionLabel(s.target)) })
                    }
                }
                Text(
                    "Read on this phone. Tap a value to use it, and check it against the document first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val SuggestionDateFormat: java.time.format.DateTimeFormatter =
    java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)

private fun suggestionLabel(target: SuggestionTarget): String = when (target) {
    is SuggestionTarget.DocDate -> "Document date \u00B7 ${target.date.format(SuggestionDateFormat)}${bsNote(target.bs)}"
    is SuggestionTarget.ExpiryDate -> "Expiry \u00B7 ${target.date.format(SuggestionDateFormat)}${bsNote(target.bs)}"
    is SuggestionTarget.Amount -> "Amount \u00B7 ${com.mjolnir.tijori.domain.rules.DocumentNames.format(target.minor)}"
    is SuggestionTarget.Field -> {
        val shown = if (target.isDate) runCatching { java.time.LocalDate.parse(target.value).format(SuggestionDateFormat) }.getOrDefault(target.value) else target.value
        "${target.label} \u00B7 $shown${bsNote(target.bs)}"
    }
}

/** " (BS 2075-05-12)" when the date was converted from the Nepali calendar. */
private fun bsNote(bs: String?): String = if (bs == null) "" else " (BS $bs)"
