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
    /** The owner screen of this category shows folders as a step before the documents. */
    val groupByFolder: Boolean = false,
    /** Prefix of generated document names ("Servicing invoice"); blank = no generated names. */
    val namePrefix: String = "",
)

sealed interface DeleteCategoryResult {
    data object Deleted : DeleteCategoryResult

    /** The category still has entries; offer "move all to ...". */
    data class HasEntries(val count: Int) : DeleteCategoryResult

    /** Default categories can never be deleted. */
    data object Protected : DeleteCategoryResult
}
