package com.mjolnir.tijori.data.vault.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.mjolnir.tijori.data.vault.entity.FolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    suspend fun getAll(): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun getById(id: String): FolderEntity?

    @Insert
    suspend fun insert(folder: FolderEntity)

    @Query(
        "UPDATE folders SET name = :name, namePrefix = :namePrefix, reminderDay = :reminderDay, " +
            "iconKey = :iconKey, colorKey = :colorKey WHERE id = :id",
    )
    suspend fun update(id: String, name: String, namePrefix: String, reminderDay: Int?, iconKey: String, colorKey: String)

    @Query("UPDATE folders SET lastReminderMonth = :month WHERE id = :id")
    suspend fun setLastReminderMonth(id: String, month: Int)

    @Query("SELECT * FROM folders WHERE reminderDay IS NOT NULL")
    suspend fun getWithReminder(): List<FolderEntity>

    /** Entries in the folder keep existing: their folderId becomes null (FK SET NULL). */
    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun delete(id: String)
}
