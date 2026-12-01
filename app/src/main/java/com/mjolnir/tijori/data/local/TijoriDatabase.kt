package com.mjolnir.tijori.data.local

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [DocumentEntity::class, PendingDeletionEntity::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)], // v2 only ADDS a table: Room can diff the schemas itself
    exportSchema = true,
)
abstract class TijoriDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun pendingDeletionDao(): PendingDeletionDao
}
