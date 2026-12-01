package com.mjolnir.tijori.security

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Result of storing a file: where the ciphertext lives, and how big the original was. */
data class StoredFile(val file: File, val plainSizeBytes: Long)

/**
 * Encrypts/decrypts document files on disk. Everything streams, so a 50 MB PDF never has
 * to sit in memory.
 *
 * The document id is used as AEAD "associated data": the ciphertext is cryptographically
 * bound to that id. Renaming/copying an encrypted file onto another document's record
 * makes decryption fail instead of silently showing the wrong document.
 */
@Singleton
class SecureFileStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keystore: KeystoreHelper,
) {
    private val vaultDir: File
        get() = File(context.filesDir, "vault").apply { mkdirs() }

    fun fileFor(docId: String): File = File(vaultDir, "$docId.enc")

    /** Reads [source] fully, writes encrypted bytes to vault/<docId>.enc. */
    suspend fun encrypt(docId: String, source: InputStream, maxBytes: Long = Long.MAX_VALUE): StoredFile =
        withContext(Dispatchers.IO) {
            val target = fileFor(docId)
            val tmp = File(vaultDir, "$docId.enc.tmp")
            try {
                var plainSize = 0L
                keystore.streamingAead
                    .newEncryptingStream(tmp.outputStream(), docId.toByteArray())
                    .use { out: OutputStream ->
                        val buf = ByteArray(BUFFER)
                        while (true) {
                            val n = source.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            plainSize += n
                            if (plainSize > maxBytes) throw IOException("File exceeds size limit")
                        }
                    }
                // Atomic publish: a crash mid-write never leaves a half-written .enc file.
                if (!tmp.renameTo(target)) error("Could not move encrypted file into place")
                StoredFile(target, plainSize)
            } finally {
                tmp.delete() // no-op after a successful rename
            }
        }

    /**
     * Returns a decrypting stream. Caller must close it. Reading throws IOException if
     * the file was tampered with, truncated, or belongs to a different docId.
     */
    fun openDecrypted(docId: String, file: File = fileFor(docId)): InputStream =
        keystore.streamingAead.newDecryptingStream(file.inputStream(), docId.toByteArray())

    suspend fun readAll(docId: String, file: File = fileFor(docId)): ByteArray =
        withContext(Dispatchers.IO) { openDecrypted(docId, file).use { it.readBytes() } }

    /**
     * Writes a DECRYPTED copy to cache/<subDir>/<random>/<fileName>. This is a deliberate,
     * temporary weakening of protection (PdfRenderer needs a seekable file; sharing needs a
     * real file). Callers must delete it; [clearTempFiles] sweeps leftovers on app start.
     */
    suspend fun decryptToTemp(docId: String, subDir: String, fileName: String): File =
        withContext(Dispatchers.IO) {
            val dir = File(File(context.cacheDir, subDir), UUID.randomUUID().toString()).apply { mkdirs() }
            val out = File(dir, fileName)
            try {
                openDecrypted(docId).use { input -> out.outputStream().use { input.copyTo(it) } }
            } catch (e: Exception) {
                dir.deleteRecursively()
                throw e
            }
            out
        }

    /** Removes every decrypted temp copy (viewer + share). Called at app start. */
    fun clearTempFiles() {
        File(context.cacheDir, VIEWER_DIR).deleteRecursively()
        File(context.cacheDir, SHARE_DIR).deleteRecursively()
        // A background upload/restore may be mid-flight: only remove stale leftovers (> 1 hour old).
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000
        File(context.cacheDir, BACKUP_DIR).listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    }

    /** Thumbnails are encrypted too (a preview of a passport is still a passport). */
    private fun thumbFile(docId: String) = File(vaultDir, "$docId.thumb")

    suspend fun writeThumb(docId: String, jpeg: ByteArray) = withContext(Dispatchers.IO) {
        val tmp = File(vaultDir, "$docId.thumb.tmp")
        try {
            keystore.streamingAead.newEncryptingStream(tmp.outputStream(), "thumb:$docId".toByteArray())
                .use { it.write(jpeg) }
            tmp.renameTo(thumbFile(docId))
        } finally {
            tmp.delete()
        }
        Unit
    }

    /** Null if there is no thumbnail yet or it can't be read (it will simply be regenerated). */
    suspend fun readThumb(docId: String): ByteArray? = withContext(Dispatchers.IO) {
        val f = thumbFile(docId)
        if (!f.exists()) return@withContext null
        try {
            keystore.streamingAead.newDecryptingStream(f.inputStream(), "thumb:$docId".toByteArray())
                .use { it.readBytes() }
        } catch (e: Exception) {
            f.delete()
            null
        }
    }

    suspend fun delete(docId: String) = withContext(Dispatchers.IO) {
        fileFor(docId).delete()
        thumbFile(docId).delete()
        Unit
    }

    companion object {
        const val VIEWER_DIR = "viewer"
        const val SHARE_DIR = "share"
        const val BACKUP_DIR = "backup"
        private const val BUFFER = 8 * 1024
    }
}
