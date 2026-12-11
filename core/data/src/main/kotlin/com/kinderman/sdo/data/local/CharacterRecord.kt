package com.kinderman.sdo.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.kinderman.sdo.domain.model.AttributeValue
import com.kinderman.sdo.domain.model.BodyRegion
import com.kinderman.sdo.domain.model.AchievementCodec
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterLock
import com.kinderman.sdo.domain.model.CharacterCreationStatus
import com.kinderman.sdo.domain.model.ConditionEffect
import com.kinderman.sdo.domain.model.CURRENT_CHARACTER_SCHEMA_VERSION
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ItemCreationDraft
import com.kinderman.sdo.domain.model.MysticAbility
import com.kinderman.sdo.domain.model.OrganStatus
import com.kinderman.sdo.domain.model.PersonalNote
import com.kinderman.sdo.domain.model.Power
import com.kinderman.sdo.domain.model.ProgressionRecord
import com.kinderman.sdo.domain.model.ResourceValue
import com.kinderman.sdo.domain.model.SpecialKnowledge
import com.kinderman.sdo.domain.model.NeedsReview
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.ActiveModifier
import com.kinderman.sdo.domain.model.BodyState
import com.kinderman.sdo.domain.model.ConditionInstance
import com.kinderman.sdo.domain.model.defaultAttributes
import com.kinderman.sdo.domain.model.defaultBodyRegions
import com.kinderman.sdo.domain.model.defaultProtectionAdjustments
import com.kinderman.sdo.domain.model.defaultProtections
import com.kinderman.sdo.domain.model.canonicalized
import com.kinderman.sdo.domain.model.allCanonicalAbilitiesSafely
import com.kinderman.sdo.domain.model.canonicalBodyState
import com.kinderman.sdo.domain.model.toCanonicalAbility
import com.kinderman.sdo.domain.model.toCanonicalInstance
import com.kinderman.sdo.domain.model.toCanonicalState
import com.kinderman.sdo.domain.model.toLegacyRegion
import com.kinderman.sdo.domain.model.toLegacyStatus
import com.kinderman.sdo.domain.model.toLegacyEffect
import com.kinderman.sdo.domain.model.normalizeBodyRegions
import com.kinderman.sdo.domain.model.normalizeCampaignId
import com.kinderman.sdo.domain.model.synchronizeItemPowers
import com.kinderman.sdo.domain.catalog.withRefreshedPresetPowers
import com.kinderman.sdo.domain.catalog.withMigratedCreationRules
import com.kinderman.sdo.domain.catalog.withNormalizedInventory

private val canonicalConverters = CharacterConverters()
private val extendedConverters = CharacterExtendedConverters()

private fun Character.abilitiesForPersistence(): List<Ability> {
    val projected = allCanonicalAbilitiesSafely()
    return (projected + abilities).groupBy(Ability::id).values.map { versions ->
        versions.maxBy(Ability::revision)
    }
}

private fun BodyRegion.canonicalSignature(): List<String> = listOf(
    roll.toString(), name, failures.toString(), localProtection.toString(), generalProtection.toString(),
    equippedItemIds.joinToString(","), state.name, implantInstanceIds.joinToString(","), prosthesisInstanceId,
)

private fun OrganStatus.canonicalSignature(): List<String> = listOf(
    id, name, failures.toString(), slot.name, state.name, implantInstanceId,
)

private fun Character.bodyStateForPersistence(): BodyState? {
    val saved = bodyState
    val untouchedLegacyBody = normalizeBodyRegions(bodyRegions).map { it.canonicalSignature() } ==
        normalizeBodyRegions(defaultBodyRegions()).map { it.canonicalSignature() } && organs.isEmpty()
    if (saved != null && untouchedLegacyBody) return saved
    if (saved != null && saved.regions.map { it.toLegacyRegion().canonicalSignature() } == normalizeBodyRegions(bodyRegions).map { it.canonicalSignature() } &&
        saved.organs.map { it.toLegacyStatus().canonicalSignature() } == organs.map { it.canonicalSignature() }) return saved
    return runCatching {
        val savedRegions = saved?.regions.orEmpty().associateBy { it.region }
        val savedOrgans = saved?.organs.orEmpty().associateBy { it.organ }
        BodyState(
            regions = normalizeBodyRegions(bodyRegions).map { legacy ->
                val typed = legacy.toCanonicalState()
                typed.copy(injuries = savedRegions[typed.region]?.injuries.orEmpty())
            },
            organs = organs.map { legacy ->
                val typed = legacy.toCanonicalState()
                typed.copy(
                    injuries = savedOrgans[typed.organ]?.injuries.orEmpty(),
                    effectNotes = savedOrgans[typed.organ]?.effectNotes.orEmpty(),
                )
            },
        )
    }.getOrNull() ?: saved
}

private fun Character.conditionsForPersistence(): List<ConditionInstance> {
    val projected = conditions.mapNotNull { runCatching { it.toCanonicalInstance() }.getOrNull() }
    if (conditions.isEmpty()) return conditionInstances
    val unchanged = conditionInstances.isNotEmpty() && conditionInstances.map { instance ->
        listOf(instance.instanceId.value, instance.name, instance.intensity?.toString().orEmpty(), instance.duration?.kind?.name.orEmpty())
    } == projected.map { instance ->
        listOf(instance.instanceId.value, instance.name, instance.intensity?.toString().orEmpty(), instance.duration?.kind?.name.orEmpty())
    }
    return if (unchanged) conditionInstances else projected
}

@IgnoreExtraProperties
@Entity(tableName = "characters")
data class CharacterRecord(
    @PrimaryKey val id: String = "",
    val ownerId: String = "",
    val campaignId: String = "",
    val name: String = "Novo personagem",
    val race: String = "",
    val subRace: String = "",
    val raceAttribute: String = "",
    val occupation: String = "",
    val age: String = "",
    val level: Int = 1,
    val creationStatus: String = CharacterCreationStatus.COMPLETED.name,
    val creationStep: Int = 1,
    val creationCompletedAt: Long? = null,
    val creationRulesVersion: Int = 1,
    val itemSchemaVersion: Int = 0,
    val canonicalSchemaVersion: Int = 0,
    val migrationReviewPayload: String = "",
    @ColumnInfo(defaultValue = "''")
    val unrecognizedFieldsJson: String = "",
    @ColumnInfo(defaultValue = "''")
    val achievementsPayload: String = "",
    val canonicalAbilitiesPayload: String = "",
    val canonicalBodyPayload: String = "",
    val canonicalConditionsPayload: String = "",
    val activeModifiersPayload: String = "",
    val canonicalItemsPayload: String = "",
    val scopedItemCatalogPayload: String = "",
    val canonicalProgressionPayload: String = "",
    val progressionLifeBonus: Int = 0,
    val progressionSanityBonus: Int = 0,
    val progressionArcaneBonus: Int = 0,
    val progressionEnergyBonus: Int = 0,
    val progressionHistory: List<ProgressionRecord> = emptyList(),
    val money: Int = 0,
    val life: ResourceValue = ResourceValue(),
    val sanity: ResourceValue = ResourceValue(),
    val arcane: ResourceValue = ResourceValue(),
    val energy: ResourceValue = ResourceValue(),
    val destiny: ResourceValue = ResourceValue(5, 5),
    val exhaustion: ResourceValue = ResourceValue(0, 10),
    val corruption: ResourceValue = ResourceValue(0, 100),
    val attributes: List<AttributeValue> = defaultAttributes(),
    val protections: Map<String, Int> = defaultProtections(),
    val protectionAdjustments: Map<String, Int> = emptyMap(),
    val positiveTraits: List<String> = emptyList(),
    val negativeTraits: List<String> = emptyList(),
    val pathName: String = "",
    val pathMotto: String = "",
    val powers: List<Power> = emptyList(),
    val inventory: List<InventoryItem> = emptyList(),
    val itemCreationDraft: ItemCreationDraft? = null,
    val story: String = "",
    val notes: String = "",
    @ColumnInfo(defaultValue = "''")
    val transports: List<com.kinderman.sdo.domain.model.CharacterTransport> = emptyList(),
    @ColumnInfo(defaultValue = "''")
    val familiars: List<com.kinderman.sdo.domain.model.CharacterFamiliar> = emptyList(),
    @ColumnInfo(defaultValue = "''")
    val divineAscensionPayload: String = "",
    @ColumnInfo(defaultValue = "''")
    val divineRuntimePayload: String = "",
    val personalNotes: List<PersonalNote> = emptyList(),
    val updatedAt: Long = 0,
    val lastEditedBy: String = "",
    @ColumnInfo(defaultValue = "'{}'")
    val fieldUpdatedAt: Map<String, Long> = emptyMap(),
    @get:Exclude
    @field:Exclude
    val dirty: Boolean = false,
    @get:Exclude
    @field:Exclude
    val lastSyncedAt: Long = 0,
    val height: String = "",
    val sex: String = "",
    val size: String = "",
    @ColumnInfo(defaultValue = "''")
    val photoUri: String = "",
    val learnedKnowledges: List<SpecialKnowledge> = emptyList(),
    val arcaneKnowledges: List<SpecialKnowledge> = emptyList(),
    val battleTechniques: List<SpecialKnowledge> = emptyList(),
    val pathKeywords: List<String> = emptyList(),
    val pathPillars: List<String> = emptyList(),
    val containerCapacity: Int = 0,
    val bodyRegions: List<BodyRegion> = emptyList(),
    val agilityLimit: String = "",
    val organs: List<OrganStatus> = emptyList(),
    val mysticAbilities: List<MysticAbility> = emptyList(),
    val conditions: List<ConditionEffect> = emptyList(),
    @get:PropertyName("isLocked")
    @field:PropertyName("isLocked")
    val isLocked: Boolean = false,
    val lockType: String = "NONE",
    val lockedBy: String = "",
    val lockedAt: Long? = null,
    val deleted: Boolean = false,
    val appliedDeliveryIds: List<String> = emptyList(),
)

private data class DecodedCanonicalState(
    val abilities: List<Ability>?,
    val body: BodyState?,
    val conditions: List<ConditionInstance>?,
    val modifiers: List<ActiveModifier>,
    val items: List<com.kinderman.sdo.domain.model.ItemState>,
    val itemCatalog: List<com.kinderman.sdo.domain.model.ScopedItemDefinition>,
    val progression: com.kinderman.sdo.domain.model.CharacterProgression,
)

private fun CharacterRecord.decodeCanonicalState(): DecodedCanonicalState = DecodedCanonicalState(
    abilities = canonicalAbilitiesPayload
        .takeIf { it.isNotBlank() && CharacterPayloadCodec.isCanonicalAbilitiesPayloadValid(it) }
        ?.let(canonicalConverters::stringToCanonicalAbilities),
    body = canonicalBodyPayload
        .takeIf { it.isNotBlank() && CharacterPayloadCodec.isCanonicalBodyPayloadValid(it) }
        ?.let(extendedConverters::stringToCanonicalBody),
    conditions = canonicalConditionsPayload
        .takeIf { it.isNotBlank() && CharacterPayloadCodec.isCanonicalConditionsPayloadValid(it) }
        ?.let(canonicalConverters::stringToCanonicalConditions),
    modifiers = activeModifiersPayload
        .takeIf(CharacterPayloadCodec::isActiveModifiersPayloadValid)
        ?.let(extendedConverters::stringToActiveModifiers)
        .orEmpty(),
    items = canonicalItemsPayload
        .takeIf(CharacterPayloadCodec::isCanonicalItemsPayloadValid)
        ?.let(canonicalConverters::stringToCanonicalItems)
        .orEmpty(),
    itemCatalog = scopedItemCatalogPayload
        .takeIf(CharacterPayloadCodec::isScopedItemCatalogPayloadValid)
        ?.let(CharacterPayloadCodec::stringToScopedItemCatalog)
        .orEmpty(),
    progression = canonicalProgressionPayload
        .takeIf(CharacterPayloadCodec::isProgressionPayloadValid)
        ?.let(CharacterPayloadCodec::stringToCanonicalProgression)
        ?: com.kinderman.sdo.domain.model.CharacterProgression(),
)

private fun CharacterRecord.resolveLegacyBodyRegions(decodedBody: BodyState?): List<BodyRegion> =
    (decodedBody?.regions?.map { it.toLegacyRegion() } ?: normalizeBodyRegions(bodyRegions)).map { region ->
        if (canonicalSchemaVersion >= 2) {
            region
        } else {
            region.copy(state = legacyIntegrityForFailures(region.failures, destroyedThreshold = 4))
        }
    }

private fun CharacterRecord.resolveLegacyOrgans(decodedBody: BodyState?): List<OrganStatus> =
    (decodedBody?.organs?.map { it.toLegacyStatus() } ?: organs).map { organ ->
        if (canonicalSchemaVersion >= 2) {
            organ
        } else {
            organ.copy(state = legacyIntegrityForFailures(organ.failures, destroyedThreshold = 3))
        }
    }

private fun legacyIntegrityForFailures(
    failures: Int,
    destroyedThreshold: Int,
): com.kinderman.sdo.domain.model.BodyIntegrity = when {
    failures >= destroyedThreshold -> com.kinderman.sdo.domain.model.BodyIntegrity.Destroyed
    failures > 0 -> com.kinderman.sdo.domain.model.BodyIntegrity.Damaged
    else -> com.kinderman.sdo.domain.model.BodyIntegrity.Intact
}

private fun CharacterRecord.resolveLegacyConditions(
    decodedConditions: List<ConditionInstance>?,
): List<ConditionEffect> {
    val legacyConditionSummaries = conditions.associate { it.id to it.summary }
    return decodedConditions?.map { instance ->
        val legacy = instance.toLegacyEffect()
        val savedSummary = legacyConditionSummaries[legacy.id]
        if (!savedSummary.isNullOrBlank()) legacy.copy(summary = savedSummary) else legacy
    } ?: conditions
}

private fun CharacterRecord.resolveLegacyAbilities(decodedAbilities: List<Ability>?): List<Ability> =
    decodedAbilities ?: (
        powers.mapNotNull { runCatching { it.toCanonicalAbility() }.getOrNull() } +
            mysticAbilities.mapNotNull { runCatching { it.toCanonicalAbility() }.getOrNull() }
        )

private fun CharacterRecord.resolveLegacyPersonalNotes(): List<PersonalNote> = personalNotes.ifEmpty {
    notes.takeIf(String::isNotBlank)?.let { legacyText ->
        listOf(PersonalNote(id = "legacy-$id", title = "Registro Pessoal 1", text = legacyText))
    }.orEmpty()
}

private fun CharacterRecord.resolveLockType(): CharacterLock = if (lockType == "NONE" && isLocked) {
    CharacterLock.HISTORIAN
} else {
    runCatching { CharacterLock.valueOf(lockType) }.getOrDefault(CharacterLock.NONE)
}

private fun CharacterRecord.resolveInventoryItems(): List<InventoryItem> = inventory.map { item ->
    if (itemSchemaVersion < com.kinderman.sdo.domain.model.CURRENT_ITEM_DATA_VERSION) {
        item.copy(dataVersion = minOf(item.dataVersion, itemSchemaVersion))
    } else {
        item
    }
}

private fun CharacterRecord.buildBaseDomainCharacter(state: DecodedCanonicalState): Character = Character(
    id = id,
    ownerId = ownerId,
    campaignId = normalizeCampaignId(campaignId),
    name = name,
    race = race,
    subRace = subRace,
    raceAttribute = raceAttribute,
    occupation = occupation,
    height = height,
    age = age,
    sex = sex,
    size = size,
    photoUri = photoUri,
    level = level.coerceIn(1, com.kinderman.sdo.domain.progression.LevelProgression.MAX_LEVEL),
    creationStatus = runCatching { CharacterCreationStatus.valueOf(creationStatus) }.getOrDefault(CharacterCreationStatus.COMPLETED),
    creationStep = creationStep.coerceIn(1, com.kinderman.sdo.domain.creation.CharacterCreation.STEP_COUNT),
    creationCompletedAt = creationCompletedAt,
    creationRulesVersion = creationRulesVersion,
    itemSchemaVersion = com.kinderman.sdo.domain.model.CURRENT_ITEM_DATA_VERSION,
    canonicalSchemaVersion = canonicalSchemaVersion,
    abilities = resolveLegacyAbilities(state.abilities),
    bodyState = state.body
        ?: runCatching { Character(bodyRegions = normalizeBodyRegions(bodyRegions), organs = organs).canonicalBodyState() }.getOrNull(),
    conditionInstances = state.conditions
        ?: conditions.mapNotNull { runCatching { it.toCanonicalInstance() }.getOrNull() },
    activeModifiers = state.modifiers,
    itemStates = state.items,
    customItemCatalog = state.itemCatalog,
    progression = state.progression,
    migrationReviews = runCatching { MigrationReviewCodec.decode(migrationReviewPayload) }.getOrDefault(emptyList()),
    unrecognizedFieldsJson = unrecognizedFieldsJson,
    achievements = AchievementCodec.decode(achievementsPayload),
    progressionLifeBonus = progressionLifeBonus,
    progressionSanityBonus = progressionSanityBonus,
    progressionArcaneBonus = progressionArcaneBonus,
    progressionEnergyBonus = progressionEnergyBonus,
    progressionHistory = progressionHistory,
    money = money,
    life = life,
    sanity = sanity,
    arcane = arcane,
    energy = energy,
    destiny = destiny,
    exhaustion = exhaustion,
    corruption = corruption.copy(current = corruption.current.coerceIn(0, 100), maximum = 100),
)

private fun Character.applyRecordSheetDetails(
    record: CharacterRecord,
    state: DecodedCanonicalState,
): Character {
    val resolvedAttributes = record.attributes.ifEmpty { defaultAttributes() }
    val resolvedProtections = record.protections.ifEmpty { defaultProtections() }
    return copy(
        attributes = resolvedAttributes,
        protections = resolvedProtections,
        protectionAdjustments = resolveProtectionAdjustments(
            attributes = resolvedAttributes,
            storedProtections = resolvedProtections,
            storedAdjustments = record.protectionAdjustments,
        ),
        positiveTraits = record.positiveTraits.ifEmpty { listOf("") },
        negativeTraits = record.negativeTraits.ifEmpty { listOf("") },
        learnedKnowledges = record.learnedKnowledges,
        arcaneKnowledges = record.arcaneKnowledges,
        battleTechniques = record.battleTechniques,
        pathName = record.pathName,
        pathMotto = record.pathMotto,
        pathKeywords = record.pathKeywords.ifEmpty { listOf("", "", "") },
        pathPillars = record.pathPillars.ifEmpty { listOf("", "", "") },
        powers = record.powers.map(Power::canonicalized),
        inventory = record.resolveInventoryItems(),
        itemCreationDraft = record.itemCreationDraft,
        bodyRegions = record.resolveLegacyBodyRegions(state.body),
        agilityLimit = record.agilityLimit,
        organs = record.resolveLegacyOrgans(state.body),
        mysticAbilities = record.mysticAbilities.map(MysticAbility::canonicalized),
        conditions = record.resolveLegacyConditions(state.conditions),
        story = record.story,
        notes = record.notes,
        transports = record.transports,
        familiars = record.familiars,
        divineAscension = CharacterPayloadCodec.stringToDivineAscension(record.divineAscensionPayload),
        divineRuntime = CharacterPayloadCodec.stringToDivineRuntime(record.divineRuntimePayload),
        personalNotes = record.resolveLegacyPersonalNotes(),
        lockType = record.resolveLockType(),
        lockedBy = record.lockedBy,
        lockedAt = record.lockedAt,
        updatedAt = record.updatedAt,
        lastEditedBy = record.lastEditedBy,
        fieldUpdatedAt = record.fieldUpdatedAt,
        dirty = record.dirty,
        lastSyncedAt = record.lastSyncedAt,
        deleted = record.deleted,
        appliedDeliveryIds = record.appliedDeliveryIds,
    )
}

fun CharacterRecord.toDomain(): Character {
    val state = decodeCanonicalState()
    return buildBaseDomainCharacter(state)
        .applyRecordSheetDetails(this, state)
        .withMigratedCreationRules()
        .withRefreshedPresetPowers()
        .withNormalizedInventory()
        .synchronizeItemPowers()
}

private data class PersistedRecordFlags(
    val persistedBody: BodyState?,
    val persistedConditions: List<ConditionInstance>,
    val canStripBodyRegions: Boolean,
    val canStripOrgans: Boolean,
    val canStripConditions: Boolean,
)

private fun Character.resolvePersistedRecordFlags(): PersistedRecordFlags {
    val persistedBody = bodyStateForPersistence()
    val persistedConditions = conditionsForPersistence()
    val normalizedRegions = normalizeBodyRegions(bodyRegions)
    val defaultRegions = normalizeBodyRegions(defaultBodyRegions())
    val canStripBodyRegions = persistedBody != null && (
        normalizedRegions == defaultRegions ||
            persistedBody.regions.map { it.toLegacyRegion() } == normalizedRegions
        )
    val canStripOrgans = persistedBody != null && (
        organs.isEmpty() ||
            persistedBody.organs.map { it.toLegacyStatus() } == organs
        )
    val canStripConditions = conditions.isEmpty() ||
        persistedConditions.map { it.toLegacyEffect() } == conditions
    return PersistedRecordFlags(
        persistedBody = persistedBody,
        persistedConditions = persistedConditions,
        canStripBodyRegions = canStripBodyRegions,
        canStripOrgans = canStripOrgans,
        canStripConditions = canStripConditions,
    )
}

private fun Character.buildBaseRecord(flags: PersistedRecordFlags): CharacterRecord {
    val (persistedItems, persistedCatalog) = itemsForPersistence()
    return CharacterRecord(
        id = id,
        ownerId = ownerId,
        campaignId = normalizeCampaignId(campaignId),
        name = name,
        race = race,
        subRace = subRace,
        raceAttribute = raceAttribute,
        occupation = occupation,
        age = age,
        level = level,
        creationStatus = creationStatus.name,
        creationStep = creationStep,
        creationCompletedAt = creationCompletedAt,
        creationRulesVersion = creationRulesVersion,
        itemSchemaVersion = itemSchemaVersion,
        canonicalSchemaVersion = canonicalSchemaVersion,
        migrationReviewPayload = MigrationReviewCodec.encode(migrationReviews),
        unrecognizedFieldsJson = unrecognizedFieldsJson,
        achievementsPayload = AchievementCodec.encode(achievements),
        canonicalAbilitiesPayload = canonicalConverters.canonicalAbilitiesToString(abilitiesForPersistence()),
        canonicalBodyPayload = extendedConverters.canonicalBodyToString(flags.persistedBody).orEmpty(),
        canonicalConditionsPayload = canonicalConverters.canonicalConditionsToString(flags.persistedConditions),
        activeModifiersPayload = extendedConverters.activeModifiersToString(activeModifiers),
        canonicalItemsPayload = canonicalConverters.canonicalItemsToString(persistedItems),
        scopedItemCatalogPayload = CharacterPayloadCodec.scopedItemCatalogToString(persistedCatalog),
        canonicalProgressionPayload = CharacterPayloadCodec.progressionToString(progression),
        progressionLifeBonus = progressionLifeBonus,
        progressionSanityBonus = progressionSanityBonus,
        progressionArcaneBonus = progressionArcaneBonus,
        progressionEnergyBonus = progressionEnergyBonus,
        progressionHistory = progressionHistory,
        money = money,
        // Maximums are projections of the canonical formulas, never persisted authority.
        life = life.copy(maximum = 0),
        sanity = sanity.copy(maximum = 0),
        arcane = arcane.copy(maximum = 0),
        energy = energy.copy(maximum = 0),
        destiny = destiny.copy(maximum = 0),
        exhaustion = exhaustion,
        corruption = corruption.copy(current = corruption.current.coerceIn(0, 100), maximum = 100),
    )
}

private fun CharacterRecord.applyCharacterSheetDetails(
    character: Character,
    flags: PersistedRecordFlags,
): CharacterRecord = copy(
    attributes = character.attributes,
    // Protection totals are derived from attributes, equipment and adjustments on read.
    protections = emptyMap(),
    protectionAdjustments = character.protectionAdjustments,
    positiveTraits = character.positiveTraits,
    negativeTraits = character.negativeTraits,
    pathName = character.pathName,
    pathMotto = character.pathMotto,
    powers = character.powers.map(Power::canonicalized),
    inventory = character.withNormalizedInventory().inventory,
    itemCreationDraft = character.itemCreationDraft,
    story = character.story,
    notes = "",
    transports = character.transports,
    familiars = character.familiars,
    divineAscensionPayload = CharacterPayloadCodec.divineAscensionToString(character.divineAscension),
    divineRuntimePayload = CharacterPayloadCodec.divineRuntimeToString(character.divineRuntime),
    personalNotes = character.personalNotes,
    updatedAt = character.updatedAt,
    lastEditedBy = character.lastEditedBy,
    fieldUpdatedAt = character.fieldUpdatedAt,
    dirty = character.dirty,
    lastSyncedAt = character.lastSyncedAt,
    height = character.height,
    sex = character.sex,
    size = character.size,
    photoUri = character.photoUri,
    learnedKnowledges = character.learnedKnowledges,
    arcaneKnowledges = character.arcaneKnowledges,
    battleTechniques = character.battleTechniques,
    pathKeywords = character.pathKeywords,
    pathPillars = character.pathPillars,
    bodyRegions = if (flags.canStripBodyRegions) emptyList() else character.bodyRegions,
    agilityLimit = character.agilityLimit,
    organs = if (flags.canStripOrgans) emptyList() else character.organs,
    mysticAbilities = character.mysticAbilities.map(MysticAbility::canonicalized),
    conditions = if (flags.canStripConditions) emptyList() else character.conditions,
    isLocked = character.isLocked,
    lockType = character.lockType.name,
    lockedBy = character.lockedBy,
    lockedAt = character.lockedAt,
    deleted = character.deleted,
    appliedDeliveryIds = character.appliedDeliveryIds,
)

fun Character.toRecord(): CharacterRecord {
    if (canonicalSchemaVersion != com.kinderman.sdo.domain.model.CURRENT_CHARACTER_SCHEMA_VERSION) {
        throw com.kinderman.sdo.domain.model.DomainError.LegacyWriteRejected()
    }
    val flags = resolvePersistedRecordFlags()
    return buildBaseRecord(flags).applyCharacterSheetDetails(this, flags)
}

fun CharacterRecord.hasRedundantLegacyProjections(): Boolean {
    if (protections.isNotEmpty() || notes.isNotBlank()) return true
    val decodedBody = canonicalBodyPayload
        .takeIf { it.isNotBlank() && CharacterPayloadCodec.isCanonicalBodyPayloadValid(it) }
        ?.let(extendedConverters::stringToCanonicalBody)
    if (decodedBody != null) {
        val normalizedRegions = normalizeBodyRegions(bodyRegions)
        val defaultRegions = normalizeBodyRegions(defaultBodyRegions())
        if (bodyRegions.isNotEmpty() && (
                normalizedRegions == defaultRegions ||
                    decodedBody.regions.map { it.toLegacyRegion() } == normalizedRegions
                )
        ) {
            return true
        }
        if (organs.isNotEmpty() && decodedBody.organs.map { it.toLegacyStatus() } == organs) {
            return true
        }
    }
    val decodedConditions = canonicalConditionsPayload
        .takeIf { it.isNotBlank() && CharacterPayloadCodec.isCanonicalConditionsPayloadValid(it) }
        ?.let(canonicalConverters::stringToCanonicalConditions)
    if (decodedConditions != null && conditions.isNotEmpty() && decodedConditions.map { it.toLegacyEffect() } == conditions) {
        return true
    }
    return false
}

fun CharacterRecord.optimizedForFirestore(
    migrationManager: CharacterMigrationManager = CharacterMigrationManager(),
): CharacterRecord {
    val migrated = if (migrationManager.requiresMigration(this)) {
        migrationManager.migrate(this, markDirty = false)
    } else {
        this
    }
    return migrated.copy(dirty = false, lastSyncedAt = 0)
}

/**
 * Build a minimal top-level Firestore update map containing only fields that changed
 * between [before] and [after] (plus optional deletions of stripped legacy projections).
 */
fun firestoreCharacterPatch(
    before: CharacterRecord,
    after: CharacterRecord,
    existingDocumentKeys: Set<String> = emptySet(),
    deleteValue: Any? = null,
): Map<String, Any?> = buildMap {
    diffIdentityAndCanonicalFields(before, after)
    diffStatsAndSheetFields(before, after)
    diffLegacyFields(before, after, existingDocumentKeys, deleteValue)
}

private fun <T> MutableMap<String, Any?>.putDiff(key: String, oldVal: T, newVal: T) {
    if (oldVal != newVal) put(key, newVal)
}

private fun MutableMap<String, Any?>.diffIdentityAndCanonicalFields(
    before: CharacterRecord,
    after: CharacterRecord,
) {
    putDiff("ownerId", before.ownerId, after.ownerId)
    putDiff("campaignId", before.campaignId, after.campaignId)
    putDiff("name", before.name, after.name)
    putDiff("race", before.race, after.race)
    putDiff("subRace", before.subRace, after.subRace)
    putDiff("raceAttribute", before.raceAttribute, after.raceAttribute)
    putDiff("occupation", before.occupation, after.occupation)
    putDiff("age", before.age, after.age)
    putDiff("level", before.level, after.level)
    putDiff("creationStatus", before.creationStatus, after.creationStatus)
    putDiff("creationStep", before.creationStep, after.creationStep)
    putDiff("creationCompletedAt", before.creationCompletedAt, after.creationCompletedAt)
    putDiff("creationRulesVersion", before.creationRulesVersion, after.creationRulesVersion)
    putDiff("itemSchemaVersion", before.itemSchemaVersion, after.itemSchemaVersion)
    putDiff("canonicalSchemaVersion", before.canonicalSchemaVersion, after.canonicalSchemaVersion)
    putDiff("migrationReviewPayload", before.migrationReviewPayload, after.migrationReviewPayload)
    putDiff("unrecognizedFieldsPayload", before.unrecognizedFieldsJson, after.unrecognizedFieldsJson)
    putDiff("achievementsPayload", before.achievementsPayload, after.achievementsPayload)
    putDiff("canonicalAbilitiesPayload", before.canonicalAbilitiesPayload, after.canonicalAbilitiesPayload)
    putDiff("canonicalBodyPayload", before.canonicalBodyPayload, after.canonicalBodyPayload)
    putDiff("canonicalConditionsPayload", before.canonicalConditionsPayload, after.canonicalConditionsPayload)
    putDiff("activeModifiersPayload", before.activeModifiersPayload, after.activeModifiersPayload)
    putDiff("canonicalItemsPayload", before.canonicalItemsPayload, after.canonicalItemsPayload)
    putDiff("scopedItemCatalogPayload", before.scopedItemCatalogPayload, after.scopedItemCatalogPayload)
    putDiff("canonicalProgressionPayload", before.canonicalProgressionPayload, after.canonicalProgressionPayload)
    putDiff("progressionLifeBonus", before.progressionLifeBonus, after.progressionLifeBonus)
    putDiff("progressionSanityBonus", before.progressionSanityBonus, after.progressionSanityBonus)
    putDiff("progressionArcaneBonus", before.progressionArcaneBonus, after.progressionArcaneBonus)
    putDiff("progressionEnergyBonus", before.progressionEnergyBonus, after.progressionEnergyBonus)
    putDiff("progressionHistory", before.progressionHistory, after.progressionHistory)
    putDiff("money", before.money, after.money)
    putDiff("life", before.life, after.life)
    putDiff("sanity", before.sanity, after.sanity)
    putDiff("arcane", before.arcane, after.arcane)
    putDiff("energy", before.energy, after.energy)
    putDiff("destiny", before.destiny, after.destiny)
    putDiff("exhaustion", before.exhaustion, after.exhaustion)
    putDiff("corruption", before.corruption, after.corruption)
}

private fun MutableMap<String, Any?>.diffStatsAndSheetFields(
    before: CharacterRecord,
    after: CharacterRecord,
) {
    putDiff("attributes", before.attributes, after.attributes)
    putDiff("protectionAdjustments", before.protectionAdjustments, after.protectionAdjustments)
    putDiff("positiveTraits", before.positiveTraits, after.positiveTraits)
    putDiff("negativeTraits", before.negativeTraits, after.negativeTraits)
    putDiff("pathName", before.pathName, after.pathName)
    putDiff("pathMotto", before.pathMotto, after.pathMotto)
    putDiff("powers", before.powers, after.powers)
    putDiff("inventory", before.inventory, after.inventory)
    putDiff("itemCreationDraft", before.itemCreationDraft, after.itemCreationDraft)
    putDiff("story", before.story, after.story)
    putDiff("transports", before.transports, after.transports)
    putDiff("familiars", before.familiars, after.familiars)
    putDiff("personalNotes", before.personalNotes, after.personalNotes)
    putDiff("updatedAt", before.updatedAt, after.updatedAt)
    putDiff("lastEditedBy", before.lastEditedBy, after.lastEditedBy)
    putDiff("fieldUpdatedAt", before.fieldUpdatedAt, after.fieldUpdatedAt)
    putDiff("height", before.height, after.height)
    putDiff("sex", before.sex, after.sex)
    putDiff("size", before.size, after.size)
    putDiff("photoUri", before.photoUri, after.photoUri)
    putDiff("learnedKnowledges", before.learnedKnowledges, after.learnedKnowledges)
    putDiff("arcaneKnowledges", before.arcaneKnowledges, after.arcaneKnowledges)
    putDiff("battleTechniques", before.battleTechniques, after.battleTechniques)
    putDiff("pathKeywords", before.pathKeywords, after.pathKeywords)
    putDiff("pathPillars", before.pathPillars, after.pathPillars)
    putDiff("containerCapacity", before.containerCapacity, after.containerCapacity)
    putDiff("agilityLimit", before.agilityLimit, after.agilityLimit)
    putDiff("mysticAbilities", before.mysticAbilities, after.mysticAbilities)
    putDiff("isLocked", before.isLocked, after.isLocked)
    putDiff("lockType", before.lockType, after.lockType)
    putDiff("lockedBy", before.lockedBy, after.lockedBy)
    putDiff("lockedAt", before.lockedAt, after.lockedAt)
    putDiff("deleted", before.deleted, after.deleted)
    putDiff("appliedDeliveryIds", before.appliedDeliveryIds, after.appliedDeliveryIds)
}

private fun MutableMap<String, Any?>.diffLegacyFields(
    before: CharacterRecord,
    after: CharacterRecord,
    existingDocumentKeys: Set<String>,
    deleteValue: Any?,
) {
    fun diffLegacy(key: String, isEmpty: Boolean, oldVal: Any?, newVal: Any?) {
        if (isEmpty && key in existingDocumentKeys && deleteValue != null) {
            put(key, deleteValue)
        } else if (oldVal != newVal) {
            put(key, newVal)
        }
    }
    diffLegacy("protections", after.protections.isEmpty(), before.protections, after.protections)
    diffLegacy("notes", after.notes.isBlank(), before.notes, after.notes)
    diffLegacy("bodyRegions", after.bodyRegions.isEmpty(), before.bodyRegions, after.bodyRegions)
    diffLegacy("organs", after.organs.isEmpty(), before.organs, after.organs)
    diffLegacy("conditions", after.conditions.isEmpty(), before.conditions, after.conditions)
    if ("dirty" in existingDocumentKeys && deleteValue != null) put("dirty", deleteValue)
}

private fun Character.itemsForPersistence(): Pair<List<com.kinderman.sdo.domain.model.ItemState>, List<com.kinderman.sdo.domain.model.ScopedItemDefinition>> {
    val definitions = customItemCatalog.associateBy { it.reference }.toMutableMap()
    val states = inventory.map { item ->
        val existing = itemStates.firstOrNull { it.id.value == item.id }
        val custom = item.catalogEntryId.isBlank()
        val projectedReference = com.kinderman.sdo.domain.model.CatalogReference(
            com.kinderman.sdo.domain.model.ItemCatalogId(if (custom) "character:$id:${item.id}" else item.catalogEntryId),
            item.catalogVersion.coerceAtLeast(1),
        )
        val reference = existing?.definition?.takeIf {
            custom || (it.id.value == item.catalogEntryId && it.revision == item.catalogVersion.coerceAtLeast(1))
        } ?: projectedReference
        if (custom) definitions.putIfAbsent(reference, com.kinderman.sdo.domain.model.ScopedItemDefinition(
            reference, com.kinderman.sdo.domain.model.CatalogScope.Character, id,
            item.name.ifBlank { "Item sem nome" }, item.effect,
        ))
        (existing ?: com.kinderman.sdo.domain.model.ItemState(
            id = com.kinderman.sdo.domain.model.ItemInstanceId(item.id),
            definition = reference,
            scope = if (custom) com.kinderman.sdo.domain.model.CatalogScope.Character else com.kinderman.sdo.domain.model.CatalogScope.Canonical,
        )).copy(
            definition = reference,
            stack = com.kinderman.sdo.domain.model.StackState(item.quantity.coerceAtLeast(0), existing?.stack?.groupingKey),
            consumable = if (item.linkedAshId.isNotBlank())
                (existing?.consumable ?: com.kinderman.sdo.domain.model.ConsumableState()).copy(doses = item.quantity.coerceAtLeast(0))
            else existing?.consumable,
        )
    }
    return states to definitions.values.toList()
}

private object MigrationReviewCodec {
    private val encoder = java.util.Base64.getUrlEncoder().withoutPadding()
    private val decoder = java.util.Base64.getUrlDecoder()

    fun encode(reviews: List<NeedsReview>): String = reviews.joinToString(".") { review ->
        listOf(review.field, review.legacyValue, review.reason).joinToString("~") {
            encoder.encodeToString(it.toByteArray(Charsets.UTF_8))
        }
    }

    fun decode(payload: String): List<NeedsReview> = payload.split('.').filter(String::isNotBlank).mapNotNull { row ->
        val fields = row.split('~').mapNotNull { encoded ->
            runCatching { decoder.decode(encoded).toString(Charsets.UTF_8) }.getOrNull()
        }
        fields.takeIf { it.size == 3 }?.let { NeedsReview(it[0], it[1], it[2]) }
    }
}

private fun resolveProtectionAdjustments(
    attributes: List<AttributeValue>,
    storedProtections: Map<String, Int>,
    storedAdjustments: Map<String, Int>,
): Map<String, Int> {
    if (storedAdjustments.isNotEmpty()) return defaultProtectionAdjustments() + storedAdjustments
    if (storedProtections == defaultProtections()) return defaultProtectionAdjustments()

    fun attribute(acronym: String): Int = attributes.firstOrNull { it.acronym == acronym }?.value ?: 0
    fun skill(attributeAcronym: String, name: String): Int = attributes
        .firstOrNull { it.acronym == attributeAcronym }
        ?.skills
        ?.firstOrNull { it.name == name }
        ?.value
        ?: 0

    val generalTotal = storedProtections["Geral"] ?: 10
    val bases = linkedMapOf(
        "Geral" to 10,
        "Esquiva" to (generalTotal + attribute("AGI") + skill("AGI", "Reflexos")),
        "Postura" to (10 + attribute("CAR") + skill("CAR", "Lábia")),
        "Mental" to (10 + attribute("INT") + skill("INT", "Sanidade")),
        "Arcana" to (10 + attribute("POD") + skill("POD", "Arcano")),
    )
    return bases.mapValues { (name, base) -> (storedProtections[name] ?: base) - base }
}

/** Normalizes root lock and campaign invariants before Spark v2 wire encoding. */
fun CharacterRecord.normalizedForSparkV2(): CharacterRecord {
    val resolvedLockType = if (lockType == "NONE" && isLocked) {
        CharacterLock.HISTORIAN.name
    } else if (lockType in setOf("NONE", "PLAYER", "HISTORIAN")) {
        lockType
    } else {
        CharacterLock.NONE.name
    }
    return copy(
        campaignId = normalizeCampaignId(campaignId),
        lockType = resolvedLockType,
        isLocked = resolvedLockType != CharacterLock.NONE.name,
        lockedBy = if (resolvedLockType == CharacterLock.NONE.name) "" else lockedBy,
        lockedAt = if (resolvedLockType == CharacterLock.NONE.name) null else lockedAt,
    )
}
