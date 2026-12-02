package com.mjolnir.tijori.data.vault.repository

import androidx.room.withTransaction
import com.mjolnir.tijori.data.vault.CatalogDirtyFlag
import com.mjolnir.tijori.data.vault.VaultDatabase
import com.mjolnir.tijori.data.vault.dao.EntryDao
import com.mjolnir.tijori.data.vault.dao.PersonDao
import com.mjolnir.tijori.data.vault.entity.PersonEntity
import com.mjolnir.tijori.data.vault.toDomain
import com.mjolnir.tijori.domain.model.DeletePersonResult
import com.mjolnir.tijori.domain.model.Person
import com.mjolnir.tijori.domain.repository.PersonRepository
import com.mjolnir.tijori.domain.rules.NameCheck
import com.mjolnir.tijori.domain.rules.NameRules
import com.mjolnir.tijori.domain.rules.PersonRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PersonRepositoryImpl @Inject constructor(
    private val db: VaultDatabase,
    private val personDao: PersonDao,
    private val entryDao: EntryDao,
    private val dirty: CatalogDirtyFlag,
) : PersonRepository {

    override fun observeAll(): Flow<List<Person>> =
        personDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun create(name: String): Person? = db.withTransaction {
        val check = NameRules.validate(name, personDao.getAll().map { it.name })
        if (check !is NameCheck.Valid) return@withTransaction null
        val entity = PersonEntity(
            id = UUID.randomUUID().toString(),
            name = check.name,
            isMe = false,
            sortOrder = personDao.nextSortOrder(),
            createdAt = System.currentTimeMillis(),
        )
        personDao.insert(entity)
        dirty.markDirty()
        entity.toDomain()
    }

    override suspend fun restore(person: Person): Boolean = db.withTransaction {
        if (personDao.getById(person.id) != null) return@withTransaction false
        personDao.insert(
            PersonEntity(person.id, person.name, person.isMe, person.sortOrder, System.currentTimeMillis()),
        )
        true
    }

    override suspend fun update(id: String, name: String) {
        db.withTransaction {
            val current = personDao.getById(id) ?: return@withTransaction
            val check = NameRules.validate(name, personDao.getAll().map { it.name }, ignoring = current.name)
            if (check !is NameCheck.Valid) return@withTransaction
            personDao.rename(id, check.name)
            dirty.markDirty()
        }
    }

    override suspend fun delete(id: String): DeletePersonResult = db.withTransaction {
        val person = personDao.getById(id) ?: return@withTransaction DeletePersonResult.Deleted
        val result = PersonRules.deletion(person.toDomain(), personDao.entryCount(id))
        if (result == DeletePersonResult.Deleted) {
            personDao.delete(id)
            dirty.markDirty()
        }
        result
    }

    override suspend fun reassignAllAndDelete(id: String, toPersonId: String) {
        db.withTransaction {
            val person = personDao.getById(id) ?: return@withTransaction
            if (person.isMe || id == toPersonId || personDao.getById(toPersonId) == null) return@withTransaction
            entryDao.reassignOwner(id, toPersonId)
            personDao.delete(id)
            dirty.markDirty()
        }
    }
}
