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
import com.kinderman.sdo.domain.model.BodyRegionSlot
import com.kinderman.sdo.domain.model.CharacterEquipmentLoadout
import com.kinderman.sdo.domain.model.EquipmentRegions
import com.kinderman.sdo.domain.model.ExclusiveRegionSlot
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.exclusiveRegionSlot
import com.kinderman.sdo.domain.model.handsRequired
import com.kinderman.sdo.domain.model.isBroken
import com.kinderman.sdo.domain.model.isShieldItem
import com.kinderman.sdo.domain.model.isWieldableItem
import com.kinderman.sdo.domain.model.matchesRegion
import com.kinderman.sdo.domain.model.matchesRegionSlot
import com.kinderman.sdo.domain.model.resolvedTargetRegions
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
    regionSlot: BodyRegionSlot,
    inventory: List<InventoryItem>,
    selectedIds: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    var selected by remember(selectedIds) { mutableStateOf(selectedIds) }
    val orderedInventory = remember(inventory, regionSlot) {
        inventory.filter { !it.isBroken && it.matchesRegionSlot(regionSlot) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("VESTIR // ${regionSlot.label.uppercase()}") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                if (orderedInventory.isEmpty()) {
                    Text("Nenhum item vestível compatível com ${regionSlot.label}.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                orderedInventory.forEach { item ->
                    EquipmentPickerRow(
                        item = item,
                        regionSlot = regionSlot,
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
    regionSlot: BodyRegionSlot,
    checked: Boolean,
    onToggle: () -> Unit,
    onCheckChange: (Boolean) -> Unit,
) {
    val regionsLabel = EquipmentRegions.formatSlots(item.resolvedTargetRegions())
    val backNote = if (item.isShieldItem() && regionSlot == EquipmentRegions.BACK_SLOT) " // NAS COSTAS (PG INATIVA)" else ""
    val regionSuffix = regionsLabel.takeIf(String::isNotBlank)?.let { " // $it" }.orEmpty()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().sdoClickable(onClick = onToggle).padding(vertical = 6.dp),
        ) {
            Checkbox(checked, onCheckedChange = onCheckChange)
            Column(Modifier.padding(top = 8.dp)) {
                Text(item.name.ifBlank { "Item sem nome" }, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "PG ${item.pg} // PL ${item.pl}$regionSuffix$backNote",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Picker invoked from HandLeft / HandRight on the Body tab to wield or release weapons and shields. */
@Composable
internal fun HandWieldPickerDialog(
    handSlot: BodyRegionSlot,
    inventory: List<InventoryItem>,
    loadout: CharacterEquipmentLoadout,
    onDismiss: () -> Unit,
    onSelectItem: (InventoryItem) -> Unit,
    onClearHand: () -> Unit,
) {
    val wieldable = remember(inventory) {
        inventory.filter { !it.isBroken && it.isWieldableItem() }
    }
    val currentHeld = loadout.wieldedIn(handSlot)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("EMPUNHAR // ${handSlot.label.uppercase()}") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (wieldable.isEmpty()) {
                    Text("Nenhuma arma ou escudo disponível no inventário.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                wieldable.forEach { item ->
                    HandWieldOptionCard(
                        item = item,
                        isCurrent = currentHeld?.id == item.id,
                        onSelect = { onSelectItem(item) },
                    )
                }
            }
        },
        confirmButton = {
            if (currentHeld != null) {
                SdoTextButton(onClick = onClearHand) { Text("LIBERAR MÃO") }
            }
        },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("FECHAR") } },
    )
}

@Composable
private fun HandWieldOptionCard(
    item: InventoryItem,
    isCurrent: Boolean,
    onSelect: () -> Unit,
) {
    SdoInsetCard(
        modifier = Modifier.fillMaxWidth().sdoClickable(onClick = onSelect),
        contentPadding = 10.dp,
        verticalSpacing = 2.dp,
    ) {
        Text(item.name.ifBlank { "Item sem nome" }, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
        val subtitle = listOfNotNull(
            "${item.handsRequired()} MÃO(S)",
            "PG +${item.pg}".takeIf { item.isShieldItem() },
            "ATUAL".takeIf { isCurrent },
        ).joinToString(" // ")
        SdoMetadataText(subtitle, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
    }
}

internal fun InventoryItem.matchesEquipmentRegion(bodyRegionName: String): Boolean =
    matchesRegion(bodyRegionName)

private fun toggleEquipment(selected: Set<String>, item: InventoryItem, inventory: List<InventoryItem>): Set<String> {
    if (item.id in selected) return selected - item.id
    val slot = item.exclusiveRegionSlot()
    if (slot == ExclusiveRegionSlot.NONE) return selected + item.id
    val conflictingIds = inventory.filter { it.exclusiveRegionSlot() == slot }.mapTo(hashSetOf()) { it.id }
    return (selected - conflictingIds) + item.id
}

@PreviewLightDark
@Composable
private fun EquipmentGlossaryDialogPreview() {
    SdoTheme {
        EquipmentGlossaryDialog(onDismiss = {})
    }
}
