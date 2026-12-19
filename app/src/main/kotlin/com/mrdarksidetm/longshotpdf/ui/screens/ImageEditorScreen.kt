package com.mrdarksidetm.longshotpdf.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mrdarksidetm.longshotpdf.domain.CropRect
import com.mrdarksidetm.longshotpdf.domain.ImageItem
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private enum class DragCorner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageEditorScreen(
    item: ImageItem,
    index: Int,
    total: Int,
    loadPreview: suspend (ImageItem) -> Bitmap?,
    onRotate: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onCropChange: (CropRect) -> Unit,
    onReset: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    var preview by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(item.id) { mutableStateOf(true) }
    var crop by remember(item.id, item.edit.crop) { mutableStateOf(item.edit.crop) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var activeHandle by remember { mutableStateOf<DragCorner?>(null) }

    LaunchedEffect(item.id, item.edit.normalizedRotation, item.edit.flipHorizontal, item.edit.flipVertical) {
        loading = true
        val old = preview
        preview = loadPreview(item)
        old?.recycle()
        loading = false
    }

    DisposableEffect(Unit) {
        onDispose {
            preview?.recycle()
            preview = null
        }
    }

    val accent = MaterialTheme.colorScheme.primary

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = "Done editing",
                            tint = Color.White
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Edit Photo ${index + 1} of $total",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                        Text(
                            text = "Drag corners to crop · ${item.effectiveWidth} × ${item.effectiveHeight} px",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                },
                actions = {
                    if (total > 1) {
                        IconButton(onClick = onPrev, enabled = index > 0) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Previous photo",
                                tint = if (index > 0) Color.White else Color.White.copy(alpha = 0.3f)
                            )
                        }
                        IconButton(onClick = onNext, enabled = index < total - 1) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Next photo",
                                tint = if (index < total - 1) Color.White else Color.White.copy(alpha = 0.3f)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black)
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorActionButton(
                        icon = Icons.Filled.RotateRight,
                        label = "Rotate",
                        onClick = onRotate
                    )
                    EditorActionButton(
                        icon = Icons.Filled.Flip,
                        label = "Flip L/R",
                        onClick = onFlipH
                    )
                    EditorActionButton(
                        icon = Icons.Filled.Flip,
                        label = "Flip U/D",
                        iconModifier = Modifier.rotate(90f),
                        onClick = onFlipV
                    )
                    EditorActionButton(
                        icon = Icons.Filled.Refresh,
                        label = "Reset",
                        onClick = {
                            crop = CropRect()
                            onReset()
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .onSizeChanged { boxSize = it },
            contentAlignment = Alignment.Center
        ) {
            val bmp = preview
            if (loading || bmp == null || bmp.isRecycled) {
                CircularProgressIndicator(color = Color.White)
            } else {
                // Compute fitted display rect inside boxSize
                val imgRect = remember(boxSize, bmp.width, bmp.height) {
                    if (boxSize.width == 0 || boxSize.height == 0) Rect.Zero
                    else {
                        val scale = min(
                            boxSize.width.toFloat() / bmp.width.toFloat(),
                            boxSize.height.toFloat() / bmp.height.toFloat()
                        )
                        val dw = bmp.width * scale
                        val dh = bmp.height * scale
                        val dx = (boxSize.width - dw) / 2f
                        val dy = (boxSize.height - dh) / 2f
                        Rect(dx, dy, dx + dw, dy + dh)
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(imgRect) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    if (imgRect.isEmpty) return@detectDragGestures
                                    val cL = imgRect.left + crop.left * imgRect.width
                                    val cT = imgRect.top + crop.top * imgRect.height
                                    val cR = imgRect.left + crop.right * imgRect.width
                                    val cB = imgRect.top + crop.bottom * imgRect.height
                                    val thresh = 72f
                                    activeHandle = when {
                                        hypot(start.x - cL, start.y - cT) < thresh -> DragCorner.TOP_LEFT
                                        hypot(start.x - cR, start.y - cT) < thresh -> DragCorner.TOP_RIGHT
                                        hypot(start.x - cL, start.y - cB) < thresh -> DragCorner.BOTTOM_LEFT
                                        hypot(start.x - cR, start.y - cB) < thresh -> DragCorner.BOTTOM_RIGHT
                                        start.x in cL..cR && start.y in cT..cB -> DragCorner.MOVE
                                        else -> null
                                    }
                                },
                                onDragEnd = {
                                    activeHandle = null
                                    onCropChange(crop)
                                },
                                onDragCancel = {
                                    activeHandle = null
                                    onCropChange(crop)
                                },
                                onDrag = { change, drag ->
                                    val handle = activeHandle ?: return@detectDragGestures
                                    if (imgRect.width <= 1f || imgRect.height <= 1f) return@detectDragGestures
                                    change.consume()
                                    val dx = drag.x / imgRect.width
                                    val dy = drag.y / imgRect.height
                                    crop = when (handle) {
                                        DragCorner.TOP_LEFT -> crop.copy(left = crop.left + dx, top = crop.top + dy).clamped()
                                        DragCorner.TOP_RIGHT -> crop.copy(right = crop.right + dx, top = crop.top + dy).clamped()
                                        DragCorner.BOTTOM_LEFT -> crop.copy(left = crop.left + dx, bottom = crop.bottom + dy).clamped()
                                        DragCorner.BOTTOM_RIGHT -> crop.copy(right = crop.right + dx, bottom = crop.bottom + dy).clamped()
                                        DragCorner.MOVE -> {
                                            val w = crop.widthFraction
                                            val h = crop.heightFraction
                                            val nl = (crop.left + dx).coerceIn(0f, 1f - w)
                                            val nt = (crop.top + dy).coerceIn(0f, 1f - h)
                                            CropRect(nl, nt, nl + w, nt + h)
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    if (imgRect.isEmpty) return@Canvas
                    drawImage(
                        image = bmp.asImageBitmap(),
                        dstOffset = IntOffset(imgRect.left.roundToInt(), imgRect.top.roundToInt()),
                        dstSize = IntSize(imgRect.width.roundToInt(), imgRect.height.roundToInt())
                    )

                    val cL = imgRect.left + crop.left * imgRect.width
                    val cT = imgRect.top + crop.top * imgRect.height
                    val cR = imgRect.left + crop.right * imgRect.width
                    val cB = imgRect.top + crop.bottom * imgRect.height
                    val scrim = Color.Black.copy(alpha = 0.58f)

                    // Dim regions outside crop rectangle
                    drawRect(scrim, Offset(imgRect.left, imgRect.top), Size(imgRect.width, (cT - imgRect.top).coerceAtLeast(0f)))
                    drawRect(scrim, Offset(imgRect.left, cB), Size(imgRect.width, (imgRect.bottom - cB).coerceAtLeast(0f)))
                    drawRect(scrim, Offset(imgRect.left, cT), Size((cL - imgRect.left).coerceAtLeast(0f), (cB - cT).coerceAtLeast(0f)))
                    drawRect(scrim, Offset(cR, cT), Size((imgRect.right - cR).coerceAtLeast(0f), (cB - cT).coerceAtLeast(0f)))

                    // Crop frame
                    drawRect(
                        color = accent,
                        topLeft = Offset(cL, cT),
                        size = Size((cR - cL).coerceAtLeast(1f), (cB - cT).coerceAtLeast(1f)),
                        style = Stroke(width = 4f)
                    )

                    // Corner grab handles
                    val handleRadius = 15f
                    for (pt in listOf(Offset(cL, cT), Offset(cR, cT), Offset(cL, cB), Offset(cR, cB))) {
                        drawCircle(color = accent, radius = handleRadius, center = pt)
                        drawCircle(color = Color.White, radius = handleRadius * 0.5f, center = pt)
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    iconModifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = iconModifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
