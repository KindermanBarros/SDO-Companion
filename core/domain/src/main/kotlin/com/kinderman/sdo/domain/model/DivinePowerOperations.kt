package com.kinderman.sdo.domain.model

import java.util.UUID

fun Character.payDivineCost(cost: Int): Character {
    if (!canPayDivineCost(cost)) return this
    return copy(
        destiny = destiny.copy(current = destiny.current - cost),
        divineRuntime = divineRuntime.copy(pdSpentInCurrentScene = divineRuntime.pdSpentInCurrentScene + cost),
    )
}

fun Character.payDivineOverload(sceneId: String): Character {
    val key = sceneId.trim()
    val cost = divineOverloadDue(key)
    if (key.isEmpty() || cost == 0 || !canPayDivineCost(cost)) return this
    val paid = payDivineCost(cost)
    return paid.copy(
        divineRuntime = paid.divineRuntime.copy(
            linkScenePayments = divineRuntime.linkScenePayments + (key to divineLinkOverloadCost()),
        ),
    )
}

fun Character.withDivineLink(link: DivineLink): Character {
    val normalized = link.copy(
        targetName = link.targetName.trim(),
        notes = link.notes.trim(),
    )
    if (divineLinkValidationError(normalized) != null) return this
    val existing = divineRuntime.links.indexOfFirst { it.id == normalized.id }
    val links = divineRuntime.links.toMutableList()
    if (existing < 0) links.add(normalized) else links[existing] = normalized
    return copy(divineRuntime = divineRuntime.copy(links = links))
}

fun Character.withRemovedDivineLink(linkId: String): Character = copy(
    divineRuntime = divineRuntime.copy(links = divineRuntime.links.filterNot { it.id == linkId }),
)

fun Character.withPermanentPillar(pillar: DivinePillarKind, value: Int): Character {
    val cap = if (divineAscension.tier == DivineTier.LESSER_GOD) 4 else 5
    if (!isConceptualDeity() || value !in 0..cap) return this
    return copy(divineAscension = divineAscension.copy(pillars = divineAscension.pillars.with(pillar, value)))
}

fun Character.withPillarSuppression(pillar: DivinePillarKind, value: Int, sceneOnly: Boolean): Character {
    val runtime = divineRuntime
    return copy(
        divineRuntime = if (sceneOnly) {
            runtime.copy(scenePillarSuppression = runtime.scenePillarSuppression.with(pillar, value))
        } else {
            runtime.copy(pillarSuppression = runtime.pillarSuppression.with(pillar, value))
        },
    )
}

fun Character.withHideVesselTabs(hidden: Boolean): Character =
    copy(divineRuntime = divineRuntime.copy(hideVesselTabs = hidden))

fun Character.withVesselActive(active: Boolean): Character {
    if (!isConceptualDeity()) return this
    val links = divineRuntime.links
    val vessel = links.firstOrNull { it.id == DIVINE_VESSEL_LINK_ID }
        ?: DivineLink(id = DIVINE_VESSEL_LINK_ID, targetName = "Receptáculo Físico")
    val others = links.filterNot { it.id == DIVINE_VESSEL_LINK_ID }
    val next = if (active || links.any { it.id == DIVINE_VESSEL_LINK_ID }) {
        others + vessel.copy(kind = DivineLinkKind.AVATAR, targetType = DivineLinkTargetType.VESSEL, active = active)
    } else {
        others
    }
    return copy(divineRuntime = divineRuntime.copy(vesselActive = active, links = next))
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
