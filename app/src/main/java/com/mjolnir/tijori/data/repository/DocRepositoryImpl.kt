package com.mjolnir.tijori.data.repository

import androidx.room.withTransaction
import com.mjolnir.tijori.data.local.DocumentDao
import com.mjolnir.tijori.data.local.PendingDeletionDao
import com.mjolnir.tijori.data.local.PendingDeletionEntity
import com.mjolnir.tijori.data.local.TijoriDatabase
import com.mjolnir.tijori.data.local.toDomain
import com.mjolnir.tijori.data.local.toEntity
import com.mjolnir.tijori.domain.model.DocCategory
import com.mjolnir.tijori.domain.model.Document
import com.mjolnir.tijori.domain.repository.DocRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DocRepositoryImpl @Inject constructor(
    private val db: TijoriDatabase,
    private val dao: DocumentDao,
    private val pendingDao: PendingDeletionDao,
) : DocRepository {

    override fun observeDocuments(query: String, category: DocCategory?): Flow<List<Document>> =
        dao.observeAll(escapeLike(query.trim()), category?.name)
            .map { rows -> rows.map { it.toDomain() } }

    override fun observeDocument(id: String): Flow<Document?> =
        dao.observeById(id).map { it?.toDomain() }

    override suspend fun getDocument(id: String): Document? = dao.getById(id)?.toDomain()

    override suspend fun save(document: Document) = dao.upsert(document.toEntity())

    /**
     * If the document was backed up, remember its Drive file so the sync worker can delete it
     * remotely later (we may be offline right now). Both steps succeed or fail together.
     */
    override suspend fun delete(id: String) = db.withTransaction {
        dao.getById(id)?.driveFileId?.let { pendingDao.insert(PendingDeletionEntity(it)) }
        dao.deleteById(id)
    }

    override suspend fun markSynced(id: String, driveFileId: String) =
        dao.markSynced(id, driveFileId)

    override suspend fun getUnsynced(): List<Document> = dao.getUnsynced().map { it.toDomain() }

    override suspend fun getAllIds(): List<String> = dao.getAllIds()
    override suspend fun getPendingDeletions(): List<String> = pendingDao.getAll()
    override suspend fun clearPendingDeletion(driveFileId: String) = pendingDao.delete(driveFileId)

    override suspend fun resetSyncState() = db.withTransaction {
        dao.resetSyncState()
        pendingDao.deleteAll() // they referred to the old account's Drive
    }

    /** Make user text literal inside LIKE: escape the escape char first, then wildcards. */
    private fun escapeLike(s: String) =
        s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
}
