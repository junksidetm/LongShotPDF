package com.mrdarksidetm.longshotpdf.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive connected grouped list matching Wallet-Flutter's
 * ExpressiveConnectedList (June / FOSS architecture):
 * 28dp outer boundary corners, 8dp inner connected corners, 2dp gap,
 * and bouncy spring corner morphing to 28dp when pressed.
 */
@Composable
fun ConnectedListSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, bottom = 8.dp)
    )
}

@Composable
fun <T> ExpressiveConnectedList(
    items: List<T>,
    modifier: Modifier = Modifier,
    outerRadius: Dp = 28.dp,
    innerRadius: Dp = 8.dp,
    gap: Dp = 2.dp,
    itemColor: Color? = null,
    key: ((index: Int, item: T) -> Any)? = null,
    itemContent: @Composable (index: Int, item: T, shape: RoundedCornerShape) -> Unit
) {
    if (items.isEmpty()) return
    val isDark = isSystemInDarkTheme()
    val defaultContainer = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val bg = itemColor ?: defaultContainer

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        items.forEachIndexed { index, item ->
            if (key != null) {
                androidx.compose.runtime.key(key(index, item)) {
                    ConnectedListSlot(index, items.lastIndex, outerRadius, innerRadius, bg) { shape ->
                        itemContent(index, item, shape)
                    }
                }
            } else {
                ConnectedListSlot(index, items.lastIndex, outerRadius, innerRadius, bg) { shape ->
                    itemContent(index, item, shape)
                }
            }
        }
    }
}

@Composable
private fun ConnectedListSlot(
    index: Int,
    lastIndex: Int,
    outerRadius: Dp,
    innerRadius: Dp,
    containerColor: Color,
    content: @Composable (shape: RoundedCornerShape) -> Unit
) {
    val isFirst = index == 0
    val isLast = index == lastIndex
    val shape = RoundedCornerShape(
        topStart = if (isFirst) outerRadius else innerRadius,
        topEnd = if (isFirst) outerRadius else innerRadius,
        bottomStart = if (isLast) outerRadius else innerRadius,
        bottomEnd = if (isLast) outerRadius else innerRadius
    )
    Surface(
        shape = shape,
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        content(shape)
    }
}

/**
 * Clickable connected row with Wallet-Flutter-style bouncy corner morphing on press.
 */
@Composable
fun ConnectedListRow(
    index: Int,
    lastIndex: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    outerRadius: Dp = 28.dp,
    innerRadius: Dp = 8.dp,
    containerColor: Color? = null,
    content: @Composable () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val defaultBg = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (isDark) 0.55f else 0.72f)
    } else if (isDark) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val bg = containerColor ?: defaultBg

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val spec = spring<Dp>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)

    val topR by animateDpAsState(
        targetValue = if (pressed || index == 0) outerRadius else innerRadius,
        animationSpec = spec,
        label = "topCorner"
    )
    val bottomR by animateDpAsState(
        targetValue = if (pressed || index == lastIndex) outerRadius else innerRadius,
        animationSpec = spec,
        label = "bottomCorner"
    )
    val shape = RoundedCornerShape(topStart = topR, topEnd = topR, bottomStart = bottomR, bottomEnd = bottomR)

    Surface(
        shape = shape,
        color = bg,
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        content()
    }
}
