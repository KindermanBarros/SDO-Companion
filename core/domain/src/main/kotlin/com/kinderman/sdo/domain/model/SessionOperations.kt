package com.kinderman.sdo.domain.model

import java.util.UUID
import kotlinx.serialization.Serializable

enum class SessionResource { LIFE, SANITY, ENERGY, ARCANE, DESTINY, EXHAUSTION, CORRUPTION }

enum class SessionOperationType {
    DAMAGE,
    HEAL,
    RESOURCE,
    CONDITION_ADD,
    CONDITION_REMOVE,
    MONEY,
    DESTINY,
    REWARD,
    NOTE,
    REGION_FAILURE,
    ABILITY_USE,
    USAGE_RESET,
    EFFECT_OPERATION,
    MODIFIER_APPLY,
    ITEM_CONSUME,
}

data class SessionCommand(
    val idempotencyKey: String = UUID.randomUUID().toString(),
    val type: SessionOperationType,
    val amount: Int = 0,
    val resource: SessionResource? = null,
    val regionId: String = "",
    val targetId: String = "",
    val label: String = "",
    val detail: String = "",
    val reason: String = "",
    val effectOperation: EffectOperation? = null,
    val condition: ConditionPayload? = null,
    val conditionId: ConditionInstanceId? = null,
    val bodyRegion: BodyRegionSlot? = null,
    val expectedAbility: Ability? = null,
    val payCost: Boolean = false,
    val selectedEffects: Set<Int> = emptySet(),
    val rollTotals: Map<Int, Int> = emptyMap(),

)

@Serializable
data class CanonicalSessionPayload(
    val schemaVersion: Int = CURRENT_CHARACTER_SCHEMA_VERSION,
    val effectOperations: List<EffectOperation> = emptyList(),
    val condition: ConditionPayload? = null,
    val conditionInstanceId: ConditionInstanceId? = null,
    val bodyRegion: BodyRegionSlot? = null,
    val abilityId: String? = null,
    val abilityCost: AbilityCost? = null,
)

data class SessionOperation(
    val id: String = UUID.randomUUID().toString(),
    val idempotencyKey: String = "",
    val campaignId: String = "",
    val characterId: String = "",
    val actorId: String = "",
    val type: SessionOperationType = SessionOperationType.RESOURCE,
    val target: String = "",
    val previousValue: String = "",
    val newValue: String = "",
    val amount: Int = 0,
    val reason: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val dirty: Boolean = true,
    val lastSyncedAt: Long = 0,
    val canonicalPayload: CanonicalSessionPayload? = null,
    val baseCharacterUpdatedAt: Long = 0,
)

data class SessionMutation(
    val character: Character,
    val operation: SessionOperation,
)

private data class OperationOutcome(
    val character: Character,
    val target: String,
    val previous: String,
    val next: String,
)

fun Character.applySessionCommand(command: SessionCommand, actorId: String): SessionMutation {
    if (command.type == SessionOperationType.EFFECT_OPERATION) {
        val op = command.effectOperation ?: error("Operação canônica ausente.")
        return applyEffectOperation(
            operation = op,
            actorId = actorId,
            idempotencyKey = command.idempotencyKey,
            reason = command.reason.ifBlank { "Operação Canônica" },
        )
    }
    val now = System.currentTimeMillis()
    val outcome = executeSessionCommand(command)
    val changed = if (command.type == SessionOperationType.USAGE_RESET || outcome.character == this) {
        outcome.character
    } else {
        outcome.character.copy(updatedAt = now, dirty = true)
    }
    return SessionMutation(
        character = changed,
        operation = SessionOperation(
            id = command.idempotencyKey,
            idempotencyKey = command.idempotencyKey,
            campaignId = normalizeCampaignId(campaignId),
            characterId = id,
            actorId = actorId,
            type = command.type,
            target = outcome.target,
            previousValue = outcome.previous,
            newValue = outcome.next,
            amount = command.amount,
            reason = command.reason,
            createdAt = now,
            baseCharacterUpdatedAt = updatedAt,
            canonicalPayload = buildCommandCanonicalPayload(command),
        ),
    )
}

private fun Character.executeSessionCommand(command: SessionCommand): OperationOutcome = when (command.type) {
    SessionOperationType.DAMAGE -> applyDamageCommand(command)
    SessionOperationType.HEAL -> applyHealCommand(command)
    SessionOperationType.RESOURCE, SessionOperationType.DESTINY -> applyResourceCommand(command)
    SessionOperationType.CONDITION_ADD -> applyConditionAddCommand(command)
    SessionOperationType.CONDITION_REMOVE -> applyConditionRemoveCommand(command)
    SessionOperationType.MONEY -> applyMoneyCommand(command)
    SessionOperationType.NOTE -> applyNoteCommand(command)
    SessionOperationType.REGION_FAILURE -> applyRegionFailureCommand(command)
    SessionOperationType.ABILITY_USE -> applyAbilityUseCommand(command)
    SessionOperationType.USAGE_RESET -> OperationOutcome(
        character = this,
        target = command.detail.ifBlank { "LEGADO" },
        previous = "SEM ALTERAÇÃO",
        next = "SEM ALTERAÇÃO",
    )
    SessionOperationType.REWARD -> OperationOutcome(
        character = this,
        target = command.label,
        previous = "",
        next = command.detail,
    )
    SessionOperationType.EFFECT_OPERATION -> error("Operação canônica tratada antes do despacho.")
    SessionOperationType.MODIFIER_APPLY,
    SessionOperationType.ITEM_CONSUME -> throw DomainError.ValidationError(
        "Este tipo é gerado somente pela execução de uma EffectOperation estruturada.",
    )
}

private fun Character.applyDamageCommand(command: SessionCommand): OperationOutcome {
    val slot = command.bodyRegion ?: BodyRegionSlot.fromName(command.regionId)
        ?: throw DomainError.InvalidReference("Selecione uma região corporal válida.")
    val region = canonicalBodyState().region(slot)
    val absorbed = localProtection(region)
    val applied = (command.amount.coerceAtLeast(0) - absorbed).coerceAtLeast(0)
    val injuredBody = canonicalBodyState().withInjury(
        slot,
        InjuryEvent(
            source = sessionSource(command),
            damage = DamageAmount(DamageType.Physical, command.amount.coerceAtLeast(0)),
        ),
    )
    val updated = withCanonicalBodyState(injuredBody).copy(
        life = life.withSessionCurrent(life.current - applied, lifeMaximum),
    )
    return OperationOutcome(updated, slot.label, life.current.toString(), updated.life.current.toString())
}

private fun Character.applyHealCommand(command: SessionCommand): OperationOutcome {
    val resource = command.resource ?: SessionResource.LIFE
    val updated = mutateResource(resource = resource, delta = command.amount.coerceAtLeast(0))
    return OperationOutcome(
        character = updated,
        target = resource.name,
        previous = resourceValue(resource).current.toString(),
        next = updated.resourceValue(resource).current.toString(),
    )
}

private fun Character.applyResourceCommand(command: SessionCommand): OperationOutcome {
    val resource = command.resource ?: if (command.type == SessionOperationType.DESTINY) {
        SessionResource.DESTINY
    } else {
        error("Selecione um recurso.")
    }
    val updated = mutateResource(resource, command.amount)
    return OperationOutcome(
        character = updated,
        target = resource.name,
        previous = resourceValue(resource).current.toString(),
        next = updated.resourceValue(resource).current.toString(),
    )
}

private fun Character.applyConditionAddCommand(command: SessionCommand): OperationOutcome {
    val payload = command.condition ?: throw DomainError.ValidationError("Selecione uma condição tipada.")
    val before = canonicalConditions()
    val updated = withCanonicalConditions(before + ConditionInstance(payload = payload, source = sessionSource(command)))
    return OperationOutcome(updated, payload.kind.label, before.size.toString(), updated.canonicalConditions().size.toString())
}

private fun Character.applyConditionRemoveCommand(command: SessionCommand): OperationOutcome {
    val before = canonicalConditions()
    val removedId = command.conditionId?.value ?: command.targetId
    val removed = before.firstOrNull { it.instanceId.value == removedId }
        ?: throw DomainError.InvalidReference("Condição ativa não encontrada.")
    val updated = withCanonicalConditions(before.filterNot { it.instanceId.value == removedId })
    return OperationOutcome(updated, removed.name, before.size.toString(), updated.canonicalConditions().size.toString())
}

private fun Character.applyMoneyCommand(command: SessionCommand): OperationOutcome {
    val updated = copy(money = (money.toLong() + command.amount).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt())
    return OperationOutcome(updated, "MONEY", money.toString(), updated.money.toString())
}

private fun Character.applyNoteCommand(command: SessionCommand): OperationOutcome {
    val note = PersonalNote(
        id = nextPersonalNoteId(personalNotes),
        title = command.label.ifBlank { nextPersonalNoteTitle(personalNotes) },
        text = command.detail,
    )
    val updated = copy(personalNotes = personalNotes + note)
    return OperationOutcome(updated, "NOTE", personalNotes.size.toString(), updated.personalNotes.size.toString())
}

private fun Character.applyRegionFailureCommand(command: SessionCommand): OperationOutcome {
    val slot = command.bodyRegion ?: BodyRegionSlot.fromName(command.regionId)
        ?: throw DomainError.InvalidReference("Selecione uma região corporal válida.")
    require(command.amount >= 0) { "Falhas adicionadas não podem ser negativas." }
    val before = canonicalBodyState().region(slot)
    val changedBody = canonicalBodyState().withInjury(
        slot,
        InjuryEvent(source = sessionSource(command), failuresAdded = command.amount),
    )
    val updated = withCanonicalBodyState(changedBody)
    return OperationOutcome(
        character = updated,
        target = slot.label,
        previous = before.failures.toString(),
        next = updated.canonicalBodyState().region(slot).failures.toString(),
    )
}

private fun Character.applyAbilityUseCommand(command: SessionCommand): OperationOutcome {
    val result = useAbility(command)
    val changedResources = SessionResource.entries.filter { resourceValue(it).current != result.resourceValue(it).current }
    val previous = changedResources.joinToString(", ") { "${it.name}=${resourceValue(it).current}" }.ifBlank { "SEM CUSTO" }
    val next = changedResources.joinToString(", ") { "${it.name}=${result.resourceValue(it).current}" }.ifBlank { "SEM ALTERAÇÃO" }
    return OperationOutcome(result, abilityName(command.targetId), previous, next)
}

private fun Character.buildCommandCanonicalPayload(command: SessionCommand): CanonicalSessionPayload? = when (command.type) {
    SessionOperationType.CONDITION_ADD -> CanonicalSessionPayload(condition = command.condition)
    SessionOperationType.CONDITION_REMOVE -> CanonicalSessionPayload(
        condition = canonicalConditions().firstOrNull {
            it.instanceId.value == (command.conditionId?.value ?: command.targetId)
        }?.payload,
        conditionInstanceId = command.conditionId ?: command.targetId.takeIf(String::isNotBlank)?.let(::ConditionInstanceId),
    )
    SessionOperationType.DAMAGE, SessionOperationType.REGION_FAILURE -> CanonicalSessionPayload(
        bodyRegion = command.bodyRegion ?: BodyRegionSlot.fromName(command.regionId),
    )
    SessionOperationType.EFFECT_OPERATION -> command.effectOperation?.let {
        CanonicalSessionPayload(effectOperations = listOf(it))
    }
    SessionOperationType.ABILITY_USE -> allCanonicalAbilitiesSafely().firstOrNull { it.id == command.targetId }?.let { ability ->
        CanonicalSessionPayload(
            effectOperations = ability.selectedOperations(command),
            abilityId = ability.id,
            abilityCost = ability.cost.takeIf { command.payCost },
        )
    }
    else -> null
}

private fun Character.useAbility(command: SessionCommand): Character {
    allCanonicalAbilitiesSafely().firstOrNull { it.id == command.targetId }?.let { ability ->
        require(command.expectedAbility == null || command.expectedAbility == ability) {
            "A habilidade mudou. Revise o custo e os efeitos novamente."
        }
        return useCanonicalAbility(ability, command)
    }
    require(command.expectedAbility == null) { "Habilidade indisponível. Atualize a ficha." }
    powers.firstOrNull { it.id == command.targetId }?.let { power ->
        if (!command.payCost) return this
        return payCanonicalAbilityCost(power.costType, power.costValue, power.id)
    }
    val abilityIndex = mysticAbilities.indexOfFirst { it.id == command.targetId }
    require(abilityIndex >= 0) { "Habilidade não encontrada." }
    return if (command.payCost) useLegacyMysticAbility(abilityIndex) else this
}

private fun Character.useCanonicalAbility(ability: Ability, command: SessionCommand): Character {
    val paid = if (command.payCost) payAbilityCost(ability) else this
    return ability.selectedOperations(command).foldIndexed(paid) { index, current, operation ->
        current.applyEffectOperation(
            operation,
            idempotencyKey = "${command.idempotencyKey}:$index",
            reason = "Uso de habilidade: ${ability.id}",
        ).character
    }
}

fun EffectOperation.rollDice(): Dice? {
    val amount = when (this) {
        is EffectOperation.Damage -> amount
        is EffectOperation.Healing -> amount
        else -> null
    }
    return (amount as? DiceOrNumber.Roll)?.dice
}

private fun Ability.selectedOperations(command: SessionCommand): List<EffectOperation> {
    val operations = mechanicalEffect?.operations.orEmpty()
    return command.selectedEffects.sorted().map { index ->
        val operation = operations.getOrNull(index) ?: error("Efeito indisponível. Abra a habilidade novamente.")
        val resolved = if (operation.rollDice() == null) operation else {
            val total = requireNotNull(command.rollTotals[index]) { "Informe o resultado da rolagem." }
            require(total >= 0) { "Resultado negativo." }
            when (operation) {
                is EffectOperation.Damage -> operation.copy(amount = DiceOrNumber.Fixed(total))
                is EffectOperation.Healing -> operation.copy(amount = DiceOrNumber.Fixed(total))
                else -> operation
            }
        }
        resolved.withChannelingDuration(duration)
    }
}

private fun Character.useLegacyMysticAbility(abilityIndex: Int): Character {
    val ability = mysticAbilities[abilityIndex]
    val isRune = ability.type.equals("Runa", true)
    val prepared = if (isRune) {
        copy(
            mysticAbilities = mysticAbilities.replaceAbility(
                abilityIndex,
                ability.copy(
                    inscriberId = id,
                    inscriberPower = attributeTotal("POD"),
                    inscriberRunicKnowledge = maxOf(acquiredKnowledgeValue("Rúnico"), acquiredKnowledgeValue("Runas")),
                    revision = ability.revision + 1,
                ),
            ),
        )
    } else {
        this
    }
    val costType = if (isRune) AbilityCostType.ARCANE else ability.costType
    return prepared.payCanonicalAbilityCost(costType, ability.costValue, ability.id)
}

private fun Character.payAbilityCost(ability: Ability): Character = when (val cost = ability.cost) {
    is AbilityCost.PowerCost -> payCanonicalAbilityCost(
        when (cost.resource) {
            SpendableResource.PV -> AbilityCostType.LIFE
            SpendableResource.PS -> AbilityCostType.SANITY
            SpendableResource.PE -> AbilityCostType.ENERGY
            SpendableResource.PM -> throw DomainError.ValidationError("Poder não pode gastar PM.")
            SpendableResource.PD -> AbilityCostType.DESTINY
        }, cost.amount, ability.id,
    )
    is AbilityCost.SpellCost -> mutateResource(SessionResource.ARCANE, -cost.amount)
    is AbilityCost.RuneCost -> mutateResource(SessionResource.ARCANE, -cost.amount)
    is AbilityCost.AshCost -> {
        val itemId = ability.ashData?.linkedItemId
            ?: throw DomainError.InvalidReference("Vínculo de inventário da Cinza ausente.")
        consumeRuntimeItem(
            EffectOperation.ConsumeItemState(itemId, cost.amount, ConsumableStateKind.Ash, applyEffects = false),
            "", "ash-cost:${ability.id}", "Ash cost", emptySet(),
        )
    }
}

private fun List<MysticAbility>.replaceAbility(index: Int, value: MysticAbility) = toMutableList().also { it[index] = value }

private fun Character.abilityName(id: String): String =
    allCanonicalAbilitiesSafely().firstOrNull { it.id == id }?.name
        ?: powers.firstOrNull { it.id == id }?.name
        ?: mysticAbilities.firstOrNull { it.id == id }?.name.orEmpty()

internal fun Character.payCanonicalAbilityCost(type: AbilityCostType, amount: Int, abilityId: String = ""): Character {
    val value = amount.coerceAtLeast(0)
    if (type == AbilityCostType.NONE || value == 0) return this
    if (type == AbilityCostType.DOSE) {
        val item = inventory.firstOrNull { it.linkedAshId == abilityId }
            ?: throw DomainError.InvalidReference("Vínculo de inventário da Cinza ausente.")
        return consumeRuntimeItem(
            EffectOperation.ConsumeItemState(ItemInstanceId(item.id), value, ConsumableStateKind.Ash, applyEffects = false),
            "", "ash-cost:$abilityId", "Ash cost", emptySet(),
        )
    }
    val resource = when (type) {
        AbilityCostType.ARCANE -> SessionResource.ARCANE
        AbilityCostType.ENERGY -> SessionResource.ENERGY
        AbilityCostType.DESTINY -> SessionResource.DESTINY
        AbilityCostType.LIFE -> SessionResource.LIFE
        AbilityCostType.SANITY -> SessionResource.SANITY
        AbilityCostType.NONE, AbilityCostType.DOSE -> error("Tipo de custo não consumível")
    }
    if (resource == SessionResource.DESTINY && (isConceptualDeity() || divineAscension.tier == DivineTier.AVATAR)) {
        require(canPayDivineCost(value)) { "Saldo insuficiente para o desconto de PD." }
        return payDivineCost(value)
    }
    return mutateResource(resource, -value)
}

private fun Character.mutateResource(resource: SessionResource, delta: Int): Character {
    val value = resourceValue(resource)
    val maximum = resourceMaximum(resource)
    val total = value.current.toLong() + delta.toLong()
    if (delta < 0) require(total >= 0) { "Recurso insuficiente para esta ação." }
    val ceiling = if (resource == SessionResource.DESTINY) maxOf(maximum, value.current) else maximum
    val changed = value.withSessionCurrent(total.coerceIn(0L, ceiling.coerceAtLeast(0).toLong()).toInt(), ceiling)
    return when (resource) {
        SessionResource.LIFE -> copy(life = changed)
        SessionResource.SANITY -> copy(sanity = changed)
        SessionResource.ENERGY -> copy(energy = changed)
        SessionResource.ARCANE -> copy(arcane = changed)
        SessionResource.DESTINY -> withCorrectedDestiny(changed)
        SessionResource.EXHAUSTION -> copy(exhaustion = changed)
        SessionResource.CORRUPTION -> withDivineCorruption(changed)
    }
}

fun Character.resourceValue(resource: SessionResource): ResourceValue = when (resource) {
    SessionResource.LIFE -> life
    SessionResource.SANITY -> sanity
    SessionResource.ENERGY -> energy
    SessionResource.ARCANE -> arcane
    SessionResource.DESTINY -> destiny
    SessionResource.EXHAUSTION -> exhaustion
    SessionResource.CORRUPTION -> corruption
}

fun Character.resourceMaximum(resource: SessionResource): Int = when (resource) {
    SessionResource.LIFE -> lifeMaximum
    SessionResource.SANITY -> sanityMaximum
    SessionResource.ENERGY -> energyMaximum
    SessionResource.ARCANE -> arcaneMaximum
    SessionResource.DESTINY -> destinyMaximum
    SessionResource.CORRUPTION -> 100
    SessionResource.EXHAUSTION -> resourceValue(resource).maximum
}

private fun ResourceValue.withSessionCurrent(value: Int, maximum: Int) = copy(current = value.coerceIn(0, maximum.coerceAtLeast(0)), maximum = maximum.coerceAtLeast(0))
private fun sessionSource(command: SessionCommand): Source = Source.narrative(
    NarrativeSourceId(command.idempotencyKey.ifBlank { UUID.randomUUID().toString() }),
)

fun Character.applyEffectOperation(
    operation: EffectOperation,
    actorId: String = "",
    idempotencyKey: String = UUID.randomUUID().toString(),
    reason: String = "Operação Canônica",
    consumptionStack: Set<String> = emptySet(),
): SessionMutation {
    val now = System.currentTimeMillis()
    val outcome = when (operation) {
        is EffectOperation.Damage -> applyDamageEffect(operation, idempotencyKey)
        is EffectOperation.Healing -> applyHealingEffect(operation)
        is EffectOperation.ApplyCondition -> applyConditionEffect(operation, idempotencyKey)
        is EffectOperation.AddModifier -> applyModifierEffect(operation)
        is EffectOperation.SpendResource -> applySpendResourceEffect(operation)
        is EffectOperation.ConsumeItemState -> applyConsumeItemStateEffect(
            operation,
            actorId,
            idempotencyKey,
            reason,
            consumptionStack,
        )
    }
    val updated = outcome.character.copy(updatedAt = now, dirty = true)
    return SessionMutation(
        character = updated,
        operation = SessionOperation(
            id = idempotencyKey,
            idempotencyKey = idempotencyKey,
            campaignId = normalizeCampaignId(campaignId),
            characterId = id,
            actorId = actorId,
            type = operation.toSessionOperationType(),
            target = outcome.target,
            previousValue = outcome.previous,
            newValue = outcome.next,
            amount = operation.recordedAmount(),
            reason = reason,
            createdAt = now,
            canonicalPayload = CanonicalSessionPayload(effectOperations = listOf(operation)),
            baseCharacterUpdatedAt = updatedAt,
        ),
    )
}

private fun Character.applyDamageEffect(
    operation: EffectOperation.Damage,
    idempotencyKey: String,
): OperationOutcome {
    val amount = operation.amount.resolveAmount()
    validateSessionTarget(operation.target)
    val state = canonicalBodyState()
    val absorbed = calculateDamageAbsorption(operation, state)
    val applied = (amount - absorbed).coerceAtLeast(0)
    val newCurrent = (life.current - applied).coerceIn(0, lifeMaximum)
    val event = InjuryEvent(
        source = Source.narrative(NarrativeSourceId(idempotencyKey)),
        damage = DamageAmount(operation.damageType, amount),
    )
    val injured = recordBodyInjury(state, operation.target, event)
    val updated = withCanonicalBodyState(injured).copy(life = life.copy(current = newCurrent))
    return OperationOutcome(updated, operation.target.kind, life.current.toString(), newCurrent.toString())
}

private fun Character.calculateDamageAbsorption(
    operation: EffectOperation.Damage,
    state: BodyState,
): Int {
    if (operation.damageType == DamageType.True) return 0
    return when (val t = operation.target) {
        is TargetSpec.TargetRegion -> localProtection(state.region(t.slot))
        is TargetSpec.TargetOrgan, TargetSpec.Self, is TargetSpec.TargetCharacter -> equippedGeneralProtection
        is TargetSpec.TargetArea -> throw DomainError.ValidationError(
            "Dano em área exige resolução explícita dos personagens atingidos.",
        )
    }
}

private fun recordBodyInjury(state: BodyState, target: TargetSpec, event: InjuryEvent): BodyState = when (target) {
    is TargetSpec.TargetRegion -> state.withInjury(target.slot, event)
    is TargetSpec.TargetOrgan -> {
        val found = state.organs.any { it.organ == target.slot }
        val updatedOrgans = if (found) {
            state.organs.map { organ ->
                if (organ.organ == target.slot) organ.copy(injuries = organ.injuries + event) else organ
            }
        } else {
            state.organs + OrganState(organ = target.slot, injuries = listOf(event))
        }
        state.copy(organs = updatedOrgans)
    }
    else -> state
}

private fun Character.applyHealingEffect(operation: EffectOperation.Healing): OperationOutcome {
    validateSessionTarget(operation.target)
    val sessionRes = operation.resource.toSessionResource()
    val updated = mutateResource(sessionRes, operation.amount.resolveAmount())
    return OperationOutcome(
        character = updated,
        target = sessionRes.name,
        previous = resourceValue(sessionRes).current.toString(),
        next = updated.resourceValue(sessionRes).current.toString(),
    )
}

private fun Character.applyConditionEffect(
    operation: EffectOperation.ApplyCondition,
    idempotencyKey: String,
): OperationOutcome {
    validateSessionTarget(operation.target)
    val before = canonicalConditions()
    val payload = operation.condition.withTarget(operation.target)
    val instance = ConditionInstance(payload = payload, source = Source.narrative(NarrativeSourceId(idempotencyKey)))
    val updated = withCanonicalConditions(before + instance)
    return OperationOutcome(
        character = updated,
        target = operation.condition.kind.label,
        previous = before.size.toString(),
        next = updated.canonicalConditions().size.toString(),
    )
}

private fun Character.applyModifierEffect(operation: EffectOperation.AddModifier): OperationOutcome {
    val modifier = operation.modifier
    val updatedModifiers = when (modifier.stacking) {
        StackingRule.Add -> activeModifiers + modifier
        StackingRule.HighestOnly -> {
            val highestOnly = activeModifiers.filter {
                it.target == modifier.target && it.stacking == StackingRule.HighestOnly
            }
            activeModifiers.filterNot { it in highestOnly } + (highestOnly + modifier).maxBy { it.amount }
        }
        StackingRule.ReplaceBySource -> activeModifiers.filterNot {
            it.target == modifier.target && it.source == modifier.source
        } + modifier
    }
    return OperationOutcome(
        character = copy(activeModifiers = updatedModifiers),
        target = modifier.target.kind,
        previous = activeModifiers.size.toString(),
        next = updatedModifiers.size.toString(),
    )
}

private fun Character.applySpendResourceEffect(operation: EffectOperation.SpendResource): OperationOutcome {
    val sessionRes = operation.resource.toSessionResource()
    val updated = mutateResource(sessionRes, -operation.amount)
    return OperationOutcome(
        character = updated,
        target = sessionRes.name,
        previous = resourceValue(sessionRes).current.toString(),
        next = updated.resourceValue(sessionRes).current.toString(),
    )
}

private fun Character.applyConsumeItemStateEffect(
    operation: EffectOperation.ConsumeItemState,
    actorId: String,
    idempotencyKey: String,
    reason: String,
    consumptionStack: Set<String>,
): OperationOutcome {
    val item = inventory.firstOrNull { it.id == operation.itemInstanceId.value }
        ?: throw DomainError.InvalidReference("Item não encontrado no inventário.")
    val previous = itemRuntimeStates(item).firstOrNull { it.kind == operation.state }?.remaining?.toString().orEmpty()
    val consumed = consumeRuntimeItem(operation, actorId, idempotencyKey, reason, consumptionStack)
    val next = consumed.itemRuntimeStates(consumed.inventory.first { it.id == item.id })
        .firstOrNull { it.kind == operation.state }?.remaining?.toString().orEmpty()
    return OperationOutcome(consumed, item.name, previous, next)
}

private fun DiceOrNumber.resolveAmount(): Int = when (this) {
    is DiceOrNumber.Fixed -> value
    is DiceOrNumber.Roll -> error("Informe o resultado da rolagem antes de aplicar o efeito.")
}.coerceAtLeast(0)

private fun SpendableResource.toSessionResource(): SessionResource = when (this) {
    SpendableResource.PV -> SessionResource.LIFE
    SpendableResource.PS -> SessionResource.SANITY
    SpendableResource.PE -> SessionResource.ENERGY
    SpendableResource.PM -> SessionResource.ARCANE
    SpendableResource.PD -> SessionResource.DESTINY
}

private fun EffectOperation.toSessionOperationType(): SessionOperationType = when (this) {
    is EffectOperation.Damage -> SessionOperationType.DAMAGE
    is EffectOperation.Healing -> SessionOperationType.HEAL
    is EffectOperation.ApplyCondition -> SessionOperationType.CONDITION_ADD
    is EffectOperation.AddModifier -> SessionOperationType.MODIFIER_APPLY
    is EffectOperation.SpendResource -> SessionOperationType.RESOURCE
    is EffectOperation.ConsumeItemState -> SessionOperationType.ITEM_CONSUME
}

private fun EffectOperation.recordedAmount(): Int = when (this) {
    is EffectOperation.SpendResource -> amount
    is EffectOperation.ConsumeItemState -> amount
    else -> 0
}

private fun ConditionPayload.withTarget(target: TargetSpec): ConditionPayload = when (target) {
    TargetSpec.Self -> this
    is TargetSpec.TargetCharacter -> this
    is TargetSpec.TargetRegion -> copy(targetRegion = target.slot)
    is TargetSpec.TargetOrgan -> copy(targetOrgan = target.slot)
    is TargetSpec.TargetArea -> throw DomainError.ValidationError("Condição em área precisa ser aplicada por resolução de alvos da sessão.")
}

private fun Character.validateSessionTarget(target: TargetSpec) {
    when (target) {
        TargetSpec.Self -> Unit
        is TargetSpec.TargetCharacter -> if (target.characterId.value != id) {
            throw DomainError.InvalidReference("A operação aponta para outro personagem; selecione o alvo antes de aplicar.")
        }
        is TargetSpec.TargetRegion, is TargetSpec.TargetOrgan -> Unit
        is TargetSpec.TargetArea -> throw DomainError.ValidationError("Alvos em área precisam ser resolvidos explicitamente na sessão.")
    }
}
