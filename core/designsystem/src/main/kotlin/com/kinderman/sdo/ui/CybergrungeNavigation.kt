package com.kinderman.sdo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class SdoNavigationItem(
    val label: String,
    val selected: Boolean,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
fun SdoNavigationRail(items: List<SdoNavigationItem>, modifier: Modifier = Modifier) {
    if (LocalSdoPreferences.current.visualMode != SdoVisualMode.CYBERGRUNGE) {
        NavigationRail(modifier.widthIn(min = 92.dp)) {
            items.forEach { item ->
                NavigationRailItem(
                    selected = item.selected,
                    onClick = item.onClick,
                    icon = { Icon(item.icon, null) },
                    label = { SdoNavigationLabel(item.label) },
                )
            }
        }
        return
    }
    Column(
        modifier.fillMaxHeight().width(136.dp)
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .7f))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
            .verticalScroll(rememberScrollState())
            .selectableGroup()
            .padding(vertical = 14.dp, horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.CenterHorizontally))
        Text("SDO//OS", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(7.dp))
        items.forEachIndexed { index, item ->
            val accent = if (item.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .border(1.dp, accent, CutCornerShape(topEnd = 9.dp, bottomStart = 9.dp))
                    .clip(CutCornerShape(topEnd = 9.dp, bottomStart = 9.dp))
                    .background(if (item.selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = .45f) else MaterialTheme.colorScheme.surface)
                    .selectable(selected = item.selected, role = Role.Tab, onClick = item.onClick)
                    .padding(horizontal = 9.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(if (item.selected) "▶ 0${index + 1}" else "0${index + 1}", color = accent, style = MaterialTheme.typography.labelSmall)
                    AdaptiveSingleLineText(
                        text = item.label.uppercase(),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelSmall,
                        minimumSize = 7.sp,
                    )
                }
            }
        }
    }
}

@Composable
fun SdoNavigationBar(items: List<SdoNavigationItem>, modifier: Modifier = Modifier) {
    if (LocalSdoPreferences.current.visualMode != SdoVisualMode.CYBERGRUNGE) {
        NavigationBar(modifier) {
            items.forEach { item ->
                NavigationBarItem(
                    selected = item.selected,
                    onClick = item.onClick,
                    icon = { Icon(item.icon, null) },
                    label = { SdoNavigationLabel(item.label) },
                )
            }
        }
        return
    }
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .7f))
            .navigationBarsPadding()
            .selectableGroup()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        items.forEachIndexed { index, item ->
            val shape = CutCornerShape(topEnd = 9.dp, bottomStart = 9.dp)
            val accent = if (item.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            Column(
                Modifier.weight(1f).heightIn(min = 48.dp).border(1.dp, accent, shape).clip(shape)
                    .background(if (item.selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = .5f) else MaterialTheme.colorScheme.surface)
                    .selectable(selected = item.selected, role = Role.Tab, onClick = item.onClick)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                AdaptiveSingleLineText(
                    text = item.label.uppercase(),
                    color = if (item.selected) accent else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.sp),
                    minimumSize = 6.sp,
                )
            }
        }
    }
}

@Composable
private fun SdoNavigationLabel(label: String) {
    AdaptiveSingleLineText(
        text = label,
        color = LocalContentColor.current,
        style = MaterialTheme.typography.labelMedium.copy(textAlign = TextAlign.Center),
        minimumSize = 8.sp,
    )
}

@PreviewLightDark
@Composable
private fun SdoNavigationBarPreview() {
    SdoTheme {
        SdoNavigationBar(
            items = listOf(
                SdoNavigationItem(label = "FICHAS", selected = true, icon = Icons.Default.Warning, onClick = {}),
                SdoNavigationItem(label = "DIÁRIO", selected = false, icon = Icons.Default.Warning, onClick = {}),
            ),
        )
    }
}
