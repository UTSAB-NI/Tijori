package com.mjolnir.tijori.data.vault.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mjolnir.tijori.data.vault.entity.EntryFileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryFileDao {
    @Query("SELECT * FROM entry_files WHERE entryId = :entryId ORDER BY position")
    fun observeForEntry(entryId: String): Flow<List<EntryFileEntity>>

    @Query("SELECT * FROM entry_files WHERE entryId = :entryId ORDER BY position")
    suspend fun getForEntry(entryId: String): List<EntryFileEntity>

    @Query("SELECT * FROM entry_files WHERE id = :id")
    suspend fun getById(id: String): EntryFileEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(file: EntryFileEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(files: List<EntryFileEntity>)

    @Query("DELETE FROM entry_files WHERE entryId = :entryId")
    suspend fun deleteForEntry(entryId: String)

    @Query("DELETE FROM entry_files WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE entry_files SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Query("UPDATE entry_files SET label = :label WHERE id = :id")
    suspend fun setLabel(id: String, label: String?)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM entry_files WHERE entryId = :entryId")
    suspend fun nextPosition(entryId: String): Int

    // Sync accessors
    @Query("SELECT * FROM entry_files WHERE synced = 0 ORDER BY createdAt")
    suspend fun getUnsynced(): List<EntryFileEntity>

    @Query("UPDATE entry_files SET driveFileId = :driveFileId, synced = 1 WHERE id = :id")
    suspend fun markSynced(id: String, driveFileId: String)

    @Query("SELECT id FROM entry_files")
    suspend fun getAllIds(): List<String>

    @Query("SELECT driveFileId FROM entry_files WHERE entryId = :entryId AND driveFileId IS NOT NULL")
    suspend fun getDriveIdsForEntry(entryId: String): List<String>

    @Query("UPDATE entry_files SET driveFileId = NULL, synced = 0")
    suspend fun resetSyncState()
}
