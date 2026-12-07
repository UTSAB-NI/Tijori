package com.mjolnir.tijori.domain.repository

import com.mjolnir.tijori.domain.model.Folder
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface FolderRepository {
    fun observeAll(): Flow<List<Folder>>
    suspend fun create(
        name: String,
        namePrefix: String = "",
        reminderDay: Int? = null,
        iconKey: String = "",
        colorKey: String = "",
    ): Folder?

    /** Backup restore: inserts the folder only if its id is absent (local wins). Returns whether inserted. */
    suspend fun restore(folder: Folder): Boolean
    suspend fun update(
        id: String,
        name: String,
        namePrefix: String = "",
        reminderDay: Int? = null,
        iconKey: String = "",
        colorKey: String = "",
    )

    /**
     * Folders whose monthly reminder is due on [today] and that got no new document this month; marks them as
     * reminded for this month and returns how many.
     */
    suspend fun takeDueReminders(today: LocalDate): Int

    /** Entries in the folder become folderless; never deletes entries. */
    suspend fun delete(id: String)
}
