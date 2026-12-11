package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.catalog.toMysticAbility
import com.kinderman.sdo.domain.catalog.toStructuredPower
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.AbilityKind
import com.kinderman.sdo.domain.model.ActiveModifier
import com.kinderman.sdo.domain.model.Attribute
import com.kinderman.sdo.domain.model.BonusTarget
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.ConditionKind
import com.kinderman.sdo.domain.model.ConditionPayload
import com.kinderman.sdo.domain.model.DamageType
import com.kinderman.sdo.domain.model.DiceOrNumber
import com.kinderman.sdo.domain.model.Duration
import com.kinderman.sdo.domain.model.DurationKind
import com.kinderman.sdo.domain.model.EffectOperation
import com.kinderman.sdo.domain.model.EffectOperationKind
import com.kinderman.sdo.domain.model.Execution
import com.kinderman.sdo.domain.model.ExecutionKind
import com.kinderman.sdo.domain.model.ExecutionTimeUnit
import com.kinderman.sdo.domain.model.ItemInstanceId
import com.kinderman.sdo.domain.model.MechanicalEffect
import com.kinderman.sdo.domain.model.NarrativeSourceId
import com.kinderman.sdo.domain.model.PassiveState
import com.kinderman.sdo.domain.model.PowerData
import com.kinderman.sdo.domain.model.PowerSourceType
import com.kinderman.sdo.domain.model.RangeBand
import com.kinderman.sdo.domain.model.RangeSpec
import com.kinderman.sdo.domain.model.Source
import com.kinderman.sdo.domain.model.SourceKind
import com.kinderman.sdo.domain.model.SpendableResource
import com.kinderman.sdo.domain.model.TimedExecution
import com.kinderman.sdo.domain.model.TriggerSpec
import com.kinderman.sdo.domain.model.allCanonicalAbilitiesSafely
import com.kinderman.sdo.domain.model.derivedDivineEffects
import com.kinderman.sdo.domain.model.toCanonicalAbility
import com.kinderman.sdo.domain.model.withAddedAsh
import com.kinderman.sdo.domain.model.withKind
import com.kinderman.sdo.domain.model.withRemovedCanonicalAbility
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoSwitch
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
        abilities.forEach { ability -> AbilityEditor(character, ability, kinds, enabled, onChange) }
        AbilitySectionActions(
            selectLabel = selectLabel,
            createLabel = createLabel,
            canSelect = enabled && catalog.isNotEmpty(),
            enabled = enabled,
            onSelectClick = { selecting = true },
            onCreateClick = {
                val ability = createManualAbility(character, kinds)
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
        defaultCost(kind)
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
) {
    val published = ability.definition != null
    var expanded by rememberSaveable(ability.id) { mutableStateOf(false) }
    val isRacial = ability.source?.kind == SourceKind.Race
    val mechanicsEditable = enabled && !published && !isRacial
    var nameDraft by rememberSaveable(ability.id, ability.name) { mutableStateOf(ability.name) }
    fun update(value: Ability) = onChange(
        character.copy(
            abilities = character.allCanonicalAbilitiesSafely().map {
                if (it.id == ability.id) value.copy(revision = ability.revision + 1) else it
            },
        ),
    )

    SdoInsetCard(contentPadding = 12.dp) {
        AbilityCardHeader(
            ability = ability,
            expanded = expanded,
            enabled = enabled,
            isRacial = isRacial,
            onToggleExpand = { expanded = !expanded },
            onRemove = { onChange(character.withRemovedCanonicalAbility(ability.id)) },
        )
        if (ability.kind != AbilityKind.POWER) {
            SdoCardTitle(ability.name, style = MaterialTheme.typography.titleMedium)
        }
        SdoMetadataText(ability.compactSummary(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        if (isRacial) {
            SdoMetadataText("PODER RACIAL // VINCULADO À RAÇA", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelSmall)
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
        CollaborativeSheetField("abilities/${ability.id}/effect", "Descrição", ability.effect, multiline = true, enabled = mechanicsEditable) {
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

@Composable
private fun AbilityChannelingRow(
    ability: Ability,
    mechanicsEditable: Boolean,
    onUpdate: (Ability) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {}
            .testTag("ability_channeling_" + ability.id),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.sustained_channeling_label), Modifier.weight(1f))
        SdoSwitch(
            checked = ability.duration?.requiresChanneling == true,
            enabled = mechanicsEditable && ability.execution.kind != ExecutionKind.Passive,
            onCheckedChange = { required ->
                onUpdate(ability.copy(duration = (ability.duration ?: Duration(DurationKind.Scene)).copy(requiresChanneling = required)))
            },
        )
    }
}

@Composable
private fun AbilityMechanicsFields(
    ability: Ability,
    allowedKinds: Set<AbilityKind>,
    mechanicsEditable: Boolean,
    onUpdate: (Ability) -> Unit,
) {
    val durationKind = ability.duration?.kind ?: DurationKind.Instant
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TwoFields(
            { field ->
                ChoiceField("Categoria", ability.kind, allowedKinds.toList(), mechanicsEditable, field, display = AbilityKind::label) { kind ->
                    onUpdate(ability.copy(kind = kind, cost = defaultCost(kind)))
                }
            },
            { field ->
                ChoiceField("Execução", ability.execution.kind, ExecutionKind.entries, mechanicsEditable, field, display = ExecutionKind::label) { kind ->
                    onUpdate(withUpdatedExecution(ability, kind))
                }
            },
        )
        if (ability.execution.kind != ExecutionKind.Passive) {
            TwoFields(
                { field ->
                    ChoiceField("Alcance", ability.range.band, RangeBand.entries, mechanicsEditable, field, display = RangeBand::label) {
                        onUpdate(ability.copy(range = RangeSpec(it)))
                    }
                },
                { field ->
                    ChoiceField("Duração", durationKind, DurationKind.entries, mechanicsEditable, field, display = DurationKind::label) { kind ->
                        onUpdate(ability.copy(duration = ability.duration.withKind(kind)))
                    }
                },
            )
        } else {
            ChoiceField("Alcance", ability.range.band, RangeBand.entries, mechanicsEditable, display = RangeBand::label) {
                onUpdate(ability.copy(range = RangeSpec(it)))
            }
        }
    }
}

@Composable
private fun AbilityCostAndTriggerFields(
    ability: Ability,
    mechanicsEditable: Boolean,
    onUpdate: (Ability) -> Unit,
) {
    val trigger = ability.mechanicalEffect?.trigger
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (ability.kind == AbilityKind.POWER) {
            val powerResources = listOf(SpendableResource.PE, SpendableResource.PD, SpendableResource.PS, SpendableResource.PV)
            val currentResource = (ability.cost as? AbilityCost.PowerCost)?.resource ?: SpendableResource.PE
            TwoFields(
                { field ->
                    ChoiceField(
                        "Recurso do custo",
                        currentResource,
                        powerResources,
                        mechanicsEditable,
                        field,
                        display = { res -> if (res == SpendableResource.PD) "PD (Destino / Divino)" else res.name },
                    ) { res ->
                        onUpdate(withUpdatedPowerResource(ability, res))
                    }
                },
                { field -> AbilityCostField(ability, mechanicsEditable && ability.execution.kind != ExecutionKind.Passive, field, onUpdate) },
            )
            ChoiceField("Gatilho", triggerLabel(trigger), triggerOptions, mechanicsEditable) { selected ->
                onUpdate(withUpdatedTrigger(ability, selected))
            }
        } else {
            TwoFields(
                { field -> AbilityCostField(ability, mechanicsEditable, field, onUpdate) },
                { field ->
                    ChoiceField("Gatilho", triggerLabel(trigger), triggerOptions, mechanicsEditable, field) { selected ->
                        onUpdate(withUpdatedTrigger(ability, selected))
                    }
                },
            )
        }
    }
}

@Composable
private fun AbilityOperationsSection(
    ability: Ability,
    published: Boolean,
    isRacial: Boolean,
    enabled: Boolean,
    mechanicsEditable: Boolean,
    onUpdate: (Ability) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("OPERAÇÕES ESTRUTURADAS", color = MaterialTheme.colorScheme.primary)
        ability.mechanicalEffect?.operations.orEmpty().forEachIndexed { index, operation ->
            AbilityOperationEditor(
                operation = operation,
                enabled = mechanicsEditable,
                update = { replacement ->
                    val effect = ability.mechanicalEffect!!
                    val operations = effect.operations.mapIndexed { current, value -> if (current == index) replacement else value }
                    onUpdate(ability.copy(mechanicalEffect = MechanicalEffect(operations, effect.usage, effect.trigger)))
                },
                remove = {
                    val effect = ability.mechanicalEffect!!
                    val operations = effect.operations.filterIndexed { current, _ -> current != index }
                    onUpdate(ability.copy(mechanicalEffect = operations.takeIf { it.isNotEmpty() }?.let { MechanicalEffect(it, effect.usage, effect.trigger) }))
                },
            )
        }
        if (!published && !isRacial) {
            AddButton("Adicionar operação", enabled) {
                val operations = ability.mechanicalEffect?.operations.orEmpty() + EffectOperation.Damage()
                onUpdate(ability.copy(mechanicalEffect = MechanicalEffect(operations, ability.mechanicalEffect?.usage, ability.mechanicalEffect?.trigger)))
            }
        }
        if (!published) {
            Text("Descrição não é interpretada como regra.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun shouldRestoreNonPassivePowerCost(ability: Ability, nextKind: ExecutionKind): Boolean {
    if (nextKind == ExecutionKind.Passive || ability.kind != AbilityKind.POWER) return false
    val powerCost = ability.cost as? AbilityCost.PowerCost
    return ability.cost.amount == 0 && powerCost?.resource != SpendableResource.PD
}

private fun withUpdatedExecution(ability: Ability, kind: ExecutionKind): Ability {
    val nextDuration = if (kind == ExecutionKind.Passive) null else (ability.duration ?: Duration(DurationKind.Instant))
    val nextCost = when {
        kind == ExecutionKind.Passive && ability.kind == AbilityKind.POWER -> abilityCostWithAmount(ability, 0)
        shouldRestoreNonPassivePowerCost(ability, kind) -> abilityCostWithAmount(ability, 1)
        else -> ability.cost
    }
    val nextPowerData = if (kind == ExecutionKind.Passive && ability.kind == AbilityKind.POWER) {
        (ability.powerData ?: PowerData()).copy(passiveState = ability.powerData?.passiveState ?: PassiveState.ManualToggle(active = true))
    } else {
        ability.powerData
    }
    return ability.copy(
        execution = Execution(kind, if (kind == ExecutionKind.Timed) TimedExecution(1, ExecutionTimeUnit.Minutes) else null),
        duration = nextDuration,
        cost = nextCost,
        powerData = nextPowerData,
    )
}

private fun withUpdatedPowerResource(ability: Ability, resource: SpendableResource): Ability {
    val nextAmt = if (ability.execution.kind == ExecutionKind.Passive) 0 else ability.cost.amount
    val currentPowerCost = ability.cost as? AbilityCost.PowerCost
    return ability.copy(
        cost = AbilityCost.PowerCost(
            amount = nextAmt,
            resource = resource,
            isDivineOrLuckBased = resource == SpendableResource.PD || currentPowerCost?.isDivineOrLuckBased == true,
        ),
    )
}

private fun withUpdatedTrigger(ability: Ability, selected: String): Ability {
    val operations = ability.mechanicalEffect?.operations.orEmpty()
    val effect = operations.takeIf { it.isNotEmpty() }?.let {
        MechanicalEffect(it, ability.mechanicalEffect?.usage, triggerFrom(selected))
    }
    return ability.copy(mechanicalEffect = effect)
}

private fun defaultCost(kind: AbilityKind): AbilityCost = when (kind) {
    AbilityKind.POWER -> AbilityCost.PowerCost()
    AbilityKind.SPELL -> AbilityCost.SpellCost()
    AbilityKind.RUNE -> AbilityCost.RuneCost()
    AbilityKind.ASH -> AbilityCost.AshCost()
}

private fun Ability.compactSummary(): String {
    val costLabel = when (val value = cost) {
        is AbilityCost.PowerCost -> "${value.amount} ${value.resource.name}"
        is AbilityCost.SpellCost -> "${value.amount} PM"
        is AbilityCost.RuneCost -> "${value.amount} PM"
        is AbilityCost.AshCost -> "${value.amount} dose(s)"
    }
    val durationLabel = duration?.kind?.label ?: DurationKind.Instant.label
    return "${execution.kind.label} // $costLabel // ${range.band.label} // $durationLabel"
}

@Composable
private fun AbilityOperationEditor(operation: EffectOperation, enabled: Boolean, update: (EffectOperation) -> Unit, remove: () -> Unit) {
    val kinds = EffectOperationKind.entries
    Column(Modifier.fillMaxWidth().padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        ChoiceField("Tipo", operation.kind, kinds, enabled) { kind -> update(when (kind) {
            EffectOperationKind.Damage -> EffectOperation.Damage()
            EffectOperationKind.Healing -> EffectOperation.Healing()
            EffectOperationKind.ApplyCondition -> EffectOperation.ApplyCondition(ConditionPayload())
            EffectOperationKind.AddModifier -> EffectOperation.AddModifier(ActiveModifier(target = BonusTarget.AttributeTarget(Attribute.FOR), amount = 1, source = Source.narrative(NarrativeSourceId("manual-operation"))))
            EffectOperationKind.SpendResource -> EffectOperation.SpendResource(SpendableResource.PE, 1)
            EffectOperationKind.ConsumeItemState -> EffectOperation.ConsumeItemState(ItemInstanceId("selecione-item"))
        }) }
        when (operation) {
            is EffectOperation.Damage -> {
                ChoiceField("Dano", operation.damageType, DamageType.entries, enabled, display = DamageType::label) { update(operation.copy(damageType = it)) }
                FixedAmountField(operation.amount, enabled) { update(operation.copy(amount = it)) }
            }
            is EffectOperation.Healing -> {
                ChoiceField("Recurso", operation.resource, SpendableResource.entries, enabled) { update(operation.copy(resource = it)) }
                FixedAmountField(operation.amount, enabled) { update(operation.copy(amount = it)) }
            }
            is EffectOperation.ApplyCondition -> ChoiceField("Condição", operation.condition.kind, ConditionKind.entries, enabled, display = ConditionKind::label) {
                update(operation.copy(condition = operation.condition.copy(kind = it)))
            }
            is EffectOperation.AddModifier -> ChoiceField("Bônus", operation.modifier.amount.coerceIn(-10, 10), (-10..10).toList(), enabled) {
                update(operation.copy(modifier = operation.modifier.copy(amount = it)))
            }
            is EffectOperation.SpendResource -> {
                ChoiceField("Recurso", operation.resource, SpendableResource.entries, enabled) { update(operation.copy(resource = it)) }
                ChoiceField("Quantidade", operation.amount.coerceIn(1, 20), (1..20).toList(), enabled) { update(operation.copy(amount = it)) }
            }
            is EffectOperation.ConsumeItemState -> ChoiceField("Quantidade", operation.amount.coerceIn(1, 20), (1..20).toList(), enabled) { update(operation.copy(amount = it)) }
        }
        RemoveButton(enabled, "Remover operação", onClick = remove)
    }
}

@Composable
private fun FixedAmountField(amount: DiceOrNumber, enabled: Boolean, update: (DiceOrNumber) -> Unit) {
    val fixed = (amount as? DiceOrNumber.Fixed)?.value ?: 1
    ChoiceField("Quantidade fixa", fixed.coerceIn(0, 20), (0..20).toList(), enabled) { update(DiceOrNumber.Fixed(it)) }
    if (amount is DiceOrNumber.Roll) Text("O dado existente será mantido até selecionar uma quantidade fixa: ${amount.dice}", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun AbilityCostField(ability: Ability, enabled: Boolean, modifier: Modifier = Modifier, update: (Ability) -> Unit) {
    val amount = ability.cost.amount
    val minimum = if (ability.kind == AbilityKind.ASH) 1 else 0
    ChoiceField("Custo", amount.coerceIn(minimum, 20), (minimum..20).toList(), enabled, modifier) { value ->
        update(ability.copy(cost = abilityCostWithAmount(ability, value)))
    }
}

internal fun abilityCostWithAmount(ability: Ability, value: Int): AbilityCost = when (ability.kind) {
    AbilityKind.POWER -> {
        val res = (ability.cost as? AbilityCost.PowerCost)?.resource ?: SpendableResource.PE
        AbilityCost.PowerCost(
            value.coerceAtLeast(0),
            res,
            res == SpendableResource.PD || (ability.cost as? AbilityCost.PowerCost)?.isDivineOrLuckBased == true,
        )
    }
    AbilityKind.SPELL -> AbilityCost.SpellCost(value.coerceAtLeast(0))
    AbilityKind.RUNE -> AbilityCost.RuneCost(value.coerceAtLeast(0))
    AbilityKind.ASH -> AbilityCost.AshCost(value.coerceAtLeast(1))
}

private val triggerOptions = listOf("Nenhum", "Manual", "Ao aplicar", "Início do turno", "Fim do turno")
private fun triggerLabel(value: TriggerSpec?): String = when (value) {
    null -> "Nenhum"
    TriggerSpec.Manual -> "Manual"
    TriggerSpec.OnApply -> "Ao aplicar"
    TriggerSpec.StartOfTurn -> "Início do turno"
    TriggerSpec.EndOfTurn -> "Fim do turno"
    else -> "Condicional"
}
private fun triggerFrom(value: String): TriggerSpec? = when (value) {
    "Manual" -> TriggerSpec.Manual
    "Ao aplicar" -> TriggerSpec.OnApply
    "Início do turno" -> TriggerSpec.StartOfTurn
    "Fim do turno" -> TriggerSpec.EndOfTurn
    else -> null
}
