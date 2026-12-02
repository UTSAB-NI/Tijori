package com.mjolnir.tijori.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.mjolnir.tijori.domain.model.EntryFile
import com.mjolnir.tijori.security.SecureFileStore
import com.mjolnir.tijori.util.decodeBitmapWithExif
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Makes the shared copy of one image: decoded, watermarked, and re-encoded as a fresh JPEG, so the file
 * carries no EXIF (location, camera, dates) and the watermark is part of the pixels. The copy lives under
 * cache/share, which is wiped on every app start and when the screen is left.
 */
@Singleton
class ShareCopyMaker @Inject constructor(
    private val fileStore: SecureFileStore,
    @ApplicationContext private val context: Context,
) {
    suspend fun watermarkedImage(file: EntryFile, baseName: String, label: String): File =
        withContext(Dispatchers.IO) {
            val bytes = fileStore.readAll(file.id)
            val source = decodeBitmapWithExif(bytes, MAX_SIDE) ?: throw IOException("Unsupported image")
            val outDir = File(File(context.cacheDir, SecureFileStore.SHARE_DIR), UUID.randomUUID().toString())
                .apply { mkdirs() }
            val out = File(outDir, "$baseName.jpg")
            var ok = false
            try {
                val canvasBitmap = source.copy(Bitmap.Config.ARGB_8888, true) ?: throw IOException("Out of memory")
                try {
                    Watermark.draw(Canvas(canvasBitmap), canvasBitmap.width, canvasBitmap.height, label)
                    out.outputStream().use { canvasBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
                } finally {
                    canvasBitmap.recycle()
                }
                ok = true
                out
            } finally {
                source.recycle()
                if (!ok) outDir.deleteRecursively()
            }
        }

    private companion object {
        const val MAX_SIDE = 2400
        const val JPEG_QUALITY = 88
    }
}
