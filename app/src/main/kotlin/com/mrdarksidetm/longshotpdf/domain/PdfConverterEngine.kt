package com.mrdarksidetm.longshotpdf.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

enum class PdfMode(
    val displayName: String,
    val shortName: String,
    val description: String
) {
    SINGLE_PAGE(
        "Single Page",
        "Single Page",
        "Everything on one continuous page. If very tall, shrinks slightly to fit without cutting off."
    ),
    LONG_PAGES(
        "Long Pages (Best Quality)",
        "Long Pages",
        "Full width with zero margins, split smoothly across tall pages so text stays razor sharp."
    ),
    A4_PAGES(
        "A4 Pages",
        "A4 Pages",
        "Standard printable pages (595 × 842 pt) with clean margins."
    )
}

enum class QualityPreset(
    val displayName: String,
    val shortLabel: String,
    val explanation: String,
    val jpegQuality: Int?, // null = draw raw lossless bitmap strip
    val maxWidthPx: Int
) {
    ORIGINAL(
        "Original",
        "Original",
        "100% pixel resolution with zero re-compression. Best for tiny text & receipts. Largest file.",
        jpegQuality = null,
        maxWidthPx = Int.MAX_VALUE
    ),
    BALANCED(
        "Balanced",
        "Balanced",
        "Crisp reading quality with gentle JPEG compression (~85%). Noticeably smaller file size.",
        jpegQuality = 85,
        maxWidthPx = 1440
    ),
    COMPACT(
        "Compact",
        "Compact",
        "Scaled down and compressed (~68%) for WhatsApp, portals, and strict upload limits.",
        jpegQuality = 68,
        maxWidthPx = 960
    )
}

data class ConversionResult(
    val file: File,
    val contentUri: Uri,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val modeUsed: PdfMode,
    val qualityUsed: QualityPreset,
    val firstPageWidthPt: Int,
    val firstPageHeightPt: Int
)

class PdfConverterEngine(private val context: Context) {

    /**
     * Removes temporary generated PDFs older than [maxAgeMs] (or all on cold start when 0)
     * so private app storage never silently piles up.
     */
    suspend fun cleanupTempPdfs(maxAgeMs: Long = 0L) = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "documents")
            if (!dir.exists()) return@runCatching
            val now = System.currentTimeMillis()
            dir.listFiles()?.forEach { file ->
                if (file.isFile && (maxAgeMs <= 0L || now - file.lastModified() >= maxAgeMs)) {
                    file.delete()
                }
            }
        }
    }

    /**
     * Reads image bounds + EXIF rotation without allocating full pixel buffers.
     */
    suspend fun inspectImage(id: Long, uri: Uri): ImageItem? = withContext(Dispatchers.IO) {
        runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            val w = opts.outWidth
            val h = opts.outHeight
            if (w <= 0 || h <= 0) return@withContext null

            val exifRot = context.contentResolver.openInputStream(uri)?.use { stream ->
                runCatching {
                    val exif = ExifInterface(stream)
                    when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270
                        else -> 0
                    }
                }.getOrDefault(0)
            } ?: 0

            ImageItem(id = id, uri = uri, rawWidth = w, rawHeight = h, exifRotation = exifRot)
        }.getOrNull()
    }

    /**
     * Decodes a lightweight preview thumbnail (max 1080 px) applying current EXIF + user edits.
     */
    suspend fun loadPreviewThumbnail(item: ImageItem, maxDimPx: Int = 720): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            var sample = 1
            val longest = maxOf(item.rawWidth, item.rawHeight)
            while (longest / (sample * 2) >= maxDimPx) {
                sample *= 2
            }
            // For ultra-tall screenshots, use region sampling? No, for thumbnails cap RAM via sampleSize
            while ((item.rawWidth / sample).toLong() * (item.rawHeight / sample).toLong() > 2_000_000L) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = context.contentResolver.openInputStream(item.uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@withContext null

            val transformed = applyTransform(raw, item.totalRotation, item.edit.flipHorizontal, item.edit.flipVertical)
            if (transformed !== raw) raw.recycle()

            val crop = item.edit.crop
            if (crop.isFull) return@withContext transformed

            val cx = (crop.left * transformed.width).roundToInt().coerceIn(0, transformed.width - 1)
            val cy = (crop.top * transformed.height).roundToInt().coerceIn(0, transformed.height - 1)
            val cw = (crop.widthFraction * transformed.width).roundToInt().coerceIn(1, transformed.width - cx)
            val ch = (crop.heightFraction * transformed.height).roundToInt().coerceIn(1, transformed.height - cy)
            val cropped = Bitmap.createBitmap(transformed, cx, cy, cw, ch)
            if (cropped !== transformed) transformed.recycle()
            cropped
        }.getOrNull()
    }

    fun recommendMode(items: List<ImageItem>): PdfMode {
        val sizes = items.map { it.effectiveWidth to it.effectiveHeight }
        return PdfLayoutMath.recommendMode(sizes)
    }

    suspend fun convertToPdf(
        items: List<ImageItem>,
        title: String,
        mode: PdfMode,
        quality: QualityPreset,
        onProgress: (Float) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val pdfDocument = PdfDocument()

        try {
            if (items.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Please select at least one image."))
            }

            val firstDims = when (mode) {
                PdfMode.SINGLE_PAGE -> renderSinglePage(pdfDocument, items, quality, onProgress)
                PdfMode.LONG_PAGES -> renderLongPages(pdfDocument, items, quality, onProgress)
                PdfMode.A4_PAGES -> renderA4Pages(pdfDocument, items, quality, onProgress)
            }

            val pageCount = pdfDocument.pages.size.coerceAtLeast(1)

            val outputDir = File(context.filesDir, "documents").apply { if (!exists()) mkdirs() }
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val safeTitle = title.trim().ifEmpty { "LongShot" }
                .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                .take(48)
            val outputFile = File(outputDir, "${safeTitle}_$timeStamp.pdf")

            FileOutputStream(outputFile).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfDocument.close()

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outputFile
            )

            Result.success(
                ConversionResult(
                    file = outputFile,
                    contentUri = contentUri,
                    pageCount = pageCount,
                    fileSizeBytes = outputFile.length(),
                    durationMs = System.currentTimeMillis() - startTime,
                    modeUsed = mode,
                    qualityUsed = quality,
                    firstPageWidthPt = firstDims.widthPt,
                    firstPageHeightPt = firstDims.heightPt
                )
            )
        } catch (e: Throwable) {
            runCatching { pdfDocument.close() }
            Result.failure(e)
        }
    }

    /**
     * Mode 1: Single Page — fits everything onto 1 continuous page with zero clipping.
     * Scales width down proportionally if scaled height exceeds PDF's 14,400 pt spec cap.
     */
    private fun renderSinglePage(
        pdfDocument: PdfDocument,
        items: List<ImageItem>,
        quality: QualityPreset,
        onProgress: (Float) -> Unit
    ): PdfLayoutMath.PageDimensions {
        val rawTotalH = PdfLayoutMath.computeTotalHeightPt(
            items.map { it.effectiveWidth to it.effectiveHeight },
            PdfLayoutMath.A4_WIDTH_PT
        )
        val dims = PdfLayoutMath.computeSinglePageDimensions(rawTotalH)
        val pageInfo = PdfDocument.PageInfo.Builder(dims.widthPt, dims.heightPt, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val itemHeights = items.map {
            ((dims.widthPt.toFloat() / it.effectiveWidth.toFloat()) * it.effectiveHeight.toFloat())
        }
        val totalScaledH = itemHeights.sum().coerceAtLeast(1f)
        val normalize = if (totalScaledH > dims.heightPt) dims.heightPt.toFloat() / totalScaledH else 1f

        var currentY = 0f
        items.forEachIndexed { idx, item ->
            val drawH = itemHeights[idx] * normalize
            drawImageStrips(
                item = item,
                quality = quality,
                onStrip = { bitmap, topFrac, bottomFrac ->
                    val destTop = currentY + drawH * topFrac
                    val destBottom = currentY + drawH * bottomFrac
                    canvas.drawBitmap(bitmap, null, RectF(0f, destTop, dims.widthPt.toFloat(), destBottom), paint)
                }
            )
            currentY += drawH
            onProgress((idx + 1).toFloat() / items.size.toFloat())
        }

        pdfDocument.finishPage(page)
        return dims
    }

    /**
     * Mode 2: Long Pages (Best Quality) — full 595 pt width, zero margins, seamlessly split
     * across back-to-back 14,400 pt pages so ultra-tall screenshots never shrink or break.
     */
    private fun renderLongPages(
        pdfDocument: PdfDocument,
        items: List<ImageItem>,
        quality: QualityPreset,
        onProgress: (Float) -> Unit
    ): PdfLayoutMath.PageDimensions {
        val pageW = PdfLayoutMath.A4_WIDTH_PT
        val maxPageH = PdfLayoutMath.MAX_PDF_PAGE_HEIGHT_PT
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val itemHeightsPt = items.map {
            (pageW.toFloat() / it.effectiveWidth.toFloat()) * it.effectiveHeight.toFloat()
        }
        val totalRemainingAll = itemHeightsPt.sum()
        var globalCursor = 0f
        var pageNumber = 1
        var firstPageDims = PdfLayoutMath.PageDimensions(pageW, maxPageH)

        fun startPageForRemaining(): Pair<PdfDocument.Page, Float> {
            val left = (totalRemainingAll - globalCursor).coerceAtLeast(1f)
            val thisH = min(maxPageH.toFloat(), ceil(left.toDouble()).toFloat()).roundToInt().coerceAtLeast(1)
            if (pageNumber == 1) {
                firstPageDims = PdfLayoutMath.PageDimensions(pageW, thisH)
            }
            val info = PdfDocument.PageInfo.Builder(pageW, thisH, pageNumber++).create()
            return pdfDocument.startPage(info) to thisH.toFloat()
        }

        var (currentPage, currentPageH) = startPageForRemaining()
        var pageY = 0f

        items.forEachIndexed { idx, item ->
            val itemH = itemHeightsPt[idx]
            drawImageStrips(
                item = item,
                quality = quality,
                onStrip = { bitmap, topFrac, bottomFrac ->
                    val stripTotalH = itemH * (bottomFrac - topFrac)
                    var drawnInStrip = 0f

                    while (drawnInStrip < stripTotalH - 0.01f) {
                        val spaceOnPage = currentPageH - pageY
                        if (spaceOnPage <= 0.5f) {
                            pdfDocument.finishPage(currentPage)
                            val next = startPageForRemaining()
                            currentPage = next.first
                            currentPageH = next.second
                            pageY = 0f
                            continue
                        }

                        val chunkH = min(spaceOnPage, stripTotalH - drawnInStrip)
                        val srcTop = ((drawnInStrip / stripTotalH) * bitmap.height).roundToInt()
                            .coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
                        val srcBottom = (((drawnInStrip + chunkH) / stripTotalH) * bitmap.height).roundToInt()
                            .coerceIn(srcTop + 1, bitmap.height)

                        currentPage.canvas.drawBitmap(
                            bitmap,
                            Rect(0, srcTop, bitmap.width, srcBottom),
                            RectF(0f, pageY, pageW.toFloat(), pageY + chunkH),
                            paint
                        )
                        pageY += chunkH
                        drawnInStrip += chunkH
                        globalCursor += chunkH
                    }
                }
            )
            onProgress((idx + 1).toFloat() / items.size.toFloat())
        }

        pdfDocument.finishPage(currentPage)
        return firstPageDims
    }

    /**
     * Mode 3: Standard A4 Pages (595 x 842 pt with 24 pt margins), strip-decoded so even
     * 1080 x 34,842 px screenshots never allocate a giant bitmap or OOM.
     */
    private fun renderA4Pages(
        pdfDocument: PdfDocument,
        items: List<ImageItem>,
        quality: QualityPreset,
        onProgress: (Float) -> Unit
    ): PdfLayoutMath.PageDimensions {
        val pageW = PdfLayoutMath.A4_WIDTH_PT
        val pageH = PdfLayoutMath.A4_HEIGHT_PT
        val margin = PdfLayoutMath.A4_MARGIN_PT.toFloat()
        val usableW = pageW - margin * 2f
        val usableH = pageH - margin * 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        var pageNumber = 1

        items.forEachIndexed { idx, item ->
            val itemH = (usableW / item.effectiveWidth.toFloat()) * item.effectiveHeight.toFloat()
            var currentPage = pdfDocument.startPage(
                PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber++).create()
            )
            var pageY = margin

            drawImageStrips(
                item = item,
                quality = quality,
                onStrip = { bitmap, topFrac, bottomFrac ->
                    val stripTotalH = itemH * (bottomFrac - topFrac)
                    var drawnInStrip = 0f

                    while (drawnInStrip < stripTotalH - 0.01f) {
                        val spaceOnPage = (margin + usableH) - pageY
                        if (spaceOnPage <= 0.5f) {
                            pdfDocument.finishPage(currentPage)
                            currentPage = pdfDocument.startPage(
                                PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber++).create()
                            )
                            pageY = margin
                            continue
                        }

                        val chunkH = min(spaceOnPage, stripTotalH - drawnInStrip)
                        val srcTop = ((drawnInStrip / stripTotalH) * bitmap.height).roundToInt()
                            .coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
                        val srcBottom = (((drawnInStrip + chunkH) / stripTotalH) * bitmap.height).roundToInt()
                            .coerceIn(srcTop + 1, bitmap.height)

                        currentPage.canvas.drawBitmap(
                            bitmap,
                            Rect(0, srcTop, bitmap.width, srcBottom),
                            RectF(margin, pageY, margin + usableW, pageY + chunkH),
                            paint
                        )
                        pageY += chunkH
                        drawnInStrip += chunkH
                    }
                }
            )
            pdfDocument.finishPage(currentPage)
            onProgress((idx + 1).toFloat() / items.size.toFloat())
        }

        return PdfLayoutMath.PageDimensions(pageW, pageH)
    }

    /**
     * Decodes [item] in bounded vertical strips (2048 px) using BitmapRegionDecoder,
     * applying EXIF + user rotation/flip/crop without ever allocating a giant master bitmap.
     */
    private fun drawImageStrips(
        item: ImageItem,
        quality: QualityPreset,
        onStrip: (bitmap: Bitmap, topFrac: Float, bottomFrac: Float) -> Unit
    ) {
        val decoder = openRegionDecoder(item.uri)
        val outW = item.effectiveWidth
        val outH = item.effectiveHeight
        val stripStep = PdfLayoutMath.STRIP_HEIGHT_PX
        val sampleSize = PdfLayoutMath.computeSampleSize(outW, quality.maxWidthPx)

        if (decoder != null) {
            try {
                var y = 0
                while (y < outH) {
                    val yEnd = min(y + stripStep, outH)
                    val topFrac = y.toFloat() / outH.toFloat()
                    val bottomFrac = yEnd.toFloat() / outH.toFloat()

                    val rawNorm = PdfLayoutMath.mapOutputStripToRawRect(
                        crop = item.edit.crop,
                        outTopFrac = topFrac,
                        outBottomFrac = bottomFrac,
                        totalRotationDeg = item.totalRotation,
                        flipH = item.edit.flipHorizontal,
                        flipV = item.edit.flipVertical
                    )
                    val srcLeft = floor((rawNorm.left * item.rawWidth).toDouble()).toInt().coerceIn(0, item.rawWidth - 1)
                    val srcTop = floor((rawNorm.top * item.rawHeight).toDouble()).toInt().coerceIn(0, item.rawHeight - 1)
                    val srcRight = ceil((rawNorm.right * item.rawWidth).toDouble()).toInt().coerceIn(srcLeft + 1, item.rawWidth)
                    val srcBottom = ceil((rawNorm.bottom * item.rawHeight).toDouble()).toInt().coerceIn(srcTop + 1, item.rawHeight)

                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val rawStrip = decoder.decodeRegion(Rect(srcLeft, srcTop, srcRight, srcBottom), decodeOpts)
                        ?: throw IllegalStateException("Failed to decode image region ($srcLeft,$srcTop)-($srcRight,$srcBottom).")

                    val orientedStrip = applyTransform(
                        rawStrip,
                        item.totalRotation,
                        item.edit.flipHorizontal,
                        item.edit.flipVertical
                    )
                    if (orientedStrip !== rawStrip) rawStrip.recycle()

                    val finalStrip = maybeCompressAndDownscale(orientedStrip, quality)
                    if (finalStrip !== orientedStrip) orientedStrip.recycle()

                    onStrip(finalStrip, topFrac, bottomFrac)
                    finalStrip.recycle()
                    y = yEnd
                }
                return
            } finally {
                decoder.recycle()
            }
        }

        // Fallback for image formats unsupported by BitmapRegionDecoder (e.g. GIF/BMP)
        var fallbackSample = sampleSize
        while ((item.rawWidth / fallbackSample).toLong() * (item.rawHeight / fallbackSample).toLong() > 16_000_000L) {
            fallbackSample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = fallbackSample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = context.contentResolver.openInputStream(item.uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: throw IllegalStateException("Could not decode image: ${item.uri}")

        val transformed = applyTransform(raw, item.totalRotation, item.edit.flipHorizontal, item.edit.flipVertical)
        if (transformed !== raw) raw.recycle()

        val crop = item.edit.crop
        val cropped = if (crop.isFull) {
            transformed
        } else {
            val cx = (crop.left * transformed.width).roundToInt().coerceIn(0, transformed.width - 1)
            val cy = (crop.top * transformed.height).roundToInt().coerceIn(0, transformed.height - 1)
            val cw = (crop.widthFraction * transformed.width).roundToInt().coerceIn(1, transformed.width - cx)
            val ch = (crop.heightFraction * transformed.height).roundToInt().coerceIn(1, transformed.height - cy)
            Bitmap.createBitmap(transformed, cx, cy, cw, ch).also {
                if (it !== transformed) transformed.recycle()
            }
        }

        // Slice the fallback bitmap into safe strips before drawing to Skia PDF canvas
        var fy = 0
        while (fy < cropped.height) {
            val fyEnd = min(fy + stripStep, cropped.height)
            val slice = Bitmap.createBitmap(cropped, 0, fy, cropped.width, fyEnd - fy)
            val finalSlice = maybeCompressAndDownscale(slice, quality)
            if (finalSlice !== slice) slice.recycle()
            onStrip(finalSlice, fy.toFloat() / cropped.height.toFloat(), fyEnd.toFloat() / cropped.height.toFloat())
            finalSlice.recycle()
            fy = fyEnd
        }
        cropped.recycle()
    }

    private fun openRegionDecoder(uri: Uri): BitmapRegionDecoder? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    BitmapRegionDecoder.newInstance(stream)
                } else {
                    @Suppress("DEPRECATION")
                    BitmapRegionDecoder.newInstance(stream, false)
                }
            }
        }.getOrNull()
    }

    private fun applyTransform(src: Bitmap, rotationDeg: Int, flipH: Boolean, flipV: Boolean): Bitmap {
        val rot = ((rotationDeg % 360) + 360) % 360
        if (rot == 0 && !flipH && !flipV) return src
        val matrix = Matrix().apply {
            if (rot != 0) postRotate(rot.toFloat())
            if (flipH || flipV) postScale(if (flipH) -1f else 1f, if (flipV) -1f else 1f)
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    private fun maybeCompressAndDownscale(src: Bitmap, quality: QualityPreset): Bitmap {
        var current = src
        if (quality.maxWidthPx != Int.MAX_VALUE && current.width > quality.maxWidthPx) {
            val scale = quality.maxWidthPx.toFloat() / current.width.toFloat()
            val newW = quality.maxWidthPx
            val newH = (current.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(current, newW, newH, true)
            if (scaled !== current && current !== src) current.recycle()
            current = scaled
        }
        val q = quality.jpegQuality ?: return current
        val baos = ByteArrayOutputStream()
        current.compress(Bitmap.CompressFormat.JPEG, q, baos)
        val bytes = baos.toByteArray()
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return current
        if (current !== src) current.recycle()
        return decoded
    }
}
