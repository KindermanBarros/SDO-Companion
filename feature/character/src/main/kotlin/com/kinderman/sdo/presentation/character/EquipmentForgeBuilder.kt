package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.catalog.ItemCreationRules
import com.kinderman.sdo.domain.model.BuiltItem
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ItemCreationDraft
import com.kinderman.sdo.domain.model.ItemPart
import com.kinderman.sdo.domain.model.ItemQuality
import com.kinderman.sdo.domain.model.handsRequired
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText

private enum class BuilderStep(val label: String) {
    BASE("Base"),
    MATERIAL("Material"),
    QUALITY("Qualidade"),
    MODIFICATIONS("Modificações"),
    ENHANCEMENTS("Aprimoramentos"),
    REVIEW("Revisão"),
}

private data class StructuredBuilderState(
    val weapon: Boolean,
    val basePool: List<ItemPart>,
    val base: ItemPart,
    val materialPool: List<ItemPart>,
    val material: ItemPart,
    val hasAlloy: Boolean,
    val secondaryMaterial: ItemPart?,
    val qualityOptions: List<ItemQuality>,
    val quality: ItemQuality,
    val availableModifications: List<ItemPart>,
    val modifications: List<ItemPart>,
    val enhancementSlots: Int,
    val enhancementOptions: List<ItemPart>,
    val enhancements: List<ItemPart>,
    val gems: List<ItemPart>,
    val technologies: List<ItemPart>,
    val built: BuiltItem,
)

private fun resolveBasePool(kind: BuilderKind): List<ItemPart> = when (kind) {
    BuilderKind.WEAPON -> ItemCreationRules.weaponBases
    BuilderKind.ACCESSORY -> ItemCreationRules.armorBases.filter { it.group == "Acessório" }
    else -> ItemCreationRules.armorBases.filterNot { it.group == "Acessório" }
}

private fun resolveMaterialPool(weapon: Boolean, baseId: String, initialCreation: Boolean): List<ItemPart> {
    val rawMaterials = if (weapon) ItemCreationRules.weaponMaterials else ItemCreationRules.armorMaterials
    val restricted = if (!weapon && baseId == "gibao") rawMaterials.filter { it.id == "organico" } else rawMaterials
    return ItemCreationRules.materialsFor(restricted, initialCreation)
}

private fun resolveSelectedMaterial(
    materialPool: List<ItemPart>,
    weapon: Boolean,
    baseId: String,
    materialId: String,
): ItemPart {
    val defaultMaterialId = if (!weapon && baseId == "gibao") "organico" else "ligas_comuns"
    return materialPool.firstOrNull { it.id == materialId }
        ?: materialPool.firstOrNull { it.id == defaultMaterialId }
        ?: materialPool.first()
}

private fun resolveStructuredBuilderState(
    kind: BuilderKind,
    initialCreation: Boolean,
    draft: ItemCreationDraft,
): StructuredBuilderState? {
    val weapon = kind == BuilderKind.WEAPON
    val basePool = resolveBasePool(kind)
    val base = basePool.firstOrNull { it.id == draft.baseId } ?: basePool.firstOrNull() ?: return null
    val materialPool = resolveMaterialPool(weapon, base.id, initialCreation)
    if (materialPool.isEmpty()) return null

    val material = resolveSelectedMaterial(materialPool, weapon, base.id, draft.materialId)
    val hasAlloy = material.id.startsWith("ligas_")
    val secondaryMaterial = if (hasAlloy) {
        materialPool.firstOrNull { it.id == draft.secondaryMaterialId && it.id != material.id }
    } else {
        null
    }
    val qualityOptions = ItemCreationRules.qualitiesFor(initialCreation)
    val quality = draft.quality.takeIf { it in qualityOptions } ?: ItemQuality.COMMON
    val availableModifications = ItemCreationRules.compatibleModifications(base, weapon)
    val modifications = availableModifications.filter { it.id in draft.modificationIds }
    val enhancementSlots = if (quality == ItemQuality.MUNDANE) 0 else {
        base.enhancementSlots + modifications.sumOf(ItemPart::enhancementSlots).coerceAtMost(5)
    }
    val enhancementOptions = ItemCreationRules.compatibleEnhancements(base, initialCreation)
    val enhancements = enhancementOptions.filter { it.id in draft.enhancementIds }.take(enhancementSlots)
    val gems = enhancements.filterNot { ItemCreationRules.enhancementIsTechnology(it.id) }
    val technologies = enhancements.filter { ItemCreationRules.enhancementIsTechnology(it.id) }
    val built = ItemCreationRules.build(
        base = base,
        material = material,
        secondaryMaterial = secondaryMaterial,
        modifications = modifications,
        gemSlots = 0,
        technologySlots = 0,
        customName = draft.customName,
        quality = quality,
        components = gems,
        technologies = technologies,
        enhancementSlots = enhancementSlots,
    )
    return StructuredBuilderState(
        weapon = weapon,
        basePool = basePool,
        base = base,
        materialPool = materialPool,
        material = material,
        hasAlloy = hasAlloy,
        secondaryMaterial = secondaryMaterial,
        qualityOptions = qualityOptions,
        quality = quality,
        availableModifications = availableModifications,
        modifications = modifications,
        enhancementSlots = enhancementSlots,
        enhancementOptions = enhancementOptions,
        enhancements = enhancements,
        gems = gems,
        technologies = technologies,
        built = built,
    )
}

@Composable
internal fun StructuredBuilderContent(
    mode: ItemModalMode,
    availableKinds: List<BuilderKind>,
    kind: BuilderKind,
    draft: ItemCreationDraft,
    onSelectKind: (BuilderKind) -> Unit,
    onDraftChange: (ItemCreationDraft) -> Unit,
    onPreviewCostChange: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (InventoryItem) -> Unit,
) {
    val remainingHeritage = mode.remainingHeritageOrNull
    val initialCreation = mode.isCreation
    val stepIndex = (draft.step - 1).coerceIn(0, BuilderStep.entries.lastIndex)
    var searchQuery by remember(kind, stepIndex) { mutableStateOf("") }
    val state = remember(kind, initialCreation, draft) {
        resolveStructuredBuilderState(kind, initialCreation, draft)
    }

    Column(Modifier.fillMaxSize()) {
        if (state == null) {
            SideEffect { onPreviewCostChange(null) }
            EmptyBuilderCatalogState(onDismiss)
        } else {
            StructuredBuilderActiveContent(
                availableKinds = availableKinds,
                kind = kind,
                state = state,
                draft = draft,
                stepIndex = stepIndex,
                initialCreation = initialCreation,
                remainingHeritage = remainingHeritage,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                onSelectKind = onSelectKind,
                onDraftChange = onDraftChange,
                onPreviewCostChange = onPreviewCostChange,
                onDismiss = onDismiss,
                onAdd = onAdd,
            )
        }
    }
}

@Composable
private fun StructuredBuilderActiveContent(
    availableKinds: List<BuilderKind>,
    kind: BuilderKind,
    state: StructuredBuilderState,
    draft: ItemCreationDraft,
    stepIndex: Int,
    initialCreation: Boolean,
    remainingHeritage: Int?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectKind: (BuilderKind) -> Unit,
    onDraftChange: (ItemCreationDraft) -> Unit,
    onPreviewCostChange: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (InventoryItem) -> Unit,
) {
    val builtCost = state.built.creationCost
    val allowedByBudget = remainingHeritage == null || (builtCost != null && builtCost <= remainingHeritage)
    SideEffect { onPreviewCostChange(builtCost.takeIf { initialCreation }) }
    val steps = BuilderStep.entries
    val currentStep = steps[stepIndex]
    val isLastStep = stepIndex >= steps.lastIndex

    Column(Modifier.fillMaxSize()) {
        StructuredBuilderStepHeader(
            availableKinds = availableKinds,
            kind = kind,
            state = state,
            steps = steps,
            currentStep = currentStep,
            onSelectKind = onSelectKind,
            onSelectStep = { idx -> onDraftChange(draft.copy(step = idx + 1)) },
        )
        StructuredBuilderStepBody(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            currentStep = currentStep,
            kind = kind,
            state = state,
            draft = draft,
            initialCreation = initialCreation,
            allowedByBudget = allowedByBudget,
            searchQuery = searchQuery,
            onSearchQueryChange = onSearchQueryChange,
            onDraftChange = onDraftChange,
        )
        ModalBottomActions(
            secondaryLabel = if (stepIndex > 0) "Voltar" else "Cancelar",
            onSecondary = { if (stepIndex > 0) onDraftChange(draft.copy(step = stepIndex)) else onDismiss() },
            primaryLabel = structuredBuilderPrimaryLabel(isLastStep, allowedByBudget, initialCreation, builtCost),
            primaryEnabled = !isLastStep || !initialCreation || builtCost != null,
            onPrimary = {
                if (!isLastStep) onDraftChange(draft.copy(step = stepIndex + 2))
                else onAdd(state.built.toInventoryItem(initialCreation = initialCreation))
            },
        )
    }
}

private fun structuredBuilderPrimaryLabel(
    isLastStep: Boolean,
    allowedByBudget: Boolean,
    initialCreation: Boolean,
    builtCost: Int?,
): String = when {
    !isLastStep -> "Continuar"
    !allowedByBudget -> "Adicionar acima do orçamento"
    initialCreation && builtCost != null -> "Criar item • $builtCost PH"
    else -> "Criar item"
}

@Composable
private fun StructuredBuilderStepBody(
    currentStep: BuilderStep,
    kind: BuilderKind,
    state: StructuredBuilderState,
    draft: ItemCreationDraft,
    initialCreation: Boolean,
    allowedByBudget: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onDraftChange: (ItemCreationDraft) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (currentStep) {
            BuilderStep.BASE -> BuilderBaseStep(kind, state, draft, initialCreation, searchQuery, onSearchQueryChange, onDraftChange)
            BuilderStep.MATERIAL -> BuilderMaterialStep(state, draft, initialCreation, searchQuery, onSearchQueryChange, onDraftChange)
            BuilderStep.QUALITY -> BuilderQualityStep(state, draft, initialCreation, onDraftChange)
            BuilderStep.MODIFICATIONS -> BuilderModificationsStep(state, draft, initialCreation, searchQuery, onSearchQueryChange, onDraftChange)
            BuilderStep.ENHANCEMENTS -> BuilderEnhancementsStep(state, draft, initialCreation, searchQuery, onSearchQueryChange, onDraftChange)
            BuilderStep.REVIEW -> BuilderReviewStep(kind, state, initialCreation, allowedByBudget)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StructuredBuilderStepHeader(
    availableKinds: List<BuilderKind>,
    kind: BuilderKind,
    state: StructuredBuilderState,
    steps: List<BuilderStep>,
    currentStep: BuilderStep,
    onSelectKind: (BuilderKind) -> Unit,
    onSelectStep: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BuilderKindSelector(availableKinds, kind, onSelectKind)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            steps.forEachIndexed { idx, step ->
                SdoFilterChip(
                    label = "${idx + 1}. ${step.label}",
                    selected = currentStep == step,
                    onClick = { onSelectStep(idx) },
                )
            }
        }
        SdoInsetCard(contentPadding = 8.dp, verticalSpacing = 2.dp) {
            SdoMetadataText(
                text = "${state.base.name} · ${state.material.name} · ${state.quality.name} · Carga ${state.built.load}",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun BuilderBaseStep(
    kind: BuilderKind,
    state: StructuredBuilderState,
    draft: ItemCreationDraft,
    initialCreation: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onDraftChange: (ItemCreationDraft) -> Unit,
) {
    val filteredBases = state.basePool.filter { part ->
        searchQuery.isBlank() || listOf(part.name, part.effect, part.region).any { it.contains(searchQuery, true) }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HudTextField("Nome personalizado (opcional)", draft.customName) { onDraftChange(draft.copy(customName = it)) }
        HudTextField("Filtrar tipo de ${kind.label.lowercase()}", searchQuery, onValue = onSearchQueryChange)
        filteredBases.forEach { part ->
            SelectableModalCard(
                selected = state.base.id == part.id,
                onClick = {
                    val nextMaterialId = if (!state.weapon && part.id == "gibao") "organico" else draft.materialId
                    val nextMods = draft.modificationIds.filter { id ->
                        ItemCreationRules.compatibleModifications(part, state.weapon).any { it.id == id }
                    }
                    onDraftChange(draft.copy(baseId = part.id, materialId = nextMaterialId, modificationIds = nextMods))
                },
            ) { PartCardSummary(part = part, weapon = state.weapon, showHeritageCost = initialCreation) }
        }
    }
}

@Composable
private fun BuilderMaterialStep(
    state: StructuredBuilderState,
    draft: ItemCreationDraft,
    initialCreation: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onDraftChange: (ItemCreationDraft) -> Unit,
) {
    val filteredMaterials = state.materialPool.filter { part ->
        searchQuery.isBlank() || part.name.contains(searchQuery, true) || part.effect.contains(searchQuery, true)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HudTextField("Filtrar material", searchQuery, onValue = onSearchQueryChange)
        SdoMetadataText("MATERIAL PRINCIPAL", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        filteredMaterials.forEach { part ->
            SelectableModalCard(
                selected = state.material.id == part.id,
                onClick = {
                    onDraftChange(
                        draft.copy(
                            materialId = part.id,
                            secondaryMaterialId = draft.secondaryMaterialId.takeIf { part.id.startsWith("ligas_") && it != part.id }.orEmpty(),
                        ),
                    )
                },
            ) { PartCardSummary(part = part, weapon = state.weapon, showHeritageCost = initialCreation) }
        }
        if (state.hasAlloy) {
            SdoMetadataText("LIGA // SEGUNDO MATERIAL (OPCIONAL)", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            SelectableModalCard(
                selected = state.secondaryMaterial == null,
                onClick = { onDraftChange(draft.copy(secondaryMaterialId = "")) },
            ) { Text("Material puro (sem mistura)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface) }
            state.materialPool.filter { it.id != state.material.id }.forEach { part ->
                SelectableModalCard(
                    selected = state.secondaryMaterial?.id == part.id,
                    onClick = { onDraftChange(draft.copy(secondaryMaterialId = part.id)) },
                ) { PartCardSummary(part = part, weapon = state.weapon, showHeritageCost = initialCreation) }
            }
        }
    }
}

@Composable
private fun BuilderQualityStep(
    state: StructuredBuilderState,
    draft: ItemCreationDraft,
    initialCreation: Boolean,
    onDraftChange: (ItemCreationDraft) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        state.qualityOptions.forEach { opt ->
            SelectableModalCard(
                selected = state.quality == opt,
                onClick = { onDraftChange(draft.copy(quality = opt)) },
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(opt.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    if (initialCreation) {
                        SdoMetadataText(
                            text = "${if (opt.creationAdjustment >= 0) "+" else ""}${opt.creationAdjustment} PH",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                Text(
                    text = ItemCreationRules.qualityEffect(opt, armor = !state.weapon) ?: "Funcionamento padrão, sem bônus adicionais.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun BuilderModificationsStep(
    state: StructuredBuilderState,
    draft: ItemCreationDraft,
    initialCreation: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onDraftChange: (ItemCreationDraft) -> Unit,
) {
    val filteredMods = state.availableModifications.filter { mod ->
        searchQuery.isBlank() || listOf(mod.name, mod.group, mod.effect).any { it.contains(searchQuery, true) }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HudTextField("Filtrar modificação por nome, grupo ou efeito", searchQuery, onValue = onSearchQueryChange)
        if (filteredMods.isEmpty()) {
            Text("Nenhuma modificação compatível encontrada.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        } else {
            filteredMods.groupBy(ItemPart::group).forEach { (group, groupMods) ->
                if (group.isNotBlank()) {
                    SdoMetadataText(group.uppercase(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                }
                groupMods.forEach { mod ->
                    val checked = mod in state.modifications
                    SelectableModalCard(
                        selected = checked,
                        onClick = {
                            val next = ItemCreationRules.toggleModification(state.modifications, mod).map(ItemPart::id)
                            onDraftChange(draft.copy(modificationIds = next))
                        },
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                PartCardSummary(part = mod, weapon = state.weapon, showHeritageCost = initialCreation)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuilderEnhancementsStep(
    state: StructuredBuilderState,
    draft: ItemCreationDraft,
    initialCreation: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onDraftChange: (ItemCreationDraft) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SdoMetadataText(
            text = "ESPAÇOS DE APRIMORAMENTO // ${state.enhancements.size} / ${state.enhancementSlots}",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
        )
        if (state.quality == ItemQuality.MUNDANE || state.enhancementSlots == 0) {
            Text(
                text = "Itens mundanos ou sem encaixes não aceitam aprimoramentos. Adicione uma modificação de Encaixe ou altere a qualidade.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            HudTextField("Filtrar aprimoramento", searchQuery, onValue = onSearchQueryChange)
            val filteredEnh = state.enhancementOptions.filter { enh ->
                searchQuery.isBlank() || enh.name.contains(searchQuery, true) || enh.effect.contains(searchQuery, true)
            }
            filteredEnh.forEach { enh ->
                val checked = state.enhancements.any { it.id == enh.id }
                val canToggle = checked || state.enhancements.size < state.enhancementSlots
                BuilderEnhancementOptionCard(
                    enhancement = enh,
                    checked = checked,
                    canToggle = canToggle,
                    initialCreation = initialCreation,
                    onClick = {
                        val nextIds = when {
                            checked -> draft.enhancementIds - enh.id
                            state.enhancements.size < state.enhancementSlots -> draft.enhancementIds + enh.id
                            else -> draft.enhancementIds
                        }
                        onDraftChange(draft.copy(enhancementIds = nextIds))
                    },
                )
            }
        }
    }
}

private fun formatEnhancementSubtitle(enhancement: ItemPart, initialCreation: Boolean): String = listOfNotNull(
    if (ItemCreationRules.enhancementIsTechnology(enhancement.id)) "TECNOLOGIA" else "GEMA",
    enhancement.materialTier.takeIf(String::isNotBlank),
    if (initialCreation) "${enhancement.creationCost ?: "#"} PH" else null,
).joinToString(" // ")

@Composable
private fun BuilderEnhancementOptionCard(
    enhancement: ItemPart,
    checked: Boolean,
    canToggle: Boolean,
    initialCreation: Boolean,
    onClick: () -> Unit,
) {
    val subtitle = formatEnhancementSubtitle(enhancement, initialCreation)
    SelectableModalCard(selected = checked, onClick = onClick, enabled = canToggle) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Checkbox(checked = checked, onCheckedChange = null, enabled = canToggle)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(enhancement.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                SdoMetadataText(text = subtitle, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                if (enhancement.effect.isNotBlank()) {
                    Text(enhancement.effect, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun BuilderReviewStep(
    kind: BuilderKind,
    state: StructuredBuilderState,
    initialCreation: Boolean,
    allowedByBudget: Boolean,
) {
    val mixedMaterial = ItemCreationRules.mixMaterials(state.material, state.secondaryMaterial)
    val built = state.built
    val builtCost = built.creationCost
    val effects = buildReviewEffects(state, mixedMaterial)
    val costColor = if (allowedByBudget) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    val budgetErrorText = if (builtCost == null) "Itens # não podem ser criados com PH." else "Custo acima dos Pontos de Herança restantes."

    SdoInsetCard(contentPadding = 14.dp, verticalSpacing = 6.dp) {
        SdoCardTitle(built.name, style = MaterialTheme.typography.titleLarge)
        SdoMetadataText(
            text = "${kind.label} // ${mixedMaterial.name} // ${state.quality.label}",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelMedium,
        )
        SdoMetadataText(text = formatBuiltStats(built, state.weapon), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
        if (initialCreation) {
            SdoMetadataText(text = "CUSTO TOTAL // ${builtCost ?: "#"} PH", color = costColor, style = MaterialTheme.typography.titleMedium)
        }
        BuilderReviewComponentsSummary(state)
        if (effects.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            effects.forEach { effect -> Text("• $effect", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
        if (initialCreation && !allowedByBudget) {
            Text(text = budgetErrorText, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun BuilderReviewComponentsSummary(state: StructuredBuilderState) {
    val lines = listOfNotNull(
        state.modifications.takeIf(List<ItemPart>::isNotEmpty)?.let { "MODIFICAÇÕES // ${it.joinToString { p -> p.name }}" },
        state.gems.takeIf(List<ItemPart>::isNotEmpty)?.let { "GEMAS // ${it.joinToString { p -> p.name }}" },
        state.technologies.takeIf(List<ItemPart>::isNotEmpty)?.let { "TECNOLOGIAS // ${it.joinToString { p -> p.name }}" },
    )
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lines.forEach { line -> SdoMetadataText(line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun formatBuiltStats(built: BuiltItem, weapon: Boolean): String = buildList {
    add("PG ${built.pg}")
    add("PL ${built.pl}")
    add("CARGA ${built.load}")
    add("DUR ${built.durability}")
    built.agilityLimit?.let { add("LA $it") }
    if (weapon) add("${built.toInventoryItem().handsRequired()} MÃO(S)")
    if (built.region.isNotBlank()) add(built.region)
}.joinToString(" // ")

private fun buildReviewEffects(state: StructuredBuilderState, mixedMaterial: ItemPart): List<String> = buildList {
    add(state.base.effect)
    add(mixedMaterial.effect)
    mixedMaterial.traitIds.mapTo(this) { traitId -> "${ItemCreationRules.traitName(traitId)}: ${ItemCreationRules.traitDescription(traitId)}" }
    ItemCreationRules.qualityEffect(state.quality, armor = !state.weapon)?.let(::add)
    state.modifications.mapTo(this) { "${it.name}: ${it.effect}" }
    state.gems.mapTo(this) { "${it.name}: ${it.effect}" }
    state.technologies.mapTo(this) { "${it.name}: ${it.effect}" }
}.filter(String::isNotBlank).distinct()
