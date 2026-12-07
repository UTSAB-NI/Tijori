package com.mjolnir.tijori.data

import android.content.Context
import androidx.core.content.edit
import java.io.File

/**
 * One-time discard of the data written by the previous (document-per-file) app generation.
 * The new schema is a different database file and format, and no migration exists by design.
 *
 * It runs from `Application.attachBaseContext`, before Hilt builds any singleton, so no cached
 * preference value or open database can observe the state it is about to remove. On generation
 * below [CURRENT_GENERATION] it deletes the legacy database, every vault file (first run of the
 * new schema, so none of them is referenced by the new database), the old backup key, the
 * catalog-dirty flag and the last sync status. PIN, lock, security, account and Google
 * preferences are never touched. It then records the generation so it never runs again.
 */
class LegacyDataCleaner(private val context: Context) {

    fun runIfNeeded() {
        val prefs = context.getSharedPreferences(GENERATION_PREFS, Context.MODE_PRIVATE)
        if (!needsCleanup(prefs.getInt(KEY_GENERATION, 0))) return

        // Also removes the -wal, -shm and -journal siblings. The new vault.db has none yet; if a
        // developer build created one, its files go too, to stay consistent with the vault wipe.
        context.deleteDatabase(LEGACY_DB_NAME)
        context.deleteDatabase(NEW_DB_NAME)

        File(context.filesDir, VAULT_DIR).listFiles()?.forEach { it.delete() }

        // The old backup key belongs to the old backup format and must not be reused.
        context.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE).edit(commit = true) { clear() }
        context.getSharedPreferences(CATALOG_PREFS, Context.MODE_PRIVATE).edit(commit = true) { clear() }
        context.getSharedPreferences(SYNC_PREFS, Context.MODE_PRIVATE).edit(commit = true) {
            remove(SYNC_LAST)
            remove(SYNC_ERROR)
        }

        prefs.edit(commit = true) { putInt(KEY_GENERATION, CURRENT_GENERATION) }
    }

    companion object {
        const val CURRENT_GENERATION = 2
        const val GENERATION_PREFS = "tijori_generation"
        private const val KEY_GENERATION = "generation"
        private const val LEGACY_DB_NAME = "tijori.db"
        private const val NEW_DB_NAME = "vault.db"
        private const val VAULT_DIR = "vault"
        private const val BACKUP_PREFS = "tijori_backup"
        private const val CATALOG_PREFS = "tijori_catalog"
        private const val SYNC_PREFS = "tijori_sync"
        private const val SYNC_LAST = "last_sync"
        private const val SYNC_ERROR = "last_error"

        /** Pure decision: data from a generation older than the current one is discarded. */
        fun needsCleanup(storedGeneration: Int): Boolean = storedGeneration < CURRENT_GENERATION
    }
}
