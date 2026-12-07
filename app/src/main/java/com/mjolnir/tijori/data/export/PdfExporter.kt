package com.mjolnir.tijori.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.mjolnir.tijori.domain.model.EntryFile
import com.mjolnir.tijori.security.SecureFileStore
import com.mjolnir.tijori.util.decodeBitmapWithExif
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** The exported PDF (an unencrypted copy under cache/share) and whether the page cap cut it short. */
data class PdfExportResult(val file: File, val truncated: Boolean, val pages: Int)

/**
 * Renders an entry's files into one A4 PDF, optionally watermarked on every page. Images are fitted to pages, PDF files are
 * rasterized page by page (their text becomes raster). PdfDocument retains each finished page's
 * bitmap until writeTo, so the export is bounded by [PdfLayout.MAX_PAGES] and a total pixel budget
 * ([PdfLayout.MAX_TOTAL_PIXELS]); hitting either sets truncated. Every decrypted temp copy is
 * deleted before returning.
 */
@Singleton
class PdfExporter @Inject constructor(
    private val fileStore: SecureFileStore,
    @ApplicationContext private val context: Context,
) {
    suspend fun export(entryTitle: String, files: List<EntryFile>, watermark: String? = null): PdfExportResult =
        withContext(Dispatchers.IO) {
            val safeName = entryTitle.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifBlank { "entry" }
            val outDir = File(File(context.cacheDir, SecureFileStore.SHARE_DIR), UUID.randomUUID().toString())
                .apply { mkdirs() }
            val out = File(outDir, "$safeName.pdf")
            var success = false
            val doc = PdfDocument()
            try {
                val state = ExportState(doc, watermark)
                for (file in files) {
                    if (state.truncated) break
                    when {
                        file.mimeType == PDF_MIME -> addPdfFile(file, state)
                        file.mimeType.startsWith("image/") -> addImageFile(file, state)
                    }
                }
                if (state.pages == 0) throw IOException("Nothing to export")
                out.outputStream().use { doc.writeTo(it) }
                success = true
                PdfExportResult(out, state.truncated, state.pages)
            } finally {
                doc.close()
                if (!success) outDir.deleteRecursively()
            }
        }

    private class ExportState(val doc: PdfDocument, val watermark: String?) {
        var pages = 0
        var truncated = false
        var pixels = 0L
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        /** Reserves the next page, or flags truncation when the cap is reached. */
        fun hasRoom(): Boolean {
            if (pages >= PdfLayout.MAX_PAGES) truncated = true
            return !truncated
        }
    }

    private suspend fun addImageFile(file: EntryFile, state: ExportState) {
        if (!state.hasRoom()) return
        coroutineContext.ensureActive()
        val bytes = fileStore.readAll(file.id)
        val bitmap = decodeBitmapWithExif(bytes, IMAGE_MAX_SIDE) ?: throw IOException("Unsupported image")
        try {
            drawPage(state, bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun addPdfFile(file: EntryFile, state: ExportState) {
        val temp = fileStore.decryptToTemp(file.id, SecureFileStore.VIEWER_DIR, "export.pdf")
        try {
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (index in 0 until renderer.pageCount) {
                        if (!state.hasRoom()) return
                        coroutineContext.ensureActive()
                        val bitmap = renderPage(renderer, index)
                        try {
                            drawPage(state, bitmap)
                        } finally {
                            bitmap.recycle()
                        }
                        if (state.truncated) return
                    }
                }
            }
        } finally {
            temp.parentFile?.deleteRecursively()
        }
    }

    private fun renderPage(renderer: PdfRenderer, index: Int): Bitmap =
        renderer.openPage(index).use { page ->
            val size = PdfLayout.renderSize(page.width, page.height, PDF_RENDER_WIDTH, PDF_RENDER_MAX_HEIGHT)
            val bmp = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE) // PDF pages are transparent by default
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
            bmp
        }

    private fun drawPage(state: ExportState, bitmap: Bitmap) {
        if (!PdfLayout.fitsPixelBudget(state.pixels, bitmap.width, bitmap.height)) {
            state.truncated = true
            return
        }
        state.pixels += bitmap.width.toLong() * bitmap.height
        val info = PdfDocument.PageInfo.Builder(PdfLayout.PAGE_WIDTH, PdfLayout.PAGE_HEIGHT, state.pages + 1).create()
        val page = state.doc.startPage(info)
        try {
            val r = PdfLayout.fitRect(bitmap.width, bitmap.height, PdfLayout.PAGE_WIDTH, PdfLayout.PAGE_HEIGHT, PdfLayout.MARGIN)
            val canvas: Canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(bitmap, null, RectF(r.left, r.top, r.right, r.bottom), state.paint)
            state.watermark?.let { Watermark.draw(canvas, PdfLayout.PAGE_WIDTH, PdfLayout.PAGE_HEIGHT, it) }
        } finally {
            state.doc.finishPage(page)
        }
        state.pages++
    }

    private companion object {
        const val PDF_MIME = "application/pdf"
        const val IMAGE_MAX_SIDE = 1654 // ~200 dpi on A4
        const val PDF_RENDER_WIDTH = 1240
        const val PDF_RENDER_MAX_HEIGHT = 2 * 1240
    }
}
