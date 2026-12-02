package com.mjolnir.tijori.data.repository

import android.content.Context
import com.mjolnir.tijori.data.remote.drive.FileHeader
import com.mjolnir.tijori.data.vault.CatalogDirtyFlag
import com.mjolnir.tijori.data.vault.backup.CatalogCodec
import com.mjolnir.tijori.data.vault.backup.CatalogEntry
import com.mjolnir.tijori.data.vault.backup.CatalogSnapshot
import com.mjolnir.tijori.domain.model.DraftFile
import com.mjolnir.tijori.domain.model.EntryDraft
import com.mjolnir.tijori.domain.model.EntryFile
import com.mjolnir.tijori.domain.model.EntryFilter
import com.mjolnir.tijori.domain.model.SaveResult
import com.mjolnir.tijori.domain.model.SupersedeDecision
import com.mjolnir.tijori.domain.repository.CategoryRepository
import com.mjolnir.tijori.domain.repository.CategoryFieldRepository
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.domain.repository.FolderRepository
import com.mjolnir.tijori.domain.repository.PersonRepository
import com.google.crypto.tink.StreamingAead
import kotlinx.coroutines.flow.first
import java.io.DataInputStream
import java.time.LocalDate
import com.mjolnir.tijori.data.remote.drive.BackupMeta
import com.mjolnir.tijori.data.remote.drive.DriveClient
import com.mjolnir.tijori.data.remote.drive.DriveException
import com.mjolnir.tijori.security.BackupCrypto
import com.mjolnir.tijori.security.SecureFileStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class BackupResult(val uploaded: Int, val failed: Int)
/** Restore outcome: [restored] documents (entries) with [files] files, [failed] documents skipped. */
data class RestoreResult(val restored: Int, val failed: Int, val files: Int = 0)

/** Restore progress: completed documents and files out of the totals to restore. */
data class RestoreProgress(val docsDone: Int, val docsTotal: Int, val filesDone: Int, val filesTotal: Int)

/**
 * Upload progress: [filesDone] of [filesTotal] files uploaded; [indexing] while the catalog (the index of
 * documents) is being uploaded after the files.
 */
data class UploadProgress(val filesDone: Int, val filesTotal: Int, val indexing: Boolean)

/**
 * Drive layout (all inside the hidden appDataFolder), backup format v1:
 *
 *   tijori-backup-meta.json   plaintext: KDF params + salt + passphrase check value
 *   tijori-catalog.tbk        ciphertext (AAD "catalog-v1"): persons, categories, folders, entries
 *                             and their file lists, as one JSON document
 *   file-<fileId>.tbk         ciphertext (AAD = fileId): [header JSON] + [file bytes]
 *
 * Blobs carry appProperties {kind: "file"|"catalog", fileId}. Google only ever sees
 * random-looking bytes and random ids. Single-writer assumption; deletions made on another
 * device are not propagated.
 */
@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val drive: DriveClient,
    private val crypto: BackupCrypto,
    private val fileStore: SecureFileStore,
    private val entries: EntryRepository,
    private val persons: PersonRepository,
    private val categories: CategoryRepository,
    private val folders: FolderRepository,
    private val categoryFields: CategoryFieldRepository,
    private val dirty: CatalogDirtyFlag,
    private val json: Json,
) {
    val isSetUp: Boolean get() = crypto.hasKey()

    /** Null = this Google account has no Tijori backup yet. */
    suspend fun fetchRemoteMeta(token: String): BackupMeta? {
        val file = drive.findByName(token, META_NAME) ?: return null
        return json.decodeFromString<BackupMeta>(String(drive.downloadBytes(token, file.id)))
    }

    /** First-time setup: derive a key from the passphrase and publish the (non-secret) params. */
    suspend fun createBackup(token: String, passphrase: String) {
        val salt = crypto.newSalt()
        val key = withContext(Dispatchers.Default) { crypto.deriveKey(passphrase, salt, BackupCrypto.ITERATIONS) }
        try {
            val meta = BackupMeta(
                iterations = BackupCrypto.ITERATIONS,
                salt = BackupCrypto.b64(salt),
                verifier = crypto.createVerifier(key),
            )
            drive.createFile(token, META_NAME, emptyMap(), json.encodeToString(meta).toRequestBody(JSON))
            crypto.saveKey(key)
            dirty.markDirty() // the first sync must publish the catalog
        } finally {
            key.fill(0)
        }
    }

    /** Existing backup (e.g. made on another phone): prove the passphrase, then keep the key. */
    suspend fun unlockExisting(meta: BackupMeta, passphrase: String): Boolean {
        val key = withContext(Dispatchers.Default) {
            crypto.deriveKey(passphrase, BackupCrypto.unb64(meta.salt), meta.iterations)
        }
        return try {
            if (crypto.checkVerifier(key, meta.verifier)) {
                crypto.saveKey(key)
                dirty.markDirty()
                true
            } else false
        } finally {
            key.fill(0)
        }
    }

    /** Encrypts [writeBody] with the backup key and uploads it under [name]; returns the Drive file id. */
    private suspend fun uploadEncrypted(
        token: String,
        aead: StreamingAead,
        name: String,
        aad: String,
        props: Map<String, String>,
        writeBody: (DataOutputStream) -> Unit,
    ): String {
        val dir = File(context.cacheDir, SecureFileStore.BACKUP_DIR).apply { mkdirs() }
        val tmp = File(dir, "${java.util.UUID.randomUUID()}.tbk")
        try {
            withContext(Dispatchers.IO) {
                aead.newEncryptingStream(tmp.outputStream(), aad.toByteArray()).use { enc ->
                    val out = DataOutputStream(enc)
                    writeBody(out)
                    out.flush()
                }
            }
            return drive.createFile(token, name, props, tmp.asRequestBody(OCTET))
        } finally {
            tmp.delete()
        }
    }

    private suspend fun backupFile(token: String, aead: StreamingAead, file: EntryFile) {
        val fileId = file.id
        // device-key decrypt -> backup-key encrypt, streamed. Plaintext never touches disk.
        val driveId = findByFileId(token, fileId)?.id ?: uploadEncrypted(
            token, aead, "file-$fileId.tbk", fileId, mapOf(KIND to KIND_FILE, FILE_ID to fileId),
        ) { out ->
            val header = CatalogCodec.encodeHeader(
                FileHeader(
                    fileId = fileId, entryId = file.entryId, label = file.label,
                    mimeType = file.mimeType, sizeBytes = file.sizeBytes,
                ),
            )
            out.writeInt(header.size)
            out.write(header)
            fileStore.openDecrypted(fileId).use { it.copyTo(out) }
        }
        entries.markFileSynced(fileId, driveId)
    }

    private suspend fun findByFileId(token: String, fileId: String) =
        drive.listFiles(token, "appProperties has { key='$FILE_ID' and value='$fileId' } and trashed = false")
            .firstOrNull()

    private suspend fun buildSnapshot(): CatalogSnapshot {
        val today = LocalDate.now()
        val summaries = entries.observeSummaries(EntryFilter(), today).first() +
            entries.observeSummaries(EntryFilter(archivedOnly = true), today).first()
        return CatalogSnapshot(
            persons = persons.observeAll().first(),
            categories = categories.observeAll().first(),
            folders = folders.observeAll().first(),
            categoryFields = categoryFields.observeAll().first(),
            entries = summaries.mapNotNull { s ->
                entries.getDetail(s.entry.id)?.let { d ->
                    CatalogEntry(d.summary.entry, d.files, d.fields.associate { it.field.id to it.value })
                }
            },
        )
    }

    private suspend fun uploadCatalog(token: String, aead: StreamingAead) {
        val bytes = CatalogCodec.encode(buildSnapshot())
        val old = drive.listFiles(token, "name = '$CATALOG_NAME' and trashed = false")
        // Upload first, then remove older copies: a crash in between never loses the catalog.
        uploadEncrypted(token, aead, CATALOG_NAME, CatalogCodec.CATALOG_AAD, mapOf(KIND to KIND_CATALOG)) { it.write(bytes) }
        old.forEach { drive.delete(token, it.id) }
    }

    /** Order: unsynced file blobs, then the catalog if metadata changed. Never logs content. */
    suspend fun backupAllPending(token: String, onProgress: (UploadProgress) -> Unit = {}): BackupResult {
        val aead = crypto.loadStreamingAead() ?: error("Backup is not set up")
        val pending = entries.getUnsyncedFiles()
        var uploaded = 0
        var failed = 0
        onProgress(UploadProgress(0, pending.size, indexing = false))
        pending.forEach { file ->
            try {
                backupFile(token, aead, file)
                uploaded++
            } catch (e: DriveException) {
                if (e.code == 401) throw e // token expired: abort so the caller can re-authorize
                failed++
            } catch (e: IOException) {
                failed++
            }
            onProgress(UploadProgress(uploaded + failed, pending.size, indexing = false))
        }
        if (dirty.isDirty()) {
            onProgress(UploadProgress(pending.size, pending.size, indexing = true))
            // Clear before building so a change made during the upload re-marks it; restore on failure.
            dirty.clear()
            try {
                uploadCatalog(token, aead)
            } catch (e: DriveException) {
                dirty.markDirty()
                if (e.code == 401) throw e
                failed++
            } catch (e: IOException) {
                dirty.markDirty()
                failed++
            }
        }
        return BackupResult(uploaded, failed)
    }

    /** Delete from Drive the copies of files that were deleted locally. */
    suspend fun syncPendingDeletions(token: String) {
        for (driveFileId in entries.getPendingDeletions()) {
            drive.delete(token, driveFileId) // 404 (already gone) counts as success
            entries.clearPendingDeletion(driveFileId)
        }
    }

    /**
     * Restore: download the catalog, add the persons/categories/folders and entries this phone
     * lacks (local data wins), and re-encrypt each missing file blob into the vault with the
     * DEVICE key. A failing entry is skipped and counted. [RestoreResult.restored] counts entries.
     */
    suspend fun restoreMissing(token: String, onProgress: (RestoreProgress) -> Unit = {}): RestoreResult {
        val aead = crypto.loadStreamingAead() ?: error("Backup is not set up")
        val catalogFile = drive.findByName(token, CATALOG_NAME) ?: return RestoreResult(0, 0)
        val snapshot = try {
            val enc = drive.downloadBytes(token, catalogFile.id)
            val plain = withContext(Dispatchers.IO) {
                aead.newDecryptingStream(ByteArrayInputStream(enc), CatalogCodec.CATALOG_AAD.toByteArray()).use { it.readBytes() }
            }
            CatalogCodec.decode(plain)
        } catch (e: DriveException) {
            throw e
        } catch (e: Exception) {
            return RestoreResult(0, 1) // tampered, wrong key or unreadable
        }

        snapshot.persons.forEach { persons.restore(it) }
        snapshot.categories.forEach { categories.restore(it) }
        snapshot.folders.forEach { folders.restore(it) }
        snapshot.categoryFields.forEach { categoryFields.restore(it) }

        val pendingDelete = entries.getPendingDeletions().toSet()
        val blobs = drive.listFiles(token)
            .filter { it.appProperties[KIND] == KIND_FILE && it.id !in pendingDelete }
            .mapNotNull { f -> f.appProperties[FILE_ID]?.let { it to f.id } }
            .toMap()
        val localFiles = entries.getAllFileIds().toSet()
        val todo = snapshot.entries.filter { entries.getDetail(it.entry.id) == null }

        val filesTotal = todo.sumOf { it.files.size }
        var restored = 0
        var failed = 0
        var filesDone = 0
        var docsDone = 0
        var restoredFiles = 0
        onProgress(RestoreProgress(0, todo.size, 0, filesTotal))
        todo.forEach { item ->
            try {
                restoreEntry(token, aead, item, blobs, localFiles) {
                    filesDone++
                    onProgress(RestoreProgress(docsDone, todo.size, filesDone, filesTotal))
                }
                restored++
                restoredFiles += item.files.size
            } catch (e: DriveException) {
                if (e.code == 401) throw e
                failed++
            } catch (e: Exception) {
                failed++ // corrupt, tampered, wrong key, or unreadable: skip it, keep going
            }
            docsDone++
            onProgress(RestoreProgress(docsDone, todo.size, filesDone, filesTotal))
        }
        return RestoreResult(restored, failed, files = restoredFiles)
    }

    private suspend fun restoreEntry(
        token: String,
        aead: StreamingAead,
        item: CatalogEntry,
        blobs: Map<String, String>,
        localFiles: Set<String>,
        onFileDone: () -> Unit,
    ) {
        val stored = mutableListOf<String>() // vault files created by this attempt
        var saved = false
        try {
            val draftFiles = item.files.map { f ->
                if (f.id in localFiles) {
                    DraftFile(f.id, f.label, f.mimeType, f.sizeBytes)
                } else {
                    val driveId = blobs[f.id] ?: throw IOException("Blob missing")
                    val size = restoreBlob(token, aead, driveId, f, item.entry.id)
                    stored += f.id
                    DraftFile(f.id, f.label, f.mimeType, size)
                }.also { onFileDone() }
            }
            val e = item.entry
            val result = entries.create(
                EntryDraft(
                    id = e.id, title = e.title, ownerId = e.ownerId, categoryId = e.categoryId,
                    folderId = e.folderId, docDate = e.docDate, expiryDate = e.expiryDate, note = e.note,
                    pinned = e.pinned, archived = e.archived, files = draftFiles,
                    supersede = SupersedeDecision.KeepBoth, amountMinor = e.amountMinor,
                    fieldValues = item.fieldValues,
                ),
            )
            if (result !is SaveResult.Saved) throw IOException("Entry rejected")
            saved = true
            item.files.forEach { f -> blobs[f.id]?.let { entries.markFileSynced(f.id, it) } }
        } finally {
            // Never leave vault files behind if no entry row references them.
            if (!saved) stored.forEach { fileStore.delete(it) }
        }
    }

    /** Downloads one blob, verifies AAD and header, stores it under the device key; returns plain size. */
    private suspend fun restoreBlob(token: String, aead: StreamingAead, driveId: String, f: EntryFile, entryId: String): Long {
        val dir = File(context.cacheDir, SecureFileStore.BACKUP_DIR).apply { mkdirs() }
        val tmp = File(dir, "${f.id}.restore.tbk")
        try {
            drive.download(token, driveId, tmp)
            return withContext(Dispatchers.IO) {
                // AAD = fileId: a blob moved under another id fails authentication here.
                aead.newDecryptingStream(tmp.inputStream(), f.id.toByteArray()).use { dec ->
                    val input = DataInputStream(dec)
                    val len = input.readInt()
                    require(len in 1..MAX_HEADER_BYTES) { "Bad header" }
                    val header = CatalogCodec.decodeHeader(ByteArray(len).also { input.readFully(it) })
                    require(header.fileId == f.id && header.entryId == entryId) { "Header mismatch" }
                    require(header.mimeType == "application/pdf" || header.mimeType.startsWith("image/")) { "Unsupported type" }
                    val stored = fileStore.encrypt(f.id, input, MAX_RESTORE_BYTES)
                    if (stored.plainSizeBytes != header.sizeBytes) {
                        fileStore.delete(f.id)
                        throw IOException("Size mismatch")
                    }
                    stored.plainSizeBytes
                }
            }
        } finally {
            tmp.delete()
        }
    }

    /** Called on sign-out: forget the key and Drive links for this device. The Drive copy stays. */
    suspend fun disconnect() {
        crypto.clearKey()
        entries.resetSyncState()
        dirty.markDirty() // a reconnect must publish the catalog again
    }

    private companion object {
        const val MAX_HEADER_BYTES = 64 * 1024
        const val MAX_RESTORE_BYTES = 25L * 1024 * 1024
        const val META_NAME = "tijori-backup-meta.json"
        const val CATALOG_NAME = "tijori-catalog.tbk"
        const val KIND = "kind"
        const val KIND_FILE = "file"
        const val KIND_CATALOG = "catalog"
        const val FILE_ID = "fileId"
        val JSON = "application/json".toMediaType()
        val OCTET = "application/octet-stream".toMediaType()
    }
}
