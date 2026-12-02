package com.mjolnir.tijori.domain.repository

import com.mjolnir.tijori.domain.model.Entry
import com.mjolnir.tijori.domain.model.EntryDetail
import com.mjolnir.tijori.domain.model.EntryDraft
import com.mjolnir.tijori.domain.model.EntryFile
import com.mjolnir.tijori.domain.model.EntryFilter
import com.mjolnir.tijori.domain.model.EntrySummary
import com.mjolnir.tijori.domain.model.SaveResult
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface EntryRepository {
    fun observeSummaries(filter: EntryFilter, today: LocalDate): Flow<List<EntrySummary>>
    fun observePinned(): Flow<List<EntrySummary>>
    fun observeExpiringSoon(today: LocalDate, withinDays: Int = 30): Flow<List<EntrySummary>>
    fun observeDetail(id: String): Flow<EntryDetail?>
    suspend fun getDetail(id: String): EntryDetail?

    /** Create ([EntryDraft.id] null) with soft-rule check; files are already encrypted in the vault. */
    suspend fun create(draft: EntryDraft): SaveResult

    /** Update never offers the supersede rule. Applies file add/remove/reorder/relabel from the draft. */
    suspend fun update(draft: EntryDraft): SaveResult
    suspend fun setPinned(id: String, pinned: Boolean)
    suspend fun setArchived(id: String, archived: Boolean)

    /** Deletes the entry; returns its file ids so callers wipe encrypted files and thumbnails. */
    suspend fun delete(id: String): List<String>

    suspend fun addFile(entryId: String, file: EntryFile)
    suspend fun removeFile(fileId: String)
    suspend fun reorderFiles(entryId: String, orderedFileIds: List<String>)
    suspend fun relabelFile(fileId: String, label: String?)
    suspend fun countByCategory(categoryId: String): Int

    // Sync accessors (backup)
    suspend fun getUnsyncedFiles(): List<EntryFile>
    suspend fun markFileSynced(fileId: String, driveFileId: String)
    suspend fun getAllFileIds(): List<String>

    /** Number of entries (documents), archived ones included. */
    suspend fun getEntryCount(): Int
    suspend fun getPendingDeletions(): List<String>
    suspend fun clearPendingDeletion(driveFileId: String)
    suspend fun resetSyncState()

    /** Non-archived entries that have an expiry date (used by the daily reminder job). */
    suspend fun getReminderCandidates(): List<Entry>

    /**
     * Persists the last fired reminder threshold per entry id in one transaction. A mark is
     * skipped when the entry's expiry day changed since it was read (the edit reset the threshold).
     * Returns how many entries were actually updated.
     */
    suspend fun setReminderThresholds(marks: Map<String, ReminderMark>): Int
}

/** A fired reminder [threshold] for an entry whose expiry was [expiryDate] when it was read. */
data class ReminderMark(val expiryDate: java.time.LocalDate, val threshold: Int)
