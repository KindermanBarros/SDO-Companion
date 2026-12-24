package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.catalog.toMysticAbility
import com.kinderman.sdo.domain.catalog.toStructuredPower
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.AbilityKind
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.NarrativeSourceId
import com.kinderman.sdo.domain.model.PowerSourceType
import com.kinderman.sdo.domain.model.Source
import com.kinderman.sdo.domain.model.SourceKind
import com.kinderman.sdo.domain.model.SpendableResource
import com.kinderman.sdo.domain.model.allCanonicalAbilitiesSafely
import com.kinderman.sdo.domain.model.allowsMechanicalEditing
import com.kinderman.sdo.domain.model.derivedDivineEffects
import com.kinderman.sdo.domain.model.toCanonicalAbility
import com.kinderman.sdo.domain.model.withAddedAsh
import com.kinderman.sdo.domain.model.withRemovedCanonicalAbility
import com.kinderman.sdo.domain.model.withUpdatedCanonicalAbility
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.sdoClickable

@Composable
fun AbilitySection(
    character: Character,
    catalog: List<CatalogEntry>,
    kinds: Set<AbilityKind>,
    enabled: Boolean,
    onChange: (Character) -> Unit,
    modifier: Modifier = Modifier,
) {
    var createdId by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var selecting by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val abilities = character.allCanonicalAbilitiesSafely().filter { it.kind in kinds }
    val powersOnly = kinds == setOf(AbilityKind.POWER)
    val sectionIndex = if (powersOnly) "08" else "09"
    val sectionTitle = if (powersOnly) "Poderes" else "Magias // Runas // Cinzas"
    val selectLabel = if (powersOnly) "Selecionar poder" else "Selecionar místico"
    val createLabel = if (powersOnly) "+ CRIAR PODER" else "+ CRIAR EFEITO MÍSTICO"
    val pickerTitle = if (powersOnly) "SELECIONAR PODER" else "CATÁLOGO MÍSTICO"

    TechPanel(modifier = modifier, accent = MaterialTheme.colorScheme.primary) {
        SectionHeader(sectionIndex, sectionTitle)
        abilities.forEach { ability ->
            key(ability.id) {
                AbilityEditor(character, ability, kinds, enabled, onChange, initiallyExpanded = ability.id == createdId)
            }
        }
        AbilitySectionActions(
            selectLabel = selectLabel,
            createLabel = createLabel,
            canSelect = enabled && catalog.isNotEmpty(),
            enabled = enabled,
            onSelectClick = { selecting = true },
            onCreateClick = {
                val ability = createManualAbility(character, kinds)
                createdId = ability.id
                onChange(character.copy(abilities = character.allCanonicalAbilitiesSafely() + ability))
            },
        )
    }
    if (selecting) {
        CatalogPickerDialog(
            title = pickerTitle,
            entries = catalog,
            onDismiss = { selecting = false },
            groupAshVariants = !powersOnly,
        ) { entry ->
            applyCatalogAbilitySelection(character, entry).onSuccess { updated ->
                onChange(updated)
                selecting = false
            }.onFailure { error ->
                android.widget.Toast.makeText(
                    context,
                    error.message ?: "Entrada inválida no catálogo.",
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
}

@Composable
private fun AbilitySectionActions(
    selectLabel: String,
    createLabel: String,
    canSelect: Boolean,
    enabled: Boolean,
    onSelectClick: () -> Unit,
    onCreateClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AddButton(selectLabel, canSelect, onClick = onSelectClick)
        SdoTextButton(
            onClick = onCreateClick,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(createLabel)
        }
    }
}

private fun createManualAbility(character: Character, kinds: Set<AbilityKind>): Ability {
    val kind = kinds.firstOrNull() ?: AbilityKind.POWER
    val usesPillars = kind == AbilityKind.POWER && character.derivedDivineEffects().usesConceptualPillars
    val cost = if (usesPillars) {
        AbilityCost.PowerCost(1, SpendableResource.PD, isDivineOrLuckBased = true)
    } else {
        defaultAbilityCost(kind)
    }
    val name = if (usesPillars) "Novo Ato ou Capacidade Divina" else "Nova habilidade"
    return Ability(
        name = name,
        kind = kind,
        source = Source.narrative(NarrativeSourceId("manual")),
        cost = cost,
    )
}

private fun applyCatalogAbilitySelection(character: Character, entry: CatalogEntry): Result<Character> = runCatching {
    val ability = when (entry.kind) {
        CatalogKind.POWER -> entry.toStructuredPower(PowerSourceType.NARRATIVE, entry.id).toCanonicalAbility()
        else -> entry.toMysticAbility(character).toCanonicalAbility()
    }
    if (entry.kind == CatalogKind.ASH) {
        character.withAddedAsh(entry.toMysticAbility(), doses = 1, initialCreation = character.isInCreation)
    } else {
        character.copy(abilities = character.allCanonicalAbilitiesSafely() + ability)
    }
}

@Composable
private fun AbilityEditor(
    character: Character,
    ability: Ability,
    allowedKinds: Set<AbilityKind>,
    enabled: Boolean,
    onChange: (Character) -> Unit,
    initiallyExpanded: Boolean,
) {
    val published = ability.definition != null
    var expanded by rememberSaveable(ability.id) { mutableStateOf(initiallyExpanded) }
    val isRacial = ability.source?.kind == SourceKind.Race
    val mechanicsEditable = enabled && ability.allowsMechanicalEditing
    var nameDraft by rememberSaveable(ability.id, ability.name) { mutableStateOf(ability.name) }
    fun update(value: Ability) = onChange(character.withUpdatedCanonicalAbility(value))

    SdoInsetCard(contentPadding = 12.dp) {
        AbilityCardHeader(
            ability = ability,
            expanded = expanded,
            enabled = enabled,
            isRacial = isRacial,
            onToggleExpand = { expanded = !expanded },
            onRemove = { onChange(character.withRemovedCanonicalAbility(ability.id)) },
        )
        SdoMetadataText(
            ability.compactSummary(),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelSmall,
        )
        if (isRacial) {
            SdoMetadataText(
                "PODER RACIAL // VINCULADO À RAÇA",
                color = MaterialTheme.colorScheme.tertiary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (!expanded) {
            Text(
                ability.effect.ifBlank { "Sem descrição." },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
            )
            return@SdoInsetCard
        }
        CollaborativeSheetField("abilities/${ability.id}/name", "Nome", nameDraft, enabled = mechanicsEditable) { value ->
            nameDraft = value
            if (value.isNotBlank()) update(ability.copy(name = value))
        }
        AbilityChannelingRow(ability, mechanicsEditable, ::update)
        AbilityMechanicsFields(ability, allowedKinds, mechanicsEditable, ::update)
        AbilityCostAndTriggerFields(ability, mechanicsEditable, ::update)
        CollaborativeSheetField(
            "abilities/${ability.id}/effect",
            "Descrição",
            ability.effect,
            multiline = true,
            enabled = mechanicsEditable,
        ) {
            update(ability.copy(effect = it))
        }
        AbilityOperationsSection(ability, published, isRacial, enabled, mechanicsEditable, ::update)
    }
}

@Composable
private fun AbilityCardHeader(
    ability: Ability,
    expanded: Boolean,
    enabled: Boolean,
    isRacial: Boolean,
    onToggleExpand: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().sdoClickable(onClick = onToggleExpand),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            SdoMetadataText(
                text = ability.kind.label.uppercase(),
                color = MaterialTheme.colorScheme.secondary,
            )
            SdoCardTitle(
                text = ability.name.ifBlank { "Habilidade sem nome" },
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Icon(
            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            if (expanded) "Recolher ${ability.name}" else "Expandir ${ability.name}",
        )
        RemoveButton(
            enabled && !isRacial,
            if (isRacial) "Poder racial não pode ser removido" else "Remover habilidade",
            onClick = onRemove,
        )
    }
}
