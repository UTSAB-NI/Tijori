package com.mjolnir.tijori.domain.model

data class Category(
    val id: String,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val keepsOne: Boolean,
    val isDefault: Boolean,
    val isFallback: Boolean,
    val hidden: Boolean,
    val sortOrder: Int,
)

sealed interface DeleteCategoryResult {
    data object Deleted : DeleteCategoryResult

    /** The category still has entries; offer "move all to ...". */
    data class HasEntries(val count: Int) : DeleteCategoryResult

    /** Default categories can never be deleted. */
    data object Protected : DeleteCategoryResult
}
