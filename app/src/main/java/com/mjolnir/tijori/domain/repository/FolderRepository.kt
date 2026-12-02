package com.mjolnir.tijori.domain.repository

import com.mjolnir.tijori.domain.model.Folder
import kotlinx.coroutines.flow.Flow

interface FolderRepository {
    fun observeAll(): Flow<List<Folder>>
    suspend fun create(name: String, namePrefix: String = "", reminderDay: Int? = null): Folder?

    /** Backup restore: inserts the folder only if its id is absent (local wins). Returns whether inserted. */
    suspend fun restore(folder: Folder): Boolean
    suspend fun update(id: String, name: String, namePrefix: String = "", reminderDay: Int? = null)

    /** Entries in the folder become folderless; never deletes entries. */
    suspend fun delete(id: String)
}
