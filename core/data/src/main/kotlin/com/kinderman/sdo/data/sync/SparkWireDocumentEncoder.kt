package com.kinderman.sdo.data.sync

import com.google.gson.JsonParser
import com.kinderman.sdo.data.local.CharacterRecord
import com.kinderman.sdo.data.local.CharacterPayloadCodec
import com.kinderman.sdo.data.local.normalizedForSparkV2
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AttributeValue
import com.kinderman.sdo.domain.model.ConditionEffect
import com.kinderman.sdo.domain.model.ConditionInstance
import com.kinderman.sdo.domain.model.DivineSheetPayloads
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ItemState
import com.kinderman.sdo.domain.model.MysticAbility
import com.kinderman.sdo.domain.model.PersonalNote
import com.kinderman.sdo.domain.model.Power
import com.kinderman.sdo.domain.model.encodeSkillSlug
import com.kinderman.sdo.domain.model.encodeWireElementId
import com.kinderman.sdo.domain.model.normalizeCampaignId

internal data class WireEncodeMeta(
    val revision: Long,
    val fieldRevisions: Map<String, Long>,
    val lastOperationId: String,
    val updatedBy: String,
    val updatedAt: Long,
    val authorizedCampaignId: String,
) {
    fun fieldDoc(key: String, value: Any?): Map<String, Any?> {
        val rev = (fieldRevisions["field:$key"] ?: fieldRevisions[key] ?: revision).coerceAtLeast(1L)
        return linkedMapOf(
            "key" to key,
            "value" to value,
            "revision" to rev,
            "lastOperationId" to lastOperationId,
            "updatedBy" to updatedBy,
            "updatedAt" to updatedAt,
        )
    }

    fun itemDoc(itemId: String, kind: String): Map<String, Any?> {
        val rev = (fieldRevisions["item:$itemId"] ?: revision).coerceAtLeast(1L)
        return linkedMapOf(
            "id" to itemId,
            "kind" to kind,
            "deleted" to false,
            "revision" to rev,
            "lastOperationId" to lastOperationId,
            "updatedBy" to updatedBy,
            "updatedAt" to updatedAt,
        )
    }

    fun itemFieldDoc(itemId: String, fieldKey: String, value: Any?): Map<String, Any?> {
        val rev = (fieldRevisions["item:$itemId/field:$fieldKey"] ?: revision).coerceAtLeast(1L)
        return linkedMapOf(
            "key" to fieldKey,
            "value" to value,
            "revision" to rev,
            "lastOperationId" to lastOperationId,
            "updatedBy" to updatedBy,
            "updatedAt" to updatedAt,
        )
    }
}

internal fun encodeSparkDocuments(record: CharacterRecord, meta: WireEncodeMeta): SparkSheetDocuments {
    val normalized = record.normalizedForSparkV2()
    val root = buildRootDocument(normalized, meta)
    val encodedAvatar = SparkWireCodec.encodeAvatar(
        photoUri = normalized.photoUri,
        updatedBy = meta.updatedBy,
        updatedAt = meta.updatedAt,
    )
    val fields = buildSheetFields(normalized, encodedAvatar.preset, meta)
    val items = buildSheetItems(normalized, meta)
    return SparkSheetDocuments(
        root = root,
        fields = fields,
        items = items,
        mediaAvatar = encodedAvatar.mediaDoc,
        localPhotoUri = encodedAvatar.localPhotoUri,
    )
}

private fun buildRootDocument(normalized: CharacterRecord, meta: WireEncodeMeta): Map<String, Any?> = linkedMapOf(
    "id" to normalized.id,
    "ownerId" to normalized.ownerId,
    "campaignId" to normalizeCampaignId(normalized.campaignId),
    "authorizedCampaignId" to normalizeCampaignId(meta.authorizedCampaignId),
    "deleted" to normalized.deleted,
    "schemaVersion" to SparkWireCodec.SCHEMA_VERSION,
    "canonicalSchemaVersion" to normalized.canonicalSchemaVersion,
    "itemSchemaVersion" to normalized.itemSchemaVersion,
    "protocolVersion" to SparkWireCodec.PROTOCOL_VERSION,
    "lockType" to normalized.lockType,
    "isLocked" to normalized.isLocked,
    "lockedBy" to normalized.lockedBy,
    "lockedAt" to normalized.lockedAt,
    "revision" to meta.revision.coerceAtLeast(1L),
    "lastOperationId" to meta.lastOperationId,
    "updatedBy" to meta.updatedBy,
    "updatedAt" to meta.updatedAt,
    "appliedDeliveryIds" to normalized.appliedDeliveryIds,
)

private fun buildSheetFields(
    normalized: CharacterRecord,
    avatarPreset: String,
    meta: WireEncodeMeta,
): Map<String, Map<String, Any?>> {
    val fields = linkedMapOf<String, Map<String, Any?>>()
    putStringFields(normalized, avatarPreset, meta, fields)
    putNumericAndResourceFields(normalized, meta, fields)
    putCollectionFields(normalized, meta, fields)
    return fields
}

private fun putStringFields(
    normalized: CharacterRecord,
    avatarPreset: String,
    meta: WireEncodeMeta,
    fields: MutableMap<String, Map<String, Any?>>,
) {
    val ascension = CharacterPayloadCodec.stringToDivineAscension(normalized.divineAscensionPayload)
    val pairs = listOf(
        "name" to normalized.name,
        "race" to normalized.race,
        "subRace" to normalized.subRace,
        "raceAttribute" to normalized.raceAttribute,
        "occupation" to normalized.occupation,
        "height" to normalized.height,
        "age" to normalized.age,
        "sex" to normalized.sex,
        "size" to normalized.size,
        "avatarPreset" to avatarPreset,
        "pathName" to normalized.pathName,
        "pathMotto" to normalized.pathMotto,
        "story" to normalized.story,
        "agilityLimit" to normalized.agilityLimit,
        "creationStatus" to normalized.creationStatus,
        "itemCreationDraft" to SparkWireCodec.converters.itemCreationDraftToString(normalized.itemCreationDraft).orEmpty(),
        "migrationReviewPayload" to normalized.migrationReviewPayload,
        "unrecognizedFieldsPayload" to normalized.unrecognizedFieldsJson,
        "achievementsPayload" to normalized.achievementsPayload,
        "canonicalBodyPayload" to normalized.canonicalBodyPayload,
        "activeModifiersPayload" to normalized.activeModifiersPayload,
        "scopedItemCatalogPayload" to normalized.scopedItemCatalogPayload,
        "canonicalProgressionPayload" to normalized.canonicalProgressionPayload,
        "transports" to SparkWireCodec.converters.transportsToString(normalized.transports),
        "familiars" to SparkWireCodec.converters.familiarsToString(normalized.familiars),
        DivineSheetPayloads.PASSIVES_FIELD to DivineSheetPayloads.encodePassives(ascension.passiveCapabilities),
        "divineAscensionPayload" to DivineSheetPayloads.encodeAscension(ascension),
        "divineRuntimePayload" to normalized.divineRuntimePayload,
    )
    pairs.forEach { (key, value) -> fields[key] = meta.fieldDoc(key, value) }
}

private fun putNumericAndResourceFields(
    normalized: CharacterRecord,
    meta: WireEncodeMeta,
    fields: MutableMap<String, Map<String, Any?>>,
) {
    fields["level"] = meta.fieldDoc("level", normalized.level.coerceIn(1, 20))
    fields["money"] = meta.fieldDoc("money", normalized.money.coerceAtLeast(0))
    fields["creationStep"] = meta.fieldDoc("creationStep", normalized.creationStep.coerceIn(1, 20))
    fields["creationRulesVersion"] = meta.fieldDoc("creationRulesVersion", normalized.creationRulesVersion.coerceAtLeast(1))
    normalized.creationCompletedAt?.let {
        fields["creationCompletedAt"] = meta.fieldDoc("creationCompletedAt", it.coerceAtLeast(0L))
    }
    fields["containerCapacity"] = meta.fieldDoc("containerCapacity", normalized.containerCapacity.coerceAtLeast(0))
    fields["progressionLifeBonus"] = meta.fieldDoc("progressionLifeBonus", normalized.progressionLifeBonus.coerceAtLeast(0))
    fields["progressionSanityBonus"] = meta.fieldDoc("progressionSanityBonus", normalized.progressionSanityBonus.coerceAtLeast(0))
    fields["progressionArcaneBonus"] = meta.fieldDoc("progressionArcaneBonus", normalized.progressionArcaneBonus.coerceAtLeast(0))
    fields["progressionEnergyBonus"] = meta.fieldDoc("progressionEnergyBonus", normalized.progressionEnergyBonus.coerceAtLeast(0))
    fields["life"] = meta.fieldDoc("life", SparkWireCodec.resourceMap(normalized.life))
    fields["sanity"] = meta.fieldDoc("sanity", SparkWireCodec.resourceMap(normalized.sanity))
    fields["arcane"] = meta.fieldDoc("arcane", SparkWireCodec.resourceMap(normalized.arcane))
    fields["energy"] = meta.fieldDoc("energy", SparkWireCodec.resourceMap(normalized.energy))
    fields["destiny"] = meta.fieldDoc("destiny", SparkWireCodec.resourceMap(normalized.destiny))
    fields["exhaustion"] = meta.fieldDoc("exhaustion", SparkWireCodec.resourceMap(normalized.exhaustion))
    fields["corruption"] = meta.fieldDoc("corruption", SparkWireCodec.resourceMap(normalized.corruption))
}

private fun putCollectionFields(
    normalized: CharacterRecord,
    meta: WireEncodeMeta,
    fields: MutableMap<String, Map<String, Any?>>,
) {
    fields["positiveTraits"] = meta.fieldDoc("positiveTraits", normalized.positiveTraits.take(500))
    fields["negativeTraits"] = meta.fieldDoc("negativeTraits", normalized.negativeTraits.take(500))
    fields["pathKeywords"] = meta.fieldDoc("pathKeywords", normalized.pathKeywords.take(500))
    fields["pathPillars"] = meta.fieldDoc("pathPillars", normalized.pathPillars.take(500))
    fields["learnedKnowledges"] = meta.fieldDoc("learnedKnowledges", SparkWireCodec.toPlainList(normalized.learnedKnowledges).take(500))
    fields["arcaneKnowledges"] = meta.fieldDoc("arcaneKnowledges", SparkWireCodec.toPlainList(normalized.arcaneKnowledges).take(500))
    fields["battleTechniques"] = meta.fieldDoc("battleTechniques", SparkWireCodec.toPlainList(normalized.battleTechniques).take(500))
    fields["progressionHistory"] = meta.fieldDoc("progressionHistory", SparkWireCodec.toPlainList(normalized.progressionHistory).take(500))
    fields["protectionAdjustments"] = meta.fieldDoc("protectionAdjustments", normalized.protectionAdjustments)
}

private fun buildSheetItems(
    normalized: CharacterRecord,
    meta: WireEncodeMeta,
): Map<String, SparkItemBundle> {
    val items = linkedMapOf<String, SparkItemBundle>()
    normalized.inventory.forEach { item ->
        val itemId = encodeWireElementId("inv", item.id)
        items[itemId] = buildInventoryBundle(itemId, item, meta)
    }
    encodeCanonicalItems(normalized.canonicalItemsPayload, meta, items)
    encodeCanonicalAbilities(normalized.canonicalAbilitiesPayload, meta, items)
    encodePowers(normalized.powers, meta, items)
    encodeMysticAbilities(normalized.mysticAbilities, meta, items)
    encodeConditions(normalized, meta, items)
    encodePersonalNotes(normalized.personalNotes, meta, items)
    encodeAttributes(normalized.attributes, meta, items)
    return items
}

private fun buildInventoryBundle(itemId: String, item: InventoryItem, meta: WireEncodeMeta): SparkItemBundle {
    val plain = SparkWireCodec.toPlainMap(item)
    val enhancementsMap = linkedMapOf<String, Any?>(
        "installedEnhancements" to plain["installedEnhancements"],
        "enhancementSlots" to item.enhancementSlots,
        "enhancementChargesCurrent" to item.enhancementChargesCurrent,
        "enhancementChargesMax" to item.enhancementChargesMax,
    )
    val metaMap = buildInventoryMetaMap(item, plain)
    return SparkItemBundle(
        document = meta.itemDoc(itemId, "INVENTORY"),
        fields = linkedMapOf(
            "name" to meta.itemFieldDoc(itemId, "name", item.name.take(2000)),
            "state" to meta.itemFieldDoc(itemId, "state", item.state.take(2000)),
            "quantity" to meta.itemFieldDoc(itemId, "quantity", item.quantity.coerceAtLeast(0)),
            "durabilityCurrent" to meta.itemFieldDoc(itemId, "durabilityCurrent", item.durabilityCurrent.coerceAtLeast(0)),
            "durabilityMax" to meta.itemFieldDoc(itemId, "durabilityMax", item.durabilityMax.coerceAtLeast(0)),
            "itemCondition" to meta.itemFieldDoc(itemId, "itemCondition", item.itemCondition.name),
            "region" to meta.itemFieldDoc(itemId, "region", item.region.take(2000)),
            "effect" to meta.itemFieldDoc(itemId, "effect", item.effect.take(2000)),
            "load" to meta.itemFieldDoc(itemId, "load", item.load.coerceAtLeast(0)),
            "backpackCapacity" to meta.itemFieldDoc(itemId, "backpackCapacity", item.backpackCapacity.coerceAtLeast(0)),
            "agilityLimit" to meta.itemFieldDoc(itemId, "agilityLimit", item.agilityLimit?.coerceAtLeast(0)),
            "quality" to meta.itemFieldDoc(itemId, "quality", item.quality.name),
            "pg" to meta.itemFieldDoc(itemId, "pg", item.pg.coerceAtLeast(0)),
            "pl" to meta.itemFieldDoc(itemId, "pl", item.pl.coerceAtLeast(0)),
            "category" to meta.itemFieldDoc(itemId, "category", item.category.take(2000)),
            "linkedAshId" to meta.itemFieldDoc(itemId, "linkedAshId", item.linkedAshId.take(2000)),
            "ashPurity" to meta.itemFieldDoc(itemId, "ashPurity", item.ashPurity.name),
            "enhancements" to meta.itemFieldDoc(itemId, "enhancements", enhancementsMap),
            "mechanicalEffects" to meta.itemFieldDoc(
                itemId,
                "mechanicalEffects",
                (plain["mechanicalEffects"] as? List<*> ?: emptyList<Any?>()).take(100),
            ),
            "meta" to meta.itemFieldDoc(itemId, "meta", metaMap),
        ),
    )
}

private fun buildInventoryMetaMap(item: InventoryItem, plain: Map<String, Any?>): Map<String, Any?> = linkedMapOf(
    "id" to item.id,
    "catalogEntryId" to item.catalogEntryId,
    "catalogVersion" to item.catalogVersion,
    "baseId" to item.baseId,
    "materialId" to item.materialId,
    "secondaryMaterialId" to item.secondaryMaterialId,
    "modificationIds" to plain["modificationIds"],
    "gemIds" to plain["gemIds"],
    "technologyIds" to plain["technologyIds"],
    "gemSlots" to item.gemSlots,
    "technologySlots" to item.technologySlots,
    "acquisitionSource" to item.acquisitionSource.name,
    "heritageCost" to item.heritageCost,
    "purchasePrice" to item.purchasePrice,
    "acquiredAt" to item.acquiredAt,
    "canonical" to item.canonical,
    "targetRegions" to plain["targetRegions"],
    "wieldedHands" to plain["wieldedHands"],
    "handsRequiredOverride" to item.handsRequiredOverride,
    "range" to item.range,
    "dataVersion" to item.dataVersion,
)

private fun encodeCanonicalItems(
    payload: String,
    meta: WireEncodeMeta,
    items: MutableMap<String, SparkItemBundle>,
) {
    if (payload.isBlank()) return
    SparkWireCodec.converters.stringToCanonicalItems(payload).forEach { state ->
        val itemId = encodeWireElementId("istate", state.id.value)
        val encoded = JsonParser.parseString(
            SparkWireCodec.canonicalJson.encodeToString(ItemState.serializer(), state),
        ).asJsonObject
        items[itemId] = SparkItemBundle(
            document = meta.itemDoc(itemId, "ITEM_STATE"),
            fields = linkedMapOf(
                "definition" to meta.itemFieldDoc(itemId, "definition", SparkWireCodec.plain(encoded.get("definition"))),
                "scope" to meta.itemFieldDoc(itemId, "scope", SparkWireCodec.plain(encoded.get("scope"))),
                "material" to meta.itemFieldDoc(itemId, "material", SparkWireCodec.plain(encoded.get("material"))),
                "installations" to meta.itemFieldDoc(
                    itemId,
                    "installations",
                    (SparkWireCodec.plain(encoded.get("installations")) as? List<*> ?: emptyList<Any?>()).take(50),
                ),
                "stack" to meta.itemFieldDoc(itemId, "stack", SparkWireCodec.plain(encoded.get("stack")) ?: 0),
                "consumable" to meta.itemFieldDoc(itemId, "consumable", SparkWireCodec.plain(encoded.get("consumable"))),
                "ammo" to meta.itemFieldDoc(itemId, "ammo", SparkWireCodec.plain(encoded.get("ammo"))),
                "reload" to meta.itemFieldDoc(itemId, "reload", SparkWireCodec.plain(encoded.get("reload"))),
                "container" to meta.itemFieldDoc(itemId, "container", SparkWireCodec.plain(encoded.get("container"))),
            ),
        )
    }
}

private val ABILITY_EXTRACTED_KEYS = setOf(
    "name", "cost", "execution", "range", "duration", "effect",
    "favorite", "available", "mechanicalEffect",
)

private fun encodeCanonicalAbilities(
    payload: String,
    meta: WireEncodeMeta,
    items: MutableMap<String, SparkItemBundle>,
) {
    if (payload.isBlank()) return
    SparkWireCodec.converters.stringToCanonicalAbilities(payload).forEach { ability ->
        val itemId = encodeWireElementId("abil", ability.id)
        val rawMap = SparkWireCodec.objectMap(
            JsonParser.parseString(SparkWireCodec.canonicalJson.encodeToString(Ability.serializer(), ability)).asJsonObject,
        )
        val metaMap = rawMap.filterKeys { it !in ABILITY_EXTRACTED_KEYS }.toMutableMap()
        metaMap["id"] = ability.id
        metaMap["mechanicalEffect"] = rawMap["mechanicalEffect"]
        items[itemId] = SparkItemBundle(
            document = meta.itemDoc(itemId, "ABILITY"),
            fields = linkedMapOf(
                "name" to meta.itemFieldDoc(itemId, "name", ability.name.take(2000)),
                "cost" to meta.itemFieldDoc(itemId, "cost", rawMap["cost"] ?: ""),
                "costType" to meta.itemFieldDoc(itemId, "costType", ability.cost::class.simpleName.orEmpty().take(2000)),
                "costValue" to meta.itemFieldDoc(itemId, "costValue", ability.cost.amount.coerceAtLeast(0)),
                "action" to meta.itemFieldDoc(itemId, "action", rawMap["execution"] ?: ""),
                "range" to meta.itemFieldDoc(itemId, "range", rawMap["range"] ?: ""),
                "duration" to meta.itemFieldDoc(itemId, "duration", rawMap["duration"]),
                "effect" to meta.itemFieldDoc(itemId, "effect", ability.effect.take(2000)),
                "active" to meta.itemFieldDoc(itemId, "active", false),
                "favorite" to meta.itemFieldDoc(itemId, "favorite", ability.favorite),
                "available" to meta.itemFieldDoc(itemId, "available", ability.available),
                "modifiers" to meta.itemFieldDoc(itemId, "modifiers", rawMap["mechanicalEffect"]),
                "linkedItemId" to meta.itemFieldDoc(itemId, "linkedItemId", ability.ashData?.linkedItemId?.value.orEmpty().take(2000)),
                "meta" to meta.itemFieldDoc(itemId, "meta", metaMap),
            ),
        )
    }
}

private val POWER_EXTRACTED_KEYS = setOf(
    "name", "cost", "costType", "costValue", "action", "range", "duration",
    "effect", "active", "favorite", "available", "modifiers", "linkedItemId",
)

private fun encodePowers(
    powers: List<Power>,
    meta: WireEncodeMeta,
    items: MutableMap<String, SparkItemBundle>,
) {
    powers.forEach { power ->
        val itemId = encodeWireElementId("pow", power.id)
        val plain = SparkWireCodec.toPlainMap(power)
        val metaMap = plain.filterKeys { it !in POWER_EXTRACTED_KEYS }
        items[itemId] = SparkItemBundle(
            document = meta.itemDoc(itemId, "POWER"),
            fields = linkedMapOf(
                "name" to meta.itemFieldDoc(itemId, "name", power.name.take(2000)),
                "cost" to meta.itemFieldDoc(itemId, "cost", power.cost.take(2000)),
                "costType" to meta.itemFieldDoc(itemId, "costType", power.costType.name),
                "costValue" to meta.itemFieldDoc(itemId, "costValue", power.costValue.coerceAtLeast(0)),
                "action" to meta.itemFieldDoc(itemId, "action", power.action.take(2000)),
                "range" to meta.itemFieldDoc(itemId, "range", power.range.take(2000)),
                "duration" to meta.itemFieldDoc(itemId, "duration", power.duration.take(2000)),
                "effect" to meta.itemFieldDoc(itemId, "effect", power.effect.take(2000)),
                "active" to meta.itemFieldDoc(itemId, "active", power.active),
                "favorite" to meta.itemFieldDoc(itemId, "favorite", power.favorite),
                "available" to meta.itemFieldDoc(itemId, "available", power.available),
                "modifiers" to meta.itemFieldDoc(itemId, "modifiers", (plain["modifiers"] as? List<*>)?.take(100)),
                "linkedItemId" to meta.itemFieldDoc(itemId, "linkedItemId", power.linkedItemId.take(2000)),
                "meta" to meta.itemFieldDoc(itemId, "meta", metaMap),
            ),
        )
    }
}

private val MYSTIC_EXTRACTED_KEYS = setOf(
    "name", "cost", "costType", "costValue", "action", "range", "duration",
    "effect", "favorite", "available", "linkedInventoryItemId",
)

private fun encodeMysticAbilities(
    mysticAbilities: List<MysticAbility>,
    meta: WireEncodeMeta,
    items: MutableMap<String, SparkItemBundle>,
) {
    mysticAbilities.forEach { mystic ->
        val itemId = encodeWireElementId("mys", mystic.id)
        val plain = SparkWireCodec.toPlainMap(mystic)
        val metaMap = plain.filterKeys { it !in MYSTIC_EXTRACTED_KEYS }
        items[itemId] = SparkItemBundle(
            document = meta.itemDoc(itemId, "MYSTIC"),
            fields = linkedMapOf(
                "name" to meta.itemFieldDoc(itemId, "name", mystic.name.take(2000)),
                "cost" to meta.itemFieldDoc(itemId, "cost", mystic.cost.take(2000)),
                "costType" to meta.itemFieldDoc(itemId, "costType", mystic.costType.name),
                "costValue" to meta.itemFieldDoc(itemId, "costValue", mystic.costValue.coerceAtLeast(0)),
                "action" to meta.itemFieldDoc(itemId, "action", mystic.action.take(2000)),
                "range" to meta.itemFieldDoc(itemId, "range", mystic.range.take(2000)),
                "duration" to meta.itemFieldDoc(itemId, "duration", mystic.duration.take(2000)),
                "effect" to meta.itemFieldDoc(itemId, "effect", mystic.effect.take(2000)),
                "active" to meta.itemFieldDoc(itemId, "active", false),
                "favorite" to meta.itemFieldDoc(itemId, "favorite", mystic.favorite),
                "available" to meta.itemFieldDoc(itemId, "available", mystic.available),
                "modifiers" to meta.itemFieldDoc(itemId, "modifiers", emptyList<Any?>()),
                "linkedItemId" to meta.itemFieldDoc(itemId, "linkedItemId", mystic.linkedInventoryItemId.take(2000)),
                "meta" to meta.itemFieldDoc(itemId, "meta", metaMap),
            ),
        )
    }
}

private fun encodeConditions(
    normalized: CharacterRecord,
    meta: WireEncodeMeta,
    items: MutableMap<String, SparkItemBundle>,
) {
    val conditionSummaryById = normalized.conditions.associate { it.id to it.summary }
    val canonicalConditionIds = linkedSetOf<String>()
    if (normalized.canonicalConditionsPayload.isNotBlank()) {
        SparkWireCodec.converters.stringToCanonicalConditions(normalized.canonicalConditionsPayload).forEach { cond ->
            canonicalConditionIds += cond.instanceId.value
            val itemId = encodeWireElementId("cond", cond.instanceId.value)
            val fullMap = SparkWireCodec.objectMap(
                JsonParser.parseString(
                    SparkWireCodec.canonicalJson.encodeToString(ConditionInstance.serializer(), cond),
                ).asJsonObject,
            )
            val customSummary = conditionSummaryById[cond.instanceId.value].orEmpty().take(20000)
            items[itemId] = SparkItemBundle(
                document = meta.itemDoc(itemId, "CONDITION"),
                fields = linkedMapOf(
                    "name" to meta.itemFieldDoc(itemId, "name", cond.name),
                    "intensity" to meta.itemFieldDoc(itemId, "intensity", cond.intensity ?: 0),
                    "duration" to meta.itemFieldDoc(
                        itemId,
                        "duration",
                        fullMap["payload"]?.let { SparkWireCodec.asMap(it)["duration"] },
                    ),
                    "summary" to meta.itemFieldDoc(itemId, "summary", customSummary),
                    "origin" to meta.itemFieldDoc(itemId, "origin", fullMap["source"]),
                    "payload" to meta.itemFieldDoc(itemId, "payload", fullMap),
                ),
            )
        }
    }
    encodeLegacyConditions(normalized.conditions, canonicalConditionIds, meta, items)
}

private fun encodeLegacyConditions(
    conditions: List<ConditionEffect>,
    canonicalConditionIds: Set<String>,
    meta: WireEncodeMeta,
    items: MutableMap<String, SparkItemBundle>,
) {
    conditions.forEach { cond ->
        if (cond.id in canonicalConditionIds) return@forEach
        val itemId = encodeWireElementId("lcond", cond.id)
        items[itemId] = SparkItemBundle(
            document = meta.itemDoc(itemId, "LEGACY_CONDITION"),
            fields = linkedMapOf(
                "name" to meta.itemFieldDoc(itemId, "name", cond.name.take(20000)),
                "intensity" to meta.itemFieldDoc(itemId, "intensity", cond.intensity.take(200)),
                "duration" to meta.itemFieldDoc(itemId, "duration", cond.duration.take(20000)),
                "summary" to meta.itemFieldDoc(itemId, "summary", cond.summary.take(20000)),
                "origin" to meta.itemFieldDoc(itemId, "origin", cond.origin.take(20000)),
                "payload" to meta.itemFieldDoc(itemId, "payload", linkedMapOf("id" to cond.id)),
            ),
        )
    }
}

private fun encodePersonalNotes(
    notes: List<PersonalNote>,
    meta: WireEncodeMeta,
    items: MutableMap<String, SparkItemBundle>,
) {
    notes.forEach { note ->
        val itemId = encodeWireElementId("note", note.id)
        items[itemId] = SparkItemBundle(
            document = meta.itemDoc(itemId, "NOTE"),
            fields = linkedMapOf(
                "title" to meta.itemFieldDoc(itemId, "title", note.title.take(200)),
                "text" to meta.itemFieldDoc(itemId, "text", note.text.take(20000)),
            ),
        )
    }
}

private fun encodeAttributes(
    attributes: List<AttributeValue>,
    meta: WireEncodeMeta,
    items: MutableMap<String, SparkItemBundle>,
) {
    attributes.forEach { attr ->
        val acronym = attr.acronym.ifBlank { attr.name }.take(16)
        val itemId = encodeWireElementId("attr", acronym)
        val itemFields = linkedMapOf<String, Map<String, Any?>>()
        itemFields["name"] = meta.itemFieldDoc(itemId, "name", attr.name.take(64))
        itemFields["acronym"] = meta.itemFieldDoc(itemId, "acronym", attr.acronym.take(16))
        itemFields["value"] = meta.itemFieldDoc(itemId, "value", attr.value)
        itemFields["modifier"] = meta.itemFieldDoc(itemId, "modifier", attr.modifier)
        attr.skills.forEach { skill ->
            val slug = encodeSkillSlug(skill.name)
            val nameKey = "skill_${slug}_name"
            val valueKey = "skill_${slug}_value"
            val modKey = "skill_${slug}_modifier"
            itemFields[nameKey] = meta.itemFieldDoc(itemId, nameKey, skill.name.take(64))
            itemFields[valueKey] = meta.itemFieldDoc(itemId, valueKey, skill.value)
            itemFields[modKey] = meta.itemFieldDoc(itemId, modKey, skill.modifier)
        }
        items[itemId] = SparkItemBundle(
            document = meta.itemDoc(itemId, "ATTRIBUTE"),
            fields = itemFields,
        )
    }
}
