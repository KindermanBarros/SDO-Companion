package com.kinderman.sdo.data.sync

import com.kinderman.sdo.domain.model.ConflictResolutionStatus
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SheetConflictItem
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetOp

internal fun buildSparkConflictItem(
    intent: SheetIntent,
    target: SparkTargetSpec,
    remoteRev: Long,
    remoteValue: Any?,
): SheetConflictItem {
    val targetKey = target.canonicalTargetKey()
    val remoteJson = SparkSyncEngineState.plainGson.toJson(remoteValue)
    val localJson = target.valueJson ?: intent.desiredPayloadJson
    val baseJson = target.baseValueJson ?: intent.baseValueJson
    return SheetConflictItem(
        id = "${intent.operationId}::$targetKey",
        accountId = intent.accountId,
        sheetId = intent.sheetId,
        operationId = intent.operationId,
        targetKey = targetKey,
        label = target.key.ifBlank { target.itemId.ifBlank { "Ficha" } },
        baseRevision = target.expectedRevision,
        remoteRevision = remoteRev,
        baseSummary = summarizePlainJson(baseJson),
        localSummary = summarizePlainJson(localJson),
        remoteSummary = summarizePlainJson(remoteJson),
        basePayloadJson = baseJson,
        localPayloadJson = localJson,
        remotePayloadJson = remoteJson,
        resolutionStatus = ConflictResolutionStatus.OPEN,
        createdAt = intent.createdAt,
    )
}

internal fun buildSparkOperationPreconditions(
    intent: SheetIntent,
    deliveryId: String,
): LinkedHashMap<String, Any?> {
    val preconditions = linkedMapOf<String, Any?>("payloadHash" to intent.payloadHash)
    if (intent.type == OperationType.SESSION_ACTION) {
        val metadata = jsonToPlainValue(intent.desiredPayloadJson) as? Map<*, *>
        SESSION_PRECONDITION_KEYS.forEach { key ->
            (metadata?.get(key) as? String)?.let { preconditions[key] = it }
        }
    }
    if (deliveryId.isNotBlank()) {
        preconditions["deliveryId"] = deliveryId
    }
    return preconditions
}

internal fun buildSparkReceiptTargetMap(
    target: SparkTargetSpec,
    rawBaseValues: Map<String, Any?>,
): LinkedHashMap<String, Any?> {
    val targetKey = target.canonicalTargetKey()
    return linkedMapOf<String, Any?>().apply {
        put("kind", target.kind.name)
        put("itemId", target.itemId)
        put("key", target.key)
        put("op", target.op.name)
        put("expectedRevision", target.expectedRevision)
        put("nextRevision", target.nextRevision)
        if (target.op != TargetOp.CREATE) {
            resolveReceiptBaseValue(target, targetKey, rawBaseValues)?.let { put("baseValue", it) }
        }
        target.delta?.let { put("delta", it) }
        target.valueJson?.let { put("desiredValue", jsonToPlainValue(it)) }
    }
}

private fun resolveReceiptBaseValue(
    target: SparkTargetSpec,
    targetKey: String,
    rawBaseValues: Map<String, Any?>,
): Any? = when {
    targetKey in rawBaseValues -> rawBaseValues[targetKey]
    target.baseValueJson != null -> jsonToPlainValue(target.baseValueJson)
    else -> null
}

private val SESSION_PRECONDITION_KEYS = listOf("actionType", "abilityItemId", "costResource")
