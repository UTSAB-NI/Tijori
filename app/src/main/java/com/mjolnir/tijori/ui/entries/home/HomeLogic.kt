package com.mjolnir.tijori.ui.entries.home

import androidx.compose.runtime.Immutable
import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.EntrySummary
import com.mjolnir.tijori.domain.model.Person
import com.mjolnir.tijori.ui.entries.shared.EntryRowUi
import com.mjolnir.tijori.ui.entries.shared.isExpired
import com.mjolnir.tijori.ui.entries.shared.isExpiringSoon
import com.mjolnir.tijori.ui.entries.shared.toRowUi
import java.time.LocalDate

/** One category tile on Home. [expiringCount] counts entries expiring within 30 days, [expiredCount] those already past. */
@Immutable
data class CategoryTile(
    val id: String,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val count: Int,
    val expiringCount: Int,
    val expiredCount: Int = 0,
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
            expiringCount = own.count { isExpiringSoon(today, it.entry.expiryDate) },
            expiredCount = own.count { isExpired(today, it.entry.expiryDate) },
        )
    }
}

/** Flat search result rows, in repository order. */
fun searchRows(results: List<EntrySummary>, today: LocalDate): List<EntryRowUi> =
    results.map { it.toRowUi(today) }

/** One person row on Home's "People" view. Counts use active (non-archived) entries only. */
@Immutable
data class PersonTile(
    val id: String,
    val name: String,
    val count: Int,
    val expiringCount: Int,
    val expiredCount: Int = 0,
)

/** Every person in [people] order (Me first by sort order), including people without documents. */
fun personTiles(people: List<Person>, entries: List<EntrySummary>, today: LocalDate): List<PersonTile> {
    val byOwner = entries.filterNot { it.entry.archived }.groupBy { it.entry.ownerId }
    return people.sortedBy { it.sortOrder }.map { p ->
        val own = byOwner[p.id].orEmpty()
        PersonTile(
            id = p.id,
            name = p.name,
            count = own.size,
            expiringCount = own.count { isExpiringSoon(today, it.entry.expiryDate) },
            expiredCount = own.count { isExpired(today, it.entry.expiryDate) },
        )
    }
}

/** The hero card numbers: documents in visible categories, people, entries expiring soon and already expired. */
@Immutable
data class VaultSummary(val documents: Int, val people: Int, val expiring: Int, val expired: Int = 0)

fun vaultSummary(tiles: List<CategoryTile>, people: List<PersonTile>): VaultSummary =
    VaultSummary(
        documents = tiles.sumOf { it.count },
        people = people.size,
        expiring = tiles.sumOf { it.expiringCount },
        expired = tiles.sumOf { it.expiredCount },
    )

/** "Good morning" / "Good afternoon" / "Good evening" for a 0..23 [hour]. */
fun greetingFor(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

/** "1 person" / "3 people". */
fun peopleLabel(count: Int): String = if (count == 1) "1 person" else "$count people"

/** [ids] with [id] moved by [delta] places, or null when [id] is absent or the move leaves the list. */
fun movedOrder(ids: List<String>, id: String, delta: Int): List<String>? {
    val from = ids.indexOf(id)
    val to = from + delta
    if (from < 0 || to !in ids.indices || delta == 0) return null
    return ids.toMutableList().apply { add(to, removeAt(from)) }
}
