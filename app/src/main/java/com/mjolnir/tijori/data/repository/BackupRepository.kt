package com.mjolnir.tijori.data.repository

import android.content.Context
import com.mjolnir.tijori.data.remote.drive.BackupDocHeader
import com.mjolnir.tijori.data.remote.drive.BackupMeta
import com.mjolnir.tijori.data.remote.drive.DriveClient
import com.mjolnir.tijori.data.remote.drive.DriveException
import com.mjolnir.tijori.domain.model.Document
import com.mjolnir.tijori.domain.repository.DocRepository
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
import java.io.DataOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class BackupResult(val uploaded: Int, val failed: Int)
data class RestoreResult(val restored: Int, val failed: Int)

/**
 * Drive layout (all inside the hidden appDataFolder):
 *
 *   tijori-backup-meta.json   plaintext: KDF params + salt + passphrase check value
 *   doc-<uuid>.tbk            ciphertext: [header JSON (name, category...)] + [file bytes],
 *                             encrypted with the passphrase-derived backup key
 *
 * Google only ever sees random-looking bytes and document UUIDs.
 */
@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val drive: DriveClient,
    private val crypto: BackupCrypto,
    private val fileStore: SecureFileStore,
    private val docs: DocRepository,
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
                true
            } else false
        } finally {
            key.fill(0)
        }
    }

    suspend fun backupDocument(token: String, doc: Document) {
        val aead = crypto.loadStreamingAead() ?: error("Backup is not set up")
        val dir = File(context.cacheDir, SecureFileStore.BACKUP_DIR).apply { mkdirs() }
        val tmp = File(dir, "${doc.id}.tbk")
        try {
            // device-key decrypt -> backup-key encrypt, streamed. Plaintext never touches disk.
            withContext(Dispatchers.IO) {
                aead.newEncryptingStream(tmp.outputStream(), doc.id.toByteArray()).use { enc ->
                    val out = DataOutputStream(enc)
                    val header = json.encodeToString(
                        BackupDocHeader(
                            id = doc.id,
                            name = doc.name,
                            category = doc.category.name,
                            mimeType = doc.mimeType,
                            sizeBytes = doc.sizeBytes,
                            createdAt = doc.createdAt.toEpochMilli(),
                            updatedAt = doc.updatedAt.toEpochMilli(),
                        ),
                    ).toByteArray()
                    out.writeInt(header.size)
                    out.write(header)
                    fileStore.openDecrypted(doc.id).use { it.copyTo(out) }
                    out.flush()
                }
            }
            // If an earlier upload succeeded but we crashed before recording it, reuse it.
            val fileId = drive.findByDocId(token, doc.id)?.id
                ?: drive.createFile(token, "doc-${doc.id}.tbk", mapOf("docId" to doc.id, "v" to "1"), tmp.asRequestBody(OCTET))
            docs.markSynced(doc.id, fileId)
        } finally {
            tmp.delete()
        }
    }

    suspend fun backupAllPending(token: String, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): BackupResult {
        val pending = docs.getUnsynced()
        var uploaded = 0
        var failed = 0
        pending.forEachIndexed { i, doc ->
            onProgress(i, pending.size)
            try {
                backupDocument(token, doc)
                uploaded++
            } catch (e: DriveException) {
                if (e.code == 401) throw e // token expired: abort so the caller can re-authorize
                failed++
            } catch (e: java.io.IOException) {
                failed++
            }
        }
        onProgress(pending.size, pending.size)
        return BackupResult(uploaded, failed)
    }

    /** Delete from Drive the copies of documents that were deleted locally. */
    suspend fun syncPendingDeletions(token: String) {
        for (driveFileId in docs.getPendingDeletions()) {
            drive.delete(token, driveFileId) // 404 (already gone) counts as success
            docs.clearPendingDeletion(driveFileId)
        }
    }

    /**
     * Restore: for every backup in Drive that this phone doesn't have, download it,
     * decrypt with the backup key, and re-encrypt into the local vault with the DEVICE key.
     */
    suspend fun restoreMissing(token: String, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): RestoreResult {
        val aead = crypto.loadStreamingAead() ?: error("Backup is not set up")
        val local = docs.getAllIds().toSet()
        val pendingDelete = docs.getPendingDeletions().toSet()
        val todo = drive.listFiles(token)
            .filter { it.appProperties["docId"] != null && it.id !in pendingDelete && it.appProperties["docId"] !in local }

        var restored = 0
        var failed = 0
        todo.forEachIndexed { i, file ->
            onProgress(i, todo.size)
            try {
                restoreOne(token, aead, file.id, file.appProperties.getValue("docId"))
                restored++
            } catch (e: DriveException) {
                if (e.code == 401) throw e
                failed++
            } catch (e: Exception) {
                failed++ // corrupt, tampered, wrong key, or unreadable: skip it, keep going
            }
        }
        onProgress(todo.size, todo.size)
        return RestoreResult(restored, failed)
    }

    private suspend fun restoreOne(token: String, aead: com.google.crypto.tink.StreamingAead, fileId: String, docId: String) {
        val dir = File(context.cacheDir, SecureFileStore.BACKUP_DIR).apply { mkdirs() }
        val tmp = File(dir, "$docId.restore.tbk")
        try {
            drive.download(token, fileId, tmp)
            withContext(Dispatchers.IO) {
                // AAD = docId: a blob moved under another id fails authentication here.
                aead.newDecryptingStream(tmp.inputStream(), docId.toByteArray()).use { dec ->
                    val input = java.io.DataInputStream(dec)
                    val len = input.readInt()
                    require(len in 1..MAX_HEADER_BYTES) { "Bad header" }
                    val header = json.decodeFromString<BackupDocHeader>(String(ByteArray(len).also { input.readFully(it) }))
                    require(header.id == docId) { "Header does not match document id" }
                    require(header.mimeType == "application/pdf" || header.mimeType.startsWith("image/")) { "Unsupported type" }

                    val stored = fileStore.encrypt(docId, input, MAX_RESTORE_BYTES)
                    try {
                        docs.save(
                            Document(
                                id = docId,
                                name = header.name,
                                category = runCatching { com.mjolnir.tijori.domain.model.DocCategory.valueOf(header.category) }
                                    .getOrDefault(com.mjolnir.tijori.domain.model.DocCategory.OTHER),
                                filePath = stored.file.absolutePath,
                                mimeType = header.mimeType,
                                sizeBytes = stored.plainSizeBytes,
                                createdAt = java.time.Instant.ofEpochMilli(header.createdAt),
                                updatedAt = java.time.Instant.ofEpochMilli(header.updatedAt),
                                synced = true,
                                driveFileId = fileId,
                            ),
                        )
                    } catch (e: Exception) {
                        fileStore.delete(docId)
                        throw e
                    }
                }
            }
        } catch (e: Exception) {
            // Never leave a half-restored vault file behind if no row references it.
            if (docs.getDocument(docId) == null) fileStore.delete(docId)
            throw e
        } finally {
            tmp.delete()
        }
    }

    /** Called on sign-out: forget the key and Drive links for this device. The Drive copy stays. */
    suspend fun disconnect() {
        crypto.clearKey()
        docs.resetSyncState()
    }

    private companion object {
        const val MAX_HEADER_BYTES = 64 * 1024
        const val MAX_RESTORE_BYTES = 30L * 1024 * 1024
        const val META_NAME = "tijori-backup-meta.json"
        val JSON = "application/json".toMediaType()
        val OCTET = "application/octet-stream".toMediaType()
    }
}
