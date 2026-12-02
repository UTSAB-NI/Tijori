package com.mjolnir.tijori.data.vault

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mjolnir.tijori.data.vault.dao.CategoryDao
import com.mjolnir.tijori.data.vault.dao.EntryDao
import com.mjolnir.tijori.data.vault.dao.EntryFileDao
import com.mjolnir.tijori.data.vault.dao.FolderDao
import com.mjolnir.tijori.data.vault.dao.PendingDeletionDao
import com.mjolnir.tijori.data.vault.dao.PersonDao
import com.mjolnir.tijori.data.vault.entity.CategoryEntity
import com.mjolnir.tijori.data.vault.entity.EntryEntity
import com.mjolnir.tijori.data.vault.entity.EntryFileEntity
import com.mjolnir.tijori.data.vault.entity.FolderEntity
import com.mjolnir.tijori.data.vault.entity.PendingDeletionEntity
import com.mjolnir.tijori.data.vault.entity.PersonEntity
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/** Encrypted (SQLCipher) database of persons, categories, folders, entries and their files. */
@Database(
    entities = [
        PersonEntity::class,
        CategoryEntity::class,
        FolderEntity::class,
        EntryEntity::class,
        EntryFileEntity::class,
        PendingDeletionEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun personDao(): PersonDao
    abstract fun categoryDao(): CategoryDao
    abstract fun folderDao(): FolderDao
    abstract fun entryDao(): EntryDao
    abstract fun entryFileDao(): EntryFileDao
    abstract fun pendingDeletionDao(): PendingDeletionDao

    companion object {
        const val FILE_NAME = "vault.db"

        const val ME_ID = "person_me"
        const val CATEGORY_LICENSE = "cat_license"
        const val CATEGORY_CITIZENSHIP = "cat_citizenship"
        const val CATEGORY_ID = "cat_id"
        const val CATEGORY_MEDICAL = "cat_medical"
        const val CATEGORY_FINANCIAL = "cat_financial"
        const val CATEGORY_OTHER = "cat_other"

        /** v2: categories can show folders as a step on the owner screen; Financial starts grouped. */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN groupByFolder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE categories SET groupByFolder = 1 WHERE id = '$CATEGORY_FINANCIAL'")
            }
        }

        /** v3: optional bill amount on entries; name prefixes on categories and folders; monthly folder reminder. */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN amountMinor INTEGER")
                db.execSQL("ALTER TABLE categories ADD COLUMN namePrefix TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE folders ADD COLUMN namePrefix TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE folders ADD COLUMN reminderDay INTEGER")
                db.execSQL("ALTER TABLE folders ADD COLUMN lastReminderMonth INTEGER")
            }
        }

        private val nativeLoaded: Boolean by lazy {
            // sqlcipher-android does not load its native library itself (see docs/entries/proofs.md).
            System.loadLibrary("sqlcipher")
            true
        }

        /** Loads libsqlcipher once. Safe to call repeatedly. */
        fun ensureNativeLoaded() {
            check(nativeLoaded)
        }

        /**
         * Builds the encrypted database. [name] null gives an in-memory database (tests).
         * [key] is held by the open helper and re-read for every pooled connection, so the caller
         * must not modify or zero it while the database is open.
         */
        fun build(context: Context, name: String?, key: ByteArray): VaultDatabase {
            ensureNativeLoaded()
            val wal = name != null
            return Room.databaseBuilder(context.applicationContext, VaultDatabase::class.java, name)
                .openHelperFactory(SupportOpenHelperFactory(key, null, wal))
                .setJournalMode(if (wal) JournalMode.WRITE_AHEAD_LOGGING else JournalMode.TRUNCATE)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(VaultCallback)
                .build()
        }
    }

    private object VaultCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            seedDefaults(db)
        }

        override fun onOpen(db: SupportSQLiteDatabase) {
            // Room's generated onOpen already does this; repeated here so enforcement does not
            // depend on generated code. A SQLCipher connection starts with foreign keys off.
            db.execSQL("PRAGMA foreign_keys = ON")
        }
    }
}

private fun seedDefaults(db: SupportSQLiteDatabase) {
    val now = System.currentTimeMillis()
    db.execSQL(
        "INSERT INTO persons (id, name, isMe, sortOrder, createdAt) VALUES (?, ?, 1, 0, ?)",
        arrayOf<Any>(VaultDatabase.ME_ID, "Me", now),
    )
    // id, name, iconKey, colorKey, keepsOne, isFallback, groupByFolder
    val defaults = listOf(
        arrayOf<Any>(VaultDatabase.CATEGORY_LICENSE, "License", "person", "primary_container", 1, 0, 0),
        arrayOf<Any>(VaultDatabase.CATEGORY_CITIZENSHIP, "Citizenship", "home", "tertiary_container", 1, 0, 0),
        arrayOf<Any>(VaultDatabase.CATEGORY_ID, "ID", "face", "secondary_container", 1, 0, 0),
        arrayOf<Any>(VaultDatabase.CATEGORY_MEDICAL, "Medical", "favorite", "error_container", 0, 0, 0),
        arrayOf<Any>(VaultDatabase.CATEGORY_FINANCIAL, "Financial", "shopping_cart", "primary_tonal", 0, 0, 1),
        arrayOf<Any>(VaultDatabase.CATEGORY_OTHER, "Other", "info", "surface_variant", 0, 1, 0),
    )
    defaults.forEachIndexed { index, row ->
        db.execSQL(
            "INSERT INTO categories (id, name, iconKey, colorKey, keepsOne, isDefault, " +
                "isFallback, hidden, sortOrder, groupByFolder) VALUES (?, ?, ?, ?, ?, 1, ?, 0, ?, ?)",
            arrayOf(row[0], row[1], row[2], row[3], row[4], row[5], index, row[6]),
        )
    }
}
