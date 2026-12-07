package com.mjolnir.tijori.data.vault.thumbnail

import android.graphics.Bitmap
import android.util.LruCache
import com.mjolnir.tijori.domain.model.EntryFile
import com.mjolnir.tijori.security.SecureFileStore
import com.mjolnir.tijori.ui.detail.PdfPageRenderer
import com.mjolnir.tijori.util.decodeBitmapWithExif
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Small previews keyed by FILE id, never stored in plaintext:
 *   memory cache  ->  encrypted thumbnail file  ->  generate from the encrypted file.
 * Generated on demand and at most 2 at a time.
 */
@Singleton
class EntryThumbnailLoader @Inject constructor(
    private val fileStore: SecureFileStore,
) {
    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val gate = Semaphore(2)

    suspend fun load(file: EntryFile): Bitmap? = loadCover(file.id, file.mimeType)

    /** Thumbnail for an entry's cover (its first file); null id means the entry has no file. */
    suspend fun loadCover(coverFileId: String?, mimeType: String): Bitmap? {
        if (coverFileId == null) return null
        cache.get(coverFileId)?.let { return it }
        return gate.withPermit {
            cache.get(coverFileId)
                ?: withContext(Dispatchers.IO) { loadOrCreate(coverFileId, mimeType) }
                    ?.also { cache.put(coverFileId, it) }
        }
    }

    // Sharper previews for the big gallery sizes: memory only (never written to disk), at most a few kept.
    private val largeCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /**
     * Preview of an entry's cover at about [size] px (longest side for images, width for PDF pages). Sizes up to
     * the stored thumbnail use the normal encrypted thumbnail; larger ones are decoded from the file each time
     * they miss the memory cache.
     */
    suspend fun loadCover(coverFileId: String?, mimeType: String, size: Int): Bitmap? {
        if (coverFileId == null) return null
        if (size <= THUMB_SIZE) return loadCover(coverFileId, mimeType)
        val key = "$coverFileId@$size"
        largeCache.get(key)?.let { return it }
        return gate.withPermit {
            largeCache.get(key)
                ?: withContext(Dispatchers.IO) { runCatching { decodeSized(coverFileId, mimeType, size) }.getOrNull() }
                    ?.also { largeCache.put(key, it) }
        }
    }

    private suspend fun decodeSized(fileId: String, mimeType: String, size: Int): Bitmap? =
        if (mimeType == "application/pdf") {
            val file = fileStore.decryptToTemp(fileId, SecureFileStore.VIEWER_DIR, "thumb.pdf")
            try {
                val renderer = PdfPageRenderer(file)
                try { renderer.render(0, size) } finally { renderer.close() }
            } finally {
                file.parentFile?.deleteRecursively()
            }
        } else {
            decodeBitmapWithExif(fileStore.readAll(fileId), size)
        }

    /** Called when the app locks: no decoded previews stay in memory. */
    fun clearMemory() {
        cache.evictAll()
        largeCache.evictAll()
    }

    private suspend fun loadOrCreate(fileId: String, mimeType: String): Bitmap? {
        fileStore.readThumb(fileId)?.let { bytes ->
            decodeBitmapWithExif(bytes, THUMB_SIZE)?.let { return it }
        }
        val bmp = runCatching { generate(fileId, mimeType) }.getOrNull() ?: return null
        val jpeg = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
        runCatching { fileStore.writeThumb(fileId, jpeg) }
        return bmp
    }

    private suspend fun generate(fileId: String, mimeType: String): Bitmap? =
        if (mimeType == "application/pdf") {
            // PdfRenderer needs a real file: briefly decrypt to cache, render page 1, delete at once.
            val file = fileStore.decryptToTemp(fileId, SecureFileStore.VIEWER_DIR, "thumb.pdf")
            try {
                val renderer = PdfPageRenderer(file)
                try { renderer.render(0, THUMB_SIZE) } finally { renderer.close() }
            } finally {
                file.parentFile?.deleteRecursively()
            }
        } else {
            decodeBitmapWithExif(fileStore.readAll(fileId), THUMB_SIZE)
        }

    private companion object {
        const val THUMB_SIZE = 384
    }
}
