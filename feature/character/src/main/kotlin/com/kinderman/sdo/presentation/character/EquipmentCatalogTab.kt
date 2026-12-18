package com.kinderman.sdo.presentation.character

import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.catalog.toInventoryItem
import com.kinderman.sdo.domain.model.CanonicalItemCategory
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ResolvedItemCategory
import com.kinderman.sdo.domain.model.initialCreationCost
import com.kinderman.sdo.domain.model.resolvedItemCategory
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoCompactFilterBar
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoTextButton

private enum class CatalogSort(val labelRes: Int) {
    NAME(R.string.inventory_sort_name),
    COST_ASC(R.string.inventory_sort_cost_asc),
    COST_DESC(R.string.inventory_sort_cost_desc),
    LOAD_ASC(R.string.inventory_sort_load),
}

private data class CatalogIndex(
    val itemEntries: List<CatalogEntry>,
    val resolvedCategories: Map<String, ResolvedItemCategory>,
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
    val categories = resolvedCategories.values.sortedBy(ResolvedItemCategory::displayLabel).associate { it.filterKey to it.displayLabel }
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
internal fun CatalogTabContent(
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
    listState: LazyListState,
    reviewing: Boolean,
    mode: ItemModalMode,
    displayed: List<CatalogEntry>,
    resolvedCategories: Map<String, ResolvedItemCategory>,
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
    resolvedCategories: Map<String, ResolvedItemCategory>,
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
        CatalogSort.COST_ASC -> matched.sortedWith(compareBy<CatalogEntry> { costs.getValue(it.id) }.thenBy { it.name.lowercase() })
        CatalogSort.COST_DESC -> matched.sortedWith(compareByDescending<CatalogEntry> { costs.getValue(it.id) }.thenBy { it.name.lowercase() })
        CatalogSort.LOAD_ASC -> matched.sortedWith(compareBy(CatalogEntry::load, { it.name.lowercase() }))
    }
}

private fun hasMissingToolName(
    selectedEntries: List<CatalogEntry>,
    resolvedCategories: Map<String, ResolvedItemCategory>,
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
                    entry.durability.takeIf(String::isNotBlank)?.let { stringResource(R.string.inventory_durability, it) },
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
            HudTextField(stringResource(R.string.inventory_tool_name), toolName, onValue = onToolNameChange)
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
