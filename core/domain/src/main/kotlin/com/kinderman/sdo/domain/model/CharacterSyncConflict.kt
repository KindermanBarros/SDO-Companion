package com.kinderman.sdo.domain.model

import com.kinderman.sdo.domain.catalog.withNormalizedInventory

internal fun changedScalarKeys(local: Character, remote: Character): Set<String> = buildSet {
    compareIdentityAndCreation(local, remote)
    diff("progressionLifeBonus", local.progressionLifeBonus, remote.progressionLifeBonus)
    diff("progressionSanityBonus", local.progressionSanityBonus, remote.progressionSanityBonus)
    diff("progressionArcaneBonus", local.progressionArcaneBonus, remote.progressionArcaneBonus)
    diff("progressionEnergyBonus", local.progressionEnergyBonus, remote.progressionEnergyBonus)
    diff("progressionHistory", local.progressionHistory, remote.progressionHistory)
    diff("itemCreationDraft", local.itemCreationDraft, remote.itemCreationDraft)
    diff("money", local.money, remote.money)
    diff("life", local.life, remote.life)
    diff("sanity", local.sanity, remote.sanity)
    diff("arcane", local.arcane, remote.arcane)
    diff("energy", local.energy, remote.energy)
    diff("destiny", local.destiny, remote.destiny)
    diff("exhaustion", local.exhaustion, remote.exhaustion)
    diff("corruption", local.corruption, remote.corruption)
    diff("positiveTraits", local.positiveTraits, remote.positiveTraits)
    diff("negativeTraits", local.negativeTraits, remote.negativeTraits)
    diff("learnedKnowledges", local.learnedKnowledges, remote.learnedKnowledges)
    diff("arcaneKnowledges", local.arcaneKnowledges, remote.arcaneKnowledges)
    diff("battleTechniques", local.battleTechniques, remote.battleTechniques)
    diff("pathName", local.pathName, remote.pathName)
    diff("pathMotto", local.pathMotto, remote.pathMotto)
    diff("pathKeywords", local.pathKeywords, remote.pathKeywords)
    diff("pathPillars", local.pathPillars, remote.pathPillars)
    diff("customItemCatalog", local.customItemCatalog, remote.customItemCatalog)
    diff("progression", local.progression, remote.progression)
    diff("agilityLimit", local.agilityLimit, remote.agilityLimit)
    diff("activeModifiers", local.activeModifiers, remote.activeModifiers)
    diff("story", local.story, remote.story)
    diff("transports", local.transports, remote.transports)
    diff("familiars", local.familiars, remote.familiars)
    diff("divineRuntimePayload", local.divineRuntime, remote.divineRuntime)
    diff("lock", local.lockSnapshot(), remote.lockSnapshot())
    diff("protectionAdjustments", local.protectionAdjustments, remote.protectionAdjustments)
    diff(
        "bodyState",
        Triple(local.bodyState, local.bodyRegions, local.organs),
        Triple(remote.bodyState, remote.bodyRegions, remote.organs),
    )
    diff(
        "divineAscensionPayload",
        local.divineAscension.copy(passiveCapabilities = emptyList()),
        remote.divineAscension.copy(passiveCapabilities = emptyList()),
    )
    diff(
        DivineSheetPayloads.PASSIVES_FIELD,
        local.divineAscension.passiveCapabilities,
        remote.divineAscension.passiveCapabilities,
    )
}

private fun MutableSet<String>.compareIdentityAndCreation(local: Character, remote: Character) {
    diff("ownerId", local.ownerId, remote.ownerId)
    diff("canonicalSchemaVersion", local.canonicalSchemaVersion, remote.canonicalSchemaVersion)
    diff("achievements", local.achievements, remote.achievements)
    diff("migrationReviews", local.migrationReviews, remote.migrationReviews)
    diff("unrecognizedFieldsJson", local.unrecognizedFieldsJson, remote.unrecognizedFieldsJson)
    diff("campaignId", local.campaignId, remote.campaignId)
    diff("name", local.name, remote.name)
    diff("race", local.race, remote.race)
    diff("subRace", local.subRace, remote.subRace)
    diff("raceAttribute", local.raceAttribute, remote.raceAttribute)
    diff("occupation", local.occupation, remote.occupation)
    diff("height", local.height, remote.height)
    diff("age", local.age, remote.age)
    diff("sex", local.sex, remote.sex)
    diff("identity", local.photoUri, remote.photoUri)
    diff("level", local.level, remote.level)
    diff("size", local.size, remote.size)
    diff("creationStatus", local.creationStatus, remote.creationStatus)
    diff("creationStep", local.creationStep, remote.creationStep)
    diff("creationCompletedAt", local.creationCompletedAt, remote.creationCompletedAt)
    diff("creationRulesVersion", local.creationRulesVersion, remote.creationRulesVersion)
    diff("itemSchemaVersion", local.itemSchemaVersion, remote.itemSchemaVersion)
}

internal fun applyScalarEdits(
    local: Character,
    remote: Character,
    remoteFieldIds: Set<String>,
): Character {
    val withIdentity = mergeIdentityAndProgressionConflict(local, remote, remoteFieldIds)
    return mergeCombatAndRuntimeConflict(withIdentity, local, remote, remoteFieldIds)
        .withNormalizedInventory()
        .synchronizeItemPowers()
}

private fun <T> Set<String>.selectConflictField(id: String, localValue: T, remoteValue: T): T =
    if (id in this) remoteValue else localValue

private fun Set<String>.mergeDivineAscension(
    local: CharacterDivineAscension,
    remote: CharacterDivineAscension,
): CharacterDivineAscension = selectConflictField("divineAscensionPayload", local, remote).copy(
    passiveCapabilities = selectConflictField(
        DivineSheetPayloads.PASSIVES_FIELD,
        local.passiveCapabilities,
        remote.passiveCapabilities,
    ),
)

private fun mergeIdentityAndProgressionConflict(
    local: Character,
    remote: Character,
    remoteFieldIds: Set<String>,
): Character = local.copy(
    fieldUpdatedAt = (local.fieldUpdatedAt.keys + remote.fieldUpdatedAt.keys).associateWith { id ->
        maxOf(local.fieldUpdatedAt[id] ?: 0L, remote.fieldUpdatedAt[id] ?: 0L)
    },
    canonicalSchemaVersion = remoteFieldIds.selectConflictField("canonicalSchemaVersion", local.canonicalSchemaVersion, remote.canonicalSchemaVersion),
    achievements = remoteFieldIds.selectConflictField("achievements", local.achievements, remote.achievements),
    migrationReviews = remoteFieldIds.selectConflictField("migrationReviews", local.migrationReviews, remote.migrationReviews),
    unrecognizedFieldsJson = remoteFieldIds.selectConflictField("unrecognizedFieldsJson", local.unrecognizedFieldsJson, remote.unrecognizedFieldsJson),
    ownerId = remoteFieldIds.selectConflictField("ownerId", local.ownerId, remote.ownerId),
    campaignId = remoteFieldIds.selectConflictField("campaignId", local.campaignId, remote.campaignId),
    name = remoteFieldIds.selectConflictField("name", local.name, remote.name),
    race = remoteFieldIds.selectConflictField("race", local.race, remote.race),
    subRace = remoteFieldIds.selectConflictField("subRace", local.subRace, remote.subRace),
    raceAttribute = remoteFieldIds.selectConflictField("raceAttribute", local.raceAttribute, remote.raceAttribute),
    occupation = remoteFieldIds.selectConflictField("occupation", local.occupation, remote.occupation),
    height = remoteFieldIds.selectConflictField("height", local.height, remote.height),
    age = remoteFieldIds.selectConflictField("age", local.age, remote.age),
    sex = remoteFieldIds.selectConflictField("sex", local.sex, remote.sex),
    size = remoteFieldIds.selectConflictField("size", local.size, remote.size),
    photoUri = remoteFieldIds.selectConflictField("identity", local.photoUri, remote.photoUri),
    creationStatus = remoteFieldIds.selectConflictField("creationStatus", local.creationStatus, remote.creationStatus),
    creationStep = remoteFieldIds.selectConflictField("creationStep", local.creationStep, remote.creationStep),
    creationCompletedAt = remoteFieldIds.selectConflictField("creationCompletedAt", local.creationCompletedAt, remote.creationCompletedAt),
    creationRulesVersion = remoteFieldIds.selectConflictField("creationRulesVersion", local.creationRulesVersion, remote.creationRulesVersion),
    itemSchemaVersion = remoteFieldIds.selectConflictField("itemSchemaVersion", local.itemSchemaVersion, remote.itemSchemaVersion),
    progressionLifeBonus = remoteFieldIds.selectConflictField("progressionLifeBonus", local.progressionLifeBonus, remote.progressionLifeBonus),
    progressionSanityBonus = remoteFieldIds.selectConflictField("progressionSanityBonus", local.progressionSanityBonus, remote.progressionSanityBonus),
    progressionArcaneBonus = remoteFieldIds.selectConflictField("progressionArcaneBonus", local.progressionArcaneBonus, remote.progressionArcaneBonus),
    progressionEnergyBonus = remoteFieldIds.selectConflictField("progressionEnergyBonus", local.progressionEnergyBonus, remote.progressionEnergyBonus),
    progressionHistory = remoteFieldIds.selectConflictField("progressionHistory", local.progressionHistory, remote.progressionHistory),
    itemCreationDraft = remoteFieldIds.selectConflictField("itemCreationDraft", local.itemCreationDraft, remote.itemCreationDraft),
)

private fun mergeCombatAndRuntimeConflict(
    base: Character,
    local: Character,
    remote: Character,
    remoteFieldIds: Set<String>,
): Character {
    val lock = remoteFieldIds.selectConflictField("lock", local.lockSnapshot(), remote.lockSnapshot())
    return base.copy(
        level = remoteFieldIds.selectConflictField("level", local.level, remote.level),
        money = remoteFieldIds.selectConflictField("money", local.money, remote.money),
        life = remoteFieldIds.selectConflictField("life", local.life, remote.life),
        sanity = remoteFieldIds.selectConflictField("sanity", local.sanity, remote.sanity),
        arcane = remoteFieldIds.selectConflictField("arcane", local.arcane, remote.arcane),
        energy = remoteFieldIds.selectConflictField("energy", local.energy, remote.energy),
        destiny = remoteFieldIds.selectConflictField("destiny", local.destiny, remote.destiny),
        exhaustion = remoteFieldIds.selectConflictField("exhaustion", local.exhaustion, remote.exhaustion),
        corruption = remoteFieldIds.selectConflictField("corruption", local.corruption, remote.corruption),
        attributes = remoteFieldIds.selectConflictField("attributes", local.attributes, remote.attributes),
        protections = remote.protections,
        protectionAdjustments = remoteFieldIds.selectConflictField("protectionAdjustments", local.protectionAdjustments, remote.protectionAdjustments),
        positiveTraits = remoteFieldIds.selectConflictField("positiveTraits", local.positiveTraits, remote.positiveTraits),
        negativeTraits = remoteFieldIds.selectConflictField("negativeTraits", local.negativeTraits, remote.negativeTraits),
        learnedKnowledges = remoteFieldIds.selectConflictField("learnedKnowledges", local.learnedKnowledges, remote.learnedKnowledges),
        arcaneKnowledges = remoteFieldIds.selectConflictField("arcaneKnowledges", local.arcaneKnowledges, remote.arcaneKnowledges),
        battleTechniques = remoteFieldIds.selectConflictField("battleTechniques", local.battleTechniques, remote.battleTechniques),
        pathName = remoteFieldIds.selectConflictField("pathName", local.pathName, remote.pathName),
        pathMotto = remoteFieldIds.selectConflictField("pathMotto", local.pathMotto, remote.pathMotto),
        pathKeywords = remoteFieldIds.selectConflictField("pathKeywords", local.pathKeywords, remote.pathKeywords),
        pathPillars = remoteFieldIds.selectConflictField("pathPillars", local.pathPillars, remote.pathPillars),
        abilities = remoteFieldIds.selectConflictField("abilities", local.abilities, remote.abilities),
        powers = remoteFieldIds.selectConflictField("abilities", local.powers, remote.powers),
        mysticAbilities = remoteFieldIds.selectConflictField("abilities", local.mysticAbilities, remote.mysticAbilities),
        inventory = remoteFieldIds.selectConflictField("inventory", local.inventory, remote.inventory),
        itemStates = remoteFieldIds.selectConflictField("itemStates", local.itemStates, remote.itemStates),
        customItemCatalog = remoteFieldIds.selectConflictField("customItemCatalog", local.customItemCatalog, remote.customItemCatalog),
        progression = remoteFieldIds.selectConflictField("progression", local.progression, remote.progression),
        bodyState = remoteFieldIds.selectConflictField("bodyState", local.bodyState, remote.bodyState),
        bodyRegions = remoteFieldIds.selectConflictField("bodyState", local.bodyRegions, remote.bodyRegions),
        agilityLimit = remoteFieldIds.selectConflictField("agilityLimit", local.agilityLimit, remote.agilityLimit),
        organs = remoteFieldIds.selectConflictField("bodyState", local.organs, remote.organs),
        conditionInstances = remoteFieldIds.selectConflictField("conditionInstances", local.conditionInstances, remote.conditionInstances),
        conditions = remoteFieldIds.selectConflictField("conditionInstances", local.conditions, remote.conditions),
        activeModifiers = remoteFieldIds.selectConflictField("activeModifiers", local.activeModifiers, remote.activeModifiers),
        story = remoteFieldIds.selectConflictField("story", local.story, remote.story),
        notes = remote.notes,
        transports = remoteFieldIds.selectConflictField("transports", local.transports, remote.transports),
        familiars = remoteFieldIds.selectConflictField("familiars", local.familiars, remote.familiars),
        divineAscension = remoteFieldIds.mergeDivineAscension(local.divineAscension, remote.divineAscension),
        divineRuntime = remoteFieldIds.selectConflictField("divineRuntimePayload", local.divineRuntime, remote.divineRuntime),
        personalNotes = remoteFieldIds.selectConflictField("personalNotes", local.personalNotes, remote.personalNotes),
        lockType = lock.type,
        lockedBy = lock.by,
        lockedAt = lock.at,
        appliedDeliveryIds = (local.appliedDeliveryIds + remote.appliedDeliveryIds).distinct(),
        deleted = false,
    )
}

private data class LockSnapshot(val type: CharacterLock, val by: String, val at: Long?)

private fun Character.lockSnapshot() = LockSnapshot(lockType, lockedBy, lockedAt)
