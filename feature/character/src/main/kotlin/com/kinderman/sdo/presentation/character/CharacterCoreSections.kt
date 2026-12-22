package com.kinderman.sdo.presentation.character

import com.kinderman.sdo.ui.sdoClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.kinderman.sdo.ui.SdoIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.derivedDivineEffects
import com.kinderman.sdo.domain.model.withDivineCorruption
import com.kinderman.sdo.domain.model.withCorrectedDestiny
import com.kinderman.sdo.domain.model.ResourceValue
import com.kinderman.sdo.domain.catalog.withRaceSelection
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.TechPanel

@Composable
internal fun IdentitySection(
    character: Character,
    catalog: List<CatalogEntry>,
    enabled: Boolean,
    onOpenPhotoPicker: () -> Unit = {},
    onChange: (Character) -> Unit,
) {
    var selectingRace by rememberSaveable(character.id) { mutableStateOf(false) }
    var selectingLevel by remember { mutableStateOf(false) }
    TechPanel {
        SectionHeader("01", "Identidade")
        if (enabled) {
            com.kinderman.sdo.ui.SdoOutlinedButton(
                onClick = onOpenPhotoPicker,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("ALTERAR IMAGEM DO PERSONAGEM")
            }
        }
        CollaborativeSheetField("identity/name", "Nome", character.name, enabled = enabled) { onChange(character.copy(name = it)) }
        SdoInsetCard(contentPadding = 10.dp, verticalSpacing = 4.dp) {
            Text("RAÇA // ${character.race.ifBlank { "NÃO SELECIONADA" }}", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            Text("SUB-RAÇA // ${character.subRace.ifBlank { "NENHUMA" }}", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
        }
        AddButton("Selecionar raça, sub-raça e poderes", enabled) { selectingRace = true }
        CollaborativeSheetField("identity/occupation", "Ocupação", character.occupation, enabled = enabled) { onChange(character.copy(occupation = it)) }
        IntegerField("Dinheiro", character.money, enabled) { value ->
            onChange(character.copy(money = value.coerceAtLeast(0)))
        }
        TwoFields(
            { IntegerField("Altura (cm)", character.height.toIntOrNull() ?: 0, enabled, it) { value -> onChange(character.copy(height = value.coerceAtLeast(0).toString())) } },
            { IntegerField("Idade", character.age.toIntOrNull() ?: 0, enabled, it) { value -> onChange(character.copy(age = value.coerceAtLeast(0).toString())) } },
        )
        ChoiceField("Gênero", character.sex.takeIf { it in listOf("Masculino", "Feminino", "N/A") } ?: "N/A", listOf("Masculino", "Feminino", "N/A"), enabled) {
            onChange(character.copy(sex = it))
        }
        if (character.isInCreation) Text("NÍVEL 1", color = MaterialTheme.colorScheme.primary) else Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SdoIconButton(onClick = { onChange(character.copy(level = (character.level - 1).coerceAtLeast(1))) }, enabled = enabled && character.level > 1) {
                Icon(Icons.Default.Remove, "Diminuir nível")
            }
            Text("NÍVEL ${character.level}", color = MaterialTheme.colorScheme.primary)
            SdoIconButton(onClick = { selectingLevel = true }, enabled = enabled) { Icon(Icons.Default.Add, "Aumentar nível") }
        }
    }
    if (selectingRace) RacePickerDialog(character, { selectingRace = false }) { race, subRace, attribute, basePowers, subRacePower ->
        onChange(character.withRaceSelection(race, subRace, attribute, basePowers, subRacePower))
        selectingRace = false
    }
    if (selectingLevel) LevelProgressionDialog(character, catalog, { selectingLevel = false }) {
        onChange(it)
        selectingLevel = false
    }
}

@Composable
internal fun ResourceSection(character: Character, enabled: Boolean, onChange: (Character) -> Unit) {
    val conceptual = character.derivedDivineEffects().usesConceptualPillars
    TechPanel(accent = MaterialTheme.colorScheme.primary) {
        SectionHeader("02", "Recursos")
        if (!conceptual) {
            CalculatedResourceEditor(
                label = "VIDA",
                formula = "10 + VITALIDADE",
                resource = character.life,
                base = character.lifeBase,
                maximum = character.lifeMaximum,
                accent = MaterialTheme.colorScheme.secondary,
                enabled = enabled,
            ) { onChange(character.copy(life = it)) }
            CalculatedResourceEditor(
                label = "SANIDADE",
                formula = "10 + SANIDADE",
                resource = character.sanity,
                base = character.sanityBase,
                maximum = character.sanityMaximum,
                accent = MaterialTheme.colorScheme.secondary,
                enabled = enabled,
            ) { onChange(character.copy(sanity = it)) }
            CalculatedResourceEditor(
                label = "ARCANO",
                formula = "POD + ARCANO",
                resource = character.arcane,
                base = character.arcaneBase,
                maximum = character.arcaneMaximum,
                accent = MaterialTheme.colorScheme.secondary,
                enabled = enabled,
            ) { onChange(character.copy(arcane = it)) }
            CalculatedResourceEditor(
                label = "ENERGIA",
                formula = "VIG + ENERGIA",
                resource = character.energy,
                base = character.energyBase,
                maximum = character.energyMaximum,
                accent = MaterialTheme.colorScheme.secondary,
                enabled = enabled,
            ) { onChange(character.copy(energy = it)) }
        }
        ManualResourceEditor("DESTINO", character.destiny.copy(maximum = character.destinyMaximum), MaterialTheme.colorScheme.secondary, enabled, fixedMaximum = character.destinyMaximum) {
            onChange(character.withCorrectedDestiny(it))
        }
        if (!conceptual) {
            ManualResourceEditor("EXAUSTÃO", character.exhaustion, MaterialTheme.colorScheme.error, enabled) { onChange(character.copy(exhaustion = it)) }
        }
        ManualResourceEditor("CORRUPÇÃO DIVINA (%)", character.corruption.copy(maximum = 100), MaterialTheme.colorScheme.tertiary, enabled, fixedMaximum = 100) {
            onChange(character.withDivineCorruption(it))
        }
    }
}

@Composable
private fun CalculatedResourceEditor(
    label: String,
    formula: String,
    resource: ResourceValue,
    base: Int,
    maximum: Int,
    accent: Color,
    enabled: Boolean,
    onValue: (ResourceValue) -> Unit,
) {
    var expanded by rememberSaveable(label) { mutableStateOf(false) }
    SdoInsetCard(accent = accent) {
        Row(Modifier.fillMaxWidth().sdoClickable { expanded = !expanded }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                ResourceSummary(resource.current, maximum, accent)
            }
            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (expanded) "Recolher $label" else "Expandir $label", tint = accent)
        }
        if (expanded) {
            Text("CÁLCULO // $formula = $base", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            ResourceCurrentControls(label, resource.current, maximum, accent, enabled) { onValue(resource.copy(current = it)) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SdoIconButton(enabled = enabled && resource.adjustment > -base, onClick = { onValue(resource.copy(adjustment = resource.adjustment - 1)) }) {
                    Icon(Icons.Default.Remove, "Diminuir ajuste de $label", tint = accent)
                }
                Text("AJUSTE ${resource.adjustment.signed()}", color = accent)
                SdoIconButton(enabled = enabled, onClick = { onValue(resource.copy(adjustment = resource.adjustment + 1)) }) {
                    Icon(Icons.Default.Add, "Aumentar ajuste de $label", tint = accent)
                }
            }
            Text("BASE $base // AJUSTE ${resource.adjustment.signed()} // TOTAL $maximum", color = accent, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun ManualResourceEditor(
    label: String,
    resource: ResourceValue,
    accent: Color,
    enabled: Boolean,
    fixedMaximum: Int? = null,
    onValue: (ResourceValue) -> Unit,
) {
    var expanded by rememberSaveable(label) { mutableStateOf(false) }
    SdoInsetCard(accent = accent, verticalSpacing = 6.dp) {
        val maximum = fixedMaximum ?: resource.maximum.coerceAtLeast(0)
        Row(Modifier.fillMaxWidth().sdoClickable { expanded = !expanded }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                ResourceSummary(resource.current, maximum, accent)
            }
            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (expanded) "Recolher $label" else "Expandir $label", tint = accent)
        }
        if (expanded) {
            ResourceCurrentControls(label, resource.current, maximum, accent, enabled) { onValue(resource.copy(current = it, maximum = maximum)) }
            if (fixedMaximum == null) ChoiceField("Máximo", maximum.coerceIn(0, 100), (0..100).toList(), enabled) {
                onValue(resource.copy(current = resource.current.coerceAtMost(it), maximum = it))
            } else Text("MÁXIMO FIXO // $fixedMaximum", color = accent, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun ResourceSummary(current: Int, maximum: Int, accent: Color) {
    val safeMaximum = maximum.coerceAtLeast(0)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column {
            Text("ATUAL", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text(current.coerceAtLeast(0).toString(), color = if (current > safeMaximum) MaterialTheme.colorScheme.error else accent, style = MaterialTheme.typography.titleLarge)
        }
        Column {
            Text("MÁXIMO", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text(safeMaximum.toString(), color = accent, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
internal fun ResourceCurrentControls(label: String, current: Int, maximum: Int, accent: Color, enabled: Boolean, onCurrent: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        SdoIconButton(enabled = enabled && current > 0, onClick = { onCurrent((current - 1).coerceAtLeast(0)) }) {
            Icon(Icons.Default.Remove, "Diminuir $label", tint = accent)
        }
        val options = (0..maximum).toList()
        ChoiceField("Atual", current.coerceAtLeast(0), if (current > maximum) options + current else options, enabled, Modifier.weight(1f)) {
            onCurrent(it)
        }
        SdoIconButton(enabled = enabled && current < maximum, onClick = { onCurrent((current + 1).coerceAtMost(maximum)) }) {
            Icon(Icons.Default.Add, "Aumentar $label", tint = accent)
        }
    }
}

@Composable
internal fun TraitSection(character: Character, enabled: Boolean, onChange: (Character) -> Unit) {
    val hasTraits = character.positiveTraits.any(String::isNotBlank) || character.negativeTraits.any(String::isNotBlank)
    var editing by rememberSaveable(character.id) { mutableStateOf(!hasTraits) }
    val showEditor = enabled && editing
    TechPanel(accent = MaterialTheme.colorScheme.error) {
        SectionShowcaseHeader(
            index = "03",
            title = "Traços",
            subtitle = "TRAÇOS DO PERSONAGEM",
            editing = editing,
            enabled = enabled,
            onToggle = { editing = !editing },
        )
        if (showEditor) {
            TraitList("Positivos", character.positiveTraits, enabled) { onChange(character.copy(positiveTraits = it)) }
            TraitList("Negativos", character.negativeTraits, enabled) { onChange(character.copy(negativeTraits = it)) }
        } else {
            TraitReadOnlyShowcase(character)
        }
    }
}

@Composable
private fun TraitReadOnlyShowcase(character: Character) {
    val positives = character.positiveTraits.map(String::trim).filter(String::isNotEmpty)
    val negatives = character.negativeTraits.map(String::trim).filter(String::isNotEmpty)
    SdoInsetCard(contentPadding = 12.dp, verticalSpacing = 10.dp) {
        TraitShowcaseGroup("POSITIVOS", positives, MaterialTheme.colorScheme.primary)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        TraitShowcaseGroup("NEGATIVOS", negatives, MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun TraitShowcaseGroup(title: String, items: List<String>, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        com.kinderman.sdo.ui.SdoMetadataText(title, color = accent)
        if (items.isEmpty()) {
            Text("Nenhum traço registrado.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        } else {
            items.forEachIndexed { index, trait ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${(index + 1).toString().padStart(2, '0')}.",
                        color = accent,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = trait,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TraitList(title: String, values: List<String>, enabled: Boolean, onValues: (List<String>) -> Unit) {
    Text(title.uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
    values.forEachIndexed { index, value ->
        Row(Modifier.fillMaxWidth()) {
            SheetTextField("Traço ${index + 1}", value, Modifier.weight(1f), enabled = enabled, fieldKey = "traits/$title/$index") { onValues(values.replace(index, it)) }
            RemoveButton(enabled, "Remover traço") { onValues(values.filterIndexed { itemIndex, _ -> itemIndex != index }) }
        }
    }
    AddButton("Adicionar traço", enabled) { onValues(values + "") }
}
