package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterDivineAscension
import com.kinderman.sdo.domain.model.DeityOption
import com.kinderman.sdo.domain.model.DivineMark
import com.kinderman.sdo.domain.model.DivineMarkKind
import com.kinderman.sdo.domain.model.DivinePassiveCapability
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.DivineRules
import com.kinderman.sdo.domain.model.DivineScale
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.ExecutionKind
import com.kinderman.sdo.domain.model.applyDivineCorruption
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoField
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoRadioButton
import com.kinderman.sdo.ui.SdoResponsiveGrid
import com.kinderman.sdo.ui.SdoTextButton
import kotlinx.serialization.json.Json

private inline fun <reified T : Any> divineDraftSaver(): Saver<T, String> =
    Saver(save = { Json.encodeToString(it) }, restore = { Json.decodeFromString<T>(it) })

@Composable
internal fun CharacterAscensionEditor(
    ascension: CharacterDivineAscension,
    deities: List<DeityOption>,
    onDismiss: () -> Unit,
    onSave: (CharacterDivineAscension) -> Unit,
) {
    var draft by rememberSaveable(ascension, stateSaver = divineDraftSaver<CharacterDivineAscension>()) {
        mutableStateOf(ascension)
    }
    DivineEditorDialog(
        title = R.string.character_divine_edit_ascension,
        onDismiss = onDismiss,
        onApply = { onSave(draft) },
        canApply = canApplyAscension(ascension, draft),
    ) {
        AscensionTierChoices(ascension = ascension, draft = draft) { draft = it }
        AscensionDraftSections(ascension = ascension, draft = draft, deities = deities) { draft = it }
    }
}

@Composable
private fun AscensionTierChoices(
    ascension: CharacterDivineAscension,
    draft: CharacterDivineAscension,
    onDraftChange: (CharacterDivineAscension) -> Unit,
) {
    DivineChoices(
        DivineTier.entries.filter(DivineTier::playableOnCharacterSheet),
        draft.tier,
        { it.label },
    ) { tier ->
        val nextPillars = if (tier == ascension.tier) ascension.pillars else draft.pillars
        onDraftChange(draft.copy(tier = tier, pillars = nextPillars))
    }
}

@Composable
private fun AscensionDraftSections(
    ascension: CharacterDivineAscension,
    draft: CharacterDivineAscension,
    deities: List<DeityOption>,
    onDraftChange: (CharacterDivineAscension) -> Unit,
) {
    val conceptual = draft.tier.scale == DivineScale.CONCEPTUAL_PILLARS
    val usesPatron = draft.tier == DivineTier.AVATAR || draft.tier == DivineTier.DEMIGOD
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (usesPatron) {
            DivineDeityPicker(
                title = R.string.character_divine_choose_patron,
                selectedId = draft.patronDeityId,
                fallbackName = draft.patronName,
                deities = deities,
            ) { deity ->
                onDraftChange(draft.copy(patronDeityId = deity?.id.orEmpty(), patronName = deity?.name.orEmpty()))
            }
        }
        if (conceptual) {
            AscensionPillarsEditorSection(ascension = ascension, draft = draft, onDraftChange = onDraftChange)
        }
        if (conceptual || draft.tier == DivineTier.DEMIGOD) {
            AscensionIdentityFields(draft = draft, onDraftChange = onDraftChange)
        }
        if (draft.tier == DivineTier.GREATER_GOD) {
            DivineField(R.string.character_divine_restriction, draft.materialRestrictionNote) {
                onDraftChange(draft.copy(materialRestrictionNote = it))
            }
        }
        if (conceptual) {
            AscensionPassivesEditorSection(draft = draft, onDraftChange = onDraftChange)
        }
    }
}

private fun canApplyAscension(
    ascension: CharacterDivineAscension,
    draft: CharacterDivineAscension,
): Boolean {
    val patronSatisfied = draft.tier != DivineTier.AVATAR || draft.patronDeityId.isNotBlank()
    return DivineRules.validAscensionPillars(ascension, draft) &&
        draft.tier.playableOnCharacterSheet &&
        patronSatisfied
}

@Composable
private fun AscensionPillarsEditorSection(
    ascension: CharacterDivineAscension,
    draft: CharacterDivineAscension,
    onDraftChange: (CharacterDivineAscension) -> Unit,
) {
    val maximum = if (draft.tier == DivineTier.LESSER_GOD) 4 else 5
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.character_divine_pillar_range, maximum))
        Text(stringResource(R.string.character_divine_pillar_budget, draft.pillars.totalPoints))
        if (draft.tier == ascension.tier) {
            Text(stringResource(R.string.character_divine_pillar_milestones_only))
        }
        SdoResponsiveGrid(DivinePillarKind.entries, maxColumns = 2) { pillar, modifier ->
            SdoField(
                label = pillar.label,
                value = draft.pillars.get(pillar).toString(),
                onValueChange = { input ->
                    val parsed = input.toIntOrNull()
                    if (input.isEmpty() || (parsed != null && parsed in 0..maximum)) {
                        onDraftChange(draft.copy(pillars = draft.pillars.with(pillar, parsed ?: 0)))
                    }
                },
                modifier = modifier.testTag("character_divine_edit_pillar_${pillar.name}"),
                enabled = draft.tier != ascension.tier,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        DivineField(R.string.character_divine_sanctuary, draft.santuario) {
            onDraftChange(draft.copy(santuario = it))
        }
    }
}

@Composable
private fun AscensionIdentityFields(
    draft: CharacterDivineAscension,
    onDraftChange: (CharacterDivineAscension) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        DivineSuggestionSelector(
            label = "Domínio sugerido",
            currentValue = draft.dominio,
            options = suggestedDivineDomains,
            enabled = true,
            onSelect = { onDraftChange(draft.copy(dominio = it)) },
        )
        DivineField(R.string.character_divine_domain, draft.dominio) { onDraftChange(draft.copy(dominio = it)) }
        DivineSuggestionSelector(
            label = "Postura sugerida",
            currentValue = draft.postura,
            options = suggestedDivinePostures,
            enabled = true,
            onSelect = { onDraftChange(draft.copy(postura = it)) },
        )
        DivineField(R.string.character_divine_posture, draft.postura) { onDraftChange(draft.copy(postura = it)) }
        DivineField(R.string.character_divine_thought, draft.linhaDePensamento) {
            onDraftChange(draft.copy(linhaDePensamento = it))
        }
        DivineSuggestionSelector(
            label = "Tabu sugerido",
            currentValue = draft.tabu,
            options = suggestedDivineTabus,
            enabled = true,
            onSelect = { onDraftChange(draft.copy(tabu = it)) },
        )
        DivineField(R.string.character_divine_tabu, draft.tabu) { onDraftChange(draft.copy(tabu = it)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AscensionPassivesEditorSection(
    draft: CharacterDivineAscension,
    onDraftChange: (CharacterDivineAscension) -> Unit,
) {
    var showCatalog by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.character_divine_powers_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(R.string.character_divine_passives), style = MaterialTheme.typography.titleSmall)
        draft.passiveCapabilities.forEach { passive ->
            AscensionPassiveEditorItem(
                passive = passive,
                onUpdate = { next ->
                    val updated = draft.passiveCapabilities.map { if (it.id == next.id) next else it }
                    onDraftChange(draft.copy(passiveCapabilities = updated))
                },
                onRemove = {
                    val remaining = draft.passiveCapabilities.filterNot { it.id == passive.id }
                    onDraftChange(draft.copy(passiveCapabilities = remaining))
                },
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SdoButton(onClick = { showCatalog = true }) {
                Text("Selecionar do catálogo")
            }
            SdoOutlinedButton(
                onClick = { onDraftChange(draft.copy(passiveCapabilities = draft.passiveCapabilities + DivinePassiveCapability())) },
                modifier = Modifier.testTag("character_divine_add_passive"),
            ) {
                Text("Criar manualmente")
            }
        }
    }
    if (showCatalog) {
        DivinePassivePresetPickerDialog(
            existingPresetIds = draft.passiveCapabilities.mapNotNull { it.presetId.takeIf(String::isNotBlank) }.toSet(),
            onDismiss = { showCatalog = false },
            onSelect = { preset ->
                onDraftChange(draft.copy(passiveCapabilities = draft.passiveCapabilities + preset.toCapability()))
                showCatalog = false
            },
        )
    }
}

@Composable
private fun AscensionPassiveEditorItem(
    passive: DivinePassiveCapability,
    onUpdate: (DivinePassiveCapability) -> Unit,
    onRemove: () -> Unit,
) {
    Column {
        DivineField(R.string.character_divine_passive_name, passive.name) { onUpdate(passive.copy(name = it)) }
        DivineField(R.string.character_divine_effect, passive.description) {
            onUpdate(passive.copy(description = it))
        }
        DivineAction(R.string.character_divine_remove_passive, "remove_passive_${passive.id}", onClick = onRemove)
    }
}

@Composable
internal fun CharacterDivineMarkEditor(
    existing: DivineMark?,
    deities: List<DeityOption>,
    onDismiss: () -> Unit,
    onRemove: (String) -> Unit,
    onSave: (DivineMark) -> Unit,
) {
    var draft by rememberSaveable(existing, stateSaver = divineDraftSaver<DivineMark>()) {
        mutableStateOf(existing ?: DivineMark())
    }
    var removing by rememberSaveable(existing?.id) { mutableStateOf(false) }
    val title = if (existing == null) R.string.character_divine_add_mark else R.string.character_divine_edit_mark
    if (removing && existing != null) {
        DivineEditorDialog(
            title = R.string.character_divine_remove_mark,
            onDismiss = { removing = false },
            onApply = { onRemove(existing.id) },
        ) { Text(stringResource(R.string.character_divine_remove_mark_confirm)) }
        return
    }
    DivineEditorDialog(
        title = title,
        onDismiss = onDismiss,
        onApply = { onSave(draft) },
        canApply = draft.deityId.isNotBlank() || draft.deityName.isNotBlank(),
    ) {
        DivineDeityPicker(
            title = R.string.character_divine_mark_deity,
            selectedId = draft.deityId,
            fallbackName = draft.deityName,
            deities = deities,
        ) { deity ->
            draft = draft.copy(deityId = deity?.id.orEmpty(), deityName = deity?.name.orEmpty())
        }
        DivineChoices(DivineMarkKind.entries, draft.kind, { it.label }) { draft = draft.copy(kind = it) }
        DivineField(R.string.character_divine_gift, draft.giftName) { draft = draft.copy(giftName = it) }
        DivineChoices(
            listOf(ExecutionKind.Free, ExecutionKind.Reaction, ExecutionKind.Passive, ExecutionKind.Action),
            draft.executionKind,
            { it.label },
        ) { draft = draft.copy(executionKind = it) }
        DivineField(R.string.character_divine_effect, draft.effect) { draft = draft.copy(effect = it) }
        DivineField(R.string.character_divine_downside, draft.downside) { draft = draft.copy(downside = it) }
        SdoFilterChip(
            label = stringResource(R.string.character_divine_anchor),
            selected = draft.active,
            onClick = { draft = draft.copy(active = !draft.active) },
            modifier = Modifier.testTag("character_divine_mark_active"),
        )
        if (existing != null) {
            DivineAction(R.string.character_divine_remove_mark, "remove_mark") { removing = true }
        }
    }
}

@Composable
internal fun CharacterCorruptionEditor(
    character: Character,
    deities: List<DeityOption>,
    onDismiss: () -> Unit,
    onChange: ((Character) -> Character) -> Unit,
) {
    var sourceId by rememberSaveable { mutableStateOf("") }
    var sourceName by rememberSaveable { mutableStateOf("") }
    var sourceTier by rememberSaveable { mutableStateOf<DivineTier?>(null) }
    var purify by rememberSaveable { mutableStateOf(false) }
    var amount by rememberSaveable { mutableStateOf(DivineRules.DEFAULT_CORRUPTION_GAIN.toString()) }
    val raw = amount.toIntOrNull()
    val delta = if (purify) -(raw ?: 0) else raw ?: 0
    val projected = character.applyDivineCorruption(sourceTier, sourceId, delta).corruption.current
    val valid = raw != null && raw in 1..100
    DivineEditorDialog(
        title = R.string.character_divine_resolve_corruption,
        onDismiss = onDismiss,
        onApply = { onChange { it.applyDivineCorruption(sourceTier, sourceId, delta) } },
        canApply = valid,
    ) {
        CorruptionModeChoices(
            purify = purify,
            onModeChange = { nextPurify ->
                purify = nextPurify
                amount = defaultCorruptionAmount(nextPurify)
            },
        )
        if (!purify) {
            CorruptionSourcePicker(
                sourceId = sourceId,
                sourceName = sourceName,
                sourceTier = sourceTier,
                deities = deities,
                onSelectDeity = { deity ->
                    sourceId = deity?.id.orEmpty()
                    sourceName = deity?.name.orEmpty()
                    sourceTier = deity?.tier
                },
                onSelectTier = { sourceTier = it },
            )
        }
        DivineNumberField(R.string.character_divine_amount, amount, maximum = 100) { amount = it }
        if (valid) {
            Text(stringResource(R.string.character_divine_corruption_preview, character.corruption.current, projected))
        }
    }
}

private fun defaultCorruptionAmount(purify: Boolean): String =
    (if (purify) -DivineRules.DEFAULT_CORRUPTION_PURIFICATION else DivineRules.DEFAULT_CORRUPTION_GAIN).toString()

@Composable
private fun CorruptionModeChoices(
    purify: Boolean,
    onModeChange: (Boolean) -> Unit,
) {
    DivineChoices(
        values = listOf(false, true),
        selected = purify,
        label = { if (it) stringResource(R.string.character_divine_purify) else stringResource(R.string.character_divine_gain) },
        onSelect = onModeChange,
    )
}

@Composable
private fun CorruptionSourcePicker(
    sourceId: String,
    sourceName: String,
    sourceTier: DivineTier?,
    deities: List<DeityOption>,
    onSelectDeity: (DeityOption?) -> Unit,
    onSelectTier: (DivineTier?) -> Unit,
) {
    Column {
        DivineDeityPicker(
            title = R.string.character_divine_source,
            selectedId = sourceId,
            fallbackName = sourceName,
            deities = deities,
            onSelect = onSelectDeity,
        )
        if (sourceId.isBlank()) {
            DivineChoices(
                values = listOf(null) + DivineTier.entries,
                selected = sourceTier,
                label = { it?.label ?: stringResource(R.string.character_divine_unknown_source) },
                onSelect = onSelectTier,
            )
        }
    }
}

@Composable
private fun DivineDeityPicker(
    title: Int,
    selectedId: String,
    fallbackName: String,
    deities: List<DeityOption>,
    onSelect: (DeityOption?) -> Unit,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val selected = deities.firstOrNull { it.id == selectedId }
    val currentLabel = selected?.name
        ?: fallbackName.takeIf(String::isNotBlank)
        ?: selectedId.takeIf(String::isNotBlank)
        ?: stringResource(R.string.character_divine_no_deity)

    SdoOutlinedButton(
        onClick = { choosing = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("character_divine_deity_picker"),
    ) {
        Column(Modifier.weight(1f)) {
            SdoMetadataText(stringResource(title).uppercase(), color = DivinePinkAccent)
            Text(currentLabel, color = MaterialTheme.colorScheme.onSurface)
        }
        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }

    if (choosing) {
        DivineDeityPickerDialog(
            title = title,
            selectedId = selectedId,
            deities = deities,
            onDismiss = { choosing = false },
            onSelect = { option ->
                onSelect(option)
                choosing = false
            },
        )
    }
}

@Composable
private fun DivineDeityPickerDialog(
    title: Int,
    selectedId: String,
    deities: List<DeityOption>,
    onDismiss: () -> Unit,
    onSelect: (DeityOption?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = filterDeityOptions(deities, query)
    val dismissDialog = {
        query = ""
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = dismissDialog,
        title = { Text(stringResource(title).uppercase()) },
        text = {
            Column {
                HudTextField(
                    label = stringResource(R.string.race_picker_search),
                    value = query,
                    modifier = Modifier.fillMaxWidth(),
                    onValue = { query = it },
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp).padding(top = 8.dp),
                ) {
                    item(key = "none") {
                        DeityPickerNoneRow(
                            selected = selectedId.isBlank(),
                            onClick = {
                                query = ""
                                onSelect(null)
                            },
                        )
                    }
                    items(filtered, key = DeityOption::id) { option ->
                        DeityPickerOptionRow(
                            option = option,
                            selected = option.id == selectedId,
                            onClick = {
                                query = ""
                                onSelect(option)
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            SdoTextButton(onClick = dismissDialog) {
                Text(stringResource(R.string.character_divine_cancel))
            }
        },
    )
}

private fun filterDeityOptions(deities: List<DeityOption>, query: String): List<DeityOption> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return deities
    return deities.filter {
        it.name.contains(trimmed, ignoreCase = true) ||
            it.subtitle.contains(trimmed, ignoreCase = true)
    }
}

@Composable
private fun DeityPickerNoneRow(
    selected: Boolean,
    onClick: () -> Unit,
) {
    SdoInsetCard(
        modifier = Modifier
            .padding(vertical = 3.dp)
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        accent = if (selected) DivinePinkAccent else MaterialTheme.colorScheme.outlineVariant,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.character_divine_no_deity), Modifier.weight(1f))
            SdoRadioButton(selected = selected, onClick = null)
        }
    }
}

@Composable
private fun DeityPickerOptionRow(
    option: DeityOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    SdoInsetCard(
        modifier = Modifier
            .padding(vertical = 3.dp)
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        accent = if (selected) DivinePinkAccent else MaterialTheme.colorScheme.outlineVariant,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(option.name)
                SdoMetadataText(
                    option.subtitle,
                    color = if (option.isCampaignCharacter) DivinePinkAccent else MaterialTheme.colorScheme.secondary,
                )
            }
            SdoRadioButton(selected = selected, onClick = null)
        }
    }
}

@Composable
private fun <T> DivineChoices(
    values: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    SdoResponsiveGrid(values, maxColumns = 2) { choice, modifier ->
        SdoFilterChip(label(choice), choice == selected, { onSelect(choice) }, modifier)
    }
}

@Composable
private fun DivineField(label: Int, value: String, onChange: (String) -> Unit) {
    SdoField(stringResource(label), value, onChange, Modifier.fillMaxWidth(), multiline = true)
}

@Composable
private fun DivineNumberField(label: Int, value: String, maximum: Int = Int.MAX_VALUE, onChange: (String) -> Unit) {
    SdoField(
        label = stringResource(label),
        value = value,
        onValueChange = { if (it.isEmpty() || it.toIntOrNull()?.let { num -> num in 0..maximum } == true) onChange(it) },
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}
