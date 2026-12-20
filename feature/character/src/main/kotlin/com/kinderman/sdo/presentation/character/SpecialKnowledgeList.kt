package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.catalog.canAddCatalogEntry
import com.kinderman.sdo.domain.catalog.toSpecialKnowledge
import com.kinderman.sdo.domain.creation.AptitudeEditLimits
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.SpecialKnowledge
import com.kinderman.sdo.feature.character.R
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.sdoClickable

internal data class KnowledgeEditorOptions(
    val enabled: Boolean,
    val allowEntryChanges: Boolean,
    val creationMode: Boolean,
    val initialLevel: Int?,
    val limits: AptitudeEditLimits,
)

@Composable
internal fun SpecialKnowledgeList(
    title: String,
    kind: CatalogKind,
    values: List<SpecialKnowledge>,
    catalog: List<CatalogEntry>,
    options: KnowledgeEditorOptions,
    totalValue: (String) -> Int,
    attributeOptions: List<Pair<String, String>>,
    onLevelChange: (SpecialKnowledge, Int) -> Unit,
    canAddEntry: Boolean,
    onValues: (List<SpecialKnowledge>) -> Unit,
) {
    var selecting by rememberSaveable { mutableStateOf(false) }
    var expandedKnowledgeId by rememberSaveable { mutableStateOf<String?>(null) }
    val catalogOptions = remember(catalog, kind) { catalog.filter { it.kind == kind } }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AdaptiveSingleLineText(title.uppercase(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        values.forEachIndexed { index, knowledge ->
            SpecialKnowledgeCard(
                index = index,
                knowledge = knowledge,
                expanded = expandedKnowledgeId == knowledge.id,
                options = options,
                totalValue = totalValue,
                attributeOptions = attributeOptions,
                onToggleExpand = { expandedKnowledgeId = knowledge.id.takeUnless { it == expandedKnowledgeId } },
                onRemove = { onValues(values.filterIndexed { itemIndex, _ -> itemIndex != index }) },
                onUpdate = { updated -> onValues(values.replace(index, updated)) },
                onLevelChange = { level -> onLevelChange(knowledge, level) },
            )
        }
        AddButton("Selecionar do catálogo", options.enabled && canAddEntry && catalogOptions.isNotEmpty()) { selecting = true }
        AddButton("Adicionar manualmente", options.enabled && canAddEntry) {
            val knowledge = SpecialKnowledge(value = options.initialLevel ?: 0, category = kind.name)
            expandedKnowledgeId = knowledge.id
            onValues(values + knowledge)
        }
        if (selecting) {
            CatalogPickerDialog(
                title = "SELECIONAR // ${title.uppercase()}",
                entries = catalogOptions,
                onDismiss = { selecting = false },
                alreadyAddedCatalogIds = values.mapNotNull { it.catalogEntryId.takeIf(String::isNotBlank) }.toSet(),
                onSelect = { entry ->
                    if (values.canAddCatalogEntry(entry)) onValues(values + entry.toSpecialKnowledge().copy(value = options.initialLevel ?: entry.initialValue ?: 0))
                    selecting = false
                },
            )
        }
    }
}

@Composable
private fun SpecialKnowledgeCard(
    index: Int,
    knowledge: SpecialKnowledge,
    expanded: Boolean,
    options: KnowledgeEditorOptions,
    totalValue: (String) -> Int,
    attributeOptions: List<Pair<String, String>>,
    onToggleExpand: () -> Unit,
    onRemove: () -> Unit,
    onUpdate: (SpecialKnowledge) -> Unit,
    onLevelChange: (Int) -> Unit,
) {
    val adjustedLevel = resolveKnowledgeAdjustedLevel(knowledge, totalValue)
    val title = knowledge.name.ifBlank { "REG.${(index + 1).toString().padStart(2, '0')}" }
    val subtitle = formatKnowledgeSubtitle(knowledge, adjustedLevel, options.creationMode)
    val toggleLabel = if (expanded) "FECHAR" else "EDITAR"

    SdoInsetCard(contentPadding = 10.dp, verticalSpacing = 6.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().sdoClickable(onClick = onToggleExpand),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SdoCardTitle(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                SdoMetadataText(subtitle, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                SdoTextButton(onClick = onToggleExpand) { AdaptiveSingleLineText(toggleLabel) }
                if (options.allowEntryChanges) {
                    RemoveButton(options.enabled, "Remover conhecimento", onClick = onRemove)
                }
            }
        }
        SpecialKnowledgeSummaryBlock(knowledge = knowledge, expanded = expanded)
        if (expanded) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SpecialKnowledgeFields(
                knowledge = knowledge,
                adjustedLevel = adjustedLevel,
                options = options,
                attributeOptions = attributeOptions,
                onUpdate = onUpdate,
                onLevelChange = onLevelChange,
            )
        }
    }
}

@Composable
private fun SpecialKnowledgeSummaryBlock(
    knowledge: SpecialKnowledge,
    expanded: Boolean,
) {
    val description = knowledge.description.trim()
    val effect = knowledge.mechanicalEffect.trim()
    val primaryText = effect.ifBlank { description }
    if (primaryText.isBlank()) return

    val hasDistinctDescription = description.isNotBlank() &&
        effect.isNotBlank() &&
        !description.equals(effect, ignoreCase = true)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = primaryText,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        if (expanded && hasDistinctDescription) {
            Text(
                text = description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun resolveKnowledgeAdjustedLevel(knowledge: SpecialKnowledge, totalValue: (String) -> Int): Int =
    if (knowledge.name.isBlank()) (knowledge.value + knowledge.adjustment).coerceAtLeast(0) else totalValue(knowledge.name)

private fun formatKnowledgeSubtitle(knowledge: SpecialKnowledge, adjustedLevel: Int, creationMode: Boolean): String {
    val modifierSuffix = knowledge.adjustment
        .takeUnless { creationMode || it == 0 }
        ?.let { if (it > 0) " // MOD +$it" else " // MOD $it" }
        .orEmpty()
    val attr = knowledge.attribute.ifBlank { "SEM ATRIBUTO" }
    return "$attr // NÍVEL $adjustedLevel$modifierSuffix"
}

@Composable
private fun SpecialKnowledgeFields(
    knowledge: SpecialKnowledge,
    adjustedLevel: Int,
    options: KnowledgeEditorOptions,
    attributeOptions: List<Pair<String, String>>,
    onUpdate: (SpecialKnowledge) -> Unit,
    onLevelChange: (Int) -> Unit,
) {
    val published = knowledge.catalogEntryId.isNotBlank()
    val selectedAttribute = attributeOptions.firstOrNull {
        it.first.equals(knowledge.attribute.trim(), ignoreCase = true)
    }?.first.orEmpty()
    val hasAttribute = selectedAttribute.isNotBlank()
    val maxLevel = options.limits.knowledgeBaseMaximum(knowledge)
    val levelEnabled = options.enabled && options.initialLevel == null && hasAttribute && maxLevel > 0
    val selectAttributeLabel = stringResource(R.string.knowledge_select_attribute)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!published) {
            SheetTextField("Nome", knowledge.name, enabled = options.enabled, fieldKey = "phase1/knowledge/${knowledge.id}/name") {
                onUpdate(knowledge.copy(name = it))
            }
        }
        ChoiceField(
            "Atributo",
            selectedAttribute,
            listOf("") + attributeOptions.map { it.first },
            options.enabled && (!published || !hasAttribute),
            display = { acronym -> formatAttributeOption(attributeOptions, acronym).ifBlank { selectAttributeLabel } },
        ) { value -> onUpdate(knowledge.copy(attribute = value)) }
        ChoiceField(
            "Valor-base",
            knowledge.value.coerceIn(0, maxLevel),
            (0..maxLevel).toList(),
            levelEnabled,
            onValue = onLevelChange,
        )
        SpecialKnowledgeNotes(knowledge, adjustedLevel, options.creationMode)
    }
}

private fun formatAttributeOption(options: List<Pair<String, String>>, acronym: String): String =
    options.firstOrNull { it.first == acronym }?.let { "${it.first} — ${it.second}" }.orEmpty()

@Composable
private fun SpecialKnowledgeNotes(
    knowledge: SpecialKnowledge,
    adjustedLevel: Int,
    creationMode: Boolean,
) {
    val showCreationTotal = creationMode && adjustedLevel != knowledge.value
    val showEquippedTotal = !creationMode && knowledge.name.isNotBlank() && adjustedLevel != knowledge.value + knowledge.adjustment

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (knowledge.category.isNotBlank()) {
            AdaptiveSingleLineText("CATEGORIA // ${knowledge.category}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        }
        if (showCreationTotal) {
            AdaptiveSingleLineText("TOTAL COM FONTES // $adjustedLevel", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        }
        if (showEquippedTotal) {
            AdaptiveSingleLineText("TOTAL EQUIPADO // $adjustedLevel", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        }
    }
}
