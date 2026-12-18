package com.kinderman.sdo.domain.model

import kotlinx.serialization.Serializable

const val DIVINE_VESSEL_LINK_ID = "receptaculo-fisico"

@Serializable
enum class DivineLinkKind(
    val capacityCost: Int,
    val label: String,
) {
    ANCHOR(1, "Âncora / Arauto"),
    AVATAR(2, "Avatar"),
}

@Serializable
enum class DivineLinkTargetType(val label: String) {
    CAMPAIGN_COMPANION("Companheiro de mesa"),
    MANUAL_NPC("NPC / Criatura"),
    VESSEL("Receptáculo físico"),
}

/** List order is creation order; unsupported links suspend newest first. */
@Serializable
data class DivineLink(
    val id: String = "",
    val kind: DivineLinkKind = DivineLinkKind.ANCHOR,
    val active: Boolean = true,
    val targetType: DivineLinkTargetType = DivineLinkTargetType.MANUAL_NPC,
    val targetCharacterId: String = "",
    val targetName: String = "",
    val notes: String = "",
    val grantedAbilities: List<Ability> = emptyList(),
) {
    fun displayName(charactersById: Map<String, Character> = emptyMap()): String =
        charactersById[targetCharacterId]?.name?.takeIf(String::isNotBlank)
            ?: targetName.takeIf(String::isNotBlank)
            ?: if (id == DIVINE_VESSEL_LINK_ID) "Receptáculo Físico" else id

    companion object {
        val allowedGrantedKinds: Set<AbilityKind> = setOf(AbilityKind.POWER, AbilityKind.SPELL)

        fun defaultGrantedAbility(kind: AbilityKind, deityName: String = ""): Ability {
            val resolvedKind = if (kind in allowedGrantedKinds) kind else AbilityKind.POWER
            val cost = if (resolvedKind == AbilityKind.SPELL) {
                AbilityCost.SpellCost(1)
            } else {
                AbilityCost.PowerCost(1, SpendableResource.PE)
            }
            val sourceLabel = deityName.trim().ifBlank { "divine-link" }
            return Ability(
                name = if (resolvedKind == AbilityKind.SPELL) "Magia Concedida" else "Poder Concedido",
                kind = resolvedKind,
                source = Source.narrative(NarrativeSourceId("divine-link:$sourceLabel")),
                cost = cost,
            )
        }
    }
}

@Serializable
enum class DivineFate { ACTIVE, DEFEATED, SEALED, ERASED }

fun Character.currentDivinePillars(): DivinePillars =
    DivinePillarKind.entries.fold(DivinePillars()) { result, pillar ->
        result.with(pillar, divineAscension.pillars.get(pillar) -
            (divineRuntime.pillarSuppression.get(pillar) +
                divineRuntime.scenePillarSuppression.get(pillar)).coerceAtMost(2))
    }

fun Character.divineLinkCapacity(): Int = 2 * currentDivinePillars().presenca

fun Character.divineLinkLoad(): Int =
    divineRuntime.links.filter { it.active }.sumOf { it.kind.capacityCost }

fun Character.divineLinkOverloadCost(): Int =
    (divineLinkLoad() - divineLinkCapacity()).coerceAtLeast(0)

fun Character.isConceptualDeity(): Boolean = derivedDivineEffects().usesConceptualPillars

/** A deity's physical Receptáculo is valid only while alive (PV > 0) and the deity is ACTIVE. */
fun Character.isVesselAlive(): Boolean =
    life.current > 0 && divineRuntime.divineFate == DivineFate.ACTIVE

/** True when tactical Receptáculo mechanics apply (always true for tactical tiers). */
fun Character.isVesselOperational(): Boolean =
    !isConceptualDeity() || (divineRuntime.vesselActive && isVesselAlive())

/** True when Receptáculo tactical sheet tabs should be visible. */
fun Character.showsVesselTabs(): Boolean =
    !isConceptualDeity() || (isVesselOperational() && !divineRuntime.hideVesselTabs)

/** Defeat is banishment, not death; metaphysical acts remain available. */
fun Character.canPerformDivineActs(): Boolean =
    divineRuntime.divineFate != DivineFate.SEALED &&
        divineRuntime.divineFate != DivineFate.ERASED

fun Character.canDelegateDivinePower(): Boolean = canPerformDivineActs()

fun Character.divineLinkValidationError(link: DivineLink, sceneId: String): String? = when {
    !canDelegateDivinePower() -> "A deidade não pode delegar poder neste estado."
    link.id.isBlank() || sceneId.isBlank() -> "Informe o vínculo e a cena."
    link.grantedAbilities.any { it.kind !in DivineLink.allowedGrantedKinds } ->
        "Apenas Poderes ou Magias podem ser entregues por um vínculo divino."
    else -> null
}

fun Character.eligibleCompanionTargets(characters: List<Character>): List<Character> {
    val activeCampaign = normalizeCampaignId(campaignId)
    return characters.filter { candidate ->
        !candidate.deleted &&
            candidate.id != id &&
            (activeCampaign.isBlank() || normalizeCampaignId(candidate.campaignId) == activeCampaign)
    }.sortedBy { it.name.lowercase() }
}

fun Character.canCastDomainAct(pdCost: Int): Boolean {
    val effects = derivedDivineEffects()
    return canPerformDivineActs() &&
        !effects.domainActsBlockedByTabu &&
        pdCost >= 0 &&
        destiny.current >= pdCost
}

fun Character.domainActAbilities(): List<Ability> = allCanonicalAbilitiesSafely().filter { ability ->
    if (ability.id.startsWith("divine-passive:") || ability.execution.kind == ExecutionKind.Passive) {
        return@filter false
    }
    val cost = ability.cost as? AbilityCost.PowerCost
    cost != null && (cost.resource == SpendableResource.PD || cost.isDivineOrLuckBased)
}

fun Character.divineFateValidationError(
    fate: DivineFate,
    causeId: String,
    establishedVulnerabilityId: String = "",
): String? = when {
    causeId.isBlank() -> "Informe a causa narrativa."
    causeId in divineRuntime.divineFateCauseIds -> "Esta causa já foi aplicada."
    divineRuntime.divineFate == DivineFate.ERASED -> "A essência foi apagada."
    fate == DivineFate.ERASED -> "O apagamento exige conflito divino e acesso à essência."
    fate == DivineFate.SEALED && establishedVulnerabilityId.isBlank() ->
        "O selamento exige uma vulnerabilidade estabelecida."
    else -> null
}

fun Character.divineSuppressionValidationError(
    amount: Int,
    causeId: String,
    sceneId: String,
): String? = when {
    amount !in 1..2 -> "A supressão deve ser de 1 ou 2 pontos."
    causeId.isBlank() || sceneId.isBlank() -> "Informe a causa e a cena."
    causeId in divineRuntime.suppressionCauseIds -> "Esta causa já foi aplicada."
    else -> null
}

fun Character.divineRestorationValidationError(
    pillar: DivinePillarKind,
    sceneId: String,
    sessionId: String,
    causeResolved: Boolean = false,
): String? = when {
    !causeResolved -> "O Mestre deve confirmar a resolução da causa."
    sceneId.isBlank() || sessionId.isBlank() -> "Informe a cena e a sessão."
    sceneId in divineRuntime.restorativeSceneIds -> "Esta cena já restaurou um Pilar."
    sessionId in divineRuntime.restorationSessionIds -> "A restauração desta sessão já foi usada."
    divineRuntime.pillarSuppression.get(pillar) == 0 -> "Este Pilar não está suprimido."
    else -> null
}

fun Character.permanentDivinePillarValidationError(
    pillar: DivinePillarKind,
    delta: Int,
    arcId: String,
    milestoneId: String,
    sceneId: String,
): String? {
    val cap = when (divineAscension.tier) {
        DivineTier.LESSER_GOD -> 4
        DivineTier.GREATER_GOD -> 5
        else -> return "Apenas deuses Menores e Maiores usam progressão de Pilares."
    }
    val usedArcs = if (delta > 0) divineRuntime.growthArcIds else divineRuntime.lossArcIds
    return when {
        delta != 1 && delta != -1 -> "A mudança deve ser de 1 ponto."
        arcId.isBlank() || milestoneId.isBlank() || sceneId.isBlank() ->
            "Informe o arco, o marco narrativo e a cena."
        arcId in usedArcs -> "A mudança deste arco já foi usada."
        milestoneId in divineRuntime.pillarMilestoneIds -> "Este marco já foi usado."
        divineAscension.pillars.get(pillar) + delta !in 0..cap ->
            "A mudança excede os limites da categoria."
        else -> null
    }
}

fun Character.divineErasureValidationError(
    target: Character,
    causeId: String,
    establishedVulnerabilityId: String,
    contestResolved: Boolean = false,
    trueEssenceAccessible: Boolean = false,
    safeguardsOvercome: Boolean = false,
): String? = when {
    !contestResolved || !trueEssenceAccessible || !safeguardsOvercome ->
        "Resolva o conflito, alcance a essência e supere suas salvaguardas."
    !canPerformDivineActs() -> "A deidade não pode realizar atos neste estado."
    divineAscension.tier != DivineTier.GREATER_GOD ||
        target.divineAscension.tier != DivineTier.LESSER_GOD ->
        "O apagamento exige um Deus Maior contra um Deus Menor."
    destiny.current < 7 -> "O apagamento exige 7 PD."
    causeId.isBlank() || establishedVulnerabilityId.isBlank() ->
        "Informe a causa e a vulnerabilidade estabelecida."
    target.divineRuntime.divineFate == DivineFate.ERASED ||
        causeId in target.divineRuntime.divineFateCauseIds -> "Este apagamento já foi resolvido."
    else -> null
}
