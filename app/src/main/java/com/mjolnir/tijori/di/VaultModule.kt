package com.mjolnir.tijori.di

import android.content.Context
import com.mjolnir.tijori.data.vault.VaultDatabase
import com.mjolnir.tijori.data.vault.dao.CategoryDao
import com.mjolnir.tijori.data.vault.dao.CategoryFieldDao
import com.mjolnir.tijori.data.vault.dao.EntryFieldValueDao
import com.mjolnir.tijori.data.vault.dao.EntryDao
import com.mjolnir.tijori.data.vault.dao.EntryFileDao
import com.mjolnir.tijori.data.vault.dao.FolderDao
import com.mjolnir.tijori.data.vault.dao.PendingDeletionDao
import com.mjolnir.tijori.data.vault.dao.PersonDao
import com.mjolnir.tijori.security.DbKeyProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object VaultModule {

    @Provides
    @Singleton
    fun provideVaultDatabase(
        @ApplicationContext context: Context,
        keyProvider: DbKeyProvider,
    ): VaultDatabase = VaultDatabase.build(context, VaultDatabase.FILE_NAME, keyProvider.getKey())

    @Provides fun providePersonDao(db: VaultDatabase): PersonDao = db.personDao()
    @Provides fun provideCategoryDao(db: VaultDatabase): CategoryDao = db.categoryDao()
    @Provides fun provideFolderDao(db: VaultDatabase): FolderDao = db.folderDao()
    @Provides fun provideCategoryFieldDao(db: VaultDatabase): CategoryFieldDao = db.categoryFieldDao()
    @Provides fun provideEntryFieldValueDao(db: VaultDatabase): EntryFieldValueDao = db.entryFieldValueDao()
    @Provides fun provideEntryDao(db: VaultDatabase): EntryDao = db.entryDao()
    @Provides fun provideEntryFileDao(db: VaultDatabase): EntryFileDao = db.entryFileDao()
    @Provides fun provideVaultPendingDeletionDao(db: VaultDatabase): PendingDeletionDao =
        db.pendingDeletionDao()
}
