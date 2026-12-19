package com.mrdarksidetm.longshotpdf.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mrdarksidetm.longshotpdf.domain.ConversionResult
import com.mrdarksidetm.longshotpdf.ui.theme.PillShape
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class ConfettiParticle(
    val angleRad: Float,
    val speed: Float,
    val radius: Float,
    val colorIndex: Int,
    val isRect: Boolean
)

@Composable
fun DoneScreen(
    result: ConversionResult,
    onCreateAnother: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        if (destUri != null) {
            copyPdfToDestination(context, result.contentUri, destUri)
        }
    }

    val checkScale = remember { Animatable(0f) }
    val burstProgress = remember { Animatable(0f) }
    val particles = remember {
        val rng = Random(42)
        List(28) {
            ConfettiParticle(
                angleRad = (rng.nextFloat() * Math.PI * 2.0).toFloat(),
                speed = 110f + rng.nextFloat() * 170f,
                radius = 5f + rng.nextFloat() * 6f,
                colorIndex = rng.nextInt(4),
                isRect = rng.nextBoolean()
            )
        }
    }
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.primaryContainer
    )

    LaunchedEffect(result.file.absolutePath) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        checkScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        )
    }
    LaunchedEffect(result.file.absolutePath) {
        burstProgress.animateTo(1f, animationSpec = tween(durationMillis = 950))
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier.size(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Subtle one-shot confetti burst behind checkmark (zero allocations in DrawScope)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val t = burstProgress.value
                        if (t in 0.01f..0.99f) {
                            val alpha = (1f - t).coerceIn(0f, 1f)
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val gravity = 210f * t * t
                            for (p in particles) {
                                val dist = p.speed * t
                                val x = cx + cos(p.angleRad) * dist
                                val y = cy + sin(p.angleRad) * dist + gravity
                                val color: Color = palette[p.colorIndex].copy(alpha = alpha)
                                if (p.isRect) {
                                    drawRect(
                                        color = color,
                                        topLeft = Offset(x - p.radius, y - p.radius * 0.6f),
                                        size = Size(p.radius * 2f, p.radius * 1.2f)
                                    )
                                } else {
                                    drawCircle(
                                        color = color,
                                        radius = p.radius,
                                        center = Offset(x, y)
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .scale(checkScale.value)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "PDF created",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }

                Text(
                    text = "PDF Created!",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = result.file.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatRow("Pages", "${result.pageCount}")
                        StatRow("File size", formatBytes(result.fileSizeBytes))
                        StatRow("Layout", result.modeUsed.displayName)
                        StatRow("Quality", result.qualityUsed.displayName)
                        StatRow("Page size", "${result.firstPageWidthPt} × ${result.firstPageHeightPt} pt")
                    }
                }
            }

            // Single clean thumb-zone action bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { openPdf(context, result.contentUri) },
                        shape = PillShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                    ) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open PDF", fontWeight = FontWeight.SemiBold)
                    }
                    FilledTonalButton(
                        onClick = { saveLauncher.launch(result.file.name) },
                        shape = PillShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                    ) {
                        Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save to…", fontWeight = FontWeight.SemiBold)
                    }
                    FilledTonalIconButton(
                        onClick = { sharePdf(context, result.contentUri, result.file.name) },
                        modifier = Modifier.size(54.dp)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share PDF")
                    }
                }

                TextButton(onClick = onCreateAnother) {
                    Text("Create Another PDF")
                }
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes >= 1024 * 1024 -> String.format("%.2f MB", bytes / (1024f * 1024f))
        bytes >= 1024 -> String.format("%.0f KB", bytes / 1024f)
        else -> "$bytes B"
    }
}

private fun openPdf(context: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(intent) }
        .onFailure { Toast.makeText(context, "No PDF viewer app found.", Toast.LENGTH_SHORT).show() }
}

private fun sharePdf(context: Context, uri: Uri, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TITLE, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share PDF")) }
        .onFailure { Toast.makeText(context, "Could not share PDF.", Toast.LENGTH_SHORT).show() }
}

private fun copyPdfToDestination(context: Context, srcUri: Uri, destUri: Uri) {
    runCatching {
        context.contentResolver.openInputStream(srcUri)?.use { input ->
            context.contentResolver.openOutputStream(destUri)?.use { output ->
                input.copyTo(output)
            }
        }
        Toast.makeText(context, "PDF saved!", Toast.LENGTH_SHORT).show()
    }.onFailure {
        Toast.makeText(context, "Failed to save PDF: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}
