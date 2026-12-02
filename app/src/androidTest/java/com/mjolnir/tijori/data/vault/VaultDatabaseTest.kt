package com.mjolnir.tijori.data.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mjolnir.tijori.data.vault.dao.likePattern
import com.mjolnir.tijori.data.vault.entity.EntryEntity
import com.mjolnir.tijori.data.vault.entity.EntryFileEntity
import com.mjolnir.tijori.data.vault.entity.FolderEntity
import com.mjolnir.tijori.data.vault.entity.PersonEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** Runs on the emulator only. Uses a throwaway test key, never the app's real key. */
@RunWith(AndroidJUnit4::class)
class VaultDatabaseTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val testKey get() = ByteArray(32) { (it + 1).toByte() }
    private lateinit var db: VaultDatabase

    @Before
    fun setUp() {
        db = VaultDatabase.build(context, name = null, key = testKey)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun entry(
        id: String,
        title: String = "T $id",
        ownerId: String = VaultDatabase.ME_ID,
        categoryId: String = VaultDatabase.CATEGORY_OTHER,
        folderId: String? = null,
        archived: Boolean = false,
        pinned: Boolean = false,
        expiryDay: Long? = null,
        updatedAt: Long = 1L,
    ) = EntryEntity(
        id = id, title = title, ownerId = ownerId, categoryId = categoryId, folderId = folderId,
        docDay = null, expiryDay = expiryDay, note = "", pinned = pinned, archived = archived,
        lastReminderThreshold = null, createdAt = 1L, updatedAt = updatedAt,
    )

    private fun file(id: String, entryId: String, position: Int) = EntryFileEntity(
        id = id, entryId = entryId, position = position, label = null, mimeType = "image/jpeg",
        sizeBytes = 10, createdAt = 1L, driveFileId = null, synced = false,
    )

    private suspend fun summaries(
        query: String = "",
        ownerId: String? = null,
        categoryId: String? = null,
        folderId: String? = null,
        archived: Boolean = false,
    ) = db.entryDao()
        .observeSummaries(likePattern(query), ownerId, categoryId, folderId, archived)
        .first()

    @Test
    fun defaultsAreSeeded() = runBlocking {
        val people = db.personDao().getAll()
        assertEquals(1, people.size)
        assertEquals("Me", people[0].name)
        assertTrue(people[0].isMe)

        val cats = db.categoryDao().getAll().associateBy { it.id }
        assertEquals(6, cats.size)
        assertTrue(cats.values.all { it.isDefault && !it.hidden })
        assertTrue(listOf("cat_license", "cat_citizenship", "cat_id").all { cats.getValue(it).keepsOne })
        assertTrue(listOf("cat_medical", "cat_financial", "cat_other").none { cats.getValue(it).keepsOne })
        assertEquals(listOf("cat_other"), cats.values.filter { it.isFallback }.map { it.id })
    }

    @Test
    fun foreignKeysAreEnforcedOnTheConnection() {
        val cursor = db.openHelper.writableDatabase.query("PRAGMA foreign_keys")
        cursor.use {
            assertTrue(it.moveToFirst())
            assertEquals(1, it.getInt(0))
        }
    }

    @Test
    fun entryWithMissingOwnerFails() = runBlocking {
        val result = runCatching { db.entryDao().insert(entry("e1", ownerId = "nobody")) }
        assertTrue(result.isFailure)
        assertNull(db.entryDao().getById("e1"))
    }

    @Test
    fun deletingReferencedCategoryOrPersonIsRestricted() = runBlocking {
        db.entryDao().insert(entry("e1", categoryId = VaultDatabase.CATEGORY_MEDICAL))
        assertTrue(runCatching { db.categoryDao().delete(VaultDatabase.CATEGORY_MEDICAL) }.isFailure)
        assertNotNull(db.categoryDao().getById(VaultDatabase.CATEGORY_MEDICAL))
        assertTrue(runCatching { db.personDao().delete(VaultDatabase.ME_ID) }.isFailure)
        assertNotNull(db.personDao().getById(VaultDatabase.ME_ID))
    }

    @Test
    fun deletingEntryCascadesItsFiles() = runBlocking {
        db.entryDao().insert(entry("e1"))
        db.entryFileDao().insertAll(listOf(file("f1", "e1", 0), file("f2", "e1", 1)))
        db.entryDao().delete("e1")
        assertTrue(db.entryFileDao().getForEntry("e1").isEmpty())
        assertTrue(db.entryFileDao().getAllIds().isEmpty())
    }

    @Test
    fun deletingFolderClearsFolderId() = runBlocking {
        db.folderDao().insert(FolderEntity("fo1", "Travel", 1L))
        db.entryDao().insert(entry("e1", folderId = "fo1"))
        db.folderDao().delete("fo1")
        assertNull(db.entryDao().getById("e1")!!.folderId)
    }

    @Test
    fun summariesFilterByOwnerCategoryFolderAndArchived() = runBlocking {
        db.personDao().insert(PersonEntity("p2", "Asha", false, 1, 1L))
        db.folderDao().insert(FolderEntity("fo1", "Travel", 1L))
        db.entryDao().insert(entry("a", ownerId = VaultDatabase.ME_ID, categoryId = VaultDatabase.CATEGORY_ID))
        db.entryDao().insert(entry("b", ownerId = "p2", folderId = "fo1"))
        db.entryDao().insert(entry("c", archived = true))
        db.entryFileDao().insertAll(listOf(file("f2", "a", 1), file("f1", "a", 0)))

        assertEquals(setOf("a", "b"), summaries().map { it.entry.id }.toSet())
        assertEquals(listOf("b"), summaries(ownerId = "p2").map { it.entry.id })
        assertEquals(listOf("a"), summaries(categoryId = VaultDatabase.CATEGORY_ID).map { it.entry.id })
        assertEquals(listOf("b"), summaries(folderId = "fo1").map { it.entry.id })
        assertEquals(listOf("c"), summaries(archived = true).map { it.entry.id })

        val a = summaries(categoryId = VaultDatabase.CATEGORY_ID).single()
        assertEquals(2, a.fileCount)
        assertEquals("f1", a.coverFileId)
        assertEquals("ID", a.categoryName)
        assertEquals("Me", a.ownerName)
        assertNull(a.folderName)
    }

    @Test
    fun searchMatchesTitleFolderOwnerAndCategoryWithLiteralWildcards() = runBlocking {
        db.personDao().insert(PersonEntity("p2", "Asha", false, 1, 1L))
        db.folderDao().insert(FolderEntity("fo1", "Travel", 1L))
        db.entryDao().insert(entry("t", title = "Passport"))
        db.entryDao().insert(entry("f", title = "x", folderId = "fo1"))
        db.entryDao().insert(entry("o", title = "y", ownerId = "p2"))
        db.entryDao().insert(entry("c", title = "z", categoryId = VaultDatabase.CATEGORY_MEDICAL))
        db.entryDao().insert(entry("pct", title = "100% cover"))
        db.entryDao().insert(entry("us", title = "a_b"))
        db.entryDao().insert(entry("plain", title = "axb"))

        assertEquals(listOf("t"), summaries("passp").map { it.entry.id })
        assertEquals(listOf("f"), summaries("travel").map { it.entry.id })
        assertEquals(listOf("o"), summaries("ash").map { it.entry.id })
        assertEquals(listOf("c"), summaries("medic").map { it.entry.id })
        assertEquals(listOf("pct"), summaries("%").map { it.entry.id })
        assertEquals(listOf("us"), summaries("_").map { it.entry.id })
    }

    @Test
    fun pinnedAndExpiringQueries() = runBlocking {
        db.entryDao().insert(entry("p", pinned = true))
        db.entryDao().insert(entry("pa", pinned = true, archived = true))
        db.entryDao().insert(entry("e1", expiryDay = 100))
        db.entryDao().insert(entry("e2", expiryDay = 50))
        db.entryDao().insert(entry("e3", expiryDay = 200))
        db.entryDao().insert(entry("ea", expiryDay = 10, archived = true))

        assertEquals(listOf("p"), db.entryDao().observePinned().first().map { it.entry.id })
        assertEquals(listOf("e2", "e1"), db.entryDao().observeExpiringSoon(100).first().map { it.entry.id })
    }

    @Test
    fun onDiskDatabaseIsEncrypted() {
        val name = "vault-test-${UUID.randomUUID()}.db"
        val disk = VaultDatabase.build(context, name, testKey)
        try {
            runBlocking { assertEquals(1, disk.personDao().getAll().size) }
        } finally {
            disk.close()
        }
        val path: File = context.getDatabasePath(name)
        try {
            val header = path.inputStream().use { s -> ByteArray(16).also { s.read(it) } }
            val plain = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
            assertFalse("header must not be plaintext SQLite", header.contentEquals(plain))
            assertFalse(header.contentEquals(ByteArray(16)))
        } finally {
            listOf("", "-wal", "-shm", "-journal").forEach { File(path.path + it).delete() }
        }
    }

    @Test
    fun wrongKeyCannotOpenTheOnDiskDatabase() {
        val name = "vault-test-${UUID.randomUUID()}.db"
        VaultDatabase.build(context, name, testKey).also {
            runBlocking { it.personDao().getAll() }
            it.close()
        }
        val wrong = VaultDatabase.build(context, name, ByteArray(32) { 9 })
        try {
            assertTrue(runCatching { runBlocking { wrong.personDao().getAll() } }.isFailure)
        } finally {
            runCatching { wrong.close() }
            val path = context.getDatabasePath(name)
            listOf("", "-wal", "-shm", "-journal").forEach { File(path.path + it).delete() }
        }
    }
}
