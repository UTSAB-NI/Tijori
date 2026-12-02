package com.mjolnir.tijori.ui.entries.editor

import kotlin.math.abs
import kotlin.math.max


/** A crop box as fractions (0..1) of the displayed (already rotated) image. */
data class CropRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    companion object {
        val Full = CropRect(0f, 0f, 1f, 1f)
    }
}

enum class CropHandle { None, TopLeft, TopRight, BottomLeft, BottomRight, Move }

/** Pixel rectangle of the cropped area inside a source image. */
data class PixelRect(val left: Int, val top: Int, val width: Int, val height: Int)

/** Pure geometry of the page editor: hit-testing and dragging the crop box, and mapping it to pixels. */
object PageEditMath {
    /** Smallest crop box side, as a fraction of the image. */
    const val MIN_SIDE = 0.12f

    /** [turns] clockwise quarter turns, normalised to 0..3 (negative turns rotate counter-clockwise). */
    fun normalizeTurns(turns: Int): Int = ((turns % 4) + 4) % 4

    /** Size of a [width] x [height] image after [turns] quarter turns. */
    fun rotatedSize(width: Int, height: Int, turns: Int): Pair<Int, Int> =
        if (normalizeTurns(turns) % 2 == 0) width to height else height to width

    /**
     * Which part of [crop] a touch at ([x], [y]) (pixels within a [viewW] x [viewH] image view) grabs: a corner
     * within [radiusPx], else the inside (move), else nothing.
     */
    fun hitTest(crop: CropRect, x: Float, y: Float, viewW: Float, viewH: Float, radiusPx: Float): CropHandle {
        fun near(cx: Float, cy: Float) = abs(x - cx * viewW) <= radiusPx && abs(y - cy * viewH) <= radiusPx
        return when {
            near(crop.left, crop.top) -> CropHandle.TopLeft
            near(crop.right, crop.top) -> CropHandle.TopRight
            near(crop.left, crop.bottom) -> CropHandle.BottomLeft
            near(crop.right, crop.bottom) -> CropHandle.BottomRight
            x >= crop.left * viewW && x <= crop.right * viewW && y >= crop.top * viewH && y <= crop.bottom * viewH -> CropHandle.Move
            else -> CropHandle.None
        }
    }

    /** The crop after dragging [handle] by ([dx], [dy]) as fractions of the image; always inside 0..1 and at least [MIN_SIDE] wide and high. */
    fun drag(crop: CropRect, handle: CropHandle, dx: Float, dy: Float): CropRect = when (handle) {
        CropHandle.None -> crop
        CropHandle.Move -> {
            val nx = (crop.left + dx).coerceIn(0f, 1f - crop.width)
            val ny = (crop.top + dy).coerceIn(0f, 1f - crop.height)
            CropRect(nx, ny, nx + crop.width, ny + crop.height)
        }
        else -> {
            var l = crop.left
            var t = crop.top
            var r = crop.right
            var b = crop.bottom
            if (handle == CropHandle.TopLeft || handle == CropHandle.BottomLeft) l = (l + dx).coerceIn(0f, r - MIN_SIDE)
            if (handle == CropHandle.TopRight || handle == CropHandle.BottomRight) r = (r + dx).coerceIn(l + MIN_SIDE, 1f)
            if (handle == CropHandle.TopLeft || handle == CropHandle.TopRight) t = (t + dy).coerceIn(0f, b - MIN_SIDE)
            if (handle == CropHandle.BottomLeft || handle == CropHandle.BottomRight) b = (b + dy).coerceIn(t + MIN_SIDE, 1f)
            CropRect(l, t, r, b)
        }
    }

    /** The crop box in pixels of a [width] x [height] image, at least 1 x 1 and inside the image. */
    fun toPixels(crop: CropRect, width: Int, height: Int): PixelRect {
        val l = (crop.left * width).toInt().coerceIn(0, width - 1)
        val t = (crop.top * height).toInt().coerceIn(0, height - 1)
        val r = (crop.right * width).toInt().coerceIn(l + 1, width)
        val b = (crop.bottom * height).toInt().coerceIn(t + 1, height)
        return PixelRect(l, t, r - l, b - t)
    }

    /** True when the edit changes nothing (no rotation, crop covers everything). */
    fun isIdentity(turns: Int, crop: CropRect): Boolean =
        normalizeTurns(turns) == 0 && crop.left <= 0f && crop.top <= 0f && crop.right >= 1f && crop.bottom >= 1f

    /** Longest side of a [width] x [height] image scaled down to fit [maxSide]; never scales up. */
    fun fitSide(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
        val longest = max(width, height)
        if (longest <= maxSide) return width to height
        val f = maxSide.toFloat() / longest
        return max(1, (width * f).toInt()) to max(1, (height * f).toInt())
    }

}
