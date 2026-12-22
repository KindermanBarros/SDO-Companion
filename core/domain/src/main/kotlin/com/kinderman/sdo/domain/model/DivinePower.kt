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

/** Advisory only. The table chooses activation and visibility. */
fun Character.isVesselAlive(): Boolean =
    life.current > 0 && divineRuntime.divineFate == DivineFate.ACTIVE

/** True when tactical Receptáculo mechanics apply (always true for tactical tiers). */
fun Character.isVesselOperational(): Boolean =
    !isConceptualDeity() || divineRuntime.vesselActive

/** True when Receptáculo tactical sheet tabs should be visible. */
fun Character.showsVesselTabs(): Boolean =
    !isConceptualDeity() || !divineRuntime.hideVesselTabs

fun divineLinkValidationError(link: DivineLink): String? = when {
    link.id.isBlank() -> "Informe o vínculo."
    (link.id == DIVINE_VESSEL_LINK_ID) != (link.targetType == DivineLinkTargetType.VESSEL) ->
        "Identificador reservado ao Receptáculo."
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

fun Character.canPayDivineCost(cost: Int): Boolean =
    cost >= 0 && destiny.current >= cost && divineRuntime.pdSpentInCurrentScene <= Int.MAX_VALUE - cost

fun Character.divineOverloadDue(sceneId: String): Int {
    val paid = divineRuntime.linkScenePayments[sceneId.trim()] ?: 0
    return (divineLinkOverloadCost() - paid.coerceAtLeast(0)).coerceAtLeast(0)
}

fun Character.domainActAbilities(): List<Ability> = allCanonicalAbilitiesSafely().filter { ability ->
    if (ability.id.startsWith("divine-passive:") || ability.execution.kind == ExecutionKind.Passive) {
        return@filter false
    }
    val cost = ability.cost as? AbilityCost.PowerCost
    cost != null && (cost.resource == SpendableResource.PD || cost.isDivineOrLuckBased)
}
