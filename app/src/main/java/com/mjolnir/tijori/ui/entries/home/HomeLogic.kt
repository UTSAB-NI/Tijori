package com.mjolnir.tijori.ui.entries.home

import androidx.compose.runtime.Immutable
import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.EntrySummary
import com.mjolnir.tijori.ui.entries.shared.EntryRowUi
import com.mjolnir.tijori.ui.entries.shared.isExpiringOrExpired
import com.mjolnir.tijori.ui.entries.shared.toRowUi
import java.time.LocalDate

/** One category tile on Home. [expiringCount] counts entries that are expired or expire within 30 days. */
@Immutable
data class CategoryTile(
    val id: String,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val count: Int,
    val expiringCount: Int,
)

/**
 * Tiles for the visible (not hidden) [categories], in the given order. Archived entries and entries of
 * hidden or unknown categories are not counted. Categories without entries still get a tile.
 */
fun categoryTiles(
    categories: List<Category>,
    entries: List<EntrySummary>,
    today: LocalDate,
): List<CategoryTile> {
    val byCategory = entries.filterNot { it.entry.archived }.groupBy { it.entry.categoryId }
    return categories.filterNot { it.hidden }.map { c ->
        val own = byCategory[c.id].orEmpty()
        CategoryTile(
            id = c.id,
            name = c.name,
            iconKey = c.iconKey,
            colorKey = c.colorKey,
            count = own.size,
            expiringCount = own.count { isExpiringOrExpired(today, it.entry.expiryDate) },
        )
    }
}

/** Flat search result rows, in repository order. */
fun searchRows(results: List<EntrySummary>, today: LocalDate): List<EntryRowUi> =
    results.map { it.toRowUi(today) }
