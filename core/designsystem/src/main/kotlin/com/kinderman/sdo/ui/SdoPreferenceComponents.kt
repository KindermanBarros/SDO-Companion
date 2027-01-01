package com.kinderman.sdo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp

data class SdoToggleOption(
    val label: String,
    val selected: Boolean,
    val onChange: (Boolean) -> Unit,
)

@Composable
fun SdoTogglePanel(
    title: String,
    options: List<SdoToggleOption>,
    modifier: Modifier = Modifier,
) {
    val cybergrunge = LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE
    TechPanel(modifier = modifier, accent = MaterialTheme.colorScheme.secondary) {
        TelemetryTag(title)
        options.forEach { option ->
            if (cybergrunge) {
                CyberGrungeToggleRow(option)
            } else {
                StandardToggleRow(option)
            }
        }
    }
}

@Composable
private fun StandardToggleRow(option: SdoToggleOption) {
    val shape = CutCornerShape(topEnd = 10.dp, bottomStart = 6.dp)
    val borderColor = if (option.selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), shape)
            .border(1.dp, borderColor, shape)
            .clip(shape)
            .clickable { option.onChange(!option.selected) }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = option.label,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = option.selected, onCheckedChange = option.onChange)
    }
}

@Composable
private fun CyberGrungeToggleRow(option: SdoToggleOption) {
    val accent = if (option.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Row(
        Modifier.fillMaxWidth()
            .border(1.dp, accent, CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp))
            .clip(CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp))
            .clickable { option.onChange(!option.selected) }
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (option.selected) "ON//" else "OFF/", color = accent, style = MaterialTheme.typography.labelSmall)
        Text(option.label.uppercase(), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Box(Modifier.width(34.dp).height(14.dp).border(1.dp, accent).padding(2.dp)) {
            if (option.selected) Box(Modifier.fillMaxWidth(.68f).height(8.dp).background(accent).align(Alignment.CenterEnd))
        }
    }
}

@Composable
fun SdoRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    RadioButton(selected = selected, onClick = onClick, modifier = modifier)
}

@Composable
fun <T> SdoChoicePanel(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    description: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    optionBadge: @Composable (T) -> Unit = {},
) {
    val movableBadge = remember(optionBadge) { movableContentOf(optionBadge) }
    TechPanel(modifier = modifier, accent = MaterialTheme.colorScheme.primary) {
        TelemetryTag(title)
        options.forEach { option ->
            if (LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE) {
                CyberGrungeChoiceRow(
                    label = label(option), description = description(option), selected = option == selected,
                    onClick = { onSelect(option) }, badge = { movableBadge(option) },
                )
                return@forEach
            }
            StandardChoiceCard(
                label = label(option),
                description = description(option),
                selected = option == selected,
                onClick = { onSelect(option) },
                badge = { movableBadge(option) },
            )
        }
    }
}

@Composable
private fun StandardChoiceCard(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    badge: @Composable () -> Unit,
) {
    val shape = CutCornerShape(topEnd = 12.dp, bottomStart = 8.dp)
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(containerColor, shape)
            .border(if (selected) 1.5.dp else 1.dp, borderColor, shape)
            .clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                TelemetryTag("ATIVO", MaterialTheme.colorScheme.primary)
            }
        }
        badge()
        Text(
            text = description,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@PreviewLightDark
@Composable
private fun SdoTogglePanelPreview() {
    SdoTheme {
        SdoTogglePanel(
            title = "PREFERÊNCIAS",
            options = listOf(
                SdoToggleOption("MODO COMPACTO", selected = true, onChange = {}),
                SdoToggleOption("ANIMAÇÕES", selected = false, onChange = {}),
            ),
        )
    }
}
