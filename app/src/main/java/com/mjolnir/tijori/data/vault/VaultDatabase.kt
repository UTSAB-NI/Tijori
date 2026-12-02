package com.mjolnir.tijori.data.vault

import com.mjolnir.tijori.data.vault.entity.EntryFieldValueEntity
import com.mjolnir.tijori.data.vault.entity.CategoryFieldEntity
import com.mjolnir.tijori.data.vault.dao.EntryFieldValueDao
import com.mjolnir.tijori.data.vault.dao.CategoryFieldDao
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
        CategoryFieldEntity::class,
        FolderEntity::class,
        EntryEntity::class,
        EntryFileEntity::class,
        EntryFieldValueEntity::class,
        PendingDeletionEntity::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun personDao(): PersonDao
    abstract fun categoryDao(): CategoryDao
    abstract fun folderDao(): FolderDao
    abstract fun entryDao(): EntryDao
    abstract fun entryFileDao(): EntryFileDao
    abstract fun categoryFieldDao(): CategoryFieldDao
    abstract fun entryFieldValueDao(): EntryFieldValueDao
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
        private const val DEFAULT_FIELD_PREFIX = "fld_"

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

        /** Default fields offered per default category: id, category, label, kind, sort order. */
        val DEFAULT_FIELDS: List<Array<Any>> = listOf(
            arrayOf(DEFAULT_FIELD_PREFIX + "license_number", CATEGORY_LICENSE, "Licence number", "Number", 0),
            arrayOf(DEFAULT_FIELD_PREFIX + "license_blood", CATEGORY_LICENSE, "Blood group", "Text", 1),
            arrayOf(DEFAULT_FIELD_PREFIX + "license_category", CATEGORY_LICENSE, "Category", "Text", 2),
            arrayOf(DEFAULT_FIELD_PREFIX + "citizenship_number", CATEGORY_CITIZENSHIP, "Citizenship certificate number", "Number", 0),
            arrayOf(DEFAULT_FIELD_PREFIX + "id_number", CATEGORY_ID, "ID number", "Number", 0),
            arrayOf(DEFAULT_FIELD_PREFIX + "id_authority", CATEGORY_ID, "Issuing authority", "Text", 1),
            arrayOf(DEFAULT_FIELD_PREFIX + "medical_provider", CATEGORY_MEDICAL, "Doctor or hospital", "Text", 0),
            arrayOf(DEFAULT_FIELD_PREFIX + "medical_policy", CATEGORY_MEDICAL, "Policy or patient number", "Number", 1),
            arrayOf(DEFAULT_FIELD_PREFIX + "financial_number", CATEGORY_FINANCIAL, "Account or policy number", "Number", 0),
            arrayOf(DEFAULT_FIELD_PREFIX + "financial_institution", CATEGORY_FINANCIAL, "Institution", "Text", 1),
        )

        /** v4: smart fields per category (tables + defaults for the default categories); folder icon and colour. */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `category_fields` (`id` TEXT NOT NULL, `categoryId` TEXT NOT NULL, " +
                        "`label` TEXT NOT NULL, `kind` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_category_fields_categoryId` ON `category_fields` (`categoryId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `entry_field_values` (`entryId` TEXT NOT NULL, `fieldId` TEXT NOT NULL, " +
                        "`value` TEXT NOT NULL, PRIMARY KEY(`entryId`, `fieldId`), " +
                        "FOREIGN KEY(`entryId`) REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`fieldId`) REFERENCES `category_fields`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_entry_field_values_fieldId` ON `entry_field_values` (`fieldId`)")
                db.execSQL("ALTER TABLE folders ADD COLUMN iconKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE folders ADD COLUMN colorKey TEXT NOT NULL DEFAULT ''")
                seedFields(db)
            }
        }

        /**
         * v5 (data only): the Licence category asks for blood group and vehicle category instead of class and
         * issuing office. The two old defaults are removed only when no document holds a value for them.
         */
        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                seedFields(db)
                listOf("fld_license_class", "fld_license_office").forEach { id ->
                    db.execSQL(
                        "DELETE FROM category_fields WHERE id = ? AND NOT EXISTS " +
                            "(SELECT 1 FROM entry_field_values WHERE fieldId = ?)",
                        arrayOf(id, id),
                    )
                }
            }
        }

        /**
         * v6 (data only): Citizenship asks for the certificate number only (the issue date is the document date).
         * The old "Citizenship number" field is renamed in place, keeping its values; "Issued from" goes unless used.
         */
        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE category_fields SET label = 'Citizenship certificate number' " +
                        "WHERE id = 'fld_citizenship_number' AND label = 'Citizenship number'",
                )
                db.execSQL(
                    "DELETE FROM category_fields WHERE id = 'fld_citizenship_district' AND NOT EXISTS " +
                        "(SELECT 1 FROM entry_field_values WHERE fieldId = 'fld_citizenship_district')",
                )
                seedFields(db)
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
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .addCallback(VaultCallback)
                .build()
        }
    }

    private object VaultCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            seedDefaults(db)
            seedFields(db)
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

/** Inserts the default fields of the default categories that exist (ignores ones already present). */
private fun seedFields(db: SupportSQLiteDatabase) {
    VaultDatabase.DEFAULT_FIELDS.forEach { f ->
        db.execSQL(
            "INSERT OR IGNORE INTO category_fields (id, categoryId, label, kind, sortOrder) " +
                "SELECT ?, ?, ?, ?, ? WHERE EXISTS (SELECT 1 FROM categories WHERE id = ?)",
            arrayOf(f[0], f[1], f[2], f[3], f[4], f[1]),
        )
    }
}
