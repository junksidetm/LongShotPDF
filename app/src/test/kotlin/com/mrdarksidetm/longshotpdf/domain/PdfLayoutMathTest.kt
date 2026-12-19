package com.mrdarksidetm.longshotpdf.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfLayoutMathTest {

    @Test
    fun recommendsLongPagesFor1080x34842() {
        val sizes = listOf(1080 to 34842)
        val heightAtA4 = PdfLayoutMath.computeTotalHeightPt(sizes, 595)
        assertEquals(19195, heightAtA4)
        assertEquals(PdfMode.LONG_PAGES, PdfLayoutMath.recommendMode(sizes))
        assertEquals(2, PdfLayoutMath.estimateLongPageCount(heightAtA4))
    }

    @Test
    fun singlePageScalesWidthProportionallyWithNoClipping() {
        val dims = PdfLayoutMath.computeSinglePageDimensions(19195)
        assertEquals(14400, dims.heightPt)
        assertEquals(446, dims.widthPt)
    }

    @Test
    fun recommendsSinglePageForNormalScreenshot() {
        val sizes = listOf(1080 to 2400)
        assertEquals(PdfMode.SINGLE_PAGE, PdfLayoutMath.recommendMode(sizes))
        val dims = PdfLayoutMath.computeSinglePageDimensions(PdfLayoutMath.computeTotalHeightPt(sizes))
        assertEquals(595, dims.widthPt)
        assertEquals(1322, dims.heightPt)
    }

    @Test
    fun inverseMapHandles90DegreeRotation() {
        val rect = PdfLayoutMath.mapOutputStripToRawRect(
            crop = CropRect(),
            outTopFrac = 0f,
            outBottomFrac = 0.5f,
            totalRotationDeg = 90,
            flipH = false,
            flipV = false
        )
        assertTrue(rect.left == 0f)
        assertTrue(rect.right in 0.49f..0.51f)
        assertEquals(0f, rect.top, 0.001f)
        assertEquals(1f, rect.bottom, 0.001f)
    }
}
