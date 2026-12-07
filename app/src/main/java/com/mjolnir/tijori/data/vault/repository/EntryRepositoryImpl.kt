package com.mjolnir.tijori.data.vault.repository

import com.mjolnir.tijori.domain.rules.FieldRules
import com.mjolnir.tijori.domain.model.FieldValue
import com.mjolnir.tijori.data.vault.entity.EntryFieldValueEntity
import com.mjolnir.tijori.data.vault.entity.CategoryFieldEntity
import com.mjolnir.tijori.data.vault.dao.EntryFieldValueDao
import com.mjolnir.tijori.data.vault.dao.CategoryFieldDao
import com.mjolnir.tijori.domain.rules.MAX_AMOUNT_MINOR
import androidx.room.withTransaction
import com.mjolnir.tijori.data.vault.CatalogDirtyFlag
import com.mjolnir.tijori.data.vault.VaultDatabase
import com.mjolnir.tijori.data.vault.dao.CategoryDao
import com.mjolnir.tijori.data.vault.dao.EntryDao
import com.mjolnir.tijori.data.vault.dao.EntryFileDao
import com.mjolnir.tijori.data.vault.dao.PendingDeletionDao
import com.mjolnir.tijori.data.vault.dao.likePattern
import com.mjolnir.tijori.data.vault.entity.EntryEntity
import com.mjolnir.tijori.data.vault.entity.EntryFileEntity
import com.mjolnir.tijori.data.vault.entity.PendingDeletionEntity
import com.mjolnir.tijori.data.vault.toDomain
import com.mjolnir.tijori.data.vault.toEntity
import com.mjolnir.tijori.domain.model.Entry
import com.mjolnir.tijori.domain.model.EntryDetail
import com.mjolnir.tijori.domain.model.EntryDraft
import com.mjolnir.tijori.domain.model.EntryFile
import com.mjolnir.tijori.domain.model.EntryFilter
import com.mjolnir.tijori.domain.model.EntrySummary
import com.mjolnir.tijori.domain.model.SaveResult
import com.mjolnir.tijori.domain.model.SupersedeDecision
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.domain.repository.ReminderMark
import com.mjolnir.tijori.domain.rules.EntryRules
import com.mjolnir.tijori.domain.rules.FileLabels
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Never touches vault files on disk: callers wipe files and thumbnails (see [delete]). */
@Singleton
class EntryRepositoryImpl @Inject constructor(
    private val db: VaultDatabase,
    private val entryDao: EntryDao,
    private val fileDao: EntryFileDao,
    private val categoryDao: CategoryDao,
    private val categoryFieldDao: CategoryFieldDao,
    private val fieldValueDao: EntryFieldValueDao,
    private val pendingDao: PendingDeletionDao,
    private val dirty: CatalogDirtyFlag,
) : EntryRepository {

    override fun observeSummaries(filter: EntryFilter, today: LocalDate): Flow<List<EntrySummary>> =
        entryDao.observeSummaries(
            pattern = likePattern(filter.query),
            ownerId = filter.ownerId,
            categoryId = filter.categoryId,
            folderId = filter.folderId,
            archived = filter.archivedOnly,
        ).map { rows -> rows.map { it.toDomain() } }

    override fun observePinned(): Flow<List<EntrySummary>> =
        entryDao.observePinned().map { rows -> rows.map { it.toDomain() } }

    override fun observeExpiringSoon(today: LocalDate, withinDays: Int): Flow<List<EntrySummary>> =
        entryDao.observeExpiringSoon(today.plusDays(withinDays.toLong()).toEpochDay())
            .map { rows -> rows.map { it.toDomain() } }

    override fun observeDetail(id: String): Flow<EntryDetail?> =
        combine(
            entryDao.observeSummary(id),
            fileDao.observeForEntry(id),
            fieldValueDao.observeForEntry(id),
            categoryFieldDao.observeAll(),
        ) { summary, files, values, fields ->
            summary?.let {
                EntryDetail(
                    it.toDomain(),
                    files.map(EntryFileEntity::toDomain),
                    fieldValuesOf(it.entry.categoryId, fields, values),
                )
            }
        }

    override suspend fun getDetail(id: String): EntryDetail? = db.withTransaction {
        val summary = entryDao.getSummary(id) ?: return@withTransaction null
        EntryDetail(
            summary.toDomain(),
            fileDao.getForEntry(id).map { it.toDomain() },
            fieldValuesOf(summary.entry.categoryId, categoryFieldDao.getAll(), fieldValueDao.getForEntry(id)),
        )
    }

    private fun fieldValuesOf(
        categoryId: String,
        fields: List<CategoryFieldEntity>,
        values: List<EntryFieldValueEntity>,
    ): List<FieldValue> {
        val byField = values.associate { it.fieldId to it.value }
        return fields.filter { it.categoryId == categoryId }
            .sortedBy { it.sortOrder }
            .mapNotNull { f -> byField[f.id]?.let { FieldValue(f.toDomain(), it) } }
    }

    /** Replaces the entry's field values with those of [draft] that belong to its category (blank ones dropped). */
    private suspend fun saveFieldValues(entryId: String, draft: EntryDraft) {
        fieldValueDao.deleteForEntry(entryId)
        val fields = categoryFieldDao.getForCategory(draft.categoryId).map { it.toDomain() }
        val values = FieldRules.storable(fields, draft.fieldValues)
        if (values.isNotEmpty()) {
            fieldValueDao.insertAll(values.map { (fieldId, value) -> EntryFieldValueEntity(entryId, fieldId, value) })
        }
    }

    override suspend fun create(draft: EntryDraft): SaveResult {
        validate(draft)?.let { return SaveResult.Invalid(it) }
        return db.withTransaction {
            val category = categoryDao.getById(draft.categoryId)
                ?: throw IllegalArgumentException("Unknown category")
            val existing = entryDao.getActiveIdsForOwnerAndCategory(draft.ownerId, draft.categoryId)
                .mapNotNull { entryDao.getById(it)?.toDomain() }
            val offer = EntryRules.needsSupersedeOffer(category.keepsOne, draft.ownerId, existing, isNew = true)
            if (offer) {
                when (draft.supersede) {
                    SupersedeDecision.Ask -> return@withTransaction SaveResult.NeedsSupersedeOffer(existing.map { it.id })
                    SupersedeDecision.ArchiveOld -> {
                        val now = System.currentTimeMillis()
                        existing.filter { !it.archived && it.ownerId == draft.ownerId }
                            .forEach { entryDao.setArchived(it.id, true, now) }
                    }
                    SupersedeDecision.KeepBoth -> Unit
                }
            }
            val now = System.currentTimeMillis()
            val id = draft.id ?: UUID.randomUUID().toString()
            entryDao.insert(draft.toEntity(id, createdAt = now, updatedAt = now, lastReminderThreshold = null))
            fileDao.insertAll(draft.files.mapIndexed { index, file -> file.toNewEntity(id, index, now) })
            saveFieldValues(id, draft)
            dirty.markDirty()
            SaveResult.Saved(id)
        }
    }

    override suspend fun update(draft: EntryDraft): SaveResult {
        validate(draft)?.let { return SaveResult.Invalid(it) }
        val id = requireNotNull(draft.id) { "Update needs an id" }
        return db.withTransaction {
            val current = entryDao.getById(id) ?: throw IllegalArgumentException("Unknown entry")
            val now = System.currentTimeMillis()
            val expiryChanged = current.expiryDay != draft.expiryDate?.toEpochDay()
            entryDao.update(
                draft.toEntity(
                    id = id,
                    createdAt = current.createdAt,
                    updatedAt = now,
                    lastReminderThreshold = if (expiryChanged) null else current.lastReminderThreshold,
                ),
            )
            replaceFiles(id, draft, now)
            saveFieldValues(id, draft)
            dirty.markDirty()
            SaveResult.Saved(id)
        }
    }

    private suspend fun replaceFiles(entryId: String, draft: EntryDraft, now: Long) {
        val existing = fileDao.getForEntry(entryId).associateBy { it.id }
        val keptIds = draft.files.map { it.fileId }.toSet()
        existing.values.filter { it.id !in keptIds }.forEach { removed ->
            removed.driveFileId?.let { pendingDao.insert(PendingDeletionEntity(it)) }
            fileDao.delete(removed.id)
        }
        val added = mutableListOf<EntryFileEntity>()
        draft.files.forEachIndexed { index, file ->
            if (file.fileId in existing) {
                fileDao.setPosition(file.fileId, index)
                fileDao.setLabel(file.fileId, FileLabels.sanitize(file.label))
            } else {
                added += file.toNewEntity(entryId, index, now)
            }
        }
        if (added.isNotEmpty()) fileDao.insertAll(added)
    }

    override suspend fun setPinned(id: String, pinned: Boolean) {
        entryDao.setPinned(id, pinned, System.currentTimeMillis())
        dirty.markDirty()
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        entryDao.setArchived(id, archived, System.currentTimeMillis())
        dirty.markDirty()
    }

    override suspend fun delete(id: String): List<String> = db.withTransaction {
        val files = fileDao.getForEntry(id)
        val driveIds = files.mapNotNull { it.driveFileId }
        if (driveIds.isNotEmpty()) pendingDao.insertAll(driveIds.map(::PendingDeletionEntity))
        fileDao.deleteForEntry(id)
        entryDao.delete(id)
        dirty.markDirty()
        files.map { it.id }
    }

    override suspend fun addFile(entryId: String, file: EntryFile) {
        db.withTransaction {
            fileDao.insert(file.copy(entryId = entryId, position = fileDao.nextPosition(entryId)).toEntity())
            dirty.markDirty()
        }
    }

    override suspend fun removeFile(fileId: String) {
        db.withTransaction {
            val file = fileDao.getById(fileId) ?: return@withTransaction
            file.driveFileId?.let { pendingDao.insert(PendingDeletionEntity(it)) }
            fileDao.delete(fileId)
            fileDao.getForEntry(file.entryId).forEachIndexed { index, remaining ->
                if (remaining.position != index) fileDao.setPosition(remaining.id, index)
            }
            dirty.markDirty()
        }
    }

    override suspend fun reorderFiles(entryId: String, orderedFileIds: List<String>) {
        db.withTransaction {
            val ids = fileDao.getForEntry(entryId).map { it.id }.toSet()
            orderedFileIds.filter { it in ids }.forEachIndexed { index, id -> fileDao.setPosition(id, index) }
            dirty.markDirty()
        }
    }

    override suspend fun relabelFile(fileId: String, label: String?) {
        fileDao.setLabel(fileId, FileLabels.sanitize(label))
        dirty.markDirty()
    }

    override suspend fun countByCategory(categoryId: String): Int = entryDao.countByCategory(categoryId)

    override suspend fun getReminderCandidates(): List<Entry> =
        entryDao.getReminderCandidates().map { it.toDomain() }

    override suspend fun setReminderThresholds(marks: Map<String, ReminderMark>): Int {
        if (marks.isEmpty()) return 0
        return db.withTransaction {
            marks.entries.sumOf { (id, m) ->
                entryDao.setLastReminderThreshold(id, m.threshold, m.expiryDate.toEpochDay())
            }
        }
    }

    override suspend fun getUnsyncedFiles(): List<EntryFile> = fileDao.getUnsynced().map { it.toDomain() }

    override suspend fun markFileSynced(fileId: String, driveFileId: String) =
        fileDao.markSynced(fileId, driveFileId)

    override suspend fun getAllFileIds(): List<String> = fileDao.getAllIds()

    override suspend fun getEntryCount(): Int = entryDao.count()

    override suspend fun getPendingDeletions(): List<String> = pendingDao.getAll()

    override suspend fun clearPendingDeletion(driveFileId: String) = pendingDao.delete(driveFileId)

    override suspend fun resetSyncState() {
        db.withTransaction {
            fileDao.resetSyncState()
            pendingDao.deleteAll()
            dirty.markDirty()
        }
    }

    private fun validate(draft: EntryDraft) =
        EntryRules.validateTitle(draft.title)
            ?: EntryRules.validateNote(draft.note)
            ?: EntryRules.validateFiles(draft.files)

    private fun EntryDraft.toEntity(
        id: String,
        createdAt: Long,
        updatedAt: Long,
        lastReminderThreshold: Int?,
    ) = EntryEntity(
        id = id,
        title = title.trim(),
        ownerId = ownerId,
        categoryId = categoryId,
        folderId = folderId,
        docDay = docDate?.toEpochDay(),
        expiryDay = expiryDate?.toEpochDay(),
        note = note,
        pinned = pinned,
        archived = archived,
        lastReminderThreshold = lastReminderThreshold,
        createdAt = createdAt,
        updatedAt = updatedAt,
        amountMinor = amountMinor?.takeIf { it in 0..MAX_AMOUNT_MINOR },
    )

    private fun com.mjolnir.tijori.domain.model.DraftFile.toNewEntity(entryId: String, position: Int, now: Long) =
        EntryFileEntity(
            id = fileId,
            entryId = entryId,
            position = position,
            label = FileLabels.sanitize(label),
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            createdAt = now,
            driveFileId = null,
            synced = false,
        )
}
