package com.kinderman.sdo.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.model.AchievementIcon

@Composable
fun AchievementEmblem(
    icon: AchievementIcon,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 32.dp,
) {
    val paths = remember(icon) {
        runCatching { icon.paths.map { PathParser().parsePathString(it).toPath() } }.getOrDefault(emptyList())
    }
    Canvas(modifier.size(size).semantics { contentDescription = label }) {
        if (!icon.isValid()) return@Canvas
        val box = icon.viewBox
        val scale = minOf(this.size.width / box[2], this.size.height / box[3])
        withTransform({
            translate((this.size.width - box[2] * scale) / 2, (this.size.height - box[3] * scale) / 2)
            scale(scale, scale, pivot = Offset.Zero)
            translate(-box[0], -box[1])
        }) { paths.forEach { drawPath(it, tint) } }
    }
}

@Composable
fun AchievementEmblemBadge(
    icon: AchievementIcon,
    label: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    iconSize: Dp = 28.dp,
    selected: Boolean = false,
) {
    val shape = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp)
    Surface(
        modifier = modifier,
        shape = shape,
        color = if (selected) accent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, accent.copy(alpha = if (selected) 0.95f else 0.55f)),
    ) {
        Box(
            modifier = Modifier.padding(7.dp),
            contentAlignment = Alignment.Center,
        ) {
            AchievementEmblem(icon = icon, label = label, tint = accent, size = iconSize)
        }
    }
}
