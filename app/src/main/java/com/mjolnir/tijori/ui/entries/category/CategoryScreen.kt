package com.mjolnir.tijori.ui.entries.category

import com.mjolnir.tijori.domain.rules.NameCheck
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.ui.components.BackNavigationIcon
import com.mjolnir.tijori.ui.components.StatusMessage
import com.mjolnir.tijori.ui.components.TijoriTopBar
import com.mjolnir.tijori.ui.components.VaultCard
import com.mjolnir.tijori.ui.entries.shared.ExpiryBadges
import com.mjolnir.tijori.ui.entries.shared.PersonAvatar
import com.mjolnir.tijori.ui.entries.shared.categoryIcon
import com.mjolnir.tijori.ui.entries.shared.fabClearance
import com.mjolnir.tijori.ui.motion.FabSharedKey
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.motion.documentSharedBounds
import com.mjolnir.tijori.ui.organize.NameDialog
import com.mjolnir.tijori.ui.organize.validatePersonName
import com.mjolnir.tijori.ui.theme.TijoriTheme
import kotlinx.coroutines.launch

/** What fills the body. Each variant carries its own data so an exiting variant keeps its content. */
private sealed interface CategoryBody {
    data object Loading : CategoryBody
    data class Empty(val categoryName: String, val iconKey: String?) : CategoryBody
    data class Owners(val owners: List<OwnerGroup>) : CategoryBody
}

/**
 * The owner step of a category: one row per person who has documents in it (always shown, even for one
 * owner). [onAddClick] gets the owner to preset, or null for the plain category preset.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryScreen(
    categoryId: String,
    onBack: () -> Unit,
    onOwnerClick: (ownerId: String) -> Unit,
    onAddClick: (ownerId: String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoryViewModel = hiltViewModel<CategoryViewModel, CategoryViewModel.Factory>(
        key = categoryId,
        creationCallback = { it.create(categoryId) },
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val spacing = TijoriTheme.spacing
    val scope = rememberCoroutineScope()
    var showPersonDialog by rememberSaveable { mutableStateOf(false) }
    val title = state.name ?: "Category"
    val body = remember(state.loaded, state.owners, state.name, state.iconKey) {
        when {
            !state.loaded -> CategoryBody.Loading
            state.owners.isEmpty() -> CategoryBody.Empty(title, state.iconKey)
            else -> CategoryBody.Owners(state.owners)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TijoriTopBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackNavigationIcon(onBack) },
                actions = { TextButton(onClick = { showPersonDialog = true }) { Text("Add person") } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAddClick(null) },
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
        val contentModifier = Modifier
            .padding(padding)
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
        AnimatedContent(
            targetState = body,
            modifier = contentModifier,
            transitionSpec = { TijoriMotion.fadeThrough() },
            contentKey = { it::class },
            label = "categoryBody",
        ) { target ->
            when (target) {
                CategoryBody.Loading -> Box(Modifier.fillMaxSize())
                is CategoryBody.Empty -> StatusMessage(
                    icon = categoryIcon(target.iconKey ?: ""),
                    title = "No documents in ${target.categoryName} yet",
                    modifier = Modifier.fillMaxSize().padding(spacing.xxl),
                    actionContent = { Button(onClick = { onAddClick(null) }) { Text("Add document") } },
                )
                is CategoryBody.Owners -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = spacing.lg,
                        top = spacing.sm,
                        end = spacing.lg,
                        bottom = fabClearance(),
                    ),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    items(target.owners, key = { it.ownerId }, contentType = { "owner" }) { group ->
                        val onClick = remember(group.ownerId, onOwnerClick) { { onOwnerClick(group.ownerId) } }
                        OwnerRow(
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
        }
    }

    if (showPersonDialog) {
        NameDialog(
            title = "New person",
            initialName = "",
            // An existing name is allowed: that person is chosen instead of a new one being created.
            validate = { raw ->
                when (val check = validatePersonName(raw, state.people)) {
                    NameCheck.Duplicate -> NameCheck.Valid(raw.trim())
                    else -> check
                }
            },
            onSave = { name ->
                showPersonDialog = false
                // The person only appears in this list once they have a document, so go straight to adding one.
                scope.launch { viewModel.createPerson(name)?.let { id -> onAddClick(id) } }
            },
            onDismiss = { showPersonDialog = false },
        )
    }
}

@Composable
private fun OwnerRow(group: OwnerGroup, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    VaultCard(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            PersonAvatar(group.name)
            Text(
                group.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                group.countText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ExpiryBadges(expired = group.expiredCount, soon = group.expiringCount)
        }
    }
}
