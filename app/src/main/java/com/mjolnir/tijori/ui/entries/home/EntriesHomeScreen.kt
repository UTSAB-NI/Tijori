package com.mjolnir.tijori.ui.entries.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.ui.components.CompactSearchField
import com.mjolnir.tijori.ui.components.IconChip
import com.mjolnir.tijori.ui.components.SectionLabel
import com.mjolnir.tijori.ui.components.StatusMessage
import com.mjolnir.tijori.ui.components.VaultCard
import com.mjolnir.tijori.ui.entries.shared.CompactEntryChip
import com.mjolnir.tijori.ui.entries.shared.EntryRow
import com.mjolnir.tijori.ui.entries.shared.EntryRowStyle
import com.mjolnir.tijori.ui.entries.shared.EntryRowUi
import com.mjolnir.tijori.ui.entries.shared.ExpiryBadges
import com.mjolnir.tijori.ui.entries.shared.TileExpiryBadges
import com.mjolnir.tijori.ui.entries.shared.ExpiryBadges
import com.mjolnir.tijori.ui.entries.shared.ExpiryTone
import com.mjolnir.tijori.ui.entries.shared.PersonAvatar
import com.mjolnir.tijori.ui.entries.shared.categoryColors
import com.mjolnir.tijori.ui.entries.shared.categoryIcon
import com.mjolnir.tijori.ui.entries.shared.countLabel
import com.mjolnir.tijori.ui.entries.shared.fabClearance
import com.mjolnir.tijori.ui.motion.FabSharedKey
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.motion.documentSharedBounds
import com.mjolnir.tijori.ui.theme.HomeSection
import com.mjolnir.tijori.ui.theme.TijoriTheme

/** What fills the body under the search header. Each variant carries its own data so an exiting one keeps it. */
@Immutable
private sealed interface HomeBody {
    data object Loading : HomeBody
    data object EmptyVault : HomeBody
    data object NoResults : HomeBody
    data class Search(val results: List<EntryRowUi>) : HomeBody
    data class Browse(
        val tiles: List<CategoryTile>,
        val people: List<PersonTile>,
        val summary: VaultSummary,
        val pinned: List<EntryRowUi>,
        val expiringSoon: List<EntryRowUi>,
    ) : HomeBody
}

/**
 * Home: category tiles (with Pinned and Expiring soon strips above them) or, while a search is active,
 * a flat list of results. Entries open through [onEntryClick], a tile through [onCategoryClick].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntriesHomeScreen(
    onAddClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onEntryClick: (String) -> Unit,
    onCategoryClick: (String) -> Unit,
    onPersonClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EntriesHomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val spacing = TijoriTheme.spacing
    val gridState = rememberLazyGridState()
    // 0 = by category, 1 = by person; survives rotation and process death.
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val byPerson = mode == 1
    var reordering by rememberSaveable { mutableStateOf(false) }
    val fabExpanded by remember { derivedStateOf { gridState.firstVisibleItemIndex == 0 } }
    val body = remember(state) {
        val tiles = state.tiles
        when {
            tiles == null -> HomeBody.Loading // first emission pending (a few ms); avoids an "empty" flash
            state.isSearching -> state.searchResults
                ?.let { if (it.isEmpty()) HomeBody.NoResults else HomeBody.Search(it) }
                ?: HomeBody.Loading
            state.isVaultEmpty -> HomeBody.EmptyVault
            else -> HomeBody.Browse(tiles, state.people, vaultSummary(tiles, state.people), state.pinned, state.expiringSoon)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddClick,
                expanded = fabExpanded,
                // The name lives on the icon so it survives the collapsed (icon-only) state; the visible label
                // is cleared from semantics so the merged name is not announced twice when expanded.
                icon = { Icon(Icons.Filled.Add, contentDescription = "Add document") },
                text = { Text("Add", modifier = Modifier.clearAndSetSemantics {}) },
                modifier = Modifier
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    )
                    .documentSharedBounds(FabSharedKey, clipShape = MaterialTheme.shapes.large),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    .padding(start = spacing.lg, end = spacing.sm),
            ) {
                IconChip(
                    Icons.Filled.Lock,
                    container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.primary,
                    size = 32.dp,
                )
                Text("Tijori", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onSettingsClick) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings")
                }
            }
            CompactSearchField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                hint = "Search documents",
                modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.sm),
            )

            AnimatedContent(
                targetState = body,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = { TijoriMotion.fadeThrough() },
                contentKey = { it::class },
                label = "entriesHomeBody",
            ) { target ->
                when (target) {
                    HomeBody.Loading -> Box(Modifier.fillMaxSize())
                    HomeBody.EmptyVault -> StatusMessage(
                        icon = Icons.Filled.Lock,
                        title = "Your vault is empty",
                        modifier = Modifier.fillMaxSize().padding(spacing.xxl),
                        supportingContent = {
                            Text(
                                "Tap Add to add your first document. It is encrypted before it is stored.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                    HomeBody.NoResults -> StatusMessage(
                        icon = Icons.Filled.Search,
                        title = "No matching documents",
                        modifier = Modifier.fillMaxSize().padding(spacing.xxl),
                        supportingContent = {
                            Text(
                                "Try a different search.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                    is HomeBody.Search -> SearchResults(rows = target.results, onEntryClick = onEntryClick)
                    is HomeBody.Browse -> BrowseGrid(
                        body = target,
                        sections = sections,
                        gridState = gridState,
                        byPerson = byPerson,
                        onModeChange = { mode = if (it) 1 else 0 },
                        reordering = reordering && !byPerson,
                        onReorderingChange = { reordering = it },
                        onMoveCategory = viewModel::moveCategory,
                        onEntryClick = onEntryClick,
                        onCategoryClick = onCategoryClick,
                        onPersonClick = onPersonClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResults(rows: List<EntryRowUi>, onEntryClick: (String) -> Unit) {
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
        items(rows.size, key = { rows[it].id }, contentType = { "result" }) { index ->
            val row = rows[index]
            val onClick = remember(row.id, onEntryClick) { { onEntryClick(row.id) } }
            EntryRow(
                row = row,
                style = EntryRowStyle.Search,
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
private fun BrowseGrid(
    body: HomeBody.Browse,
    sections: List<HomeSection>,
    gridState: LazyGridState,
    byPerson: Boolean,
    onModeChange: (Boolean) -> Unit,
    reordering: Boolean,
    onReorderingChange: (Boolean) -> Unit,
    onMoveCategory: (id: String, delta: Int) -> Unit,
    onEntryClick: (String) -> Unit,
    onCategoryClick: (String) -> Unit,
    onPersonClick: (String) -> Unit,
) {
    val spacing = TijoriTheme.spacing
    // Only categories and people that hold documents get a card; the empty ones are managed in Settings.
    val tiles = remember(body.tiles) { body.tiles.filter { it.count > 0 } }
    val people = remember(body.people) { body.people.filter { it.count > 0 } }
    val expired = remember(body.expiringSoon) { body.expiringSoon.filter { it.expiryTone == ExpiryTone.Expired } }
    val soon = remember(body.expiringSoon) { body.expiringSoon.filter { it.expiryTone == ExpiryTone.Soon } }
    // Tiles scroll under the gesture bar; the last row clears the FAB, and a trailing spacer
    // (inset read in layout, not composition) clears the gesture bar and the IME.
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = gridState,
        contentPadding = PaddingValues(
            start = spacing.lg,
            top = spacing.xs,
            end = spacing.lg,
            bottom = fabClearance(),
        ),
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        modifier = Modifier.fillMaxSize(),
    ) {
        sections.forEach { section ->
            when (section) {
                HomeSection.Hero -> item(key = "hero", span = { GridItemSpan(maxLineSpan) }, contentType = "hero") {
                    VaultHero(body.summary)
                }
                HomeSection.Pinned -> if (body.pinned.isNotEmpty()) {
                    item(key = "pinned-strip", span = { GridItemSpan(maxLineSpan) }, contentType = "strip") {
                        Strip(title = "Pinned", rows = body.pinned, keyPrefix = "pinned", onEntryClick = onEntryClick)
                    }
                }
                HomeSection.Expired -> if (expired.isNotEmpty()) {
                    item(key = "expired-strip", span = { GridItemSpan(maxLineSpan) }, contentType = "strip") {
                        Strip(title = "Expired", rows = expired, keyPrefix = "expired", onEntryClick = onEntryClick)
                    }
                }
                HomeSection.ExpiringSoon -> if (soon.isNotEmpty()) {
                    item(key = "expiring-strip", span = { GridItemSpan(maxLineSpan) }, contentType = "strip") {
                        Strip(title = "Expiring soon", rows = soon, keyPrefix = "expiring", onEntryClick = onEntryClick)
                    }
                }
            }
        }
        item(key = "mode-toggle", span = { GridItemSpan(maxLineSpan) }, contentType = "toggle") {
            ModeToggle(
                byPerson = byPerson,
                onModeChange = onModeChange,
                reordering = reordering,
                onReorderingChange = onReorderingChange,
            )
        }
        if (byPerson) {
            items(
                people,
                key = { "person-${it.id}" },
                span = { GridItemSpan(maxLineSpan) },
                contentType = { "person" },
            ) { person ->
                val onClick = remember(person.id, onPersonClick) { { onPersonClick(person.id) } }
                PersonCard(
                    person = person,
                    onClick = onClick,
                    modifier = Modifier.animateItem(
                        fadeInSpec = TijoriMotion.effects(),
                        placementSpec = TijoriMotion.spatial(),
                        fadeOutSpec = TijoriMotion.effects(),
                    ),
                )
            }
        } else {
            itemsIndexed(tiles, key = { _, t -> "tile-${t.id}" }, contentType = { _, _ -> "tile" }) { index, tile ->
                val onClick = remember(tile.id, onCategoryClick) { { onCategoryClick(tile.id) } }
                val onMove = remember(tile.id, onMoveCategory) { { delta: Int -> onMoveCategory(tile.id, delta) } }
                CategoryTileCard(
                    tile = tile,
                    onClick = onClick,
                    reorder = if (reordering) {
                        TileReorder(canEarlier = index > 0, canLater = index < tiles.lastIndex, onMove = onMove)
                    } else {
                        null
                    },
                    modifier = Modifier.animateItem(
                        fadeInSpec = TijoriMotion.effects(),
                        placementSpec = TijoriMotion.spatial(),
                        fadeOutSpec = TijoriMotion.effects(),
                    ),
                )
            }
        }
        item(key = "bottom-inset", span = { GridItemSpan(maxLineSpan) }, contentType = "inset") {
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
        }
    }
}

/** The hero card: a quiet gold-edged panel that says the vault is secured and how much is in it. */
@Composable
private fun VaultHero(summary: VaultSummary, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLarge
    val brush = remember(scheme.primaryContainer, scheme.surfaceContainerLow) {
        Brush.linearGradient(listOf(scheme.primaryContainer, scheme.surfaceContainerLow))
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(brush)
            .semantics(mergeDescendants = true) {}
            .padding(spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        IconChip(Icons.Filled.Lock, container = scheme.primary, content = scheme.onPrimary, size = 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            val greeting = remember { greetingFor(LocalTime.now().hour) }
            Text(greeting.uppercase(), style = MaterialTheme.typography.labelSmall, color = scheme.onPrimaryContainer)
            Text("Vault secured", style = MaterialTheme.typography.titleLarge, color = scheme.onPrimaryContainer)
            Text(
                "${countLabel(summary.documents, "document")} \u00B7 ${peopleLabel(summary.people)}",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onPrimaryContainer,
            )
            ExpiryBadges(expired = summary.expired, soon = summary.expiring)
        }
    }
}

@Composable
private fun ModeToggle(
    byPerson: Boolean,
    onModeChange: (Boolean) -> Unit,
    reordering: Boolean,
    onReorderingChange: (Boolean) -> Unit,
) {
    val spacing = TijoriTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(if (byPerson) "People" else "Categories", modifier = Modifier.weight(1f))
            if (!byPerson) {
                TextButton(onClick = { onReorderingChange(!reordering) }) {
                    Text(if (reordering) "Done" else "Reorder")
                }
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !byPerson,
                onClick = { onModeChange(false) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) { Text("By category") }
            SegmentedButton(
                selected = byPerson,
                onClick = { onModeChange(true) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) { Text("By person") }
        }
    }
}

@Composable
private fun Strip(
    title: String,
    rows: List<EntryRowUi>,
    keyPrefix: String,
    onEntryClick: (String) -> Unit,
) {
    val spacing = TijoriTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        SectionLabel(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            items(rows, key = { "$keyPrefix-${it.id}" }, contentType = { "chip" }) { row ->
                val onClick = remember(row.id, onEntryClick) { { onEntryClick(row.id) } }
                CompactEntryChip(row = row, onClick = onClick)
            }
        }
    }
}

/** Move controls shown on a tile while Home is in reorder mode. */
@Immutable
private class TileReorder(val canEarlier: Boolean, val canLater: Boolean, val onMove: (Int) -> Unit)

@Composable
private fun CategoryTileCard(
    tile: CategoryTile,
    onClick: () -> Unit,
    reorder: TileReorder?,
    modifier: Modifier = Modifier,
) {
    val spacing = TijoriTheme.spacing
    val colors = categoryColors(tile.colorKey)
    VaultCard(
        onClick = if (reorder == null) onClick else null,
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            IconChip(categoryIcon(tile.iconKey), colors.container, colors.content)
            Spacer(Modifier.size(spacing.xs))
            Text(tile.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                countLabel(tile.count, "document"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TileExpiryBadges(expired = tile.expiredCount, soon = tile.expiringCount)
            if (reorder != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconButton(onClick = { reorder.onMove(-1) }, enabled = reorder.canEarlier) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Move ${tile.name} earlier")
                    }
                    IconButton(onClick = { reorder.onMove(1) }, enabled = reorder.canLater) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Move ${tile.name} later")
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonCard(person: PersonTile, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    VaultCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            PersonAvatar(person.name, size = 44.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(person.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    countLabel(person.count, "document"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ExpiryBadges(expired = person.expiredCount, soon = person.expiringCount)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
