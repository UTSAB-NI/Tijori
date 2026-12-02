package com.mjolnir.tijori.ui.entries.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageEditMathTest {
    private val full = CropRect.Full

    @Test fun turnsNormaliseBothWays() {
        assertEquals(3, PageEditMath.normalizeTurns(-1))
        assertEquals(1, PageEditMath.normalizeTurns(5))
        assertEquals(0, PageEditMath.normalizeTurns(4))
    }

    @Test fun quarterTurnsSwapSides() {
        assertEquals(300 to 400, PageEditMath.rotatedSize(300, 400, 0))
        assertEquals(400 to 300, PageEditMath.rotatedSize(300, 400, 1))
        assertEquals(300 to 400, PageEditMath.rotatedSize(300, 400, 2))
        assertEquals(400 to 300, PageEditMath.rotatedSize(300, 400, 3))
    }

    @Test fun hitTestFindsCornersThenInsideThenNothing() {
        val crop = CropRect(0.2f, 0.2f, 0.8f, 0.8f)
        assertEquals(CropHandle.TopLeft, PageEditMath.hitTest(crop, 200f, 200f, 1000f, 1000f, 30f))
        assertEquals(CropHandle.BottomRight, PageEditMath.hitTest(crop, 790f, 810f, 1000f, 1000f, 30f))
        assertEquals(CropHandle.Move, PageEditMath.hitTest(crop, 500f, 500f, 1000f, 1000f, 30f))
        assertEquals(CropHandle.None, PageEditMath.hitTest(crop, 50f, 50f, 1000f, 1000f, 30f))
    }

    @Test fun cornerDragResizesAndStaysInside() {
        val c = PageEditMath.drag(full, CropHandle.TopLeft, 0.3f, 0.2f)
        assertEquals(CropRect(0.3f, 0.2f, 1f, 1f), c)
        val over = PageEditMath.drag(full, CropHandle.TopLeft, 5f, 5f)
        assertEquals(1f - PageEditMath.MIN_SIDE, over.left, 1e-6f)
        assertEquals(1f - PageEditMath.MIN_SIDE, over.top, 1e-6f)
        val out = PageEditMath.drag(CropRect(0.1f, 0.1f, 0.9f, 0.9f), CropHandle.BottomRight, 5f, 5f)
        assertEquals(1f, out.right, 1e-6f)
        assertEquals(1f, out.bottom, 1e-6f)
    }

    @Test fun moveKeepsSizeAndStopsAtEdges() {
        val crop = CropRect(0.1f, 0.1f, 0.5f, 0.6f)
        val moved = PageEditMath.drag(crop, CropHandle.Move, 2f, -2f)
        assertEquals(0.4f, moved.width, 1e-6f)
        assertEquals(0.5f, moved.height, 1e-6f)
        assertEquals(1f, moved.right, 1e-6f)
        assertEquals(0f, moved.top, 1e-6f)
    }

    @Test fun pixelsAreInsideTheImageAndAtLeastOne() {
        val px = PageEditMath.toPixels(CropRect(0.25f, 0.25f, 0.75f, 0.5f), 1000, 800)
        assertEquals(PixelRect(250, 200, 500, 200), px)
        val whole = PageEditMath.toPixels(full, 10, 10)
        assertEquals(PixelRect(0, 0, 10, 10), whole)
        val tiny = PageEditMath.toPixels(CropRect(0.999f, 0.999f, 1f, 1f), 10, 10)
        assertTrue(tiny.width >= 1 && tiny.height >= 1 && tiny.left + tiny.width <= 10)
    }

    @Test fun identityDetection() {
        assertTrue(PageEditMath.isIdentity(0, full))
        assertTrue(PageEditMath.isIdentity(4, full))
        assertFalse(PageEditMath.isIdentity(1, full))
        assertFalse(PageEditMath.isIdentity(0, CropRect(0.1f, 0f, 1f, 1f)))
    }

    @Test fun fitSideNeverScalesUp() {
        assertEquals(300 to 200, PageEditMath.fitSide(300, 200, 2400))
        assertEquals(2400 to 1200, PageEditMath.fitSide(4800, 2400, 2400))
    }
}
