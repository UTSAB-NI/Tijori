package com.mjolnir.tijori.ui.entries.owner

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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.ui.components.BackNavigationIcon
import com.mjolnir.tijori.ui.components.StatusMessage
import com.mjolnir.tijori.ui.components.TijoriTopBar
import com.mjolnir.tijori.ui.entries.shared.EntryRow
import com.mjolnir.tijori.ui.entries.shared.EntryRowStyle
import com.mjolnir.tijori.ui.entries.shared.EntryRowUi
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
    ) : OwnerBody
}

/** The documents of one owner in one category, with folder chips and an Archived toggle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerScreen(
    categoryId: String,
    ownerId: String,
    onBack: () -> Unit,
    onEntryClick: (String) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OwnerViewModel = hiltViewModel<OwnerViewModel, OwnerViewModel.Factory>(
        key = "$categoryId:$ownerId",
        creationCallback = { it.create(OwnerTarget(categoryId, ownerId)) },
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val spacing = TijoriTheme.spacing
    val body = remember(state) {
        val listing = state.listing
        when {
            !state.loaded -> OwnerBody.Loading
            !state.archived && listing.rows.isEmpty() && listing.selectedFolderId == null -> OwnerBody.Empty
            else -> OwnerBody.Documents(listing.folderChips, listing.selectedFolderId, state.archived, listing.rows)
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
                        state.categoryName?.let {
                            Text(
                                it,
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
                        selectedFolderId = target.selectedFolderId,
                        archived = target.archived,
                        onFolderChange = viewModel::onFolderChange,
                        onArchivedChange = viewModel::onArchivedChange,
                    )
                    if (target.rows.isEmpty()) {
                        StatusMessage(
                            icon = Icons.Filled.Lock,
                            title = "No archived documents",
                            modifier = Modifier.fillMaxSize().padding(spacing.xxl),
                        )
                    } else {
                        DocumentList(rows = target.rows, onEntryClick = onEntryClick)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterRow(
    chips: List<FolderChip>,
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
        FilterChip(
            selected = archived,
            onClick = { onArchivedChange(!archived) },
            label = { Text("Archived") },
        )
    }
}

@Composable
private fun DocumentList(rows: List<EntryRowUi>, onEntryClick: (String) -> Unit) {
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
