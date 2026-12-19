package com.mrdarksidetm.longshotpdf.domain

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure PDF layout math helpers kept free of Android framework dependencies for JUnit testing.
 */
object PdfLayoutMath {
    const val A4_WIDTH_PT = 595
    const val A4_HEIGHT_PT = 842
    const val A4_MARGIN_PT = 24
    const val MAX_PDF_PAGE_HEIGHT_PT = 14_400
    const val STRIP_HEIGHT_PX = 2_048

    data class PageDimensions(val widthPt: Int, val heightPt: Int)
    data class NormalizedRect(val left: Float, val top: Float, val right: Float, val bottom: Float)

    /**
     * Computes total height in PDF points if images are stacked full-width at [widthPt].
     */
    fun computeTotalHeightPt(sizes: List<Pair<Int, Int>>, widthPt: Int = A4_WIDTH_PT): Int {
        var total = 0
        for ((w, h) in sizes) {
            val safeW = w.coerceAtLeast(1)
            val safeH = h.coerceAtLeast(1)
            total += ((widthPt.toFloat() / safeW.toFloat()) * safeH.toFloat()).roundToInt()
        }
        return total.coerceAtLeast(1)
    }

    /**
     * Automatically chooses the sharpest layout:
     * - Single Page if everything fits cleanly inside PDF's 14,400 pt limit at 595 pt width.
     * - Long Pages (Best Quality) if taller, so width never shrinks and text stays crisp.
     */
    fun recommendMode(sizes: List<Pair<Int, Int>>): PdfMode {
        val totalHeightPt = computeTotalHeightPt(sizes, A4_WIDTH_PT)
        return if (totalHeightPt <= MAX_PDF_PAGE_HEIGHT_PT) PdfMode.SINGLE_PAGE else PdfMode.LONG_PAGES
    }

    /**
     * Computes single-page dimensions that preserve exact aspect ratio with zero clipping.
     * If total height exceeds 14,400 pt, width is scaled down proportionally.
     */
    fun computeSinglePageDimensions(totalHeightPtAtA4Width: Int): PageDimensions {
        val safeH = totalHeightPtAtA4Width.coerceAtLeast(1)
        if (safeH <= MAX_PDF_PAGE_HEIGHT_PT) {
            return PageDimensions(A4_WIDTH_PT, safeH)
        }
        val scale = MAX_PDF_PAGE_HEIGHT_PT.toFloat() / safeH.toFloat()
        val widthPt = (A4_WIDTH_PT * scale).roundToInt().coerceAtLeast(72)
        return PageDimensions(widthPt, MAX_PDF_PAGE_HEIGHT_PT)
    }

    /**
     * Estimates how many gapless pages [LONG_PAGES] mode will create.
     */
    fun estimateLongPageCount(totalHeightPt: Int): Int {
        return ceil(totalHeightPt.coerceAtLeast(1).toDouble() / MAX_PDF_PAGE_HEIGHT_PT.toDouble()).toInt().coerceAtLeast(1)
    }

    /**
     * Maps a normalized point (x, y) in post-edit (rotated + flipped + cropped) space
     * back to raw source image coordinates [0..1].
     */
    fun mapEditedPointToRaw(
        x: Float,
        y: Float,
        totalRotationDeg: Int,
        flipH: Boolean,
        flipV: Boolean
    ): Pair<Float, Float> {
        var u = x
        var v = y
        // Undo flips (applied after rotation in display space)
        if (flipH) u = 1f - u
        if (flipV) v = 1f - v
        // Undo clockwise rotation
        val rot = ((totalRotationDeg % 360) + 360) % 360
        return when (rot) {
            90 -> v to (1f - u)
            180 -> (1f - u) to (1f - v)
            270 -> (1f - v) to u
            else -> u to v
        }
    }

    /**
     * Maps a normalized rectangle inside the edited (post-rotate, post-flip, post-crop)
     * output image back to a bounding rectangle inside the raw source image [0..1].
     */
    fun mapOutputStripToRawRect(
        crop: CropRect,
        outTopFrac: Float,
        outBottomFrac: Float,
        totalRotationDeg: Int,
        flipH: Boolean,
        flipV: Boolean
    ): NormalizedRect {
        val x0 = crop.left
        val x1 = crop.right
        val y0 = crop.top + crop.heightFraction * outTopFrac.coerceIn(0f, 1f)
        val y1 = crop.top + crop.heightFraction * outBottomFrac.coerceIn(0f, 1f)

        val corners = listOf(
            mapEditedPointToRaw(x0, y0, totalRotationDeg, flipH, flipV),
            mapEditedPointToRaw(x1, y0, totalRotationDeg, flipH, flipV),
            mapEditedPointToRaw(x0, y1, totalRotationDeg, flipH, flipV),
            mapEditedPointToRaw(x1, y1, totalRotationDeg, flipH, flipV)
        )
        val left = corners.minOf { it.first }.coerceIn(0f, 1f)
        val right = corners.maxOf { it.first }.coerceIn(left, 1f)
        val top = corners.minOf { it.second }.coerceIn(0f, 1f)
        val bottom = corners.maxOf { it.second }.coerceIn(top, 1f)
        return NormalizedRect(left, top, right, bottom)
    }

    /**
     * Computes power-of-two inSampleSize so decoded strip width stays near [maxWidthPx]
     * without needlessly downscaling small images.
     */
    fun computeSampleSize(srcWidth: Int, maxWidthPx: Int): Int {
        if (maxWidthPx == Int.MAX_VALUE || srcWidth <= maxWidthPx) return 1
        var sample = 1
        while (srcWidth / (sample * 2) >= max(maxWidthPx, 1)) {
            sample *= 2
        }
        return sample
    }
}
