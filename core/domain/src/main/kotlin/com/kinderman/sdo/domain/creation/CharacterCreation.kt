package com.kinderman.sdo.domain.creation

import com.kinderman.sdo.domain.catalog.ItemCreationRules
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterCreationStatus
import com.kinderman.sdo.domain.model.PowerSourceType
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ItemAcquisitionSource
import com.kinderman.sdo.domain.model.initialCreationCost
import com.kinderman.sdo.domain.model.synchronizeItemPowers
import com.kinderman.sdo.domain.model.withValidInventoryStates

enum class CharacterCreationErrorCode {
    IDENTITY_INCOMPLETE,
    ATTRIBUTE_BUDGET,
    ATTRIBUTE_VALUE_INVALID,
    SPECIAL_KNOWLEDGE_COUNT,
    SPECIAL_KNOWLEDGE_INCOMPLETE,
    SPECIAL_KNOWLEDGE_DUPLICATE,
    KNOWLEDGE_BUDGET,
    KNOWLEDGE_LIMIT,
    MILESTONE_REWARD_MISSING,
    PATH_INCOMPLETE,
    HERITAGE_BUDGET,
    HERITAGE_ITEM_INVALID,
}

data class CharacterCreationError(
    val step: Int,
    val code: CharacterCreationErrorCode,
    val message: String,
) {
    val blocksCreation: Boolean get() = when (code) {
        CharacterCreationErrorCode.IDENTITY_INCOMPLETE,
        CharacterCreationErrorCode.SPECIAL_KNOWLEDGE_INCOMPLETE,
        CharacterCreationErrorCode.SPECIAL_KNOWLEDGE_DUPLICATE,
        CharacterCreationErrorCode.KNOWLEDGE_LIMIT,
        CharacterCreationErrorCode.HERITAGE_ITEM_INVALID -> true
        else -> false
    }
}

object CharacterCreation {
    const val STEP_COUNT = 8
    const val SPECIAL_KNOWLEDGE_CHOICES = 5
    const val KNOWLEDGE_POINTS = 15

    fun specialKnowledges(character: Character) = character.learnedKnowledges + character.arcaneKnowledges + character.battleTechniques

    fun initialSpecialKnowledges(character: Character) = specialKnowledges(character).filter { it.specializationParentId.isBlank() }

    fun knowledgePointsSpent(character: Character): Int =
        character.attributes.sumOf { attribute -> attribute.skills.sumOf { it.value.coerceAtLeast(0) } } +
            specialKnowledges(character).sumOf { knowledge ->
                (knowledge.value - if (knowledge.specializationParentId.isNotBlank()) 1 else 0).coerceAtLeast(0)
            }

    fun attributePointsSpent(character: Character): Int =
        character.attributes.sumOf { it.value.coerceAtLeast(0) }

    fun heritageSpent(character: Character): Int = if (!character.isInCreation) 0 else character.inventory
        .filter { it.acquisitionSource == com.kinderman.sdo.domain.model.ItemAcquisitionSource.HERITAGE }
        .sumOf { it.initialCreationCost() }

    fun validate(character: Character): List<CharacterCreationError> = review(character).filter { it.blocksCreation }

    private fun review(character: Character): List<CharacterCreationError> = if (character.isHeritageReselection) {
        validateStep(7, character)
    } else {
        (1 until STEP_COUNT).flatMap { validateStep(it, character) }
    }

    fun validateStep(step: Int, character: Character): List<CharacterCreationError> = when (step) {
        1 -> validateIdentityStep(step, character)
        2 -> validateAttributesStep(step, character)
        3 -> validateSpecialKnowledgesStep(step, character)
        4 -> validateKnowledgePointsStep(step, character)
        5 -> validatePathStep(step, character)
        6 -> validatePowersStep(step, character)
        7 -> validateHeritageStep(step, character)
        else -> emptyList()
    }

    private fun validateIdentityStep(step: Int, character: Character): List<CharacterCreationError> = buildList {
        if (character.name.isBlank() || character.race.isBlank()) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.IDENTITY_INCOMPLETE, "Informe o nome e selecione a raça."))
        }
    }

    private fun validateAttributesStep(step: Int, character: Character): List<CharacterCreationError> = buildList {
        val limits = AptitudeEditLimits(character)
        if (character.attributes.any {
            it.value !in 0..limits.attributeBaseMaximum(it)
        }) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.ATTRIBUTE_VALUE_INVALID, "Atributos devem permanecer entre 0 e ${limits.attributeTotalMaximum}, incluindo os bônus raciais."))
        }
        if (attributePointsSpent(character) != 10) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.ATTRIBUTE_BUDGET, "Distribua exatamente 10 pontos-base entre os Atributos; bônus raciais não consomem esse orçamento."))
        }
    }

    private fun validateSpecialKnowledgesStep(step: Int, character: Character): List<CharacterCreationError> = buildList {
        val knowledges = initialSpecialKnowledges(character)
        if (knowledges.size != SPECIAL_KNOWLEDGE_CHOICES) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.SPECIAL_KNOWLEDGE_COUNT, "Escolha exatamente 5 Conhecimentos Especiais. Eles começam gratuitamente no nível 0."))
        }
        val hasIncomplete = knowledges.any { knowledge ->
            knowledge.name.isBlank() ||
                knowledge.attribute.isBlank() ||
                character.attributes.none { attribute -> attribute.acronym.equals(knowledge.attribute, true) }
        }
        if (hasIncomplete) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.SPECIAL_KNOWLEDGE_INCOMPLETE, "Todo Conhecimento Especial precisa de nome e Atributo relacionado válidos."))
        }
        val keys = knowledges.map { it.catalogEntryId.ifBlank { it.name.trim().lowercase() } }.filter(String::isNotBlank)
        if (keys.size != keys.distinct().size) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.SPECIAL_KNOWLEDGE_DUPLICATE, "Os 5 Conhecimentos Especiais devem ser únicos."))
        }
    }

    private fun validateKnowledgePointsStep(step: Int, character: Character): List<CharacterCreationError> = buildList {
        if (knowledgePointsSpent(character) != KNOWLEDGE_POINTS) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.KNOWLEDGE_BUDGET, "Distribua exatamente 15 pontos entre qualquer Conhecimento."))
        }
        val basicAboveLimit = character.attributes.any { attribute -> attribute.skills.any { it.value !in 0..5 } }
        val specialAboveLimit = specialKnowledges(character).any { knowledge -> knowledge.value !in 0..5 }
        if (basicAboveLimit || specialAboveLimit) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.KNOWLEDGE_LIMIT, "Valores-base de Conhecimento devem permanecer entre 0 e 5; bônus narrativos são aplicados separadamente."))
        }
        if (hasMissingMilestoneReward(character)) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.MILESTONE_REWARD_MISSING, "Escolha e confirme todas as recompensas obrigatórias dos níveis 3 e 5."))
        }
    }

    private fun hasMissingMilestoneReward(character: Character): Boolean = specialKnowledges(character).any { knowledge ->
        listOf(3, 5).any { level ->
            knowledge.value >= level && knowledge.milestoneRewards.none {
                it.level == level && it.rewardCatalogId.isNotBlank() && it.grantedEntityId.isNotBlank()
            }
        }
    }

    private fun hasValidPathDefinition(character: Character): Boolean =
        character.pathName.isNotBlank() &&
            character.pathPillars.size == 3 &&
            character.pathPillars.none(String::isBlank)

    private fun validatePathStep(step: Int, character: Character): List<CharacterCreationError> = buildList {
        if (!hasValidPathDefinition(character)) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.PATH_INCOMPLETE, "Selecione o Caminho e confirme seus 3 Pilares."))
        }
    }

    private fun validatePowersStep(step: Int, character: Character): List<CharacterCreationError> = buildList {
        val catalogedPath = character.powers.any { it.sourceType == PowerSourceType.PATH }
        val excludedSources = setOf(
            PowerSourceType.RACE,
            PowerSourceType.PATH,
            PowerSourceType.KNOWLEDGE,
            PowerSourceType.ITEM,
        )
        val initialPowers = character.powers.count { it.sourceType !in excludedSources }
        val powerSelectionIsValid = if (catalogedPath) {
            character.powers.count { it.sourceType == PowerSourceType.PATH } >= 2
        } else {
            initialPowers == 2
        }
        if (!hasValidPathDefinition(character) || !powerSelectionIsValid) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.PATH_INCOMPLETE, "Defina o Caminho, os 3 Pilares e exatamente 2 Poderes iniciais."))
        }
    }

    private fun validateHeritageStep(step: Int, character: Character): List<CharacterCreationError> = buildList {
        val heritageItems = character.inventory.filter { it.acquisitionSource == ItemAcquisitionSource.HERITAGE }
        if (heritageItems.any { it.heritageCost == null || it.heritageCost < 0 }) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.HERITAGE_ITEM_INVALID, "Todo item de Herança precisa possuir custo de PH válido."))
        }
        if (heritageSpent(character) != ItemCreationRules.HERITAGE_BUDGET) {
            add(CharacterCreationError(step, CharacterCreationErrorCode.HERITAGE_BUDGET, "Use exatamente os ${ItemCreationRules.HERITAGE_BUDGET} Pontos de Herança antes de continuar."))
        }
    }

    fun stepError(step: Int, character: Character): String? = validateStep(step, character).firstOrNull()?.message

    fun flowError(step: Int, character: Character): String? {
        val issues = if (step == STEP_COUNT) review(character) else validateStep(step, character)
        return issues.firstOrNull { it.blocksCreation }?.message
    }

    fun guidance(step: Int, character: Character): String? =
        validateStep(step, character).firstOrNull { !it.blocksCreation }?.let { "Sugestão da mesa: ${it.message}" }

    fun reopenHeritage(character: Character): Character {
        require(!character.isInCreation) { "A ficha ainda está em criação." }
        return character.copy(
            creationStatus = CharacterCreationStatus.DRAFT,
            creationStep = 7,
            itemCreationDraft = null,
            inventory = character.inventory.filterNot { it.acquisitionSource == ItemAcquisitionSource.HERITAGE },
        ).withValidInventoryStates().synchronizeItemPowers()
    }

    fun finish(character: Character, now: Long = System.currentTimeMillis(), initialize: Boolean = false): Character {
        val errors = validate(character)
        require(errors.isEmpty()) { errors.first().message }
        val startingItems = buildList {
            if (character.inventory.none { it.name.equals("Roupas simples", true) }) add(InventoryItem(
                name = "Roupas simples",
                category = "Acessório",
                region = "Torso",
                quantity = 1,
                acquisitionSource = ItemAcquisitionSource.NARRATIVE,
            ))
            if (character.inventory.none { it.name.equals("Objeto pessoal", true) }) add(InventoryItem(name = "Objeto pessoal", category = "Item", effect = "Sem efeito mecânico.", quantity = 1, acquisitionSource = ItemAcquisitionSource.NARRATIVE))
        }
        val completed = character.copy(
            creationStatus = CharacterCreationStatus.COMPLETED,
            creationStep = STEP_COUNT,
            creationCompletedAt = now,
            creationRulesVersion = maxOf(character.creationRulesVersion, 2),
            itemCreationDraft = null,
        )
        if (!initialize || character.isHeritageReselection) return completed
        return completed.copy(
            money = character.money.coerceAtLeast(100),
            inventory = character.inventory + startingItems,
            life = character.life.copy(current = character.lifeMaximum, maximum = character.lifeMaximum),
            sanity = character.sanity.copy(current = character.sanityMaximum, maximum = character.sanityMaximum),
            arcane = character.arcane.copy(current = character.arcaneMaximum, maximum = character.arcaneMaximum),
            energy = character.energy.copy(current = character.energyMaximum, maximum = character.energyMaximum),
        )
    }
}
