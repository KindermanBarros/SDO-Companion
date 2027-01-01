package com.kinderman.sdo.presentation.character

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.heightIn
import com.kinderman.sdo.domain.model.withKind
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.ui.SdoSwitch


import androidx.compose.foundation.background
import com.kinderman.sdo.ui.sdoClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.kinderman.sdo.ui.SdoTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.catalog.toMysticAbility
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.ConditionKind
import com.kinderman.sdo.domain.model.ConditionInstance
import com.kinderman.sdo.domain.model.ConditionPayload
import com.kinderman.sdo.domain.model.DurationKind
import com.kinderman.sdo.domain.model.Duration
import com.kinderman.sdo.domain.model.DurationTimeUnit
import com.kinderman.sdo.domain.model.TimedDuration
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.InventoryState
import com.kinderman.sdo.domain.model.inventoryState
import com.kinderman.sdo.domain.model.durabilityLabel
import com.kinderman.sdo.domain.model.withInventoryState
import com.kinderman.sdo.domain.model.initialCreationCost
import com.kinderman.sdo.domain.model.participatesInInitialCreation
import com.kinderman.sdo.domain.catalog.ItemCreationRules
import com.kinderman.sdo.domain.catalog.withStructuredPathPreset
import com.kinderman.sdo.domain.catalog.toMysticAbility
import com.kinderman.sdo.domain.model.MysticAbility
import com.kinderman.sdo.domain.model.AbilityCostType
import com.kinderman.sdo.domain.model.AbilityDuration
import com.kinderman.sdo.domain.model.AbilityExecution
import com.kinderman.sdo.domain.model.AbilityRange
import com.kinderman.sdo.domain.model.AbilityResistance
import com.kinderman.sdo.domain.model.AbilitySource
import com.kinderman.sdo.domain.model.AbilityTimeUnit
import com.kinderman.sdo.domain.model.AshPurity
import com.kinderman.sdo.domain.model.AshSource
import com.kinderman.sdo.domain.model.BodyIntegrity
import com.kinderman.sdo.domain.model.BodyRegionSlot
import com.kinderman.sdo.domain.model.BodyRegionState
import com.kinderman.sdo.domain.model.CharacterEquipmentLoadout
import com.kinderman.sdo.domain.model.EquipmentRegions
import com.kinderman.sdo.domain.model.WieldHandSelection
import com.kinderman.sdo.domain.model.equipmentLoadout
import com.kinderman.sdo.domain.model.handsRequired
import com.kinderman.sdo.domain.model.isShieldItem
import com.kinderman.sdo.domain.model.wieldInventoryItem
import com.kinderman.sdo.domain.model.withItemInventoryState
import com.kinderman.sdo.ui.SdoSectionHeaderWithInfo
import com.kinderman.sdo.domain.model.InjuryEvent
import com.kinderman.sdo.domain.model.OrganSlot
import com.kinderman.sdo.domain.model.OrganState
import com.kinderman.sdo.domain.model.ItemInstanceId
import com.kinderman.sdo.domain.model.Source
import com.kinderman.sdo.domain.model.NarrativeSourceId
import com.kinderman.sdo.domain.model.canonicalBodyState
import com.kinderman.sdo.domain.model.withCanonicalBodyState
import com.kinderman.sdo.domain.model.withOrganImplant
import com.kinderman.sdo.domain.model.withCanonicalConditions
import com.kinderman.sdo.domain.model.toCanonicalInstance
import com.kinderman.sdo.domain.model.formattedAbilityCost
import com.kinderman.sdo.domain.model.formattedAbilityExecution
import com.kinderman.sdo.domain.model.withAddedAbility
import com.kinderman.sdo.domain.model.withRemovedAbility
import com.kinderman.sdo.domain.model.withUpdatedAbility
import com.kinderman.sdo.domain.model.withAshDoses
import com.kinderman.sdo.ui.Acid
import com.kinderman.sdo.ui.AcidCyan
import com.kinderman.sdo.ui.ArcanePanel
import com.kinderman.sdo.ui.Carbon
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.Ice
import com.kinderman.sdo.ui.LabelFunctional
import com.kinderman.sdo.ui.Muted
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.Signal
import com.kinderman.sdo.ui.TechCutDark
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.TechPanel

@Composable
fun PathSection(character: Character, catalog: List<CatalogEntry>, enabled: Boolean, onChange: (Character) -> Unit) {
    var selecting by remember { mutableStateOf(false) }
    TechPanel(accent = MaterialTheme.colorScheme.error) {
        SectionHeader("07", "Caminho")
        CollaborativeSheetField("path/name", "Nome do Caminho", character.pathName, enabled = enabled) {
            onChange(character.copy(pathName = it))
        }
        AddButton("Preencher pelo catálogo", enabled && catalog.isNotEmpty()) { selecting = true }
        CollaborativeSheetField("path/motto", "Lema", character.pathMotto, enabled = enabled) { onChange(character.copy(pathMotto = it)) }
        SdoMetadataText("PALAVRAS-CHAVE // 3", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
        character.pathKeywords.forEachIndexed { index, keyword ->
            SheetTextField("Palavra-chave ${index + 1}", keyword, enabled = enabled, fieldKey = "path/keyword/$index") { onChange(character.copy(pathKeywords = character.pathKeywords.replace(index, it))) }
        }
        SdoMetadataText("PILARES // 3", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
        character.pathPillars.forEachIndexed { index, pillar ->
            SheetTextField("Pilar ${index + 1}", pillar, multiline = true, enabled = enabled, fieldKey = "path/pillar/$index") { onChange(character.copy(pathPillars = character.pathPillars.replace(index, it))) }
        }
    }
    if (selecting) CatalogPickerDialog("SELECIONAR CAMINHO", catalog, { selecting = false }) { entry ->
        onChange(character.withStructuredPathPreset(entry))
        selecting = false
    }
}

@Composable
internal fun InventorySection(character: Character, catalog: List<CatalogEntry>, enabled: Boolean, onChange: (Character) -> Unit) {
    var showGlossary by rememberSaveable(character.id) { mutableStateOf(false) }
    val spentHeritage = character.inventory.sumOf { it.initialCreationCost() }
    val hasInitialShopping = character.inventory.any { it.participatesInInitialCreation() }
    val remainingHeritage = when {
        hasInitialShopping || character.inventory.isEmpty() -> (ItemCreationRules.HERITAGE_BUDGET - spentHeritage).coerceAtLeast(0)
        else -> 0 // Personagens anteriores ao fluxo de PH permanecem válidos.
    }
    TechPanel {
        SectionHeader("10", "Inventário")
        Text("CARGA ${character.currentLoad} / ${character.maximumLoad}", color = if (character.currentLoad > character.maximumLoad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleLarge)
        Text("Máxima = 2 + FOR + capacidade do recipiente. Itens [G] não contam como carregados.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        if (remainingHeritage > 0) {
            SdoMetadataText("CRIAÇÃO INICIAL OBRIGATÓRIA // $remainingHeritage / ${ItemCreationRules.HERITAGE_BUDGET} PH RESTANTES", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text("Finalize os PH para liberar o catálogo comum, o construtor livre e itens manuais.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        character.inventory.forEachIndexed { index, item ->
            InventoryEditor(index, item, enabled,
                onRemove = { onChange(character.removeInventoryItem(item.id)) },
                onValue = { onChange(character.copy(inventory = character.inventory.replace(index, it))) },
            )
        }
        AddButton("Glossário de itens e materiais", true) { showGlossary = true }
        InventoryAcquisitionActions(
            character = character,
            catalog = catalog,
            mode = if (remainingHeritage > 0) ItemModalMode.Creation(remainingHeritage) else ItemModalMode.Sheet,
            enabled = enabled,
            onChange = onChange,
        )
    }
    if (showGlossary) EquipmentGlossaryDialog(onDismiss = { showGlossary = false })
}

@Composable
private fun InventoryEditor(index: Int, item: InventoryItem, enabled: Boolean, onRemove: () -> Unit, onValue: (InventoryItem) -> Unit) {
    SdoInsetCard(contentPadding = 12.dp) {
        Row(Modifier.fillMaxWidth()) {
            Text("ITEM ${(index + 1).toString().padStart(2, '0')}", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            RemoveButton(enabled, "Remover item", onClick = onRemove)
        }
        CollaborativeSheetField("inventory/${item.id}/name", "Nome", item.name, enabled = enabled) { onValue(item.copy(name = it)) }
        TwoFields(
            { ChoiceField("Estado", item.inventoryState, InventoryState.entries, enabled, it, InventoryState::label) { value -> onValue(item.withInventoryState(value)) } },
            { IntegerField("Carga", item.load, enabled, it) { value -> onValue(item.copy(load = value.coerceAtLeast(0))) } },
        )
        IntegerField("Durabilidade atual", item.durabilityCurrent, enabled) { value -> onValue(item.copy(durabilityCurrent = value.coerceIn(0, item.durabilityMax))) }
        SdoMetadataText("${item.category.ifBlank { "OBJETO NARRATIVO" }} // ${item.quality.label.uppercase()} // ${item.durabilityLabel}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        SdoMetadataText("REGIÃO ${item.region.ifBlank { "—" }} // PG ${item.pg} // PL ${item.pl} // LA ${item.agilityLimit ?: "—"}", color = MaterialTheme.colorScheme.onSurface)
        if (item.mechanicalEffects.isNotEmpty()) Text(
            "EFEITOS // " + item.mechanicalEffects.joinToString { "${it.type.name} ${if (it.value > 0) "+" else ""}${it.value} ${it.resolvedTargetId.ifBlank { it.target }}" },
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall,
        )
        CollaborativeSheetField("inventory/${item.id}/effect", "Efeito", item.effect, multiline = true, enabled = enabled) { onValue(item.copy(effect = it)) }
    }
}

@Composable
fun BodySection(
    character: Character,
    enabled: Boolean,
    onChange: (Character) -> Unit,
    modifier: Modifier = Modifier,
) {
    var equipmentRegionIndex by rememberSaveable(character.id) { mutableStateOf<Int?>(null) }
    var handPickerSlotName by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    val body = remember(character.bodyState, character.bodyRegions) { character.canonicalBodyState() }
    val loadout = remember(character.inventory, character.bodyState, character.bodyRegions) {
        character.equipmentLoadout()
    }
    val regions = body.regions

    com.kinderman.sdo.ui.CollapsibleSection(
        title = "Corpo e armadura",
        modifier = modifier,
        index = "11",
        headerTrailing = {
            com.kinderman.sdo.ui.SdoInfoButton(
                title = EquipmentInfoGuide.BODY_INFO_TITLE,
                summary = EquipmentInfoGuide.BODY_INFO_SUMMARY,
                items = EquipmentInfoGuide.bodyItems,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SdoSectionHeaderWithInfo(
                index = "11",
                title = "Corpo e armadura",
                infoTitle = EquipmentInfoGuide.BODY_INFO_TITLE,
                infoSummary = EquipmentInfoGuide.BODY_INFO_SUMMARY,
                infoItems = EquipmentInfoGuide.bodyItems,
            )
            regions.forEachIndexed { index, region ->
                BodyRegionSection(
                    character = character,
                    loadout = loadout,
                    index = index,
                    enabled = enabled,
                    onChange = onChange,
                    onSelectEquipment = { equipmentRegionIndex = index },
                    onSelectHandItem = if (region.region in EquipmentRegions.HAND_SLOTS) {
                        { handPickerSlotName = region.region.name }
                    } else {
                        null
                    },
                )
            }
        }
    }
    BodySectionDialogs(
        character = character,
        regions = regions,
        loadout = loadout,
        equipmentRegionIndex = equipmentRegionIndex,
        handPickerSlotName = handPickerSlotName,
        onDismissEquipment = { equipmentRegionIndex = null },
        onDismissHand = { handPickerSlotName = null },
        onChange = onChange,
    )
}

@Composable
private fun BodySectionDialogs(
    character: Character,
    regions: List<BodyRegionState>,
    loadout: CharacterEquipmentLoadout,
    equipmentRegionIndex: Int?,
    handPickerSlotName: String?,
    onDismissEquipment: () -> Unit,
    onDismissHand: () -> Unit,
    onChange: (Character) -> Unit,
) {
    equipmentRegionIndex?.let(regions::getOrNull)?.let { region ->
        EquipmentPickerDialog(
            regionSlot = region.region,
            inventory = character.inventory,
            selectedIds = region.equippedItemIds.mapTo(mutableSetOf()) { it.value },
            onDismiss = onDismissEquipment,
        ) { selectedIds ->
            onChange(character.equipItems(equipmentRegionIndex, selectedIds))
            onDismissEquipment()
        }
    }
    handPickerSlotName?.let { name -> BodyRegionSlot.entries.firstOrNull { it.name == name } }?.let { handSlot ->
        HandWieldPickerDialog(
            handSlot = handSlot,
            inventory = character.inventory,
            loadout = loadout,
            onDismiss = onDismissHand,
            onSelectItem = { item ->
                val selection = resolveHandSelection(handSlot, item.handsRequired())
                onChange(character.wieldInventoryItem(item.id, selection, replaceOccupied = true))
                onDismissHand()
            },
            onClearHand = {
                loadout.wieldedIn(handSlot)?.let { held ->
                    val fallback = if (character.backpackCapacity > 0) InventoryState.BACKPACK else InventoryState.STORED
                    onChange(character.withItemInventoryState(held.id, fallback))
                }
                onDismissHand()
            },
        )
    }
}

private fun resolveHandSelection(handSlot: BodyRegionSlot, handsRequired: Int): WieldHandSelection = when {
    handsRequired >= 2 -> WieldHandSelection.BOTH
    handSlot == BodyRegionSlot.HandLeft -> WieldHandSelection.LEFT
    else -> WieldHandSelection.RIGHT
}

@Composable
fun BodyRegionSection(
    character: Character,
    index: Int,
    enabled: Boolean,
    onChange: (Character) -> Unit,
    onSelectEquipment: () -> Unit,
    modifier: Modifier = Modifier,
    loadout: CharacterEquipmentLoadout = remember(character.inventory, character.bodyState, character.bodyRegions) {
        character.equipmentLoadout()
    },
    onSelectHandItem: (() -> Unit)? = null,
) {
    val body = character.canonicalBodyState()
    val region = body.regions[index]
    var expanded by rememberSaveable(character.id, region.region.name) { mutableStateOf(false) }
    val updateRegion: (BodyRegionState) -> Unit = { updated ->
        onChange(character.withCanonicalBodyState(body.withUpdatedRegion(region.region) { updated }))
    }
    TechPanel(modifier = modifier, accent = MaterialTheme.colorScheme.error) {
        BodyRegionHeader(
            region = region,
            localProtection = character.localProtection(region),
            wieldedName = loadout.wieldedIn(region.region)?.name,
            expanded = expanded,
            onToggle = { expanded = !expanded },
        )
        if (expanded) {
            BodyRegionExpandedContent(
                character = character,
                loadout = loadout,
                region = region,
                enabled = enabled,
                onUpdateRegion = updateRegion,
                onSelectEquipment = onSelectEquipment,
                onSelectHandItem = onSelectHandItem,
            )
        }
    }
}

@Composable
private fun BodyRegionHeader(
    region: BodyRegionState,
    localProtection: Int,
    wieldedName: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().sdoClickable(onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SdoMetadataText(
                "D10.${region.roll.toString().padStart(2, '0')} // ${region.name.uppercase()}",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
            SdoMetadataText(
                "${region.state.label.uppercase()} // ${region.failures}/4 FALHAS // PL $localProtection",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelSmall,
            )
            wieldedName?.takeIf(String::isNotBlank)?.let { itemLabel ->
                Text(
                    text = "EMPUNHADO: $itemLabel",
                    color = MaterialTheme.colorScheme.secondary,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Icon(
            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            if (expanded) "Recolher ${region.name}" else "Expandir ${region.name}",
        )
    }
}

@Composable
private fun BodyRegionExpandedContent(
    character: Character,
    loadout: CharacterEquipmentLoadout,
    region: BodyRegionState,
    enabled: Boolean,
    onUpdateRegion: (BodyRegionState) -> Unit,
    onSelectEquipment: () -> Unit,
    onSelectHandItem: (() -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceField("Integridade", region.state, BodyIntegrity.entries, enabled, display = { it.label }) { state ->
            onUpdateRegion(region.copy(state = state))
        }
        // Intrinsic height cannot measure the BoxWithConstraints inside the protection field.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            ChoiceField("Falhas", region.failures.coerceIn(0, 4), (0..4).toList(), enabled, Modifier.weight(1f)) { value ->
                onUpdateRegion(region.copy(failures = value, state = bodyIntegrityForFailures(value, region.state)))
            }
            IntegerField("Ajuste PL", region.protection.localProtection, enabled, Modifier.weight(1f)) { value ->
                onUpdateRegion(region.copy(protection = region.protection.copy(localProtection = value.coerceAtLeast(0))))
            }
        }
        Text(
            "PL TOTAL ${character.localProtection(region)} // PG DO PERSONAGEM +${character.equippedGeneralProtection}",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
        )
        BodyRegionEquipmentSummary(loadout = loadout, region = region)
        if (region.injuries.isNotEmpty()) BodyRegionInjuryHistory(injuries = region.injuries)
        AddButton("Registrar lesão", enabled && region.failures < 4) { onUpdateRegion(region.withManualInjury()) }
        if (onSelectHandItem != null) AddButton("Empunhar ou trocar item nesta mão", enabled, onClick = onSelectHandItem)
        AddButton("Vestir equipamentos nesta região", enabled, onClick = onSelectEquipment)
    }
}

@Composable
private fun BodyRegionEquipmentSummary(
    loadout: CharacterEquipmentLoadout,
    region: BodyRegionState,
) {
    val implantNames = region.implantInstanceIds.mapNotNull { id -> loadout.itemsById[id.value]?.name }
    val wornItems = loadout.wornIn(region.region)
    val wornNames = wornItems.filterNot { it.isShieldItem() }.joinToString { it.name.ifBlank { "Item sem nome" } }
    val backShields = if (region.region == EquipmentRegions.BACK_SLOT) wornItems.filter { it.isShieldItem() } else emptyList()
    val wielded = loadout.wieldedIn(region.region)

    SdoMetadataText("IMPLANTES // ${implantNames.joinToString().ifBlank { "NENHUM" }}", color = MaterialTheme.colorScheme.onSurfaceVariant)
    SdoMetadataText(
        "VESTIDO // ${wornNames.ifBlank { "NENHUM" }}",
        color = if (wornNames.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
    )
    if (backShields.isNotEmpty()) {
        SdoMetadataText("NAS COSTAS (INATIVO) // ${backShields.joinToString { it.name }}", color = MaterialTheme.colorScheme.secondary)
    }
    if (region.region in EquipmentRegions.HAND_SLOTS) {
        val heldLabel = wielded?.let { item ->
            "${item.name}${if (item.handsRequired() >= 2) " (2M)" else ""}"
        } ?: "MÃO LIVRE"
        SdoMetadataText(
            "EMPUNHADO // $heldLabel",
            color = if (wielded != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BodyRegionInjuryHistory(injuries: List<InjuryEvent>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SdoMetadataText("HISTÓRICO // ${injuries.size} evento(s)", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        injuries.forEach { injury ->
            val damage = injury.damage?.let { " • ${it.type.label} ${it.amount}" }.orEmpty()
            Text(
                "${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(injury.occurredAt))} • +${injury.failuresAdded} falha(s)$damage",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun bodyIntegrityForFailures(value: Int, currentState: BodyIntegrity): BodyIntegrity = when {
    value >= 4 -> BodyIntegrity.Destroyed
    value > 0 -> BodyIntegrity.Damaged
    currentState in setOf(BodyIntegrity.Damaged, BodyIntegrity.Destroyed) -> BodyIntegrity.Intact
    else -> currentState
}

private fun BodyRegionState.withManualInjury(): BodyRegionState {
    val nextFailures = (failures + 1).coerceAtMost(4)
    return copy(
        failures = nextFailures,
        state = if (nextFailures >= 4) BodyIntegrity.Destroyed else BodyIntegrity.Damaged,
        injuries = injuries + InjuryEvent(
            source = Source.narrative(NarrativeSourceId("manual-injury")),
            failuresAdded = 1,
        ),
    )
}

@Composable
internal fun OrganSection(character: Character, enabled: Boolean, onChange: (Character) -> Unit) {
    val body = character.canonicalBodyState()
    val implantOptions = listOf("") + character.inventory.filter { it.category.contains("implante", true) }.map { it.id }
    TechPanel(accent = MaterialTheme.colorScheme.error) {
        SectionHeader("12", "Órgãos")
        if (body.organs.isEmpty()) {
            Text(
                "Registre apenas órgãos com dano, implante, parasita ou outra alteração relevante.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        body.organs.forEachIndexed { index, organ ->
            OrganEditorCard(
                character = character,
                index = index,
                organ = organ,
                implantOptions = implantOptions,
                enabled = enabled,
                onUpdate = { updated ->
                    onChange(character.withCanonicalBodyState(body.copy(organs = body.organs.replace(index, updated))))
                },
                onImplantChange = { id -> onChange(character.withOrganImplant(index, id.takeIf(String::isNotBlank))) },
                onRemove = {
                    onChange(character.withCanonicalBodyState(body.copy(organs = body.organs.filterIndexed { organIndex, _ -> organIndex != index })))
                },
            )
            if (index != body.organs.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        AddButton("Adicionar alteração de órgão", enabled) {
            onChange(character.withCanonicalBodyState(body.copy(organs = body.organs + OrganState())))
        }
    }
}

@Composable
private fun OrganEditorCard(
    character: Character,
    index: Int,
    organ: OrganState,
    implantOptions: List<String>,
    enabled: Boolean,
    onUpdate: (OrganState) -> Unit,
    onImplantChange: (String) -> Unit,
    onRemove: () -> Unit,
) {
    var expanded by rememberSaveable(character.id, "organ", index) { mutableStateOf(false) }
    SdoInsetCard(contentPadding = 12.dp) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f).sdoClickable { expanded = !expanded }) {
                Text(organ.organ.label.uppercase(), color = MaterialTheme.colorScheme.primary)
                SdoMetadataText("${organ.state.label.uppercase()} // ${organ.failures}/3 FALHAS", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                if (expanded) "Recolher órgão" else "Expandir órgão",
                Modifier.sdoClickable { expanded = !expanded },
            )
            RemoveButton(enabled, "Remover registro de órgão", onClick = onRemove)
        }
        if (expanded) {
            OrganEditorFields(
                character = character,
                index = index,
                organ = organ,
                implantOptions = implantOptions,
                enabled = enabled,
                onUpdate = onUpdate,
                onImplantChange = onImplantChange,
            )
        }
    }
}

@Composable
private fun OrganEditorFields(
    character: Character,
    index: Int,
    organ: OrganState,
    implantOptions: List<String>,
    enabled: Boolean,
    onUpdate: (OrganState) -> Unit,
    onImplantChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceField("Órgão", organ.organ, OrganSlot.entries, enabled, display = { it.label }) { slot ->
            onUpdate(organ.copy(organ = slot, customName = if (slot == OrganSlot.Other) organ.customName else ""))
        }
        if (organ.organ == OrganSlot.Other) {
            SheetTextField("Identificação", organ.customName, enabled = enabled, fieldKey = "body/organ/$index/customName") {
                onUpdate(organ.copy(customName = it))
            }
        }
        TwoFields(
            { ChoiceField("Estado", organ.state, BodyIntegrity.entries, enabled, it, display = { value -> value.label }) { value -> onUpdate(organ.copy(state = value)) } },
            { ChoiceField("Falhas", organ.failures.coerceIn(0, 3), (0..3).toList(), enabled, it) { value -> onUpdate(organ.copy(failures = value)) } },
        )
        ChoiceField(
            "Implante",
            organ.implantInstanceId?.value.orEmpty(),
            implantOptions,
            enabled,
            display = { id -> character.inventory.firstOrNull { it.id == id }?.name ?: "Nenhum" },
            onValue = onImplantChange,
        )
    }
}

@Composable
internal fun MysticSection(character: Character, catalog: List<CatalogEntry>, enabled: Boolean, onChange: (Character) -> Unit) {
    var selecting by remember { mutableStateOf(false) }
    var expandedAbilityId by remember(character.id) { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    fun applyChange(block: () -> Character) {
        runCatching(block).onSuccess(onChange).onFailure { android.widget.Toast.makeText(context, it.message, android.widget.Toast.LENGTH_SHORT).show() }
    }
    TechPanel(accent = MaterialTheme.colorScheme.secondary) {
        SectionHeader("09", "Magias, runas e cinzas")
        Text(
            "CATÁLOGO EXPANSÍVEL // exemplos adicionais podem ser incluídos continuamente. Os procedimentos completos estão em Regras Arcanas Expandidas.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        character.mysticAbilities.forEachIndexed { index, ability ->
            MysticEditor(index, ability, character, enabled,
                expanded = expandedAbilityId == ability.id,
                onToggle = { expandedAbilityId = ability.id.takeUnless { it == expandedAbilityId } },
                onRemove = {
                    if (expandedAbilityId == ability.id) expandedAbilityId = null
                    applyChange { character.withRemovedAbility(ability.id) }
                },
                onValue = { value -> applyChange { character.withUpdatedAbility(value.copy(revision = ability.revision + 1)) } },
                onDosesChange = { doses -> applyChange { character.withAshDoses(ability.id, doses) } },
            )
        }
        AddButton("Selecionar místico", enabled && catalog.isNotEmpty()) { selecting = true }
        AddButton("Adicionar efeito manualmente", enabled) {
            val ability = MysticAbility(type = "Magia")
            expandedAbilityId = ability.id
            applyChange { character.withAddedAbility(ability) }
        }
    }
    if (selecting) CatalogPickerDialog(
        title = "SELECIONAR EFEITO MÍSTICO",
        entries = catalog,
        onDismiss = { selecting = false },
        groupAshVariants = true,
    ) { entry ->
        val ability = runCatching { entry.toMysticAbility(character) }
            .getOrElse {
                android.widget.Toast.makeText(context, it.message, android.widget.Toast.LENGTH_SHORT).show()
                return@CatalogPickerDialog
            }
        expandedAbilityId = ability.id
        applyChange { character.withAddedAbility(ability, reuseExistingAsh = true) }
        selecting = false
    }
}

@Composable
private fun MysticEditor(
    index: Int,
    ability: MysticAbility,
    character: Character,
    enabled: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
    onValue: (MysticAbility) -> Unit,
    onDosesChange: (Int) -> Unit,
) {
    val effectiveCostType = if (ability.type.equals("Cinza", true)) AbilityCostType.DOSE else AbilityCostType.ARCANE
    SdoInsetCard(contentPadding = 12.dp) {
        MysticEditorHeader(
            index = index,
            ability = ability,
            character = character,
            effectiveCostType = effectiveCostType,
            expanded = expanded,
            enabled = enabled,
            onToggle = onToggle,
            onRemove = onRemove,
        )
        if (!expanded) {
            Text(
                ability.effect.ifBlank { "Sem efeito descrito." },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
            )
            return@SdoInsetCard
        }
        MysticIdentityFields(ability = ability, enabled = enabled, onValue = onValue)
        MysticSourceFields(
            ability = ability,
            character = character,
            enabled = enabled,
            onValue = onValue,
            onDosesChange = onDosesChange,
        )
        MysticCostAndExecutionFields(
            ability = ability,
            effectiveCostType = effectiveCostType,
            enabled = enabled,
            onValue = onValue,
        )
        MysticDurationAndEffectFields(ability = ability, enabled = enabled, onValue = onValue)
    }
}

@Composable
private fun MysticEditorHeader(
    index: Int,
    ability: MysticAbility,
    character: Character,
    effectiveCostType: AbilityCostType,
    expanded: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
) {
    val linkedAsh = character.inventory.firstOrNull {
        it.id == ability.linkedInventoryItemId || it.linkedAshId == ability.id
    }
    val source = if (ability.type.equals("Cinza", true)) {
        "${ability.ashSource.label} // ${ability.ashPurity.label} // ESTOQUE ${linkedAsh?.quantity ?: 0}"
    } else {
        ability.canonicalSource.label
    }
    val summary = listOf(
        ability.type.ifBlank { "Magia" },
        source,
        formattedAbilityExecution(ability.executionType, ability.timeValue, ability.timeUnit),
        formattedAbilityCost(effectiveCostType, ability.costValue),
    ).joinToString(" // ")
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(ability.name.ifBlank { "EFEITO ${(index + 1).toString().padStart(2, '0')}" }, color = MaterialTheme.colorScheme.onSurface)
            Text(summary, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        }
        SdoTextButton(onClick = onToggle) { Text(if (expanded) "FECHAR" else "EDITAR") }
        RemoveButton(enabled, "Remover efeito", onClick = onRemove)
    }
}

@Composable
private fun MysticIdentityFields(
    ability: MysticAbility,
    enabled: Boolean,
    onValue: (MysticAbility) -> Unit,
) {
    TwoFields(
        {
            ChoiceField("Tipo", ability.type.ifBlank { "Magia" }, listOf("Magia", "Runa", "Cinza"), enabled, it) { value ->
                val costType = if (value == "Cinza") AbilityCostType.DOSE else AbilityCostType.ARCANE
                onValue(ability.copy(type = value, costType = costType))
            }
        },
        { SheetTextField("Nome", ability.name, it, enabled = enabled, fieldKey = "mysticAbilities/${ability.id}/name") { value -> onValue(ability.copy(name = value)) } },
    )
}

@Composable
private fun MysticSourceFields(
    ability: MysticAbility,
    character: Character,
    enabled: Boolean,
    onValue: (MysticAbility) -> Unit,
    onDosesChange: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (ability.type.equals("Cinza", true)) {
            val stock = character.inventory.firstOrNull {
                it.id == ability.linkedInventoryItemId || it.linkedAshId == ability.id
            }?.quantity ?: 0
            TwoFields(
                { ChoiceField("Fonte", ability.ashSource, AshSource.entries, enabled, it, display = { value -> value.label }) { value -> onValue(ability.copy(ashSource = value)) } },
                { ChoiceField("Pureza", ability.ashPurity, AshPurity.entries, enabled, it, display = { value -> value.label }) { value -> onValue(ability.copy(ashPurity = value)) } },
            )
            IntegerField("Doses no inventário", stock, enabled) { onDosesChange(it.coerceAtLeast(0)) }
        } else {
            MysticNonAshSourceFields(ability = ability, character = character, enabled = enabled, onValue = onValue)
        }
    }
}

@Composable
private fun MysticNonAshSourceFields(
    ability: MysticAbility,
    character: Character,
    enabled: Boolean,
    onValue: (MysticAbility) -> Unit,
) {
    val knowledges = character.learnedKnowledges + character.arcaneKnowledges + character.battleTechniques
    val sourceOptions = AbilitySource.entries.filterNot { it == AbilitySource.KNOWLEDGE && knowledges.isEmpty() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceField("Fonte", ability.canonicalSource, sourceOptions, enabled, display = { it.label }) { source ->
            val selectedKnowledge = knowledges.firstOrNull()
            onValue(
                ability.copy(
                    canonicalSource = source,
                    knowledgeId = selectedKnowledge?.id.orEmpty().takeIf { source == AbilitySource.KNOWLEDGE }.orEmpty(),
                    knowledgeLevel = if (source == AbilitySource.KNOWLEDGE) 0 else null,
                ),
            )
        }
        if (ability.canonicalSource == AbilitySource.KNOWLEDGE) {
            if (knowledges.isEmpty()) {
                Text("Adicione um Conhecimento à ficha antes de selecionar esta fonte.", color = MaterialTheme.colorScheme.error)
            } else {
                val selected = knowledges.firstOrNull { it.id == ability.knowledgeId } ?: knowledges.first()
                ChoiceField("Conhecimento", selected, knowledges, enabled, display = { it.name }) {
                    onValue(ability.copy(knowledgeId = it.id, knowledgeLevel = (ability.knowledgeLevel ?: 0).coerceIn(0, it.value)))
                }
                ChoiceField("Nível", (ability.knowledgeLevel ?: 0).coerceIn(0, selected.value), (0..selected.value).toList(), enabled) {
                    onValue(ability.copy(knowledgeId = selected.id, knowledgeLevel = it))
                }
            }
        }
    }
}

@Composable
private fun MysticCostAndExecutionFields(
    ability: MysticAbility,
    effectiveCostType: AbilityCostType,
    enabled: Boolean,
    onValue: (MysticAbility) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TwoFields(
            { ChoiceField("Custo", effectiveCostType, listOf(effectiveCostType), false, it, display = { value -> value.label }) { } },
            {
                if (effectiveCostType != AbilityCostType.NONE) {
                    IntegerField("Valor do custo", ability.costValue, enabled, it) { value ->
                        onValue(ability.copy(costType = effectiveCostType, costValue = value.coerceAtLeast(0)))
                    }
                }
            },
        )
        TwoFields(
            { ChoiceField("Execução", ability.executionType, AbilityExecution.entries.filterNot { value -> value == AbilityExecution.PASSIVE }, enabled, it, display = { value -> value.label }) { value -> onValue(ability.copy(executionType = value, action = value.label)) } },
            { ChoiceField("Alcance", ability.rangeType, AbilityRange.entries, enabled, it, display = { value -> value.label }) { value -> onValue(ability.copy(rangeType = value, range = value.label)) } },
        )
        if (ability.executionType == AbilityExecution.TIME) {
            val timeLabel = if (ability.type.equals("Runa", true)) "Tempo de inscrição" else "Tempo de execução"
            TwoFields(
                { IntegerField(timeLabel, ability.timeValue, enabled, it) { value -> onValue(ability.copy(timeValue = value.coerceAtLeast(0))) } },
                { ChoiceField("Unidade", ability.timeUnit, AbilityTimeUnit.entries, enabled, it, display = { value -> value.label }) { value -> onValue(ability.copy(timeUnit = value)) } },
            )
        }
    }
}

@Composable
private fun MysticDurationAndEffectFields(
    ability: MysticAbility,
    enabled: Boolean,
    onValue: (MysticAbility) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CollaborativeSheetField("mysticAbilities/${ability.id}/targetArea", "Alvo / Área (opcional)", ability.targetArea, enabled = enabled) { onValue(ability.copy(targetArea = it)) }
        TwoFields(
            { ChoiceField("Duração", ability.durationType, AbilityDuration.entries, enabled, it, display = { value -> value.label }) { value -> onValue(ability.copy(durationType = value, duration = value.label)) } },
            { ChoiceField("Resistência", ability.resistance, AbilityResistance.entries, enabled, it, display = { value -> value.label }) { value -> onValue(ability.copy(resistance = value)) } },
        )
        if (ability.durationType == AbilityDuration.TURNS) {
            IntegerField("Quantidade de turnos", ability.durationValue, enabled) { value -> onValue(ability.copy(durationValue = value.coerceAtLeast(0))) }
        }
        if (ability.durationType == AbilityDuration.TIME) {
            TwoFields(
                { IntegerField("Tempo de duração", ability.durationValue, enabled, it) { value -> onValue(ability.copy(durationValue = value.coerceAtLeast(0))) } },
                { ChoiceField("Unidade da duração", ability.durationUnit, listOf(AbilityTimeUnit.HOURS, AbilityTimeUnit.DAYS), enabled, it, display = { value -> value.label }) { value -> onValue(ability.copy(durationUnit = value)) } },
            )
        }
        CollaborativeSheetField("mysticAbilities/${ability.id}/effect", "Efeito", ability.effect, multiline = true, enabled = enabled) { onValue(ability.copy(effect = it)) }
        AbilityAvailabilityEditor(ability.favorite, ability.available, enabled) { favorite, available ->
            onValue(ability.copy(favorite = favorite, available = available))
        }
    }
}

@Composable
fun ConditionSection(
    character: Character,
    enabled: Boolean,
    onChange: (Character) -> Unit,
    modifier: Modifier = Modifier,
) {
    var newlyAddedId by remember(character.id) { mutableStateOf<String?>(null) }
    val instances = resolveCanonicalConditions(character)
    val descriptions = character.conditions.associate { it.id to it.summary }
    val updateInstances: (List<ConditionInstance>, String?, String?) -> Unit = { values, editedId, editedDescription ->
        onChange(characterWithUpdatedConditions(character, values, descriptions, editedId, editedDescription))
    }
    TechPanel(modifier = modifier, accent = MaterialTheme.colorScheme.error) {
        SectionHeader("13", "Condições")
        if (instances.isEmpty()) {
            SdoInsetCard(contentPadding = 14.dp) {
                Text(
                    "Nenhuma condição ativa no momento.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        instances.forEachIndexed { index, condition ->
            androidx.compose.runtime.key(condition.instanceId.value) {
                ConditionEditor(
                    index = index,
                    condition = condition,
                    description = descriptions[condition.instanceId.value].orEmpty(),
                    enabled = enabled,
                    onRemove = {
                        if (newlyAddedId == condition.instanceId.value) newlyAddedId = null
                        updateInstances(instances.filterIndexed { itemIndex, _ -> itemIndex != index }, null, null)
                    },
                    onValue = { updated, description ->
                        updateInstances(
                            instances.replace(index, updated),
                            updated.instanceId.value,
                            description,
                        )
                    },
                    initialEditing = condition.instanceId.value == newlyAddedId,
                )
            }
        }
        AddButton("Adicionar condição", enabled) {
            val condition = ConditionInstance(
                payload = ConditionPayload(kind = ConditionKind.Abalado, duration = Duration(DurationKind.Instant)),
                source = Source.narrative(NarrativeSourceId("manual-condition")),
            )
            newlyAddedId = condition.instanceId.value
            updateInstances(instances + condition, null, null)
        }
    }
}

private fun resolveCanonicalConditions(character: Character): List<ConditionInstance> =
    character.conditionInstances.ifEmpty {
        character.conditions.mapNotNull { runCatching { it.toCanonicalInstance() }.getOrNull() }
    }

private fun characterWithUpdatedConditions(
    character: Character,
    values: List<ConditionInstance>,
    descriptions: Map<String, String>,
    editedId: String?,
    editedDescription: String?,
): Character {
    val updated = character.withCanonicalConditions(values)
    return updated.copy(
        conditions = updated.conditions.map { legacy ->
            val summary = if (legacy.id == editedId) editedDescription.orEmpty() else descriptions[legacy.id].orEmpty()
            legacy.copy(summary = summary)
        },
    )
}

@Composable
private fun ConditionEditor(
    index: Int,
    condition: ConditionInstance,
    description: String,
    enabled: Boolean,
    onRemove: () -> Unit,
    onValue: (ConditionInstance, String) -> Unit,
    initialEditing: Boolean = false,
) {
    var draftDescription by remember(condition.instanceId.value) { mutableStateOf(description) }
    var editing by rememberSaveable(condition.instanceId.value) { mutableStateOf(initialEditing) }
    val showEditor = enabled && editing
    LaunchedEffect(description) {
        if (description != draftDescription) draftDescription = description
    }
    SdoInsetCard(contentPadding = 12.dp) {
        ConditionEditorHeader(
            index = index,
            showEditor = showEditor,
            enabled = enabled,
            onToggleEdit = { editing = !editing },
            onRemove = onRemove,
        )
        if (showEditor) {
            ConditionEditForm(
                condition = condition,
                draftDescription = draftDescription,
                enabled = enabled,
                onConditionChange = { onValue(it, draftDescription) },
                onDescriptionChange = {
                    draftDescription = it
                    onValue(condition, it)
                },
            )
        } else {
            ConditionReadOnlySummary(
                condition = condition,
                draftDescription = draftDescription,
                enabled = enabled,
                onStartEdit = { editing = true },
            )
        }
    }
}

@Composable
private fun ConditionEditorHeader(
    index: Int,
    showEditor: Boolean,
    enabled: Boolean,
    onToggleEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SdoMetadataText(
            "CONDIÇÃO ${(index + 1).toString().padStart(2, '0')}",
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        CompactEditToggleButton(
            editing = showEditor,
            enabled = enabled,
            onClick = onToggleEdit,
        )
        RemoveButton(enabled, "Remover condição", onClick = onRemove)
    }
}

@Composable
private fun ConditionEditForm(
    condition: ConditionInstance,
    draftDescription: String,
    enabled: Boolean,
    onConditionChange: (ConditionInstance) -> Unit,
    onDescriptionChange: (String) -> Unit,
) {
    val selectedDuration = condition.duration?.kind ?: DurationKind.Instant
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceField("Condição", condition.kind, ConditionKind.entries, enabled, display = { it.label }) {
            onConditionChange(condition.copy(payload = condition.payload.copy(kind = it)))
        }
        TwoFields(
            {
                IntegerField("Intensidade", condition.intensity ?: 0, enabled, it) { value ->
                    onConditionChange(condition.copy(payload = condition.payload.copy(intensity = value.takeIf { level -> level > 0 })))
                }
            },
            {
                ChoiceField("Duração", selectedDuration, DurationKind.entries, enabled, it, display = { value -> value.label }) { value ->
                    val duration = condition.duration.withKind(value)
                    onConditionChange(condition.copy(payload = condition.payload.copy(duration = duration)))
                }
            },
        )
        ConditionChannelingRow(condition = condition, enabled = enabled, onConditionChange = onConditionChange)
        ConditionDurationExtraFields(
            selectedDuration = selectedDuration,
            condition = condition,
            enabled = enabled,
            onConditionChange = onConditionChange,
        )
        SheetTextField(
            "Descrição",
            draftDescription,
            multiline = true,
            enabled = enabled,
            fieldKey = "conditions/${condition.instanceId.value}/description",
            onValue = onDescriptionChange,
        )
    }
}

@Composable
private fun ConditionChannelingRow(
    condition: ConditionInstance,
    enabled: Boolean,
    onConditionChange: (ConditionInstance) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {}
            .testTag("condition_channeling_" + condition.instanceId.value),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.sustained_channeling_label), Modifier.weight(1f))
        SdoSwitch(
            checked = condition.duration?.requiresChanneling == true,
            enabled = enabled,
            onCheckedChange = { required ->
                val duration = (condition.duration ?: Duration(DurationKind.Scene)).copy(requiresChanneling = required)
                onConditionChange(condition.copy(payload = condition.payload.copy(duration = duration)))
            },
        )
    }
}

@Composable
private fun ConditionDurationExtraFields(
    selectedDuration: DurationKind,
    condition: ConditionInstance,
    enabled: Boolean,
    onConditionChange: (ConditionInstance) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (selectedDuration == DurationKind.Turns) {
            IntegerField("Quantidade de turnos", condition.duration?.turns ?: 1, enabled) { value ->
                val duration = condition.duration.withKind(DurationKind.Turns).copy(turns = value.coerceAtLeast(1))
                onConditionChange(condition.copy(payload = condition.payload.copy(duration = duration)))
            }
        }
        if (selectedDuration == DurationKind.Timed) {
            val currentUnit = condition.duration?.timed?.unit ?: DurationTimeUnit.Hours
            val currentAmount = condition.duration?.timed?.amount ?: 1
            TwoFields(
                {
                    IntegerField("Tempo", currentAmount, enabled, it) { value ->
                        val timed = TimedDuration(value.coerceAtLeast(1), currentUnit)
                        val duration = condition.duration.withKind(DurationKind.Timed).copy(timed = timed)
                        onConditionChange(condition.copy(payload = condition.payload.copy(duration = duration)))
                    }
                },
                {
                    ChoiceField("Unidade", currentUnit, DurationTimeUnit.entries, enabled, it, display = { unit -> unit.label }) { unit ->
                        val timed = TimedDuration(currentAmount, unit)
                        val duration = condition.duration.withKind(DurationKind.Timed).copy(timed = timed)
                        onConditionChange(condition.copy(payload = condition.payload.copy(duration = duration)))
                    }
                },
            )
        }
    }
}

@Composable
private fun ConditionReadOnlySummary(
    condition: ConditionInstance,
    draftDescription: String,
    enabled: Boolean,
    onStartEdit: () -> Unit,
) {
    val durationText = when (val d = condition.duration?.kind ?: DurationKind.Instant) {
        DurationKind.Turns -> "${condition.duration?.turns ?: 1} turno(s)"
        DurationKind.Timed -> "${condition.duration?.timed?.amount ?: 1} ${condition.duration?.timed?.unit?.label ?: ""}".trim()
        else -> d.label
    }
    val metaItems = buildList {
        add("DURAÇÃO // $durationText")
        val intensity = condition.intensity ?: 0
        if (intensity > 0) add("INTENSIDADE // $intensity")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.sdoClickable(onClick = onStartEdit) else Modifier),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        com.kinderman.sdo.ui.SdoCardTitle(
            text = condition.kind.label,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleMedium,
        )
        com.kinderman.sdo.ui.SdoResponsiveGrid(metaItems, minItemWidth = 132.dp) { item, modifier ->
            SdoInsetCard(modifier = modifier, contentPadding = 8.dp) {
                SdoMetadataText(item, color = MaterialTheme.colorScheme.secondary)
            }
        }
        if (draftDescription.isNotBlank()) {
            Text(
                text = draftDescription.trim(),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
internal fun AbilityAvailabilityEditor(
    favorite: Boolean,
    available: Boolean,
    enabled: Boolean,
    onChange: (Boolean, Boolean) -> Unit,
) {
    com.kinderman.sdo.ui.SdoResponsiveGrid(listOf("FAVORITE", "AVAILABLE"), minItemWidth = 140.dp) { kind, modifier ->
        when (kind) {
            "FAVORITE" -> SdoTextButton({ onChange(!favorite, available) }, enabled = enabled, modifier = modifier) {
                com.kinderman.sdo.ui.AdaptiveActionLabel(if (favorite) "★ FAVORITO" else "☆ FAVORITO")
            }
            else -> SdoTextButton({ onChange(favorite, !available) }, enabled = enabled, modifier = modifier) {
                com.kinderman.sdo.ui.AdaptiveActionLabel(if (available) "DISPONÍVEL" else "INDISPONÍVEL")
            }
        }
    }
}

@Composable
fun NarrativeSection(character: Character, enabled: Boolean, onChange: (Character) -> Unit) {
    var editing by rememberSaveable(character.id) { mutableStateOf(false) }
    var confirmClear by rememberSaveable(character.id) { mutableStateOf(false) }
    val showEditor = enabled && editing
    TechPanel {
        SectionShowcaseHeader(
            index = "17",
            title = "História",
            subtitle = "ARQUIVO BIOGRÁFICO",
            editing = editing,
            enabled = enabled,
            onToggle = { editing = !editing },
            trailingActions = {
                if (enabled && character.story.isNotBlank()) {
                    RemoveButton(enabled = true, description = "Apagar história") {
                        confirmClear = true
                    }
                }
            },
        )
        if (showEditor) {
            CollaborativeSheetField("story", "História", character.story, multiline = true, enabled = enabled) { onChange(character.copy(story = it)) }
        } else {
            StoryReadOnlyShowcase(character)
        }
    }
    if (confirmClear) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("APAGAR HISTÓRIA") },
            text = { Text("Deseja apagar todo o texto da história do personagem?") },
            confirmButton = {
                SdoTextButton(
                    onClick = {
                        confirmClear = false
                        onChange(character.copy(story = ""))
                    },
                ) { Text("APAGAR", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                SdoTextButton(onClick = { confirmClear = false }) { Text("CANCELAR") }
            },
        )
    }
}

@Composable
private fun StoryReadOnlyShowcase(character: Character) {
    val identitySummary = listOf(character.name, character.race, character.occupation)
        .filter(String::isNotBlank)
        .joinToString(" · ")
        .ifBlank { "Personagem sem identificação" }
    SdoInsetCard(contentPadding = 12.dp, verticalSpacing = 8.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = identitySummary,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = character.story.trim().ifBlank { "Nenhum registro biográfico inscrito ainda." },
                color = if (character.story.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
