package com.mjolnir.tijori.data.vault.repository

import java.time.ZoneId
import java.time.LocalDate
import com.mjolnir.tijori.domain.rules.FolderReminderPolicy
import com.mjolnir.tijori.domain.rules.NAME_PREFIX_MAX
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

    override suspend fun create(
        name: String,
        namePrefix: String,
        reminderDay: Int?,
        iconKey: String,
        colorKey: String,
    ): Folder? = db.withTransaction {
        val check = NameRules.validate(name, folderDao.getAll().map { it.name })
        if (check !is NameCheck.Valid) return@withTransaction null
        val entity = FolderEntity(
            id = UUID.randomUUID().toString(),
            name = check.name,
            createdAt = System.currentTimeMillis(),
            namePrefix = namePrefix.trim().take(NAME_PREFIX_MAX),
            reminderDay = reminderDay?.takeIf { it in 1..31 },
            iconKey = iconKey,
            colorKey = colorKey,
            lastReminderMonth = FolderReminderPolicy.markOnSave(LocalDate.now(), reminderDay?.takeIf { it in 1..31 }),
        )
        folderDao.insert(entity)
        dirty.markDirty()
        entity.toDomain()
    }

    override suspend fun restore(folder: Folder): Boolean = db.withTransaction {
        if (folderDao.getById(folder.id) != null) return@withTransaction false
        folderDao.insert(
            FolderEntity(
                id = folder.id,
                name = folder.name,
                createdAt = System.currentTimeMillis(),
                namePrefix = folder.namePrefix,
                reminderDay = folder.reminderDay,
                lastReminderMonth = FolderReminderPolicy.markOnSave(LocalDate.now(), folder.reminderDay),
                iconKey = folder.iconKey,
                colorKey = folder.colorKey,
            ),
        )
        true
    }

    override suspend fun update(
        id: String,
        name: String,
        namePrefix: String,
        reminderDay: Int?,
        iconKey: String,
        colorKey: String,
    ) {
        db.withTransaction {
            val current = folderDao.getById(id) ?: return@withTransaction
            val check = NameRules.validate(name, folderDao.getAll().map { it.name }, ignoring = current.name)
            if (check !is NameCheck.Valid) return@withTransaction
            val day = reminderDay?.takeIf { it in 1..31 }
            folderDao.update(id, check.name, namePrefix.trim().take(NAME_PREFIX_MAX), day, iconKey, colorKey)
            if (day != null && day != current.reminderDay) {
                FolderReminderPolicy.markOnSave(LocalDate.now(), day)?.let { folderDao.setLastReminderMonth(id, it) }
            }
            dirty.markDirty()
        }
    }

    override suspend fun takeDueReminders(today: LocalDate): Int = db.withTransaction {
        val monthStart = today.withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        var due = 0
        for (folder in folderDao.getWithReminder()) {
            val day = folder.reminderDay ?: continue
            if (!FolderReminderPolicy.isDue(today, day, folder.lastReminderMonth)) continue
            folderDao.setLastReminderMonth(folder.id, FolderReminderPolicy.monthIndex(today))
            // Already added a document this month: nothing to remind about.
            if (entryDao.countCreatedSince(folder.id, monthStart) == 0) due++
        }
        due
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
