package com.mjolnir.tijori.ui.entries.person

import androidx.compose.runtime.Immutable
import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.EntrySummary
import com.mjolnir.tijori.ui.entries.shared.countLabel
import com.mjolnir.tijori.ui.entries.shared.isExpired
import com.mjolnir.tijori.ui.entries.shared.isExpiringSoon
import java.time.LocalDate

/** One category row on a person's screen. Counts use active entries; archived ones are counted apart. */
@Immutable
data class PersonCategoryGroup(
    val categoryId: String,
    val name: String,
    val iconKey: String,
    val colorKey: String,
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
 * Categories in which [ownerId] has at least one entry (active or archived), in the order of [categories]
 * (hidden categories included, so an owner never loses sight of a document there).
 */
fun personCategoryGroups(
    entries: List<EntrySummary>,
    ownerId: String,
    categories: List<Category>,
    today: LocalDate,
): List<PersonCategoryGroup> {
    val byCategory = entries.filter { it.entry.ownerId == ownerId }.groupBy { it.entry.categoryId }
    return categories.sortedBy { it.sortOrder }.mapNotNull { c ->
        val own = byCategory[c.id] ?: return@mapNotNull null
        val active = own.filterNot { it.entry.archived }
        PersonCategoryGroup(
            categoryId = c.id,
            name = c.name,
            iconKey = c.iconKey,
            colorKey = c.colorKey,
            count = active.size,
            expiringCount = active.count { isExpiringSoon(today, it.entry.expiryDate) },
                expiredCount = active.count { isExpired(today, it.entry.expiryDate) },
            archivedCount = own.size - active.size,
        )
    }
}
