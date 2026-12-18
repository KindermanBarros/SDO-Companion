package com.kinderman.sdo.data.local

import com.kinderman.sdo.domain.model.CURRENT_ITEM_DATA_VERSION
import com.kinderman.sdo.domain.model.CURRENT_CHARACTER_SCHEMA_VERSION
import com.kinderman.sdo.domain.model.NeedsReview
import com.kinderman.sdo.domain.model.AuditableChoice
import com.kinderman.sdo.domain.model.CatalogEntryId
import com.kinderman.sdo.domain.model.CatalogReference
import com.kinderman.sdo.domain.model.CatalogScope
import com.kinderman.sdo.domain.model.CharacterProgression
import com.kinderman.sdo.domain.model.ChoiceKind
import com.kinderman.sdo.domain.model.ConsumableState
import com.kinderman.sdo.domain.model.EntityId
import com.kinderman.sdo.domain.model.ItemCatalogId
import com.kinderman.sdo.domain.model.ItemInstanceId
import com.kinderman.sdo.domain.model.ItemState
import com.kinderman.sdo.domain.model.NarrativeSourceId
import com.kinderman.sdo.domain.model.ScopedItemDefinition
import com.kinderman.sdo.domain.model.SourceRef
import com.kinderman.sdo.domain.model.StackState

const val CURRENT_CREATION_RULES_VERSION = 2

/** Coordinates every persisted character migration in version order. */
class CharacterMigrationManager(
    private val steps: List<CharacterMigrationStep> = defaultCharacterMigrationSteps,
) {
    init {
        require(steps.zipWithNext().all { (current, next) -> current.targetVersion == next.sourceVersion }) {
            "Character migrations must form an uninterrupted version chain."
        }
    }

    fun requiresMigration(record: CharacterRecord): Boolean =
        record.canonicalSchemaVersion < CURRENT_CHARACTER_SCHEMA_VERSION || record.requiresCurrentDataRepair()

    fun migrate(record: CharacterRecord, markDirty: Boolean): CharacterRecord {
        if (record.canonicalSchemaVersion > CURRENT_CHARACTER_SCHEMA_VERSION) {
            throw com.kinderman.sdo.domain.model.DomainError.UnsupportedSchemaVersion(
                "A ficha usa schema ${record.canonicalSchemaVersion}; este app suporta até $CURRENT_CHARACTER_SCHEMA_VERSION.",
            )
        }
        var migrated = record
        while (migrated.canonicalSchemaVersion < CURRENT_CHARACTER_SCHEMA_VERSION) {
            val step = steps.singleOrNull { it.sourceVersion == migrated.canonicalSchemaVersion }
                ?: error("Não existe migração de ficha a partir da versão ${migrated.canonicalSchemaVersion}.")
            migrated = step.migrate(migrated)
            check(migrated.canonicalSchemaVersion == step.targetVersion) {
                "A migração ${step.sourceVersion} → ${step.targetVersion} não atualizou a versão da ficha."
            }
        }
        if (migrated.requiresCurrentDataRepair()) migrated = migrateCurrentData(migrated)
        return if (migrated == record) record else migrated.copy(dirty = record.dirty || markDirty, lastSyncedAt = record.lastSyncedAt)
    }

    suspend fun migrateStoredCharacters(dao: CharacterDao): Int {
        var migratedCount = 0
        dao.all().forEach { record ->
            val migrated = migrate(record, markDirty = true)
            if (migrated != record) {
                dao.upsert(migrated)
                migratedCount++
            }
        }
        return migratedCount
    }
}

interface CharacterMigrationStep {
    val sourceVersion: Int
    val targetVersion: Int
    fun migrate(record: CharacterRecord): CharacterRecord
}

private object LegacyCharacterMigration : CharacterMigrationStep {
    override val sourceVersion = 0
    override val targetVersion = 1

    override fun migrate(record: CharacterRecord): CharacterRecord = record.copy(canonicalSchemaVersion = targetVersion)
}

private object StructuredCharacterMigration : CharacterMigrationStep {
    override val sourceVersion = 1
    override val targetVersion = 2

    override fun migrate(record: CharacterRecord): CharacterRecord =
        migrateCurrentData(record).copy(canonicalSchemaVersion = targetVersion)
}

private val defaultCharacterMigrationSteps = listOf(LegacyCharacterMigration, StructuredCharacterMigration)

private fun CharacterRecord.requiresCurrentDataRepair(): Boolean =
        canonicalAbilitiesPayload.isBlank() ||
        canonicalBodyPayload.isBlank() ||
        canonicalConditionsPayload.isBlank() ||
        activeModifiersPayload.isBlank() ||
        canonicalItemsPayload.isBlank() ||
        scopedItemCatalogPayload.isBlank() ||
        canonicalProgressionPayload.isBlank() ||
        itemSchemaVersion < CURRENT_ITEM_DATA_VERSION ||
        creationRulesVersion < CURRENT_CREATION_RULES_VERSION ||
        inventory.any { it.dataVersion < CURRENT_ITEM_DATA_VERSION } ||
        hasRedundantLegacyProjections()

private fun migrateCurrentData(record: CharacterRecord): CharacterRecord = with(record) {
    if (!requiresCurrentDataRepair()) return record
    val migrationSource = if (itemSchemaVersion < CURRENT_ITEM_DATA_VERSION) {
        copy(inventory = inventory.map { item -> item.copy(dataVersion = minOf(item.dataVersion, itemSchemaVersion)) })
    } else this
    val domain = migrationSource.toDomain()
    val (itemStates, scopedCatalog) = migrationSource.canonicalInventory()
    val reviews = (domain.migrationReviews + migrationSource.legacyReviewQueue()).distinct()
    return domain.copy(
        canonicalSchemaVersion = CURRENT_CHARACTER_SCHEMA_VERSION,
        migrationReviews = reviews,
        itemSchemaVersion = CURRENT_ITEM_DATA_VERSION,
        creationRulesVersion = maxOf(creationRulesVersion, CURRENT_CREATION_RULES_VERSION),
        itemStates = itemStates,
        customItemCatalog = scopedCatalog,
        progression = migrationSource.canonicalProgression(),
    ).toRecord().copy(
        canonicalSchemaVersion = CURRENT_CHARACTER_SCHEMA_VERSION,
        itemSchemaVersion = CURRENT_ITEM_DATA_VERSION,
        creationRulesVersion = maxOf(creationRulesVersion, CURRENT_CREATION_RULES_VERSION),
        dirty = dirty,
        lastSyncedAt = lastSyncedAt,
    )
}

private fun CharacterRecord.hasValidCanonicalInventoryPayloads(): Boolean {
    val hasItems = canonicalItemsPayload.isNotBlank() &&
        CharacterPayloadCodec.isCanonicalItemsPayloadValid(canonicalItemsPayload)
    val hasCatalog = scopedItemCatalogPayload.isNotBlank() &&
        CharacterPayloadCodec.isScopedItemCatalogPayloadValid(scopedItemCatalogPayload)
    return hasItems && hasCatalog
}

private fun CharacterRecord.canonicalInventory(): Pair<List<ItemState>, List<ScopedItemDefinition>> {
    if (hasValidCanonicalInventoryPayloads()) {
        val converters = CharacterConverters()
        return converters.stringToCanonicalItems(canonicalItemsPayload) to
            CharacterPayloadCodec.stringToScopedItemCatalog(scopedItemCatalogPayload)
    }
    val definitions = mutableListOf<ScopedItemDefinition>()
    val states = inventory.map { item ->
        val custom = item.catalogEntryId.isBlank()
        val definitionId = if (custom) "character:$id:${item.id}" else item.catalogEntryId
        val reference = CatalogReference(ItemCatalogId(definitionId), item.catalogVersion.coerceAtLeast(1))
        if (custom) {
            definitions += ScopedItemDefinition(
                reference = reference,
                scope = CatalogScope.Character,
                ownerScopeId = id,
                name = item.name.ifBlank { "Item sem nome" },
                description = item.effect,
            )
        }
        ItemState(
            id = ItemInstanceId(item.id),
            definition = reference,
            scope = if (custom) CatalogScope.Character else CatalogScope.Canonical,
            stack = StackState(item.quantity.coerceAtLeast(0)),
            consumable = item.linkedAshId.takeIf(String::isNotBlank)?.let {
                ConsumableState(doses = item.quantity.coerceAtLeast(0))
            },
        )
    }
    return states to definitions.distinctBy { it.reference }
}

private fun CharacterRecord.canonicalProgression(): CharacterProgression {
    if (canonicalProgressionPayload.isNotBlank() && CharacterPayloadCodec.isProgressionPayloadValid(canonicalProgressionPayload)) {
        return CharacterPayloadCodec.stringToCanonicalProgression(canonicalProgressionPayload)
    }
    return CharacterProgression(
        progressionHistory.map { record ->
            AuditableChoice(
                id = EntityId("progression:${record.id}"),
                kind = ChoiceKind.PROGRESSION,
                option = CatalogReference(CatalogEntryId("progression:${record.previousLevel}-${record.newLevel}"), 1),
                source = SourceRef.Narrative(NarrativeSourceId("legacy-progression:${record.id}")),
                grantedEntityIds = record.rewards.mapIndexed { index, reward ->
                    EntityId("progression:${record.id}:$index:${reward.type}:${reward.targetId}:${reward.catalogEntryId}")
                },
                chosenAt = record.appliedAt,
            )
        }.distinctBy { it.id },
    )
}

/** Collects ambiguous legacy mechanics verbatim. It never parses prose or invents references. */
private fun CharacterRecord.legacyReviewQueue(): List<NeedsReview> = buildList {
    collectInvalidCanonicalPayloads(this@legacyReviewQueue)
    collectPowerReviews(this@legacyReviewQueue)
    collectMysticAbilityReviews(this@legacyReviewQueue)
    collectConditionAndBodyReviews(this@legacyReviewQueue)
    collectCreationAndKnowledgeReviews(this@legacyReviewQueue)
    collectInventoryReviews(this@legacyReviewQueue)
}

private fun MutableList<NeedsReview>.collectInvalidCanonicalPayloads(record: CharacterRecord) {
    val checks = listOf(
        Triple("canonicalAbilitiesPayload", record.canonicalAbilitiesPayload, CharacterPayloadCodec.isCanonicalAbilitiesPayloadValid(record.canonicalAbilitiesPayload)),
        Triple("canonicalBodyPayload", record.canonicalBodyPayload, CharacterPayloadCodec.isCanonicalBodyPayloadValid(record.canonicalBodyPayload)),
        Triple("canonicalConditionsPayload", record.canonicalConditionsPayload, CharacterPayloadCodec.isCanonicalConditionsPayloadValid(record.canonicalConditionsPayload)),
        Triple("activeModifiersPayload", record.activeModifiersPayload, CharacterPayloadCodec.isActiveModifiersPayloadValid(record.activeModifiersPayload)),
        Triple("canonicalItemsPayload", record.canonicalItemsPayload, CharacterPayloadCodec.isCanonicalItemsPayloadValid(record.canonicalItemsPayload)),
        Triple("scopedItemCatalogPayload", record.scopedItemCatalogPayload, CharacterPayloadCodec.isScopedItemCatalogPayloadValid(record.scopedItemCatalogPayload)),
        Triple("canonicalProgressionPayload", record.canonicalProgressionPayload, CharacterPayloadCodec.isProgressionPayloadValid(record.canonicalProgressionPayload)),
    )
    checks.filterNot { it.third }.forEach { (field, value, _) ->
        add(NeedsReview(field, value, "Payload canônico inválido; revisar o registro estruturado sem inferência textual."))
    }
}

private fun MutableList<NeedsReview>.collectPowerReviews(record: CharacterRecord) {
    record.powers.forEach { power ->
        listOf(
            "power.effect" to power.effect,
            "power.limit" to power.limit,
            "power.activationCondition" to power.activationCondition,
            "power.deactivationCondition" to power.deactivationCondition,
        ).filter { it.second.isNotBlank() }.forEach { (field, value) ->
            add(NeedsReview("$field:${power.id}", value, "Converter para operação/referência tipada."))
        }
        val missingReference = when (power.canonicalSource) {
            com.kinderman.sdo.domain.model.AbilitySource.KNOWLEDGE -> power.knowledgeId.isBlank() || power.knowledgeLevel == null
            com.kinderman.sdo.domain.model.AbilitySource.ITEM -> power.linkedItemId.isBlank()
            else -> power.sourceId.isBlank()
        }
        if (missingReference) {
            add(
                NeedsReview(
                    "power.sourceRef:${power.id}",
                    power.origin,
                    "Selecionar SourceRef tipado; nomes e descrições não são convertidos automaticamente.",
                ),
            )
        }
    }
}

private fun MutableList<NeedsReview>.collectMysticAbilityReviews(record: CharacterRecord) {
    record.mysticAbilities.forEach { ability ->
        if (ability.effect.isNotBlank()) {
            add(NeedsReview("ability.effect:${ability.id}", ability.effect, "Revisar operações executáveis sem interpretar a descrição."))
        }
        val missingReference = !ability.type.equals("Cinza", true) && when (ability.canonicalSource) {
            com.kinderman.sdo.domain.model.AbilitySource.KNOWLEDGE -> ability.knowledgeId.isBlank() || ability.knowledgeLevel == null
            com.kinderman.sdo.domain.model.AbilitySource.ITEM -> ability.linkedInventoryItemId.isBlank()
            else -> ability.source.isBlank()
        }
        if (missingReference) {
            add(
                NeedsReview(
                    "ability.sourceRef:${ability.id}",
                    ability.source,
                    "Selecionar SourceRef tipado; a migração não inventa referências ausentes.",
                ),
            )
        }
    }
}

private fun MutableList<NeedsReview>.collectConditionAndBodyReviews(record: CharacterRecord) {
    record.conditions.forEach { collectSingleConditionReview(it) }
    record.bodyRegions.forEach { collectSingleBodyRegionReview(it) }
    record.organs.forEach { collectSingleOrganReview(it) }
}

private fun MutableList<NeedsReview>.collectSingleConditionReview(
    condition: com.kinderman.sdo.domain.model.ConditionEffect,
) {
    if (com.kinderman.sdo.domain.model.ConditionKind.fromName(condition.name) == null) {
        add(NeedsReview("condition.kind:${condition.id}", condition.name, "Selecionar ConditionKind tipado."))
    }
    if (condition.intensity.isNotBlank()) {
        add(NeedsReview("condition.intensity:${condition.id}", condition.intensity, "Selecionar intensidade tipada."))
    }
    if (condition.duration.isNotBlank()) {
        add(NeedsReview("condition.duration:${condition.id}", condition.duration, "Selecionar duração tipada."))
    }
}

private fun MutableList<NeedsReview>.collectSingleBodyRegionReview(
    region: com.kinderman.sdo.domain.model.BodyRegion,
) {
    if (com.kinderman.sdo.domain.model.BodyRegionSlot.fromName(region.name) == null) {
        add(
            NeedsReview(
                "body.region:${region.roll}",
                region.name,
                "Selecionar BodyRegionSlot tipado; a migração não infere regiões por texto.",
            ),
        )
    }
    if (region.damage.isNotBlank()) add(NeedsReview("body.damage:${region.name}", region.damage, "Registrar InjuryEvent tipado."))
    if (region.implants.isNotBlank()) add(NeedsReview("body.implants:${region.name}", region.implants, "Vincular ItemInstanceId de implante."))
}

private fun MutableList<NeedsReview>.collectSingleOrganReview(
    organ: com.kinderman.sdo.domain.model.OrganStatus,
) {
    if (organ.implant.isNotBlank()) add(NeedsReview("organ.implant:${organ.id}", organ.implant, "Vincular ItemInstanceId de implante."))
    if (organ.effect.isNotBlank()) add(NeedsReview("organ.effect:${organ.id}", organ.effect, "Converter para condição ou modificador tipado."))
}

private fun MutableList<NeedsReview>.collectCreationAndKnowledgeReviews(record: CharacterRecord) {
    if (record.creationCompletedAt != null && record.canonicalProgressionPayload.isBlank()) {
        listOf("race" to record.race, "occupation" to record.occupation, "path" to record.pathName)
            .filter { it.second.isNotBlank() }
            .forEach { (kind, value) ->
                add(
                    NeedsReview(
                        "creation.choice:$kind",
                        value,
                        "Selecionar a revisão de catálogo para registrar esta escolha de criação sem inferência por nome.",
                    ),
                )
            }
    }
    (record.learnedKnowledges + record.arcaneKnowledges + record.battleTechniques)
        .filter { it.category.equals("Especialização", true) && it.specializationParentId.isBlank() }
        .forEach { knowledge ->
            add(
                NeedsReview(
                    "knowledge.parent:${knowledge.id}",
                    knowledge.name,
                    "Selecionar o parentKnowledgeId tipado obrigatório da especialização.",
                ),
            )
        }
}

private fun MutableList<NeedsReview>.collectInventoryReviews(record: CharacterRecord) {
    record.inventory.filter { !it.canonical && it.catalogEntryId.isBlank() }.forEach { item ->
        // A deterministic character-scoped entry is safe; only unresolved mechanics require review.
        if (item.mechanicalEffects.isNotEmpty() || item.effect.isNotBlank()) {
            add(
                NeedsReview(
                    "inventory.mechanics:${item.id}",
                    item.effect,
                    "Vincular operações estruturadas à entrada de catálogo criada para o personagem.",
                ),
            )
        }
    }
    record.inventory.forEach { item ->
        if (item.materialId.isNotBlank() || item.modificationIds.isNotEmpty() || item.gemIds.isNotEmpty()) {
            add(
                NeedsReview(
                    "inventory.installations:${item.id}",
                    (listOf(item.materialId) + item.modificationIds + item.gemIds).filter(String::isNotBlank).joinToString(","),
                    "Selecionar revisões e InstallationId para material, modificações e gemas.",
                ),
            )
        }
    }
}
