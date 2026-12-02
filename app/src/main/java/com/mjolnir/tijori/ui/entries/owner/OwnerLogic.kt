package com.mjolnir.tijori.ui.entries.owner

import androidx.compose.runtime.Immutable
import com.mjolnir.tijori.domain.model.EntrySummary
import com.mjolnir.tijori.ui.entries.shared.EntryRowUi
import com.mjolnir.tijori.domain.rules.DocumentNames
import com.mjolnir.tijori.ui.entries.shared.countLabel
import com.mjolnir.tijori.ui.entries.shared.isExpired
import com.mjolnir.tijori.ui.entries.shared.isExpiringSoon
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
    /** Folder cards of a folder-grouped category (top level, active mode); empty otherwise. */
    val folderGroups: List<FolderGroup> = emptyList(),
    /** True when [folderGroups] is what the screen shows instead of [rows]. */
    val grouped: Boolean = false,
    /** "₹18,400 · 7 documents" over the folder's documents (folder route only). */
    val header: String? = null,
)

/**
 * The entry id to open straight away: the owner screen at its top level (no [folderKey]), active mode, flat
 * list with exactly one document. Null otherwise.
 */
fun singleDocumentToOpen(listing: OwnerListing, folderKey: String?, archived: Boolean): String? =
    if (folderKey == null && !archived && !listing.grouped && listing.rows.size == 1) listing.rows.single().id else null

/** Cards per row in the folder gallery cycle 2 -> 1 -> 3 -> 2 (1 = big previews). */
fun nextColumns(columns: Int): Int = when (columns) {
    2 -> 1
    1 -> 3
    else -> 2
}

/** Longest-side preview size to load for a gallery with [columns] cards per row. */
fun thumbnailSizeFor(columns: Int): Int = when {
    columns <= 1 -> 1024
    columns == 2 -> 512
    else -> 384
}

/** Spreading fingers ([zoom] > 1.25) means bigger cards (fewer columns), pinching in (< 0.8) means more. */
fun columnsAfterPinch(columns: Int, zoom: Float): Int? = when {
    zoom > 1.25f && columns > 1 -> columns - 1
    zoom < 0.8f && columns < 3 -> columns + 1
    else -> null
}

/** The picked ids after tapping [id]: removes it when picked, otherwise adds it, keeping the two most recent. */
fun List<String>.toggled(id: String): List<String> =
    if (id in this) this - id else (this + id).takeLast(2)

/** Folder-route key of the documents that have no folder. */
const val NO_FOLDER_KEY = "__none"

/** One folder card on the owner screen. [key] is the folder id or [NO_FOLDER_KEY]. */
@Immutable
data class FolderGroup(
    val key: String,
    val name: String,
    val count: Int,
    val expiringCount: Int,
    val expiredCount: Int,
    /** Sum of the documents' amounts, formatted; null when none has an amount. */
    val totalLabel: String? = null,
    /** The folder's icon and colour keys (blank = default look); filled in by the view model. */
    val iconKey: String = "",
    val colorKey: String = "",
)

/** Folder cards for [entries] (active ones): named folders by name, then "No folder" when there are loose documents. */
fun folderGroups(entries: List<EntrySummary>, today: LocalDate): List<FolderGroup> {
    fun group(key: String, name: String, own: List<EntrySummary>) = FolderGroup(
        key = key,
        name = name,
        count = own.size,
        expiringCount = own.count { isExpiringSoon(today, it.entry.expiryDate) },
        expiredCount = own.count { isExpired(today, it.entry.expiryDate) },
        totalLabel = totalLabel(own),
    )
    val named = entries.filter { it.entry.folderId != null }
        .groupBy { it.entry.folderId!! }
        .map { (id, own) -> group(id, own.first().folderName.orEmpty(), own) }
        .sortedBy { it.name.lowercase() }
    val loose = entries.filter { it.entry.folderId == null }
    return if (loose.isEmpty()) named else named + group(NO_FOLDER_KEY, "No folder", loose)
}

/** Formatted sum of the amounts in [entries], or null when none has one. */
fun totalLabel(entries: List<EntrySummary>): String? {
    val amounts = entries.mapNotNull { it.entry.amountMinor }
    return if (amounts.isEmpty()) null else DocumentNames.format(amounts.sum())
}

/** "₹18,400 · 7 documents" (or just the count without amounts) for a folder's [entries]. */
fun folderHeader(entries: List<EntrySummary>): String {
    val count = countLabel(entries.size, "document")
    return totalLabel(entries)?.let { "$it \u00B7 $count" } ?: count
}

/** The entries of one folder route ([NO_FOLDER_KEY] means the folderless ones). */
fun inFolder(entries: List<EntrySummary>, folderKey: String): List<EntrySummary> =
    if (folderKey == NO_FOLDER_KEY) entries.filter { it.entry.folderId == null }
    else entries.filter { it.entry.folderId == folderKey }

/**
 * What the owner screen shows. [folderKey] set: only that folder's documents (no chips). Otherwise a
 * owner with at least one folder in the category sees folder cards in active mode (plus "No folder" for loose
 * documents), and everything else the flat list with chips. No setting: using a folder is what turns it on.
 */
fun ownerView(
    entries: List<EntrySummary>,
    selectedFolderId: String?,
    today: LocalDate,
    folderKey: String?,
    archived: Boolean,
): OwnerListing = when {
    folderKey != null -> {
        val own = inFolder(entries, folderKey)
        OwnerListing(emptyList(), null, own.map { it.toRowUi(today) }, header = folderHeader(own))
    }
    // No named folder yet (e.g. older documents): skip the cards, a lone "No folder" card is a pointless step.
    !archived && entries.any { it.entry.folderId != null } ->
        OwnerListing(emptyList(), null, emptyList(), folderGroups(entries, today), grouped = true)
    else -> ownerListing(entries, selectedFolderId, today)
}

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
