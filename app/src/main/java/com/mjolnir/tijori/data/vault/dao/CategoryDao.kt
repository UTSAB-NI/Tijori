package com.mjolnir.tijori.data.vault.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.mjolnir.tijori.data.vault.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder, name")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder, name")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: String): CategoryEntity?

    @Insert
    suspend fun insert(category: CategoryEntity)

    @Query(
        "UPDATE categories SET name = :name, iconKey = :iconKey, colorKey = :colorKey, " +
            "keepsOne = :keepsOne, groupByFolder = :groupByFolder, namePrefix = :namePrefix WHERE id = :id",
    )
    suspend fun update(
        id: String,
        name: String,
        iconKey: String,
        colorKey: String,
        keepsOne: Boolean,
        groupByFolder: Boolean,
        namePrefix: String,
    )

    @Query("UPDATE categories SET hidden = :hidden WHERE id = :id")
    suspend fun setHidden(id: String, hidden: Boolean)

    @Query("UPDATE categories SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: String, sortOrder: Int)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM categories")
    suspend fun nextSortOrder(): Int

    @Query("SELECT COUNT(*) FROM entries WHERE categoryId = :id")
    suspend fun entryCount(id: String): Int
}
