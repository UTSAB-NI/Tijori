package com.mjolnir.tijori.data.export

/** A rectangle in PDF points, kept free of android.graphics so it is unit-testable on the JVM. */
data class FitRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** How many pages an export produces and whether the page cap cut it short. */
data class PageBudget(val pages: Int, val truncated: Boolean)

/** Pixel size of a rasterized source page. */
data class RenderSize(val width: Int, val height: Int)

/** Pure page-layout math for the PDF export. */
object PdfLayout {
    const val PAGE_WIDTH = 595
    const val PAGE_HEIGHT = 842
    const val MARGIN = 24f
    const val MAX_PAGES = 40

    /**
     * Total raster pixels the export may hold. PdfDocument keeps every finished page's bitmap
     * until writeTo, so this bounds peak memory (about 4 bytes per pixel).
     */
    const val MAX_TOTAL_PIXELS = 40_000_000L

    /**
     * Raster size for a [srcW] x [srcH] source page: [width] wide, unless that makes it taller than
     * [maxHeight], in which case the width shrinks proportionally so the aspect ratio is kept.
     */
    fun renderSize(srcW: Int, srcH: Int, width: Int, maxHeight: Int): RenderSize {
        require(srcW > 0 && srcH > 0 && width > 0 && maxHeight > 0) { "Sizes must be positive" }
        val height = width.toLong() * srcH / srcW
        if (height <= maxHeight) return RenderSize(width, height.toInt().coerceAtLeast(1))
        val w = (maxHeight.toLong() * srcW / srcH).toInt().coerceAtLeast(1)
        return RenderSize(w, maxHeight)
    }

    /** True when adding a [width] x [height] raster keeps the running total within [maxPixels]. */
    fun fitsPixelBudget(usedPixels: Long, width: Int, height: Int, maxPixels: Long = MAX_TOTAL_PIXELS): Boolean =
        usedPixels + width.toLong().coerceAtLeast(0) * height.toLong().coerceAtLeast(0) <= maxPixels

    /**
     * Fits a [srcW] x [srcH] source into the printable area (page minus [margin] on every side),
     * preserving aspect ratio and centering it. Never upscales: a source smaller than the
     * printable area keeps its size (1 source px = 1 pt) and is centered.
     */
    fun fitRect(srcW: Int, srcH: Int, pageW: Int, pageH: Int, margin: Float): FitRect {
        require(srcW > 0 && srcH > 0) { "Source size must be positive" }
        require(pageW > 0 && pageH > 0) { "Page size must be positive" }
        require(margin >= 0f) { "Margin must not be negative" }
        val printW = pageW - 2 * margin
        val printH = pageH - 2 * margin
        require(printW > 0f && printH > 0f) { "Margin leaves no printable area" }
        val scale = minOf(printW / srcW, printH / srcH, 1f)
        val w = srcW * scale
        val h = srcH * scale
        val left = margin + (printW - w) / 2f
        val top = margin + (printH - h) / 2f
        return FitRect(left, top, left + w, top + h)
    }

    /**
     * [pagesPerFile] holds the page count of each file in order (1 for an image). The total is
     * capped at [maxPages]; [PageBudget.truncated] says whether pages were dropped.
     */
    fun pageCountFor(pagesPerFile: List<Int>, maxPages: Int = MAX_PAGES): PageBudget {
        val total = pagesPerFile.sumOf { it.coerceAtLeast(0).toLong() }
        return PageBudget(minOf(total, maxPages.toLong()).toInt(), total > maxPages)
    }
}
