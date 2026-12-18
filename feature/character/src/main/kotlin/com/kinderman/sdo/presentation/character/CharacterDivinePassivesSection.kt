package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.kinderman.sdo.ui.SdoTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.catalog.DivinePassiveCatalog
import com.kinderman.sdo.domain.catalog.DivinePassivePreset
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.DivinePassiveCapability
import com.kinderman.sdo.domain.model.DivinePassiveCategory
import com.kinderman.sdo.domain.model.DivinePassiveScope
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.withAddedDivinePassive
import com.kinderman.sdo.domain.model.withRemovedDivinePassive
import com.kinderman.sdo.domain.model.withUpdatedDivinePassive
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoField
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInfoItem
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoSectionHeaderWithInfo
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.TelemetryTag


@Composable
internal fun CharacterDivinePassivesSection(
    character: Character,
    editable: Boolean,
    onChange: (Character) -> Unit,
) {
    var search by rememberSaveable(character.id) { mutableStateOf("") }
    var pillarFilter by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var showPresets by rememberSaveable(character.id) { mutableStateOf(false) }
    var editingPassiveId by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var creatingNew by rememberSaveable(character.id) { mutableStateOf(false) }

    val passives = character.divineAscension.passiveCapabilities
    val filtered = filterDivinePassives(passives, pillarFilter, search)

    TechPanel(
        modifier = Modifier.fillMaxWidth().testTag("character_divine_passives_section"),
        accent = DivineGoldAccent,
    ) {
        SdoSectionHeaderWithInfo(
            index = "03",
            title = "Passivas (${passives.size})",
            infoTitle = "Passivas Divinas (0 PD)",
            infoItems = listOf(
                SdoInfoItem(
                    title = "Custo Zero",
                    body = "Efeitos sempre ativos ou por gatilho ligados à natureza divina; não consomem Pontos de Destino.",
                    badge = "0 PD",
                ),
            ),
            accent = DivineGoldAccent,
        )
        SheetTextField(
            label = "Buscar passivas divinas",
            value = search,
            modifier = Modifier.testTag("divine_passives_search"),
            onValue = { search = it },
        )
        DivinePillarFilterRow(
            selectedPillar = pillarFilter,
            spacing = 8.dp,
            onSelectPillar = { pillarFilter = it },
        )
        if (editable) {
            DivinePassivesActionRow(
                onOpenPresets = { showPresets = true },
                onCreateNew = { creatingNew = true },
            )
        }
        if (filtered.isEmpty()) {
            DivinePassivesEmptyState(hasAnyPassives = passives.isNotEmpty())
        } else {
            filtered.forEach { passive ->
                DivinePassiveCard(
                    passive = passive,
                    editable = editable,
                    onEdit = { editingPassiveId = passive.id },
                    onRemove = { onChange(character.withRemovedDivinePassive(passive.id)) },
                )
            }
        }
    }

    if (showPresets && editable) {
        DivinePassivePresetPickerDialog(
            existingPresetIds = passives.mapNotNull { it.presetId.takeIf(String::isNotBlank) }.toSet(),
            onDismiss = { showPresets = false },
            onSelect = { preset ->
                onChange(character.withAddedDivinePassive(preset.toCapability()))
                showPresets = false
            },
        )
    }

    val editingTarget = editingPassiveId?.let { id -> passives.firstOrNull { it.id == id } }
    if ((creatingNew || editingTarget != null) && editable) {
        DivinePassiveEditorDialog(
            initial = editingTarget,
            onDismiss = {
                creatingNew = false
                editingPassiveId = null
            },
            onSave = { updated ->
                val next = if (editingTarget == null) {
                    character.withAddedDivinePassive(updated)
                } else {
                    character.withUpdatedDivinePassive(updated)
                }
                onChange(next)
                creatingNew = false
                editingPassiveId = null
            },
        )
    }
}

private fun filterDivinePassives(
    passives: List<DivinePassiveCapability>,
    pillarFilter: String?,
    search: String,
): List<DivinePassiveCapability> = passives.filter { item ->
    val matchesPillar = pillarFilter == null || item.pillar.name == pillarFilter
    val matchesSearch = search.isBlank() ||
        item.name.contains(search, ignoreCase = true) ||
        item.description.contains(search, ignoreCase = true) ||
        item.trigger.contains(search, ignoreCase = true)
    matchesPillar && matchesSearch
}

@Composable
internal fun DivinePillarFilterRow(
    selectedPillar: String?,
    spacing: androidx.compose.ui.unit.Dp,
    onSelectPillar: (String?) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing)) {
        item("all") {
            SdoFilterChip("Todos", selectedPillar == null, { onSelectPillar(null) })
        }
        items(DivinePillarKind.entries, key = { it.name }) { pillar ->
            SdoFilterChip(
                label = pillar.label,
                selected = selectedPillar == pillar.name,
                onClick = { onSelectPillar(if (selectedPillar == pillar.name) null else pillar.name) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivinePassivesActionRow(
    onOpenPresets: () -> Unit,
    onCreateNew: () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SdoButton(
            onClick = onOpenPresets,
            modifier = Modifier.testTag("divine_passives_presets_btn"),
        ) {
            Text("Escolher preset (24)")
        }
        SdoOutlinedButton(
            onClick = onCreateNew,
            modifier = Modifier.testTag("divine_passives_create_btn"),
        ) {
            Text("Criar passiva manual")
        }
    }
}

@Composable
private fun DivinePassivesEmptyState(hasAnyPassives: Boolean) {
    val message = if (!hasAnyPassives) {
        "Nenhuma Passiva Divina cadastrada ainda. Use um preset inspirado em Nobilis ou crie manualmente."
    } else {
        "Nenhuma Passiva Divina corresponde ao filtro atual."
    }
    SdoInsetCard(accent = MaterialTheme.colorScheme.outlineVariant) {
        Text(
            message,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivinePassiveCard(
    passive: DivinePassiveCapability,
    editable: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    SdoInsetCard(
        modifier = Modifier.fillMaxWidth().testTag("divine_passive_${passive.id}"),
        accent = DivineGoldAccent,
        contentPadding = 12.dp,
        verticalSpacing = 6.dp,
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TelemetryTag(passive.pillar.label, DivineGoldAccent)
            TelemetryTag(passive.category.label, DivinePinkAccent)
            TelemetryTag(passive.scope.label, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(passive.name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
        if (passive.trigger.isNotBlank()) {
            SdoMetadataText(
                text = "GATILHO // ${passive.trigger}",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        Text(passive.description, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
        if (passive.limitation.isNotBlank()) {
            SdoMetadataText(
                text = "LIMITE // ${passive.limitation}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (editable) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SdoOutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Editar") }
                SdoOutlinedButton(onClick = onRemove, modifier = Modifier.weight(1f)) { Text("Remover") }
            }
        }
    }
}

@Composable
internal fun DivinePassivePresetPickerDialog(
    existingPresetIds: Set<String>,
    onDismiss: () -> Unit,
    onSelect: (DivinePassivePreset) -> Unit,
) {
    var selectedPillar by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val presets = filterDivinePassivePresets(selectedPillar, query)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = divineDialogShape(),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                androidx.compose.ui.res.stringResource(
                    com.kinderman.sdo.core.ui.R.string.character_divine_passives_presets_title,
                ),
                color = MaterialTheme.colorScheme.primary,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SdoField(
                    label = "Buscar preset",
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                DivinePillarFilterRow(
                    selectedPillar = selectedPillar,
                    spacing = 6.dp,
                    onSelectPillar = { selectedPillar = it },
                )
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { preset ->
                        DivinePassivePresetCard(
                            preset = preset,
                            alreadyAdded = preset.id in existingPresetIds,
                            onSelect = { onSelect(preset) },
                        )
                    }
                }
            }
        },
        confirmButton = { SdoTextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

private fun filterDivinePassivePresets(
    selectedPillar: String?,
    query: String,
): List<DivinePassivePreset> = DivinePassiveCatalog.presets.filter { preset ->
    val matchesPillar = selectedPillar == null || preset.pillar.name == selectedPillar
    val matchesQuery = query.isBlank() ||
        preset.name.contains(query, ignoreCase = true) ||
        preset.description.contains(query, ignoreCase = true)
    matchesPillar && matchesQuery
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivinePassivePresetCard(
    preset: DivinePassivePreset,
    alreadyAdded: Boolean,
    onSelect: () -> Unit,
) {
    SdoInsetCard(accent = if (alreadyAdded) MaterialTheme.colorScheme.outlineVariant else DivineGoldAccent) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TelemetryTag(preset.pillar.label, DivineGoldAccent)
            TelemetryTag(preset.category.label, DivinePinkAccent)
            TelemetryTag(preset.scope.label)
        }
        Text(preset.name, style = MaterialTheme.typography.titleSmall)
        Text(preset.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (preset.limitation.isNotBlank()) {
            SdoMetadataText(
                "LIMITE // ${preset.limitation}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        SdoButton(
            onClick = onSelect,
            enabled = !alreadyAdded,
            modifier = Modifier.fillMaxWidth().testTag("divine_preset_add_${preset.id}"),
        ) {
            Text(if (alreadyAdded) "Já adicionada" else "Adicionar passiva")
        }
    }
}

@Composable
private fun DivinePassiveEditorDialog(
    initial: DivinePassiveCapability?,
    onDismiss: () -> Unit,
    onSave: (DivinePassiveCapability) -> Unit,
) {
    var name by rememberSaveable(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var pillar by rememberSaveable(initial?.id) { mutableStateOf(initial?.pillar ?: DivinePillarKind.DOMINIO) }
    var category by rememberSaveable(initial?.id) { mutableStateOf(initial?.category ?: DivinePassiveCategory.DOMAIN_AUTHORITY) }
    var scope by rememberSaveable(initial?.id) { mutableStateOf(initial?.scope ?: DivinePassiveScope.ALWAYS_ACTIVE) }
    var trigger by rememberSaveable(initial?.id) { mutableStateOf(initial?.trigger.orEmpty()) }
    var description by rememberSaveable(initial?.id) { mutableStateOf(initial?.description.orEmpty()) }
    var limitation by rememberSaveable(initial?.id) { mutableStateOf(initial?.limitation.orEmpty()) }

    DivineEditorDialog(
        title = com.kinderman.sdo.core.ui.R.string.character_divine_passives_editor_title,
        onDismiss = onDismiss,
        canApply = name.isNotBlank() && description.isNotBlank(),
        onApply = {
            onSave(
                (initial ?: DivinePassiveCapability()).copy(
                    name = name.trim(),
                    pillar = pillar,
                    category = category,
                    scope = scope,
                    trigger = trigger.trim(),
                    description = description.trim(),
                    limitation = limitation.trim(),
                ),
            )
        },
    ) {
        SdoField(label = "Nome da Passiva", value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth())
        SdoMetadataText("PILAR ASSOCIADO", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(DivinePillarKind.entries, key = { it.name }) { item ->
                SdoFilterChip(item.label, pillar == item, { pillar = item })
            }
        }
        SdoMetadataText("CATEGORIA", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(DivinePassiveCategory.entries, key = { it.name }) { item ->
                SdoFilterChip(item.label, category == item, { category = item })
            }
        }
        SdoMetadataText("ESCOPO", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(DivinePassiveScope.entries, key = { it.name }) { item ->
                SdoFilterChip(item.label, scope == item, { scope = item })
            }
        }
        SdoField(label = "Gatilho / Condição (opcional)", value = trigger, onValueChange = { trigger = it }, modifier = Modifier.fillMaxWidth())
        SdoField(label = "Efeito (0 PD)", value = description, onValueChange = { description = it }, modifier = Modifier.fillMaxWidth(), multiline = true)
        SdoField(label = "Limite / Contrapartida (opcional)", value = limitation, onValueChange = { limitation = it }, modifier = Modifier.fillMaxWidth(), multiline = true)
    }
}
