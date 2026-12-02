package com.mjolnir.tijori.ui.detail

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * Thin wrapper over PdfRenderer. PdfRenderer allows only ONE open page at a time and isn't
 * thread-safe, so every call is serialized with a lock.
 */
class PdfPageRenderer(file: File) {
    private val lock = Any()
    private var closed = false
    private val renderer = PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))

    val pageCount: Int = renderer.pageCount

    /**
     * Width / height of every page in one pass, so the UI can reserve the right space before
     * rendering. Opens each page, so call it off the main thread, once, and keep the result.
     */
    fun aspectRatios(): List<Float> = synchronized(lock) {
        if (closed) return List(pageCount) { 1f }
        List(pageCount) { index ->
            renderer.openPage(index).use { it.width.toFloat() / it.height }
        }
    }

    fun render(index: Int, widthPx: Int): Bitmap? = synchronized(lock) {
        if (closed) return null
        renderer.openPage(index).use { page ->
            val height = (widthPx * page.height.toFloat() / page.width).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE) // PDFs have a transparent background by default
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        }
    }

    fun close() = synchronized(lock) {
        if (!closed) {
            closed = true
            renderer.close()
        }
    }
}
