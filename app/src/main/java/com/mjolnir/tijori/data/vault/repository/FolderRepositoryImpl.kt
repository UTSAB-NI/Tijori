package com.mjolnir.tijori.data.vault.repository

import androidx.room.withTransaction
import com.mjolnir.tijori.data.vault.CatalogDirtyFlag
import com.mjolnir.tijori.data.vault.VaultDatabase
import com.mjolnir.tijori.data.vault.dao.EntryDao
import com.mjolnir.tijori.data.vault.dao.FolderDao
import com.mjolnir.tijori.data.vault.entity.FolderEntity
import com.mjolnir.tijori.data.vault.toDomain
import com.mjolnir.tijori.domain.model.Folder
import com.mjolnir.tijori.domain.repository.FolderRepository
import com.mjolnir.tijori.domain.rules.NameCheck
import com.mjolnir.tijori.domain.rules.NameRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FolderRepositoryImpl @Inject constructor(
    private val db: VaultDatabase,
    private val folderDao: FolderDao,
    private val entryDao: EntryDao,
    private val dirty: CatalogDirtyFlag,
) : FolderRepository {

    override fun observeAll(): Flow<List<Folder>> =
        folderDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun create(name: String): Folder? = db.withTransaction {
        val check = NameRules.validate(name, folderDao.getAll().map { it.name })
        if (check !is NameCheck.Valid) return@withTransaction null
        val entity = FolderEntity(
            id = UUID.randomUUID().toString(),
            name = check.name,
            createdAt = System.currentTimeMillis(),
        )
        folderDao.insert(entity)
        dirty.markDirty()
        entity.toDomain()
    }

    override suspend fun restore(folder: Folder): Boolean = db.withTransaction {
        if (folderDao.getById(folder.id) != null) return@withTransaction false
        folderDao.insert(FolderEntity(folder.id, folder.name, System.currentTimeMillis()))
        true
    }

    override suspend fun update(id: String, name: String) {
        db.withTransaction {
            val current = folderDao.getById(id) ?: return@withTransaction
            val check = NameRules.validate(name, folderDao.getAll().map { it.name }, ignoring = current.name)
            if (check !is NameCheck.Valid) return@withTransaction
            folderDao.rename(id, check.name)
            dirty.markDirty()
        }
    }

    // Entries become folderless (explicit, in addition to the ON DELETE SET NULL foreign key).
    override suspend fun delete(id: String) {
        db.withTransaction {
            entryDao.clearFolder(id)
            folderDao.delete(id)
            dirty.markDirty()
        }
    }
}
