package com.kinderman.sdo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class SdoActionStyle { PRIMARY, SECONDARY, DESTRUCTIVE }

@Composable
fun SdoActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: SdoActionStyle = SdoActionStyle.SECONDARY,
) {
    if (LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE) {
        CyberGrungeAction(label, onClick, enabled, style, modifier)
        return
    }
    val shape = SdoShapeTokens.control
    val disabledTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    when (style) {
        SdoActionStyle.PRIMARY -> Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.heightIn(min = SdoSpacingTokens.minimumTouchTarget),
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                disabledContentColor = disabledTint,
            ),
        ) { AdaptiveActionLabel(label, color = if (enabled) MaterialTheme.colorScheme.onPrimary else disabledTint) }
        SdoActionStyle.SECONDARY -> OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.heightIn(min = SdoSpacingTokens.minimumTouchTarget),
            shape = shape,
        ) { AdaptiveActionLabel(label, color = if (enabled) MaterialTheme.colorScheme.primary else disabledTint) }
        SdoActionStyle.DESTRUCTIVE -> OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.heightIn(min = SdoSpacingTokens.minimumTouchTarget),
            shape = shape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) { AdaptiveActionLabel(label, color = if (enabled) MaterialTheme.colorScheme.error else disabledTint) }
    }
}

@Composable
fun SdoFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE) {
        CyberGrungeFilterChip(label = label, selected = selected, onClick = onClick, modifier = modifier)
        return
    }
    val labelColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { AdaptiveActionLabel(label, color = labelColor) },
        modifier = modifier.heightIn(min = 48.dp),
        shape = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = MaterialTheme.colorScheme.primary,
        ),
    )
}

@Composable
private fun CyberGrungeFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = .5f)
    } else {
        Color.Transparent
    }
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
        border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, accent),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = accent, containerColor = containerColor),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp),
    ) {
        AdaptiveActionLabel(if (selected) "■ ${label.uppercase()}" else "□ ${label.uppercase()}", color = accent)
    }
}

/** Compact chamfered progress bar for character vitals and session resource meters. */
@Composable
fun SdoResourceBar(
    current: Int,
    maximum: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
) {
    val fraction = if (maximum > 0) (current.toFloat() / maximum.toFloat()).coerceIn(0f, 1f) else 0f
    val shape = CutCornerShape(topEnd = 4.dp, bottomStart = 4.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f))
            .border(0.75.dp, accent.copy(alpha = 0.45f), shape),
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(accent),
            )
        }
    }
}

@Composable
fun <T> SdoResponsiveGrid(
    items: List<T>,
    modifier: Modifier = Modifier,
    minItemWidth: Dp = 132.dp,
    maxColumns: Int = 4,
    horizontalSpacing: Dp = 8.dp,
    verticalSpacing: Dp = 8.dp,
    content: @Composable (T, Modifier) -> Unit,
) {
    val textScale = LocalDensity.current.fontScale * LocalSdoPreferences.current.fontScale.multiplier
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = responsiveColumnCount(
            maxWidth.value, minItemWidth.value, maxColumns, horizontalSpacing.value, textScale,
        )
        androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(verticalSpacing)) {
            items.chunked(columns).forEach { rowItems ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(horizontalSpacing)) {
                    rowItems.forEach { item -> content(item, Modifier.weight(1f)) }
                    repeat(columns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

internal fun responsiveColumnCount(
    widthDp: Float,
    minimumItemWidthDp: Float,
    maxColumns: Int = 4,
    spacingDp: Float = 0f,
    fontScale: Float = 1f,
): Int {
    val textScale = if (fontScale.isFinite()) fontScale.coerceAtLeast(1f) else 1f
    val minimumWidth = minimumItemWidthDp.coerceAtLeast(1f) * textScale
    val spacing = spacingDp.coerceAtLeast(0f)
    return ((widthDp.coerceAtLeast(0f) + spacing) / (minimumWidth + spacing)).toInt()
        .coerceIn(1, maxColumns.coerceAtLeast(1))
}

@PreviewLightDark
@Composable
private fun SdoControlComponentsPreview() {
    SdoTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SdoActionButton("PRIMÁRIO", onClick = {}, style = SdoActionStyle.PRIMARY)
            SdoActionButton("SECUNDÁRIO", onClick = {}, style = SdoActionStyle.SECONDARY)
            SdoFilterChip(label = "FILTRO", selected = true, onClick = {})
        }
    }
}
