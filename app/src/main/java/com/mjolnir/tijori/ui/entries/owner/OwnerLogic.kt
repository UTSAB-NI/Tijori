package com.mjolnir.tijori.ui.entries.owner

import androidx.compose.runtime.Immutable
import com.mjolnir.tijori.domain.model.EntrySummary
import com.mjolnir.tijori.ui.entries.shared.EntryRowUi
import com.mjolnir.tijori.ui.entries.shared.toRowUi
import java.time.LocalDate

@Immutable
data class FolderChip(val id: String, val name: String)

/** What the owner screen lists: the folder chips, the folder actually selected, and the rows. */
@Immutable
data class OwnerListing(
    val folderChips: List<FolderChip>,
    val selectedFolderId: String?,
    val rows: List<EntryRowUi>,
)

/** Distinct folders used by [entries], sorted by name. Folderless entries add no chip. */
fun folderChips(entries: List<EntrySummary>): List<FolderChip> =
    entries
        .mapNotNull { s -> s.entry.folderId?.let { FolderChip(it, s.folderName.orEmpty()) } }
        .distinctBy { it.id }
        .sortedBy { it.name.lowercase() }

/**
 * Builds the owner screen list from [entries] (already restricted to the category, the owner and the archived
 * mode). A [selectedFolderId] that no chip offers any more (folder emptied, deleted, or the archived toggle
 * changed the set) falls back to "All".
 */
fun ownerListing(entries: List<EntrySummary>, selectedFolderId: String?, today: LocalDate): OwnerListing {
    val chips = folderChips(entries)
    val selected = selectedFolderId?.takeIf { id -> chips.any { it.id == id } }
    val visible = if (selected == null) entries else entries.filter { it.entry.folderId == selected }
    return OwnerListing(chips, selected, visible.map { it.toRowUi(today) })
}
