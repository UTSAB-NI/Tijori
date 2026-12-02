package com.mjolnir.tijori.ui.entries.person

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mjolnir.tijori.ui.components.BackNavigationIcon
import com.mjolnir.tijori.ui.components.IconChip
import com.mjolnir.tijori.ui.components.StatusMessage
import com.mjolnir.tijori.ui.components.TijoriTopBar
import com.mjolnir.tijori.ui.components.VaultCard
import com.mjolnir.tijori.ui.entries.shared.ExpiryBadge
import com.mjolnir.tijori.ui.entries.shared.ExpiryTone
import com.mjolnir.tijori.ui.entries.shared.categoryColors
import com.mjolnir.tijori.ui.entries.shared.categoryIcon
import com.mjolnir.tijori.ui.entries.shared.fabClearance
import com.mjolnir.tijori.ui.motion.FabSharedKey
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.motion.documentSharedBounds
import com.mjolnir.tijori.ui.theme.TijoriTheme

/** What fills the body. Each variant carries its own data so an exiting variant keeps its content. */
private sealed interface PersonBody {
    data object Loading : PersonBody
    data class Empty(val name: String) : PersonBody
    data class Groups(val groups: List<PersonCategoryGroup>) : PersonBody
}

/**
 * Home's "People" view, second step: the categories in which one person has documents. A row opens the
 * person's documents in that category. [onAddClick] adds a document with this person preset as owner.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonScreen(
    personId: String,
    onBack: () -> Unit,
    onCategoryClick: (categoryId: String) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PersonViewModel = hiltViewModel<PersonViewModel, PersonViewModel.Factory>(
        key = personId,
        creationCallback = { it.create(personId) },
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val spacing = TijoriTheme.spacing
    val title = state.name ?: "Person"
    val body = remember(state.loaded, state.groups, state.name) {
        when {
            !state.loaded -> PersonBody.Loading
            state.groups.isEmpty() -> PersonBody.Empty(title)
            else -> PersonBody.Groups(state.groups)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TijoriTopBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
            label = "personBody",
        ) { target ->
            when (target) {
                PersonBody.Loading -> Box(Modifier.fillMaxSize())
                is PersonBody.Empty -> StatusMessage(
                    icon = Icons.Filled.Add,
                    title = "No documents for ${target.name} yet",
                    modifier = Modifier.fillMaxSize().padding(spacing.xxl),
                    actionContent = { Button(onClick = onAddClick) { Text("Add document") } },
                )
                is PersonBody.Groups -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = spacing.lg,
                        top = spacing.sm,
                        end = spacing.lg,
                        bottom = fabClearance(),
                    ),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    items(target.groups, key = { it.categoryId }, contentType = { "category" }) { group ->
                        val onClick = remember(group.categoryId, onCategoryClick) { { onCategoryClick(group.categoryId) } }
                        CategoryRow(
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
}

@Composable
private fun CategoryRow(group: PersonCategoryGroup, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    val colors = categoryColors(group.colorKey)
    VaultCard(onClick = onClick, modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            IconChip(categoryIcon(group.iconKey), colors.container, colors.content)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(group.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    group.countText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (group.expiringCount > 0) {
                    ExpiryBadge(text = "${group.expiringCount} expiring soon", tone = ExpiryTone.Soon)
                }
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
