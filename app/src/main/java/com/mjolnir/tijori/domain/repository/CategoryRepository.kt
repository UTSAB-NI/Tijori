package com.mjolnir.tijori.domain.repository

import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.DeleteCategoryResult
import kotlinx.coroutines.flow.Flow

interface CategoryRepository {
    /** All categories including hidden ones, ordered by sortOrder. */
    fun observeAll(): Flow<List<Category>>
    suspend fun create(name: String, iconKey: String, colorKey: String, keepsOne: Boolean): Category?
    /** Backup restore: inserts the category only if its id is absent (local wins). Returns whether inserted. */
    suspend fun restore(category: Category): Boolean
    suspend fun update(id: String, name: String, iconKey: String, colorKey: String, keepsOne: Boolean)
    suspend fun setHidden(id: String, hidden: Boolean)
    suspend fun delete(id: String): DeleteCategoryResult
    suspend fun moveAllAndDelete(id: String, toCategoryId: String)
}
