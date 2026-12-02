package com.mjolnir.tijori.domain.repository

import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.DeleteCategoryResult
import kotlinx.coroutines.flow.Flow

interface CategoryRepository {
    /** All categories including hidden ones, ordered by sortOrder. */
    fun observeAll(): Flow<List<Category>>
    suspend fun create(
        name: String,
        iconKey: String,
        colorKey: String,
        keepsOne: Boolean,
        groupByFolder: Boolean = false,
        namePrefix: String = "",
    ): Category?
    /** Backup restore: inserts the category only if its id is absent (local wins). Returns whether inserted. */
    suspend fun restore(category: Category): Boolean
    suspend fun update(
        id: String,
        name: String,
        iconKey: String,
        colorKey: String,
        keepsOne: Boolean,
        groupByFolder: Boolean = false,
        namePrefix: String = "",
    )
    suspend fun setHidden(id: String, hidden: Boolean)

    /** Puts the visible categories [visibleOrder] in that order; hidden ones keep their slots. */
    suspend fun reorderVisible(visibleOrder: List<String>)
    suspend fun delete(id: String): DeleteCategoryResult
    suspend fun moveAllAndDelete(id: String, toCategoryId: String)
}
