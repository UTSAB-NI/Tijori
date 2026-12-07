package com.mjolnir.tijori.di

import com.mjolnir.tijori.data.vault.repository.CategoryRepositoryImpl
import com.mjolnir.tijori.data.vault.repository.EntryRepositoryImpl
import com.mjolnir.tijori.data.vault.repository.FolderRepositoryImpl
import com.mjolnir.tijori.data.vault.repository.PersonRepositoryImpl
import com.mjolnir.tijori.domain.repository.CategoryRepository
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.domain.repository.FolderRepository
import com.mjolnir.tijori.domain.repository.PersonRepository
import com.mjolnir.tijori.domain.repository.CategoryFieldRepository
import com.mjolnir.tijori.data.vault.repository.CategoryFieldRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class VaultRepositoryModule {
    @Binds abstract fun bindEntryRepository(impl: EntryRepositoryImpl): EntryRepository
    @Binds abstract fun bindCategoryFieldRepository(impl: CategoryFieldRepositoryImpl): CategoryFieldRepository
    @Binds abstract fun bindCategoryRepository(impl: CategoryRepositoryImpl): CategoryRepository
    @Binds abstract fun bindPersonRepository(impl: PersonRepositoryImpl): PersonRepository
    @Binds abstract fun bindFolderRepository(impl: FolderRepositoryImpl): FolderRepository
}
