package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.catalog.ItemCreationRules
import com.kinderman.sdo.domain.catalog.enhancementInventoryItem
import com.kinderman.sdo.domain.model.AshPurity
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ItemPart
import com.kinderman.sdo.domain.model.heritageCostPerDose
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoActionButton
import com.kinderman.sdo.ui.SdoActionStyle
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import kotlin.math.ceil

@Composable
internal fun EnhancementsTabContent(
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
internal fun AshTabContent(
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
