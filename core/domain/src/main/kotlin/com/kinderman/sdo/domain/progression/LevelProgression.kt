package com.kinderman.sdo.domain.progression

import com.kinderman.sdo.domain.catalog.toSpecialKnowledge
import com.kinderman.sdo.domain.catalog.toStructuredPower
import com.kinderman.sdo.domain.catalog.maximumKnowledgeLevel
import com.kinderman.sdo.domain.model.AttributeValue
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.PowerSourceType
import com.kinderman.sdo.domain.model.ProgressionRecord
import com.kinderman.sdo.domain.model.ProgressionReward
import com.kinderman.sdo.domain.model.ProgressionRewardType
import com.kinderman.sdo.domain.model.basicKnowledgeId
import com.kinderman.sdo.domain.model.AuditableChoice
import com.kinderman.sdo.domain.model.CatalogEntryId
import com.kinderman.sdo.domain.model.CatalogReference
import com.kinderman.sdo.domain.model.ChoiceKind
import com.kinderman.sdo.domain.model.EntityId
import com.kinderman.sdo.domain.model.NarrativeSourceId
import com.kinderman.sdo.domain.model.SourceRef
import com.kinderman.sdo.domain.model.allCanonicalAbilitiesSafely

object LevelProgression {
    const val MIN_LEVEL = 1
    const val MAX_LEVEL = 20

    fun levelsBetween(current: Int, target: Int): List<Int> {
        require(current in MIN_LEVEL..MAX_LEVEL && target in MIN_LEVEL..MAX_LEVEL)
        require(target > current)
        return ((current + 1)..target).toList()
    }

    fun apply(
        character: Character,
        target: Int,
        rewards: List<ProgressionReward>,
        catalog: List<CatalogEntry>,
        now: Long = System.currentTimeMillis(),
    ): Character {
        val levels = levelsBetween(character.level, target)
        validateRewards(character, levels, rewards)
        val progressed = applyLevelUpProgression(character, levels, rewards, catalog)
        val record = ProgressionRecord(
            previousLevel = character.level,
            newLevel = target,
            rewards = rewards + buildAutomaticRewards(levels),
            appliedAt = now,
        )
        return progressed.copy(
            level = target,
            progressionHistory = progressed.progressionHistory + record,
            progression = progressed.progression.register(buildAuditChoice(record, now)),
        )
    }

    private fun validateRewards(
        character: Character,
        levels: List<Int>,
        rewards: List<ProgressionReward>,
    ) {
        require(rewards.all { it.level in levels })
        levels.forEach { level -> validateLevelRewards(level, rewards) }
        require(rewards.all { it.stableId.isNotBlank() }) { "Toda recompensa precisa de um vínculo por ID." }
        val alreadyApplied = character.progressionHistory
            .flatMap { it.rewards }
            .mapTo(hashSetOf()) { Triple(it.level, it.type, it.stableId) }
        require(rewards.none { Triple(it.level, it.type, it.stableId) in alreadyApplied }) {
            "Esta recompensa já foi aplicada."
        }
    }

    private fun validateLevelRewards(level: Int, rewards: List<ProgressionReward>) {
        val levelRewards = rewards.filter { it.level == level }
        require(levelRewards.count { it.type == ProgressionRewardType.KNOWLEDGE } == 1) {
            "Escolha um Conhecimento no nível $level."
        }
        require(levelRewards.count { it.type == ProgressionRewardType.RESOURCE } == 1) {
            "Escolha Arcano ou Energia no nível $level."
        }
        require(levelRewards.count { it.type == ProgressionRewardType.ATTRIBUTE } == expectedAttributeRewards(level))
        if (level % 5 == 0) {
            require(levelRewards.count { it.type == ProgressionRewardType.NEW_KNOWLEDGE } == 1)
            require(levelRewards.count { it.type in pathMilestoneRewardTypes } == 1)
        }
    }

    private fun expectedAttributeRewards(level: Int): Int =
        (if (level % 2 == 0) 1 else 0) + (if (level % 5 == 0) 1 else 0)

    private fun applyLevelUpProgression(
        character: Character,
        levels: List<Int>,
        rewards: List<ProgressionReward>,
        catalog: List<CatalogEntry>,
    ): Character = levels.fold(character) { current, level ->
        val withBaseBonuses = current.copy(
            progressionLifeBonus = current.progressionLifeBonus + 1 + current.vitalityValue(),
            progressionSanityBonus = current.progressionSanityBonus + 1,
        )
        val withRewards = rewards
            .filter { it.level == level }
            .fold(withBaseBonuses) { acc, reward -> acc.applyReward(reward, catalog) }
        if (level % 5 == 0) {
            withRewards.copy(progressionEnergyBonus = withRewards.progressionEnergyBonus + 1)
        } else {
            withRewards
        }
    }

    private fun buildAutomaticRewards(levels: List<Int>): List<ProgressionReward> = levels.flatMap { level ->
        buildList {
            add(ProgressionReward(level, ProgressionRewardType.RESOURCE, "LIFE"))
            add(ProgressionReward(level, ProgressionRewardType.RESOURCE, "SANITY"))
            if (level % 5 == 0) add(ProgressionReward(level, ProgressionRewardType.RESOURCE, "ENERGY_MILESTONE"))
        }
    }

    private fun buildAuditChoice(record: ProgressionRecord, now: Long): AuditableChoice = AuditableChoice(
        id = EntityId("progression:${record.id}"),
        kind = ChoiceKind.PROGRESSION,
        option = CatalogReference(CatalogEntryId("progression:${record.previousLevel}-${record.newLevel}"), 1),
        source = SourceRef.Narrative(NarrativeSourceId("level-progression")),
        grantedEntityIds = record.rewards.mapIndexed { index, reward ->
            EntityId("progression:${record.id}:$index:${reward.type}:${reward.targetId}:${reward.catalogEntryId}")
        },
        chosenAt = now,
    )
}

private val pathMilestoneRewardTypes = setOf(
    ProgressionRewardType.PATH_POWER,
    ProgressionRewardType.PATH_ENHANCEMENT,
)

private fun Character.applyReward(reward: ProgressionReward, catalog: List<CatalogEntry>): Character = when (reward.type) {
    ProgressionRewardType.RESOURCE -> applyResourceReward(reward.targetId)
    ProgressionRewardType.ATTRIBUTE -> copy(attributes = attributes.increment(reward.targetId))
    ProgressionRewardType.KNOWLEDGE -> incrementKnowledge(reward.targetId)
    ProgressionRewardType.NEW_KNOWLEDGE -> applyNewKnowledgeReward(reward.catalogEntryId, catalog)
    ProgressionRewardType.PATH_POWER -> applyPathPowerReward(reward.catalogEntryId, catalog)
    ProgressionRewardType.PATH_ENHANCEMENT -> applyPathEnhancementReward(reward.targetId)
}

private fun Character.applyResourceReward(targetId: String): Character = when (targetId) {
    "ARCANE" -> copy(progressionArcaneBonus = progressionArcaneBonus + 1)
    "ENERGY" -> copy(progressionEnergyBonus = progressionEnergyBonus + 1)
    else -> error("Recurso inválido.")
}

private fun Character.applyNewKnowledgeReward(catalogEntryId: String, catalog: List<CatalogEntry>): Character {
    val entry = catalog.firstOrNull { it.id == catalogEntryId && it.kind in knowledgeKinds }
        ?: error("Conhecimento de progressão não encontrado no catálogo.")
    require((learnedKnowledges + arcaneKnowledges + battleTechniques).none { it.catalogEntryId == entry.id })
    val knowledge = entry.toSpecialKnowledge().copy(value = 1)
    return when (entry.kind) {
        CatalogKind.ACQUIRED_KNOWLEDGE -> copy(learnedKnowledges = learnedKnowledges + knowledge)
        CatalogKind.ARCANE_KNOWLEDGE -> copy(arcaneKnowledges = arcaneKnowledges + knowledge)
        else -> copy(battleTechniques = battleTechniques + knowledge)
    }
}

private fun Character.applyPathPowerReward(catalogEntryId: String, catalog: List<CatalogEntry>): Character {
    val entry = catalog.firstOrNull { it.id == catalogEntryId && it.kind == CatalogKind.POWER }
        ?: error("Poder de progressão não encontrado no catálogo.")
    require(powers.none { it.catalogEntryId == entry.id })
    return copy(powers = powers + entry.toStructuredPower(PowerSourceType.PATH, pathName))
}

private fun Character.applyPathEnhancementReward(targetId: String): Character {
    val power = powers.firstOrNull { it.id == targetId && it.sourceType == PowerSourceType.PATH }
        ?: error("Poder de Caminho não encontrado para aprimoramento.")
    require(power.enhancements.isNotBlank() && !power.enhancements.equals("Sem aprimoramento publicado", true))
    val enhancedEffect = power.effect + "\n\nAPRIMORAMENTO CONCEDIDO:\n" + power.enhancements
    return copy(
        powers = powers.map { if (it.id == power.id) it.copy(effect = enhancedEffect, enhancements = "") else it },
        abilities = allCanonicalAbilitiesSafely().map {
            if (it.id == power.id) it.copy(effect = enhancedEffect, revision = it.revision + 1) else it
        },
    )
}

private val knowledgeKinds = setOf(CatalogKind.ACQUIRED_KNOWLEDGE, CatalogKind.ARCANE_KNOWLEDGE, CatalogKind.BATTLE_TECHNIQUE)

private val ProgressionReward.stableId: String
    get() = when (type) {
        ProgressionRewardType.NEW_KNOWLEDGE, ProgressionRewardType.PATH_POWER -> catalogEntryId
        ProgressionRewardType.PATH_ENHANCEMENT -> targetId
        else -> targetId
    }

private fun List<AttributeValue>.increment(acronym: String): List<AttributeValue> = map {
    if (it.acronym == acronym) it.copy(value = (it.value + 1).coerceAtMost(10)) else it
}.also { require(it.any { value -> value.acronym == acronym }) }

private fun Character.incrementKnowledge(id: String): Character {
    fun update(values: List<com.kinderman.sdo.domain.model.SpecialKnowledge>) = values.map {
        if (it.id == id) it.copy(value = (it.value + 1).coerceAtMost(5)) else it
    }
    val basic = attributes.any { attribute -> attribute.skills.any { basicKnowledgeId(attribute.acronym, it.name) == id && it.value < 5 } }
    if (basic) return copy(attributes = attributes.map { attribute ->
        attribute.copy(skills = attribute.skills.map { skill ->
            if (basicKnowledgeId(attribute.acronym, skill.name) == id) skill.copy(value = skill.value + 1) else skill
        })
    })
    val knowledge = (learnedKnowledges + arcaneKnowledges + battleTechniques).firstOrNull { it.id == id }
    require(knowledge != null && knowledge.value < maximumKnowledgeLevel(knowledge)) {
        "Conhecimento sem Atributo principal, inválido ou no máximo permitido."
    }
    return copy(learnedKnowledges = update(learnedKnowledges), arcaneKnowledges = update(arcaneKnowledges), battleTechniques = update(battleTechniques))
}

private fun Character.vitalityValue(): Int = attributes.firstOrNull { it.acronym == "VIG" }
    ?.skills?.firstOrNull { it.name == "Vitalidade" }?.let { it.value + it.modifier }?.coerceAtLeast(0) ?: 0
