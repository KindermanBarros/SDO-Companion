package com.kinderman.sdo.domain.catalog

import com.kinderman.sdo.domain.model.AbilitySource
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.SpecialKnowledge
import com.kinderman.sdo.domain.model.KnowledgeMilestoneReward
import com.kinderman.sdo.domain.model.KnowledgeMilestoneRewardType
import com.kinderman.sdo.domain.model.PowerSourceType
import com.kinderman.sdo.domain.model.withAddedAbility
import com.kinderman.sdo.domain.model.withAddedPower
import com.kinderman.sdo.domain.model.normalizeAbilityName

data class InitialKnowledgeAllocation(
    val selections: List<SpecialKnowledge>,
    val distributedPoints: Int,
) {
    fun validate() {
        require(selections.size == 5) { "A criação exige exatamente 5 escolhas de Conhecimentos e Técnicas." }
        require(selections.all { it.value == 0 }) { "Cada escolha inicial deve começar gratuitamente no nível 0." }
        require(selections.all { it.attribute.isNotBlank() }) { "Cada escolha exige um Atributo base permanente." }
        require(distributedPoints == 15) { "Os 15 Pontos de Conhecimento devem ser gastos integralmente na criação." }
    }
}

fun Character.hasKnowledgeAttribute(knowledge: SpecialKnowledge): Boolean =
    knowledge.attribute.isNotBlank() && attributes.any {
        it.acronym.equals(knowledge.attribute.trim(), ignoreCase = true)
    }

fun Character.maximumKnowledgeLevel(knowledge: SpecialKnowledge): Int =
    if (hasKnowledgeAttribute(knowledge)) {
        minOf(5, permanentAttributeValue(knowledge.attribute.trim())).coerceAtLeast(0)
    } else {
        0
    }

fun Character.withKnowledgeLevel(knowledgeId: String, requestedLevel: Int, catalog: List<CatalogEntry>): Character {
    val current = allSpecialKnowledges().firstOrNull { it.id == knowledgeId } ?: return this
    val level = allowedKnowledgeLevel(current, requestedLevel)
    val reached = current.reachedMilestones(level)
    val updatedKnowledge = current.copy(value = level, milestoneLevels = reached.sorted())
    val updated = replaceKnowledge(updatedKnowledge)
    if (!current.isRunic()) return updated
    val newlyReached = reached - current.milestoneLevels.toSet()
    return updated.grantRunicMilestoneAbilities(current, level, newlyReached, catalog)
}

private fun SpecialKnowledge.reachedMilestones(level: Int): Set<Int> = buildSet {
    addAll(milestoneLevels)
    if (level >= 3) add(3)
    if (level >= 5) add(5)
    if (isRunic() && level >= 1) add(1)
}

private fun Character.grantRunicMilestoneAbilities(
    knowledge: SpecialKnowledge,
    level: Int,
    newlyReached: Set<Int>,
    catalog: List<CatalogEntry>,
): Character {
    val sourceLevels = newlyReached.mapTo(hashSetOf(), ::runicSourceLevelForMilestone)
    val granted = catalog.filter { entry ->
        entry.kind == CatalogKind.RUNE &&
            entry.runePackage.isNotBlank() &&
            entry.sourceLevel in sourceLevels
    }
    return granted.fold(this) { acc, entry ->
        val alreadyOwned = acc.mysticAbilities.any {
            it.catalogEntryId == entry.id || it.name.equals(entry.name, true)
        }
        if (alreadyOwned) {
            acc
        } else {
            acc.copy(
                mysticAbilities = acc.mysticAbilities + entry.toMysticAbility().copy(
                    canonicalSource = AbilitySource.KNOWLEDGE,
                    knowledgeId = knowledge.id,
                    knowledgeLevel = level,
                ),
            )
        }
    }
}

private fun runicSourceLevelForMilestone(milestone: Int): Int = when (milestone) {
    1 -> 1
    3 -> 2
    5 -> 3
    else -> -1
}

/** Starts a level transition. Levels 3 and 5 are transactional: the value is only committed
 * after every crossed milestone has a persisted reward. */
fun Character.requestKnowledgeLevel(knowledgeId: String, requestedLevel: Int, catalog: List<CatalogEntry>): Character {
    val current = allSpecialKnowledges().firstOrNull { it.id == knowledgeId } ?: return this
    require(current.pendingMilestoneLevels.isEmpty()) { "Resolva a recompensa pendente antes de alterar novamente o nível." }
    val target = allowedKnowledgeLevel(current, requestedLevel)
    val pending = listOf(3, 5).filter { it > current.value && it <= target && current.milestoneRewards.none { reward -> reward.level == it } }
    if (pending.isEmpty()) return withKnowledgeLevel(knowledgeId, target, catalog)
    return replaceKnowledge(current.copy(pendingMilestoneLevels = pending, pendingTargetLevel = target))
}

fun Character.cancelKnowledgeLevelRequest(knowledgeId: String): Character {
    val current = allSpecialKnowledges().firstOrNull { it.id == knowledgeId } ?: return this
    return replaceKnowledge(current.copy(pendingMilestoneLevels = emptyList(), pendingTargetLevel = null))
}

fun Character.resolveKnowledgeMilestone(knowledgeId: String, rewardEntry: CatalogEntry, catalog: List<CatalogEntry>): Character {
    val current = allSpecialKnowledges().firstOrNull { it.id == knowledgeId }
        ?: error("Conhecimento do marco não encontrado.")
    val milestone = pendingKnowledgeMilestone(current)
    require(rewardEntry in this.eligibleMilestoneRewards(current, catalog)) { "A recompensa não é permitida para este Conhecimento." }
    var result = this
    val record = when (rewardEntry.kind) {
        CatalogKind.POWER -> {
            val granted = rewardEntry.toStructuredPower(PowerSourceType.KNOWLEDGE, current.id)
            result = result.withAddedPower(granted)
            KnowledgeMilestoneReward(milestone, KnowledgeMilestoneRewardType.POWER, rewardEntry.id, granted.id)
        }
        CatalogKind.MAGIC, CatalogKind.RUNE -> {
            val granted = rewardEntry.toMysticAbility().copy(knowledgeId = current.id, knowledgeLevel = milestone)
            result = result.withAddedAbility(granted)
            KnowledgeMilestoneReward(milestone, KnowledgeMilestoneRewardType.MYSTIC_ABILITY, rewardEntry.id, granted.id)
        }
        CatalogKind.ACQUIRED_KNOWLEDGE, CatalogKind.ARCANE_KNOWLEDGE, CatalogKind.BATTLE_TECHNIQUE -> {
            val parentKind = result.knowledgeKind(current, catalog)
            require(rewardEntry.kind == parentKind && rewardEntry.group.contains("especializa", true)) {
                "A especialização não pertence à categoria deste Conhecimento."
            }
            val granted = rewardEntry.toSpecialKnowledge().copy(
                value = 1, attribute = current.attribute, specializationParentId = current.id,
            )
            require(result.allSpecialKnowledges().none { it.catalogEntryId == granted.catalogEntryId && it.specializationParentId == current.id })
            result = when (parentKind) {
                CatalogKind.ACQUIRED_KNOWLEDGE -> result.copy(learnedKnowledges = result.learnedKnowledges + granted)
                CatalogKind.ARCANE_KNOWLEDGE -> result.copy(arcaneKnowledges = result.arcaneKnowledges + granted)
                else -> result.copy(battleTechniques = result.battleTechniques + granted)
            }
            KnowledgeMilestoneReward(milestone, KnowledgeMilestoneRewardType.SPECIALIZATION, rewardEntry.id, granted.id)
        }
        else -> error("Tipo de recompensa de marco não suportado.")
    }
    val afterGrant = result.allSpecialKnowledges().first { it.id == knowledgeId }
    val remaining = afterGrant.pendingMilestoneLevels.drop(1)
    val target = afterGrant.pendingTargetLevel ?: milestone
    val completed = afterGrant.copy(
        milestoneRewards = afterGrant.milestoneRewards + record,
        milestoneLevels = (afterGrant.milestoneLevels + milestone).distinct().sorted(),
        pendingMilestoneLevels = remaining,
        pendingTargetLevel = target.takeIf { remaining.isNotEmpty() },
    )
    result = result.replaceKnowledge(completed)
    return if (remaining.isEmpty()) result.withKnowledgeLevel(knowledgeId, target, catalog) else result
}

fun Character.resolveKnowledgeSpecialization(knowledgeId: String, name: String, catalog: List<CatalogEntry>): Character {
    val current = allSpecialKnowledges().firstOrNull { it.id == knowledgeId }
        ?: error("Conhecimento do marco não encontrado.")
    val milestone = pendingKnowledgeMilestone(current)
    require(name.isNotBlank()) { "Informe o nome da especialização." }
    val kind = knowledgeKind(current, catalog)
    require(kind in setOf(CatalogKind.ACQUIRED_KNOWLEDGE, CatalogKind.ARCANE_KNOWLEDGE, CatalogKind.BATTLE_TECHNIQUE))
    require(allSpecialKnowledges().none { it.name.equals(name.trim(), true) }) { "Já existe um Conhecimento com esse nome." }
    val specialization = SpecialKnowledge(
        name = name.trim(), attribute = current.attribute, value = 1,
        category = "Especialização", specializationParentId = current.id,
        source = "Marco de ${current.name} — nível $milestone",
    )
    var result = when (kind) {
        CatalogKind.ACQUIRED_KNOWLEDGE -> copy(learnedKnowledges = learnedKnowledges + specialization)
        CatalogKind.ARCANE_KNOWLEDGE -> copy(arcaneKnowledges = arcaneKnowledges + specialization)
        else -> copy(battleTechniques = battleTechniques + specialization)
    }
    val afterGrant = result.allSpecialKnowledges().first { it.id == knowledgeId }
    val remaining = afterGrant.pendingMilestoneLevels.drop(1)
    val target = afterGrant.pendingTargetLevel ?: milestone
    result = result.replaceKnowledge(afterGrant.copy(
        milestoneRewards = afterGrant.milestoneRewards + KnowledgeMilestoneReward(
            milestone, KnowledgeMilestoneRewardType.SPECIALIZATION, "specialization:${specialization.id}", specialization.id,
        ),
        milestoneLevels = (afterGrant.milestoneLevels + milestone).distinct().sorted(),
        pendingMilestoneLevels = remaining,
        pendingTargetLevel = target.takeIf { remaining.isNotEmpty() },
    ))
    return if (remaining.isEmpty()) result.withKnowledgeLevel(knowledgeId, target, catalog) else result
}

/** Uses collection membership for manual and older entries without a catalog category. */
fun Character.eligibleMilestoneRewards(knowledge: SpecialKnowledge, catalog: List<CatalogEntry>): List<CatalogEntry> =
    if (hasKnowledgeAttribute(knowledge)) {
        eligibleMilestoneRewards(knowledge, catalog, knowledgeKind(knowledge, catalog))
    } else {
        emptyList()
    }

fun eligibleMilestoneRewards(knowledge: SpecialKnowledge, catalog: List<CatalogEntry>): List<CatalogEntry> =
    eligibleMilestoneRewards(knowledge, catalog, catalogKnowledgeKind(knowledge, catalog))

private fun eligibleMilestoneRewards(
    knowledge: SpecialKnowledge,
    catalog: List<CatalogEntry>,
    kind: CatalogKind?,
): List<CatalogEntry> {
    if (knowledge.attribute.isBlank()) return emptyList()
    val allowedKinds = when (kind) {
        CatalogKind.ACQUIRED_KNOWLEDGE, CatalogKind.BATTLE_TECHNIQUE -> setOf(CatalogKind.POWER)
        CatalogKind.ARCANE_KNOWLEDGE -> setOf(CatalogKind.POWER, CatalogKind.MAGIC, CatalogKind.RUNE)
        else -> emptySet()
    }
    val knowledgeAttributes = catalog
        .filter { it.kind in knowledgeCatalogKinds }
        .associate { normalizeAbilityName(it.name) to it.relatedAttribute }
    val knowledgeName = normalizeAbilityName(knowledge.name)
    return catalog.filter { entry ->
        val attribute = entry.relatedAttribute.ifBlank {
            val sourceName = normalizeAbilityName(entry.sourceKnowledge)
            knowledgeAttributes[sourceName].orEmpty().ifBlank {
                knowledge.attribute.takeIf { sourceName.isNotBlank() && sourceName == knowledgeName }.orEmpty()
            }
        }
        attribute.trim().equals(knowledge.attribute.trim(), ignoreCase = true) &&
            (entry.kind in allowedKinds ||
                (entry.kind == kind && entry.group.contains("especializa", true)))
    }.distinctBy(CatalogEntry::id)
}

private val knowledgeCatalogKinds = setOf(
    CatalogKind.ACQUIRED_KNOWLEDGE, CatalogKind.ARCANE_KNOWLEDGE, CatalogKind.BATTLE_TECHNIQUE,
)

private fun Character.allowedKnowledgeLevel(knowledge: SpecialKnowledge, requestedLevel: Int): Int {
    require(requestedLevel <= knowledge.value || hasKnowledgeAttribute(knowledge)) {
        "Defina o Atributo principal antes de aumentar o nível do Conhecimento."
    }
    return requestedLevel.coerceIn(0, maximumKnowledgeLevel(knowledge))
}

private fun Character.pendingKnowledgeMilestone(knowledge: SpecialKnowledge): Int {
    val milestone = knowledge.pendingMilestoneLevels.firstOrNull() ?: error("Não existe marco pendente.")
    require(hasKnowledgeAttribute(knowledge)) { "Defina o Atributo principal do Conhecimento." }
    require(milestone <= maximumKnowledgeLevel(knowledge)) {
        "O Atributo principal não permite alcançar o nível desta recompensa."
    }
    return milestone
}

private fun catalogKnowledgeKind(knowledge: SpecialKnowledge, catalog: List<CatalogEntry>): CatalogKind? =
    catalog.firstOrNull { it.id == knowledge.catalogEntryId }?.kind
        ?: runCatching { CatalogKind.valueOf(knowledge.category) }.getOrNull()

private fun Character.knowledgeKind(knowledge: SpecialKnowledge, catalog: List<CatalogEntry>): CatalogKind? = when {
    learnedKnowledges.any { it.id == knowledge.id } -> CatalogKind.ACQUIRED_KNOWLEDGE
    arcaneKnowledges.any { it.id == knowledge.id } -> CatalogKind.ARCANE_KNOWLEDGE
    battleTechniques.any { it.id == knowledge.id } -> CatalogKind.BATTLE_TECHNIQUE
    else -> catalogKnowledgeKind(knowledge, catalog)
}

fun Character.withKnowledgeMilestoneReward(
    knowledgeId: String,
    reward: KnowledgeMilestoneReward,
): Character {
    require(reward.level == 3 || reward.level == 5) { "Marcos de Conhecimento válidos existem apenas nos níveis 3 e 5." }
    require(reward.rewardCatalogId.isNotBlank() && reward.grantedEntityId.isNotBlank()) { "A recompensa do marco precisa estar vinculada ao catálogo e ao registro concedido." }
    val current = allSpecialKnowledges().firstOrNull { it.id == knowledgeId }
        ?: error("Conhecimento do marco não encontrado.")
    require(current.value >= reward.level) { "O Conhecimento ainda não atingiu o nível desta recompensa." }
    require(current.milestoneRewards.none { it.level == reward.level }) { "Este marco já possui uma recompensa registrada." }
    val updated = current.copy(milestoneRewards = current.milestoneRewards + reward)
    return copy(
        learnedKnowledges = learnedKnowledges.replaceKnowledge(updated),
        arcaneKnowledges = arcaneKnowledges.replaceKnowledge(updated),
        battleTechniques = battleTechniques.replaceKnowledge(updated),
    )
}

private fun Character.replaceKnowledge(value: SpecialKnowledge) = copy(
    learnedKnowledges = learnedKnowledges.replaceKnowledge(value),
    arcaneKnowledges = arcaneKnowledges.replaceKnowledge(value),
    battleTechniques = battleTechniques.replaceKnowledge(value),
)

private fun Character.allSpecialKnowledges() = learnedKnowledges + arcaneKnowledges + battleTechniques
private fun SpecialKnowledge.isRunic() = name.equals("Rúnico", true) || name.equals("Runas", true)
private fun List<SpecialKnowledge>.replaceKnowledge(value: SpecialKnowledge) = map { if (it.id == value.id) value else it }
