package com.mjolnir.tijori.data.vault.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.mjolnir.tijori.data.vault.entity.PersonEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonDao {
    @Query("SELECT * FROM persons ORDER BY sortOrder, createdAt")
    fun observeAll(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM persons ORDER BY sortOrder, createdAt")
    suspend fun getAll(): List<PersonEntity>

    @Query("SELECT * FROM persons WHERE id = :id")
    suspend fun getById(id: String): PersonEntity?

    @Insert
    suspend fun insert(person: PersonEntity)

    @Query("UPDATE persons SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("DELETE FROM persons WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM persons")
    suspend fun nextSortOrder(): Int

    @Query("SELECT COUNT(*) FROM entries WHERE ownerId = :id")
    suspend fun entryCount(id: String): Int
}
