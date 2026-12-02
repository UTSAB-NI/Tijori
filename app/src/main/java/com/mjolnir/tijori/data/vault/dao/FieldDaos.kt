package com.mjolnir.tijori.data.vault.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mjolnir.tijori.data.vault.entity.CategoryFieldEntity
import com.mjolnir.tijori.data.vault.entity.EntryFieldValueEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryFieldDao {
    @Query("SELECT * FROM category_fields ORDER BY categoryId, sortOrder, label")
    fun observeAll(): Flow<List<CategoryFieldEntity>>

    @Query("SELECT * FROM category_fields ORDER BY categoryId, sortOrder, label")
    suspend fun getAll(): List<CategoryFieldEntity>

    @Query("SELECT * FROM category_fields WHERE categoryId = :categoryId ORDER BY sortOrder, label")
    suspend fun getForCategory(categoryId: String): List<CategoryFieldEntity>

    @Query("SELECT * FROM category_fields WHERE id = :id")
    suspend fun getById(id: String): CategoryFieldEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(field: CategoryFieldEntity)

    @Query("UPDATE category_fields SET label = :label, kind = :kind WHERE id = :id")
    suspend fun update(id: String, label: String, kind: String)

    @Query("UPDATE category_fields SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: String, sortOrder: Int)

    @Query("DELETE FROM category_fields WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM category_fields WHERE categoryId = :categoryId")
    suspend fun nextSortOrder(categoryId: String): Int
}

@Dao
interface EntryFieldValueDao {
    @Query("SELECT * FROM entry_field_values WHERE entryId = :entryId")
    suspend fun getForEntry(entryId: String): List<EntryFieldValueEntity>

    @Query("SELECT * FROM entry_field_values WHERE entryId = :entryId")
    fun observeForEntry(entryId: String): Flow<List<EntryFieldValueEntity>>

    @Query("SELECT * FROM entry_field_values")
    suspend fun getAll(): List<EntryFieldValueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(values: List<EntryFieldValueEntity>)

    @Query("DELETE FROM entry_field_values WHERE entryId = :entryId")
    suspend fun deleteForEntry(entryId: String)
}
