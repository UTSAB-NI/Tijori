package com.mjolnir.tijori.ui.entries.detail

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.domain.model.EntryDetail
import com.mjolnir.tijori.ui.components.BackNavigationIcon
import com.mjolnir.tijori.ui.components.ConfirmDialog
import com.mjolnir.tijori.ui.components.DialogTone
import com.mjolnir.tijori.ui.components.SettingsRow
import com.mjolnir.tijori.ui.components.TijoriTopBar
import com.mjolnir.tijori.ui.entries.shared.EntrySharedKey
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.motion.documentSharedBounds
import com.mjolnir.tijori.ui.theme.TijoriTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Which confirmation dialog is open; at most one at a time. */
private enum class DetailDialog { ShareFile, ExportPdf, Delete }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    entryId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EntryDetailViewModel = hiltViewModel<EntryDetailViewModel, EntryDetailViewModel.Factory>(
        key = entryId,
        creationCallback = { it.create(entryId) },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selectedIndex by viewModel.selectedIndex.collectAsStateWithLifecycle()
    val viewer by viewModel.viewer.collectAsStateWithLifecycle()
    val exporting by viewModel.exporting.collectAsStateWithLifecycle()
    val sharedKey = remember(entryId) { EntrySharedKey(entryId) }
    val context = LocalContext.current
    var dialog by remember { mutableStateOf<DetailDialog?>(null) }
    var showInfo by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                DetailEvent.Deleted -> onBack()
                is DetailEvent.Message -> Toast.makeText(context, event.text, Toast.LENGTH_LONG).show()
                is DetailEvent.Share -> {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = event.mimeType
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Share"))
                }
            }
        }
    }

    val detail = (state as? DetailUiState.Loaded)?.detail
    val fileCount = detail?.files?.size ?: 0

    Scaffold(
        modifier = modifier.fillMaxSize(),
        // The viewers own the bottom (navigation bar) inset so content can scroll behind it.
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Top,
        ),
        topBar = {
            TijoriTopBar(
                title = { Text(detail?.summary?.entry?.title ?: "", maxLines = 1) },
                navigationIcon = { BackNavigationIcon(onClick = onBack) },
                actions = {
                    if (detail != null) {
                        DetailActions(
                            detail = detail,
                            shareEnabled = canShareFile(true, viewer is ViewerState.Loading, fileCount),
                            exportEnabled = canExportPdf(fileCount, exporting),
                            onEdit = { onEdit(entryId) },
                            onInfo = { showInfo = true },
                            onPin = viewModel::togglePinned,
                            onShare = { dialog = DetailDialog.ShareFile },
                            onArchive = viewModel::toggleArchived,
                            onExport = { dialog = DetailDialog.ExportPdf },
                            onDelete = { dialog = DetailDialog.Delete },
                        )
                    }
                },
            )
        },
    ) { padding ->
        // Persistent container (composed from the first frame, whatever the load state) so the
        // shared bounds always have a target; the content fades through inside it.
        AnimatedContent(
            targetState = state,
            modifier = Modifier.padding(padding).documentSharedBounds(sharedKey).fillMaxSize(),
            transitionSpec = { TijoriMotion.fadeThrough() },
            contentKey = { it::class },
            label = "detailState",
        ) { target ->
            when (target) {
                DetailUiState.Loading -> CenteredBox { CircularProgressIndicator() }
                DetailUiState.NotFound -> CenteredBox { Text("Entry not found") }
                is DetailUiState.Loaded -> LoadedContent(
                    detail = target.detail,
                    selectedIndex = selectedIndex,
                    viewer = viewer,
                    exporting = exporting,
                    onSelect = viewModel::selectFile,
                )
            }
        }
    }

    when (dialog) {
        DetailDialog.ShareFile -> ConfirmDialog(
            title = "Share unencrypted copy?",
            text = { Text(SHARE_WARNING) },
            confirmLabel = "Share",
            onConfirm = { dialog = null; viewModel.shareSelected() },
            onDismiss = { dialog = null },
        )
        DetailDialog.ExportPdf -> ConfirmDialog(
            title = "Export as PDF?",
            text = { Text("$SHARE_WARNING The PDF contains every file of this entry.") },
            confirmLabel = "Export",
            onConfirm = { dialog = null; viewModel.exportPdf() },
            onDismiss = { dialog = null },
        )
        DetailDialog.Delete -> ConfirmDialog(
            title = "Delete entry?",
            text = { Text("This permanently deletes the entry and its encrypted files from this device. It can't be undone.") },
            confirmLabel = "Delete",
            onConfirm = { dialog = null; viewModel.delete() },
            onDismiss = { dialog = null },
            tone = DialogTone.Destructive,
        )
        null -> Unit
    }

    if (showInfo && detail != null) {
        DetailInfoSheet(detail, onDismiss = { showInfo = false })
    }
}

private const val SHARE_WARNING =
    "Sharing sends a readable (decrypted) copy to the app you choose. " +
        "Tijori can't protect it once it leaves the app."

@Composable
private fun DetailActions(
    detail: EntryDetail,
    shareEnabled: Boolean,
    exportEnabled: Boolean,
    onEdit: () -> Unit,
    onInfo: () -> Unit,
    onPin: () -> Unit,
    onShare: () -> Unit,
    onArchive: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    val entry = detail.summary.entry
    var menuOpen by remember { mutableStateOf(false) }
    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit") }
    IconButton(
        onClick = onPin,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = if (entry.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Icon(Icons.Filled.Star, contentDescription = if (entry.pinned) "Unpin" else "Pin")
    }
    IconButton(onClick = onShare, enabled = shareEnabled) {
        Icon(Icons.Filled.Share, contentDescription = "Share file")
    }
    IconButton(onClick = onInfo) { Icon(Icons.Filled.Info, contentDescription = "Details") }
    Box {
        IconButton(onClick = { menuOpen = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "More actions")
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Export as one PDF") },
                enabled = exportEnabled,
                onClick = { menuOpen = false; onExport() },
            )
            DropdownMenuItem(
                text = { Text(if (entry.archived) "Unarchive" else "Archive") },
                onClick = { menuOpen = false; onArchive() },
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                onClick = { menuOpen = false; onDelete() },
            )
        }
    }
}

@Composable
private fun LoadedContent(
    detail: EntryDetail,
    selectedIndex: Int,
    viewer: ViewerState,
    exporting: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        if (detail.files.size > 1) {
            PrimaryScrollableTabRow(selectedTabIndex = clampSelectedIndex(selectedIndex, detail.files.size)) {
                detail.files.forEachIndexed { index, file ->
                    Tab(
                        selected = index == selectedIndex,
                        onClick = { onSelect(index) },
                        text = { Text(fileTabLabel(file, index), maxLines = 1) },
                    )
                }
            }
        }
        if (exporting) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        AnimatedContent(
            targetState = viewer,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = { TijoriMotion.fadeThrough() },
            contentKey = { it.key },
            label = "detailViewer",
        ) { target ->
            when (target) {
                ViewerState.Loading -> CenteredBox { CircularProgressIndicator() }
                is ViewerState.Error -> CenteredBox {
                    Text(
                        target.message,
                        modifier = Modifier.padding(TijoriTheme.spacing.lg),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                is ViewerState.Image -> {
                    val image = remember(target.bitmap) { target.bitmap.asImageBitmap() }
                    ZoomableImage(image, "Image", Modifier.navigationBarsPadding())
                }
                is ViewerState.Pdf -> PdfViewer(target.renderer, target.aspectRatios)
            }
        }
    }
}

@Composable
private fun CenteredBox(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailInfoSheet(detail: EntryDetail, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    val rows = remember(detail.summary) {
        val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        metadataRows(detail.summary, LocalDate.now()) { formatter.format(it) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        // Scrolls so every row stays reachable on short (landscape) screens.
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = spacing.lg)) {
            Text(
                "Details",
                modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.sm),
                style = MaterialTheme.typography.titleLarge,
            )
            rows.forEach { MetaRowItem(it) }
        }
    }
}

@Composable
private fun MetaRowItem(row: MetaRow) {
    SettingsRow(
        headlineContent = { Text(row.value) },
        // One node that announces the label first ("Owner, <value>"); the visual order is unchanged.
        modifier = Modifier.clearAndSetSemantics { contentDescription = row.description },
        supportingContent = { Text(row.label) },
    )
}
