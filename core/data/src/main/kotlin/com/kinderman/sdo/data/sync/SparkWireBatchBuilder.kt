package com.kinderman.sdo.data.sync

import com.kinderman.sdo.data.local.CharacterRecord
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.domain.model.AshPurity
import com.kinderman.sdo.domain.model.DivineSheetPayloads
import com.kinderman.sdo.domain.model.ItemCondition
import com.kinderman.sdo.domain.model.ItemQuality
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp
import com.kinderman.sdo.domain.model.computeCanonicalPayloadHash
import com.kinderman.sdo.domain.model.isWithinSparkTransactionBudget

private val INVENTORY_META_PACK_KEYS = listOf(
    "name", "state", "quantity", "durabilityCurrent", "durabilityMax",
    "itemCondition", "region", "effect", "load", "backpackCapacity",
    "agilityLimit", "quality", "pg", "pl", "category", "linkedAshId",
    "ashPurity", "mechanicalEffects",
)

private val POWER_META_PACK_KEYS = listOf(
    "name", "cost", "costType", "costValue", "action", "range", "duration",
    "effect", "active", "favorite", "available", "modifiers", "linkedItemId",
)

private val MYSTIC_META_PACK_KEYS = listOf(
    "name", "cost", "costType", "costValue", "action", "range", "duration",
    "effect", "favorite", "available",
)

private val ABILITY_META_PACK_KEYS = listOf(
    "name", "cost", "range", "effect", "favorite", "available",
)

private val ROOT_IGNORED_DIFF_KEYS = setOf("revision", "lastOperationId", "updatedBy", "updatedAt")

internal data class BatchBuildActors(
    val operationIdPrefix: String,
    val actorUid: String,
    val updatedAt: Long,
    val authorizedCampaignId: String,
)

internal data class BatchBuildState(
    val existingRevisions: Map<String, Long>,
    val sheetRevision: Long,
    val skipDefaultFieldsOnCreate: Boolean,
    val tombstonedItemIds: Set<String>,
)

internal fun buildSparkOperationBatches(
    before: CharacterRecord?,
    after: CharacterRecord,
    actors: BatchBuildActors,
    state: BatchBuildState,
): List<SparkOperationBatch> {
    val afterDocs = SparkWireCodec.toSparkDocuments(
        record = after,
        revision = (state.sheetRevision + 1L).coerceAtLeast(1L),
        fieldRevisions = state.existingRevisions,
        lastOperationId = actors.operationIdPrefix,
        updatedBy = actors.actorUid,
        updatedAt = actors.updatedAt,
        authorizedCampaignId = actors.authorizedCampaignId,
    )
    val beforeDocs = before?.let {
        SparkWireCodec.toSparkDocuments(
            record = it,
            revision = state.sheetRevision.coerceAtLeast(1L),
            fieldRevisions = state.existingRevisions,
            lastOperationId = actors.operationIdPrefix,
            updatedBy = actors.actorUid,
            updatedAt = it.updatedAt,
            authorizedCampaignId = actors.authorizedCampaignId,
        )
    }

    val writes = mutableListOf<SparkTargetWrite>()
    appendRootWrite(beforeDocs, afterDocs, state.sheetRevision, writes)
    val (redundantFields, redundantItemIds) = if (beforeDocs == null && state.skipDefaultFieldsOnCreate) {
        findRedundantCreateTargets(afterDocs)
    } else {
        emptySet<String>() to emptySet()
    }
    appendFieldWrites(beforeDocs, afterDocs, state.existingRevisions, redundantFields, writes)
    appendItemWrites(beforeDocs, afterDocs, state, redundantItemIds, writes)
    appendTombstoneWrites(beforeDocs, afterDocs, state.existingRevisions, actors, writes)

    val isCreate = before == null
    return chunkWritesWithinBudget(writes).mapIndexed { index, chunk ->
        buildBatchFromChunk(index, chunk, isCreate, after.id, actors.operationIdPrefix)
    }
}

private fun appendRootWrite(
    beforeDocs: SparkSheetDocuments?,
    afterDocs: SparkSheetDocuments,
    sheetRevision: Long,
    writes: MutableList<SparkTargetWrite>,
) {
    if (beforeDocs != null && !rootChanged(beforeDocs.root, afterDocs.root)) return
    val nextRev = if (beforeDocs == null) 1L else sheetRevision + 1L
    writes += SparkTargetWrite(
        target = SparkTargetSpec(
            kind = TargetKind.SHEET,
            op = if (beforeDocs == null) TargetOp.CREATE else TargetOp.SET,
            expectedRevision = if (beforeDocs == null) 0L else sheetRevision,
            nextRevision = nextRev,
            baseValueJson = beforeDocs?.root?.let(SparkWireCodec.gson::toJson),
            valueJson = SparkWireCodec.gson.toJson(afterDocs.root),
        ),
        documentData = afterDocs.root + ("revision" to nextRev),
    )
}

/**
 * Fast creation: omit every field/item whose absence decodes to the identical domain sheet.
 * Readers rebuild those values from their defaults, so creation fits in a single transaction.
 */
private fun findRedundantCreateTargets(afterDocs: SparkSheetDocuments): Pair<Set<String>, Set<String>> {
    val redundantFields = mutableSetOf<String>()
    val redundantItemIds = mutableSetOf<String>()
    val fullDomain = SparkWireCodec.fromSparkDocuments(afterDocs).toDomain()
    afterDocs.fields.keys.forEach { key ->
        if (SparkWireCodec.fromSparkDocuments(afterDocs.copy(fields = afterDocs.fields - key)).toDomain() == fullDomain) {
            redundantFields += key
        }
    }
    val trimmed = afterDocs.copy(fields = afterDocs.fields - redundantFields)
    val attributeIds = afterDocs.items.filter { (id, bundle) ->
        bundle.document["kind"] == "ATTRIBUTE" || id.startsWith("attr_")
    }.keys
    if (attributeIds.isNotEmpty() &&
        SparkWireCodec.fromSparkDocuments(trimmed.copy(items = trimmed.items - attributeIds)).toDomain() == fullDomain
    ) {
        redundantItemIds += attributeIds
    }
    return redundantFields to redundantItemIds
}

private fun appendFieldWrites(
    beforeDocs: SparkSheetDocuments?,
    afterDocs: SparkSheetDocuments,
    existingRevisions: Map<String, Long>,
    redundantFields: Set<String>,
    writes: MutableList<SparkTargetWrite>,
) {
    afterDocs.fields.forEach { (fieldKey, doc) ->
        if (fieldKey !in redundantFields) {
            buildSingleFieldWrite(beforeDocs, fieldKey, doc, existingRevisions)?.let(writes::add)
        }
    }
}

private fun buildSingleFieldWrite(
    beforeDocs: SparkSheetDocuments?,
    fieldKey: String,
    doc: Map<String, Any?>,
    existingRevisions: Map<String, Long>,
): SparkTargetWrite? {
    val oldValue = beforeDocs?.fields?.get(fieldKey)?.get("value")
    val newValue = doc["value"]
    val expectedRev = if (beforeDocs == null) {
        0L
    } else {
        existingRevisions["field:$fieldKey"] ?: existingRevisions[fieldKey] ?: 0L
    }
    // Copy embedded passives out before a profile update can remove their legacy representation.
    val createsPassivesField = fieldKey == DivineSheetPayloads.PASSIVES_FIELD && expectedRev == 0L
    val copiesLegacyPassives = createsPassivesField && newValue != "[]"
    if (beforeDocs != null && oldValue == newValue && !copiesLegacyPassives) return null
    val nextRev = expectedRev + 1L
    return SparkTargetWrite(
        target = SparkTargetSpec(
            kind = TargetKind.FIELD,
            key = fieldKey,
            op = if (beforeDocs == null || expectedRev == 0L) TargetOp.CREATE else TargetOp.SET,
            expectedRevision = expectedRev,
            nextRevision = nextRev,
            baseValueJson = if (beforeDocs == null || createsPassivesField) null else SparkWireCodec.gson.toJson(oldValue),
            valueJson = SparkWireCodec.gson.toJson(newValue),
        ),
        documentData = doc + ("revision" to nextRev),
    )
}

private fun appendItemWrites(
    beforeDocs: SparkSheetDocuments?,
    afterDocs: SparkSheetDocuments,
    state: BatchBuildState,
    redundantItemIds: Set<String>,
    writes: MutableList<SparkTargetWrite>,
) {
    afterDocs.items.forEach { (itemId, bundle) ->
        if (itemId in redundantItemIds) return@forEach
        val oldBundle = beforeDocs?.items?.get(itemId)
        val itemExpectedRev = state.existingRevisions["item:$itemId"] ?: 0L
        val changedFields = bundle.fields.filter { (fieldKey, fieldDoc) ->
            oldBundle == null || oldBundle.fields[fieldKey]?.get("value") != fieldDoc["value"]
        }
        val restore = oldBundle == null && itemId in state.tombstonedItemIds && itemExpectedRev > 0
        val needsItemCreate = !restore && (oldBundle == null || (itemExpectedRev == 0L && changedFields.isNotEmpty()))
        if (restore) {
            writes += buildItemRestoreWrite(itemId, bundle, itemExpectedRev)
        } else if (needsItemCreate) {
            writes += buildItemCreateWrite(itemId, bundle)
        }
        val fieldsToWrite = if (restore) changedFields else {
            selectItemFieldsToWrite(itemId, bundle, oldBundle, needsItemCreate, changedFields)
        }
        appendItemFieldWrites(
            context = ItemFieldWriteContext(itemId, oldBundle, needsItemCreate),
            fieldsToWrite = fieldsToWrite,
            existingRevisions = state.existingRevisions,
            writes = writes,
        )
    }
}

private data class ItemFieldWriteContext(
    val itemId: String,
    val oldBundle: SparkItemBundle?,
    val needsItemCreate: Boolean,
)

private fun buildItemCreateWrite(itemId: String, bundle: SparkItemBundle): SparkTargetWrite {
    val itemNextRev = 1L
    return SparkTargetWrite(
        target = SparkTargetSpec(
            kind = TargetKind.ITEM,
            itemId = itemId,
            op = TargetOp.CREATE,
            expectedRevision = 0L,
            nextRevision = itemNextRev,
            baseValueJson = null,
            valueJson = SparkWireCodec.gson.toJson(bundle.document),
        ),
        documentData = bundle.document + ("revision" to itemNextRev),
    )
}

private fun buildItemRestoreWrite(itemId: String, bundle: SparkItemBundle, revision: Long): SparkTargetWrite =
    SparkTargetWrite(
        target = SparkTargetSpec(
            kind = TargetKind.ITEM,
            itemId = itemId,
            op = TargetOp.RESTORE,
            expectedRevision = revision,
            nextRevision = revision + 1,
            valueJson = SparkWireCodec.gson.toJson(bundle.document),
        ),
        documentData = bundle.document + ("revision" to (revision + 1)),
    )

private fun selectItemFieldsToWrite(
    itemId: String,
    bundle: SparkItemBundle,
    oldBundle: SparkItemBundle?,
    needsItemCreate: Boolean,
    changedFields: Map<String, Map<String, Any?>>,
): Map<String, Map<String, Any?>> {
    if (oldBundle != null && needsItemCreate) {
        return selectFieldsForExistingItemCreate(bundle, changedFields)
    }
    if (itemId.startsWith("cond_")) {
        return filterConditionFields(oldBundle, changedFields)
    }
    if (oldBundle != null) return changedFields
    return selectNewItemFields(itemId, bundle, changedFields)
}

private fun selectFieldsForExistingItemCreate(
    bundle: SparkItemBundle,
    changedFields: Map<String, Map<String, Any?>>,
): Map<String, Map<String, Any?>> {
    val skillNameKeys = changedFields.keys
        .filter { it.startsWith("skill_") && (it.endsWith("_value") || it.endsWith("_modifier")) }
        .map { it.substringBeforeLast('_') + "_name" }
        .toSet()
    return bundle.fields.filterKeys { key ->
        key in changedFields || key == "name" || key == "acronym" || key in skillNameKeys
    }
}

private fun selectNewItemFields(
    itemId: String,
    bundle: SparkItemBundle,
    changedFields: Map<String, Map<String, Any?>>,
): Map<String, Map<String, Any?>> = when {
    itemId.startsWith("inv_") -> packInventoryMetaOnCreate(bundle) ?: filterNonDefaultFieldsOnCreate(itemId, changedFields)
    itemId.startsWith("pow_") -> packPowerMetaOnCreate(bundle) ?: filterNonDefaultFieldsOnCreate(itemId, changedFields)
    itemId.startsWith("mys_") -> packMysticMetaOnCreate(bundle) ?: filterNonDefaultFieldsOnCreate(itemId, changedFields)
    itemId.startsWith("abil_") -> packAbilityMetaOnCreate(bundle) ?: filterNonDefaultFieldsOnCreate(itemId, changedFields)
    else -> filterNonDefaultFieldsOnCreate(itemId, changedFields)
}

// Pack new inventory items into a single `meta` field (<= 50 map keys per Rules) so
// creating 1-2 items commits in ONE atomic Firestore transaction instead of 2-5 chained ones.
// Subsequent edits still patch individual subfields which override `meta` on decode.
private fun packInventoryMetaOnCreate(bundle: SparkItemBundle): Map<String, Map<String, Any?>>? {
    val metaDoc = bundle.fields["meta"] ?: return null
    val fullMeta = LinkedHashMap<String, Any?>()
    fullMeta.putAll(SparkWireCodec.asMap(metaDoc["value"]))
    fullMeta.putAll(SparkWireCodec.asMap(bundle.fields["enhancements"]?.get("value")))
    copyKeysIntoMeta(bundle, fullMeta, INVENTORY_META_PACK_KEYS)
    return linkedMapOf("meta" to (metaDoc + ("value" to fullMeta)))
}

private fun packPowerMetaOnCreate(bundle: SparkItemBundle): Map<String, Map<String, Any?>>? {
    val metaDoc = bundle.fields["meta"] ?: return null
    val fullMeta = LinkedHashMap<String, Any?>()
    fullMeta.putAll(SparkWireCodec.asMap(metaDoc["value"]))
    copyKeysIntoMeta(bundle, fullMeta, POWER_META_PACK_KEYS)
    return linkedMapOf("meta" to (metaDoc + ("value" to fullMeta)))
}

private fun packMysticMetaOnCreate(bundle: SparkItemBundle): Map<String, Map<String, Any?>>? {
    val metaDoc = bundle.fields["meta"] ?: return null
    val fullMeta = LinkedHashMap<String, Any?>()
    fullMeta.putAll(SparkWireCodec.asMap(metaDoc["value"]))
    copyKeysIntoMeta(bundle, fullMeta, MYSTIC_META_PACK_KEYS)
    bundle.fields["linkedItemId"]?.get("value")?.let { fullMeta["linkedInventoryItemId"] = it }
    return linkedMapOf("meta" to (metaDoc + ("value" to fullMeta)))
}

private fun packAbilityMetaOnCreate(bundle: SparkItemBundle): Map<String, Map<String, Any?>>? {
    val metaDoc = bundle.fields["meta"] ?: return null
    val fullMeta = LinkedHashMap<String, Any?>()
    fullMeta.putAll(SparkWireCodec.asMap(metaDoc["value"]))
    ABILITY_META_PACK_KEYS.forEach { key ->
        bundle.fields[key]?.get("value")?.let { fullMeta[key] = it }
    }
    bundle.fields["action"]?.get("value")?.let { fullMeta["execution"] = it }
    if (bundle.fields.containsKey("duration")) fullMeta["duration"] = bundle.fields["duration"]?.get("value")
    if (bundle.fields.containsKey("modifiers")) fullMeta["mechanicalEffect"] = bundle.fields["modifiers"]?.get("value")
    return linkedMapOf("meta" to (metaDoc + ("value" to fullMeta)))
}

private fun copyKeysIntoMeta(
    bundle: SparkItemBundle,
    fullMeta: MutableMap<String, Any?>,
    keys: List<String>,
) {
    keys.forEach { key ->
        if (bundle.fields.containsKey(key)) {
            fullMeta[key] = bundle.fields[key]?.get("value")
        }
    }
}

// Canonical ConditionInstance is stored in `payload` and its optional user note in `summary`.
// Omit derived mirror fields (name/intensity/duration/origin) so edits never split across batches.
private fun filterConditionFields(
    oldBundle: SparkItemBundle?,
    changedFields: Map<String, Map<String, Any?>>,
): Map<String, Map<String, Any?>> = changedFields.filter { (fieldKey, fieldDoc) ->
    fieldKey == "payload" ||
        (fieldKey == "summary" && (oldBundle != null || (fieldDoc["value"] as? String).orEmpty().isNotEmpty()))
}

// Skip default/empty item fields on creation so new items/powers fit in 1-2 transactions instead of 4-5.
private fun filterNonDefaultFieldsOnCreate(
    itemId: String,
    changedFields: Map<String, Map<String, Any?>>,
): Map<String, Map<String, Any?>> = changedFields.filter { (fieldKey, fieldDoc) ->
    !isDefaultItemFieldOnCreate(itemId, fieldKey, fieldDoc["value"])
}

private fun appendItemFieldWrites(
    context: ItemFieldWriteContext,
    fieldsToWrite: Map<String, Map<String, Any?>>,
    existingRevisions: Map<String, Long>,
    writes: MutableList<SparkTargetWrite>,
) {
    fieldsToWrite.forEach { (fieldKey, fieldDoc) ->
        val oldFieldValue = context.oldBundle?.fields?.get(fieldKey)?.get("value")
        val newFieldValue = fieldDoc["value"]
        val expectedRev = if (context.needsItemCreate) {
            0L
        } else {
            existingRevisions["item:${context.itemId}/field:$fieldKey"] ?: 0L
        }
        val nextRev = expectedRev + 1L
        writes += SparkTargetWrite(
            target = SparkTargetSpec(
                kind = TargetKind.ITEM_FIELD,
                itemId = context.itemId,
                key = fieldKey,
                op = if (expectedRev == 0L) TargetOp.CREATE else TargetOp.SET,
                expectedRevision = expectedRev,
                nextRevision = nextRev,
                baseValueJson = if (context.oldBundle == null || context.needsItemCreate) {
                    null
                } else {
                    SparkWireCodec.gson.toJson(oldFieldValue)
                },
                valueJson = SparkWireCodec.gson.toJson(newFieldValue),
            ),
            documentData = fieldDoc + ("revision" to nextRev),
        )
    }
}

private fun appendTombstoneWrites(
    beforeDocs: SparkSheetDocuments?,
    afterDocs: SparkSheetDocuments,
    existingRevisions: Map<String, Long>,
    actors: BatchBuildActors,
    writes: MutableList<SparkTargetWrite>,
) {
    beforeDocs?.items?.keys?.forEach { oldItemId ->
        if (oldItemId in afterDocs.items) return@forEach
        val expectedRev = existingRevisions["item:$oldItemId"] ?: 0L
        val nextRev = expectedRev + 1L
        val oldKind = beforeDocs.items[oldItemId]?.document?.get("kind") as? String ?: ""
        writes += SparkTargetWrite(
            target = SparkTargetSpec(
                kind = TargetKind.ITEM,
                itemId = oldItemId,
                op = TargetOp.TOMBSTONE,
                expectedRevision = expectedRev,
                nextRevision = nextRev,
                baseValueJson = SparkWireCodec.gson.toJson(beforeDocs.items[oldItemId]?.document),
                valueJson = "{\"deleted\":true}",
            ),
            documentData = linkedMapOf(
                "id" to oldItemId,
                "kind" to oldKind,
                "deleted" to true,
                "revision" to nextRev,
                "lastOperationId" to actors.operationIdPrefix,
                "updatedBy" to actors.actorUid,
                "updatedAt" to actors.updatedAt,
            ),
        )
    }
}

private fun buildBatchFromChunk(
    index: Int,
    chunk: List<SparkTargetWrite>,
    isCreate: Boolean,
    sheetId: String,
    operationIdPrefix: String,
): SparkOperationBatch {
    val opId = if (index == 0) operationIdPrefix else "${operationIdPrefix}_$index"
    val stampedWrites = chunk.map { write ->
        if (write.isMedia || "lastOperationId" !in write.documentData) {
            write
        } else {
            write.copy(documentData = write.documentData + ("lastOperationId" to opId))
        }
    }
    val targets = stampedWrites.map { it.target }
    val opType = inferOperationType(isCreate, targets)
    val hash = computeCanonicalPayloadHash(
        sheetId = sheetId,
        type = opType,
        targetKey = targets.first().canonicalTargetKey(),
        targets = targets,
    )
    return SparkOperationBatch(
        operationId = opId,
        type = opType,
        targets = targets,
        writes = stampedWrites,
        payloadHash = hash,
    )
}

private fun chunkWritesWithinBudget(writes: List<SparkTargetWrite>): List<List<SparkTargetWrite>> {
    if (writes.isEmpty()) return emptyList()
    // Firestore Rules require TOMBSTONE item updates to execute under DELETE_ITEM (never mixed with UPSERT_ITEM/PATCH_FIELDS).
    val (restores, remaining) = writes.partition { it.target.op == TargetOp.RESTORE }
    val (tombstones, mutations) = remaining.partition { it.target.op == TargetOp.TOMBSTONE }
    return chunkWriteGroup(restores) + chunkWriteGroup(mutations) + chunkWriteGroup(tombstones)
}

private fun chunkWriteGroup(group: List<SparkTargetWrite>): List<List<SparkTargetWrite>> {
    val result = mutableListOf<List<SparkTargetWrite>>()
    var pending = mutableListOf<SparkTargetWrite>()
    for ((index, write) in group.withIndex()) {
        val target = write.target
        // Avoid publishing a root without its packed fields or the required item state identity.
        val required = if (target.kind == TargetKind.ITEM && target.op == TargetOp.CREATE) {
            group.subList(index + 1, group.size).takeWhile {
                it.target.itemId == target.itemId && it.target.key in setOf("meta", "definition", "scope")
            }
        } else {
            emptyList()
        }
        if (pending.isNotEmpty() && !isWithinSparkTransactionBudget((pending + write + required).map { it.target })) {
            result += pending
            pending = mutableListOf()
        }
        pending += write
    }
    if (pending.isNotEmpty()) result += pending
    return result
}

private fun isDefaultItemFieldOnCreate(itemId: String, fieldKey: String, value: Any?): Boolean = when {
    itemId.startsWith("inv_") -> isDefaultInventoryField(fieldKey, value)
    itemId.startsWith("pow_") || itemId.startsWith("mys_") -> isDefaultPowerOrMysticField(fieldKey, value)
    itemId.startsWith("istate_") -> isDefaultItemStateField(fieldKey, value)
    itemId.startsWith("abil_") -> isDefaultAbilityField(fieldKey, value)
    itemId.startsWith("lcond_") -> isDefaultLegacyConditionField(fieldKey, value)
    itemId.startsWith("note_") -> isDefaultNoteField(fieldKey, value)
    else -> false
}

private fun isDefaultInventoryField(fieldKey: String, value: Any?): Boolean = when (fieldKey) {
    "pg", "pl", "backpackCapacity", "load", "quantity" -> value == 0
    "agilityLimit" -> value == null
    "region", "effect", "linkedAshId" -> value == ""
    "itemCondition" -> value == ItemCondition.NORMAL.name
    "quality" -> value == ItemQuality.COMMON.name
    "ashPurity" -> value == AshPurity.RAW.name
    "mechanicalEffects" -> value is List<*> && value.isEmpty()
    "enhancements" -> isDefaultEnhancementsMap(value)
    else -> false
}

private fun isDefaultEnhancementsMap(value: Any?): Boolean {
    val map = value as? Map<*, *> ?: return false
    if ((map["installedEnhancements"] as? List<*>).orEmpty().isNotEmpty()) return false
    return SparkWireCodec.asInt(map["enhancementSlots"]) == 0 &&
        SparkWireCodec.asInt(map["enhancementChargesCurrent"]) == 0 &&
        SparkWireCodec.asInt(map["enhancementChargesMax"]) == 0
}

private fun isDefaultPowerOrMysticField(fieldKey: String, value: Any?): Boolean = when (fieldKey) {
    "cost", "action", "range", "duration", "effect", "linkedItemId" -> value == ""
    "costValue" -> value == 0
    "active", "favorite" -> value == false
    "available" -> value == true
    "modifiers" -> value == null || (value is List<*> && value.isEmpty())
    else -> false
}

private fun isDefaultItemStateField(fieldKey: String, value: Any?): Boolean = when (fieldKey) {
    "material", "consumable", "ammo", "reload", "container" -> value == null
    "installations" -> value is List<*> && value.isEmpty()
    "stack" -> isDefaultStackValue(value)
    else -> false
}

private fun isDefaultStackValue(value: Any?): Boolean {
    if (value == 1) return true
    val map = value as? Map<*, *> ?: return false
    return map.size == 1 && SparkWireCodec.asInt(map["quantity"]) == 1
}

private fun isDefaultAbilityField(fieldKey: String, value: Any?): Boolean = when (fieldKey) {
    "effect", "linkedItemId" -> value == ""
    "duration", "modifiers" -> value == null
    "active", "favorite" -> value == false
    "available" -> value == true
    else -> false
}

private fun isDefaultLegacyConditionField(fieldKey: String, value: Any?): Boolean = when (fieldKey) {
    "intensity", "duration", "summary", "origin" -> value == ""
    else -> false
}

private fun isDefaultNoteField(fieldKey: String, value: Any?): Boolean = when (fieldKey) {
    "title", "text" -> value == ""
    else -> false
}

private fun rootChanged(before: Map<String, Any?>, after: Map<String, Any?>): Boolean =
    (before.keys + after.keys).any { key ->
        key !in ROOT_IGNORED_DIFF_KEYS && before[key] != after[key]
    }

private fun inferOperationType(isCreate: Boolean, targets: List<SparkTargetSpec>): OperationType = when {
    isCreate && targets.any { it.kind == TargetKind.SHEET } -> OperationType.CREATE_SHEET
    targets.all { it.kind == TargetKind.ITEM && it.op == TargetOp.RESTORE } -> OperationType.RESTORE_ITEM
    targets.all { it.op == TargetOp.TOMBSTONE && it.kind == TargetKind.ITEM } -> OperationType.DELETE_ITEM
    targets.any { it.kind == TargetKind.ITEM } -> OperationType.UPSERT_ITEM
    else -> OperationType.PATCH_FIELDS
}
