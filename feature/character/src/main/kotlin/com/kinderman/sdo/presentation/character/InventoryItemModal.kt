package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.catalog.ItemCreationRules
import com.kinderman.sdo.domain.catalog.toMysticAbility
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CustomItemSpec
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ItemCreationDraft
import com.kinderman.sdo.domain.model.ItemPart
import com.kinderman.sdo.domain.model.addCatalogInventoryItems
import com.kinderman.sdo.domain.model.addInventoryItem
import com.kinderman.sdo.domain.model.withAddedAsh
import com.kinderman.sdo.ui.SdoActionButton
import com.kinderman.sdo.ui.SdoActionStyle
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInfoButton
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.sdoClickable

internal sealed interface ItemModalMode {
    data class Creation(val remainingHeritage: Int) : ItemModalMode
    data object Sheet : ItemModalMode

    val remainingHeritageOrNull: Int?
        get() = (this as? Creation)?.remainingHeritage

    val isCreation: Boolean
        get() = this is Creation
}

private enum class ItemModalTab(val labelRes: Int) {
    CATALOG(R.string.inventory_select_catalog),
    BUILDER(R.string.inventory_create_custom),
}

private enum class CatalogSubTab(val label: String) {
    ITEMS("Itens"),
    ENHANCEMENTS("Aprimoramentos"),
    ASH("Cinzas"),
}

internal enum class BuilderKind(val label: String, val draftCategory: String) {
    WEAPON("Arma", "Arma"),
    ARMOR("Armadura", "Armadura"),
    ACCESSORY("Acessório", "Acessório"),
    CUSTOM("Personalizado", "Item"),
}

@Composable
internal fun InventoryAcquisitionActions(
    character: Character,
    catalog: List<CatalogEntry>,
    mode: ItemModalMode,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    var activeTab by rememberSaveable(character.id, mode.isCreation) {
        mutableStateOf<ItemModalTab?>(null)
    }
    val itemCatalog = remember(catalog) { catalog.filter { it.kind == CatalogKind.ITEM } }
    val ashCatalog = remember(catalog) { catalog.filter { it.kind == CatalogKind.ASH } }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SdoActionButton(
            label = stringResource(ItemModalTab.CATALOG.labelRes),
            onClick = { activeTab = ItemModalTab.CATALOG },
            enabled = enabled && (itemCatalog.isNotEmpty() || ashCatalog.isNotEmpty()),
            modifier = Modifier.weight(1f).testTag("inventory_open_catalog"),
            style = SdoActionStyle.SECONDARY,
        )
        SdoActionButton(
            label = stringResource(ItemModalTab.BUILDER.labelRes),
            onClick = { activeTab = ItemModalTab.BUILDER },
            enabled = enabled,
            modifier = Modifier.weight(1f).testTag("inventory_open_builder"),
            style = SdoActionStyle.PRIMARY,
        )
    }
    val tab = activeTab ?: return
    InventoryItemModal(
        mode = mode,
        tab = tab,
        itemCatalog = itemCatalog,
        ashCatalog = ashCatalog,
        itemCreationDraft = character.itemCreationDraft,
        onDraftChange = { onChange(character.copy(itemCreationDraft = it)) },
        onDismiss = { activeTab = null },
        onAddCatalogItems = { items ->
            onChange(character.addCatalogInventoryItems(items))
            activeTab = null
        },
        onAddItem = { item ->
            val updated = character.addInventoryItem(item)
            onChange(if (tab == ItemModalTab.BUILDER) updated.copy(itemCreationDraft = null) else updated)
            activeTab = null
        },
        onAddAsh = { entry, doses ->
            onChange(character.withAddedAsh(entry.toMysticAbility(), doses, mode.isCreation))
            activeTab = null
        },
    )
}

@Composable
private fun InventoryItemModal(
    mode: ItemModalMode,
    tab: ItemModalTab,
    itemCatalog: List<CatalogEntry>,
    ashCatalog: List<CatalogEntry>,
    itemCreationDraft: ItemCreationDraft?,
    onDraftChange: (ItemCreationDraft) -> Unit,
    onDismiss: () -> Unit,
    onAddCatalogItems: (List<InventoryItem>) -> Unit,
    onAddItem: (InventoryItem) -> Unit,
    onAddAsh: (entry: CatalogEntry, doses: Int) -> Unit,
) {
    var previewCost by remember(tab) { mutableStateOf<Int?>(null) }
    var catalogSubTab by rememberSaveable(tab) { mutableStateOf(CatalogSubTab.ITEMS) }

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
                ModalHeader(mode = mode, previewCost = previewCost, tab = tab, onDismiss = onDismiss)
                if (tab == ItemModalTab.CATALOG) {
                    CatalogSubTabRow(
                        selected = catalogSubTab,
                        hasAsh = ashCatalog.isNotEmpty(),
                        onSelect = { sub ->
                            catalogSubTab = sub
                            previewCost = null
                        },
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        tab == ItemModalTab.BUILDER -> BuilderTabContent(
                            mode = mode,
                            itemCreationDraft = itemCreationDraft,
                            onDraftChange = onDraftChange,
                            onPreviewCostChange = { previewCost = it },
                            onDismiss = onDismiss,
                            onAdd = onAddItem,
                        )
                        catalogSubTab == CatalogSubTab.ITEMS -> CatalogTabContent(
                            mode = mode,
                            entries = itemCatalog,
                            onPreviewCostChange = { previewCost = it },
                            onDismiss = onDismiss,
                            onSelect = onAddCatalogItems,
                        )
                        catalogSubTab == CatalogSubTab.ENHANCEMENTS -> EnhancementsTabContent(
                            mode = mode,
                            onPreviewCostChange = { previewCost = it },
                            onDismiss = onDismiss,
                            onAdd = onAddItem,
                        )
                        else -> AshTabContent(
                            mode = mode,
                            entries = ashCatalog,
                            onPreviewCostChange = { previewCost = it },
                            onDismiss = onDismiss,
                            onAdd = onAddAsh,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogSubTabRow(
    selected: CatalogSubTab,
    hasAsh: Boolean,
    onSelect: (CatalogSubTab) -> Unit,
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CatalogSubTab.entries.forEach { sub ->
            if (sub != CatalogSubTab.ASH || hasAsh) {
                SdoFilterChip(
                    label = sub.label,
                    selected = selected == sub,
                    onClick = { onSelect(sub) },
                )
            }
        }
    }
}

@Composable
private fun ModalHeader(
    mode: ItemModalMode,
    previewCost: Int?,
    tab: ItemModalTab,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(tab.labelRes),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            SdoInfoButton(
                title = EquipmentInfoGuide.ITEM_CREATOR_INFO_TITLE,
                summary = EquipmentInfoGuide.ITEM_CREATOR_INFO_SUMMARY,
                items = EquipmentInfoGuide.itemCreatorItems,
            )
            SdoTextButton(onClick = onDismiss) { Text(stringResource(R.string.inventory_close)) }
        }
        mode.remainingHeritageOrNull?.let { remaining ->
            val spent = (ItemCreationRules.HERITAGE_BUDGET - remaining).coerceAtLeast(0)
            val preview = previewCost ?: 0
            val afterPreview = remaining - preview
            val overBudget = previewCost != null && afterPreview < 0
            val budgetText = if (previewCost != null) {
                stringResource(R.string.inventory_heritage_preview, spent, preview, ItemCreationRules.HERITAGE_BUDGET, afterPreview)
            } else {
                stringResource(R.string.inventory_heritage_remaining, spent, ItemCreationRules.HERITAGE_BUDGET, remaining)
            }
            SdoMetadataText(
                text = budgetText,
                color = if (overBudget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
            )
            LinearProgressIndicator(
                progress = { ((spent + preview).toFloat() / ItemCreationRules.HERITAGE_BUDGET).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = if (overBudget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private val forgeBuilderKinds = listOf(BuilderKind.WEAPON, BuilderKind.ARMOR, BuilderKind.ACCESSORY)

private fun resolveBuilderKind(
    availableKinds: List<BuilderKind>,
    draftCategory: String,
    initialCreation: Boolean,
): BuilderKind = availableKinds.firstOrNull { it.draftCategory == draftCategory }
    ?: if (!initialCreation) BuilderKind.CUSTOM else BuilderKind.WEAPON

private fun resetDraftForKind(draft: ItemCreationDraft, selected: BuilderKind): ItemCreationDraft =
    draft.copy(
        category = selected.draftCategory,
        step = 1,
        baseId = "",
        materialId = "",
        secondaryMaterialId = "",
        modificationIds = emptyList(),
        enhancementIds = emptyList(),
    )

private fun initialBuilderDraft(
    existing: ItemCreationDraft?,
    initialCreation: Boolean,
): ItemCreationDraft = existing ?: ItemCreationDraft(
    category = if (initialCreation) BuilderKind.WEAPON.draftCategory else BuilderKind.CUSTOM.draftCategory,
)

@Composable
private fun BuilderTabContent(
    mode: ItemModalMode,
    itemCreationDraft: ItemCreationDraft?,
    onDraftChange: (ItemCreationDraft) -> Unit,
    onPreviewCostChange: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (InventoryItem) -> Unit,
) {
    val initialCreation = mode.isCreation
    val availableKinds = remember(initialCreation) {
        if (initialCreation) forgeBuilderKinds else BuilderKind.entries
    }
    var draft by remember { mutableStateOf(initialBuilderDraft(itemCreationDraft, initialCreation)) }
    val kind = resolveBuilderKind(availableKinds, draft.category, initialCreation)

    val updateDraft: (ItemCreationDraft) -> Unit = { next ->
        draft = next
        onDraftChange(next)
    }
    val selectKind: (BuilderKind) -> Unit = { selected ->
        if (selected != kind) updateDraft(resetDraftForKind(draft, selected))
    }

    Column(Modifier.fillMaxSize()) {
        if (!initialCreation) {
            BuilderModeSwitcher(
                isCustom = kind == BuilderKind.CUSTOM,
                onSelectCustom = { selectKind(BuilderKind.CUSTOM) },
                onSelectForge = { selectKind(BuilderKind.WEAPON) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (kind == BuilderKind.CUSTOM) {
            CustomScratchBuilderContent(
                onPreviewCostChange = onPreviewCostChange,
                onDismiss = onDismiss,
                onAdd = onAdd,
            )
        } else {
            StructuredBuilderContent(
                mode = mode,
                availableKinds = forgeBuilderKinds,
                kind = kind,
                draft = draft,
                onSelectKind = selectKind,
                onDraftChange = updateDraft,
                onPreviewCostChange = onPreviewCostChange,
                onDismiss = onDismiss,
                onAdd = onAdd,
            )
        }
    }
}

@Composable
private fun BuilderModeSwitcher(
    isCustom: Boolean,
    onSelectCustom: () -> Unit,
    onSelectForge: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SdoFilterChip(
            label = "Personalizado (do zero)",
            selected = isCustom,
            onClick = onSelectCustom,
            modifier = Modifier.weight(1f),
        )
        SdoFilterChip(
            label = "Forja guiada",
            selected = !isCustom,
            onClick = { if (isCustom) onSelectForge() },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CustomScratchBuilderContent(
    onPreviewCostChange: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (InventoryItem) -> Unit,
) {
    SideEffect { onPreviewCostChange(null) }
    var spec by remember { mutableStateOf(CustomItemSpec()) }

    Column(Modifier.fillMaxSize()) {
        CustomItemEditorForm(
            spec = spec,
            isEditingExisting = false,
            onSpecChange = { spec = it },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        ModalBottomActions(
            secondaryLabel = "Cancelar",
            onSecondary = onDismiss,
            primaryLabel = if (spec.name.isNotBlank()) "Criar item" else "Informe o nome",
            primaryEnabled = spec.name.isNotBlank(),
            onPrimary = { onAdd(spec.toInventoryItem()) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BuilderKindSelector(
    kinds: List<BuilderKind>,
    selected: BuilderKind,
    onSelect: (BuilderKind) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        kinds.forEach { item ->
            SdoFilterChip(label = item.label, selected = selected == item, onClick = { onSelect(item) })
        }
    }
}

private fun ItemPart.formatPartStats(weapon: Boolean): List<String> = listOfNotNull(
    load.takeIf { it != 0 }?.let { if (it > 0) "CARGA +$it" else "CARGA $it" },
    durability.takeIf { it != 0 }?.let { "DUR $it" },
    "PG $pg / PL $pl".takeIf { !weapon && (pg != 0 || pl != 0) },
    agilityLimit?.let { "LA $it" },
    damageBonus.takeIf { it != 0 }?.let { "DANO +$it" },
    region.takeIf(String::isNotBlank),
)

@Composable
internal fun PartCardSummary(
    part: ItemPart,
    weapon: Boolean,
    showHeritageCost: Boolean,
) {
    val stats = part.formatPartStats(weapon)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(part.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            if (showHeritageCost) {
                SdoMetadataText(text = "${part.creationCost ?: "#"} PH", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            }
        }
        if (stats.isNotEmpty()) {
            SdoMetadataText(stats.joinToString(" // "), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        }
        if (part.traitIds.isNotEmpty()) {
            SdoMetadataText(
                text = "TRAÇOS // ${part.traitIds.joinToString { ItemCreationRules.traitName(it).uppercase() }}",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (part.effect.isNotBlank()) {
            Text(part.effect, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun SelectableModalCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { this.selected = selected }
            .sdoClickable(enabled = enabled, onClick = onClick),
        shape = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun ModalBottomActions(
    secondaryLabel: String,
    onSecondary: () -> Unit,
    primaryLabel: String?,
    primaryEnabled: Boolean,
    onPrimary: () -> Unit,
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SdoActionButton(label = secondaryLabel, onClick = onSecondary, modifier = Modifier.weight(1f), style = SdoActionStyle.SECONDARY)
            if (primaryLabel != null) {
                SdoActionButton(
                    label = primaryLabel,
                    onClick = onPrimary,
                    enabled = primaryEnabled,
                    modifier = Modifier.weight(1f),
                    style = SdoActionStyle.PRIMARY,
                )
            }
        }
    }
}

@Composable
internal fun EmptyBuilderCatalogState(onDismiss: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Catálogo de peças indisponível no momento. Feche e tente sincronizar novamente.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        SdoActionButton(label = "Fechar", onClick = onDismiss, modifier = Modifier.fillMaxWidth(), style = SdoActionStyle.SECONDARY)
    }
}

@PreviewLightDark
@Composable
private fun InventoryItemModalPreview() {
    SdoTheme {
        InventoryItemModal(
            mode = ItemModalMode.Sheet,
            tab = ItemModalTab.CATALOG,
            itemCatalog = emptyList(),
            ashCatalog = emptyList(),
            itemCreationDraft = null,
            onDraftChange = {},
            onDismiss = {},
            onAddCatalogItems = {},
            onAddItem = {},
            onAddAsh = { _, _ -> },
        )
    }
}
