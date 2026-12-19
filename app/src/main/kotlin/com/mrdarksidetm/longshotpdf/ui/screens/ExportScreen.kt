package com.mrdarksidetm.longshotpdf.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrdarksidetm.longshotpdf.domain.ImageItem
import com.mrdarksidetm.longshotpdf.domain.PdfLayoutMath
import com.mrdarksidetm.longshotpdf.domain.PdfMode
import com.mrdarksidetm.longshotpdf.domain.QualityPreset
import com.mrdarksidetm.longshotpdf.ui.components.ConnectedListRow
import com.mrdarksidetm.longshotpdf.ui.components.ConnectedListSectionHeader
import com.mrdarksidetm.longshotpdf.ui.theme.PillShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(
    items: List<ImageItem>,
    documentTitle: String,
    recommendedMode: PdfMode,
    selectedMode: PdfMode,
    selectedQuality: QualityPreset,
    isConverting: Boolean,
    progress: Float,
    errorMessage: String?,
    onTitleChange: (String) -> Unit,
    onModeSelected: (PdfMode) -> Unit,
    onQualitySelected: (QualityPreset) -> Unit,
    onDismissError: () -> Unit,
    onBack: () -> Unit,
    onCreatePdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalHeightPt = PdfLayoutMath.computeTotalHeightPt(
        items.map { it.effectiveWidth to it.effectiveHeight },
        PdfLayoutMath.A4_WIDTH_PT
    )
    val longPages = PdfLayoutMath.estimateLongPageCount(totalHeightPt)
    val singleDims = PdfLayoutMath.computeSinglePageDimensions(totalHeightPt)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !isConverting) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = "Export PDF",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isConverting) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Creating sharp PDF… ${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onCreatePdf,
                        enabled = !isConverting && items.isNotEmpty(),
                        shape = PillShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isConverting) "Creating…" else "Create PDF",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Auto-recommendation summary
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Column {
                            Text(
                                text = "Auto-picked: ${recommendedMode.displayName}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (recommendedMode == PdfMode.LONG_PAGES) {
                                    "${items.size} photo(s) exceed 1 PDF page height ($totalHeightPt pt) — splitting into $longPages gapless pages keeps text sharp."
                                } else {
                                    "${items.size} photo(s) fit cleanly on 1 sharp page (${singleDims.widthPt} × ${singleDims.heightPt} pt)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.86f)
                            )
                        }
                    }
                }
            }

            // Document name group
            item {
                Column {
                    ConnectedListSectionHeader("Document Name")
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = documentTitle,
                            onValueChange = onTitleChange,
                            singleLine = true,
                            enabled = !isConverting,
                            shape = RoundedCornerShape(20.dp),
                            suffix = { Text(".pdf") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                }
            }

            // Wallet-Flutter-style connected grouped list: Page Layout
            item {
                Column {
                    ConnectedListSectionHeader("Page Layout")
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val modes = PdfMode.entries
                        modes.forEachIndexed { index, mode ->
                            val icon = when (mode) {
                                PdfMode.SINGLE_PAGE -> Icons.Filled.Smartphone
                                PdfMode.LONG_PAGES -> Icons.Filled.ViewStream
                                PdfMode.A4_PAGES -> Icons.Filled.Description
                            }
                            val extra = when (mode) {
                                PdfMode.SINGLE_PAGE -> "${singleDims.widthPt} × ${singleDims.heightPt} pt · 1 page"
                                PdfMode.LONG_PAGES -> "595 pt wide · ~$longPages seamless ${if (longPages == 1) "page" else "pages"}"
                                PdfMode.A4_PAGES -> "595 × 842 pt · Printable margins"
                            }
                            ConnectedOptionTile(
                                index = index,
                                lastIndex = modes.lastIndex,
                                icon = icon,
                                title = mode.displayName,
                                subtitle = "${mode.description}\n$extra",
                                badge = if (mode == recommendedMode) "Best" else null,
                                selected = mode == selectedMode,
                                enabled = !isConverting,
                                onClick = { onModeSelected(mode) }
                            )
                        }
                    }
                }
            }

            // Wallet-Flutter-style connected grouped list: Rendering Quality
            item {
                Column {
                    ConnectedListSectionHeader("Rendering Quality")
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val qualities = QualityPreset.entries
                        qualities.forEachIndexed { index, quality ->
                            val icon = when (quality) {
                                QualityPreset.ORIGINAL -> Icons.Filled.HighQuality
                                QualityPreset.BALANCED -> Icons.Filled.Speed
                                QualityPreset.COMPACT -> Icons.Filled.Compress
                            }
                            ConnectedOptionTile(
                                index = index,
                                lastIndex = qualities.lastIndex,
                                icon = icon,
                                title = quality.displayName,
                                subtitle = quality.explanation,
                                badge = if (quality == QualityPreset.ORIGINAL) "Sharpest" else null,
                                selected = quality == selectedQuality,
                                enabled = !isConverting,
                                onClick = { onQualitySelected(quality) }
                            )
                        }
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        onClick = onDismissError,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectedOptionTile(
    index: Int,
    lastIndex: Int,
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    ConnectedListRow(
        index = index,
        lastIndex = lastIndex,
        selected = selected,
        enabled = enabled,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (badge != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (selected) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                RadioButton(selected = false, onClick = null)
            }
        }
    }
}
