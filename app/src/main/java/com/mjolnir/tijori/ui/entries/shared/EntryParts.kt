package com.mjolnir.tijori.ui.entries.shared

import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mjolnir.tijori.ui.components.VaultCard
import com.mjolnir.tijori.ui.theme.TijoriTheme

/** Height of an extended FAB; lists keep this much (plus gaps) free at the bottom. */
val ExtendedFabHeight: Dp = 56.dp

/** Bottom content padding that clears an extended FAB; the system inset is added by a layout-phase spacer. */
@Composable
fun fabClearance(): Dp = TijoriTheme.spacing.lg + ExtendedFabHeight + TijoriTheme.spacing.lg

private val CompactChipMaxWidth = 220.dp

/** Small status pill: expiry state of an entry or "N expiring soon" on tiles and owner rows. */
@Composable
fun ExpiryBadge(text: String, tone: ExpiryTone, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    val scheme = MaterialTheme.colorScheme
    val container: Color
    val content: Color
    when (tone) {
        ExpiryTone.Expired -> { container = scheme.errorContainer; content = scheme.onErrorContainer }
        ExpiryTone.Soon -> { container = scheme.tertiaryContainer; content = scheme.onTertiaryContainer }
        ExpiryTone.None -> { container = scheme.surfaceVariant; content = scheme.onSurfaceVariant }
    }
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.small, modifier = modifier) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
        )
    }
}

/** Where a row is shown, which decides the secondary information it carries. */
enum class EntryRowStyle {
    /** Flat search result: category and owner. */
    Search,

    /** Inside one category and owner: file count and folder chip. */
    Owner,
}

/** Text-only entry row (no thumbnail). Merges its texts into one accessibility node; the tap opens the entry. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryRow(
    row: EntryRowUi,
    style: EntryRowStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Null outside selection mode; otherwise whether this row is picked. */
    selected: Boolean? = null,
) {
    val spacing = TijoriTheme.spacing
    VaultCard(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        containerColor = if (selected == true) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            if (selected != null) stateDescription = if (selected) "Selected" else "Not selected"
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(
                    row.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (row.pinned) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = "Pinned",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(spacing.lg),
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                when (style) {
                    EntryRowStyle.Search -> Text(
                        "${row.categoryName}, ${row.ownerName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    EntryRowStyle.Owner -> {
                        val info = listOfNotNull(row.docDateLabel, row.amountLabel, row.fileCountLabel).joinToString(" \u00B7 ")
                        Text(
                            info,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (row.folderName != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    row.folderName,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                                )
                            }
                        }
                    }
                }
                if (row.expiryLabel != null) ExpiryBadge(text = row.expiryLabel, tone = row.expiryTone)
            }
        }
    }
}

/** Compact text chip for the Pinned and Expiring soon strips: title, category and owner, expiry. */
@Composable
fun CompactEntryChip(row: EntryRowUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    VaultCard(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.widthIn(max = CompactChipMaxWidth).semantics(mergeDescendants = true) {},
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Text(row.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${row.categoryName}, ${row.ownerName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.expiryLabel != null) ExpiryBadge(text = row.expiryLabel, tone = row.expiryTone)
        }
    }
}

/**
 * Single-line badges for a grid tile, in a slot of fixed height so tiles with and without badges stay the
 * same size. Short texts ("1 expired", "2 soon") so both can sit side by side.
 */
@Composable
fun TileExpiryBadges(expired: Int, soon: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.heightIn(min = TileBadgeSlotHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TijoriTheme.spacing.xs),
    ) {
        if (expired > 0) ExpiryBadge(text = "$expired expired", tone = ExpiryTone.Expired)
        if (soon > 0) ExpiryBadge(text = "$soon soon", tone = ExpiryTone.Soon)
    }
}

private val TileBadgeSlotHeight = 24.dp

/** "N expired" and/or "N expiring soon" badges for a card; emits nothing when both are zero. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpiryBadges(expired: Int, soon: Int, modifier: Modifier = Modifier) {
    if (expired == 0 && soon == 0) return
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(TijoriTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(TijoriTheme.spacing.xs),
    ) {
        if (expired > 0) ExpiryBadge(text = "$expired expired", tone = ExpiryTone.Expired)
        if (soon > 0) ExpiryBadge(text = "$soon expiring soon", tone = ExpiryTone.Soon)
    }
}
