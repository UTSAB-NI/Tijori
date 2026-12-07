package com.mjolnir.tijori.data.ocr

import android.content.Context
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.mjolnir.tijori.security.SecureFileStore
import com.mjolnir.tijori.ui.detail.PdfPageRenderer
import com.mjolnir.tijori.util.decodeBitmapWithExif
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Reads the text of a stored file on the phone (ML Kit, Latin script, bundled model: no network, nothing leaves
 * the device). The text is returned to the caller and never stored or logged. Images are decoded in memory;
 * PDFs are rendered page by page from a briefly decrypted temp copy that is deleted at once. One file at a time.
 */
@Singleton
class OcrEngine @Inject constructor(
    @Suppress("unused") @ApplicationContext private val context: Context,
    private val fileStore: SecureFileStore,
) {
    private val latin by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val devanagari by lazy { TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()) }
    private val gate = Semaphore(1)

    /** The recognised text of [fileId], or "" when it cannot be read. */
    suspend fun readText(fileId: String, mimeType: String): String = gate.withPermit {
        withContext(Dispatchers.IO) {
            try {
                if (mimeType == PDF_MIME) readPdf(fileId) else readImage(fileId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ""
            }
        }
    }

    private suspend fun readImage(fileId: String): String {
        val bitmap = decodeBitmapWithExif(fileStore.readAll(fileId), IMAGE_SIDE) ?: return ""
        return try { recognize(bitmap) } finally { bitmap.recycle() }
    }

    private suspend fun readPdf(fileId: String): String {
        val temp = fileStore.decryptToTemp(fileId, SecureFileStore.VIEWER_DIR, "ocr.pdf")
        try {
            val renderer = PdfPageRenderer(temp)
            try {
                val pages = minOf(renderer.pageCount, MAX_PDF_PAGES)
                return buildString {
                    for (i in 0 until pages) {
                        val bmp = renderer.render(i, PDF_WIDTH) ?: continue
                        try { append(recognize(bmp)).append('\n') } finally { bmp.recycle() }
                    }
                }
            } finally {
                renderer.close()
            }
        } finally {
            temp.parentFile?.deleteRecursively()
        }
    }

    /** Latin first, then Devanagari (Nepali, Hindi): a Nepali certificate mixes both, and each model skips the other script. */
    private suspend fun recognize(bitmap: Bitmap): String {
        val a = run(latin, bitmap)
        val b = run(devanagari, bitmap)
        return if (b.isBlank()) a else "$a\n$b"
    }

    private suspend fun run(recognizer: com.google.mlkit.vision.text.TextRecognizer, bitmap: Bitmap): String =
        suspendCancellableCoroutine { cont ->
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { if (cont.isActive) cont.resume(it.text) }
                .addOnFailureListener { if (cont.isActive) cont.resume("") }
        }

    private companion object {
        const val PDF_MIME = "application/pdf"
        const val IMAGE_SIDE = 2400
        const val PDF_WIDTH = 1600
        const val MAX_PDF_PAGES = 3
    }
}
