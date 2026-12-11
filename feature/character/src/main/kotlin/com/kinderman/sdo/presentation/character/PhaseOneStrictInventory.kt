package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.InventorySectionGroup
import com.kinderman.sdo.domain.model.InventoryState
import com.kinderman.sdo.domain.model.ItemEffect
import com.kinderman.sdo.domain.model.ItemEffectType
import com.kinderman.sdo.domain.model.addInventoryItem
import com.kinderman.sdo.domain.model.durabilityLabel
import com.kinderman.sdo.domain.model.effectiveLoad
import com.kinderman.sdo.domain.model.handsRequired
import com.kinderman.sdo.domain.model.initialCreationCost
import com.kinderman.sdo.domain.model.inventoryState
import com.kinderman.sdo.domain.model.isBroken
import com.kinderman.sdo.domain.model.isScrap
import com.kinderman.sdo.domain.model.isWeaponItem
import com.kinderman.sdo.domain.model.isWieldableItem
import com.kinderman.sdo.domain.model.recycleBrokenItem
import com.kinderman.sdo.domain.model.resolvedCategory
import com.kinderman.sdo.domain.model.validInventoryStates
import com.kinderman.sdo.domain.model.withItemInventoryState
import com.kinderman.sdo.domain.model.withRemovedAshInventoryItem
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoCompactFilterBar
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SectionHeader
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
    val spentHeritage = character.inventory.sumOf { it.initialCreationCost() }
    val remainingHeritage = (ItemCreationRules.HERITAGE_BUDGET - spentHeritage).coerceAtLeast(0)
    val resolvedCategories = remember(character.inventory) {
        character.inventory.associate { it.id to it.resolvedCategory() }
    }
    val categories = remember(resolvedCategories) {
        buildMap {
            InventorySectionGroup.entries.forEach { put("group:" + it.name, it.label) }
            resolvedCategories.values.sortedBy { it.displayLabel }.forEach {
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
        SectionHeader("10", "Inventário")
        InventoryLoadSummary(character)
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
            visibleItems = visibleItems,
            resolvedCategories = resolvedCategories,
            enabled = enabled,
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

    if (showGlossary) {
        StrictInventoryGlossaryDialog(
            character = character,
            onDismiss = { showGlossary = false },
            onChange = onChange,
        )
    }
}

@Composable
private fun StrictInventoryGroupedList(
    character: Character,
    visibleItems: List<InventoryItem>,
    resolvedCategories: Map<String, com.kinderman.sdo.domain.model.ResolvedItemCategory>,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (visibleItems.isEmpty()) {
            Text(
                stringResource(R.string.inventory_no_results),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        InventorySectionGroup.entries.forEach { group ->
            val visible = visibleItems.filter { resolvedCategories.getValue(it.id).sectionGroup == group }
            if (visible.isNotEmpty()) {
                SdoMetadataText(
                    stringResource(R.string.inventory_group_summary, group.label, visible.size, visible.sumOf { it.effectiveLoad() }),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            for (item in visible) key(item.id) {
                val index = character.inventory.indexOfFirst { it.id == item.id }
                StrictInventoryItemCard(
                    character = character,
                    item = item,
                    index = index,
                    displayCategory = resolvedCategories.getValue(item.id).displayLabel,
                    enabled = enabled,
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

private fun filterAndSortInventory(
    inventory: List<InventoryItem>,
    resolvedCategories: Map<String, com.kinderman.sdo.domain.model.ResolvedItemCategory>,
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
        InventorySort.LOAD -> matches.sortedBy { it.effectiveLoad() }
    }
}

private fun InventoryItem.matchesInventoryQuery(
    needle: String,
    resolved: com.kinderman.sdo.domain.model.ResolvedItemCategory,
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

private fun buildCompactItemDetails(character: Character, item: InventoryItem): String = buildList {
    add(item.inventoryState.label.uppercase())
    if (character.isInCreation && item.acquisitionSource == com.kinderman.sdo.domain.model.ItemAcquisitionSource.HERITAGE) {
        add("${item.initialCreationCost()} PH")
    }
    add("CARGA ${item.effectiveLoad()}")
    if (item.shouldShowCompactQuantity()) {
        add("QTD ${item.quantity}")
    }
    add("DUR ${item.durabilityLabel}")
}.joinToString(" // ")

@Composable
private fun InventoryLoadSummary(character: Character) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "CARGA ${character.currentLoad} / ${character.maximumLoad}",
            color = if (character.currentLoad > character.maximumLoad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleLarge,
        )
        when {
            character.currentLoad >= character.maximumLoad + 4 -> Text("IMÓVEL // sem Movimento ou Esquiva; abandone Carga", color = MaterialTheme.colorScheme.error)
            character.currentLoad > character.maximumLoad -> Text("SOBRECARREGADO // −5 m, −2 Esquiva, Desvantagem física e corrida +1 PE", color = MaterialTheme.colorScheme.error)
        }
        Text(
            "Efeitos são definidos pelos componentes do item e aplicados automaticamente quando equipado.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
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

@Composable
private fun StrictInventoryItemCard(
    character: Character,
    item: InventoryItem,
    index: Int,
    displayCategory: String,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    val context = LocalContext.current
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    val compactDetails = buildCompactItemDetails(character, item)

    SdoInsetCard(contentPadding = 12.dp, verticalSpacing = 6.dp) {
        StrictInventoryItemHeader(
            item = item,
            index = index,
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
        StrictInventoryItemDurabilitySection(character, item, enabled, onChange)
        StrictInventoryItemComponentsSection(character, item, enabled, onChange)
        StrictInventoryItemQuantitySection(character, item, index, enabled, onChange)
        item.mechanicalEffects.forEach { effect ->
            Text(effect.presentationLabel(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        val states = character.validInventoryStates(item)
        ChoiceField("Estado", item.inventoryState, states, enabled, display = InventoryState::label) { value ->
            onChange(character.withItemInventoryState(item.id, value))
        }
        StrictInventoryItemDetailsSection(character, item, index, enabled, onChange)
    }
}

@Composable
private fun StrictInventoryItemHeader(
    item: InventoryItem,
    index: Int,
    compactDetails: String,
    expanded: Boolean,
    enabled: Boolean,
    onToggleExpand: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().sdoClickable(onClick = onToggleExpand), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            SdoCardTitle(item.name.ifBlank { "ITEM ${(index + 1).toString().padStart(2, '0')}" }, color = MaterialTheme.colorScheme.onSurface)
            SdoMetadataText(compactDetails, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        }
        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (expanded) "Recolher ${item.name}" else "Expandir ${item.name}")
        RemoveButton(enabled, "Remover item", onClick = onRemove)
    }
}

@Composable
private fun StrictInventoryItemDurabilitySection(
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
    val regionLine = "REGIÃO ${item.region.ifBlank { "—" }} // CARGA ${item.effectiveLoad()} // LA ${item.agilityLimit ?: "—"}"
    val durabilityColor = if (item.isScrap || item.isBroken) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    val showScrapWeapon = item.isScrap && item.isWeaponItem()
    val showScrapArmor = item.isScrap && (item.pg != 0 || item.pl != 0)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SdoMetadataText(regionLine, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        if (item.isWieldableItem()) {
            SdoMetadataText("EMPUNHADURA // ${item.handsRequired()} MÃO(S)", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Text("DURABILIDADE ${item.durabilityLabel}$durabilitySuffix", color = durabilityColor)
        if (showScrapWeapon) {
            Text(
                "SUCATA // DESVANTAGEM NO ATAQUE // DADO DE DANO −1 CATEGORIA // BÔNUS E MODIFICAÇÕES INATIVOS",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (showScrapArmor) {
            Text("SUCATA // PG ${item.pg / 2} // PL ${item.pl / 2}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
        }
        if (item.isBroken) {
            Text("QUEBRADO // sem efeitos mecânicos e sem reparo normal", color = MaterialTheme.colorScheme.error)
            SdoTextButton(onClick = { onChange(character.recycleBrokenItem(item.id)) }, enabled = enabled) {
                Text("RECICLAR")
            }
        }
    }
}

@Composable
private fun StrictInventoryItemComponentsSection(
    character: Character,
    item: InventoryItem,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    val context = LocalContext.current
    val allMaterials = ItemCreationRules.weaponMaterials + ItemCreationRules.armorMaterials
    val materialName = allMaterials.firstOrNull { it.id == item.materialId }?.name
    val secondaryMaterialName = allMaterials.firstOrNull { it.id == item.secondaryMaterialId }?.name
    val modificationNames = (ItemCreationRules.weaponModifications + ItemCreationRules.armorModifications)
        .filter { it.id in item.modificationIds }
        .map { it.name }
    val installedEnhancementIds = item.installedEnhancements.map { it.catalogEntryId }.toSet()
    val enhancementNames = ItemCreationRules.enhancementComponents
        .filter { it.id in installedEnhancementIds }
        .map { it.name }
    val availableEnhancements = findAvailableEnhancements(character, item, installedEnhancementIds)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        materialName?.let { SdoMetadataText("MATERIAL // ${it.uppercase()}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        secondaryMaterialName?.let { SdoMetadataText("LIGA // ${it.uppercase()}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        if (modificationNames.isNotEmpty()) {
            SdoMetadataText("MODIFICAÇÕES // ${modificationNames.joinToString()}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        SdoMetadataText("ESPAÇOS DE APRIMORAMENTO // ${item.installedEnhancements.size}/${item.enhancementSlots}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        if (enhancementNames.isNotEmpty()) {
            SdoMetadataText("INSTALADOS // ${enhancementNames.joinToString()}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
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
    }.orEmpty()
    return character.inventory.filter { loose ->
        val isCompatibleLoose = loose.id != item.id &&
            loose.category in setOf("Gema", "Tecnologia") &&
            loose.catalogEntryId in compatibleIds
        val isDuplicateTech = loose.category == "Tecnologia" && loose.catalogEntryId in installedEnhancementIds
        isCompatibleLoose && !isDuplicateTech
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
    index: Int,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (item.linkedAshId.isNotBlank()) {
            IntegerField("Doses", item.quantity, enabled) { doses ->
                onChange(character.copy(inventory = character.inventory.replace(index, item.copy(quantity = doses.coerceAtLeast(0)))))
            }
            SdoMetadataText("PUREZA // ${item.ashPurity.label}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        } else if (item.isConsumableOrAmmo()) {
            IntegerField(if (item.category.equals("Munição", true)) "Munição restante" else "Doses restantes", item.quantity, enabled) { quantity ->
                onChange(character.copy(inventory = character.inventory.replace(index, item.copy(quantity = quantity.coerceAtLeast(0)))))
            }
        }
    }
}

@Composable
private fun StrictInventoryItemDetailsSection(
    character: Character,
    item: InventoryItem,
    index: Int,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    var editingItem by rememberSaveable(item.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SdoMetadataText("DETALHES DO ITEM", color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
            CompactEditToggleButton(
                editing = enabled && editingItem,
                enabled = enabled,
                onClick = { editingItem = !editingItem },
            )
        }
        if (enabled && editingItem) {
            SheetTextField("Nome", item.name, enabled = enabled, fieldKey = "inventory/${item.id}/name") { value ->
                onChange(character.copy(inventory = character.inventory.replace(index, item.copy(name = value))))
            }
            SheetTextField("Categoria", item.category, enabled = enabled, fieldKey = "inventory/${item.id}/category") { value ->
                onChange(character.copy(inventory = character.inventory.replace(index, item.copy(category = value))))
            }
            TwoFields(
                {
                    IntegerField("Quantidade", item.quantity, enabled, it, fieldKey = "inventory/${item.id}/quantity") { qty ->
                        onChange(character.copy(inventory = character.inventory.replace(index, item.copy(quantity = qty.coerceAtLeast(0)))))
                    }
                },
                {
                    IntegerField("Carga", item.load, enabled, it, fieldKey = "inventory/${item.id}/load") { load ->
                        onChange(character.copy(inventory = character.inventory.replace(index, item.copy(load = load.coerceAtLeast(0)))))
                    }
                },
            )
            TwoFields(
                {
                    IntegerField("Durabilidade atual", item.durabilityCurrent, enabled, it, fieldKey = "inventory/${item.id}/durabilityCurrent") { cur ->
                        onChange(character.copy(inventory = character.inventory.replace(index, item.copy(durabilityCurrent = cur.coerceAtLeast(0)))))
                    }
                },
                {
                    IntegerField("Durabilidade máxima", item.durabilityMax, enabled, it, fieldKey = "inventory/${item.id}/durabilityMax") { max ->
                        onChange(character.copy(inventory = character.inventory.replace(index, item.copy(durabilityMax = max.coerceAtLeast(0)))))
                    }
                },
            )
            SheetTextField("Descrição", item.effect, multiline = true, enabled = enabled, fieldKey = "inventory/${item.id}/effect") { value ->
                onChange(character.copy(inventory = character.inventory.replace(index, item.copy(effect = value))))
            }
        } else {
            Text(
                item.effect.ifBlank { "Sem descrição registrada." },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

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
