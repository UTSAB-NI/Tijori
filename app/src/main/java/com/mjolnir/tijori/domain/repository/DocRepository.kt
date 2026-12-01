package com.mjolnir.tijori.domain.repository

import com.mjolnir.tijori.domain.model.DocCategory
import com.mjolnir.tijori.domain.model.Document
import kotlinx.coroutines.flow.Flow

/** Contract the rest of the app depends on. Implementation lives in the data layer. */
interface DocRepository {
    /** Live list; re-emits whenever the table changes. Null category = all. Blank query = no text filter. */
    fun observeDocuments(query: String = "", category: DocCategory? = null): Flow<List<Document>>

    fun observeDocument(id: String): Flow<Document?>
    suspend fun getDocument(id: String): Document?
    suspend fun save(document: Document)
    suspend fun delete(id: String)
    suspend fun markSynced(id: String, driveFileId: String)
    suspend fun getUnsynced(): List<Document>

    suspend fun getAllIds(): List<String>

    /** Drive file ids that must still be deleted remotely (their documents were deleted locally). */
    suspend fun getPendingDeletions(): List<String>
    suspend fun clearPendingDeletion(driveFileId: String)

    /** Forget all Drive links (used when the Google account is disconnected). */
    suspend fun resetSyncState()
}
