package com.mjolnir.tijori.domain.repository

import com.mjolnir.tijori.domain.model.CategoryField
import com.mjolnir.tijori.domain.model.FieldKind
import kotlinx.coroutines.flow.Flow

interface CategoryFieldRepository {
    /** Every field of every category, grouped by category and in sort order. */
    fun observeAll(): Flow<List<CategoryField>>

    /** Returns null when [label] is blank, too long or already used in the category. */
    suspend fun create(categoryId: String, label: String, kind: FieldKind): CategoryField?

    suspend fun update(id: String, label: String, kind: FieldKind): Boolean

    /** Also deletes the values documents hold for it. */
    suspend fun delete(id: String)

    /** Swaps the field with its neighbour within the category ([delta] -1 up, +1 down). */
    suspend fun move(id: String, delta: Int)

    /** Backup restore: inserts the field only if its id is absent and its category exists. */
    suspend fun restore(field: CategoryField): Boolean
}
