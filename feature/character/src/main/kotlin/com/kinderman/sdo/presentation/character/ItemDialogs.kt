package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kinderman.sdo.domain.catalog.EquipmentGlossary
import com.kinderman.sdo.domain.catalog.GlossaryEntry
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.matchesRegion
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.sdoClickable
import androidx.compose.ui.tooling.preview.PreviewLightDark

@Composable
internal fun EquipmentGlossaryDialog(
    onUse: ((GlossaryEntry) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var section by remember { mutableStateOf("Termos") }
    var group by remember { mutableStateOf("Todos") }
    val sections = remember { listOf("Termos", "Materiais", "Armas") }
    val groups = remember(section) {
        EquipmentGlossary.entries.filter { it.section == section }.map { it.group }.distinct().sorted()
    }
    val filtered = remember(query, section, group) {
        filterGlossaryEntries(query, section, group)
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "GLOSSÁRIO DE EQUIPAMENTOS",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    SdoTextButton(onClick = onDismiss) { Text("FECHAR") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                GlossaryFilterHeader(
                    query = query,
                    section = section,
                    group = group,
                    sections = sections,
                    groups = groups,
                    resultCount = filtered.size,
                    onQueryChange = { query = it },
                    onSectionChange = { sec ->
                        section = sec
                        group = "Todos"
                    },
                    onGroupChange = { group = it },
                )
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(filtered, key = { index, entry -> "${entry.section}:${entry.group}:${entry.referenceId}:${entry.term}:$index" }) { _, entry ->
                        GlossaryEntryCard(entry = entry, onUse = onUse)
                    }
                }
            }
        }
    }
}

private fun filterGlossaryEntries(query: String, section: String, group: String): List<GlossaryEntry> {
    val needle = query.trim()
    return EquipmentGlossary.entries.filter { entry ->
        val matchesSection = entry.section == section
        val matchesGroup = group == "Todos" || entry.group == group
        val matchesQuery = needle.isEmpty() ||
            listOf(entry.term, entry.group, entry.definition).any { it.contains(needle, ignoreCase = true) }
        matchesSection && matchesGroup && matchesQuery
    }.sortedWith(compareBy({ it.group }, { it.term }))
}

@Composable
private fun GlossaryFilterHeader(
    query: String,
    section: String,
    group: String,
    sections: List<String>,
    groups: List<String>,
    resultCount: Int,
    onQueryChange: (String) -> Unit,
    onSectionChange: (String) -> Unit,
    onGroupChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HudTextField("Buscar termo, item ou material", query, onValue = onQueryChange)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            sections.forEach { sec ->
                SdoFilterChip(
                    label = sec,
                    selected = section == sec,
                    onClick = { onSectionChange(sec) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SdoFilterChip(
                label = "Todos",
                selected = group == "Todos",
                onClick = { onGroupChange("Todos") },
            )
            groups.forEach { grp ->
                SdoFilterChip(
                    label = grp,
                    selected = group == grp,
                    onClick = { onGroupChange(if (group == grp) "Todos" else grp) },
                )
            }
        }
        SdoMetadataText(
            text = "RESULTADOS // $resultCount",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun GlossaryEntryCard(
    entry: GlossaryEntry,
    onUse: ((GlossaryEntry) -> Unit)?,
) {
    SdoInsetCard(contentPadding = 12.dp, verticalSpacing = 4.dp) {
        Text(entry.term, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
        SdoMetadataText(entry.group.uppercase(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        Text(entry.definition, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        if (onUse != null && entry.referenceId.isNotBlank()) {
            SdoTextButton(onClick = { onUse(entry) }) { Text("USAR COMO BASE") }
        }
    }
}

@Composable
internal fun EquipmentPickerDialog(
    regionName: String,
    inventory: List<InventoryItem>,
    selectedIds: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    var selected by remember(selectedIds) { mutableStateOf(selectedIds) }
    val orderedInventory = remember(inventory, regionName) {
        inventory.filter { it.matchesEquipmentRegion(regionName) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("EQUIPAR // ${regionName.uppercase()}") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                if (orderedInventory.isEmpty()) {
                    Text("Nenhum item equipável nesta região.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                orderedInventory.forEach { item ->
                    EquipmentPickerRow(
                        item = item,
                        regionName = regionName,
                        checked = item.id in selected,
                        onToggle = { selected = toggleEquipment(selected, item, inventory) },
                        onCheckChange = { value ->
                            selected = if (value) toggleEquipment(selected, item, inventory) else selected - item.id
                        },
                    )
                }
            }
        },
        confirmButton = { SdoTextButton(onClick = { onConfirm(selected) }) { Text("APLICAR") } },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )
}

@Composable
private fun EquipmentPickerRow(
    item: InventoryItem,
    regionName: String,
    checked: Boolean,
    onToggle: () -> Unit,
    onCheckChange: (Boolean) -> Unit,
) {
    val compatible = item.matchesRegion(regionName)
    val regionSuffix = item.region.takeIf(String::isNotBlank)?.let { " // $it" }.orEmpty()
    val compatibleSuffix = if (compatible) " // COMPATÍVEL" else ""
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().sdoClickable(enabled = compatible, onClick = onToggle).padding(vertical = 6.dp),
        ) {
            Checkbox(checked, enabled = compatible, onCheckedChange = onCheckChange)
            Column(Modifier.padding(top = 8.dp)) {
                Text(item.name.ifBlank { "Item sem nome" }, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "PG ${item.pg} // PL ${item.pl}$regionSuffix$compatibleSuffix",
                    color = if (compatible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

internal fun InventoryItem.matchesEquipmentRegion(bodyRegionName: String): Boolean {
    return matchesRegion(bodyRegionName)
}

private fun toggleEquipment(selected: Set<String>, item: InventoryItem, inventory: List<InventoryItem>): Set<String> {
    if (item.id in selected) return selected - item.id
    if (!item.usesExclusiveRegionSlot()) return selected + item.id
    val conflictingIds = inventory.filter { it.exclusiveSlot() == item.exclusiveSlot() }.mapTo(hashSetOf()) { it.id }
    return (selected - conflictingIds) + item.id
}

private fun InventoryItem.usesExclusiveRegionSlot(): Boolean = exclusiveSlot().isNotBlank()

private fun InventoryItem.exclusiveSlot(): String = when {
    category.equals("Armadura", true) -> "armadura"
    category.equals("Acessório", true) -> "acessório"
    else -> ""
}

@PreviewLightDark
@Composable
private fun EquipmentGlossaryDialogPreview() {
    SdoTheme {
        EquipmentGlossaryDialog(onDismiss = {})
    }
}
