package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.model.BodyIntegrity
import com.kinderman.sdo.domain.model.BodyRegionSlot
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterEquipmentLoadout
import com.kinderman.sdo.domain.model.EquipmentRegionPreset
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.WieldHandSelection
import com.kinderman.sdo.domain.model.canonicalBodyState
import com.kinderman.sdo.domain.model.handsRequired
import com.kinderman.sdo.domain.model.resolvedTargetRegions
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoTextButton

/** Focused picker for choosing which hand(s) wield a weapon or shield. */
@Composable
internal fun WieldHandPickerDialog(
    character: Character,
    item: InventoryItem,
    loadout: CharacterEquipmentLoadout,
    onDismiss: () -> Unit,
    onSelect: (WieldHandSelection) -> Unit,
) {
    val body = remember(character.bodyState, character.bodyRegions) { character.canonicalBodyState() }
    val leftDestroyed = body.region(BodyRegionSlot.HandLeft).state == BodyIntegrity.Destroyed
    val rightDestroyed = body.region(BodyRegionSlot.HandRight).state == BodyIntegrity.Destroyed
    val twoHanded = item.handsRequired() >= 2
    val options = if (twoHanded) {
        listOf(WieldHandSelection.BOTH)
    } else {
        listOf(WieldHandSelection.RIGHT, WieldHandSelection.LEFT)
    }
    var selected by remember(item.id) {
        mutableStateOf(
            WieldHandSelection.fromSlots(loadout.wieldedHandsOf(item.id))?.takeIf { it in options }
                ?: options.first(),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("EMPUNHAR // ${item.name.ifBlank { "ITEM" }.uppercase()}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (twoHanded) {
                        "Este item exige 2 mãos. Empunhá-lo substituirá quaisquer itens atualmente nas mãos."
                    } else {
                        "Escolha em qual mão empunhar. Se a mão estiver ocupada, o item anterior será guardado."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                options.forEach { option ->
                    WieldHandOptionCard(
                        option = option,
                        selected = selected == option,
                        itemId = item.id,
                        loadout = loadout,
                        leftDestroyed = leftDestroyed,
                        rightDestroyed = rightDestroyed,
                        onSelect = { selected = option },
                    )
                }
            }
        },
        confirmButton = { SdoTextButton(onClick = { onSelect(selected) }) { Text("EMPUNHAR") } },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )
}

@Composable
private fun WieldHandOptionCard(
    option: WieldHandSelection,
    selected: Boolean,
    itemId: String,
    loadout: CharacterEquipmentLoadout,
    leftDestroyed: Boolean,
    rightDestroyed: Boolean,
    onSelect: () -> Unit,
) {
    val currentHolders = option.slots.mapNotNull { slot ->
        loadout.wieldedIn(slot)?.takeIf { it.id != itemId }?.let { "${slot.label}: ${it.name}" }
    }.distinct()
    val handWarning = listOfNotNull(
        "Mão esquerda destruída".takeIf { BodyRegionSlot.HandLeft in option.slots && leftDestroyed },
        "Mão direita destruída".takeIf { BodyRegionSlot.HandRight in option.slots && rightDestroyed },
    )
    SdoInsetCard(contentPadding = 10.dp, verticalSpacing = 4.dp) {
        SdoFilterChip(label = option.label, selected = selected, onClick = onSelect)
        if (currentHolders.isNotEmpty()) {
            SdoMetadataText(
                "SUBSTITUI // ${currentHolders.joinToString()}",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (handWarning.isNotEmpty()) {
            Text(
                "ALERTA // ${handWarning.joinToString()}",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

/** Focused multi-region picker for wearing an item on 1+ body regions from the Inventory tab. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WearRegionsPickerDialog(
    item: InventoryItem,
    currentlyWorn: List<BodyRegionSlot>,
    onDismiss: () -> Unit,
    onConfirm: (Set<BodyRegionSlot>) -> Unit,
) {
    val initialSelection = remember(item.id, currentlyWorn) {
        (currentlyWorn.takeIf { it.isNotEmpty() } ?: item.resolvedTargetRegions()).toSet()
    }
    var selected by remember(item.id) { mutableStateOf(initialSelection) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("VESTIR // ${item.name.ifBlank { "ITEM" }.uppercase()}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Selecione em quais regiões corporais este item ficará vestido.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                BodyRegionMultiSelector(
                    selected = selected,
                    onSelectionChange = { selected = it },
                )
            }
        },
        confirmButton = {
            SdoTextButton(
                onClick = { onConfirm(selected) },
                enabled = selected.isNotEmpty(),
            ) { Text("VESTIR") }
        },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )
}

/** Reusable multi-region selector with quick presets shared by WearRegionsPickerDialog and CustomItemEditorDialog. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BodyRegionMultiSelector(
    selected: Set<BodyRegionSlot>,
    onSelectionChange: (Set<BodyRegionSlot>) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SdoMetadataText("ATALHOS DE REGIÃO", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EquipmentRegionPreset.entries.forEach { preset ->
                val allSelected = preset.slots.all(selected::contains)
                SdoFilterChip(
                    label = preset.label,
                    selected = allSelected,
                    onClick = {
                        onSelectionChange(if (allSelected) selected - preset.slots.toSet() else selected + preset.slots)
                    },
                )
            }
        }
        SdoMetadataText("REGIÕES INDIVIDUAIS (D10)", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BodyRegionSlot.entries.forEach { slot ->
                val active = slot in selected
                SdoFilterChip(
                    label = slot.label,
                    selected = active,
                    onClick = { onSelectionChange(if (active) selected - slot else selected + slot) },
                )
            }
        }
    }
}
