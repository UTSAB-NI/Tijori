package com.mjolnir.tijori.ui.entries.category

import androidx.compose.runtime.Immutable
import com.mjolnir.tijori.domain.model.EntrySummary
import com.mjolnir.tijori.domain.model.Person
import com.mjolnir.tijori.ui.entries.shared.countLabel
import com.mjolnir.tijori.ui.entries.shared.isExpired
import com.mjolnir.tijori.ui.entries.shared.isExpiringSoon
import java.time.LocalDate

/** One owner row on the category screen. */
@Immutable
data class OwnerGroup(
    val ownerId: String,
    val name: String,
    /** Active (non-archived) entries. */
    val count: Int,
    val expiringCount: Int,
    val expiredCount: Int = 0,
    val archivedCount: Int = 0,
) {
    /** "3 documents" plus " · 2 archived" when there are archived ones. */
    val countText: String
        get() = countLabel(count, "document") + if (archivedCount > 0) " · $archivedCount archived" else ""
}

/**
 * Owners with at least one entry (active or archived) in [categoryId], ordered like [people] (their sort order),
 * unknown owners last by name. Counts and the expiring badge use active entries only. Always one row per owner, even when there is only one.
 */
fun ownerGroups(
    entries: List<EntrySummary>,
    categoryId: String,
    people: List<Person>,
    today: LocalDate,
): List<OwnerGroup> {
    val order = people.associate { it.id to it.sortOrder }
    return entries
        .filter { it.entry.categoryId == categoryId }
        .groupBy { it.entry.ownerId }
        .map { (ownerId, own) ->
            val active = own.filterNot { it.entry.archived }
            OwnerGroup(
                ownerId = ownerId,
                name = own.first().ownerName,
                count = active.size,
                expiringCount = active.count { isExpiringSoon(today, it.entry.expiryDate) },
                expiredCount = active.count { isExpired(today, it.entry.expiryDate) },
                archivedCount = own.size - active.size,
            )
        }
        .sortedWith(compareBy<OwnerGroup> { order[it.ownerId] ?: Int.MAX_VALUE }.thenBy { it.name.lowercase() })
}
