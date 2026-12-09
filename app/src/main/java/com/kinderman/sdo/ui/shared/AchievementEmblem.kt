package com.kinderman.sdo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.model.AchievementIcon

@Composable
fun AchievementEmblem(icon: AchievementIcon, label: String, modifier: Modifier = Modifier) {
    val paths = remember(icon) {
        runCatching { icon.paths.map { PathParser().parsePathString(it).toPath() } }.getOrDefault(emptyList())
    }
    val tint = MaterialTheme.colorScheme.primary
    Canvas(modifier.size(40.dp).semantics { contentDescription = label }) {
        if (!icon.isValid()) return@Canvas
        val box = icon.viewBox
        val scale = minOf(size.width / box[2], size.height / box[3])
        withTransform({
            translate((size.width - box[2] * scale) / 2, (size.height - box[3] * scale) / 2)
            scale(scale, scale, pivot = androidx.compose.ui.geometry.Offset.Zero)
            translate(-box[0], -box[1])
        }) { paths.forEach { drawPath(it, tint) } }
    }
}
