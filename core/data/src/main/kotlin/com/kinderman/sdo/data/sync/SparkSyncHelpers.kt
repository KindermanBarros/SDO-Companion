package com.kinderman.sdo.data.sync

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.Timestamp
import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.kinderman.sdo.data.local.CharacterConverters
import com.kinderman.sdo.data.local.CharacterRecord
import com.kinderman.sdo.data.local.normalizedForSparkV2
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.domain.model.AccountSheetSnapshot
import com.kinderman.sdo.domain.model.CURRENT_CHARACTER_SCHEMA_VERSION
import com.kinderman.sdo.domain.model.DomainError
import com.kinderman.sdo.domain.model.OperationReceipt
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SheetConflictItem
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetIntentStatus
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.preservePersonalNoteOrder
import com.kinderman.sdo.domain.model.TargetOp
import com.kinderman.sdo.domain.model.applyPendingIntentsOnConfirmed
import com.kinderman.sdo.domain.model.buildConflictResolutionIntent
import com.kinderman.sdo.domain.model.computeCanonicalPayloadHash
import com.kinderman.sdo.domain.model.normalizeCampaignId
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

interface SparkSyncEngineProvider {
    val sparkSyncEngine: SparkFirestoreSyncEngine
}

class SparkSheetSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = runCatching {
        val provider = applicationContext as SparkSyncEngineProvider
        val uid = inputData.getString("accountId")
        if (provider.sparkSyncEngine.drain(uid)) Result.success() else retryOrStop()
    }.getOrElse { error ->
        if (error is CancellationException) throw error
        Log.e("SDO_SYNC", "SparkSheetSyncWorker failed", error)
        retryOrStop()
    }

    private fun retryOrStop(): Result =
        if (runAttemptCount < 10) Result.retry() else Result.failure()
}

internal val sharedPlainGson = GsonBuilder().create()
internal val sharedConverters = CharacterConverters()
internal val sharedJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

internal fun normalizeFirestoreMap(input: Map<String, Any?>): Map<String, Any?> =
    input.mapValues { (_, v) -> normalizeFirestoreValue(v) }

internal fun normalizeFirestoreValue(value: Any?): Any? = when (value) {
    is Timestamp -> value.toDate().time
    is Map<*, *> -> value.entries.associate { it.key.toString() to normalizeFirestoreValue(it.value) }
    is List<*> -> value.map(::normalizeFirestoreValue)
    else -> value
}

internal fun jsonToPlainValue(raw: String?): Any? {
    if (raw.isNullOrBlank()) return ""
    val parsed = runCatching { JsonParser.parseString(raw) }.getOrNull() ?: return raw
    return gsonElementToPlain(parsed)
}

internal fun gsonElementToPlain(element: JsonElement?): Any? = when {
    element == null || element.isJsonNull -> null
    element.isJsonObject -> element.asJsonObject.entrySet().associate { it.key to gsonElementToPlain(it.value) }
    element.isJsonArray -> element.asJsonArray.map(::gsonElementToPlain)
    element.asJsonPrimitive.isBoolean -> element.asBoolean
    element.asJsonPrimitive.isNumber -> element.asString.toLongOrNull() ?: element.asDouble
    else -> element.asString
}

internal fun asLong(raw: Any?): Long? = when (raw) {
    is Long -> raw
    is Int -> raw.toLong()
    is Number -> raw.toLong()
    is String -> raw.toLongOrNull()
    else -> null
}

internal fun asInt(raw: Any?): Int? = asLong(raw)?.toInt()

internal fun summarizePlainJson(raw: String): String {
    if (raw.isBlank()) return "â€”"
    val parsed = runCatching { JsonParser.parseString(raw) }.getOrNull() ?: return raw.take(120)
    return when {
        parsed.isJsonPrimitive -> parsed.asJsonPrimitive.asString.take(120)
        parsed.isJsonObject -> {
            val obj = parsed.asJsonObject
            if (obj.has("current") && obj.has("maximum")) {
                "${obj.get("current").asString}/${obj.get("maximum").asString}"
            } else {
                raw.take(120)
            }
        }
        else -> raw.take(120)
    }
}

internal fun decodeLegacyCharacterRecord(raw: String): CharacterRecord? {
    if (raw.isBlank() || !raw.trimStart().startsWith("{")) return null
    return runCatching {
        val defaults = sharedPlainGson.toJsonTree(CharacterRecord()).asJsonObject
        val incoming = JsonParser.parseString(raw).asJsonObject
        incoming.entrySet().forEach { (key, value) ->
            if (!value.isJsonNull || defaults.get(key)?.isJsonNull != false) {
                defaults.add(key, value)
            }
        }
        sharedPlainGson.fromJson(defaults, CharacterRecord::class.java)?.normalizedForSparkV2()
    }.getOrNull()
}

internal fun parseOperationReceipt(data: Map<String, Any?>): OperationReceipt {
    val opType = runCatching { OperationType.valueOf(data["type"]?.toString().orEmpty()) }
        .getOrDefault(OperationType.PATCH_FIELDS)
    val preconditions = data["preconditions"] as? Map<*, *>
    val payloadHash = preconditions?.get("payloadHash")?.toString().orEmpty()
    val rawTargets = (data["targets"] as? List<*>).orEmpty().mapNotNull { entry ->
        val map = entry as? Map<*, *> ?: return@mapNotNull null
        val kind = runCatching { TargetKind.valueOf(map["kind"]?.toString().orEmpty()) }.getOrNull()
            ?: return@mapNotNull null
        val op = runCatching { TargetOp.valueOf(map["op"]?.toString().orEmpty()) }.getOrNull()
            ?: return@mapNotNull null
        SparkTargetSpec(
            kind = kind,
            itemId = map["itemId"]?.toString().orEmpty(),
            key = map["key"]?.toString().orEmpty(),
            op = op,
            expectedRevision = asLong(map["expectedRevision"]) ?: 0L,
            nextRevision = asLong(map["nextRevision"]) ?: 1L,
            delta = asInt(map["delta"]),
            baseValueJson = map["baseValue"]?.let(sharedPlainGson::toJson),
            valueJson = map["desiredValue"]?.let(sharedPlainGson::toJson),
        )
    }
    return OperationReceipt(
        id = data["id"]?.toString().orEmpty(),
        actorUid = data["actorUid"]?.toString().orEmpty(),
        type = opType,
        outcome = data["outcome"]?.toString().orEmpty(),
        schemaVersion = asInt(data["schemaVersion"]) ?: 2,
        createdAt = asLong(data["createdAt"]) ?: 0L,
        targets = rawTargets,
        payloadHash = payloadHash,
        campaignId = preconditions?.get("campaignId")?.toString(),
        lockType = preconditions?.get("lockType")?.toString(),
    )
}

internal fun expectedItemKindFromId(itemId: String): String = when {
    itemId.startsWith("inv_") -> "INVENTORY"
    itemId.startsWith("istate_") -> "ITEM_STATE"
    itemId.startsWith("abil_") -> "ABILITY"
    itemId.startsWith("pow_") -> "POWER"
    itemId.startsWith("mys_") -> "MYSTIC"
    itemId.startsWith("cond_") -> "CONDITION"
    itemId.startsWith("lcond_") -> "LEGACY_CONDITION"
    itemId.startsWith("note_") -> "NOTE"
    itemId.startsWith("attr_") -> "ATTRIBUTE"
    else -> ""
}

internal fun computeFieldDelta(
    key: String,
    prevValue: Any?,
    delta: Int,
    minValue: Int?,
    maxValue: Int?,
): Result<Any> {
    if (key == "money") {
        return computeMoneyDelta(prevValue, delta, minValue, maxValue)
    }
    val map = (prevValue as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value }?.toMutableMap()
        ?: return Result.failure(DomainError.ValidationError("Recurso $key invÃ¡lido."))
    val current = asLong(map["current"]) ?: 0L
    val min = (minValue ?: 0).toLong()
    val maxBound = computeResourceMaxBound(key, delta, maxValue, asLong(map["maximum"]))
    val next = current + delta
    if (next < min || next > maxBound) {
        return Result.failure(DomainError.InsufficientResource("Recurso $key insuficiente (atual=$current, delta=$delta)."))
    }
    map["current"] = next
    return Result.success(map)
}

private fun computeMoneyDelta(
    prevValue: Any?,
    delta: Int,
    minValue: Int?,
    maxValue: Int?,
): Result<Any> {
    val current = asLong(prevValue)
        ?: return Result.failure(DomainError.ValidationError("Saldo monetÃ¡rio invÃ¡lido."))
    val min = (minValue ?: 0).toLong()
    val max = (maxValue ?: Int.MAX_VALUE).toLong()
    val next = current + delta
    return if (next < min || next > max) {
        Result.failure(DomainError.InsufficientResource("Dinheiro insuficiente (atual=$current, delta=$delta)."))
    } else {
        Result.success(next)
    }
}

private fun computeResourceMaxBound(
    key: String,
    delta: Int,
    maxValue: Int?,
    mapMax: Long?,
): Long {
    val explicitCap = if (delta > 0) (maxValue ?: Int.MAX_VALUE).toLong() else Int.MAX_VALUE.toLong()
    val resourceCap = if (delta > 0) mapMax ?: 0L else Int.MAX_VALUE.toLong()
    val corruptionCap = if (key == "corruption") 100L else Int.MAX_VALUE.toLong()
    return minOf(explicitCap, resourceCap, corruptionCap)
}

private data class RootDocMeta(
    val operationId: String,
    val nextRevision: Long,
    val actorUid: String,
    val serverTimestampToken: Any,
    val deliveryId: String,
)

internal fun buildUpdatedRootDoc(
    sheetId: String,
    actorUid: String,
    remoteRoot: Map<String, Any?>?,
    target: SparkTargetSpec,
    operationId: String,
    nextRevision: Long,
    serverTimestampToken: Any,
    deliveryId: String,
): Map<String, Any?> {
    val desired = jsonToPlainValue(target.valueJson) as? Map<*, *> ?: emptyMap<String, Any?>()
    val meta = RootDocMeta(
        operationId = operationId,
        nextRevision = nextRevision,
        actorUid = actorUid,
        serverTimestampToken = serverTimestampToken,
        deliveryId = deliveryId,
    )
    if (target.op == TargetOp.CREATE || remoteRoot == null) {
        return buildCreatedRootDoc(sheetId, desired, meta)
    }
    val result = LinkedHashMap<String, Any?>(remoteRoot)
    result["id"] = sheetId
    result["schemaVersion"] = SparkWireCodec.SCHEMA_VERSION
    result["protocolVersion"] = SparkWireCodec.PROTOCOL_VERSION
    result["revision"] = nextRevision
    result["lastOperationId"] = operationId
    result["updatedBy"] = actorUid
    result["updatedAt"] = serverTimestampToken
    applyRootTargetOp(result, remoteRoot, target, desired, meta)
    return result
}

private fun buildCreatedRootDoc(
    sheetId: String,
    desired: Map<*, *>,
    meta: RootDocMeta,
): Map<String, Any?> {
    val lockType = desired["lockType"]?.toString() ?: "NONE"
    val isLocked = lockType != "NONE"
    val deliveries = (desired["appliedDeliveryIds"] as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
    val ownerId = desired["ownerId"]?.toString()?.ifBlank { meta.actorUid } ?: meta.actorUid
    return linkedMapOf(
        "id" to sheetId,
        "ownerId" to ownerId,
        "campaignId" to normalizeCampaignId(desired["campaignId"]?.toString().orEmpty()),
        "authorizedCampaignId" to normalizeCampaignId(desired["authorizedCampaignId"]?.toString().orEmpty()),
        "deleted" to false,
        "schemaVersion" to SparkWireCodec.SCHEMA_VERSION,
        "canonicalSchemaVersion" to (asInt(desired["canonicalSchemaVersion"]) ?: CURRENT_CHARACTER_SCHEMA_VERSION),
        "itemSchemaVersion" to (asInt(desired["itemSchemaVersion"]) ?: 0),
        "protocolVersion" to SparkWireCodec.PROTOCOL_VERSION,
        "lockType" to lockType,
        "isLocked" to isLocked,
        "lockedBy" to if (isLocked) meta.actorUid else "",
        "lockedAt" to if (isLocked) meta.serverTimestampToken else null,
        "revision" to meta.nextRevision,
        "lastOperationId" to meta.operationId,
        "updatedBy" to meta.actorUid,
        "updatedAt" to meta.serverTimestampToken,
        "appliedDeliveryIds" to deliveries,
    )
}

private fun applyRootTargetOp(
    result: MutableMap<String, Any?>,
    remoteRoot: Map<String, Any?>,
    target: SparkTargetSpec,
    desired: Map<*, *>,
    meta: RootDocMeta,
) {
    when (target.op) {
        TargetOp.LOCK -> applyLockFields(result, desired, meta)
        TargetOp.TRANSFER -> {
            result["ownerId"] = desired["ownerId"]?.toString() ?: result["ownerId"]
            result["authorizedCampaignId"] = ""
        }
        TargetOp.LINK -> {
            result["campaignId"] = normalizeCampaignId(desired["campaignId"]?.toString().orEmpty())
            result["authorizedCampaignId"] = normalizeCampaignId(desired["authorizedCampaignId"]?.toString().orEmpty())
        }
        TargetOp.UNLINK -> {
            result["campaignId"] = ""
            result["authorizedCampaignId"] = ""
        }
        TargetOp.TOMBSTONE -> {
            result["deleted"] = true
            result["authorizedCampaignId"] = ""
        }
        TargetOp.RESTORE -> result["deleted"] = false
        TargetOp.DELIVERY -> applyRootDeliveryOp(result, remoteRoot, meta.deliveryId)
        TargetOp.SET, TargetOp.CREATE, TargetOp.DELTA -> applyRootSchemaVersions(result, desired)
    }
}

private fun applyRootDeliveryOp(
    result: MutableMap<String, Any?>,
    remoteRoot: Map<String, Any?>,
    deliveryId: String,
) {
    val prev = (remoteRoot["appliedDeliveryIds"] as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
    result["appliedDeliveryIds"] = if (deliveryId.isNotBlank() && deliveryId !in prev) prev + deliveryId else prev
}

private fun applyRootSchemaVersions(result: MutableMap<String, Any?>, desired: Map<*, *>) {
    desired["canonicalSchemaVersion"]?.let { result["canonicalSchemaVersion"] = asInt(it) ?: 0 }
    desired["itemSchemaVersion"]?.let { result["itemSchemaVersion"] = asInt(it) ?: 0 }
}

private fun applyLockFields(
    result: MutableMap<String, Any?>,
    desired: Map<*, *>,
    meta: RootDocMeta,
) {
    val lockType = desired["lockType"]?.toString() ?: "NONE"
    val locked = lockType != "NONE"
    result["lockType"] = lockType
    result["isLocked"] = locked
    result["lockedBy"] = if (locked) meta.actorUid else ""
    result["lockedAt"] = if (locked) meta.serverTimestampToken else null
}

internal data class CoalescedBatchPlan(
    val upserts: List<SheetIntent>,
    val deletedIds: Set<String>,
)

private data class CoalesceState(
    val mutablePending: LinkedHashMap<String, SheetIntent>,
    val localHeads: MutableMap<String, String>,
    val updatedIds: LinkedHashSet<String>,
    val deletedIds: LinkedHashSet<String>,
    val sheetId: String,
    val now: Long,
)

private data class ChainContext(
    val accountId: String,
    val sheetId: String,
    val createOpId: String?,
    val now: Long,
)

internal fun coalesceOrChainBatches(
    batches: List<SparkOperationBatch>,
    existingIntents: List<SheetIntent>,
    accountId: String,
    sheetId: String,
    workingHeads: Map<String, String>,
    createOpId: String?,
    now: Long,
): CoalescedBatchPlan {
    val dependedIds = existingIntents.mapNotNull { it.dependsOnOperationId }.toSet()
    val mutablePending = existingIntents
        .filter { isCoalesceableIntent(it, dependedIds) }
        .associateByTo(LinkedHashMap()) { it.operationId }
    val state = CoalesceState(
        mutablePending = mutablePending,
        localHeads = workingHeads.toMutableMap(),
        updatedIds = linkedSetOf(),
        deletedIds = linkedSetOf(),
        sheetId = sheetId,
        now = now,
    )
    val uncoalesced = mutableListOf<SparkOperationBatch>()
    for (batch in batches) {
        if (!isCoalesceableBatch(batch)) {
            uncoalesced += batch
            continue
        }
        val leftover = coalesceBatchTargets(state, batch)
        if (leftover.isNotEmpty() && !tryAppendToHost(state, leftover, createOpId)) {
            uncoalesced += batch.copy(targets = leftover)
        }
    }
    val chainContext = ChainContext(accountId, sheetId, createOpId, now)
    val chained = uncoalesced.map { buildChainedIntent(it, state.localHeads, chainContext) }
    val upserts = state.updatedIds.mapNotNull { state.mutablePending[it] } + chained
    return CoalescedBatchPlan(upserts = upserts, deletedIds = state.deletedIds)
}

private fun isPatchSetTarget(target: SparkTargetSpec): Boolean =
    target.op == TargetOp.SET && (target.kind == TargetKind.FIELD || target.kind == TargetKind.ITEM_FIELD)

private fun isCoalesceableIntent(intent: SheetIntent, dependedIds: Set<String>): Boolean {
    if (intent.status != SheetIntentStatus.PENDING || intent.type != OperationType.PATCH_FIELDS) return false
    return intent.error.isEmpty() && intent.operationId !in dependedIds &&
        intent.effectiveTargets().all(::isPatchSetTarget)
}

private fun isCoalesceableBatch(batch: SparkOperationBatch): Boolean =
    batch.type == OperationType.PATCH_FIELDS &&
        batch.targets.isNotEmpty() &&
        batch.targets.all(::isPatchSetTarget)

private fun coalesceBatchTargets(
    state: CoalesceState,
    batch: SparkOperationBatch,
): List<SparkTargetSpec> {
    val leftover = mutableListOf<SparkTargetSpec>()
    for (newTarget in batch.targets) {
        val key = newTarget.canonicalTargetKey()
        val candidate = state.localHeads[key]?.let { state.mutablePending[it] }
        val oldTarget = candidate?.effectiveTargets()?.firstOrNull { it.canonicalTargetKey() == key }
        if (candidate != null && oldTarget != null) {
            applyTargetCoalesce(state, candidate, oldTarget, newTarget)
        } else {
            leftover += newTarget
        }
    }
    return leftover
}

private fun applyTargetCoalesce(
    state: CoalesceState,
    candidate: SheetIntent,
    oldTarget: SparkTargetSpec,
    newTarget: SparkTargetSpec,
) {
    val key = newTarget.canonicalTargetKey()
    val reverted = candidate.dependsOnOperationId == null &&
        oldTarget.baseValueJson != null &&
        newTarget.valueJson == oldTarget.baseValueJson
    val nextTargets = if (reverted) {
        candidate.effectiveTargets().filterNot { it.canonicalTargetKey() == key }
    } else {
        candidate.effectiveTargets().map { t ->
            if (t.canonicalTargetKey() == key) t.copy(valueJson = newTarget.valueJson) else t
        }
    }
    if (nextTargets.isEmpty()) {
        state.mutablePending.remove(candidate.operationId)
        state.updatedIds.remove(candidate.operationId)
        state.deletedIds += candidate.operationId
        state.localHeads.remove(key)
        return
    }
    val firstKey = nextTargets.first().canonicalTargetKey()
    state.mutablePending[candidate.operationId] = candidate.copy(
        targetKey = firstKey,
        targets = nextTargets,
        baseRevision = nextTargets.first().expectedRevision,
        baseValueJson = nextTargets.first().baseValueJson.orEmpty(),
        payloadHash = computeCanonicalPayloadHash(
            state.sheetId,
            candidate.type,
            firstKey,
            nextTargets,
            candidate.desiredPayloadJson,
        ),
        updatedAt = state.now,
    )
    state.updatedIds += candidate.operationId
    if (reverted) state.localHeads.remove(key)
}

private fun tryAppendToHost(
    state: CoalesceState,
    leftover: List<SparkTargetSpec>,
    createOpId: String?,
): Boolean {
    val host = state.mutablePending.values.lastOrNull { h ->
        canHostLeftoverTargets(h, leftover, state.localHeads, createOpId)
    } ?: return false
    val combined = host.effectiveTargets() + leftover
    state.mutablePending[host.operationId] = host.copy(
        targets = combined,
        payloadHash = computeCanonicalPayloadHash(
            state.sheetId,
            host.type,
            host.targetKey,
            combined,
            host.desiredPayloadJson,
        ),
        updatedAt = state.now,
    )
    state.updatedIds += host.operationId
    leftover.forEach { state.localHeads[it.canonicalTargetKey()] = host.operationId }
    return true
}

private fun canHostLeftoverTargets(
    host: SheetIntent,
    leftover: List<SparkTargetSpec>,
    localHeads: Map<String, String>,
    createOpId: String?,
): Boolean {
    if (host.dependsOnOperationId != createOpId) return false
    if (host.effectiveTargets().size + leftover.size > 5) return false
    return leftover.all { target ->
        val itemHead = if (target.kind == TargetKind.ITEM_FIELD) localHeads["item:${target.itemId}"] else null
        localHeads[target.canonicalTargetKey()] == null && itemHead == null
    }
}

private fun buildChainedIntent(
    batch: SparkOperationBatch,
    localHeads: MutableMap<String, String>,
    context: ChainContext,
): SheetIntent {
    val dep = batch.targets.firstNotNullOfOrNull { target ->
        localHeads[target.canonicalTargetKey()]
            ?: if (target.kind == TargetKind.ITEM_FIELD) localHeads["item:${target.itemId}"] else null
    } ?: context.createOpId
    val intent = SheetIntent(
        operationId = batch.operationId,
        accountId = context.accountId,
        sheetId = context.sheetId,
        type = batch.type,
        targetKey = batch.targets.first().canonicalTargetKey(),
        targets = batch.targets,
        dependsOnOperationId = dep,
        baseRevision = batch.targets.first().expectedRevision,
        baseValueJson = batch.targets.first().baseValueJson.orEmpty(),
        desiredPayloadJson = "",
        status = SheetIntentStatus.PENDING,
        createdAt = context.now,
        updatedAt = context.now,
    )
    batch.targets.forEach { localHeads[it.canonicalTargetKey()] = intent.operationId }
    return intent
}

internal fun rebaseRemainingTargets(
    remaining: List<SparkTargetSpec>,
    snap: AccountSheetSnapshot?,
): List<SparkTargetSpec> = remaining.map { remTarget ->
    val key = remTarget.canonicalTargetKey()
    val latestRev = when {
        snap == null -> remTarget.expectedRevision
        remTarget.kind == TargetKind.SHEET -> snap.sheetRevision
        else -> snap.fieldRevisions[key] ?: remTarget.expectedRevision
    }
    if (latestRev != remTarget.expectedRevision && remTarget.op != TargetOp.DELTA) {
        remTarget.copy(expectedRevision = latestRev, nextRevision = latestRev + 1L)
    } else {
        remTarget
    }
}

internal fun applyRemoteConflictFallbackSnapshot(
    snap: AccountSheetSnapshot,
    conflict: SheetConflictItem,
    now: Long,
): AccountSheetSnapshot {
    val synthetic = buildConflictResolutionIntent(
        conflict = conflict.copy(localPayloadJson = conflict.remotePayloadJson),
        newOperationId = "remote-fallback",
        useRemote = false,
        createdAt = now,
    ) ?: return snap
    val target = synthetic.effectiveTargets().singleOrNull() ?: return snap
    val localRev = if (target.kind == TargetKind.SHEET) snap.sheetRevision else snap.fieldRevisions[conflict.targetKey] ?: 0L
    val adjustedTarget = target.copy(expectedRevision = localRev, nextRevision = conflict.remoteRevision)
    var updatedChar = applyPendingIntentsOnConfirmed(
        confirmed = snap,
        intents = listOf(synthetic.copy(targets = listOf(adjustedTarget), status = SheetIntentStatus.PENDING)),
    ).projectedCharacter
    updatedChar = applyExtendedTargetProjection(updatedChar, adjustedTarget)
    val nextFieldRevs = snap.fieldRevisions.toMutableMap()
    var nextSheetRev = snap.sheetRevision
    if (target.kind == TargetKind.SHEET) {
        nextSheetRev = maxOf(nextSheetRev, conflict.remoteRevision)
    } else {
        nextFieldRevs[conflict.targetKey] = maxOf(nextFieldRevs[conflict.targetKey] ?: 0L, conflict.remoteRevision)
    }
    return snap.copy(
        sheetRevision = nextSheetRev,
        fieldRevisions = nextFieldRevs,
        confirmedCharacter = updatedChar.copy(dirty = false),
        updatedAt = now,
    )
}

internal fun mergeRemoteSnapshotMonotonically(
    existing: AccountSheetSnapshot?,
    snapshot: AccountSheetSnapshot,
): AccountSheetSnapshot? {
    if (existing == null) return snapshot
    val realKeys = (existing.fieldRevisions.keys + snapshot.fieldRevisions.keys)
        .filterNot { it == LAST_OPERATION_MARKER }
    val remoteHasNewer = hasNewerRevision(snapshot, existing, realKeys, checkDeleted = true)
    val existingHasNewer = hasNewerRevision(existing, snapshot, realKeys, checkDeleted = false)
    if (!remoteHasNewer && existingHasNewer) return null
    if (!existingHasNewer) return snapshot

    val snapDocs = snapshotToSparkDocs(snapshot)
    val existingDocs = snapshotToSparkDocs(existing)
    val mergedRoot = if (existing.sheetRevision > snapshot.sheetRevision) existingDocs.root else snapDocs.root
    val mergedFields = mergeFieldsMonotonically(existing, snapshot, existingDocs, snapDocs)
    val mergedItems = mergeItemsMonotonically(existing, snapshot, existingDocs, snapDocs)
    val mergedTombstones = applyMonotonicTombstones(existing, snapshot, mergedItems)

    val rawMerged = SparkWireCodec.fromSparkDocuments(
        SparkSheetDocuments(
            root = mergedRoot,
            fields = mergedFields,
            items = mergedItems,
            mediaAvatar = snapDocs.mediaAvatar ?: existingDocs.mediaAvatar,
            localPhotoUri = snapshot.localPhotoUri,
        ),
    ).copy(id = snapshot.sheetId, dirty = false).toDomain()
    val mergedDomain = rawMerged.copy(
        personalNotes = preservePersonalNoteOrder(
            decoded = rawMerged.personalNotes,
            localOrder = existing.confirmedCharacter.personalNotes,
        ),
    )
    val mergedRevs = realKeys.associateWithTo(LinkedHashMap()) { key ->
        maxOf(existing.fieldRevisions[key] ?: 0L, snapshot.fieldRevisions[key] ?: 0L)
    }
    return snapshot.copy(
        sheetRevision = maxOf(existing.sheetRevision, snapshot.sheetRevision),
        fieldRevisions = mergedRevs,
        confirmedCharacter = mergedDomain,
        tombstonedItemIds = mergedTombstones,
        sheetDeleted = mergedDomain.deleted,
    )
}

private fun hasNewerRevision(
    candidate: AccountSheetSnapshot,
    baseline: AccountSheetSnapshot,
    keys: List<String>,
    checkDeleted: Boolean,
): Boolean {
    if (candidate.sheetRevision > baseline.sheetRevision) return true
    if (checkDeleted && candidate.sheetDeleted != baseline.sheetDeleted) return true
    return keys.any { key -> (candidate.fieldRevisions[key] ?: 0L) > (baseline.fieldRevisions[key] ?: 0L) }
}

private fun snapshotToSparkDocs(snapshot: AccountSheetSnapshot): SparkSheetDocuments =
    SparkWireCodec.toSparkDocuments(
        record = snapshot.confirmedCharacter.toRecord(),
        revision = snapshot.sheetRevision,
        updatedBy = snapshot.confirmedCharacter.lastEditedBy,
        updatedAt = snapshot.updatedAt,
    )

private fun mergeFieldsMonotonically(
    existing: AccountSheetSnapshot,
    snapshot: AccountSheetSnapshot,
    existingDocs: SparkSheetDocuments,
    snapDocs: SparkSheetDocuments,
): Map<String, Map<String, Any?>> {
    val mergedFields = LinkedHashMap(snapDocs.fields)
    existingDocs.fields.forEach { (fieldKey, doc) ->
        if ((existing.fieldRevisions["field:$fieldKey"] ?: 0L) > (snapshot.fieldRevisions["field:$fieldKey"] ?: 0L)) {
            mergedFields[fieldKey] = doc
        }
    }
    return mergedFields
}

private fun mergeItemsMonotonically(
    existing: AccountSheetSnapshot,
    snapshot: AccountSheetSnapshot,
    existingDocs: SparkSheetDocuments,
    snapDocs: SparkSheetDocuments,
): MutableMap<String, SparkItemBundle> {
    val mergedItems = LinkedHashMap(snapDocs.items)
    existingDocs.items.forEach { (itemId, exBundle) ->
        val snapBundle = mergedItems[itemId]
        val exRev = existing.fieldRevisions["item:$itemId"] ?: 0L
        val snRev = snapshot.fieldRevisions["item:$itemId"] ?: 0L
        if (snapBundle == null) {
            if (exRev > snRev && itemId !in snapshot.tombstonedItemIds) {
                mergedItems[itemId] = exBundle
            }
        } else {
            mergedItems[itemId] = mergeItemBundle(itemId, existing, snapshot, exBundle, snapBundle)
        }
    }
    return mergedItems
}

private fun mergeItemBundle(
    itemId: String,
    existing: AccountSheetSnapshot,
    snapshot: AccountSheetSnapshot,
    exBundle: SparkItemBundle,
    snapBundle: SparkItemBundle,
): SparkItemBundle {
    val exRev = existing.fieldRevisions["item:$itemId"] ?: 0L
    val snRev = snapshot.fieldRevisions["item:$itemId"] ?: 0L
    val itemDoc = if (exRev > snRev) exBundle.document else snapBundle.document
    val itemFields = LinkedHashMap(snapBundle.fields)
    exBundle.fields.forEach { (fieldKey, fieldDoc) ->
        val revKey = "item:$itemId/field:$fieldKey"
        if ((existing.fieldRevisions[revKey] ?: 0L) > (snapshot.fieldRevisions[revKey] ?: 0L)) {
            itemFields[fieldKey] = fieldDoc
        }
    }
    return SparkItemBundle(document = itemDoc, fields = itemFields)
}

private fun applyMonotonicTombstones(
    existing: AccountSheetSnapshot,
    snapshot: AccountSheetSnapshot,
    mergedItems: MutableMap<String, SparkItemBundle>,
): Set<String> {
    val mergedTombstones = LinkedHashSet(snapshot.tombstonedItemIds)
    existing.tombstonedItemIds.forEach { itemId ->
        if ((existing.fieldRevisions["item:$itemId"] ?: 0L) > (snapshot.fieldRevisions["item:$itemId"] ?: 0L)) {
            mergedTombstones += itemId
            mergedItems.remove(itemId)
        }
    }
    return mergedTombstones
}
