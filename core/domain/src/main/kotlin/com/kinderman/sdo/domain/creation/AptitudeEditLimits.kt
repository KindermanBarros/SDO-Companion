package com.kinderman.sdo.domain.creation

import com.kinderman.sdo.domain.model.AttributeValue
import com.kinderman.sdo.domain.model.Character

/** Shared selectable base limits for sheet editors and character creation. */
class AptitudeEditLimits(character: Character) {
    private val creationMode = character.isInCreation
    private val attributePointsSpent = CharacterCreation.attributePointsSpent(character)
    private val remainingKnowledgePoints =
        (CharacterCreation.KNOWLEDGE_POINTS - CharacterCreation.knowledgePointsSpent(character))
            .coerceAtLeast(0)

    fun attributeBaseMaximum(attribute: AttributeValue, calculatedTotal: Int): Int {
        val appliedBonus = calculatedTotal - attribute.value
        val totalCap = (5 - appliedBonus).coerceIn(0, 5)
        if (!creationMode) return totalCap
        val otherPoints = attributePointsSpent - attribute.value.coerceAtLeast(0)
        return minOf(totalCap, (10 - otherPoints).coerceAtLeast(0))
    }

    fun knowledgeBaseMaximum(currentBase: Int): Int =
        if (creationMode) minOf(5, currentBase + remainingKnowledgePoints) else 5
}
