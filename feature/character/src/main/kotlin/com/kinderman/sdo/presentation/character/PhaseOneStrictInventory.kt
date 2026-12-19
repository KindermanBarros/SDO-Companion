package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.catalog.ItemCreationRules
import com.kinderman.sdo.domain.catalog.installEnhancement
import com.kinderman.sdo.domain.catalog.rechargeEnhancement
import com.kinderman.sdo.domain.catalog.removeEnhancement
import com.kinderman.sdo.domain.catalog.spendEnhancementCharge
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterEquipmentLoadout
import com.kinderman.sdo.domain.model.EquipmentRegions
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.InventorySectionGroup
import com.kinderman.sdo.domain.model.InventoryState
import com.kinderman.sdo.domain.model.ItemAcquisitionSource
import com.kinderman.sdo.domain.model.ItemEffect
import com.kinderman.sdo.domain.model.ItemEffectType
import com.kinderman.sdo.domain.model.ResolvedItemCategory
import com.kinderman.sdo.domain.model.WieldHandSelection
import com.kinderman.sdo.domain.model.addInventoryItem
import com.kinderman.sdo.domain.model.durabilityLabel
import com.kinderman.sdo.domain.model.effectiveLoad
import com.kinderman.sdo.domain.model.equipmentLoadout
import com.kinderman.sdo.domain.model.handsRequired
import com.kinderman.sdo.domain.model.initialCreationCost
import com.kinderman.sdo.domain.model.inventoryState
import com.kinderman.sdo.domain.model.isBodyEquippableItem
import com.kinderman.sdo.domain.model.isBroken
import com.kinderman.sdo.domain.model.isContainerItem
import com.kinderman.sdo.domain.model.isScrap
import com.kinderman.sdo.domain.model.isShieldItem
import com.kinderman.sdo.domain.model.isWeaponItem
import com.kinderman.sdo.domain.model.isWieldableItem
import com.kinderman.sdo.domain.model.recycleBrokenItem
import com.kinderman.sdo.domain.model.replaceInventoryItem
import com.kinderman.sdo.domain.model.resolvedCategory
import com.kinderman.sdo.domain.model.resolvedTargetRegions
import com.kinderman.sdo.domain.model.wearInventoryItem
import com.kinderman.sdo.domain.model.wearShieldOnBack
import com.kinderman.sdo.domain.model.wieldInventoryItem
import com.kinderman.sdo.domain.model.withItemInventoryState
import com.kinderman.sdo.domain.model.withRemovedAshInventoryItem
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoCompactFilterBar
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoSectionHeaderWithInfo
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.sdoClickable

@Composable
fun PhaseOneStrictInventorySection(
    character: Character,
    catalog: List<CatalogEntry>,
    enabled: Boolean,
    onChange: (Character) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showGlossary by rememberSaveable(character.id) { mutableStateOf(false) }
    var inventoryQuery by rememberSaveable(character.id) { mutableStateOf("") }
    var inventoryCategory by rememberSaveable(character.id) { mutableStateOf("") }
    var inventorySort by rememberSaveable(character.id) { mutableStateOf(InventorySort.DEFAULT) }
    var editingItemId by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var wieldingItemId by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var wearingItemId by rememberSaveable(character.id) { mutableStateOf<String?>(null) }

    val loadout = remember(character.inventory, character.bodyState, character.bodyRegions) {
        character.equipmentLoadout()
    }
    val spentHeritage = remember(character.inventory) { character.inventory.sumOf(InventoryItem::initialCreationCost) }
    val remainingHeritage = (ItemCreationRules.HERITAGE_BUDGET - spentHeritage).coerceAtLeast(0)
    val resolvedCategories = remember(character.inventory) {
        character.inventory.associate { it.id to it.resolvedCategory() }
    }
    val categories = remember(resolvedCategories) {
        buildMap {
            InventorySectionGroup.entries.forEach { put("group:" + it.name, it.label) }
            resolvedCategories.values.sortedBy(ResolvedItemCategory::displayLabel).forEach {
                put(it.filterKey, it.displayLabel)
            }
        }
    }
    val materialNames = remember {
        (ItemCreationRules.weaponMaterials + ItemCreationRules.armorMaterials).associate { it.id to it.name }
    }
    val sortLabels = InventorySort.entries.associateWith { stringResource(it.labelRes) }
    val visibleItems = remember(character.inventory, inventoryQuery, inventoryCategory, inventorySort) {
        filterAndSortInventory(
            inventory = character.inventory,
            resolvedCategories = resolvedCategories,
            categories = categories,
            materialNames = materialNames,
            query = inventoryQuery,
            category = inventoryCategory,
            sort = inventorySort,
        )
    }

    TechPanel(modifier = modifier) {
        SdoSectionHeaderWithInfo(
            index = "10",
            title = "Inventário",
            infoTitle = EquipmentInfoGuide.INVENTORY_INFO_TITLE,
            infoSummary = EquipmentInfoGuide.INVENTORY_INFO_SUMMARY,
            infoItems = EquipmentInfoGuide.inventoryItems,
        )
        InventoryLoadSummary(character, loadout)
        StrictInventoryFilterBar(
            query = inventoryQuery,
            category = inventoryCategory,
            categories = categories,
            sort = inventorySort,
            sortLabels = sortLabels,
            onQueryChange = { inventoryQuery = it },
            onCategoryChange = { inventoryCategory = it },
            onSortChange = { inventorySort = it },
            onClear = {
                inventoryQuery = ""
                inventoryCategory = ""
                inventorySort = InventorySort.DEFAULT
            },
        )
        StrictInventoryGroupedList(
            character = character,
            loadout = loadout,
            visibleItems = visibleItems,
            resolvedCategories = resolvedCategories,
            materialNames = materialNames,
            enabled = enabled,
            onRequestEdit = { editingItemId = it },
            onRequestWield = { wieldingItemId = it },
            onRequestWear = { wearingItemId = it },
            onChange = onChange,
        )
        StrictInventoryFooterActions(
            character = character,
            catalog = catalog,
            remainingHeritage = remainingHeritage,
            enabled = enabled,
            onOpenGlossary = { showGlossary = true },
            onChange = onChange,
        )
    }

    InventorySectionDialogs(
        character = character,
        loadout = loadout,
        showGlossary = showGlossary,
        editingItemId = editingItemId,
        wieldingItemId = wieldingItemId,
        wearingItemId = wearingItemId,
        onDismissGlossary = { showGlossary = false },
        onDismissEdit = { editingItemId = null },
        onDismissWield = { wieldingItemId = null },
        onDismissWear = { wearingItemId = null },
        onChange = onChange,
    )
}

@Composable
private fun InventorySectionDialogs(
    character: Character,
    loadout: CharacterEquipmentLoadout,
    showGlossary: Boolean,
    editingItemId: String?,
    wieldingItemId: String?,
    wearingItemId: String?,
    onDismissGlossary: () -> Unit,
    onDismissEdit: () -> Unit,
    onDismissWield: () -> Unit,
    onDismissWear: () -> Unit,
    onChange: (Character) -> Unit,
) {
    if (showGlossary) {
        StrictInventoryGlossaryDialog(
            character = character,
            onDismiss = onDismissGlossary,
            onChange = onChange,
        )
    }
    editingItemId?.let { loadout.itemsById[it] }?.let { item ->
        CustomItemEditorDialog(
            onDismiss = onDismissEdit,
            existingItem = item,
            onConfirm = { updated ->
                onChange(character.replaceInventoryItem(updated))
                onDismissEdit()
            },
        )
    }
    wieldingItemId?.let { loadout.itemsById[it] }?.let { item ->
        WieldHandPickerDialog(
            character = character,
            item = item,
            loadout = loadout,
            onDismiss = onDismissWield,
            onSelect = { hand ->
                onChange(character.wieldInventoryItem(item.id, hand, replaceOccupied = true))
                onDismissWield()
            },
        )
    }
    wearingItemId?.let { loadout.itemsById[it] }?.let { item ->
        WearRegionsPickerDialog(
            item = item,
            currentlyWorn = loadout.wornRegionsOf(item.id),
            onDismiss = onDismissWear,
            onConfirm = { slots ->
                onChange(character.wearInventoryItem(item.id, slots))
                onDismissWear()
            },
        )
    }
}

@Composable
private fun InventoryLoadSummary(
    character: Character,
    loadout: CharacterEquipmentLoadout,
) {
    val rightHand = loadout.wieldedIn(com.kinderman.sdo.domain.model.BodyRegionSlot.HandRight)?.name ?: "Livre"
    val leftHand = loadout.wieldedIn(com.kinderman.sdo.domain.model.BodyRegionSlot.HandLeft)?.name ?: "Livre"
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "CARGA ${character.currentLoad} / ${character.maximumLoad}",
            color = if (character.currentLoad > character.maximumLoad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleLarge,
        )
        SdoMetadataText(
            "MÃO DIR.: $rightHand // MÃO ESQ.: $leftHand // ACESSO RÁPIDO ${loadout.quickAccessItems.size}/2",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
        when {
            character.currentLoad >= character.maximumLoad + 4 ->
                Text("IMÓVEL // sem Movimento ou Esquiva; abandone Carga", color = MaterialTheme.colorScheme.error)
            character.currentLoad > character.maximumLoad ->
                Text("SOBRECARREGADO // −5 m, −2 Esquiva, Desvantagem física e corrida +1 PE", color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun StrictInventoryGroupedList(
    character: Character,
    loadout: CharacterEquipmentLoadout,
    visibleItems: List<InventoryItem>,
    resolvedCategories: Map<String, ResolvedItemCategory>,
    materialNames: Map<String, String>,
    enabled: Boolean,
    onRequestEdit: (String) -> Unit,
    onRequestWield: (String) -> Unit,
    onRequestWear: (String) -> Unit,
    onChange: (Character) -> Unit,
) {
    val grouped = remember(visibleItems, resolvedCategories) {
        visibleItems.groupBy { resolvedCategories.getValue(it.id).sectionGroup }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (visibleItems.isEmpty()) {
            Text(
                stringResource(R.string.inventory_no_results),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        InventorySectionGroup.entries.forEach { group ->
            val visible = grouped[group].orEmpty()
            if (visible.isNotEmpty()) {
                SdoMetadataText(
                    stringResource(R.string.inventory_group_summary, group.label, visible.size, visible.sumOf(InventoryItem::effectiveLoad)),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            for (item in visible) key(item.id) {
                StrictInventoryItemCard(
                    character = character,
                    loadout = loadout,
                    item = item,
                    displayCategory = resolvedCategories.getValue(item.id).displayLabel,
                    materialNames = materialNames,
                    enabled = enabled,
                    onRequestEdit = { onRequestEdit(item.id) },
                    onRequestWield = { onRequestWield(item.id) },
                    onRequestWear = { onRequestWear(item.id) },
                    onChange = onChange,
                )
            }
        }
    }
}

@Composable
private fun StrictInventoryFooterActions(
    character: Character,
    catalog: List<CatalogEntry>,
    remainingHeritage: Int,
    enabled: Boolean,
    onOpenGlossary: () -> Unit,
    onChange: (Character) -> Unit,
) {
    val modalMode = if (character.isInCreation) ItemModalMode.Creation(remainingHeritage) else ItemModalMode.Sheet
    val canAcquire = enabled && (!character.isInCreation || remainingHeritage > 0)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        InventoryAcquisitionActions(
            character = character,
            catalog = catalog,
            mode = modalMode,
            enabled = canAcquire,
            onChange = onChange,
        )
        if (character.isInCreation && remainingHeritage == 0) {
            SdoMetadataText(
                "LIMITE DE PH ATINGIDO // remova ou altere um item de herança para adicionar outro.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        SdoTextButton(onClick = onOpenGlossary, modifier = Modifier.fillMaxWidth()) { Text("CONSULTAR GLOSSÁRIOS") }
        if (character.isInCreation && remainingHeritage > 0) {
            SdoMetadataText(
                "CRIAÇÃO INICIAL // $remainingHeritage / ${ItemCreationRules.HERITAGE_BUDGET} PH RESTANTES",
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun StrictInventoryGlossaryDialog(
    character: Character,
    onDismiss: () -> Unit,
    onChange: (Character) -> Unit,
) {
    EquipmentGlossaryDialog(
        onDismiss = onDismiss,
        onUse = if (character.isInCreation) null else { entry ->
            val category = if (entry.section == "Armas") "Arma" else "Item"
            onChange(character.addInventoryItem(InventoryItem(name = entry.term, category = category, effect = entry.definition)))
            onDismiss()
        },
    )
}

@Composable
private fun StrictInventoryItemCard(
    character: Character,
    loadout: CharacterEquipmentLoadout,
    item: InventoryItem,
    displayCategory: String,
    materialNames: Map<String, String>,
    enabled: Boolean,
    onRequestEdit: () -> Unit,
    onRequestWield: () -> Unit,
    onRequestWear: () -> Unit,
    onChange: (Character) -> Unit,
) {
    val context = LocalContext.current
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    val compactDetails = buildCompactItemDetails(character, loadout, item)

    SdoInsetCard(contentPadding = 12.dp, verticalSpacing = 6.dp) {
        StrictInventoryItemHeader(
            item = item,
            compactDetails = compactDetails,
            expanded = expanded,
            enabled = enabled,
            onToggleExpand = { expanded = !expanded },
            onRemove = {
                runCatching {
                    if (item.linkedAshId.isNotBlank()) character.withRemovedAshInventoryItem(item.id)
                    else character.removeInventoryItem(item.id)
                }.onSuccess(onChange).onFailure {
                    android.widget.Toast.makeText(context, it.message, android.widget.Toast.LENGTH_SHORT).show()
                }
            },
        )
        SdoMetadataText(
            "$displayCategory // ${item.quality.label} // PG ${item.pg} // PL ${item.pl}",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelSmall,
        )
        if (!expanded) return@SdoInsetCard
        StrictInventoryAllocationControls(
            character = character,
            loadout = loadout,
            item = item,
            enabled = enabled,
            onRequestWield = onRequestWield,
            onRequestWear = onRequestWear,
            onChange = onChange,
        )
        StrictInventoryItemConditionSection(character, item, enabled, onChange)
        StrictInventoryItemComponentsSection(character, item, materialNames, enabled, onChange)
        StrictInventoryItemQuantitySection(character, item, enabled, onChange)
        item.mechanicalEffects.forEach { effect ->
            Text(effect.presentationLabel(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            item.effect.ifBlank { "Sem descrição registrada." },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        if (enabled) {
            SdoTextButton(onClick = onRequestEdit, modifier = Modifier.fillMaxWidth()) {
                Text("EDITAR PROPRIEDADES DO ITEM")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrictInventoryAllocationControls(
    character: Character,
    loadout: CharacterEquipmentLoadout,
    item: InventoryItem,
    enabled: Boolean,
    onRequestWield: () -> Unit,
    onRequestWear: () -> Unit,
    onChange: (Character) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SdoMetadataText(
            "ONDE ESTÁ / USO // ${loadout.placementBadge(item)}",
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.labelSmall,
        )
        if (!enabled || item.isBroken) return
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            InventoryActiveAllocationChips(character, loadout, item, onRequestWield, onRequestWear, onChange)
            InventoryStorageAllocationChips(character, loadout, item, onChange)
        }
    }
}

@Composable
private fun InventoryActiveAllocationChips(
    character: Character,
    loadout: CharacterEquipmentLoadout,
    item: InventoryItem,
    onRequestWield: () -> Unit,
    onRequestWear: () -> Unit,
    onChange: (Character) -> Unit,
) {
    if (item.isWieldableItem()) {
        val wielded = item.inventoryState == InventoryState.WIELDED
        val label = if (wielded) {
            WieldHandSelection.fromSlots(loadout.wieldedHandsOf(item.id))?.label ?: "Empunhado"
        } else {
            "Empunhar (${item.handsRequired()}M)"
        }
        SdoFilterChip(label = label, selected = wielded, onClick = onRequestWield)
    }
    when {
        item.isShieldItem() -> SdoFilterChip(
            label = "Nas costas",
            selected = loadout.isWornOnBack(item),
            onClick = { onChange(character.wearShieldOnBack(item.id)) },
        )
        item.isContainerItem() -> SdoFilterChip(
            label = "Vestir costas",
            selected = item.inventoryState == InventoryState.EQUIPPED,
            onClick = { onChange(character.wearInventoryItem(item.id, setOf(EquipmentRegions.BACK_SLOT))) },
        )
        item.isBodyEquippableItem() -> {
            val worn = item.inventoryState == InventoryState.EQUIPPED
            SdoFilterChip(
                label = if (worn) "Vestido (alterar)" else "Vestir no corpo",
                selected = worn,
                onClick = {
                    val defaults = item.resolvedTargetRegions()
                    if (!worn && defaults.isNotEmpty()) onChange(character.wearInventoryItem(item.id, defaults.toSet()))
                    else onRequestWear()
                },
            )
        }
    }
}

@Composable
private fun InventoryStorageAllocationChips(
    character: Character,
    loadout: CharacterEquipmentLoadout,
    item: InventoryItem,
    onChange: (Character) -> Unit,
) {
    val canQuickAccess = item.effectiveLoad() <= 1 &&
        (item.inventoryState == InventoryState.QUICK_ACCESS || loadout.quickAccessItems.size < 2)
    val canUseBackpack = character.backpackCapacity > 0 && !item.isContainerItem()
    if (canQuickAccess) {
        SdoFilterChip(
            label = "Acesso rápido",
            selected = item.inventoryState == InventoryState.QUICK_ACCESS,
            onClick = { onChange(character.withItemInventoryState(item.id, InventoryState.QUICK_ACCESS)) },
        )
    }
    if (canUseBackpack) {
        SdoFilterChip(
            label = "Mochila",
            selected = item.inventoryState == InventoryState.BACKPACK,
            onClick = { onChange(character.withItemInventoryState(item.id, InventoryState.BACKPACK)) },
        )
    }
    SdoFilterChip(
        label = "Guardado",
        selected = item.inventoryState == InventoryState.STORED,
        onClick = { onChange(character.withItemInventoryState(item.id, InventoryState.STORED)) },
    )
}

@Composable
private fun StrictInventoryItemHeader(
    item: InventoryItem,
    compactDetails: String,
    expanded: Boolean,
    enabled: Boolean,
    onToggleExpand: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().sdoClickable(onClick = onToggleExpand), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            SdoCardTitle(item.name.ifBlank { "Item sem nome" }, color = MaterialTheme.colorScheme.onSurface)
            SdoMetadataText(compactDetails, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        }
        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (expanded) "Recolher ${item.name}" else "Expandir ${item.name}")
        RemoveButton(enabled, "Remover item", onClick = onRemove)
    }
}

@Composable
private fun StrictInventoryItemConditionSection(
    character: Character,
    item: InventoryItem,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    val durabilitySuffix = when {
        item.isBroken -> " // [QUEBRADO]"
        item.isScrap -> " // [SUCATA]"
        else -> ""
    }
    val regionsText = EquipmentRegions.formatSlots(item.resolvedTargetRegions()).ifBlank { item.region.ifBlank { "—" } }
    val durabilityColor = if (item.isScrap || item.isBroken) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SdoMetadataText(
            "REGIÕES $regionsText // CARGA ${item.effectiveLoad()} // LA ${item.agilityLimit ?: "—"}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        if (item.isWieldableItem()) {
            val rangePart = if (item.range > 0) " // ALCANCE ${item.range} m" else ""
            SdoMetadataText("EMPUNHADURA // ${item.handsRequired()} MÃO(S)$rangePart", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Text("CONDIÇÃO · DURABILIDADE ${item.durabilityLabel}$durabilitySuffix", color = durabilityColor, style = MaterialTheme.typography.bodySmall)
        InventoryScrapAndBrokenWarnings(character, item, enabled, onChange)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.InventoryScrapAndBrokenWarnings(
    character: Character,
    item: InventoryItem,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    if (item.isScrap && item.isWeaponItem()) {
        Text(
            "SUCATA // DESVANTAGEM NO ATAQUE // DADO DE DANO −1 CATEGORIA // BÔNUS E MODIFICAÇÕES INATIVOS",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelSmall,
        )
    }
    if (item.isScrap && (item.pg != 0 || item.pl != 0)) {
        Text("SUCATA // PG ${item.pg / 2} // PL ${item.pl / 2}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
    }
    if (item.isBroken) {
        Text("QUEBRADO // sem efeitos mecânicos e sem reparo normal", color = MaterialTheme.colorScheme.error)
        SdoTextButton(onClick = { onChange(character.recycleBrokenItem(item.id)) }, enabled = enabled) { Text("RECICLAR") }
    }
}

@Composable
private fun StrictInventoryItemComponentsSection(
    character: Character,
    item: InventoryItem,
    materialNames: Map<String, String>,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    val context = LocalContext.current
    val materialName = materialNames[item.materialId]
    val secondaryMaterialName = materialNames[item.secondaryMaterialId]
    val modificationNames = remember(item.modificationIds) {
        (ItemCreationRules.weaponModifications + ItemCreationRules.armorModifications)
            .filter { it.id in item.modificationIds }
            .map { it.name }
    }
    val installedEnhancementIds = remember(item.installedEnhancements) {
        item.installedEnhancements.mapTo(hashSetOf()) { it.catalogEntryId }
    }
    val availableEnhancements = remember(character.inventory, item.id, installedEnhancementIds) {
        findAvailableEnhancements(character, item, installedEnhancementIds)
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        materialName?.let { SdoMetadataText("MATERIAL // ${it.uppercase()}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        secondaryMaterialName?.let { SdoMetadataText("LIGA // ${it.uppercase()}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        if (modificationNames.isNotEmpty()) {
            SdoMetadataText("MODIFICAÇÕES // ${modificationNames.joinToString()}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (item.enhancementSlots > 0 || item.installedEnhancements.isNotEmpty()) {
            SdoMetadataText("ESPAÇOS DE APRIMORAMENTO // ${item.installedEnhancements.size}/${item.enhancementSlots}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        if (enabled && item.installedEnhancements.size < item.enhancementSlots && availableEnhancements.isNotEmpty()) {
            ChoiceField(
                "Instalar aprimoramento do inventário",
                "",
                availableEnhancements.map { it.id },
                true,
                display = { id ->
                    availableEnhancements.firstOrNull { it.id == id }?.let { "${it.category} // ${it.name}" } ?: "Selecionar"
                },
            ) { sourceId ->
                runCatching { character.installEnhancement(sourceId, item.id) }
                    .onSuccess(onChange)
                    .onFailure { android.widget.Toast.makeText(context, it.message, android.widget.Toast.LENGTH_SHORT).show() }
            }
        }
        InstalledEnhancementsList(character, item, enabled, onChange)
    }
}

private fun findAvailableEnhancements(
    character: Character,
    item: InventoryItem,
    installedEnhancementIds: Set<String>,
): List<InventoryItem> {
    val basePart = (ItemCreationRules.weaponBases + ItemCreationRules.armorBases).firstOrNull { it.id == item.baseId }
    val compatibleIds = basePart?.let {
        ItemCreationRules.compatibleEnhancements(it, initialCreation = false).mapTo(hashSetOf()) { part -> part.id }
    }
    return character.inventory.filter { loose ->
        val isLooseEnhancement = loose.id != item.id && loose.category in setOf("Gema", "Tecnologia")
        val matchesBase = compatibleIds == null || loose.catalogEntryId in compatibleIds
        val isDuplicateTech = loose.category == "Tecnologia" && loose.catalogEntryId in installedEnhancementIds
        isLooseEnhancement && matchesBase && !isDuplicateTech
    }
}

@Composable
private fun InstalledEnhancementsList(
    character: Character,
    item: InventoryItem,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item.installedEnhancements.forEach { installed ->
            val enhancement = ItemCreationRules.enhancementComponents.firstOrNull { it.id == installed.catalogEntryId } ?: return@forEach
            SdoMetadataText(
                "${enhancement.name} // DUR ${installed.durabilityCurrent}/${installed.durabilityMax} // CARGAS ${installed.chargesCurrent}/${installed.chargesMax}",
                style = MaterialTheme.typography.bodySmall,
            )
            if (installed.chargesMax > 0) {
                Row {
                    SdoTextButton(onClick = { onChange(character.spendEnhancementCharge(item.id, installed.id)) }, enabled = enabled && installed.chargesCurrent > 0) {
                        Text("ATIVAR")
                    }
                    SdoTextButton(onClick = { onChange(character.rechargeEnhancement(item.id, installed.id)) }, enabled = enabled && installed.chargesCurrent < installed.chargesMax) {
                        Text("RECARREGAR")
                    }
                }
            }
            SdoTextButton(onClick = { onChange(character.removeEnhancement(item.id, installed.id)) }, enabled = enabled) {
                SdoMetadataText("REMOVER // ${enhancement.name.uppercase()}")
            }
        }
    }
}

@Composable
private fun StrictInventoryItemQuantitySection(
    character: Character,
    item: InventoryItem,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    if (item.linkedAshId.isNotBlank()) {
        IntegerField("Doses", item.quantity, enabled) { doses ->
            onChange(character.replaceInventoryItem(item.copy(quantity = doses.coerceAtLeast(0))))
        }
        SdoMetadataText("PUREZA // ${item.ashPurity.label}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
    } else if (item.isConsumableOrAmmo()) {
        IntegerField(if (item.category.equals("Munição", true)) "Munição restante" else "Doses restantes", item.quantity, enabled) { quantity ->
            onChange(character.replaceInventoryItem(item.copy(quantity = quantity.coerceAtLeast(0))))
        }
    }
}

@Composable
private fun StrictInventoryFilterBar(
    query: String,
    category: String,
    categories: Map<String, String>,
    sort: InventorySort,
    sortLabels: Map<InventorySort, String>,
    onQueryChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onSortChange: (InventorySort) -> Unit,
    onClear: () -> Unit,
) {
    SdoCompactFilterBar(
        activeFilters = listOfNotNull(
            query.trim().takeIf(String::isNotEmpty),
            categories[category],
            sortLabels.getValue(sort).takeIf { sort != InventorySort.DEFAULT },
        ),
        onClear = onClear,
        modifier = Modifier.testTag("inventory_sheet_filters"),
    ) {
        HudTextField(stringResource(R.string.inventory_sheet_search), query, onValue = onQueryChange)
        InventoryCategoryFilter(categories, category, onSelect = onCategoryChange)
        ChoiceField(
            stringResource(R.string.inventory_sort),
            sort,
            InventorySort.entries,
            true,
            modifier = Modifier.testTag("inventory_sheet_sort"),
            display = sortLabels::getValue,
            onValue = onSortChange,
        )
    }
}

private fun filterAndSortInventory(
    inventory: List<InventoryItem>,
    resolvedCategories: Map<String, ResolvedItemCategory>,
    categories: Map<String, String>,
    materialNames: Map<String, String>,
    query: String,
    category: String,
    sort: InventorySort,
): List<InventoryItem> {
    val needle = query.trim()
    val activeCategory = category.takeIf(categories::containsKey)
    val matches = inventory.filter { item ->
        val resolved = resolvedCategories.getValue(item.id)
        val matchesCategory = activeCategory == null ||
            resolved.filterKey == activeCategory ||
            activeCategory == "group:" + resolved.sectionGroup.name
        matchesCategory && item.matchesInventoryQuery(needle, resolved, materialNames)
    }
    return when (sort) {
        InventorySort.DEFAULT -> matches
        InventorySort.NAME -> matches.sortedBy { it.name.lowercase() }
        InventorySort.LOAD -> matches.sortedBy(InventoryItem::effectiveLoad)
    }
}

private fun InventoryItem.matchesInventoryQuery(
    needle: String,
    resolved: ResolvedItemCategory,
    materialNames: Map<String, String>,
): Boolean = listOf(
    name,
    category,
    resolved.displayLabel,
    resolved.sectionGroup.label,
    quality.label,
    effect,
    inventoryState.label,
    materialNames[materialId].orEmpty(),
    materialNames[secondaryMaterialId].orEmpty(),
).any { it.contains(needle, ignoreCase = true) }

private fun InventoryItem.isConsumableOrAmmo(): Boolean =
    category.equals("Munição", true) || category.contains("Consumível", true)

private fun InventoryItem.shouldShowCompactQuantity(): Boolean =
    quantity > 1 || linkedAshId.isNotBlank() || isConsumableOrAmmo()

private fun buildCompactItemDetails(
    character: Character,
    loadout: CharacterEquipmentLoadout,
    item: InventoryItem,
): String = buildList {
    add(loadout.placementBadge(item))
    if (character.isInCreation && item.acquisitionSource == ItemAcquisitionSource.HERITAGE) {
        add("${item.initialCreationCost()} PH")
    }
    add("CARGA ${item.effectiveLoad()}")
    if (item.shouldShowCompactQuantity()) add("QTD ${item.quantity}")
    add("DUR ${item.durabilityLabel}")
}.joinToString(" // ")

private enum class InventorySort(val labelRes: Int) {
    DEFAULT(R.string.inventory_sort_default),
    NAME(R.string.inventory_sort_name),
    LOAD(R.string.inventory_sort_load),
}

private val itemEffectTypeLabels: Map<ItemEffectType, String> = mapOf(
    ItemEffectType.ATTRIBUTE to "Atributo",
    ItemEffectType.KNOWLEDGE to "Conhecimento",
    ItemEffectType.ATTACK to "Ataque",
    ItemEffectType.PHYSICAL_DAMAGE to "Dano físico",
    ItemEffectType.MAGIC_DAMAGE to "Dano mágico",
    ItemEffectType.PG to "Proteção geral",
    ItemEffectType.PL to "Proteção local",
    ItemEffectType.AGILITY_LIMIT to "Limite de Agilidade",
    ItemEffectType.DURABILITY to "Durabilidade",
    ItemEffectType.DAMAGE_REDUCTION to "Redução de dano",
    ItemEffectType.DIE_CATEGORY to "Categoria de dado",
    ItemEffectType.GEM_POWER to "Poder de gema",
)

internal fun ItemEffect.presentationLabel(): String {
    if (type == ItemEffectType.RULE) return description.ifBlank { "Regra especial" }
    val typeLabel = itemEffectTypeLabels[type] ?: error("handled above")
    val targetSuffix = resolvedTargetId.ifBlank { target }.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()
    val sign = if (value > 0) "+" else ""
    return "$typeLabel $sign$value$targetSuffix"
}
