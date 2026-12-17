package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.AbilityKind
import com.kinderman.sdo.domain.model.ActiveModifier
import com.kinderman.sdo.domain.model.Attribute
import com.kinderman.sdo.domain.model.BonusTarget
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
import com.kinderman.sdo.domain.model.RangeBand
import com.kinderman.sdo.domain.model.RangeSpec
import com.kinderman.sdo.domain.model.Source
import com.kinderman.sdo.domain.model.SpendableResource
import com.kinderman.sdo.domain.model.TimedExecution
import com.kinderman.sdo.domain.model.TriggerSpec
import com.kinderman.sdo.domain.model.withKind
import com.kinderman.sdo.ui.SdoSwitch

fun defaultAbilityCost(kind: AbilityKind): AbilityCost = when (kind) {
    AbilityKind.POWER -> AbilityCost.PowerCost()
    AbilityKind.SPELL -> AbilityCost.SpellCost()
    AbilityKind.RUNE -> AbilityCost.RuneCost()
    AbilityKind.ASH -> AbilityCost.AshCost()
}

fun abilityCostWithAmount(ability: Ability, value: Int): AbilityCost = when (ability.kind) {
    AbilityKind.POWER -> {
        val res = (ability.cost as? AbilityCost.PowerCost)?.resource ?: SpendableResource.PE
        AbilityCost.PowerCost(
            amount = value.coerceAtLeast(0),
            resource = res,
            isDivineOrLuckBased = res == SpendableResource.PD ||
                (ability.cost as? AbilityCost.PowerCost)?.isDivineOrLuckBased == true,
        )
    }
    AbilityKind.SPELL -> AbilityCost.SpellCost(value.coerceAtLeast(0))
    AbilityKind.RUNE -> AbilityCost.RuneCost(value.coerceAtLeast(0))
    AbilityKind.ASH -> AbilityCost.AshCost(value.coerceAtLeast(1))
}

fun Ability.compactSummary(): String {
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
fun CanonicalAbilityFormFields(
    ability: Ability,
    allowedKinds: Set<AbilityKind>,
    editable: Boolean,
    onUpdate: (Ability) -> Unit,
    modifier: Modifier = Modifier,
    showOperations: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SheetTextField(
            label = "Nome",
            value = ability.name,
            enabled = editable,
            onValue = { onUpdate(ability.copy(name = it)) },
        )
        AbilityChannelingRow(ability = ability, mechanicsEditable = editable, onUpdate = onUpdate)
        AbilityMechanicsFields(
            ability = ability,
            allowedKinds = allowedKinds,
            mechanicsEditable = editable,
            onUpdate = onUpdate,
        )
        AbilityCostAndTriggerFields(ability = ability, mechanicsEditable = editable, onUpdate = onUpdate)
        SheetTextField(
            label = "Descrição",
            value = ability.effect,
            multiline = true,
            enabled = editable,
            onValue = { onUpdate(ability.copy(effect = it)) },
        )
        if (showOperations) {
            AbilityOperationsSection(
                ability = ability,
                published = ability.definition != null,
                isRacial = false,
                enabled = editable,
                mechanicsEditable = editable,
                onUpdate = onUpdate,
            )
        }
    }
}

@Composable
fun AbilityChannelingRow(
    ability: Ability,
    mechanicsEditable: Boolean,
    onUpdate: (Ability) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("ability_channeling_" + ability.id),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.sustained_channeling_label), Modifier.weight(1f))
        SdoSwitch(
            checked = ability.duration?.requiresChanneling == true,
            enabled = mechanicsEditable && ability.execution.kind != ExecutionKind.Passive,
            onCheckedChange = { required ->
                val baseDuration = ability.duration ?: Duration(DurationKind.Scene)
                onUpdate(ability.copy(duration = baseDuration.copy(requiresChanneling = required)))
            },
        )
    }
}

@Composable
fun AbilityMechanicsFields(
    ability: Ability,
    allowedKinds: Set<AbilityKind>,
    mechanicsEditable: Boolean,
    onUpdate: (Ability) -> Unit,
    modifier: Modifier = Modifier,
) {
    val durationKind = ability.duration?.kind ?: DurationKind.Instant
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TwoFields(
            { field ->
                ChoiceField(
                    label = "Categoria",
                    value = ability.kind,
                    options = allowedKinds.toList(),
                    enabled = mechanicsEditable,
                    modifier = field,
                    display = AbilityKind::label,
                ) { kind ->
                    onUpdate(ability.copy(kind = kind, cost = defaultAbilityCost(kind)))
                }
            },
            { field ->
                ChoiceField(
                    label = "Execução",
                    value = ability.execution.kind,
                    options = ExecutionKind.entries,
                    enabled = mechanicsEditable,
                    modifier = field,
                    display = ExecutionKind::label,
                ) { kind ->
                    onUpdate(withUpdatedExecution(ability, kind))
                }
            },
        )
        if (ability.execution.kind != ExecutionKind.Passive) {
            TwoFields(
                { field ->
                    ChoiceField(
                        label = "Alcance",
                        value = ability.range.band,
                        options = RangeBand.entries,
                        enabled = mechanicsEditable,
                        modifier = field,
                        display = RangeBand::label,
                    ) {
                        onUpdate(ability.copy(range = RangeSpec(it)))
                    }
                },
                { field ->
                    ChoiceField(
                        label = "Duração",
                        value = durationKind,
                        options = DurationKind.entries,
                        enabled = mechanicsEditable,
                        modifier = field,
                        display = DurationKind::label,
                    ) { kind ->
                        onUpdate(ability.copy(duration = ability.duration.withKind(kind)))
                    }
                },
            )
        } else {
            ChoiceField(
                label = "Alcance",
                value = ability.range.band,
                options = RangeBand.entries,
                enabled = mechanicsEditable,
                display = RangeBand::label,
            ) {
                onUpdate(ability.copy(range = RangeSpec(it)))
            }
        }
    }
}

@Composable
fun AbilityCostAndTriggerFields(
    ability: Ability,
    mechanicsEditable: Boolean,
    onUpdate: (Ability) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trigger = ability.mechanicalEffect?.trigger
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (ability.kind == AbilityKind.POWER) {
            val powerResources = listOf(
                SpendableResource.PE,
                SpendableResource.PD,
                SpendableResource.PS,
                SpendableResource.PV,
            )
            val currentResource = (ability.cost as? AbilityCost.PowerCost)?.resource ?: SpendableResource.PE
            TwoFields(
                { field ->
                    ChoiceField(
                        label = "Recurso do custo",
                        value = currentResource,
                        options = powerResources,
                        enabled = mechanicsEditable,
                        modifier = field,
                        display = { res -> if (res == SpendableResource.PD) "PD (Destino / Divino)" else res.name },
                    ) { res ->
                        onUpdate(withUpdatedPowerResource(ability, res))
                    }
                },
                { field ->
                    AbilityCostField(
                        ability = ability,
                        enabled = mechanicsEditable && ability.execution.kind != ExecutionKind.Passive,
                        modifier = field,
                        update = onUpdate,
                    )
                },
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
fun AbilityOperationsSection(
    ability: Ability,
    published: Boolean,
    isRacial: Boolean,
    enabled: Boolean,
    mechanicsEditable: Boolean,
    onUpdate: (Ability) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("OPERAÇÕES ESTRUTURADAS", color = MaterialTheme.colorScheme.primary)
        ability.mechanicalEffect?.operations.orEmpty().forEachIndexed { index, operation ->
            AbilityOperationEditor(
                operation = operation,
                enabled = mechanicsEditable,
                update = { replacement ->
                    val effect = ability.mechanicalEffect!!
                    val operations = effect.operations.mapIndexed { current, value ->
                        if (current == index) replacement else value
                    }
                    onUpdate(ability.copy(mechanicalEffect = MechanicalEffect(operations, effect.usage, effect.trigger)))
                },
                remove = {
                    val effect = ability.mechanicalEffect!!
                    val operations = effect.operations.filterIndexed { current, _ -> current != index }
                    val updatedEffect = operations.takeIf { it.isNotEmpty() }?.let {
                        MechanicalEffect(it, effect.usage, effect.trigger)
                    }
                    onUpdate(ability.copy(mechanicalEffect = updatedEffect))
                },
            )
        }
        if (!published && !isRacial) {
            AddButton("Adicionar operação", enabled) {
                val operations = ability.mechanicalEffect?.operations.orEmpty() + EffectOperation.Damage()
                onUpdate(
                    ability.copy(
                        mechanicalEffect = MechanicalEffect(
                            operations,
                            ability.mechanicalEffect?.usage,
                            ability.mechanicalEffect?.trigger,
                        ),
                    ),
                )
            }
        }
        if (!published) {
            Text(
                "Descrição não é interpretada como regra.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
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
        (ability.powerData ?: PowerData()).copy(
            passiveState = ability.powerData?.passiveState ?: PassiveState.ManualToggle(active = true),
        )
    } else {
        ability.powerData
    }
    return ability.copy(
        execution = Execution(
            kind,
            if (kind == ExecutionKind.Timed) TimedExecution(1, ExecutionTimeUnit.Minutes) else null,
        ),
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

@Composable
private fun AbilityOperationEditor(
    operation: EffectOperation,
    enabled: Boolean,
    update: (EffectOperation) -> Unit,
    remove: () -> Unit,
) {
    val kinds = EffectOperationKind.entries
    Column(Modifier.fillMaxWidth().padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        ChoiceField("Tipo", operation.kind, kinds, enabled) { kind ->
            update(defaultOperationFor(kind))
        }
        AbilityOperationDetailFields(operation = operation, enabled = enabled, update = update)
        RemoveButton(enabled, "Remover operação", onClick = remove)
    }
}

private fun defaultOperationFor(kind: EffectOperationKind): EffectOperation = when (kind) {
    EffectOperationKind.Damage -> EffectOperation.Damage()
    EffectOperationKind.Healing -> EffectOperation.Healing()
    EffectOperationKind.ApplyCondition -> EffectOperation.ApplyCondition(ConditionPayload())
    EffectOperationKind.AddModifier -> EffectOperation.AddModifier(
        ActiveModifier(
            target = BonusTarget.AttributeTarget(Attribute.FOR),
            amount = 1,
            source = Source.narrative(NarrativeSourceId("manual-operation")),
        ),
    )
    EffectOperationKind.SpendResource -> EffectOperation.SpendResource(SpendableResource.PE, 1)
    EffectOperationKind.ConsumeItemState -> EffectOperation.ConsumeItemState(ItemInstanceId("selecione-item"))
}

@Composable
private fun AbilityOperationDetailFields(
    operation: EffectOperation,
    enabled: Boolean,
    update: (EffectOperation) -> Unit,
) {
    when (operation) {
        is EffectOperation.Damage -> {
            ChoiceField("Dano", operation.damageType, DamageType.entries, enabled, display = DamageType::label) {
                update(operation.copy(damageType = it))
            }
            FixedAmountField(operation.amount, enabled) { update(operation.copy(amount = it)) }
        }
        is EffectOperation.Healing -> {
            ChoiceField("Recurso", operation.resource, SpendableResource.entries, enabled) {
                update(operation.copy(resource = it))
            }
            FixedAmountField(operation.amount, enabled) { update(operation.copy(amount = it)) }
        }
        is EffectOperation.ApplyCondition -> ChoiceField(
            label = "Condição",
            value = operation.condition.kind,
            options = ConditionKind.entries,
            enabled = enabled,
            display = ConditionKind::label,
        ) {
            update(operation.copy(condition = operation.condition.copy(kind = it)))
        }
        is EffectOperation.AddModifier -> ChoiceField(
            label = "Bônus",
            value = operation.modifier.amount.coerceIn(-10, 10),
            options = (-10..10).toList(),
            enabled = enabled,
        ) {
            update(operation.copy(modifier = operation.modifier.copy(amount = it)))
        }
        is EffectOperation.SpendResource -> {
            ChoiceField("Recurso", operation.resource, SpendableResource.entries, enabled) {
                update(operation.copy(resource = it))
            }
            ChoiceField("Quantidade", operation.amount.coerceIn(1, 20), (1..20).toList(), enabled) {
                update(operation.copy(amount = it))
            }
        }
        is EffectOperation.ConsumeItemState -> ChoiceField(
            label = "Quantidade",
            value = operation.amount.coerceIn(1, 20),
            options = (1..20).toList(),
            enabled = enabled,
        ) {
            update(operation.copy(amount = it))
        }
    }
}

@Composable
private fun FixedAmountField(amount: DiceOrNumber, enabled: Boolean, update: (DiceOrNumber) -> Unit) {
    val fixed = (amount as? DiceOrNumber.Fixed)?.value ?: 1
    ChoiceField("Quantidade fixa", fixed.coerceIn(0, 20), (0..20).toList(), enabled) { update(DiceOrNumber.Fixed(it)) }
    if (amount is DiceOrNumber.Roll) {
        Text(
            "O dado existente será mantido até selecionar uma quantidade fixa: ${amount.dice}",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun AbilityCostField(
    ability: Ability,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    update: (Ability) -> Unit,
) {
    val amount = ability.cost.amount
    val minimum = if (ability.kind == AbilityKind.ASH) 1 else 0
    ChoiceField("Custo", amount.coerceIn(minimum, 20), (minimum..20).toList(), enabled, modifier) { value ->
        update(ability.copy(cost = abilityCostWithAmount(ability, value)))
    }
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
