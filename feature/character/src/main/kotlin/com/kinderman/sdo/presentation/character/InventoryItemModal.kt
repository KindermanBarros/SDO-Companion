package com.kinderman.sdo.presentation.character

import android.os.Bundle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.catalog.toMysticAbility
import com.kinderman.sdo.domain.model.CanonicalItemCategory
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.addCatalogInventoryItems
import com.kinderman.sdo.domain.model.addInventoryItem
import com.kinderman.sdo.domain.model.initialCreationCost
import com.kinderman.sdo.domain.model.resolvedItemCategory
import com.kinderman.sdo.domain.model.withAddedAsh
import com.kinderman.sdo.domain.catalog.ItemCreationRules
import com.kinderman.sdo.domain.catalog.enhancementInventoryItem
import com.kinderman.sdo.domain.catalog.toInventoryItem
import com.kinderman.sdo.domain.model.AshPurity
import com.kinderman.sdo.domain.model.BuiltItem
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ItemCreationDraft
import com.kinderman.sdo.domain.model.ItemEffect
import com.kinderman.sdo.domain.model.ItemEffectCondition
import com.kinderman.sdo.domain.model.ItemEffectType
import com.kinderman.sdo.domain.model.ItemPart
import com.kinderman.sdo.domain.model.ItemQuality
import com.kinderman.sdo.domain.model.handsRequired
import com.kinderman.sdo.domain.model.heritageCostPerDose
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoActionButton
import com.kinderman.sdo.ui.SdoActionStyle
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoCompactFilterBar
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SdoTheme
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.kinderman.sdo.ui.sdoClickable
import kotlin.math.ceil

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
    ENHANCEMENTS(R.string.inventory_add_enhancement),
    ASH(R.string.inventory_add_ash),
}

private enum class CatalogSort(val labelRes: Int) {
    NAME(R.string.inventory_sort_name),
    COST_ASC(R.string.inventory_sort_cost_asc),
    COST_DESC(R.string.inventory_sort_cost_desc),
    LOAD_ASC(R.string.inventory_sort_load),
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
    ItemModalTab.entries.forEach { tab ->
        if (tab != ItemModalTab.ASH || ashCatalog.isNotEmpty()) {
            SdoActionButton(
                label = stringResource(tab.labelRes),
                onClick = { activeTab = tab },
                enabled = enabled && (tab != ItemModalTab.CATALOG || itemCatalog.isNotEmpty()),
                modifier = Modifier.fillMaxWidth().testTag("inventory_open_" + tab.name.lowercase()),
                style = SdoActionStyle.SECONDARY,
            )
        }
    }
    val tab = activeTab ?: return
    InventoryItemModal(
        mode = mode,
        tab = tab,
        itemCatalog = itemCatalog,
        ashCatalog = ashCatalog,
        regionOptions = character.bodyRegions.map { it.name },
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
    regionOptions: List<String>,
    itemCreationDraft: ItemCreationDraft?,
    onDraftChange: (ItemCreationDraft) -> Unit,
    onDismiss: () -> Unit,
    onAddCatalogItems: (List<InventoryItem>) -> Unit,
    onAddItem: (InventoryItem) -> Unit,
    onAddAsh: (entry: CatalogEntry, doses: Int) -> Unit,
) {
    var previewCost by remember(tab) { mutableStateOf<Int?>(null) }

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
                ModalHeader(
                    mode = mode,
                    previewCost = previewCost,
                    tab = tab,
                    onDismiss = onDismiss,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (tab) {
                        ItemModalTab.CATALOG -> CatalogTabContent(
                            mode = mode,
                            entries = itemCatalog,
                            onPreviewCostChange = { previewCost = it },
                            onDismiss = onDismiss,
                            onSelect = onAddCatalogItems,
                        )
                        ItemModalTab.BUILDER -> BuilderTabContent(
                            mode = mode,
                            regionOptions = regionOptions,
                            itemCreationDraft = itemCreationDraft,
                            onDraftChange = onDraftChange,
                            onPreviewCostChange = { previewCost = it },
                            onDismiss = onDismiss,
                            onAdd = onAddItem,
                        )
                        ItemModalTab.ENHANCEMENTS -> EnhancementsTabContent(
                            mode = mode,
                            onPreviewCostChange = { previewCost = it },
                            onDismiss = onDismiss,
                            onAdd = onAddItem,
                        )
                        ItemModalTab.ASH -> AshTabContent(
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
            SdoTextButton(onClick = onDismiss) { Text(stringResource(R.string.inventory_close)) }
        }
        mode.remainingHeritageOrNull?.let { remaining ->
            val spent = (ItemCreationRules.HERITAGE_BUDGET - remaining).coerceAtLeast(0)
            val preview = previewCost ?: 0
            val afterPreview = remaining - preview
            val overBudget = previewCost != null && afterPreview < 0
            val budgetText = if (previewCost != null) {
                stringResource(
                    R.string.inventory_heritage_preview,
                    spent,
                    preview,
                    ItemCreationRules.HERITAGE_BUDGET,
                    afterPreview,
                )
            } else {
                stringResource(
                    R.string.inventory_heritage_remaining,
                    spent,
                    ItemCreationRules.HERITAGE_BUDGET,
                    remaining,
                )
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

private data class CatalogIndex(
    val itemEntries: List<CatalogEntry>,
    val resolvedCategories: Map<String, com.kinderman.sdo.domain.model.ResolvedItemCategory>,
    val categories: Map<String, String>,
    val costs: Map<String, Int>,
    val defaultSort: CatalogSort,
    val sortOptions: List<CatalogSort>,
)

private fun buildCatalogIndex(entries: List<CatalogEntry>, isCreation: Boolean): CatalogIndex {
    val itemEntries = entries
        .filter { !isCreation || it.creationCost.toIntOrNull() != null }
        .distinctBy(CatalogEntry::id)
    val resolvedCategories = itemEntries.associate { it.id to it.resolvedItemCategory() }
    val categories = resolvedCategories.values.sortedBy { it.displayLabel }.associate { it.filterKey to it.displayLabel }
    val costs = if (isCreation) itemEntries.associate { it.id to it.toInventoryItem(true).initialCreationCost() } else emptyMap()
    val defaultSort = if (isCreation) CatalogSort.COST_ASC else CatalogSort.NAME
    val sortOptions = if (isCreation) {
        listOf(CatalogSort.COST_ASC, CatalogSort.COST_DESC, CatalogSort.NAME)
    } else {
        listOf(CatalogSort.NAME, CatalogSort.LOAD_ASC)
    }
    return CatalogIndex(itemEntries, resolvedCategories, categories, costs, defaultSort, sortOptions)
}

private data class CatalogSelectionSummary(
    val selectedEntries: List<CatalogEntry>,
    val previewCost: Int?,
    val overBudget: Boolean,
    val missingToolName: Boolean,
    val canConfirm: Boolean,
)

private fun summarizeCatalogSelection(
    index: CatalogIndex,
    selectedIds: List<String>,
    toolNames: Bundle,
    mode: ItemModalMode,
): CatalogSelectionSummary {
    val entriesById = index.itemEntries.associateBy(CatalogEntry::id)
    val selectedEntries = selectedIds.mapNotNull(entriesById::get)
    val selectedCost = selectedEntries.sumOf { index.costs[it.id] ?: 0 }
    val remainingHeritage = mode.remainingHeritageOrNull
    val overBudget = remainingHeritage != null && selectedCost > remainingHeritage
    val missingToolName = hasMissingToolName(selectedEntries, index.resolvedCategories, toolNames)
    val previewCost = selectedCost.takeIf { mode.isCreation && selectedEntries.isNotEmpty() }
    val canConfirm = selectedEntries.isNotEmpty() && !overBudget && !missingToolName
    return CatalogSelectionSummary(selectedEntries, previewCost, overBudget, missingToolName, canConfirm)
}

@Composable
private fun CatalogTabContent(
    mode: ItemModalMode,
    entries: List<CatalogEntry>,
    onPreviewCostChange: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onSelect: (List<InventoryItem>) -> Unit,
) {
    val index = remember(entries, mode.isCreation) { buildCatalogIndex(entries, mode.isCreation) }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var onlyAffordable by rememberSaveable { mutableStateOf(mode.isCreation) }
    var sort by rememberSaveable { mutableStateOf(index.defaultSort) }
    var selectedIds by rememberSaveable(stateSaver = listSaver(save = { it }, restore = { it })) {
        mutableStateOf(emptyList<String>())
    }
    var toolNames by rememberSaveable { mutableStateOf(Bundle()) }
    var reviewing by rememberSaveable { mutableStateOf(false) }

    val filtered = remember(index, query, category, onlyAffordable, mode.remainingHeritageOrNull, sort) {
        filterAndSortCatalogEntries(
            entries = index.itemEntries,
            resolvedCategories = index.resolvedCategories,
            categories = index.categories,
            costs = index.costs,
            query = query,
            category = category,
            onlyAffordable = onlyAffordable,
            remainingHeritage = mode.remainingHeritageOrNull,
            sort = sort,
        )
    }
    val summary = remember(index, selectedIds, toolNames, mode) {
        summarizeCatalogSelection(index, selectedIds, toolNames, mode)
    }
    SideEffect { onPreviewCostChange(summary.previewCost) }

    val selectionLabel = pluralStringResource(R.plurals.inventory_selected_count, summary.selectedEntries.size, summary.selectedEntries.size)
    val sortLabels = index.sortOptions.associateWith { stringResource(it.labelRes) }
    val catalogListState = rememberLazyListState()
    val reviewListState = rememberLazyListState()
    val toggleLabel = if (reviewing) stringResource(R.string.inventory_back_to_catalog) else selectionLabel
    val toggleEnabled = reviewing || summary.selectedEntries.isNotEmpty()
    val activeListState = if (reviewing) reviewListState else catalogListState
    val displayedEntries = if (reviewing) summary.selectedEntries else filtered
    val primaryLabel = catalogConfirmLabel(summary.overBudget, summary.missingToolName)

    Column(Modifier.fillMaxSize().testTag("inventory_catalog_picker")) {
        SdoTextButton(
            onClick = { reviewing = !reviewing },
            enabled = toggleEnabled,
            modifier = Modifier.fillMaxWidth().testTag("inventory_review_selection"),
        ) {
            Text(toggleLabel)
        }
        CatalogEntriesList(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            listState = activeListState,
            reviewing = reviewing,
            mode = mode,
            displayed = displayedEntries,
            resolvedCategories = index.resolvedCategories,
            selectedIds = selectedIds,
            costs = index.costs,
            toolNames = toolNames,
            query = query,
            category = category,
            categories = index.categories,
            onlyAffordable = onlyAffordable,
            sort = sort,
            defaultSort = index.defaultSort,
            sortOptions = index.sortOptions,
            sortLabels = sortLabels,
            onQueryChange = { query = it },
            onCategoryChange = { category = it },
            onToggleAffordable = { onlyAffordable = !onlyAffordable },
            onSortChange = { sort = it },
            onClearFilters = {
                query = ""
                category = ""
                onlyAffordable = false
                sort = index.defaultSort
            },
            onToggleEntry = { entryId, selected ->
                val updated = toggleCatalogSelection(selectedIds, toolNames, entryId, selected)
                selectedIds = updated.first
                toolNames = updated.second
            },
            onToolNameChange = { entryId, name ->
                toolNames = Bundle(toolNames).apply { putString(entryId, name) }
            },
        )
        ModalBottomActions(
            secondaryLabel = stringResource(R.string.inventory_cancel),
            onSecondary = onDismiss,
            primaryLabel = primaryLabel,
            primaryEnabled = summary.canConfirm,
            onPrimary = { onSelect(buildCatalogInventoryItems(summary.selectedEntries, toolNames, mode.isCreation)) },
        )
    }
}

private fun toggleCatalogSelection(
    selectedIds: List<String>,
    toolNames: Bundle,
    entryId: String,
    selected: Boolean,
): Pair<List<String>, Bundle> {
    val nextIds = if (selected) selectedIds - entryId else selectedIds + entryId
    val nextToolNames = if (selected) Bundle(toolNames).apply { remove(entryId) } else toolNames
    return nextIds to nextToolNames
}

@Composable
private fun catalogConfirmLabel(overBudget: Boolean, missingToolName: Boolean): String = when {
    overBudget -> stringResource(R.string.inventory_over_budget)
    missingToolName -> stringResource(R.string.inventory_missing_tool_name)
    else -> stringResource(R.string.inventory_confirm_selection)
}

@Composable
private fun CatalogEntriesList(
    listState: androidx.compose.foundation.lazy.LazyListState,
    reviewing: Boolean,
    mode: ItemModalMode,
    displayed: List<CatalogEntry>,
    resolvedCategories: Map<String, com.kinderman.sdo.domain.model.ResolvedItemCategory>,
    selectedIds: List<String>,
    costs: Map<String, Int>,
    toolNames: Bundle,
    query: String,
    category: String,
    categories: Map<String, String>,
    onlyAffordable: Boolean,
    sort: CatalogSort,
    defaultSort: CatalogSort,
    sortOptions: List<CatalogSort>,
    sortLabels: Map<CatalogSort, String>,
    onQueryChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onToggleAffordable: () -> Unit,
    onSortChange: (CatalogSort) -> Unit,
    onClearFilters: () -> Unit,
    onToggleEntry: (String, Boolean) -> Unit,
    onToolNameChange: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val emptyMessageRes = if (reviewing) R.string.inventory_selection_empty else R.string.inventory_no_results
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!reviewing) {
            item(key = "catalog-filters") {
                CatalogFiltersBar(
                    mode = mode,
                    query = query,
                    category = category,
                    categories = categories,
                    onlyAffordable = onlyAffordable,
                    sort = sort,
                    defaultSort = defaultSort,
                    sortOptions = sortOptions,
                    sortLabels = sortLabels,
                    onQueryChange = onQueryChange,
                    onCategoryChange = onCategoryChange,
                    onToggleAffordable = onToggleAffordable,
                    onSortChange = onSortChange,
                    onClear = onClearFilters,
                )
            }
        }
        if (displayed.isEmpty()) {
            item(key = "catalog-empty") {
                Text(stringResource(emptyMessageRes), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(displayed, key = { "catalog:" + it.id }) { entry ->
            val resolved = resolvedCategories.getValue(entry.id)
            val selected = entry.id in selectedIds
            CatalogEntryRow(
                entry = entry,
                displayLabel = resolved.displayLabel,
                isTool = resolved.canonical == CanonicalItemCategory.TOOL,
                selected = selected,
                numericCost = costs[entry.id],
                toolName = toolNames.getString(entry.id).orEmpty(),
                onToggle = { onToggleEntry(entry.id, selected) },
                onToolNameChange = { name -> onToolNameChange(entry.id, name) },
            )
        }
    }
}

private fun filterAndSortCatalogEntries(
    entries: List<CatalogEntry>,
    resolvedCategories: Map<String, com.kinderman.sdo.domain.model.ResolvedItemCategory>,
    categories: Map<String, String>,
    costs: Map<String, Int>,
    query: String,
    category: String,
    onlyAffordable: Boolean,
    remainingHeritage: Int?,
    sort: CatalogSort,
): List<CatalogEntry> {
    val needle = query.trim()
    val matched = entries.filter { entry ->
        val resolved = resolvedCategories.getValue(entry.id)
        val matchesCategory = category !in categories || resolved.filterKey == category
        val matchesBudget = !onlyAffordable || remainingHeritage == null || costs.getValue(entry.id) <= remainingHeritage
        val matchesQuery = entry.searchableText().contains(needle, true) || resolved.displayLabel.contains(needle, true)
        matchesCategory && matchesBudget && matchesQuery
    }
    return when (sort) {
        CatalogSort.NAME -> matched.sortedBy { it.name.lowercase() }
        CatalogSort.COST_ASC -> matched.sortedWith(
            compareBy<CatalogEntry> { costs.getValue(it.id) }.thenBy { it.name.lowercase() },
        )
        CatalogSort.COST_DESC -> matched.sortedWith(
            compareByDescending<CatalogEntry> { costs.getValue(it.id) }.thenBy { it.name.lowercase() },
        )
        CatalogSort.LOAD_ASC -> matched.sortedWith(
            compareBy(CatalogEntry::load, { it.name.lowercase() }),
        )
    }
}

private fun hasMissingToolName(
    selectedEntries: List<CatalogEntry>,
    resolvedCategories: Map<String, com.kinderman.sdo.domain.model.ResolvedItemCategory>,
    toolNames: Bundle,
): Boolean = selectedEntries.any {
    resolvedCategories.getValue(it.id).canonical == CanonicalItemCategory.TOOL &&
        toolNames.getString(it.id).isNullOrBlank()
}

private fun buildCatalogInventoryItems(
    selectedEntries: List<CatalogEntry>,
    toolNames: Bundle,
    initialCreation: Boolean,
): List<InventoryItem> = selectedEntries.map { entry ->
    val item = entry.toInventoryItem(initialCreation = initialCreation)
    val toolName = toolNames.getString(entry.id)?.trim()
    if (toolName.isNullOrEmpty()) item else item.copy(name = entry.name + " — " + toolName)
}

@Composable
private fun CatalogFiltersBar(
    mode: ItemModalMode,
    query: String,
    category: String,
    categories: Map<String, String>,
    onlyAffordable: Boolean,
    sort: CatalogSort,
    defaultSort: CatalogSort,
    sortOptions: List<CatalogSort>,
    sortLabels: Map<CatalogSort, String>,
    onQueryChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onToggleAffordable: () -> Unit,
    onSortChange: (CatalogSort) -> Unit,
    onClear: () -> Unit,
) {
    val affordableLabel = stringResource(R.string.inventory_affordable)
    SdoCompactFilterBar(
        activeFilters = listOfNotNull(
            query.trim().takeIf(String::isNotEmpty),
            categories[category],
            affordableLabel.takeIf { onlyAffordable },
            sortLabels.getValue(sort).takeIf { sort != defaultSort },
        ),
        onClear = onClear,
        modifier = Modifier.testTag("inventory_catalog_filters"),
    ) {
        HudTextField(stringResource(R.string.inventory_catalog_search), query, onValue = onQueryChange)
        InventoryCategoryFilter(categories, category, onSelect = onCategoryChange)
        ChoiceField(
            stringResource(R.string.inventory_sort),
            sort,
            sortOptions,
            true,
            modifier = Modifier.testTag("inventory_catalog_sort"),
            display = sortLabels::getValue,
            onValue = onSortChange,
        )
        if (mode.isCreation) {
            SdoFilterChip(
                label = affordableLabel,
                selected = onlyAffordable,
                onClick = onToggleAffordable,
            )
        }
    }
}

@Composable
private fun CatalogEntryRow(
    entry: CatalogEntry,
    displayLabel: String,
    isTool: Boolean,
    selected: Boolean,
    numericCost: Int?,
    toolName: String,
    onToggle: () -> Unit,
    onToolNameChange: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SelectableModalCard(
            selected = selected,
            onClick = onToggle,
            modifier = Modifier.testTag("inventory_catalog_entry_" + entry.id),
        ) {
            Text(entry.name, style = MaterialTheme.typography.titleSmall)
            if (selected) Text(stringResource(R.string.inventory_entry_selected), style = MaterialTheme.typography.labelSmall)
            val loadLabel = stringResource(R.string.inventory_load, entry.load)
            val costLabel = numericCost?.let { stringResource(R.string.inventory_heritage_cost, it) }
            SdoMetadataText(
                listOfNotNull(
                    displayLabel,
                    loadLabel,
                    costLabel,
                    entry.durability.takeIf(String::isNotBlank)
                        ?.let { stringResource(R.string.inventory_durability, it) },
                    entry.region.takeIf(String::isNotBlank),
                ).joinToString(" // "),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelSmall,
            )
            if (entry.summary.isNotBlank()) {
                Text(entry.summary, style = MaterialTheme.typography.bodySmall)
            }
            if (selected && entry.mechanicalEffect.isNotBlank() && entry.mechanicalEffect != entry.summary) {
                Text(entry.mechanicalEffect, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (selected && isTool) {
            HudTextField(
                stringResource(R.string.inventory_tool_name),
                toolName,
                onValue = onToolNameChange,
            )
        }
    }
}

@Composable
internal fun InventoryCategoryFilter(
    categories: Map<String, String>,
    selectedKey: String,
    onSelect: (String) -> Unit,
) {
    if (categories.isEmpty()) return
    val allCategories = stringResource(R.string.inventory_all_categories)
    ChoiceField(
        stringResource(R.string.inventory_category),
        selectedKey.takeIf(categories::containsKey).orEmpty(),
        listOf("") + categories.keys,
        true,
        modifier = Modifier.testTag("inventory_category_filter"),
        display = { categories[it] ?: allCategories },
        onValue = onSelect,
    )
}

private enum class BuilderKind(val label: String, val draftCategory: String) {
    WEAPON("Arma", "Arma"),
    ARMOR("Armadura", "Armadura"),
    ACCESSORY("Acessório", "Acessório"),
    FREE_ITEM("Item livre", "Item"),
    NARRATIVE("Narrativo", "Narrativo"),
}

private enum class BuilderStep(val label: String) {
    BASE("Base"),
    MATERIAL("Material"),
    QUALITY("Qualidade"),
    MODIFICATIONS("Modificações"),
    ENHANCEMENTS("Aprimoramentos"),
    REVIEW("Revisão"),
}

@Composable
private fun BuilderTabContent(
    mode: ItemModalMode,
    regionOptions: List<String>,
    itemCreationDraft: ItemCreationDraft?,
    onDraftChange: (ItemCreationDraft) -> Unit,
    onPreviewCostChange: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (InventoryItem) -> Unit,
) {
    val initialCreation = mode.isCreation
    val availableKinds = remember(initialCreation) {
        if (initialCreation) {
            listOf(BuilderKind.WEAPON, BuilderKind.ARMOR, BuilderKind.ACCESSORY)
        } else {
            BuilderKind.entries
        }
    }
    var draft by remember { mutableStateOf(itemCreationDraft ?: ItemCreationDraft()) }
    val kind = availableKinds.firstOrNull { it.draftCategory == draft.category } ?: BuilderKind.WEAPON

    fun updateDraft(next: ItemCreationDraft) {
        draft = next
        onDraftChange(next)
    }

    fun selectKind(selected: BuilderKind) {
        if (selected == kind) return
        updateDraft(
            draft.copy(
                category = selected.draftCategory,
                step = 1,
                baseId = "",
                materialId = "",
                secondaryMaterialId = "",
                modificationIds = emptyList(),
                enhancementIds = emptyList(),
            ),
        )
    }

    Column(Modifier.fillMaxSize()) {
        when (kind) {
            BuilderKind.NARRATIVE -> NarrativeBuilderContent(
                availableKinds = availableKinds,
                kind = kind,
                draft = draft,
                onSelectKind = ::selectKind,
                onDraftChange = ::updateDraft,
                onPreviewCostChange = onPreviewCostChange,
                onDismiss = onDismiss,
                onAdd = onAdd,
            )
            BuilderKind.FREE_ITEM -> FreeItemBuilderContent(
                availableKinds = availableKinds,
                kind = kind,
                draft = draft,
                regionOptions = regionOptions,
                onSelectKind = ::selectKind,
                onDraftChange = ::updateDraft,
                onPreviewCostChange = onPreviewCostChange,
                onDismiss = onDismiss,
                onAdd = onAdd,
            )
            else -> StructuredBuilderContent(
                mode = mode,
                availableKinds = availableKinds,
                kind = kind,
                draft = draft,
                onSelectKind = ::selectKind,
                onDraftChange = ::updateDraft,
                onPreviewCostChange = onPreviewCostChange,
                onDismiss = onDismiss,
                onAdd = onAdd,
            )
        }
    }
}

@Composable
private fun NarrativeBuilderContent(
    availableKinds: List<BuilderKind>,
    kind: BuilderKind,
    draft: ItemCreationDraft,
    onSelectKind: (BuilderKind) -> Unit,
    onDraftChange: (ItemCreationDraft) -> Unit,
    onPreviewCostChange: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (InventoryItem) -> Unit,
) {
    SideEffect { onPreviewCostChange(null) }
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BuilderKindSelector(availableKinds, kind, onSelectKind)
            Text(
                text = "Crie um objeto narrativo sem valores mecânicos fixos. Você poderá editá-lo depois no inventário.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            HudTextField("Nome do item", draft.commonName) { onDraftChange(draft.copy(commonName = it)) }
            HudTextField("Descrição ou uso narrativo (opcional)", draft.commonEffect, multiline = true) {
                onDraftChange(draft.copy(commonEffect = it))
            }
        }
        ModalBottomActions(
            secondaryLabel = "Cancelar",
            onSecondary = onDismiss,
            primaryLabel = "Adicionar narrativo",
            primaryEnabled = true,
            onPrimary = {
                onAdd(
                    InventoryItem(
                        name = draft.commonName.trim().ifBlank { "Item narrativo" },
                        category = "Item",
                        effect = draft.commonEffect.trim(),
                        quantity = 1,
                    ),
                )
            },
        )
    }
}

@Composable
private fun FreeItemBuilderContent(
    availableKinds: List<BuilderKind>,
    kind: BuilderKind,
    draft: ItemCreationDraft,
    regionOptions: List<String>,
    onSelectKind: (BuilderKind) -> Unit,
    onDraftChange: (ItemCreationDraft) -> Unit,
    onPreviewCostChange: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (InventoryItem) -> Unit,
) {
    SideEffect { onPreviewCostChange(null) }
    val freeCategories = remember {
        listOf("Item", "Arma", "Armadura", "Acessório", "Escudo", "Consumível", "Munição", "Ferramenta", "Recipiente de Carga")
    }
    val qualityOptions = remember { ItemCreationRules.qualitiesFor(initialCreation = false) }
    val quality = draft.quality.takeIf { it in qualityOptions } ?: ItemQuality.COMMON
    val regions = remember(regionOptions) { listOf("Nenhuma") + regionOptions.distinct() }

    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BuilderKindSelector(availableKinds, kind, onSelectKind)
            HudTextField("Nome do item (obrigatório)", draft.commonName) { onDraftChange(draft.copy(commonName = it)) }
            FreeItemChipRow(
                label = "CATEGORIA",
                options = freeCategories,
                isSelected = { draft.commonCategory.equals(it, ignoreCase = true) },
                onSelect = { onDraftChange(draft.copy(commonCategory = it)) },
            )
            FreeItemChipRow(
                label = "QUALIDADE",
                options = qualityOptions.map(ItemQuality::label),
                isSelected = { quality.label == it },
                onSelect = { label ->
                    qualityOptions.firstOrNull { it.label == label }?.let { onDraftChange(draft.copy(quality = it)) }
                },
            )
            TwoFields(
                { IntegerField("Quantidade", draft.commonQuantity, true, it) { value -> onDraftChange(draft.copy(commonQuantity = value.coerceAtLeast(1))) } },
                { IntegerField("Carga total", draft.commonLoad, true, it) { value -> onDraftChange(draft.copy(commonLoad = value.coerceAtLeast(0))) } },
            )
            FreeItemChipRow(
                label = "REGIÃO CORPORAL",
                options = regions,
                isSelected = { (draft.commonRegion.ifBlank { "Nenhuma" }).equals(it, ignoreCase = true) },
                onSelect = { region ->
                    onDraftChange(draft.copy(commonRegion = if (region == "Nenhuma") "" else region))
                },
            )
            TwoFields(
                { IntegerField("Durabilidade", draft.commonDurability.coerceAtLeast(1), true, it) { value -> onDraftChange(draft.copy(commonDurability = value.coerceAtLeast(1))) } },
                { IntegerField("Alcance", draft.commonRange, true, it) { value -> onDraftChange(draft.copy(commonRange = value.coerceAtLeast(0))) } },
            )
            TwoFields(
                { IntegerField("PG", draft.commonPg, true, it) { value -> onDraftChange(draft.copy(commonPg = value)) } },
                { IntegerField("PL", draft.commonPl, true, it) { value -> onDraftChange(draft.copy(commonPl = value)) } },
            )
            TwoFields(
                { IntegerField("Ataque", draft.commonAttack, true, it) { value -> onDraftChange(draft.copy(commonAttack = value)) } },
                { IntegerField("Dano", draft.commonDamage, true, it) { value -> onDraftChange(draft.copy(commonDamage = value)) } },
            )
            HudTextField("Descrição ou efeito", draft.commonEffect, multiline = true) { onDraftChange(draft.copy(commonEffect = it)) }
        }
        ModalBottomActions(
            secondaryLabel = "Cancelar",
            onSecondary = onDismiss,
            primaryLabel = if (draft.commonName.isNotBlank()) "Criar item" else "Informe o nome",
            primaryEnabled = draft.commonName.isNotBlank(),
            onPrimary = { onAdd(buildFreeInventoryItem(draft, quality)) },
        )
    }
}

@Composable
private fun FreeItemChipRow(
    label: String,
    options: List<String>,
    isSelected: (String) -> Boolean,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SdoMetadataText(label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { option ->
                SdoFilterChip(
                    label = option,
                    selected = isSelected(option),
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}

private fun buildFreeInventoryItem(draft: ItemCreationDraft, quality: ItemQuality): InventoryItem {
    val effects = buildList {
        if (draft.commonPg != 0) add(ItemEffect("custom:pg", ItemEffectType.PG, draft.commonPg, condition = ItemEffectCondition.EQUIPPED))
        if (draft.commonPl != 0) add(ItemEffect("custom:pl", ItemEffectType.PL, draft.commonPl, target = draft.commonRegion, condition = ItemEffectCondition.EQUIPPED))
        draft.commonAgilityLimit?.let { add(ItemEffect("custom:la", ItemEffectType.AGILITY_LIMIT, it, condition = ItemEffectCondition.EQUIPPED)) }
        if (draft.commonAttack != 0) add(ItemEffect("custom:attack", ItemEffectType.ATTACK, draft.commonAttack, condition = ItemEffectCondition.WIELDED))
        if (draft.commonDamage != 0) add(ItemEffect("custom:damage", ItemEffectType.PHYSICAL_DAMAGE, draft.commonDamage, condition = ItemEffectCondition.WIELDED))
    }
    return InventoryItem(
        name = draft.commonName.trim(),
        category = draft.commonCategory.ifBlank { "Item" },
        effect = draft.commonEffect.trim(),
        load = draft.commonLoad,
        quantity = draft.commonQuantity.coerceAtLeast(1),
        region = draft.commonRegion,
        durabilityCurrent = draft.commonDurability.coerceAtLeast(1),
        durabilityMax = draft.commonDurability.coerceAtLeast(1),
        pg = draft.commonPg,
        pl = draft.commonPl,
        agilityLimit = draft.commonAgilityLimit,
        quality = quality,
        mechanicalEffects = effects,
    )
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
private fun StructuredBuilderContent(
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
    val allowedByBudget = isBuiltItemAffordable(remainingHeritage, builtCost)
    val previewCost = builtCost.takeIf { initialCreation }
    SideEffect { onPreviewCostChange(previewCost) }
    val steps = BuilderStep.entries
    val currentStep = steps[stepIndex]
    val isLastStep = stepIndex >= steps.lastIndex
    val secondaryLabel = if (stepIndex > 0) "Voltar" else "Cancelar"
    val primaryLabel = structuredBuilderPrimaryLabel(isLastStep, allowedByBudget, initialCreation, builtCost)
    val primaryEnabled = !isLastStep || allowedByBudget

    Column(Modifier.fillMaxSize()) {
        StructuredBuilderStepHeader(
            availableKinds = availableKinds,
            kind = kind,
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
                .padding(horizontal = 16.dp, vertical = 6.dp),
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
            secondaryLabel = secondaryLabel,
            onSecondary = { handleBuilderSecondaryAction(stepIndex, draft, onDraftChange, onDismiss) },
            primaryLabel = primaryLabel,
            primaryEnabled = primaryEnabled,
            onPrimary = { handleBuilderPrimaryAction(isLastStep, stepIndex, draft, state, initialCreation, onDraftChange, onAdd) },
        )
    }
}

private fun isBuiltItemAffordable(remainingHeritage: Int?, builtCost: Int?): Boolean =
    remainingHeritage == null || (builtCost != null && builtCost <= remainingHeritage)

private fun handleBuilderSecondaryAction(
    stepIndex: Int,
    draft: ItemCreationDraft,
    onDraftChange: (ItemCreationDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    if (stepIndex > 0) onDraftChange(draft.copy(step = stepIndex)) else onDismiss()
}

private fun handleBuilderPrimaryAction(
    isLastStep: Boolean,
    stepIndex: Int,
    draft: ItemCreationDraft,
    state: StructuredBuilderState,
    initialCreation: Boolean,
    onDraftChange: (ItemCreationDraft) -> Unit,
    onAdd: (InventoryItem) -> Unit,
) {
    if (!isLastStep) {
        onDraftChange(draft.copy(step = stepIndex + 2))
    } else {
        onAdd(state.built.toInventoryItem(initialCreation = initialCreation))
    }
}

private fun structuredBuilderPrimaryLabel(
    isLastStep: Boolean,
    allowedByBudget: Boolean,
    initialCreation: Boolean,
    builtCost: Int?,
): String = when {
    !isLastStep -> "Continuar"
    !allowedByBudget -> "Saldo PH insuficiente"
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
            BuilderStep.BASE -> BuilderBaseStep(
                kind = kind,
                state = state,
                draft = draft,
                initialCreation = initialCreation,
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                onDraftChange = onDraftChange,
            )
            BuilderStep.MATERIAL -> BuilderMaterialStep(
                state = state,
                draft = draft,
                initialCreation = initialCreation,
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                onDraftChange = onDraftChange,
            )
            BuilderStep.QUALITY -> BuilderQualityStep(
                state = state,
                draft = draft,
                initialCreation = initialCreation,
                onDraftChange = onDraftChange,
            )
            BuilderStep.MODIFICATIONS -> BuilderModificationsStep(
                state = state,
                draft = draft,
                initialCreation = initialCreation,
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                onDraftChange = onDraftChange,
            )
            BuilderStep.ENHANCEMENTS -> BuilderEnhancementsStep(
                state = state,
                draft = draft,
                initialCreation = initialCreation,
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                onDraftChange = onDraftChange,
            )
            BuilderStep.REVIEW -> BuilderReviewStep(
                kind = kind,
                state = state,
                initialCreation = initialCreation,
                allowedByBudget = allowedByBudget,
            )
        }
    }
}

@Composable
private fun StructuredBuilderStepHeader(
    availableKinds: List<BuilderKind>,
    kind: BuilderKind,
    steps: List<BuilderStep>,
    currentStep: BuilderStep,
    onSelectKind: (BuilderKind) -> Unit,
    onSelectStep: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BuilderKindSelector(availableKinds, kind, onSelectKind)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            steps.forEachIndexed { idx, step ->
                SdoFilterChip(
                    label = "${idx + 1}. ${step.label}",
                    selected = currentStep == step,
                    onClick = { onSelectStep(idx) },
                )
            }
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
        searchQuery.isBlank() ||
            listOf(part.name, part.effect, part.region).any { it.contains(searchQuery, true) }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HudTextField("Nome personalizado (opcional)", draft.customName) {
            onDraftChange(draft.copy(customName = it))
        }
        HudTextField("Filtrar tipo de ${kind.label.lowercase()}", searchQuery, onValue = onSearchQueryChange)
        filteredBases.forEach { part ->
            SelectableModalCard(
                selected = state.base.id == part.id,
                onClick = {
                    val nextMaterialId = if (!state.weapon && part.id == "gibao") "organico" else draft.materialId
                    val nextMods = draft.modificationIds.filter { id ->
                        ItemCreationRules.compatibleModifications(part, state.weapon).any { it.id == id }
                    }
                    onDraftChange(
                        draft.copy(
                            baseId = part.id,
                            materialId = nextMaterialId,
                            modificationIds = nextMods,
                        ),
                    )
                },
            ) {
                PartCardSummary(part = part, weapon = state.weapon, showHeritageCost = initialCreation)
            }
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
        searchQuery.isBlank() ||
            part.name.contains(searchQuery, true) ||
            part.effect.contains(searchQuery, true)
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
            ) {
                PartCardSummary(part = part, weapon = state.weapon, showHeritageCost = initialCreation)
            }
        }
        if (state.hasAlloy) {
            SdoMetadataText("LIGA // SEGUNDO MATERIAL (OPCIONAL)", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            SelectableModalCard(
                selected = state.secondaryMaterial == null,
                onClick = { onDraftChange(draft.copy(secondaryMaterialId = "")) },
            ) {
                Text("Material puro (sem mistura)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            }
            state.materialPool.filter { it.id != state.material.id }.forEach { part ->
                SelectableModalCard(
                    selected = state.secondaryMaterial?.id == part.id,
                    onClick = { onDraftChange(draft.copy(secondaryMaterialId = part.id)) },
                ) {
                    PartCardSummary(part = part, weapon = state.weapon, showHeritageCost = initialCreation)
                }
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
                    text = ItemCreationRules.qualityEffect(opt, armor = !state.weapon)
                        ?: "Funcionamento padrão, sem bônus adicionais.",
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
        searchQuery.isBlank() ||
            listOf(mod.name, mod.group, mod.effect).any { it.contains(searchQuery, true) }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HudTextField("Filtrar modificação por nome, grupo ou efeito", searchQuery, onValue = onSearchQueryChange)
        if (filteredMods.isEmpty()) {
            Text(
                text = "Nenhuma modificação compatível encontrada.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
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
                searchQuery.isBlank() ||
                    enh.name.contains(searchQuery, true) ||
                    enh.effect.contains(searchQuery, true)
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
    SelectableModalCard(
        selected = checked,
        onClick = onClick,
        enabled = canToggle,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
    val budgetErrorText = if (builtCost == null) {
        "Itens # não podem ser criados com PH."
    } else {
        "Custo acima dos Pontos de Herança restantes."
    }

    SdoInsetCard(contentPadding = 14.dp, verticalSpacing = 6.dp) {
        SdoCardTitle(built.name, style = MaterialTheme.typography.titleLarge)
        SdoMetadataText(
            text = "${kind.label} // ${mixedMaterial.name} // ${state.quality.label}",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelMedium,
        )
        SdoMetadataText(
            text = formatBuiltStats(built, state.weapon),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodySmall,
        )
        if (initialCreation) {
            SdoMetadataText(text = "CUSTO TOTAL // ${builtCost ?: "#"} PH", color = costColor, style = MaterialTheme.typography.titleMedium)
        }
        BuilderReviewComponentsSummary(state)
        if (effects.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            effects.forEach { effect ->
                Text("• $effect", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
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
        lines.forEach { line ->
            SdoMetadataText(line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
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
    mixedMaterial.traitIds.mapTo(this) { traitId ->
        "${ItemCreationRules.traitName(traitId)}: ${ItemCreationRules.traitDescription(traitId)}"
    }
    ItemCreationRules.qualityEffect(state.quality, armor = !state.weapon)?.let(::add)
    state.modifications.mapTo(this) { "${it.name}: ${it.effect}" }
    state.gems.mapTo(this) { "${it.name}: ${it.effect}" }
    state.technologies.mapTo(this) { "${it.name}: ${it.effect}" }
}.filter(String::isNotBlank).distinct()

@Composable
private fun EnhancementsTabContent(
    mode: ItemModalMode,
    onPreviewCostChange: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (InventoryItem) -> Unit,
) {
    var showTechnology by rememberSaveable { mutableStateOf(false) }
    val options = remember(showTechnology, mode.isCreation) {
        ItemCreationRules.enhancementCreationOptions(technology = if (mode.isCreation) false else showTechnology)
    }
    SideEffect { onPreviewCostChange(null) }

    Column(Modifier.fillMaxSize()) {
        if (mode.isCreation) {
            CreationEnhancementsContent(
                options = options,
                remainingHeritage = mode.remainingHeritageOrNull,
                onDismiss = onDismiss,
                onAdd = onAdd,
            )
        } else {
            SheetEnhancementsContent(
                options = options,
                showTechnology = showTechnology,
                onShowTechnologyChange = { showTechnology = it },
                onDismiss = onDismiss,
                onAdd = onAdd,
            )
        }
    }
}

@Composable
private fun CreationEnhancementsContent(
    options: List<ItemPart>,
    remainingHeritage: Int?,
    onDismiss: () -> Unit,
    onAdd: (InventoryItem) -> Unit,
) {
    val categories = remember(options) {
        options.map { ItemCreationRules.enhancementCategory(it.id) }.distinct().sorted()
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "gem-info") {
                Text(
                    text = "Na criação inicial, escolha a categoria para sortear uma gema dentro do seu saldo de PH. Opções ancestrais não participam da criação.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            itemsIndexed(categories, key = { _, cat -> cat }) { _, category ->
                val eligible = options.filter {
                    ItemCreationRules.enhancementCategory(it.id) == category &&
                        (it.creationCost ?: Int.MAX_VALUE) <= (remainingHeritage ?: Int.MAX_VALUE)
                }
                val minCost = eligible.mapNotNull(ItemPart::creationCost).minOrNull()
                SdoInsetCard(contentPadding = 12.dp, verticalSpacing = 6.dp) {
                    Text(category, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    SdoMetadataText(
                        text = if (eligible.isNotEmpty()) "${eligible.size} OPÇÕES COMPATÍVEIS // A PARTIR DE ${minCost ?: 1} PH" else "SEM OPÇÕES DENTRO DO SALDO",
                        color = if (eligible.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    SdoActionButton(
                        label = "Sortear gema",
                        onClick = { onAdd(enhancementInventoryItem(eligible.random().id, initialCreation = true)) },
                        enabled = eligible.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        style = SdoActionStyle.PRIMARY,
                    )
                }
            }
        }
        ModalBottomActions(
            secondaryLabel = "Fechar",
            onSecondary = onDismiss,
            primaryLabel = null,
            primaryEnabled = false,
            onPrimary = {},
        )
    }
}

@Composable
private fun SheetEnhancementsContent(
    options: List<ItemPart>,
    showTechnology: Boolean,
    onShowTechnologyChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (InventoryItem) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val filtered = remember(options, query) { filterEnhancementOptions(options, query) }
    val selected = options.firstOrNull { it.id == selectedId }
    val itemKindLabel = if (showTechnology) "tecnologia" else "gema"
    val primaryLabel = if (selected != null) "Adicionar $itemKindLabel" else "Selecione um item"

    Column(Modifier.fillMaxSize()) {
        SheetEnhancementsHeader(
            showTechnology = showTechnology,
            query = query,
            resultCount = filtered.size,
            onSelectTechnology = { tech ->
                onShowTechnologyChange(tech)
                selectedId = null
            },
            onQueryChange = { query = it },
        )
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(filtered, key = { index, enh -> "${enh.id}:$index" }) { _, enh ->
                SheetEnhancementCard(
                    enhancement = enh,
                    selected = selectedId == enh.id,
                    onClick = { selectedId = if (selectedId == enh.id) null else enh.id },
                )
            }
        }
        ModalBottomActions(
            secondaryLabel = "Cancelar",
            onSecondary = onDismiss,
            primaryLabel = primaryLabel,
            primaryEnabled = selected != null,
            onPrimary = { selected?.let { onAdd(enhancementInventoryItem(it.id)) } },
        )
    }
}

private fun filterEnhancementOptions(options: List<ItemPart>, query: String): List<ItemPart> {
    val needle = query.trim()
    return options.filter { enh ->
        needle.isEmpty() ||
            listOf(enh.name, enh.effect, ItemCreationRules.enhancementCategory(enh.id)).any { it.contains(needle, true) }
    }
}

@Composable
private fun SheetEnhancementsHeader(
    showTechnology: Boolean,
    query: String,
    resultCount: Int,
    onSelectTechnology: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SdoFilterChip(label = "Gemas", selected = !showTechnology, onClick = { onSelectTechnology(false) })
            SdoFilterChip(label = "Tecnologias", selected = showTechnology, onClick = { onSelectTechnology(true) })
        }
        HudTextField("Buscar aprimoramento", query, onValue = onQueryChange)
        SdoMetadataText("RESULTADOS // $resultCount", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SheetEnhancementCard(
    enhancement: ItemPart,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val subtitle = "${ItemCreationRules.enhancementRarity(enhancement.id)} // ${ItemCreationRules.enhancementCategory(enhancement.id)}"
    SelectableModalCard(selected = selected, onClick = onClick) {
        Text(enhancement.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        SdoMetadataText(text = subtitle, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        if (enhancement.effect.isNotBlank()) {
            Text(enhancement.effect, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AshTabContent(
    mode: ItemModalMode,
    entries: List<CatalogEntry>,
    onPreviewCostChange: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (CatalogEntry, Int) -> Unit,
) {
    val remainingHeritage = mode.remainingHeritageOrNull
    var query by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf("Todas") }
    var selectedAshName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf("") }
    var doses by rememberSaveable { mutableIntStateOf(1) }

    val grouped = remember(entries) { entries.groupBy(CatalogEntry::name).toSortedMap() }
    val selectedVariants = remember(selectedAshName, grouped) {
        selectedAshName?.let(grouped::get).orEmpty().sortedBy { entry ->
            AshPurity.entries.indexOf(entry.catalogAshPurity ?: AshPurity.RAW)
        }
    }
    val selected = selectedVariants.firstOrNull { it.id == selectedId }
    val purity = selected?.catalogAshPurity ?: AshPurity.RAW
    val previewCost = if (selected != null) doses.coerceAtLeast(1) * purity.heritageCostPerDose else null
    SideEffect { onPreviewCostChange(if (remainingHeritage != null) previewCost else null) }

    Column(Modifier.fillMaxSize()) {
        if (selectedAshName == null) {
            AshCatalogListContent(
                entries = entries,
                grouped = grouped,
                query = query,
                source = source,
                onQueryChange = { query = it },
                onSourceChange = { source = it },
                onSelectGroup = { name, variants ->
                    selectedAshName = name
                    selectedId = variants.firstOrNull { it.catalogAshPurity == AshPurity.RAW }?.id
                        ?: variants.firstOrNull()?.id.orEmpty()
                    doses = 1
                },
                onDismiss = onDismiss,
            )
        } else {
            AshVariantDetailContent(
                ashName = selectedAshName.orEmpty(),
                variants = selectedVariants,
                selected = selected,
                selectedId = selectedId,
                purity = purity,
                doses = doses,
                remainingHeritage = remainingHeritage,
                previewCost = previewCost,
                onSelectVariant = { selectedId = it },
                onDosesChange = { doses = it },
                onBack = {
                    selectedAshName = null
                    selectedId = ""
                },
                onAdd = onAdd,
            )
        }
    }
}

@Composable
private fun AshCatalogListContent(
    entries: List<CatalogEntry>,
    grouped: Map<String, List<CatalogEntry>>,
    query: String,
    source: String,
    onQueryChange: (String) -> Unit,
    onSourceChange: (String) -> Unit,
    onSelectGroup: (String, List<CatalogEntry>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sources = remember(entries) {
        listOf("Todas") + entries.mapNotNull { it.catalogAshSource?.label }.distinct().sorted()
    }
    val filteredGroups = remember(grouped, source, query) {
        grouped.filterValues { variants ->
            (source == "Todas" || variants.any { it.catalogAshSource?.label == source }) &&
                (query.isBlank() || variants.any { it.searchableText().contains(query, ignoreCase = true) })
        }.entries.toList()
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HudTextField("Buscar por nome, fonte ou efeito", query, onValue = onQueryChange)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                sources.forEach { src ->
                    SdoFilterChip(
                        label = src,
                        selected = source == src,
                        onClick = { onSourceChange(src) },
                    )
                }
            }
            SdoMetadataText("CINZAS // ${filteredGroups.size}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(filteredGroups, key = { index, (name, _) -> "$name:$index" }) { _, (name, variants) ->
                SelectableModalCard(
                    selected = false,
                    onClick = { onSelectGroup(name, variants) },
                ) {
                    Text(name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    SdoMetadataText(
                        text = "${variants.firstOrNull()?.catalogAshSource?.label ?: "Fonte desconhecida"} // ${variants.size} PUREZAS",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        ModalBottomActions(
            secondaryLabel = "Fechar",
            onSecondary = onDismiss,
            primaryLabel = null,
            primaryEnabled = false,
            onPrimary = {},
        )
    }
}

@Composable
private fun AshVariantDetailContent(
    ashName: String,
    variants: List<CatalogEntry>,
    selected: CatalogEntry?,
    selectedId: String,
    purity: AshPurity,
    doses: Int,
    remainingHeritage: Int?,
    previewCost: Int?,
    onSelectVariant: (String) -> Unit,
    onDosesChange: (Int) -> Unit,
    onBack: () -> Unit,
    onAdd: (CatalogEntry, Int) -> Unit,
) {
    val allowed = selected != null && (remainingHeritage == null || (previewCost != null && previewCost <= remainingHeritage))
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(ashName.uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            SdoMetadataText(
                text = variants.firstOrNull()?.catalogAshSource?.label ?: "Fonte desconhecida",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
            )
            variants.forEach { entry ->
                val entryPurity = entry.catalogAshPurity ?: AshPurity.RAW
                SelectableModalCard(
                    selected = entry.id == selectedId,
                    onClick = { onSelectVariant(entry.id) },
                ) {
                    Text(entryPurity.label.uppercase(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Text(entry.summary, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    SdoMetadataText(
                        text = buildString {
                            append("${entryPurity.dosesPerLoad} DOSE(S) POR CARGA")
                            if (remainingHeritage != null) append(" // ${entryPurity.heritageCostPerDose} PH POR DOSE")
                        },
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            IntegerField("Doses", doses, true) { onDosesChange(it.coerceAtLeast(1)) }
            selected?.let {
                SdoMetadataText(
                    text = "CARGA ${ceil(doses.toDouble() / purity.dosesPerLoad).toInt()} // ${purity.dosesPerLoad} DOSE(S) POR CARGA",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        ModalBottomActions(
            secondaryLabel = "Voltar à lista",
            onSecondary = onBack,
            primaryLabel = when {
                !allowed -> "Saldo PH insuficiente"
                remainingHeritage != null && previewCost != null -> "Adicionar • $previewCost PH"
                else -> "Adicionar cinzas"
            },
            primaryEnabled = allowed,
            onPrimary = { selected?.let { onAdd(it, doses.coerceAtLeast(1)) } },
        )
    }
}

@Composable
private fun BuilderKindSelector(
    kinds: List<BuilderKind>,
    selected: BuilderKind,
    onSelect: (BuilderKind) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        kinds.forEach { item ->
            SdoFilterChip(
                label = item.label,
                selected = selected == item,
                onClick = { onSelect(item) },
            )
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
private fun PartCardSummary(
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
                SdoMetadataText(
                    text = "${part.creationCost ?: "#"} PH",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                )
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
private fun SelectableModalCard(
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun ModalBottomActions(
    secondaryLabel: String,
    onSecondary: () -> Unit,
    primaryLabel: String?,
    primaryEnabled: Boolean,
    onPrimary: () -> Unit,
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SdoActionButton(
                label = secondaryLabel,
                onClick = onSecondary,
                modifier = Modifier.weight(1f),
                style = SdoActionStyle.SECONDARY,
            )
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
private fun EmptyBuilderCatalogState(onDismiss: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Catálogo de peças indisponível no momento. Feche e tente sincronizar novamente.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        SdoActionButton(
            label = "Fechar",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            style = SdoActionStyle.SECONDARY,
        )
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
            regionOptions = listOf("Mão Direita", "Tronco"),
            itemCreationDraft = null,
            onDraftChange = {},
            onDismiss = {},
            onAddCatalogItems = {},
            onAddItem = {},
            onAddAsh = { _, _ -> },
        )
    }
}
