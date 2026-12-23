package com.kinderman.sdo.domain.creation

import com.kinderman.sdo.domain.model.AttributeValue
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.DivineTier

/** Shared selectable base limits for sheet editors and character creation. */
class AptitudeEditLimits(private val character: Character) {
    val attributeTotalMaximum = if (character.divineAscension.tier == DivineTier.AVATAR) 5 else 10

    fun attributeBaseMaximum(attribute: AttributeValue): Int =
        (attributeTotalMaximum - (character.permanentAttributeValue(attribute.acronym) - attribute.value))
            .coerceIn(0, attributeTotalMaximum)

    fun attributeValues(attribute: AttributeValue): IntRange {
        val racialBonus = character.permanentAttributeValue(attribute.acronym) - attribute.value
        return racialBonus..(10 + racialBonus)
    }

    val knowledgeBaseMaximum = 5
}
