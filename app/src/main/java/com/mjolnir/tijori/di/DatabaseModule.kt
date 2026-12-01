package com.mjolnir.tijori.di

import android.content.Context
import androidx.room.Room
import com.mjolnir.tijori.data.local.DocumentDao
import com.mjolnir.tijori.data.local.PendingDeletionDao
import com.mjolnir.tijori.data.local.TijoriDatabase
import com.mjolnir.tijori.data.repository.DocRepositoryImpl
import com.mjolnir.tijori.domain.repository.DocRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TijoriDatabase =
        Room.databaseBuilder(context, TijoriDatabase::class.java, "tijori.db").build()

    @Provides
    fun provideDocumentDao(db: TijoriDatabase): DocumentDao = db.documentDao()

    @Provides
    fun providePendingDeletionDao(db: TijoriDatabase): PendingDeletionDao = db.pendingDeletionDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    // @Binds: "whenever someone asks for DocRepository, give them DocRepositoryImpl"
    @Binds
    abstract fun bindDocRepository(impl: DocRepositoryImpl): DocRepository
}
