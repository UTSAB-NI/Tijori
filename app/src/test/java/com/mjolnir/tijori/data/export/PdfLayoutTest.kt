package com.mjolnir.tijori.data.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfLayoutTest {
    private fun fit(w: Int, h: Int) = PdfLayout.fitRect(w, h, 595, 842, 24f)

    // Printable area is 547 x 794, origin (24, 24).

    @Test fun tallImageIsHeightLimitedAndCentered() {
        val r = fit(1000, 2000)
        assertEquals(397f, r.width, 0.01f)
        assertEquals(794f, r.height, 0.01f)
        assertEquals(99f, r.left, 0.01f)
        assertEquals(24f, r.top, 0.01f)
        assertEquals(496f, r.right, 0.01f)
        assertEquals(818f, r.bottom, 0.01f)
    }

    @Test fun wideImageIsWidthLimited() {
        val r = fit(4000, 1000)
        assertEquals(547f, r.width, 0.01f)
        assertEquals(136.75f, r.height, 0.01f)
        assertEquals(24f, r.left, 0.01f)
        assertEquals(352.625f, r.top, 0.01f)
    }

    @Test fun smallImageIsNotUpscaled() {
        val r = fit(100, 100)
        assertEquals(100f, r.width, 0.01f)
        assertEquals(100f, r.height, 0.01f)
        assertEquals(247.5f, r.left, 0.01f)
        assertEquals(371f, r.top, 0.01f)
    }

    @Test fun invalidSizesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { fit(0, 100) }
        assertThrows(IllegalArgumentException::class.java) { fit(100, -1) }
        assertThrows(IllegalArgumentException::class.java) { PdfLayout.fitRect(10, 10, 0, 842, 24f) }
        assertThrows(IllegalArgumentException::class.java) { PdfLayout.fitRect(10, 10, 595, 842, 500f) }
    }

    @Test fun pageCountBelowCapIsNotTruncated() {
        assertEquals(PageBudget(5, false), PdfLayout.pageCountFor(listOf(1, 1, 3)))
        assertEquals(PageBudget(40, false), PdfLayout.pageCountFor(listOf(40)))
    }

    @Test fun pageCountCapsAt40AndReportsTruncation() {
        val b = PdfLayout.pageCountFor(listOf(30, 1, 20))
        assertEquals(40, b.pages)
        assertTrue(b.truncated)
        assertFalse(PdfLayout.pageCountFor(emptyList()).truncated)
    }
}

class PdfPixelBudgetTest {
    @Test fun withinBudgetIsAccepted() {
        assertTrue(PdfLayout.fitsPixelBudget(0, 1000, 1000, 2_000_000L))
        assertTrue(PdfLayout.fitsPixelBudget(1_000_000L, 1000, 1000, 2_000_000L)) // exactly at the limit
    }

    @Test fun overBudgetIsRejected() {
        assertFalse(PdfLayout.fitsPixelBudget(1_000_001L, 1000, 1000, 2_000_000L))
    }

    @Test fun noIntOverflowOnLargeRasters() {
        assertFalse(PdfLayout.fitsPixelBudget(0, 100_000, 100_000))
    }

    @Test fun defaultBudgetHoldsAbout18FullRenderedPages() {
        val perPage = 1240L * 1754L
        assertTrue(PdfLayout.fitsPixelBudget(perPage * 17, 1240, 1754))
        assertFalse(PdfLayout.fitsPixelBudget(perPage * 18, 1240, 1754))
    }
}

class PdfRenderSizeTest {
    @Test fun a4PageKeepsFullWidth() {
        assertEquals(RenderSize(1240, 1754), PdfLayout.renderSize(595, 842, 1240, 2480))
    }

    @Test fun veryTallPageShrinksWidthToKeepAspect() {
        val s = PdfLayout.renderSize(500, 2000, 1240, 2480) // 1:4, would need 4960 high
        assertEquals(RenderSize(620, 2480), s)
    }

    @Test fun degenerateSizesStayAtLeastOnePixel() {
        assertEquals(RenderSize(1240, 1), PdfLayout.renderSize(100000, 1, 1240, 2480))
        assertEquals(RenderSize(1, 2480), PdfLayout.renderSize(1, 100000, 1240, 2480))
    }
}
