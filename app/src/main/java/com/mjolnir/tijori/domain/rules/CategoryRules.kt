package com.mjolnir.tijori.domain.rules

import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.DeleteCategoryResult

object CategoryRules {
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
