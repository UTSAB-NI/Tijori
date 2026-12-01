package com.mjolnir.tijori.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {

    // `\` is the LIKE escape char; the repository escapes %, _ and \ in user input.
    @Query(
        """
        SELECT * FROM documents
        WHERE (:category IS NULL OR category = :category)
          AND name LIKE '%' || :query || '%' ESCAPE '\'
        ORDER BY updatedAt DESC
        """
    )
    fun observeAll(query: String, category: String?): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id")
    fun observeById(id: String): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun getById(id: String): DocumentEntity?

    @Upsert
    suspend fun upsert(entity: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE documents SET synced = 1, driveFileId = :driveFileId WHERE id = :id")
    suspend fun markSynced(id: String, driveFileId: String)

    @Query("UPDATE documents SET synced = 0, driveFileId = NULL")
    suspend fun resetSyncState()

    @Query("SELECT id FROM documents")
    suspend fun getAllIds(): List<String>

    @Query("SELECT * FROM documents WHERE synced = 0")
    suspend fun getUnsynced(): List<DocumentEntity>
}
