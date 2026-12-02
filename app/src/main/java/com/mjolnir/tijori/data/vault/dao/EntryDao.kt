package com.mjolnir.tijori.data.vault.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.mjolnir.tijori.data.vault.entity.EntryEntity
import com.mjolnir.tijori.data.vault.entity.EntrySummaryRow
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryDao {

    @Insert
    suspend fun insert(entry: EntryEntity)

    @Update
    suspend fun update(entry: EntryEntity)

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun getById(id: String): EntryEntity?

    @Query("UPDATE entries SET folderId = NULL WHERE folderId = :folderId")
    suspend fun clearFolder(folderId: String)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE entries SET pinned = :pinned, updatedAt = :now WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean, now: Long)

    @Query("UPDATE entries SET archived = :archived, updatedAt = :now WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean, now: Long)

    @Query("UPDATE entries SET lastReminderThreshold = :threshold WHERE id = :id AND expiryDay = :expectedDay")
    suspend fun setLastReminderThreshold(id: String, threshold: Int?, expectedDay: Long): Int

    @Query("UPDATE entries SET ownerId = :toOwnerId WHERE ownerId = :fromOwnerId")
    suspend fun reassignOwner(fromOwnerId: String, toOwnerId: String)

    @Query("UPDATE entries SET categoryId = :toCategoryId WHERE categoryId = :fromCategoryId")
    suspend fun moveCategory(fromCategoryId: String, toCategoryId: String)

    @Query("SELECT COUNT(*) FROM entries WHERE categoryId = :categoryId")
    suspend fun countByCategory(categoryId: String): Int

    /** Non-archived entries of one owner in one category (soft single rule). */
    @Query(
        "SELECT id FROM entries WHERE ownerId = :ownerId AND categoryId = :categoryId " +
            "AND archived = 0 AND id != :excludeId",
    )
    suspend fun getActiveIdsForOwnerAndCategory(
        ownerId: String,
        categoryId: String,
        excludeId: String = "",
    ): List<String>

    @Query("SELECT COUNT(*) FROM entries")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM entries WHERE folderId = :folderId AND createdAt >= :sinceMillis")
    suspend fun countCreatedSince(folderId: String, sinceMillis: Long): Int

    @Query("SELECT id FROM entries")
    suspend fun getAllIds(): List<String>

    @Query("SELECT * FROM entries ORDER BY createdAt")
    suspend fun getAll(): List<EntryEntity>

    /**
     * Filtered list. [pattern] is "" for no text search, otherwise a LIKE pattern made by
     * [likePattern] (wildcards in the user's text are escaped with backslash). A null
     * [ownerId]/[categoryId]/[folderId] means no filter on that column. [archived] selects the
     * archived (1) or the active (0) set.
     */
    @Query(
        "SELECT e.*, c.name AS categoryName, c.iconKey AS categoryIconKey, " +
            "c.colorKey AS categoryColorKey, p.name AS ownerName, f.name AS folderName, " +
            "(SELECT COUNT(*) FROM entry_files ef WHERE ef.entryId = e.id) AS fileCount, " +
            "(SELECT ef.id FROM entry_files ef WHERE ef.entryId = e.id " +
            "ORDER BY ef.position LIMIT 1) AS coverFileId, " +
            "(SELECT ef.mimeType FROM entry_files ef WHERE ef.entryId = e.id " +
            "ORDER BY ef.position LIMIT 1) AS coverMimeType " +
            "FROM entries e " +
            "JOIN categories c ON c.id = e.categoryId " +
            "JOIN persons p ON p.id = e.ownerId " +
            "LEFT JOIN folders f ON f.id = e.folderId " +
            "WHERE e.archived = :archived " +
            "AND (:ownerId IS NULL OR e.ownerId = :ownerId) " +
            "AND (:categoryId IS NULL OR e.categoryId = :categoryId) " +
            "AND (:folderId IS NULL OR e.folderId = :folderId) " +
            "AND (:pattern = '' OR e.title LIKE :pattern ESCAPE '\\' " +
            "OR c.name LIKE :pattern ESCAPE '\\' OR p.name LIKE :pattern ESCAPE '\\' " +
            "OR f.name LIKE :pattern ESCAPE '\\' OR e.note LIKE :pattern ESCAPE '\\' " +
            "OR EXISTS (SELECT 1 FROM entry_files sf WHERE sf.entryId = e.id " +
            "AND sf.label LIKE :pattern ESCAPE '\\') " +
            "OR EXISTS (SELECT 1 FROM entry_field_values fv WHERE fv.entryId = e.id " +
            "AND fv.value LIKE :pattern ESCAPE '\\')) " +
            "ORDER BY COALESCE(e.docDay, e.createdAt / 86400000) DESC, e.updatedAt DESC, e.id",
    )
    fun observeSummaries(
        pattern: String,
        ownerId: String?,
        categoryId: String?,
        folderId: String?,
        archived: Boolean,
    ): Flow<List<EntrySummaryRow>>

    @Query(
        "SELECT e.*, c.name AS categoryName, c.iconKey AS categoryIconKey, " +
            "c.colorKey AS categoryColorKey, p.name AS ownerName, f.name AS folderName, " +
            "(SELECT COUNT(*) FROM entry_files ef WHERE ef.entryId = e.id) AS fileCount, " +
            "(SELECT ef.id FROM entry_files ef WHERE ef.entryId = e.id " +
            "ORDER BY ef.position LIMIT 1) AS coverFileId, " +
            "(SELECT ef.mimeType FROM entry_files ef WHERE ef.entryId = e.id " +
            "ORDER BY ef.position LIMIT 1) AS coverMimeType " +
            "FROM entries e " +
            "JOIN categories c ON c.id = e.categoryId " +
            "JOIN persons p ON p.id = e.ownerId " +
            "LEFT JOIN folders f ON f.id = e.folderId " +
            "WHERE e.pinned = 1 AND e.archived = 0 " +
            "ORDER BY COALESCE(e.docDay, e.createdAt / 86400000) DESC, e.updatedAt DESC, e.id",
    )
    fun observePinned(): Flow<List<EntrySummaryRow>>

    /** Expired or expiring on/before [todayPlusDays] (epoch day), not archived, soonest first. */
    @Query(
        "SELECT e.*, c.name AS categoryName, c.iconKey AS categoryIconKey, " +
            "c.colorKey AS categoryColorKey, p.name AS ownerName, f.name AS folderName, " +
            "(SELECT COUNT(*) FROM entry_files ef WHERE ef.entryId = e.id) AS fileCount, " +
            "(SELECT ef.id FROM entry_files ef WHERE ef.entryId = e.id " +
            "ORDER BY ef.position LIMIT 1) AS coverFileId, " +
            "(SELECT ef.mimeType FROM entry_files ef WHERE ef.entryId = e.id " +
            "ORDER BY ef.position LIMIT 1) AS coverMimeType " +
            "FROM entries e " +
            "JOIN categories c ON c.id = e.categoryId " +
            "JOIN persons p ON p.id = e.ownerId " +
            "LEFT JOIN folders f ON f.id = e.folderId " +
            "WHERE e.expiryDay IS NOT NULL AND e.expiryDay <= :todayPlusDays AND e.archived = 0 " +
            "ORDER BY e.expiryDay, e.id",
    )
    fun observeExpiringSoon(todayPlusDays: Long): Flow<List<EntrySummaryRow>>

    @Query(
        "SELECT e.*, c.name AS categoryName, c.iconKey AS categoryIconKey, " +
            "c.colorKey AS categoryColorKey, p.name AS ownerName, f.name AS folderName, " +
            "(SELECT COUNT(*) FROM entry_files ef WHERE ef.entryId = e.id) AS fileCount, " +
            "(SELECT ef.id FROM entry_files ef WHERE ef.entryId = e.id " +
            "ORDER BY ef.position LIMIT 1) AS coverFileId, " +
            "(SELECT ef.mimeType FROM entry_files ef WHERE ef.entryId = e.id " +
            "ORDER BY ef.position LIMIT 1) AS coverMimeType " +
            "FROM entries e " +
            "JOIN categories c ON c.id = e.categoryId " +
            "JOIN persons p ON p.id = e.ownerId " +
            "LEFT JOIN folders f ON f.id = e.folderId " +
            "WHERE e.id = :id",
    )
    fun observeSummary(id: String): Flow<EntrySummaryRow?>

    @Query(
        "SELECT e.*, c.name AS categoryName, c.iconKey AS categoryIconKey, " +
            "c.colorKey AS categoryColorKey, p.name AS ownerName, f.name AS folderName, " +
            "(SELECT COUNT(*) FROM entry_files ef WHERE ef.entryId = e.id) AS fileCount, " +
            "(SELECT ef.id FROM entry_files ef WHERE ef.entryId = e.id " +
            "ORDER BY ef.position LIMIT 1) AS coverFileId, " +
            "(SELECT ef.mimeType FROM entry_files ef WHERE ef.entryId = e.id " +
            "ORDER BY ef.position LIMIT 1) AS coverMimeType " +
            "FROM entries e " +
            "JOIN categories c ON c.id = e.categoryId " +
            "JOIN persons p ON p.id = e.ownerId " +
            "LEFT JOIN folders f ON f.id = e.folderId " +
            "WHERE e.id = :id",
    )
    suspend fun getSummary(id: String): EntrySummaryRow?

    /** Entries with an expiry date that are not archived, for the reminder worker. */
    @Query("SELECT * FROM entries WHERE expiryDay IS NOT NULL AND archived = 0")
    suspend fun getReminderCandidates(): List<EntryEntity>
}
