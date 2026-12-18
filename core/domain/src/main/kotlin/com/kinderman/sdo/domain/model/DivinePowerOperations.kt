package com.kinderman.sdo.domain.model

import java.util.UUID

/** Charges only the additional overload needed in this scene; never refunds or creates debt. */
fun Character.settleDivineLinks(sceneId: String): Character {
    if (sceneId.isBlank()) return this
    val paid = divineRuntime.linkScenePayments[sceneId]?.coerceIn(0, 2) ?: 0
    val allowance = if (divineLinkCapacity() == 0) {
        0
    } else {
        minOf(2, paid + destiny.current.coerceIn(0, 2))
    }
    var load = divineLinkLoad()
    val links = divineRuntime.links.toMutableList()
    for (index in links.indices.reversed()) {
        if (load <= divineLinkCapacity() + allowance) break
        if (links[index].active) {
            load -= links[index].kind.capacityCost
            links[index] = links[index].copy(active = false)
        }
    }
    val cost = ((load - divineLinkCapacity()).coerceAtLeast(0) - paid).coerceAtLeast(0)
    return copy(
        destiny = destiny.copy(current = destiny.current - cost),
        divineRuntime = divineRuntime.copy(
            links = links,
            pdSpentInCurrentScene = divineRuntime.pdSpentInCurrentScene + cost,
            linkScenePayments = divineRuntime.linkScenePayments + (sceneId to (paid + cost)),
        ),
    )
}

fun Character.castDivineDomainAct(pdCost: Int): Character {
    if (!canCastDomainAct(pdCost)) return this
    return copy(
        destiny = destiny.copy(current = (destiny.current - pdCost).coerceAtLeast(0)),
        divineRuntime = divineRuntime.copy(
            pdSpentInCurrentScene = divineRuntime.pdSpentInCurrentScene + pdCost,
            channeledInCurrentScene = true,
        ),
    )
}

fun Character.withDivineLink(link: DivineLink, sceneId: String): Character {
    val normalized = link.copy(
        targetName = link.targetName.trim(),
        notes = link.notes.trim(),
    )
    if (divineLinkValidationError(normalized, sceneId) != null) return this
    val existing = divineRuntime.links.indexOfFirst { it.id == normalized.id }
    val links = divineRuntime.links.toMutableList()
    if (existing < 0) links.add(normalized) else links[existing] = normalized
    return copy(divineRuntime = divineRuntime.copy(links = links)).settleDivineLinks(sceneId)
}

fun Character.withRemovedDivineLink(linkId: String): Character = copy(
    divineRuntime = divineRuntime.copy(links = divineRuntime.links.filterNot { it.id == linkId }),
)

fun Character.suppressDivinePillar(
    pillar: DivinePillarKind,
    amount: Int,
    causeId: String,
    sceneId: String,
    sceneOnly: Boolean = false,
): Character {
    if (divineSuppressionValidationError(amount, causeId, sceneId) != null) return this
    val suppression = if (sceneOnly) {
        divineRuntime.scenePillarSuppression
    } else {
        divineRuntime.pillarSuppression
    }
    val next = suppression.with(pillar, (suppression.get(pillar) + amount).coerceAtMost(2))
    return copy(
        divineRuntime = divineRuntime.copy(
            pillarSuppression = if (sceneOnly) divineRuntime.pillarSuppression else next,
            scenePillarSuppression = if (sceneOnly) next else divineRuntime.scenePillarSuppression,
            sceneSuppressionCauseIds = if (sceneOnly) {
                divineRuntime.sceneSuppressionCauseIds + causeId
            } else {
                divineRuntime.sceneSuppressionCauseIds
            },
            suppressionCauseIds = divineRuntime.suppressionCauseIds + causeId,
        ),
    ).settleDivineLinks(sceneId)
}

fun Character.restoreDivinePillar(
    pillar: DivinePillarKind,
    sceneId: String,
    sessionId: String,
    causeResolved: Boolean = false,
): Character {
    if (divineRestorationValidationError(pillar, sceneId, sessionId, causeResolved) != null) return this
    return copy(
        divineRuntime = divineRuntime.copy(
            pillarSuppression = divineRuntime.pillarSuppression.with(
                pillar,
                divineRuntime.pillarSuppression.get(pillar) - 1,
            ),
            restorativeSceneIds = divineRuntime.restorativeSceneIds + sceneId,
            restorationSessionIds = divineRuntime.restorationSessionIds + sessionId,
        ),
    )
}

/** Permanent changes retain the existing GM authorization boundary on divineAscension. */
fun Character.changePermanentDivinePillar(
    pillar: DivinePillarKind,
    delta: Int,
    arcId: String,
    milestoneId: String,
    sceneId: String,
): Character {
    if (permanentDivinePillarValidationError(pillar, delta, arcId, milestoneId, sceneId) != null) {
        return this
    }
    val value = divineAscension.pillars.get(pillar) + delta
    return copy(
        divineAscension = divineAscension.copy(pillars = divineAscension.pillars.with(pillar, value)),
        divineRuntime = divineRuntime.copy(
            growthArcIds = divineRuntime.growthArcIds + if (delta > 0) setOf(arcId) else emptySet(),
            lossArcIds = divineRuntime.lossArcIds + if (delta < 0) setOf(arcId) else emptySet(),
            pillarMilestoneIds = divineRuntime.pillarMilestoneIds + milestoneId,
        ),
    ).settleDivineLinks(sceneId)
}

fun Character.withHideVesselTabs(hidden: Boolean): Character =
    copy(divineRuntime = divineRuntime.copy(hideVesselTabs = hidden))

/**
 * Activates or deactivates the deity's physical Receptáculo (counts as an Avatar link, cost 2).
 * Activation requires the physical body to be alive (PV > 0) and the deity ACTIVE.
 */
fun Character.withVesselActive(active: Boolean, sceneId: String = "cena-atual"): Character {
    if (!isConceptualDeity()) return this
    if (!active) {
        return copy(
            divineRuntime = divineRuntime.copy(
                vesselActive = false,
                links = divineRuntime.links.filterNot { it.id == DIVINE_VESSEL_LINK_ID },
            ),
        )
    }
    require(isVesselAlive()) {
        "O Receptáculo só pode ser ativado enquanto o corpo físico estiver vivo (PV > 0) e a deidade ativa."
    }
    val withLink = withDivineLink(
        DivineLink(
            id = DIVINE_VESSEL_LINK_ID,
            kind = DivineLinkKind.AVATAR,
            active = true,
            targetType = DivineLinkTargetType.VESSEL,
            targetName = "Receptáculo Físico",
        ),
        sceneId,
    )
    val linkSurvived = withLink.divineRuntime.links.any { it.id == DIVINE_VESSEL_LINK_ID && it.active }
    require(linkSurvived) {
        "Capacidade de Presença insuficiente para sustentar o Receptáculo (custo 2)."
    }
    return withLink.copy(divineRuntime = withLink.divineRuntime.copy(vesselActive = true))
}

fun Character.withAddedDivinePassive(passive: DivinePassiveCapability): Character {
    val clean = passive.copy(
        id = passive.id.ifBlank { UUID.randomUUID().toString() },
        name = passive.name.trim(),
        description = passive.description.trim(),
        trigger = passive.trigger.trim(),
        limitation = passive.limitation.trim(),
    )
    require(clean.name.isNotBlank() && clean.description.isNotBlank()) {
        "Informe nome e efeito da Passiva Divina."
    }
    return withDivinePassives(divineAscension.passiveCapabilities + clean)
}

fun Character.withUpdatedDivinePassive(passive: DivinePassiveCapability): Character {
    val clean = passive.copy(
        name = passive.name.trim(),
        description = passive.description.trim(),
        trigger = passive.trigger.trim(),
        limitation = passive.limitation.trim(),
    )
    require(clean.name.isNotBlank() && clean.description.isNotBlank()) {
        "Informe nome e efeito da Passiva Divina."
    }
    return withDivinePassives(divineAscension.passiveCapabilities.map {
        if (it.id == clean.id) clean else it
    })
}

fun Character.withRemovedDivinePassive(passiveId: String): Character =
    withDivinePassives(divineAscension.passiveCapabilities.filterNot { it.id == passiveId })

private fun Character.withDivinePassives(passives: List<DivinePassiveCapability>): Character {
    val previousById = divineAscension.passiveCapabilities.associateBy { "divine-passive:${it.id}" }
    val nextById = passives.associateBy { "divine-passive:${it.id}" }
    val preservedAbilities = allCanonicalAbilitiesSafely().mapNotNull { ability ->
        val previous = previousById[ability.id] ?: return@mapNotNull ability
        val next = nextById[ability.id] ?: return@mapNotNull null
        if (next == previous) ability else ability.copy(name = next.name, effect = next.description)
    }
    val ascension = divineAscension.copy(passiveCapabilities = passives)
    return copy(divineAscension = ascension, abilities = syncDivinePassiveAbilities(preservedAbilities, ascension))
}

/** Defeat and sealing never imply death. Vulnerability IDs attest GM-established fiction. */
fun Character.withDivineFate(
    fate: DivineFate,
    causeId: String,
    establishedVulnerabilityId: String = "",
): Character {
    if (divineFateValidationError(fate, causeId, establishedVulnerabilityId) != null) return this
    val vesselRemainsActive = if (fate == DivineFate.ACTIVE) divineRuntime.vesselActive else false
    val nextLinks = when (fate) {
        DivineFate.SEALED -> divineRuntime.links.map { it.copy(active = false) }
        DivineFate.DEFEATED -> divineRuntime.links.filterNot { it.id == DIVINE_VESSEL_LINK_ID }
        else -> divineRuntime.links
    }
    return copy(
        divineRuntime = divineRuntime.copy(
            divineFate = fate,
            vesselActive = vesselRemainsActive,
            links = nextLinks,
            divineFateCauseIds = divineRuntime.divineFateCauseIds + causeId,
        ),
    )
}

/** Returns attacker and target unchanged unless a Greater God pays 7 PD against a vulnerable Lesser. */
fun Character.eraseLesserDeity(
    target: Character,
    causeId: String,
    establishedVulnerabilityId: String,
    contestResolved: Boolean = false,
    trueEssenceAccessible: Boolean = false,
    safeguardsOvercome: Boolean = false,
): Pair<Character, Character> {
    if (divineErasureValidationError(
            target,
            causeId,
            establishedVulnerabilityId,
            contestResolved,
            trueEssenceAccessible,
            safeguardsOvercome,
        ) != null
    ) {
        return this to target
    }
    return copy(
        destiny = destiny.copy(current = destiny.current - 7),
        divineRuntime = divineRuntime.copy(
            pdSpentInCurrentScene = divineRuntime.pdSpentInCurrentScene + 7,
        ),
    ) to target.copy(
        divineRuntime = target.divineRuntime.copy(
            divineFate = DivineFate.ERASED,
            links = target.divineRuntime.links.map { it.copy(active = false) },
            divineFateCauseIds = target.divineRuntime.divineFateCauseIds + causeId,
        ),
    )
}
