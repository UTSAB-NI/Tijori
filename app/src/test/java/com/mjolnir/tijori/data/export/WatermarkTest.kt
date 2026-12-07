package com.mjolnir.tijori.data.export

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class WatermarkTest {
    private val day = LocalDate.of(2026, 12, 3)

    @Test fun labelCombinesPurposeAndDate() {
        assertEquals("For Bank X, loan · 2026-12-03", Watermark.label("  For Bank X,   loan ", day))
    }

    @Test fun blankPurposeGetsAGenericLabel() {
        assertEquals("Shared copy · 2026-12-03", Watermark.label("   ", day))
    }

    @Test fun purposeIsCapped() {
        val label = Watermark.label("x".repeat(500), day)
        assertEquals(Watermark.MAX_TEXT + " · 2026-12-03".length, label.length)
    }

    @Test fun tilesCoverTheWholeDiagonal() {
        val tiles = Watermark.tilePositions(595, 842, textWidth = 220f, textSize = 24f)
        val half = hypot(595f, 842f) / 2f
        assertTrue(tiles.minOf { it.y } <= -half + 1f)
        assertTrue(tiles.maxOf { it.y } >= half - 24f * 4.2f)
        assertTrue(tiles.minOf { it.x } <= -half)
        assertTrue(tiles.maxOf { it.x } >= half)
    }

    @Test fun rowsAreOffsetByHalfATile() {
        val tiles = Watermark.tilePositions(200, 200, textWidth = 100f, textSize = 10f)
        val firstRow = tiles.filter { it.y == tiles.minOf { t -> t.y } }.minOf { it.x }
        val secondY = tiles.map { it.y }.distinct().sorted()[1]
        val secondRow = tiles.filter { it.y == secondY }.minOf { it.x }
        assertEquals(135f / 2f, secondRow - firstRow, 0.01f)
    }
}
