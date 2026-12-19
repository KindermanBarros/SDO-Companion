package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.kinderman.sdo.domain.catalog.ItemCreationRules
import com.kinderman.sdo.domain.model.CanonicalItemCategory
import com.kinderman.sdo.domain.model.CustomItemEffectDraft
import com.kinderman.sdo.domain.model.CustomItemSpec
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ItemEffectCondition
import com.kinderman.sdo.domain.model.ItemEffectType
import com.kinderman.sdo.domain.model.ItemQuality
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInfoButton
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoTextButton

/**
 * Full-screen dialog for editing an existing [InventoryItem] or creating a custom item from scratch.
 * Shares [CustomItemEditorForm] with [InventoryItemModal] (DRY).
 */
@Composable
internal fun CustomItemEditorDialog(
    onDismiss: () -> Unit,
    existingItem: InventoryItem? = null,
    onConfirm: (InventoryItem) -> Unit,
) {
    var spec by remember(existingItem?.id) {
        mutableStateOf(existingItem?.let(CustomItemSpec::fromItem) ?: CustomItemSpec())
    }
    val title = if (existingItem == null) "CRIAR ITEM DO ZERO" else "EDITAR ITEM"
    val confirmLabel = if (existingItem == null) "Criar item" else "Salvar alterações"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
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
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    SdoInfoButton(
                        title = EquipmentInfoGuide.ITEM_CREATOR_INFO_TITLE,
                        summary = EquipmentInfoGuide.ITEM_CREATOR_INFO_SUMMARY,
                        items = EquipmentInfoGuide.itemCreatorItems,
                    )
                    SdoTextButton(onClick = onDismiss) { Text("Fechar") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CustomItemEditorForm(
                    spec = spec,
                    isEditingExisting = existingItem != null,
                    onSpecChange = { spec = it },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                ModalBottomActions(
                    secondaryLabel = "Cancelar",
                    onSecondary = onDismiss,
                    primaryLabel = if (spec.name.isNotBlank()) confirmLabel else "Informe o nome",
                    primaryEnabled = spec.name.isNotBlank(),
                    onPrimary = { onConfirm(spec.toInventoryItem(existingItem)) },
                )
            }
        }
    }
}

/** Category-driven form used for both creating custom items from scratch and editing existing items. */
@Composable
internal fun CustomItemEditorForm(
    spec: CustomItemSpec,
    isEditingExisting: Boolean,
    onSpecChange: (CustomItemSpec) -> Unit,
    modifier: Modifier = Modifier,
    headerContent: (@Composable () -> Unit)? = null,
) {
    val qualityOptions = remember { ItemCreationRules.qualitiesFor(initialCreation = false) }
    var showAdvanced by remember { mutableStateOf(spec.extraEffects.isNotEmpty() || spec.enhancementSlots > 0) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        headerContent?.invoke()
        HudTextField("Nome do item (obrigatório)", spec.name) { onSpecChange(spec.copy(name = it)) }
        CustomItemCategorySelector(
            selected = spec.category,
            onSelect = { category -> onSpecChange(spec.copy(category = category)) },
        )
        TwoFields(
            { IntegerField("Quantidade", spec.quantity, true, it) { v -> onSpecChange(spec.copy(quantity = v.coerceAtLeast(if (spec.capabilities.isStackable) 0 else 1))) } },
            { IntegerField("Carga", spec.load, true, it) { v -> onSpecChange(spec.copy(load = v.coerceAtLeast(0))) } },
        )
        CustomItemCategorySpecificFields(
            spec = spec,
            qualityOptions = qualityOptions,
            isEditingExisting = isEditingExisting,
            onSpecChange = onSpecChange,
        )
        HudTextField("Descrição ou efeito narrativo", spec.description, multiline = true) {
            onSpecChange(spec.copy(description = it))
        }
        SdoTextButton(onClick = { showAdvanced = !showAdvanced }, modifier = Modifier.fillMaxWidth()) {
            Text(if (showAdvanced) "OCULTAR APRIMORAMENTOS E EFEITOS EXTRAS" else "APRIMORAMENTOS E EFEITOS EXTRAS (OPCIONAL)")
        }
        if (showAdvanced) CustomItemAdvancedSection(spec = spec, onSpecChange = onSpecChange)
    }
}

@Composable
private fun CustomItemCategorySpecificFields(
    spec: CustomItemSpec,
    qualityOptions: List<ItemQuality>,
    isEditingExisting: Boolean,
    onSpecChange: (CustomItemSpec) -> Unit,
) {
    val caps = spec.capabilities
    if (caps.isContainer) {
        IntegerField("Capacidade da mochila (+Carga)", spec.backpackCapacity, true) { v ->
            onSpecChange(spec.copy(backpackCapacity = v.coerceAtLeast(0)))
        }
    }
    if (caps.canWearOnBody && !caps.isContainer) {
        CustomItemBodyRegionCard(spec = spec, onSpecChange = onSpecChange)
    }
    if (caps.canWield) {
        CustomItemHandsSelector(handsRequired = spec.handsRequired, onSelect = { onSpecChange(spec.copy(handsRequired = it)) })
    }
    if (caps.supportsProtectionStats) CustomItemProtectionFields(spec = spec, onSpecChange = onSpecChange)
    if (caps.supportsCombatStats) CustomItemCombatFields(spec = spec, onSpecChange = onSpecChange)
    if (caps.supportsDurability || isEditingExisting) {
        CustomItemDurabilityAndQualityFields(spec, qualityOptions, isEditingExisting, onSpecChange)
    }
}

@Composable
private fun CustomItemBodyRegionCard(
    spec: CustomItemSpec,
    onSpecChange: (CustomItemSpec) -> Unit,
) {
    SdoInsetCard(contentPadding = 12.dp, verticalSpacing = 8.dp) {
        SdoMetadataText("REGIÕES CORPORAIS DE USO", color = MaterialTheme.colorScheme.primary)
        if (spec.category == CanonicalItemCategory.SHIELD) {
            Text(
                "Escudos podem ser empunhados em uma mão (PG ativa) ou presos nas costas (Torso, sem ocupar mãos).",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        BodyRegionMultiSelector(
            selected = spec.targetRegions,
            onSelectionChange = { onSpecChange(spec.copy(targetRegions = it)) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomItemCategorySelector(
    selected: CanonicalItemCategory,
    onSelect: (CanonicalItemCategory) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SdoMetadataText("CATEGORIA", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CustomItemSpec.editableCategories.forEach { category ->
                SdoFilterChip(
                    label = category.canonicalLabel,
                    selected = selected == category,
                    onClick = { onSelect(category) },
                )
            }
        }
    }
}

@Composable
private fun CustomItemHandsSelector(
    handsRequired: Int,
    onSelect: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SdoMetadataText("EMPUNHADURA", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SdoFilterChip(label = "1 Mão", selected = handsRequired == 1, onClick = { onSelect(1) })
            SdoFilterChip(label = "2 Mãos", selected = handsRequired == 2, onClick = { onSelect(2) })
        }
    }
}

@Composable
private fun CustomItemProtectionFields(
    spec: CustomItemSpec,
    onSpecChange: (CustomItemSpec) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TwoFields(
            { IntegerField("PG (Proteção Geral)", spec.pg, true, it) { v -> onSpecChange(spec.copy(pg = v)) } },
            { IntegerField("PL (Proteção Local)", spec.pl, true, it) { v -> onSpecChange(spec.copy(pl = v)) } },
        )
        HudTextField(
            label = "LA — Limite de Agilidade (vazio = sem limite)",
            value = spec.agilityLimit?.toString().orEmpty(),
        ) { raw ->
            val trimmed = raw.trim()
            onSpecChange(spec.copy(agilityLimit = trimmed.toIntOrNull()?.coerceAtLeast(0)))
        }
    }
}

@Composable
private fun CustomItemCombatFields(
    spec: CustomItemSpec,
    onSpecChange: (CustomItemSpec) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TwoFields(
            { IntegerField("Bônus de Ataque", spec.attackBonus, true, it) { v -> onSpecChange(spec.copy(attackBonus = v)) } },
            { IntegerField("Bônus de Dano", spec.damageBonus, true, it) { v -> onSpecChange(spec.copy(damageBonus = v)) } },
        )
        IntegerField("Alcance (m)", spec.range, true) { v -> onSpecChange(spec.copy(range = v.coerceAtLeast(0))) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomItemDurabilityAndQualityFields(
    spec: CustomItemSpec,
    qualityOptions: List<ItemQuality>,
    isEditingExisting: Boolean,
    onSpecChange: (CustomItemSpec) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (isEditingExisting) {
            TwoFields(
                { IntegerField("Durabilidade atual", spec.durabilityCurrent, true, it) { v -> onSpecChange(spec.copy(durabilityCurrent = v.coerceAtLeast(0))) } },
                { IntegerField("Durabilidade máxima", spec.durabilityMax, true, it) { v -> onSpecChange(spec.copy(durabilityMax = v.coerceAtLeast(1))) } },
            )
        } else {
            IntegerField("Durabilidade", spec.durabilityMax, true) { v ->
                val safe = v.coerceAtLeast(1)
                onSpecChange(spec.copy(durabilityCurrent = safe, durabilityMax = safe))
            }
        }
        SdoMetadataText("QUALIDADE", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            qualityOptions.forEach { quality ->
                SdoFilterChip(
                    label = quality.label,
                    selected = spec.quality == quality,
                    onClick = { onSpecChange(spec.copy(quality = quality)) },
                )
            }
        }
    }
}

private val customEffectTypes = listOf(
    ItemEffectType.ATTRIBUTE,
    ItemEffectType.KNOWLEDGE,
    ItemEffectType.DAMAGE_REDUCTION,
    ItemEffectType.MAGIC_DAMAGE,
    ItemEffectType.RULE,
)

@Composable
private fun CustomItemAdvancedSection(
    spec: CustomItemSpec,
    onSpecChange: (CustomItemSpec) -> Unit,
) {
    SdoInsetCard(contentPadding = 12.dp, verticalSpacing = 8.dp) {
        IntegerField("Espaços de Aprimoramento", spec.enhancementSlots, true) { v ->
            onSpecChange(spec.copy(enhancementSlots = v.coerceAtLeast(0)))
        }
        SdoMetadataText("EFEITOS MECÂNICOS EXTRAS", color = MaterialTheme.colorScheme.primary)
        spec.extraEffects.forEachIndexed { index, effect ->
            CustomEffectRow(
                effect = effect,
                onChange = { updated ->
                    onSpecChange(spec.copy(extraEffects = spec.extraEffects.replace(index, updated)))
                },
                onRemove = {
                    onSpecChange(spec.copy(extraEffects = spec.extraEffects.filterIndexed { i, _ -> i != index }))
                },
            )
        }
        SdoTextButton(
            onClick = {
                val defaultCondition = if (spec.capabilities.canWield && !spec.capabilities.canWearOnBody) {
                    ItemEffectCondition.WIELDED
                } else {
                    ItemEffectCondition.EQUIPPED
                }
                onSpecChange(spec.copy(extraEffects = spec.extraEffects + CustomItemEffectDraft(condition = defaultCondition)))
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("+ ADICIONAR EFEITO MECÂNICO") }
    }
}

@Composable
private fun CustomEffectRow(
    effect: CustomItemEffectDraft,
    onChange: (CustomItemEffectDraft) -> Unit,
    onRemove: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ChoiceField(
            label = "Tipo de efeito",
            value = effect.type,
            options = customEffectTypes,
            enabled = true,
            display = { type ->
                when (type) {
                    ItemEffectType.ATTRIBUTE -> "Atributo (ex.: FOR)"
                    ItemEffectType.KNOWLEDGE -> "Conhecimento"
                    ItemEffectType.DAMAGE_REDUCTION -> "Redução de dano"
                    ItemEffectType.MAGIC_DAMAGE -> "Dano mágico"
                    else -> "Regra especial"
                }
            },
        ) { onChange(effect.copy(type = it)) }
        ChoiceField(
            label = "Ativo quando",
            value = effect.condition,
            options = ItemEffectCondition.entries,
            enabled = true,
            display = { if (it == ItemEffectCondition.WIELDED) "Empunhado" else "Vestido no corpo" },
        ) { onChange(effect.copy(condition = it)) }
        if (effect.type != ItemEffectType.RULE) {
            TwoFields(
                { IntegerField("Valor", effect.value, true, it) { v -> onChange(effect.copy(value = v)) } },
                { HudTextField("Alvo (ex.: FOR)", effect.target, it) { t -> onChange(effect.copy(target = t)) } },
            )
        } else {
            HudTextField("Descrição da regra", effect.description) { onChange(effect.copy(description = it)) }
        }
        SdoTextButton(onClick = onRemove) { Text("REMOVER EFEITO") }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
