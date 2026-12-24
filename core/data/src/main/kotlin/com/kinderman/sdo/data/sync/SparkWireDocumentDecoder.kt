package com.kinderman.sdo.data.sync

import com.kinderman.sdo.data.local.CharacterRecord
import com.kinderman.sdo.data.local.CharacterPayloadCodec
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AttributeValue
import com.kinderman.sdo.domain.model.ConditionEffect
import com.kinderman.sdo.domain.model.ConditionInstance
import com.kinderman.sdo.domain.model.DivineSheetPayloads
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ItemState
import com.kinderman.sdo.domain.model.MysticAbility
import com.kinderman.sdo.domain.model.PersonalNote
import com.kinderman.sdo.domain.model.sortPersonalNotes
import com.kinderman.sdo.domain.model.Power
import com.kinderman.sdo.domain.model.ResourceValue
import com.kinderman.sdo.domain.model.SkillValue
import com.kinderman.sdo.domain.model.decodeWireElementId
import com.kinderman.sdo.domain.model.defaultAttributes
import com.kinderman.sdo.domain.model.encodeWireElementId
import com.kinderman.sdo.domain.model.normalizeCampaignId
import com.kinderman.sdo.domain.model.toLegacyEffect

private val KNOWN_ITEM_KINDS = setOf(
    "INVENTORY",
    "ITEM_STATE",
    "ABILITY",
    "POWER",
    "MYSTIC",
    "CONDITION",
    "LEGACY_CONDITION",
    "NOTE",
    "ATTRIBUTE",
)

private val INVENTORY_COPY_KEYS = listOf(
    "name", "state", "quantity", "durabilityCurrent", "durabilityMax",
    "itemCondition", "region", "effect", "load", "backpackCapacity",
    "quality", "pg", "pl", "category", "linkedAshId", "ashPurity", "mechanicalEffects",
)

private val POWER_COPY_KEYS = listOf(
    "name", "cost", "costType", "costValue", "action", "range", "duration",
    "effect", "active", "favorite", "available", "modifiers", "linkedItemId",
)

private val MYSTIC_COPY_KEYS = listOf(
    "name", "cost", "costType", "costValue", "action", "range", "duration",
    "effect", "favorite", "available",
)

private val ABILITY_COPY_KEYS = listOf(
    "name", "cost", "range", "effect", "favorite", "available",
)

private class DecodedSheetItems {
    val inventory = mutableListOf<InventoryItem>()
    val itemStates = mutableListOf<ItemState>()
    val abilities = mutableListOf<Ability>()
    val powers = mutableListOf<Power>()
    val mysticAbilities = mutableListOf<MysticAbility>()
    val conditionInstances = mutableListOf<ConditionInstance>()
    val condSummaries = linkedMapOf<String, String>()
    val condFallbackSummaries = linkedMapOf<String, String>()
    val legacyConditions = mutableListOf<ConditionEffect>()
    val notes = mutableListOf<PersonalNote>()
    val attributes = mutableListOf<AttributeValue>()
}

internal fun decodeSparkDocuments(docs: SparkSheetDocuments): CharacterRecord {
    val resolvedPhotoUri = resolvePhotoUri(docs)
    val decoded = decodeActiveItems(docs)
    val base = buildCoreCharacterRecord(docs, decoded, resolvedPhotoUri)
    return applyContentRecordFields(base, docs.fields, decoded)
}

private fun resolvePhotoUri(docs: SparkSheetDocuments): String {
    if (docs.localPhotoUri.isNotBlank()) return docs.localPhotoUri
    val avatarFromMedia = docs.mediaAvatar?.let { media ->
        val dataUri = media["dataUri"] as? String
        if (!dataUri.isNullOrBlank()) {
            dataUri
        } else {
            val base64 = media["bytesBase64"] as? String
            val mime = media["mimeType"] as? String ?: "image/jpeg"
            if (!base64.isNullOrBlank()) "data:$mime;base64,$base64" else null
        }
    }
    return avatarFromMedia ?: (docs.fields["avatarPreset"]?.get("value") as? String ?: "")
}

private fun decodeActiveItems(docs: SparkSheetDocuments): DecodedSheetItems {
    val acc = DecodedSheetItems()
    docs.items
        .filterValues { (it.document["deleted"] as? Boolean) != true }
        .forEach { (itemId, bundle) ->
            decodeItemBundle(itemId, bundle, docs.items, acc)
        }
    return acc
}

private fun resolveBundleKind(itemId: String, bundle: SparkItemBundle): String {
    val explicit = bundle.document["kind"] as? String
    return if (explicit in KNOWN_ITEM_KINDS) explicit.orEmpty() else expectedItemKindFromId(itemId)
}

private fun decodeItemBundle(
    itemId: String,
    bundle: SparkItemBundle,
    allItems: Map<String, SparkItemBundle>,
    acc: DecodedSheetItems,
) {
    when (resolveBundleKind(itemId, bundle)) {
        "INVENTORY" -> acc.inventory += decodeInventoryItem(itemId, bundle)
        "ITEM_STATE" -> acc.itemStates += decodeItemState(itemId, bundle)
        "ABILITY" -> acc.abilities += decodeAbility(itemId, bundle)
        "POWER" -> acc.powers += decodePower(itemId, bundle)
        "MYSTIC" -> acc.mysticAbilities += decodeMysticAbility(itemId, bundle)
        "CONDITION" -> decodeConditionInstance(bundle, acc)
        "LEGACY_CONDITION" -> decodeLegacyCondition(itemId, bundle, allItems, acc)
        "NOTE" -> acc.notes += decodeNote(itemId, bundle)
        "ATTRIBUTE" -> acc.attributes += decodeAttribute(itemId, bundle)
    }
}

private fun bundleProp(bundle: SparkItemBundle, key: String): Any? = bundle.fields[key]?.get("value")

private fun copyPresentFields(
    bundle: SparkItemBundle,
    target: MutableMap<String, Any?>,
    keys: List<String>,
) {
    keys.forEach { key ->
        bundleProp(bundle, key)?.let { target[key] = it }
    }
}

private fun decodeInventoryItem(itemId: String, bundle: SparkItemBundle): InventoryItem {
    val merged = LinkedHashMap<String, Any?>()
    merged.putAll(SparkWireCodec.asMap(bundleProp(bundle, "meta")))
    merged.putAll(SparkWireCodec.asMap(bundleProp(bundle, "enhancements")))
    merged["id"] = merged["id"] ?: decodeWireElementId("inv", itemId)
    copyPresentFields(bundle, merged, INVENTORY_COPY_KEYS)
    if (bundle.fields.containsKey("agilityLimit")) {
        merged["agilityLimit"] = bundleProp(bundle, "agilityLimit")
    }
    return SparkWireCodec.fromPlainMap(merged, InventoryItem::class.java)
}

internal fun decodeItemState(itemId: String, bundle: SparkItemBundle): ItemState {
    val merged = linkedMapOf<String, Any?>(
        "id" to decodeWireElementId("istate", itemId),
        "definition" to bundleProp(bundle, "definition"),
        "scope" to bundleProp(bundle, "scope"),
        "material" to bundleProp(bundle, "material"),
        "installations" to (bundleProp(bundle, "installations") ?: emptyList<Any?>()),
        "stack" to (bundleProp(bundle, "stack") ?: mapOf("quantity" to 1)),
        "consumable" to bundleProp(bundle, "consumable"),
        "ammo" to bundleProp(bundle, "ammo"),
        "reload" to bundleProp(bundle, "reload"),
        "container" to bundleProp(bundle, "container"),
    )
    return SparkWireCodec.canonicalJson.decodeFromString(
        ItemState.serializer(),
        SparkWireCodec.plainGson.toJson(SparkWireCodec.normalizeItemStateIds(merged)),
    )
}

private fun decodeAbility(itemId: String, bundle: SparkItemBundle): Ability {
    val merged = LinkedHashMap<String, Any?>()
    merged.putAll(SparkWireCodec.asMap(bundleProp(bundle, "meta")))
    merged["id"] = merged["id"] ?: decodeWireElementId("abil", itemId)
    copyPresentFields(bundle, merged, ABILITY_COPY_KEYS)
    bundleProp(bundle, "action")?.let { merged["execution"] = it }
    if (bundle.fields.containsKey("modifiers")) merged["mechanicalEffect"] = bundleProp(bundle, "modifiers")
    if (bundle.fields.containsKey("duration")) {
        merged["duration"] = bundleProp(bundle, "duration")
    }
    return SparkWireCodec.canonicalJson.decodeFromString(
        Ability.serializer(),
        SparkWireCodec.plainGson.toJson(merged),
    )
}

private fun decodePower(itemId: String, bundle: SparkItemBundle): Power {
    val merged = LinkedHashMap<String, Any?>()
    merged.putAll(SparkWireCodec.asMap(bundleProp(bundle, "meta")))
    merged["id"] = merged["id"] ?: decodeWireElementId("pow", itemId)
    copyPresentFields(bundle, merged, POWER_COPY_KEYS)
    return SparkWireCodec.fromPlainMap(merged, Power::class.java)
}

private fun decodeMysticAbility(itemId: String, bundle: SparkItemBundle): MysticAbility {
    val merged = LinkedHashMap<String, Any?>()
    merged.putAll(SparkWireCodec.asMap(bundleProp(bundle, "meta")))
    merged["id"] = merged["id"] ?: decodeWireElementId("mys", itemId)
    copyPresentFields(bundle, merged, MYSTIC_COPY_KEYS)
    bundleProp(bundle, "linkedItemId")?.let { merged["linkedInventoryItemId"] = it }
    return SparkWireCodec.fromPlainMap(merged, MysticAbility::class.java)
}

private fun decodeConditionInstance(bundle: SparkItemBundle, acc: DecodedSheetItems) {
    val payloadMap = SparkWireCodec.asMap(bundleProp(bundle, "payload"))
    val decodedInst = SparkWireCodec.canonicalJson.decodeFromString(
        ConditionInstance.serializer(),
        SparkWireCodec.plainGson.toJson(payloadMap),
    )
    acc.conditionInstances += decodedInst
    val summaryDoc = bundle.fields["summary"]
    val rawSummary = summaryDoc?.get("value") as? String
    val summaryRev = SparkWireCodec.asLong(summaryDoc?.get("revision")) ?: 0L
    val isMigratedMirror = summaryRev <= 1L &&
        rawSummary == decodedInst.name &&
        bundle.fields.containsKey("origin")
    if (rawSummary != null && !isMigratedMirror) {
        acc.condSummaries[decodedInst.instanceId.value] = rawSummary
    }
}

private fun decodeLegacyCondition(
    itemId: String,
    bundle: SparkItemBundle,
    allItems: Map<String, SparkItemBundle>,
    acc: DecodedSheetItems,
) {
    val payloadMap = SparkWireCodec.asMap(bundleProp(bundle, "payload"))
    val rawId = payloadMap["id"] as? String ?: decodeWireElementId("lcond", itemId)
    val canonicalDoc = allItems[encodeWireElementId("cond", rawId)]?.document
    if (canonicalDoc != null) {
        if ((canonicalDoc["deleted"] as? Boolean) != true) {
            val legacySummary = bundleProp(bundle, "summary") as? String ?: ""
            if (legacySummary.isNotBlank()) {
                acc.condFallbackSummaries[rawId] = legacySummary
            }
        }
        return
    }
    acc.legacyConditions += ConditionEffect(
        id = rawId,
        name = bundleProp(bundle, "name") as? String ?: "",
        intensity = bundleProp(bundle, "intensity") as? String ?: "",
        duration = bundleProp(bundle, "duration") as? String ?: "",
        origin = bundleProp(bundle, "origin") as? String ?: "",
        summary = bundleProp(bundle, "summary") as? String ?: "",
    )
}

private fun decodeNote(itemId: String, bundle: SparkItemBundle): PersonalNote = PersonalNote(
    id = decodeWireElementId("note", itemId),
    title = bundleProp(bundle, "title") as? String ?: "",
    text = bundleProp(bundle, "text") as? String ?: "",
)

private fun decodeAttribute(itemId: String, bundle: SparkItemBundle): AttributeValue {
    val acronym = bundleProp(bundle, "acronym") as? String ?: decodeWireElementId("attr", itemId)
    val slugs = bundle.fields.keys
        .filter { it.startsWith("skill_") && it.contains('_') }
        .map { it.removePrefix("skill_").substringBeforeLast('_') }
        .distinct()
    val decodedSkills = slugs.map { slug ->
        SkillValue(
            name = bundleProp(bundle, "skill_${slug}_name") as? String ?: slug,
            value = SparkWireCodec.asInt(bundleProp(bundle, "skill_${slug}_value")) ?: 0,
            modifier = SparkWireCodec.asInt(bundleProp(bundle, "skill_${slug}_modifier")) ?: 0,
        )
    }
    return AttributeValue(
        name = bundleProp(bundle, "name") as? String ?: "",
        acronym = acronym,
        value = SparkWireCodec.asInt(bundleProp(bundle, "value")) ?: 0,
        modifier = SparkWireCodec.asInt(bundleProp(bundle, "modifier")) ?: 0,
        skills = SparkWireCodec.orderSkillsDeterministically(acronym, decodedSkills),
    )
}

private fun resolveConditions(decoded: DecodedSheetItems): List<ConditionEffect> {
    if (decoded.conditionInstances.isEmpty()) return decoded.legacyConditions
    val withSummaries = decoded.conditionInstances.map { inst ->
        val resolvedSummary = decoded.condSummaries[inst.instanceId.value]
            ?: decoded.condFallbackSummaries[inst.instanceId.value].orEmpty()
        inst.toLegacyEffect().copy(summary = resolvedSummary)
    }
    val hasContent = withSummaries.any { it.summary.isNotBlank() } || decoded.legacyConditions.isNotEmpty()
    return if (hasContent) withSummaries + decoded.legacyConditions else emptyList()
}

private fun fieldVal(fields: Map<String, Map<String, Any?>>, key: String): Any? = fields[key]?.get("value")
private fun fieldStr(fields: Map<String, Map<String, Any?>>, key: String, default: String = ""): String =
    fieldVal(fields, key) as? String ?: default
private fun fieldInt(fields: Map<String, Map<String, Any?>>, key: String, default: Int = 0): Int =
    SparkWireCodec.asInt(fieldVal(fields, key)) ?: default
private fun rootStr(root: Map<String, Any?>, key: String, default: String = ""): String =
    root[key] as? String ?: default
private fun rootInt(root: Map<String, Any?>, key: String): Int =
    SparkWireCodec.asInt(root[key]) ?: 0
private fun rootLong(root: Map<String, Any?>, key: String): Long =
    SparkWireCodec.asLong(root[key]) ?: 0L

private fun buildCoreCharacterRecord(
    docs: SparkSheetDocuments,
    decoded: DecodedSheetItems,
    resolvedPhotoUri: String,
): CharacterRecord {
    val root = docs.root
    val fields = docs.fields
    val lockType = rootStr(root, "lockType", "NONE")
    val rootRev = rootLong(root, "revision")
    val orderedAttributes = SparkWireCodec.orderAttributesDeterministically(decoded.attributes)
    return CharacterRecord(
        id = rootStr(root, "id"),
        ownerId = rootStr(root, "ownerId"),
        campaignId = normalizeCampaignId(rootStr(root, "campaignId")),
        name = fieldStr(fields, "name", "Novo personagem"),
        race = fieldStr(fields, "race"),
        subRace = fieldStr(fields, "subRace"),
        raceAttribute = fieldStr(fields, "raceAttribute"),
        occupation = fieldStr(fields, "occupation"),
        age = fieldStr(fields, "age"),
        level = fieldInt(fields, "level", 1),
        creationStatus = fieldStr(fields, "creationStatus", "COMPLETED"),
        creationStep = fieldInt(fields, "creationStep", 1),
        creationCompletedAt = SparkWireCodec.asLong(fieldVal(fields, "creationCompletedAt")),
        creationRulesVersion = fieldInt(fields, "creationRulesVersion", 1),
        itemSchemaVersion = rootInt(root, "itemSchemaVersion"),
        canonicalSchemaVersion = rootInt(root, "canonicalSchemaVersion"),
        money = fieldInt(fields, "money"),
        life = SparkWireCodec.decodeResource(fieldVal(fields, "life")),
        sanity = SparkWireCodec.decodeResource(fieldVal(fields, "sanity")),
        arcane = SparkWireCodec.decodeResource(fieldVal(fields, "arcane")),
        energy = SparkWireCodec.decodeResource(fieldVal(fields, "energy")),
        destiny = SparkWireCodec.decodeResource(fieldVal(fields, "destiny"), ResourceValue(5, 5)),
        exhaustion = SparkWireCodec.decodeResource(fieldVal(fields, "exhaustion"), ResourceValue(0, 10)),
        corruption = SparkWireCodec.decodeResource(fieldVal(fields, "corruption"), ResourceValue(0, 100)),
        attributes = orderedAttributes.ifEmpty { defaultAttributes() },
        updatedAt = rootLong(root, "updatedAt"),
        lastEditedBy = rootStr(root, "updatedBy"),
        fieldUpdatedAt = if (rootRev > 0L) mapOf("@protocol" to 2L, "@revision" to rootRev) else emptyMap(),
        dirty = false,
        lastSyncedAt = 0L,
        height = fieldStr(fields, "height"),
        sex = fieldStr(fields, "sex"),
        size = fieldStr(fields, "size"),
        photoUri = resolvedPhotoUri,
        isLocked = root["isLocked"] as? Boolean ?: (lockType != "NONE"),
        lockType = lockType,
        lockedBy = rootStr(root, "lockedBy"),
        lockedAt = SparkWireCodec.asLong(root["lockedAt"]),
        deleted = root["deleted"] as? Boolean ?: false,
        appliedDeliveryIds = SparkWireCodec.decodeStringList(root["appliedDeliveryIds"]),
    )
}

private fun applyContentRecordFields(
    base: CharacterRecord,
    fields: Map<String, Map<String, Any?>>,
    decoded: DecodedSheetItems,
): CharacterRecord = base.copy(
    migrationReviewPayload = fieldStr(fields, "migrationReviewPayload"),
    unrecognizedFieldsJson = fieldStr(fields, "unrecognizedFieldsPayload"),
    achievementsPayload = fieldStr(fields, "achievementsPayload"),
    canonicalAbilitiesPayload = if (decoded.abilities.isEmpty()) {
        ""
    } else {
        SparkWireCodec.converters.canonicalAbilitiesToString(decoded.abilities)
    },
    canonicalBodyPayload = fieldStr(fields, "canonicalBodyPayload"),
    canonicalConditionsPayload = if (decoded.conditionInstances.isEmpty()) {
        ""
    } else {
        SparkWireCodec.converters.canonicalConditionsToString(decoded.conditionInstances)
    },
    activeModifiersPayload = fieldStr(fields, "activeModifiersPayload"),
    canonicalItemsPayload = if (decoded.itemStates.isEmpty()) {
        ""
    } else {
        SparkWireCodec.converters.canonicalItemsToString(decoded.itemStates)
    },
    scopedItemCatalogPayload = fieldStr(fields, "scopedItemCatalogPayload"),
    canonicalProgressionPayload = fieldStr(fields, "canonicalProgressionPayload"),
    progressionLifeBonus = fieldInt(fields, "progressionLifeBonus"),
    progressionSanityBonus = fieldInt(fields, "progressionSanityBonus"),
    progressionArcaneBonus = fieldInt(fields, "progressionArcaneBonus"),
    progressionEnergyBonus = fieldInt(fields, "progressionEnergyBonus"),
    progressionHistory = SparkWireCodec.decodeTypedList(fieldVal(fields, "progressionHistory")),
    protectionAdjustments = SparkWireCodec.decodeIntMap(fieldVal(fields, "protectionAdjustments")),
    positiveTraits = SparkWireCodec.decodeStringList(fieldVal(fields, "positiveTraits")),
    negativeTraits = SparkWireCodec.decodeStringList(fieldVal(fields, "negativeTraits")),
    pathName = fieldStr(fields, "pathName"),
    pathMotto = fieldStr(fields, "pathMotto"),
    powers = decoded.powers,
    inventory = decoded.inventory,
    itemCreationDraft = SparkWireCodec.converters.stringToItemCreationDraft(fieldStr(fields, "itemCreationDraft")),
    story = fieldStr(fields, "story"),
    transports = SparkWireCodec.converters.stringToTransports(fieldStr(fields, "transports")),
    familiars = SparkWireCodec.converters.stringToFamiliars(fieldStr(fields, "familiars")),
    divineAscensionPayload = decodeDivineAscensionPayload(fields),
    divineRuntimePayload = fieldStr(fields, "divineRuntimePayload"),
    personalNotes = sortPersonalNotes(decoded.notes),
    learnedKnowledges = SparkWireCodec.decodeTypedList(fieldVal(fields, "learnedKnowledges")),
    arcaneKnowledges = SparkWireCodec.decodeTypedList(fieldVal(fields, "arcaneKnowledges")),
    battleTechniques = SparkWireCodec.decodeTypedList(fieldVal(fields, "battleTechniques")),
    pathKeywords = SparkWireCodec.decodeStringList(fieldVal(fields, "pathKeywords")),
    pathPillars = SparkWireCodec.decodeStringList(fieldVal(fields, "pathPillars")),
    containerCapacity = fieldInt(fields, "containerCapacity"),
    agilityLimit = fieldStr(fields, "agilityLimit"),
    mysticAbilities = decoded.mysticAbilities,
    conditions = resolveConditions(decoded),
)

private fun decodeDivineAscensionPayload(fields: Map<String, Map<String, Any?>>): String {
    val legacyPayload = fieldStr(fields, "divineAscensionPayload")
    val passives = DivineSheetPayloads.decodePassives(fieldStr(fields, DivineSheetPayloads.PASSIVES_FIELD))
        ?: return legacyPayload
    val ascension = CharacterPayloadCodec.stringToDivineAscension(legacyPayload)
    return CharacterPayloadCodec.divineAscensionToString(ascension.copy(passiveCapabilities = passives))
}
