package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.kinderman.sdo.domain.creation.AptitudeEditLimits
import com.kinderman.sdo.domain.model.AttributeValue
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.agilityLimitBreakdown
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.SdoSectionHeaderWithInfo
import com.kinderman.sdo.feature.character.R
import com.kinderman.sdo.ui.sdoClickable

@Composable
fun AttributeSection(
    character: Character,
    enabled: Boolean,
    onChange: (Character) -> Unit,
    modifier: Modifier = Modifier,
    showAttributes: Boolean = true,
    showBasicKnowledges: Boolean = true,
) {
    val limits = AptitudeEditLimits(character)
    TechPanel(modifier = modifier, accent = MaterialTheme.colorScheme.outlineVariant) {
        SdoSectionHeaderWithInfo(
            index = "04",
            title = "Atributos e conhecimentos",
            infoTitle = stringResource(R.string.aptitudes_attribute_help_title),
            infoItems = emptyList(),
            infoSummary = stringResource(R.string.aptitudes_attribute_help),
        )
        character.attributes.forEachIndexed { attributeIndex, attribute ->
            AttributeEditor(
                character, attribute, limits, enabled, showAttributes, showBasicKnowledges,
            ) { updated ->
                onChange(character.copy(attributes = character.attributes.replace(attributeIndex, updated)))
            }
            if (attributeIndex != character.attributes.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun AttributeEditor(
    character: Character,
    attribute: AttributeValue,
    limits: AptitudeEditLimits,
    enabled: Boolean,
    showAttributes: Boolean,
    showBasicKnowledges: Boolean,
    onValue: (AttributeValue) -> Unit,
) {
    val creationMode = character.isInCreation
    var expanded by rememberSaveable(character.id, attribute.acronym) { mutableStateOf(creationMode) }
    val calculation = character.attributeCalculation(attribute.acronym)
    val bonuses = attributeBonusLabels(calculation)
    SdoInsetCard(contentPadding = 9.dp, verticalSpacing = 6.dp) {
        AttributeEditorHeader(
            attribute = attribute,
            total = calculation.total,
            expanded = expanded,
            onToggle = { expanded = !expanded },
        )
        AttributeBonusSummary(bonuses = bonuses)
        if (attribute.acronym.equals("AGI", true)) {
            AgilityLimitDetails(character = character, calculation = calculation)
        }
        if (expanded) {
            if (showAttributes) {
                AttributeBaseValueField(
                    attribute = attribute,
                    limits = limits,
                    enabled = enabled,
                    onValue = onValue,
                )
            }
            if (showBasicKnowledges) {
                AttributeBasicKnowledgeList(
                    character = character,
                    attribute = attribute,
                    limits = limits,
                    enabled = enabled,
                    onValue = onValue,
                )
            }
        }
    }
}

private fun attributeBonusLabels(calculation: com.kinderman.sdo.domain.model.CalculatedValue): List<String> = buildList {
    if (calculation.adjustment != 0) add("Ajuste da ficha ${calculation.adjustment.signed()}")
    addAll(
        calculation.modifiers
            .filter { it.value != 0 && !it.label.startsWith("LA —") }
            .map { "${it.label} [${it.sourceType.name}] ${it.value.signed()}" },
    )
}

@Composable
private fun AttributeEditorHeader(
    attribute: AttributeValue,
    total: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().sdoClickable(onClick = onToggle),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            AdaptiveSingleLineText("${attribute.acronym} // ${attribute.name.uppercase()}", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
            AdaptiveSingleLineText("VALOR TOTAL // $total", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
        Icon(
            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            if (expanded) "Recolher atributo" else "Expandir atributo",
        )
    }
}

@Composable
private fun AttributeBonusSummary(bonuses: List<String>) {
    AdaptiveSingleLineText(
        text = if (bonuses.isNotEmpty()) "BÔNUS APLICADOS: ${bonuses.joinToString(" // ")}" else "BÔNUS APLICADOS: NENHUM",
        color = if (bonuses.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelSmall,
    )
}

@Composable
private fun AgilityLimitDetails(
    character: Character,
    calculation: com.kinderman.sdo.domain.model.CalculatedValue,
) {
    val limit = character.agilityLimitBreakdown()
    val contributions = limit.contributions.joinToString(
        prefix = if (limit.contributions.isEmpty()) "" else " // ",
    ) { "${it.label}: ${it.value}" }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AdaptiveSingleLineText(
            "LA // ${limit.total ?: "SEM LIMITE"}$contributions",
            color = if (limit.total != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
        calculation.modifiers.firstOrNull { it.label.startsWith("LA —") }?.let { penalty ->
            AdaptiveSingleLineText(
                "PENALIDADE APLICADA // ${penalty.label} ${penalty.value.signed()}",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun AttributeBaseValueField(
    attribute: AttributeValue,
    limits: AptitudeEditLimits,
    enabled: Boolean,
    onValue: (AttributeValue) -> Unit,
) {
    val values = limits.attributeValues(attribute)
    ChoiceField("Valor", (attribute.value + values.first).coerceIn(values), values.toList(), enabled) {
        onValue(attribute.copy(value = it - values.first))
    }
}

@Composable
private fun AttributeBasicKnowledgeList(
    character: Character,
    attribute: AttributeValue,
    limits: AptitudeEditLimits,
    enabled: Boolean,
    onValue: (AttributeValue) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        attribute.skills.forEachIndexed { index, skill ->
            AttributeBasicKnowledgeRow(
                character = character,
                attributeAcronym = attribute.acronym,
                skill = skill,
                limits = limits,
                enabled = enabled,
                onSkillValue = { value ->
                    onValue(attribute.copy(skills = attribute.skills.replace(index, skill.copy(value = value))))
                },
            )
        }
    }
}

@Composable
private fun AttributeBasicKnowledgeRow(
    character: Character,
    attributeAcronym: String,
    skill: com.kinderman.sdo.domain.model.SkillValue,
    limits: AptitudeEditLimits,
    enabled: Boolean,
    onSkillValue: (Int) -> Unit,
) {
    val skillCalculation = character.basicKnowledgeCalculation(attributeAcronym, skill.name)
    val skillBonuses = buildList {
        if (skillCalculation.adjustment != 0) add("Ajuste ${skillCalculation.adjustment.signed()}")
        addAll(skillCalculation.modifiers.filter { it.value != 0 }.map { "${it.label} [${it.sourceType.name}] ${it.value.signed()}" })
    }
    val maximum = limits.knowledgeBaseMaximum(skill.value)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TwoFields(
            first = { modifier -> Column(modifier) {
                AdaptiveSingleLineText(skill.name.uppercase(), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
                AdaptiveSingleLineText("TOTAL ${skillCalculation.total}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            } },
            second = { modifier ->
                ChoiceField("Base", skill.value.coerceIn(0, maximum), (0..maximum).toList(), enabled, modifier, onValue = onSkillValue)
            },
        )
        if (skillBonuses.isNotEmpty()) {
            AdaptiveSingleLineText(
                "Bônus aplicados: ${skillBonuses.joinToString(" // ")}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
