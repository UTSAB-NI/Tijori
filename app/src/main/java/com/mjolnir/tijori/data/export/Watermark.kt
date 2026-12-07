package com.mjolnir.tijori.data.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.time.LocalDate
import kotlin.math.hypot

/** A tile position in the rotated watermark grid, relative to the page centre. */
data class TilePos(val x: Float, val y: Float)

/** The diagonal "who is this copy for" text laid over shared copies. */
object Watermark {
    const val MAX_TEXT = 80
    private const val ANGLE_DEGREES = -30f

    /** "For Bank X, loan · 2026-12-03", or a generic label when [purpose] is blank. */
    fun label(purpose: String, date: LocalDate): String {
        val clean = purpose.trim().replace(Regex("\\s+"), " ").take(MAX_TEXT)
        return if (clean.isEmpty()) "Shared copy · $date" else "$clean · $date"
    }

    /**
     * Tile centres covering a [width] x [height] page once the grid is rotated about the page centre:
     * the grid spans the page diagonal, so no corner stays bare. Rows are offset by half a tile.
     */
    fun tilePositions(width: Int, height: Int, textWidth: Float, textSize: Float): List<TilePos> {
        require(width > 0 && height > 0 && textWidth > 0f && textSize > 0f) { "Sizes must be positive" }
        val stepX = textWidth * 1.35f
        val stepY = textSize * 4.2f
        val half = hypot(width.toFloat(), height.toFloat()) / 2f
        val out = ArrayList<TilePos>()
        var row = 0
        var y = -half
        while (y <= half) {
            val offset = if (row % 2 == 0) 0f else stepX / 2f
            var x = -half - stepX + offset
            while (x <= half + stepX) {
                out += TilePos(x, y)
                x += stepX
            }
            y += stepY
            row++
        }
        return out
    }

    /** Draws [label] over the whole [width] x [height] canvas: grey fill with a thin light edge, readable on any page. */
    fun draw(canvas: Canvas, width: Int, height: Int, label: String) {
        val textSize = (minOf(width, height) * 0.04f).coerceAtLeast(10f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 70, 70, 70)
            this.textSize = textSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val edge = Paint(fill).apply {
            style = Paint.Style.STROKE
            strokeWidth = textSize * 0.08f
            color = Color.argb(70, 255, 255, 255)
        }
        val tiles = tilePositions(width, height, fill.measureText(label), textSize)
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.rotate(ANGLE_DEGREES)
        tiles.forEach { t ->
            canvas.drawText(label, t.x, t.y, edge)
            canvas.drawText(label, t.x, t.y, fill)
        }
        canvas.restore()
    }
}
