package com.mjolnir.tijori.ui.entries.detail

import com.mjolnir.tijori.domain.model.EntryFile
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import com.mjolnir.tijori.ui.components.ArchiveIcon
import com.mjolnir.tijori.ui.components.CopyIcon
import com.mjolnir.tijori.ui.components.DownloadIcon
import com.mjolnir.tijori.ui.components.PdfIcon
import com.mjolnir.tijori.ui.components.UnarchiveIcon
import com.mjolnir.tijori.ui.entries.shared.expiryLabel
import com.mjolnir.tijori.domain.rules.DocumentNames
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import android.app.Activity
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
private enum class DetailDialog { ShareFile, DownloadFile, DownloadAll, DownloadPdf, Delete }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    entryId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onAddAnother: (categoryId: String, ownerId: String, folderId: String?) -> Unit,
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

    // The viewer is always dark (like a photo viewer), so the status bar icons must be light while it is open.
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previous = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (previous != null) controller.isAppearanceLightStatusBars = previous }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = ViewerBackground,
        contentColor = ViewerContent,
        // The viewers own the bottom (navigation bar) inset so content can scroll behind it.
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Top,
        ),
        topBar = {
            ViewerTopBar(
                title = detail?.summary?.entry?.title.orEmpty(),
                subtitle = detail?.let { subtitleOf(it) },
                onBack = onBack,
                actions = {
                    if (detail != null) {
                        DetailActions(
                            detail = detail,
                            shareEnabled = canShareFile(true, viewer is ViewerState.Loading, fileCount),
                            downloads = downloadOptions(fileCount, detail.files.getOrNull(selectedIndex)?.mimeType == "application/pdf"),
                            downloadEnabled = !exporting,
                            onShare = { dialog = DetailDialog.ShareFile },
                            onInfo = { showInfo = true },
                            onEdit = { onEdit(entryId) },
                            onPin = viewModel::togglePinned,
                            onAddAnother = {
                                val e = detail.summary.entry
                                onAddAnother(e.categoryId, e.ownerId, e.folderId)
                            },
                            onArchive = viewModel::toggleArchived,
                            onDownload = { dialog = it },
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
                    onInfo = { showInfo = true },
                    loadImage = viewModel::loadPageImage,
                )
            }
        }
    }

    when (dialog) {
        DetailDialog.ShareFile -> ShareOptionsDialog(
            title = "Share a copy",
            confirmLabel = "Share",
            extraNote = null,
            onConfirm = { purpose -> dialog = null; viewModel.shareSelected(purpose) },
            onDismiss = { dialog = null },
        )
        DetailDialog.DownloadFile -> ShareOptionsDialog(
            title = "Download this file",
            confirmLabel = "Download",
            extraNote = "It is saved to Downloads/Tijori.",
            onConfirm = { purpose -> dialog = null; viewModel.shareSelected(purpose, download = true) },
            onDismiss = { dialog = null },
        )
        DetailDialog.DownloadAll -> ShareOptionsDialog(
            title = "Download all files",
            confirmLabel = "Download",
            extraNote = "Each file is saved separately to Downloads/Tijori.",
            onConfirm = { purpose -> dialog = null; viewModel.downloadAll(purpose) },
            onDismiss = { dialog = null },
        )
        DetailDialog.DownloadPdf -> ShareOptionsDialog(
            title = "Download as one PDF",
            confirmLabel = "Download",
            extraNote = "The PDF contains every file of this entry and is saved to Downloads/Tijori.",
            onConfirm = { purpose -> dialog = null; viewModel.exportPdf(purpose, download = true) },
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

private val ViewerBackground = Color(0xFF07080A)
private val ViewerContent = Color(0xFFE8E6E1)
private val ViewerMuted = Color(0xFFA8A6A0)

/** "2 Jul 2027 · ₹1,250", or null when the entry has neither a date nor an amount. */
private fun subtitleOf(detail: EntryDetail): String? {
    val entry = detail.summary.entry
    val date = entry.docDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    return listOfNotNull(date, entry.amountMinor?.let { DocumentNames.format(it) }).joinToString(" \u00B7 ").ifEmpty { null }
}

/** Slim top bar for the dark viewer: back, name with date and amount below it, then the actions. */
@Composable
private fun ViewerTopBar(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .padding(horizontal = TijoriTheme.spacing.xs, vertical = TijoriTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ViewerContent)
        }
        Column(Modifier.weight(1f).padding(horizontal = TijoriTheme.spacing.xs)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = ViewerContent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ViewerMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        actions()
    }
}

@Composable
private fun DetailActions(
    detail: EntryDetail,
    shareEnabled: Boolean,
    downloads: DownloadOptions,
    downloadEnabled: Boolean,
    onShare: () -> Unit,
    onInfo: () -> Unit,
    onEdit: () -> Unit,
    onPin: () -> Unit,
    onAddAnother: () -> Unit,
    onArchive: () -> Unit,
    onDownload: (DetailDialog) -> Unit,
    onDelete: () -> Unit,
) {
    val entry = detail.summary.entry
    var menuOpen by remember { mutableStateOf(false) }
    IconButton(onClick = onShare, enabled = shareEnabled) {
        Icon(Icons.Filled.Share, contentDescription = "Share file", tint = if (shareEnabled) ViewerContent else ViewerMuted)
    }
    IconButton(onClick = onInfo) { Icon(Icons.Filled.Info, contentDescription = "Details", tint = ViewerContent) }
    Box {
        IconButton(onClick = { menuOpen = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "More actions", tint = ViewerContent)
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Edit") },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                onClick = { menuOpen = false; onEdit() },
            )
            DropdownMenuItem(
                text = { Text("Add another like this") },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                onClick = { menuOpen = false; onAddAnother() },
            )
            DropdownMenuItem(
                text = { Text(if (entry.pinned) "Unpin" else "Pin to Home") },
                leadingIcon = { Icon(Icons.Filled.Star, contentDescription = null) },
                onClick = { menuOpen = false; onPin() },
            )
            if (downloads.file) {
                DropdownMenuItem(
                    text = { Text(if (downloads.asPdf) "Download image" else "Download PDF") },
                    leadingIcon = { Icon(DownloadIcon, contentDescription = null) },
                    enabled = downloadEnabled,
                    onClick = { menuOpen = false; onDownload(DetailDialog.DownloadFile) },
                )
            }
            if (downloads.all) {
                DropdownMenuItem(
                    text = { Text("Download all files") },
                    leadingIcon = { Icon(DownloadIcon, contentDescription = null) },
                    enabled = downloadEnabled,
                    onClick = { menuOpen = false; onDownload(DetailDialog.DownloadAll) },
                )
            }
            if (downloads.asPdf) {
                DropdownMenuItem(
                    text = { Text("Download as PDF") },
                    leadingIcon = { Icon(PdfIcon, contentDescription = null) },
                    enabled = downloadEnabled,
                    onClick = { menuOpen = false; onDownload(DetailDialog.DownloadPdf) },
                )
            }
            DropdownMenuItem(
                text = { Text(if (entry.archived) "Unarchive" else "Archive") },
                leadingIcon = {
                    Icon(if (entry.archived) UnarchiveIcon else ArchiveIcon, contentDescription = null)
                },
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
    onInfo: () -> Unit,
    loadImage: suspend (String) -> android.graphics.Bitmap?,
    modifier: Modifier = Modifier,
) {
    val count = detail.files.size
    val current = clampSelectedIndex(selectedIndex, count)
    val pagerState = rememberPagerState(initialPage = current) { count }
    // Follow the finger: the settled page becomes the selected file (which also loads a PDF for it) ...
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page -> onSelect(page) }
    }
    // ... and the buttons (or anything else changing the selection) move the pager.
    LaunchedEffect(current) {
        if (pagerState.currentPage != current && pagerState.targetPage != current) pagerState.animateScrollToPage(current)
    }
    var zoomed by remember { mutableStateOf(false) }
    LaunchedEffect(pagerState.currentPage) { zoomed = false }

    Column(modifier.fillMaxSize()) {
        if (exporting) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            userScrollEnabled = !zoomed,
            pageSpacing = TijoriTheme.spacing.md,
            beyondViewportPageCount = 1,
            key = { index -> detail.files.getOrNull(index)?.id ?: index },
        ) { page ->
            val file = detail.files.getOrNull(page)
            if (file != null) {
                FilePage(
                    file = file,
                    isCurrent = page == current,
                    viewer = viewer,
                    loadImage = loadImage,
                    onZoomChanged = { z -> if (page == pagerState.currentPage) zoomed = z },
                )
            }
        }
        FieldStrip(detail.fields)
        ViewerControls(detail = detail, selectedIndex = selectedIndex, onSelect = onSelect, onInfo = onInfo)
    }
}

/** One page of the pager: an image (decoded on demand), or the PDF viewer once its file is the selected one. */
@Composable
private fun FilePage(
    file: EntryFile,
    isCurrent: Boolean,
    viewer: ViewerState,
    loadImage: suspend (String) -> android.graphics.Bitmap?,
    onZoomChanged: (Boolean) -> Unit,
) {
    if (file.mimeType != "application/pdf") {
        var failed by remember(file.id) { mutableStateOf(false) }
        val bitmap by produceState<ImageBitmap?>(null, file.id) {
            val loaded = loadImage(file.id)
            failed = loaded == null
            value = loaded?.asImageBitmap()
        }
        val image = bitmap
        when {
            image != null -> ZoomableImage(image, "Image", Modifier, onZoomChanged = onZoomChanged)
            failed -> CenteredBox { Text("Could not open this file.", color = MaterialTheme.colorScheme.error) }
            else -> CenteredBox { CircularProgressIndicator(color = ViewerContent) }
        }
        return
    }
    when {
        isCurrent && viewer is ViewerState.Pdf && viewer.fileId == file.id -> PdfViewer(viewer.renderer, viewer.aspectRatios)
        isCurrent && viewer is ViewerState.Error -> CenteredBox {
            Text(viewer.message, modifier = Modifier.padding(TijoriTheme.spacing.lg), color = MaterialTheme.colorScheme.error)
        }
        isCurrent -> CenteredBox { CircularProgressIndicator(color = ViewerContent) }
        else -> CenteredBox { Text("PDF", style = MaterialTheme.typography.titleLarge, color = ViewerMuted) }
    }
}

/** The document's first field (e.g. its number) with a one-tap copy, above the page controls. */
@Composable
private fun FieldStrip(fields: List<com.mjolnir.tijori.domain.model.FieldValue>) {
    val first = fields.firstOrNull() ?: return
    val context = LocalContext.current
    val spacing = TijoriTheme.spacing
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = spacing.lg, end = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(first.field.label, style = MaterialTheme.typography.labelSmall, color = ViewerMuted)
            Text(
                displayValue(first),
                style = MaterialTheme.typography.titleMedium,
                color = ViewerContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = { copyToClipboard(context, first.field.label, first.value) }) {
            Icon(CopyIcon, contentDescription = "Copy ${first.field.label}", tint = ViewerContent)
        }
    }
}

/** One field in the details sheet, with a copy button. */
@Composable
private fun FieldRowItem(fv: com.mjolnir.tijori.domain.model.FieldValue) {
    val context = LocalContext.current
    SettingsRow(
        headlineContent = { Text(displayValue(fv)) },
        supportingContent = { Text(fv.field.label) },
        trailingContent = {
            IconButton(onClick = { copyToClipboard(context, fv.field.label, fv.value) }) {
                Icon(CopyIcon, contentDescription = "Copy ${fv.field.label}")
            }
        },
    )
}

/** Bottom bar: previous / "2 of 3 · Back" / next for multi-file documents, and the expiry state. */
@Composable
private fun ViewerControls(
    detail: EntryDetail,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onInfo: () -> Unit,
) {
    val spacing = TijoriTheme.spacing
    val count = detail.files.size
    val index = clampSelectedIndex(selectedIndex, count)
    val entry = detail.summary.entry
    val expiry = remember(entry.expiryDate) { expiryLabel(LocalDate.now(), entry.expiryDate) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = spacing.sm, vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (count > 1) {
            IconButton(onClick = { onSelect(index - 1) }, enabled = index > 0) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Previous file",
                    tint = if (index > 0) ViewerContent else ViewerMuted,
                )
            }
            Text(
                "${index + 1} of $count \u00B7 ${fileTabLabel(detail.files[index], index)}",
                style = MaterialTheme.typography.labelLarge,
                color = ViewerContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
            )
            IconButton(onClick = { onSelect(index + 1) }, enabled = index < count - 1) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Next file",
                    tint = if (index < count - 1) ViewerContent else ViewerMuted,
                )
            }
        } else {
            Text(
                expiry ?: "Pinch to zoom, double-tap to fit",
                style = MaterialTheme.typography.labelLarge,
                color = ViewerMuted,
                modifier = Modifier.weight(1f).padding(horizontal = spacing.md),
            )
            TextButton(onClick = onInfo) { Text("Details", color = ViewerContent) }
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
            detail.fields.forEach { FieldRowItem(it) }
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
