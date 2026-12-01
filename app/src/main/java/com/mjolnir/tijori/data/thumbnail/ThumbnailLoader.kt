package com.mjolnir.tijori.data.thumbnail

import android.graphics.Bitmap
import android.util.LruCache
import com.mjolnir.tijori.domain.model.Document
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
 * Gives the Home grid small previews without ever storing a plaintext one:
 *   memory cache  ->  encrypted thumbnail file  ->  generate from the encrypted document.
 * Generated on demand (so restored documents get thumbnails too) and at most 2 at a time.
 */
@Singleton
class ThumbnailLoader @Inject constructor(
    private val fileStore: SecureFileStore,
) {
    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val gate = Semaphore(2)

    suspend fun load(doc: Document): Bitmap? {
        cache.get(doc.id)?.let { return it }
        return gate.withPermit {
            cache.get(doc.id) ?: withContext(Dispatchers.IO) { loadOrCreate(doc) }?.also { cache.put(doc.id, it) }
        }
    }

    /** Called when the app locks: no decoded previews stay in memory. */
    fun clearMemory() = cache.evictAll()

    private suspend fun loadOrCreate(doc: Document): Bitmap? {
        fileStore.readThumb(doc.id)?.let { bytes ->
            decodeBitmapWithExif(bytes, THUMB_SIZE)?.let { return it }
        }
        val bmp = runCatching { generate(doc) }.getOrNull() ?: return null
        val jpeg = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
        runCatching { fileStore.writeThumb(doc.id, jpeg) }
        return bmp
    }

    private suspend fun generate(doc: Document): Bitmap? =
        if (doc.mimeType == "application/pdf") {
            // PdfRenderer needs a real file: briefly decrypt to cache, render page 1, delete at once.
            val file = fileStore.decryptToTemp(doc.id, SecureFileStore.VIEWER_DIR, "thumb.pdf")
            try {
                val renderer = PdfPageRenderer(file)
                try { renderer.render(0, THUMB_SIZE) } finally { renderer.close() }
            } finally {
                file.parentFile?.deleteRecursively()
            }
        } else {
            decodeBitmapWithExif(fileStore.readAll(doc.id), THUMB_SIZE)
        }

    private companion object {
        const val THUMB_SIZE = 384
    }
}
