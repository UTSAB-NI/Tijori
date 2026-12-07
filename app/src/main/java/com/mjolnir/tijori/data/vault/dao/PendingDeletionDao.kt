package com.mjolnir.tijori.data.vault.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mjolnir.tijori.data.vault.entity.PendingDeletionEntity

@Dao
interface PendingDeletionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: PendingDeletionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(entities: List<PendingDeletionEntity>)

    @Query("SELECT driveFileId FROM pending_deletions")
    suspend fun getAll(): List<String>

    @Query("DELETE FROM pending_deletions WHERE driveFileId = :driveFileId")
    suspend fun delete(driveFileId: String)

    @Query("DELETE FROM pending_deletions")
    suspend fun deleteAll()
}
