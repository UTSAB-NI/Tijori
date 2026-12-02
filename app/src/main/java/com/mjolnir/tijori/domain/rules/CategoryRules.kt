package com.mjolnir.tijori.domain.rules

import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.DeleteCategoryResult

object CategoryRules {
    /**
     * New order of all category ids when the visible ones are rearranged to [visibleOrder]: ids not in
     * [visibleOrder] (hidden, or unknown) keep their slots; unknown ids in [visibleOrder] are ignored.
     */
    fun applyVisibleOrder(allIds: List<String>, visibleOrder: List<String>): List<String> {
        val known = visibleOrder.filter { it in allIds }.distinct()
        val slots = allIds.indices.filter { allIds[it] in known }
        if (slots.size != known.size) return allIds
        val result = allIds.toMutableList()
        slots.zip(known).forEach { (slot, id) -> result[slot] = id }
        return result
    }

    fun deletion(category: Category, entryCount: Int): DeleteCategoryResult = when {
        category.isDefault -> DeleteCategoryResult.Protected
        entryCount > 0 -> DeleteCategoryResult.HasEntries(entryCount)
        else -> DeleteCategoryResult.Deleted
    }

    fun canDelete(category: Category, entryCount: Int): Boolean =
        deletion(category, entryCount) == DeleteCategoryResult.Deleted

    /** The fallback category ("Other") must always stay visible. */
    fun canHide(category: Category): Boolean = !category.isFallback
}
