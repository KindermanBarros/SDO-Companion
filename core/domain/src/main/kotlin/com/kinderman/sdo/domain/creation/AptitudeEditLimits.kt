package com.kinderman.sdo.domain.creation

import com.kinderman.sdo.domain.model.AttributeValue
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.SpecialKnowledge
import com.kinderman.sdo.domain.catalog.maximumKnowledgeLevel

/** Shared selectable base limits for sheet editors and character creation. */
class AptitudeEditLimits(private val character: Character) {
    val attributeTotalMaximum = if (character.divineAscension.tier == DivineTier.AVATAR) 5 else 10
    private val creationMode = character.isInCreation
    private val attributePointsSpent = CharacterCreation.attributePointsSpent(character)
    private val remainingKnowledgePoints =
        (CharacterCreation.KNOWLEDGE_POINTS - CharacterCreation.knowledgePointsSpent(character))
            .coerceAtLeast(0)

    fun attributeBaseMaximum(attribute: AttributeValue): Int {
        val racialBonus = character.permanentAttributeValue(attribute.acronym) - attribute.value
        val totalCap = (attributeTotalMaximum - racialBonus).coerceIn(0, attributeTotalMaximum)
        if (!creationMode) return totalCap
        val otherPoints = attributePointsSpent - attribute.value.coerceAtLeast(0)
        return minOf(totalCap, (10 - otherPoints).coerceAtLeast(0))
    }

    /** Select permanent values including race bonuses, while persisting only the allocated base. */
    fun attributeValues(attribute: AttributeValue): IntRange {
        val racialBonus = character.permanentAttributeValue(attribute.acronym) - attribute.value
        return racialBonus..(attributeBaseMaximum(attribute) + racialBonus)
    }

    fun knowledgeBaseMaximum(currentBase: Int): Int =
        if (creationMode) minOf(5, currentBase + remainingKnowledgePoints) else 5

    fun knowledgeBaseMaximum(knowledge: SpecialKnowledge): Int =
        minOf(knowledgeBaseMaximum(knowledge.value), character.maximumKnowledgeLevel(knowledge))
}
