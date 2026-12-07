package com.mjolnir.tijori.ui.entries.owner

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import com.mjolnir.tijori.ui.entries.shared.folderIcon
import com.mjolnir.tijori.ui.entries.shared.categoryColors
import com.mjolnir.tijori.ui.entries.shared.DEFAULT_FOLDER_COLOR_KEY
import com.mjolnir.tijori.ui.entries.shared.ExpiryBadge
import com.mjolnir.tijori.ui.entries.shared.ExpiryTone
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.produceState
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import com.mjolnir.tijori.ui.components.FolderIcon
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.ui.components.BackNavigationIcon
import com.mjolnir.tijori.ui.components.IconChip
import com.mjolnir.tijori.ui.components.StatusMessage
import com.mjolnir.tijori.ui.components.TijoriTopBar
import com.mjolnir.tijori.ui.components.VaultCard
import com.mjolnir.tijori.ui.entries.shared.EntryRow
import com.mjolnir.tijori.ui.entries.shared.EntryRowStyle
import com.mjolnir.tijori.ui.entries.shared.EntryRowUi
import com.mjolnir.tijori.ui.entries.shared.countLabel
import com.mjolnir.tijori.ui.entries.shared.ExpiryBadges
import com.mjolnir.tijori.ui.entries.shared.fabClearance
import com.mjolnir.tijori.ui.motion.FabSharedKey
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.motion.documentSharedBounds
import com.mjolnir.tijori.ui.theme.TijoriTheme

/** What fills the body under the top bar. */
@Immutable
private sealed interface OwnerBody {
    data object Loading : OwnerBody

    /** The owner has no non-archived documents left. */
    data object Empty : OwnerBody

    data class Documents(
        val chips: List<FolderChip>,
        val selectedFolderId: String?,
        val archived: Boolean,
        val rows: List<EntryRowUi>,
        val folderGroups: List<FolderGroup>,
        val grouped: Boolean,
        val showFolderChips: Boolean,
        val header: String?,
    ) : OwnerBody
}

/**
 * One owner in one category. Depending on the category it lists the documents (with folder chips), or folder
 * cards that open [folderKey]-scoped copies of this screen with that folder's documents. All variants have an
 * Archived toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerScreen(
    categoryId: String,
    ownerId: String,
    folderKey: String?,
    onBack: () -> Unit,
    onEntryClick: (String) -> Unit,
    onOpenSingle: (String) -> Unit,
    onFolderClick: (String) -> Unit,
    onCompare: (String, String) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OwnerViewModel = hiltViewModel<OwnerViewModel, OwnerViewModel.Factory>(
        key = "$categoryId:$ownerId:$folderKey",
        creationCallback = { it.create(OwnerTarget(categoryId, ownerId, folderKey)) },
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val spacing = TijoriTheme.spacing
    // A lone document opens straight away (the owner screen is replaced, so Back returns to the category).
    // The user can still reach this screen's list: it only auto-opens once per visit.
    var autoOpened by rememberSaveable { mutableStateOf(false) }
    val single = if (state.loaded) singleDocumentToOpen(state.listing, folderKey, state.archived) else null
    val currentOpenSingle by rememberUpdatedState(onOpenSingle)
    LaunchedEffect(single) {
        if (single != null && !autoOpened) {
            autoOpened = true
            currentOpenSingle(single)
        }
    }
    val body = remember(state) {
        val listing = state.listing
        when {
            !state.loaded -> OwnerBody.Loading
            !state.archived && listing.rows.isEmpty() && listing.folderGroups.isEmpty() &&
                listing.selectedFolderId == null -> OwnerBody.Empty
            else -> OwnerBody.Documents(
                chips = listing.folderChips,
                selectedFolderId = listing.selectedFolderId,
                archived = state.archived,
                rows = listing.rows,
                folderGroups = listing.folderGroups,
                grouped = listing.grouped,
                showFolderChips = folderKey == null && !listing.grouped,
                header = listing.header,
            )
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TijoriTopBar(
                title = {
                    Column {
                        Text(state.ownerName ?: "Documents", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        state.categoryName?.let { category ->
                            Text(
                                if (state.folderName != null) "$category \u00B7 ${state.folderName}" else category,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = { BackNavigationIcon(onBack) },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddClick,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add document") },
                modifier = Modifier
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    )
                    .documentSharedBounds(FabSharedKey, clipShape = MaterialTheme.shapes.large),
            )
        },
    ) { padding ->
        AnimatedContent(
            targetState = body,
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            transitionSpec = { TijoriMotion.fadeThrough() },
            contentKey = { it::class },
            label = "ownerBody",
        ) { target ->
            when (target) {
                OwnerBody.Loading -> Box(Modifier.fillMaxSize())
                OwnerBody.Empty -> Column(Modifier.fillMaxSize()) {
                    FilterRow(
                        chips = emptyList(),
                        showFolderChips = folderKey == null,
                        selectedFolderId = null,
                        archived = false,
                        onFolderChange = viewModel::onFolderChange,
                        onArchivedChange = viewModel::onArchivedChange,
                    )
                    StatusMessage(
                        icon = Icons.Filled.Lock,
                        title = "No documents here yet",
                        modifier = Modifier.fillMaxSize().padding(spacing.xxl),
                        supportingContent = {
                            Text(
                                "Archived documents, if any, are behind the Archived chip.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        actionContent = { Button(onClick = onAddClick) { Text("Add document") } },
                    )
                }
                is OwnerBody.Documents -> Column(Modifier.fillMaxSize()) {
                    FilterRow(
                        chips = target.chips,
                        showFolderChips = target.showFolderChips,
                        selectedFolderId = target.selectedFolderId,
                        archived = target.archived,
                        onFolderChange = viewModel::onFolderChange,
                        onArchivedChange = viewModel::onArchivedChange,
                    )
                    if (target.grouped) {
                        FolderList(groups = target.folderGroups, onFolderClick = onFolderClick)
                    } else if (target.rows.isEmpty()) {
                        StatusMessage(
                            icon = Icons.Filled.Lock,
                            title = "No archived documents",
                            modifier = Modifier.fillMaxSize().padding(spacing.xxl),
                        )
                    } else {
                        if (folderKey != null) {
                            FolderGallery(
                                rows = target.rows,
                                header = target.header,
                                onEntryClick = onEntryClick,
                                onCompare = onCompare,
                                cover = viewModel::cover,
                            )
                        } else {
                            DocumentList(rows = target.rows, onEntryClick = onEntryClick)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterRow(
    chips: List<FolderChip>,
    showFolderChips: Boolean,
    selectedFolderId: String?,
    archived: Boolean,
    onFolderChange: (String?) -> Unit,
    onArchivedChange: (Boolean) -> Unit,
) {
    val spacing = TijoriTheme.spacing
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = spacing.lg, vertical = spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        if (showFolderChips) {
            FilterChip(
                selected = selectedFolderId == null,
                onClick = { onFolderChange(null) },
                label = { Text("All") },
            )
            chips.forEach { chip ->
                FilterChip(
                    selected = selectedFolderId == chip.id,
                    onClick = { onFolderChange(chip.id) },
                    label = { Text(chip.name) },
                )
            }
        }
        FilterChip(
            selected = archived,
            onClick = { onArchivedChange(!archived) },
            label = { Text("Archived") },
        )
    }
}

@Composable
private fun DocumentList(rows: List<EntryRowUi>, onEntryClick: (String) -> Unit, selected: Set<String>? = null) {
    val spacing = TijoriTheme.spacing
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = spacing.lg,
            top = spacing.sm,
            end = spacing.lg,
            bottom = fabClearance(),
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        items(rows, key = { it.id }, contentType = { "entry" }) { row ->
            val onClick = remember(row.id, onEntryClick) { { onEntryClick(row.id) } }
            EntryRow(
                row = row,
                style = EntryRowStyle.Owner,
                onClick = onClick,
                selected = selected?.let { row.id in it },
                modifier = Modifier.animateItem(
                    fadeInSpec = TijoriMotion.effects(),
                    placementSpec = TijoriMotion.spatial(),
                    fadeOutSpec = TijoriMotion.effects(),
                ),
            )
        }
        item(key = "bottom-inset", contentType = "inset") {
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
        }
    }
}

@Composable
private fun FolderList(groups: List<FolderGroup>, onFolderClick: (String) -> Unit) {
    val spacing = TijoriTheme.spacing
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = spacing.lg,
            top = spacing.sm,
            end = spacing.lg,
            bottom = fabClearance(),
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        items(groups, key = { it.key }, contentType = { "folder" }) { group ->
            val onClick = remember(group.key, onFolderClick) { { onFolderClick(group.key) } }
            FolderCard(
                group = group,
                onClick = onClick,
                modifier = Modifier.animateItem(
                    fadeInSpec = TijoriMotion.effects(),
                    placementSpec = TijoriMotion.spatial(),
                    fadeOutSpec = TijoriMotion.effects(),
                ),
            )
        }
        item(key = "bottom-inset", contentType = "inset") {
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
        }
    }
}

@Composable
private fun FolderCard(group: FolderGroup, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    val scheme = MaterialTheme.colorScheme
    VaultCard(onClick = onClick, modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            val look = categoryColors(group.colorKey.ifEmpty { DEFAULT_FOLDER_COLOR_KEY })
            IconChip(folderIcon(group.iconKey), container = look.container, content = look.content)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(group.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(countLabel(group.count, "document"), group.totalLabel).joinToString(" \u00B7 "),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                ExpiryBadges(expired = group.expiredCount, soon = group.expiringCount)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The documents of one folder as a gallery of cards (first-page thumbnail, name, date, amount) or as a
 * list, with the folder total on top. A card opens its document straight away. Pinch the grid (or tap the
 * size button) for 1, 2 or 3 cards per row. "Compare" picks two documents and opens them side by side.
 */
@Composable
private fun FolderGallery(
    rows: List<EntryRowUi>,
    header: String?,
    onEntryClick: (String) -> Unit,
    onCompare: (String, String) -> Unit,
    cover: suspend (EntryRowUi, Int) -> Bitmap?,
) {
    val spacing = TijoriTheme.spacing
    var gallery by rememberSaveable { mutableStateOf(true) }
    var columns by rememberSaveable { mutableIntStateOf(2) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var picked by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    // A document that disappeared (deleted, moved) cannot stay picked.
    val pickedNow = remember(rows, picked) { picked.filter { id -> rows.any { it.id == id } } }
    val onCardClick: (String) -> Unit = { id ->
        if (selecting) {
            picked = pickedNow.toggled(id)
        } else {
            onEntryClick(id)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = spacing.lg, end = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (selecting) "Pick two to compare (${pickedNow.size}/2)" else header.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (selecting) {
                TextButton(onClick = { selecting = false; picked = emptyList() }) { Text("Cancel") }
                TextButton(
                    onClick = {
                        onCompare(pickedNow[0], pickedNow[1])
                        selecting = false
                        picked = emptyList()
                    },
                    enabled = pickedNow.size == 2,
                ) { Text("Compare") }
            } else {
                if (rows.size >= 2) TextButton(onClick = { selecting = true }) { Text("Compare") }
                if (gallery) TextButton(onClick = { columns = nextColumns(columns) }) { Text("${columns}\u00D7") }
                TextButton(onClick = { gallery = !gallery }) { Text(if (gallery) "List" else "Gallery") }
            }
        }
        if (gallery) {
            val size = remember(columns) { thumbnailSizeFor(columns) }
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize().pinchColumns(columns) { columns = it },
                contentPadding = PaddingValues(
                    start = spacing.lg,
                    top = spacing.xs,
                    end = spacing.lg,
                    bottom = fabClearance(),
                ),
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                items(rows, key = { it.id }, contentType = { "card" }) { row ->
                    val onClick = remember(row.id, onCardClick) { { onCardClick(row.id) } }
                    GalleryCard(
                        row = row,
                        onClick = onClick,
                        cover = cover,
                        thumbnailSize = size,
                        selected = if (selecting) row.id in pickedNow else null,
                        modifier = Modifier.animateItem(
                            fadeInSpec = TijoriMotion.effects(),
                            placementSpec = TijoriMotion.spatial(),
                            fadeOutSpec = TijoriMotion.effects(),
                        ),
                    )
                }
                item(key = "bottom-inset", span = { GridItemSpan(maxLineSpan) }, contentType = "inset") {
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
                }
            }
        } else {
            DocumentList(
                rows = rows,
                onEntryClick = onCardClick,
                selected = if (selecting) pickedNow.toSet() else null,
            )
        }
    }
}

/** Observes a two-finger pinch on the grid (initial pass, nothing consumed) and asks for [columns] to change. */
private fun Modifier.pinchColumns(columns: Int, onChange: (Int) -> Unit): Modifier = pointerInput(columns) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var zoom = 1f
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } > 1) zoom *= event.calculateZoom()
        } while (event.changes.any { it.pressed })
        columnsAfterPinch(columns, zoom)?.let(onChange)
    }
}

@Composable
private fun GalleryCard(
    row: EntryRowUi,
    onClick: () -> Unit,
    cover: suspend (EntryRowUi, Int) -> Bitmap?,
    thumbnailSize: Int,
    selected: Boolean?,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    val scheme = MaterialTheme.colorScheme
    val thumbnail by produceState<ImageBitmap?>(null, row.coverFileId, thumbnailSize) {
        value = cover(row, thumbnailSize)?.asImageBitmap()
    }
    VaultCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            if (selected != null) stateDescription = if (selected) "Selected" else "Not selected"
        },
        containerColor = if (selected == true) scheme.primaryContainer else scheme.surfaceContainerLow,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = thumbnail
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    if (row.coverMimeType == "application/pdf") "PDF" else "",
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (selected == true) {
                Surface(
                    color = scheme.primary,
                    contentColor = scheme.onPrimary,
                    shape = CircleShape,
                    modifier = Modifier.align(Alignment.TopStart).padding(spacing.sm).size(28.dp),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.padding(4.dp))
                }
            }
            if (row.expiryTone != ExpiryTone.None && row.expiryLabel != null) {
                ExpiryBadge(
                    text = row.expiryLabel,
                    tone = row.expiryTone,
                    modifier = Modifier.align(Alignment.BottomStart).padding(spacing.sm),
                )
            }
            if (row.fileCount > 1) {
                Surface(
                    color = scheme.surface.copy(alpha = 0.85f),
                    contentColor = scheme.onSurface,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.align(Alignment.TopEnd).padding(spacing.sm),
                ) {
                    Text(
                        "${row.fileCount} pages",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                    )
                }
            }
        }
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(
                row.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val info = listOfNotNull(row.docDateLabel, row.amountLabel).joinToString(" \u00B7 ")
            if (info.isNotEmpty()) Text(
                info,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
