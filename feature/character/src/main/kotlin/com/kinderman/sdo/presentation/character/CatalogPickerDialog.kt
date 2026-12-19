package com.kinderman.sdo.presentation.character

import com.kinderman.sdo.ui.sdoClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.platform.testTag
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import com.kinderman.sdo.ui.SdoAdaptiveDialog
import com.kinderman.sdo.ui.SdoInfoButton
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.kinderman.sdo.ui.SdoTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.userFacingSource
import com.kinderman.sdo.ui.Acid
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.Ice
import com.kinderman.sdo.ui.Muted
import com.kinderman.sdo.ui.Signal
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.LocalSdoPreferences
import com.kinderman.sdo.ui.SdoVisualMode
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.TechCutDark
import androidx.compose.ui.tooling.preview.PreviewLightDark

@Composable
internal fun CatalogPickerDialog(
    title: String,
    entries: List<CatalogEntry>,
    onDismiss: () -> Unit,
    alreadyAddedCatalogIds: Set<String> = emptySet(),
    extraActionLabel: String? = null,
    onExtraAction: (() -> Unit)? = null,
    groupAshVariants: Boolean = false,
    errorMessage: String? = null,
    helpMessage: String? = null,
    onSelect: (CatalogEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedAttribute by remember { mutableStateOf("") }
    var selectedKind by remember { mutableStateOf<CatalogKind?>(null) }
    var selectedCategory by remember { mutableStateOf("") }
    var selectedSource by remember { mutableStateOf("") }
    var details by remember { mutableStateOf<CatalogEntry?>(null) }

    val attributes = remember(entries) { entries.map(CatalogEntry::relatedAttribute).filter(String::isNotBlank).distinct().sorted() }
    val kinds = remember(entries) { entries.map(CatalogEntry::kind).distinct() }
    val categories = remember(entries) { entries.map(CatalogEntry::group).filter(String::isNotBlank).distinct().sorted() }
    val sources = remember(entries) { entries.map(CatalogEntry::userFacingSource).filter(String::isNotBlank).distinct().sorted() }
    val filtered = remember(entries, query, selectedKind, selectedAttribute, selectedCategory, selectedSource) {
        filterCatalogEntries(entries, query, selectedKind, selectedAttribute, selectedCategory, selectedSource)
    }
    val displayedEntries = remember(filtered, groupAshVariants) {
        groupCatalogEntries(filtered, groupAshVariants)
    }
    val selectedAshVariants = ashVariantsFor(entries, details, groupAshVariants)

    SdoAdaptiveDialog(
        title = details?.name ?: title,
        onDismiss = onDismiss,
        titleTrailing = {
            helpMessage?.let { SdoInfoButton(title = title, message = it) }
        },
        actions = {
            CatalogPickerDismissActions(
                showingDetails = details != null,
                extraActionLabel = extraActionLabel,
                onExtraAction = onExtraAction,
                onBackOrDismiss = { if (details != null) details = null else onDismiss() },
            )
            details?.let { selected ->
                CatalogPickerConfirmButton(
                    selected = selected,
                    alreadyAddedCatalogIds = alreadyAddedCatalogIds,
                    onSelect = onSelect,
                )
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            errorMessage?.let {
                AdaptiveSingleLineText(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("knowledge_milestone_error"),
                )
            }
            Box(Modifier.weight(1f, fill = false)) {
                val selected = details
                if (selected != null) {
                    CatalogDetails(
                        entry = selected,
                        alreadyAdded = selected.id in alreadyAddedCatalogIds,
                        ashVariants = selectedAshVariants,
                        onAshVariantSelect = { details = it },
                    )
                } else {
                    CatalogPickerListContent(
                        query = query,
                        onQueryChange = { query = it },
                        kinds = kinds,
                        selectedKind = selectedKind,
                        onKindChange = { selectedKind = it },
                        attributes = attributes,
                        selectedAttribute = selectedAttribute,
                        onAttributeChange = { selectedAttribute = it },
                        categories = categories,
                        selectedCategory = selectedCategory,
                        onCategoryChange = { selectedCategory = it },
                        sources = sources,
                        selectedSource = selectedSource,
                        onSourceChange = { selectedSource = it },
                        entries = entries,
                        displayedEntries = displayedEntries,
                        alreadyAddedCatalogIds = alreadyAddedCatalogIds,
                        groupAshVariants = groupAshVariants,
                        onEntrySelect = { details = it },
                    )
                }
            }
        }
    }
}

private fun filterCatalogEntries(
    entries: List<CatalogEntry>,
    query: String,
    selectedKind: CatalogKind?,
    selectedAttribute: String,
    selectedCategory: String,
    selectedSource: String,
): List<CatalogEntry> {
    val needle = query.trim()
    return entries.filter { entry ->
        (needle.isEmpty() || entry.searchableText().contains(needle, true)) &&
            (selectedKind == null || entry.kind == selectedKind) &&
            (selectedAttribute.isEmpty() || entry.relatedAttribute.equals(selectedAttribute, true)) &&
            (selectedCategory.isEmpty() || entry.group.equals(selectedCategory, true)) &&
            (selectedSource.isEmpty() || entry.userFacingSource().equals(selectedSource, true))
    }
}

private fun groupCatalogEntries(
    filtered: List<CatalogEntry>,
    groupAshVariants: Boolean,
): List<CatalogEntry> {
    val result = if (!groupAshVariants) {
        filtered
    } else {
        val nonAsh = filtered.filterNot { it.kind == CatalogKind.ASH }
        val groupedAsh = filtered
            .filter { it.kind == CatalogKind.ASH }
            .groupBy { it.name.trim().lowercase() }
            .values
            .map { variants -> variants.minBy { it.catalogAshPurity?.ordinal ?: Int.MAX_VALUE } }
        (nonAsh + groupedAsh).sortedWith(compareBy<CatalogEntry>({ it.kind.ordinal }, { it.name.lowercase() }))
    }
    return result.distinctBy { it.kind to it.id }
}

private fun ashVariantsFor(
    entries: List<CatalogEntry>,
    details: CatalogEntry?,
    groupAshVariants: Boolean,
): List<CatalogEntry> {
    val selected = details?.takeIf { groupAshVariants && it.kind == CatalogKind.ASH } ?: return emptyList()
    return entries
        .filter { it.kind == CatalogKind.ASH && it.name.equals(selected.name, ignoreCase = true) }
        .sortedBy { it.catalogAshPurity?.ordinal ?: Int.MAX_VALUE }
}

private fun isCatalogEntryAdded(
    entry: CatalogEntry,
    entries: List<CatalogEntry>,
    alreadyAddedCatalogIds: Set<String>,
    groupAshVariants: Boolean,
): Boolean {
    if (!groupAshVariants || entry.kind != CatalogKind.ASH) {
        return entry.id in alreadyAddedCatalogIds
    }
    return entries.any { variant ->
        variant.kind == CatalogKind.ASH &&
            variant.name.equals(entry.name, true) &&
            variant.id in alreadyAddedCatalogIds
    }
}

private fun catalogEntryMeta(
    entry: CatalogEntry,
    entries: List<CatalogEntry>,
    groupAshVariants: Boolean,
): String = buildList {
    add(entry.group)
    add(entry.relatedAttribute)
    if (groupAshVariants && entry.kind == CatalogKind.ASH) {
        val variants = entries.count { it.kind == CatalogKind.ASH && it.name.trim().equals(entry.name.trim(), true) }
        add("$variants PUREZAS")
    }
}.filter(String::isNotBlank).joinToString(" // ")

@Composable
private fun CatalogPickerListContent(
    query: String,
    onQueryChange: (String) -> Unit,
    kinds: List<CatalogKind>,
    selectedKind: CatalogKind?,
    onKindChange: (CatalogKind?) -> Unit,
    attributes: List<String>,
    selectedAttribute: String,
    onAttributeChange: (String) -> Unit,
    categories: List<String>,
    selectedCategory: String,
    onCategoryChange: (String) -> Unit,
    sources: List<String>,
    selectedSource: String,
    onSourceChange: (String) -> Unit,
    entries: List<CatalogEntry>,
    displayedEntries: List<CatalogEntry>,
    alreadyAddedCatalogIds: Set<String>,
    groupAshVariants: Boolean,
    onEntrySelect: (CatalogEntry) -> Unit,
) {
    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item(key = "filters") {
            CatalogPickerFilters(
                query, onQueryChange, kinds, selectedKind, onKindChange,
                attributes, selectedAttribute, onAttributeChange,
                categories, selectedCategory, onCategoryChange,
                sources, selectedSource, onSourceChange,
            )
        }
        item(key = "result-count") {
            AdaptiveSingleLineText(
                "RESULTADOS // ${displayedEntries.size}",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        items(displayedEntries, key = { "${it.kind}:${it.id}" }) { entry ->
            CatalogPickerEntryRow(
                entry = entry,
                alreadyAdded = isCatalogEntryAdded(entry, entries, alreadyAddedCatalogIds, groupAshVariants),
                meta = catalogEntryMeta(entry, entries, groupAshVariants),
                onClick = { onEntrySelect(entry) },
            )
        }
    }
}

@Composable
private fun CatalogPickerFilters(
    query: String,
    onQueryChange: (String) -> Unit,
    kinds: List<CatalogKind>,
    selectedKind: CatalogKind?,
    onKindChange: (CatalogKind?) -> Unit,
    attributes: List<String>,
    selectedAttribute: String,
    onAttributeChange: (String) -> Unit,
    categories: List<String>,
    selectedCategory: String,
    onCategoryChange: (String) -> Unit,
    sources: List<String>,
    selectedSource: String,
    onSourceChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HudTextField("Buscar no catálogo", query, onValue = onQueryChange)
        if (kinds.size > 1) {
            ChoiceField("TIPO", selectedKind, listOf(null) + kinds, true, display = { it?.catalogLabel() ?: "TODOS" }, onValue = onKindChange)
        }
        if (attributes.isNotEmpty()) {
            ChoiceField("ATRIBUTO", selectedAttribute, listOf("") + attributes, true, display = { it.ifBlank { "TODOS" } }, onValue = onAttributeChange)
        }
        if (categories.isNotEmpty()) {
            ChoiceField("CATEGORIA", selectedCategory, listOf("") + categories, true, display = { it.ifBlank { "TODAS" } }, onValue = onCategoryChange)
        }
        if (sources.size > 1) {
            ChoiceField("ORIGEM", selectedSource, listOf("") + sources, true, display = { it.ifBlank { "TODAS" } }, onValue = onSourceChange)
        }
    }
}

@Composable
private fun CatalogPickerEntryRow(
    entry: CatalogEntry,
    alreadyAdded: Boolean,
    meta: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().sdoClickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            AdaptiveSingleLineText(entry.name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (alreadyAdded) {
                AdaptiveSingleLineText("ADICIONADO", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
            }
        }
        AdaptiveSingleLineText(meta, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        AdaptiveSingleLineText(entry.summary, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun CatalogPickerConfirmButton(
    selected: CatalogEntry,
    alreadyAddedCatalogIds: Set<String>,
    onSelect: (CatalogEntry) -> Unit,
) {
    val blocked = selected.id in alreadyAddedCatalogIds && !selected.repeatable
    val purity = selected.catalogAshPurity?.label?.uppercase()
    val label = when {
        blocked -> "JÁ ADICIONADO"
        purity != null -> "ADICIONAR $purity"
        else -> "ADICIONAR"
    }
    SdoTextButton(onClick = { onSelect(selected) }, enabled = !blocked) {
        AdaptiveSingleLineText(label)
    }
}

@Composable
private fun CatalogPickerDismissActions(
    showingDetails: Boolean,
    extraActionLabel: String?,
    onExtraAction: (() -> Unit)?,
    onBackOrDismiss: () -> Unit,
) {
    if (!showingDetails && extraActionLabel != null && onExtraAction != null) {
        SdoTextButton(onClick = onExtraAction) { AdaptiveSingleLineText(extraActionLabel) }
    }
    SdoTextButton(onClick = onBackOrDismiss) {
        AdaptiveSingleLineText(if (showingDetails) "VOLTAR" else "CANCELAR")
    }
}

private fun CatalogKind.catalogLabel(): String = when (this) {
    CatalogKind.PATH -> "Caminho"
    CatalogKind.POWER -> "Poder"
    CatalogKind.MAGIC -> "Magia"
    CatalogKind.ASH -> "Cinza"
    CatalogKind.RUNE -> "Runa"
    CatalogKind.ITEM -> "Item"
    CatalogKind.DEITY -> "Deidade"
    CatalogKind.ACQUIRED_KNOWLEDGE -> "Conhecimento adquirido"
    CatalogKind.ARCANE_KNOWLEDGE -> "Conhecimento arcano"
    CatalogKind.BATTLE_TECHNIQUE -> "Poder marcial"
}

@Composable
private fun CatalogDetails(
    entry: CatalogEntry,
    alreadyAdded: Boolean,
    ashVariants: List<CatalogEntry> = emptyList(),
    onAshVariantSelect: (CatalogEntry) -> Unit = {},
) {
    val isKnowledge = entry.kind in setOf(
        CatalogKind.ACQUIRED_KNOWLEDGE,
        CatalogKind.ARCANE_KNOWLEDGE,
        CatalogKind.BATTLE_TECHNIQUE,
    )
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AdaptiveSingleLineText(entry.group.uppercase(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        if (ashVariants.isNotEmpty()) {
            AshPurityVariantSelector(
                selectedId = entry.id,
                ashVariants = ashVariants,
                onSelect = onAshVariantSelect,
            )
        }
        if (alreadyAdded) {
            AdaptiveSingleLineText(if (entry.repeatable) "JÁ ADICIONADO // REPETÍVEL" else "JÁ ADICIONADO", color = MaterialTheme.colorScheme.error)
        }
        AdaptiveSingleLineText(entry.summary, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
        CatalogDetailLines(entry = entry, isKnowledge = isKnowledge)
    }
}

@Composable
private fun AshPurityVariantSelector(
    selectedId: String,
    ashVariants: List<CatalogEntry>,
    onSelect: (CatalogEntry) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        AdaptiveSingleLineText("ESCOLHA A PUREZA PELO EFEITO", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge)
        ashVariants.forEach { variant ->
            AshPurityVariantCard(
                variant = variant,
                selected = variant.id == selectedId,
                onClick = { onSelect(variant) },
            )
        }
        AdaptiveSingleLineText("DETALHES DA PUREZA SELECIONADA", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun AshPurityVariantCard(
    variant: CatalogEntry,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val purity = variant.catalogAshPurity
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = .14f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(containerColor)
            .sdoClickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            AdaptiveSingleLineText(
                purity?.label?.uppercase() ?: "PADRÃO",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleSmall,
            )
            if (selected) {
                AdaptiveSingleLineText("SELECIONADA", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            }
        }
        AdaptiveSingleLineText(variant.summary, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        purity?.let {
            AdaptiveSingleLineText(
                "${it.dosesPerLoad} DOSE(S) POR CARGA",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun CatalogDetailLines(entry: CatalogEntry, isKnowledge: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DetailLine("ATRIBUTO", entry.relatedAttribute)
        entry.initialValue?.let { DetailLine("VALOR INICIAL", it.toString()) }
        DetailLine("CUSTO", entry.cost)
        DetailLine("AÇÃO", entry.action)
        DetailLine("ALCANCE", entry.range)
        DetailLine("ALVO / ÁREA", entry.targetArea)
        DetailLine("DURAÇÃO", entry.duration)
        DetailLine("RESISTÊNCIA", entry.abilityResistance?.label.orEmpty())
        DetailLine("LIMITE", entry.limit)
        DetailLine("ATIVAÇÃO", entry.activationCondition)
        DetailLine("APRIMORAMENTOS", entry.enhancements)
        DetailLine("ENCERRAMENTO", entry.deactivationCondition)
        if (!isKnowledge) DetailLine("PRÉ-REQUISITOS", entry.prerequisites.joinToString("; "))
        if (entry.mechanicalEffect != entry.summary) DetailLine("EFEITO MECÂNICO", entry.mechanicalEffect)
        DetailLine("FONTE", entry.userFacingSource())
        if (!isKnowledge) DetailLine("REFERÊNCIA", entry.ruleReference)
        DetailLine("PALAVRAS-CHAVE", entry.keywords.joinToString(", "))
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    if (value.isBlank()) return
    if (LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE) {
        SdoInsetCard(contentPadding = 8.dp, verticalSpacing = 3.dp) {
            AdaptiveSingleLineText(label.uppercase(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            AdaptiveSingleLineText(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    AdaptiveSingleLineText("$label // $value", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

@PreviewLightDark
@Composable
private fun CatalogPickerDialogPreview() {
    SdoTheme {
        CatalogPickerDialog(
            title = "SELECIONAR CONHECIMENTO",
            entries = emptyList(),
            onDismiss = {},
            onSelect = {},
        )
    }
}
