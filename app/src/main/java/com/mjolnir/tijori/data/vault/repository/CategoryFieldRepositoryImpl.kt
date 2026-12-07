package com.mjolnir.tijori.data.vault.repository

import androidx.room.withTransaction
import com.mjolnir.tijori.data.vault.CatalogDirtyFlag
import com.mjolnir.tijori.data.vault.VaultDatabase
import com.mjolnir.tijori.data.vault.dao.CategoryDao
import com.mjolnir.tijori.data.vault.dao.CategoryFieldDao
import com.mjolnir.tijori.data.vault.entity.CategoryFieldEntity
import com.mjolnir.tijori.data.vault.toDomain
import com.mjolnir.tijori.domain.model.CategoryField
import com.mjolnir.tijori.domain.model.FieldKind
import com.mjolnir.tijori.domain.repository.CategoryFieldRepository
import com.mjolnir.tijori.domain.rules.FieldRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoryFieldRepositoryImpl @Inject constructor(
    private val db: VaultDatabase,
    private val fieldDao: CategoryFieldDao,
    private val categoryDao: CategoryDao,
    private val dirty: CatalogDirtyFlag,
) : CategoryFieldRepository {

    override fun observeAll(): Flow<List<CategoryField>> =
        fieldDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun create(categoryId: String, label: String, kind: FieldKind): CategoryField? =
        db.withTransaction {
            if (categoryDao.getById(categoryId) == null) return@withTransaction null
            val clean = FieldRules.cleanLabel(label) ?: return@withTransaction null
            val existing = fieldDao.getForCategory(categoryId)
            if (FieldRules.isDuplicate(clean, existing.map { it.label })) return@withTransaction null
            val entity = CategoryFieldEntity(
                id = UUID.randomUUID().toString(),
                categoryId = categoryId,
                label = clean,
                kind = kind.name,
                sortOrder = fieldDao.nextSortOrder(categoryId),
            )
            fieldDao.insert(entity)
            dirty.markDirty()
            entity.toDomain()
        }

    override suspend fun update(id: String, label: String, kind: FieldKind): Boolean = db.withTransaction {
        val current = fieldDao.getById(id) ?: return@withTransaction false
        val clean = FieldRules.cleanLabel(label) ?: return@withTransaction false
        val others = fieldDao.getForCategory(current.categoryId).filter { it.id != id }.map { it.label }
        if (FieldRules.isDuplicate(clean, others)) return@withTransaction false
        fieldDao.update(id, clean, kind.name)
        dirty.markDirty()
        true
    }

    override suspend fun delete(id: String) {
        db.withTransaction {
            fieldDao.delete(id)
            dirty.markDirty()
        }
    }

    override suspend fun move(id: String, delta: Int) {
        db.withTransaction {
            val current = fieldDao.getById(id) ?: return@withTransaction
            val siblings = fieldDao.getForCategory(current.categoryId).map { it.id }
            val moved = FieldRules.moved(siblings, id, delta) ?: return@withTransaction
            moved.forEachIndexed { index, fieldId -> fieldDao.setSortOrder(fieldId, index) }
            dirty.markDirty()
        }
    }

    override suspend fun restore(field: CategoryField): Boolean = db.withTransaction {
        if (fieldDao.getById(field.id) != null || categoryDao.getById(field.categoryId) == null) {
            return@withTransaction false
        }
        fieldDao.insert(
            CategoryFieldEntity(field.id, field.categoryId, field.label, field.kind.name, field.sortOrder),
        )
        true
    }
}
