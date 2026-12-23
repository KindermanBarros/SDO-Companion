package com.kinderman.sdo.domain.model

fun Character.lifeMaximumBreakdown(): CalculatedValue {
    val vitality = basicKnowledgeCalculation("VIG", "Vitalidade")
    return CalculatedValue(
        base = 10 + vitality.base,
        adjustment = life.adjustment + vitality.adjustment,
        modifiers = vitality.modifiers + maximumModifiers("LIFE", progressionLifeBonus),
    ).nonNegative()
}

fun Character.sanityMaximumBreakdown(): CalculatedValue {
    val sanitySkill = basicKnowledgeCalculation("INT", "Sanidade")
    return CalculatedValue(
        base = 10 + sanitySkill.base,
        adjustment = sanity.adjustment + sanitySkill.adjustment,
        modifiers = sanitySkill.modifiers + maximumModifiers("SANITY", progressionSanityBonus),
    ).nonNegative()
}

fun Character.arcaneMaximumBreakdown(): CalculatedValue {
    val power = attributeCalculation("POD")
    val arcaneSkill = basicKnowledgeCalculation("POD", "Arcano")
    return CalculatedValue(
        base = power.base + arcaneSkill.base,
        adjustment = arcane.adjustment + power.adjustment + arcaneSkill.adjustment,
        modifiers = power.modifiers + arcaneSkill.modifiers + maximumModifiers("ARCANE", progressionArcaneBonus),
    ).nonNegative()
}

fun Character.energyMaximumBreakdown(): CalculatedValue {
    val vigor = attributeCalculation("VIG")
    val energySkill = basicKnowledgeCalculation("VIG", "Energia")
    return CalculatedValue(
        base = vigor.base + energySkill.base,
        adjustment = energy.adjustment + vigor.adjustment + energySkill.adjustment,
        modifiers = vigor.modifiers + energySkill.modifiers + maximumModifiers("ENERGY", progressionEnergyBonus),
    ).nonNegative()
}

fun Character.loadCapacityBreakdown(): CalculatedValue {
    val strength = attributeCalculation("FOR")
    return CalculatedValue(
        base = 2 + strength.base,
        adjustment = strength.adjustment,
        modifiers = buildList {
            addAll(strength.modifiers)
            val capacity = backpackCapacity
            if (capacity != 0) add(ValueModifier(ModifierSourceType.ITEM, "container", "Recipiente", capacity))
        },
    )
}

fun Character.destinyMaximumBreakdown(): CalculatedValue = CalculatedValue(
    base = derivedDivineEffects().destinyBaseCeiling,
    adjustment = destiny.adjustment,
    modifiers = maximumModifiers("DESTINY", 0),
).nonNegative()

private fun Character.maximumModifiers(resource: String, progression: Int): List<ValueModifier> = buildList {
    if (progression != 0) add(ValueModifier(ModifierSourceType.OTHER, "progression", "Progressão", progression))
    addAll(powerValueModifiers(AbilityModifierTarget.RESOURCE_MAXIMUM, resource))
}

internal fun CalculatedValue.nonNegative(): CalculatedValue {
    val raw = total
    if (raw >= 0) return this
    return copy(modifiers = modifiers + ValueModifier(ModifierSourceType.OTHER, "minimum", "Mínimo zero", -raw))
}

/** Firestore checks positive deltas against the stored ceiling. Refresh only changed inputs. */
fun Character.withChangedCeilingsFrom(previous: Character): Character = copy(
    life = life.withCeiling(previous.lifeMaximum, lifeMaximum),
    sanity = sanity.withCeiling(previous.sanityMaximum, sanityMaximum),
    arcane = arcane.withCeiling(previous.arcaneMaximum, arcaneMaximum),
    energy = energy.withCeiling(previous.energyMaximum, energyMaximum),
    destiny = destiny.withCeiling(previous.destinyMaximum, destinyMaximum),
)

private fun ResourceValue.withCeiling(before: Int, after: Int): ResourceValue =
    if (before == after || maximum == after) this else copy(maximum = after)
