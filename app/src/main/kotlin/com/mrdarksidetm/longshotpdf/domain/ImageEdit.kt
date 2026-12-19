package com.mrdarksidetm.longshotpdf.domain

import android.net.Uri
import kotlin.math.roundToInt

/**
 * Normalized crop rectangle [0f..1f] in the image's post-rotation/flip coordinate space.
 */
data class CropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val widthFraction: Float get() = (right - left).coerceIn(0.01f, 1f)
    val heightFraction: Float get() = (bottom - top).coerceIn(0.01f, 1f)
    val isFull: Boolean get() = left <= 0.001f && top <= 0.001f && right >= 0.999f && bottom >= 0.999f

    fun clamped(): CropRect {
        val minSize = 0.05f
        val l = left.coerceIn(0f, 1f - minSize)
        val t = top.coerceIn(0f, 1f - minSize)
        val r = right.coerceIn(l + minSize, 1f)
        val b = bottom.coerceIn(t + minSize, 1f)
        return CropRect(l, t, r, b)
    }
}

/**
 * Non-destructive per-image edit state applied at preview time and full-res PDF render time.
 */
data class ImageEdit(
    val rotationDegrees: Int = 0, // Always normalized to 0, 90, 180, 270
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val crop: CropRect = CropRect()
) {
    val normalizedRotation: Int get() = ((rotationDegrees % 360) + 360) % 360
    val hasEdits: Boolean
        get() = normalizedRotation != 0 || flipHorizontal || flipVertical || !crop.isFull

    fun rotatedClockwise(): ImageEdit = copy(
        rotationDegrees = (normalizedRotation + 90) % 360,
        crop = CropRect() // Reset crop after rotating to keep bounds intuitive
    )

    fun toggledFlipHorizontal(): ImageEdit = copy(
        flipHorizontal = !flipHorizontal,
        crop = CropRect(1f - crop.right, crop.top, 1f - crop.left, crop.bottom).clamped()
    )

    fun toggledFlipVertical(): ImageEdit = copy(
        flipVertical = !flipVertical,
        crop = CropRect(crop.left, 1f - crop.bottom, crop.right, 1f - crop.top).clamped()
    )

    fun reset(): ImageEdit = ImageEdit()
}

data class ImageItem(
    val id: Long,
    val uri: Uri,
    val rawWidth: Int,
    val rawHeight: Int,
    val exifRotation: Int = 0,
    val edit: ImageEdit = ImageEdit()
) {
    val totalRotation: Int get() = ((exifRotation + edit.normalizedRotation) % 360 + 360) % 360

    /** Width after EXIF + user rotation, before crop. */
    val orientedWidth: Int
        get() = if (totalRotation == 90 || totalRotation == 270) rawHeight else rawWidth

    /** Height after EXIF + user rotation, before crop. */
    val orientedHeight: Int
        get() = if (totalRotation == 90 || totalRotation == 270) rawWidth else rawHeight

    /** Effective output pixel width after rotation and crop. */
    val effectiveWidth: Int
        get() = (orientedWidth * edit.crop.widthFraction).roundToInt().coerceAtLeast(1)

    /** Effective output pixel height after rotation and crop. */
    val effectiveHeight: Int
        get() = (orientedHeight * edit.crop.heightFraction).roundToInt().coerceAtLeast(1)

    val aspectRatio: Float get() = effectiveHeight.toFloat() / effectiveWidth.toFloat()
    val isLongScreenshot: Boolean get() = aspectRatio >= 2.0f
}
