package com.mjolnir.tijori.data.vault.repository

import com.mjolnir.tijori.domain.rules.NAME_PREFIX_MAX
import androidx.room.withTransaction
import com.mjolnir.tijori.data.vault.CatalogDirtyFlag
import com.mjolnir.tijori.data.vault.VaultDatabase
import com.mjolnir.tijori.data.vault.dao.CategoryDao
import com.mjolnir.tijori.data.vault.dao.EntryDao
import com.mjolnir.tijori.data.vault.entity.CategoryEntity
import com.mjolnir.tijori.data.vault.toDomain
import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.DeleteCategoryResult
import com.mjolnir.tijori.domain.repository.CategoryRepository
import com.mjolnir.tijori.domain.rules.CategoryRules
import com.mjolnir.tijori.domain.rules.NameCheck
import com.mjolnir.tijori.domain.rules.NameRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoryRepositoryImpl @Inject constructor(
    private val db: VaultDatabase,
    private val categoryDao: CategoryDao,
    private val entryDao: EntryDao,
    private val dirty: CatalogDirtyFlag,
) : CategoryRepository {

    override fun observeAll(): Flow<List<Category>> =
        categoryDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun create(
        name: String,
        iconKey: String,
        colorKey: String,
        keepsOne: Boolean,
        groupByFolder: Boolean,
        namePrefix: String,
    ): Category? = db.withTransaction {
        val check = NameRules.validate(name, categoryDao.getAll().map { it.name })
        if (check !is NameCheck.Valid) return@withTransaction null
        val entity = CategoryEntity(
            id = UUID.randomUUID().toString(),
            name = check.name,
            iconKey = iconKey,
            colorKey = colorKey,
            keepsOne = keepsOne,
            groupByFolder = groupByFolder,
            namePrefix = namePrefix.trim().take(NAME_PREFIX_MAX),
            isDefault = false,
            isFallback = false,
            hidden = false,
            sortOrder = categoryDao.nextSortOrder(),
        )
        categoryDao.insert(entity)
        dirty.markDirty()
        entity.toDomain()
    }

    override suspend fun restore(category: Category): Boolean = db.withTransaction {
        if (categoryDao.getById(category.id) != null) return@withTransaction false
        categoryDao.insert(
            CategoryEntity(
                id = category.id,
                name = category.name,
                iconKey = category.iconKey,
                colorKey = category.colorKey,
                keepsOne = category.keepsOne,
                isDefault = category.isDefault,
                isFallback = category.isFallback,
                hidden = category.hidden,
                sortOrder = category.sortOrder,
                groupByFolder = category.groupByFolder,
                namePrefix = category.namePrefix,
            ),
        )
        true
    }

    override suspend fun update(
        id: String,
        name: String,
        iconKey: String,
        colorKey: String,
        keepsOne: Boolean,
        groupByFolder: Boolean,
        namePrefix: String,
    ) {
        db.withTransaction {
            val current = categoryDao.getById(id) ?: return@withTransaction
            val check = NameRules.validate(name, categoryDao.getAll().map { it.name }, ignoring = current.name)
            if (check !is NameCheck.Valid) return@withTransaction
            categoryDao.update(id, check.name, iconKey, colorKey, keepsOne, groupByFolder, namePrefix.trim().take(NAME_PREFIX_MAX))
            dirty.markDirty()
        }
    }

    override suspend fun setHidden(id: String, hidden: Boolean) {
        db.withTransaction {
            val current = categoryDao.getById(id) ?: return@withTransaction
            if (hidden && !CategoryRules.canHide(current.toDomain())) return@withTransaction
            categoryDao.setHidden(id, hidden)
            dirty.markDirty()
        }
    }

    override suspend fun reorderVisible(visibleOrder: List<String>) {
        db.withTransaction {
            val all = categoryDao.getAll().map { it.id }
            val result = CategoryRules.applyVisibleOrder(all, visibleOrder)
            if (result == all) return@withTransaction
            result.forEachIndexed { index, id -> categoryDao.setSortOrder(id, index) }
            dirty.markDirty()
        }
    }

    override suspend fun delete(id: String): DeleteCategoryResult = db.withTransaction {
        val category = categoryDao.getById(id)?.toDomain() ?: return@withTransaction DeleteCategoryResult.Deleted
        if (category.isFallback) return@withTransaction DeleteCategoryResult.Protected
        val result = CategoryRules.deletion(category, categoryDao.entryCount(id))
        if (result == DeleteCategoryResult.Deleted) {
            categoryDao.delete(id)
            dirty.markDirty()
        }
        result
    }

    override suspend fun moveAllAndDelete(id: String, toCategoryId: String) {
        db.withTransaction {
            val category = categoryDao.getById(id)?.toDomain() ?: return@withTransaction
            if (category.isDefault || category.isFallback) return@withTransaction
            if (id == toCategoryId || categoryDao.getById(toCategoryId) == null) return@withTransaction
            entryDao.moveCategory(id, toCategoryId)
            categoryDao.delete(id)
            dirty.markDirty()
        }
    }
}
