package com.kinderman.sdo.data.sync

import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SheetConflictItem
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp

internal class SparkIntentTransactionExecutor(
    private val state: SparkSyncEngineState,
) {
    private val wireGson get() = SparkSyncEngineState.wireGson

    suspend fun executeIntentTransaction(uid: String, intent: SheetIntent): DrainTxOutcome {
        if (!state.isAccountCurrent(uid)) return DrainTxOutcome.Rejected("A conta ativa mudou.")
        val effectiveTargets = intent.effectiveTargets()
        val operation = "transaction op=${intent.operationId.hashCode()} ageMs=${state.clock.nowMillis() - intent.createdAt}"
        return state.transfers.track(uid, intent.sheetId, operation) {
            state.remoteGateway.runTransaction(intent.sheetId) { ctx ->
                runIntentTransaction(ctx, uid, intent, effectiveTargets)
            }
        }
    }

    private fun runIntentTransaction(
        ctx: SparkTransactionContext,
        uid: String,
        intent: SheetIntent,
        effectiveTargets: List<SparkTargetSpec>,
    ): DrainTxOutcome {
        if (!state.isAccountCurrent(uid)) return DrainTxOutcome.Rejected("A conta ativa mudou.")
        // 1. Check operations/{opId} FIRST for idempotency!
        val existingOp = ctx.getOperation(intent.sheetId, intent.operationId)
        if (existingOp != null) {
            return DrainTxOutcome.AlreadyCommitted(parseOperationReceipt(existingOp))
        }
        // 2. Read all required target docs BEFORE any writes (Firestore transaction requirement).
        val reads = readTransactionInputs(ctx, intent, effectiveTargets)
        val remoteRoot = reads.remoteRoot
        val isCreateSheet = intent.type == OperationType.CREATE_SHEET
        if (!isCreateSheet && remoteRoot == null) {
            return DrainTxOutcome.Rejected("Ficha remota nÃ£o encontrada.")
        }

        val acc = TxAccumulator(
            ctx = ctx,
            uid = uid,
            intent = intent,
            reads = reads,
            serverTs = ctx.serverTimestampToken(),
        )
        val nowMs = ctx.currentTimestampMillis()
        val isSheetDeleted = (remoteRoot?.get("deleted") as? Boolean) == true
        val abortOutcome = processAllTargets(acc, effectiveTargets, isSheetDeleted, nowMs)
        return when {
            abortOutcome != null -> abortOutcome
            acc.txConflicts.isNotEmpty() -> DrainTxOutcome.RevisionConflict(
                conflicts = acc.txConflicts,
                remoteRoot = reads.remoteRoot,
            )
            acc.pendingWrites.isEmpty() || acc.writtenTargets.isEmpty() ->
                DrainTxOutcome.Committed(acc.resolvedTargets, nowMs)
            else -> commitTransactionWrites(acc, nowMs)
        }
    }

    private fun processAllTargets(
        acc: TxAccumulator,
        effectiveTargets: List<SparkTargetSpec>,
        isSheetDeleted: Boolean,
        nowMs: Long,
    ): DrainTxOutcome? {
        for (target in effectiveTargets) {
            if (isSheetDeleted && target.op != TargetOp.RESTORE) {
                return if (acc.intent.type == OperationType.DELETE_SHEET) {
                    DrainTxOutcome.Committed(emptyList(), nowMs)
                } else {
                    DrainTxOutcome.Tombstoned(reason = "A ficha foi excluída remotamente.", isSheet = true)
                }
            }
            val outcome = when (target.kind) {
                TargetKind.SHEET -> processSheetTarget(acc, target)
                TargetKind.FIELD -> processFieldTarget(acc, target)
                TargetKind.ITEM -> processItemTarget(acc, target)
                TargetKind.ITEM_FIELD -> processItemFieldTarget(acc, target)
            }
            if (outcome != null) return outcome
        }
        return null
    }

    private fun readTransactionInputs(
        ctx: SparkTransactionContext,
        intent: SheetIntent,
        effectiveTargets: List<SparkTargetSpec>,
    ): TransactionReadState {
        val remoteRoot = ctx.getRoot(intent.sheetId)
        val remoteFields = mutableMapOf<String, Map<String, Any?>?>()
        val remoteItems = mutableMapOf<String, Map<String, Any?>?>()
        val remoteItemFields = mutableMapOf<Pair<String, String>, Map<String, Any?>?>()

        // A new root has no readable children yet; Rules deny those pre-creation reads.
        val readableTargets = if (remoteRoot == null && intent.type == OperationType.CREATE_SHEET) {
            emptyList()
        } else {
            effectiveTargets
        }
        val createdItemIds = readableTargets
            .filter { it.kind == TargetKind.ITEM && it.op == TargetOp.CREATE }
            .mapTo(mutableSetOf()) { it.itemId }
        val readBuffers = TransactionReadBuffers(
            remoteFields = remoteFields,
            remoteItems = remoteItems,
            remoteItemFields = remoteItemFields,
            createdItemIds = createdItemIds,
        )
        readableTargets.forEach { target ->
            readTargetDocument(ctx, intent.sheetId, target, readBuffers)
        }

        val deliveryId = resolveDeliveryId(intent, effectiveTargets)
        val remoteDelivery = if (deliveryId.isNotBlank()) ctx.getDelivery(deliveryId) else null
        return TransactionReadState(
            remoteRoot = remoteRoot,
            remoteFields = remoteFields,
            remoteItems = remoteItems,
            remoteItemFields = remoteItemFields,
            deliveryId = deliveryId,
            remoteDelivery = remoteDelivery,
        )
    }

    private fun readTargetDocument(
        ctx: SparkTransactionContext,
        sheetId: String,
        target: SparkTargetSpec,
        buffers: TransactionReadBuffers,
    ) {
        when (target.kind) {
            TargetKind.SHEET -> Unit
            TargetKind.FIELD -> buffers.remoteFields[target.key] = ctx.getField(sheetId, target.key)
            TargetKind.ITEM -> buffers.remoteItems[target.itemId] = ctx.getItem(sheetId, target.itemId)
            TargetKind.ITEM_FIELD -> readItemFieldDocument(ctx, sheetId, target, buffers)
        }
    }

    private fun readItemFieldDocument(
        ctx: SparkTransactionContext,
        sheetId: String,
        target: SparkTargetSpec,
        buffers: TransactionReadBuffers,
    ) {
        if (target.itemId !in buffers.remoteItems) {
            buffers.remoteItems[target.itemId] = ctx.getItem(sheetId, target.itemId)
        }
        // Skip reading child fields of a brand-new item being created in this same transaction.
        val isBrandNewItem = target.itemId in buffers.createdItemIds && buffers.remoteItems[target.itemId] == null
        buffers.remoteItemFields[target.itemId to target.key] = if (isBrandNewItem) {
            null
        } else {
            ctx.getItemField(sheetId, target.itemId, target.key)
        }
    }

    private fun resolveDeliveryId(
        intent: SheetIntent,
        effectiveTargets: List<SparkTargetSpec>,
    ): String {
        if (intent.type != OperationType.ACCEPT_DELIVERY) return ""
        return intent.baseValueJson.ifBlank {
            val sheetTarget = effectiveTargets.firstOrNull { it.kind == TargetKind.SHEET }
            (jsonToPlainValue(sheetTarget?.valueJson.orEmpty()) as? Map<*, *>)?.get("deliveryId")?.toString().orEmpty()
        }
    }

    private fun processSheetTarget(acc: TxAccumulator, target: SparkTargetSpec): DrainTxOutcome? {
        val remoteRoot = acc.reads.remoteRoot
        val remoteRev = asLong(remoteRoot?.get("revision")) ?: 0L
        if (target.op != TargetOp.CREATE && target.op != TargetOp.TOMBSTONE && target.expectedRevision != remoteRev) {
            acc.txConflicts += buildSparkConflictItem(acc.intent, target, remoteRev, remoteRoot.orEmpty())
            return null
        }
        val nextRev = remoteRev + 1L
        val updatedRoot = buildUpdatedRootDoc(
            sheetId = acc.intent.sheetId,
            actorUid = acc.uid,
            remoteRoot = remoteRoot,
            target = target,
            operationId = acc.intent.operationId,
            nextRevision = nextRev,
            serverTimestampToken = acc.serverTs,
            deliveryId = acc.reads.deliveryId,
        )
        val resolved = target.copy(expectedRevision = remoteRev, nextRevision = nextRev)
        acc.resolvedTargets += resolved
        acc.writtenTargets += resolved
        acc.pendingWrites += { acc.ctx.setRoot(acc.intent.sheetId, updatedRoot) }
        return null
    }

    private fun processFieldTarget(acc: TxAccumulator, target: SparkTargetSpec): DrainTxOutcome? {
        val remoteDoc = acc.reads.remoteFields[target.key]
        val remoteRev = asLong(remoteDoc?.get("revision")) ?: 0L
        return if (target.op == TargetOp.DELTA) {
            processFieldDeltaTarget(acc, target, remoteDoc, remoteRev)
        } else {
            processFieldReplaceTarget(acc, target, remoteDoc, remoteRev)
        }
    }

    private fun processFieldDeltaTarget(
        acc: TxAccumulator,
        target: SparkTargetSpec,
        remoteDoc: Map<String, Any?>?,
        remoteRev: Long,
    ): DrainTxOutcome? {
        if (remoteDoc == null) return DrainTxOutcome.Rejected("Campo ${target.key} ausente no servidor.")
        val prevVal = remoteDoc["value"]
        val nextValResult = computeFieldDelta(target.key, prevVal, target.delta ?: 0, target.minValue, target.maxValue)
        if (nextValResult.isFailure) {
            return DrainTxOutcome.Rejected(
                nextValResult.exceptionOrNull()?.message ?: "Saldo insuficiente em ${target.key}.",
            )
        }
        val nextVal = nextValResult.getOrThrow()
        val nextRev = remoteRev + 1L
        val resolved = target.copy(
            expectedRevision = remoteRev,
            nextRevision = nextRev,
            baseValueJson = wireGson.toJson(prevVal),
            valueJson = wireGson.toJson(nextVal),
        )
        acc.rawBaseValues[resolved.canonicalTargetKey()] = prevVal
        acc.resolvedTargets += resolved
        acc.writtenTargets += resolved
        acc.pendingWrites += {
            acc.ctx.setField(acc.intent.sheetId, target.key, buildFieldDoc(target.key, nextVal, nextRev, acc))
        }
        return null
    }

    private fun processFieldReplaceTarget(
        acc: TxAccumulator,
        target: SparkTargetSpec,
        remoteDoc: Map<String, Any?>?,
        remoteRev: Long,
    ): DrainTxOutcome? {
        val desiredPlain = jsonToPlainValue(target.valueJson ?: acc.intent.desiredPayloadJson)
        if (target.expectedRevision != remoteRev) {
            recordMismatchOrIdempotentValue(acc, target, remoteDoc, remoteRev, desiredPlain)
            return null
        }
        val nextRev = remoteRev + 1L
        val resolved = target.copy(
            expectedRevision = remoteRev,
            nextRevision = nextRev,
            baseValueJson = if (remoteDoc == null) null else wireGson.toJson(remoteDoc["value"]),
        )
        if (remoteDoc != null) acc.rawBaseValues[resolved.canonicalTargetKey()] = remoteDoc["value"]
        acc.resolvedTargets += resolved
        acc.writtenTargets += resolved
        acc.pendingWrites += {
            acc.ctx.setField(acc.intent.sheetId, target.key, buildFieldDoc(target.key, desiredPlain, nextRev, acc))
        }
        return null
    }

    private fun recordMismatchOrIdempotentValue(
        acc: TxAccumulator,
        target: SparkTargetSpec,
        remoteDoc: Map<String, Any?>?,
        remoteRev: Long,
        desiredPlain: Any?,
    ) {
        if (remoteDoc != null && wireGson.toJsonTree(remoteDoc["value"]) == wireGson.toJsonTree(desiredPlain)) {
            acc.resolvedTargets += target.copy(
                expectedRevision = remoteRev,
                nextRevision = remoteRev,
                baseValueJson = wireGson.toJson(remoteDoc["value"]),
            )
            return
        }
        acc.txConflicts += buildSparkConflictItem(acc.intent, target, remoteRev, remoteDoc?.get("value"))
    }

    private fun processItemTarget(acc: TxAccumulator, target: SparkTargetSpec): DrainTxOutcome? {
        val remoteItem = acc.reads.remoteItems[target.itemId]
        val itemDeleted = (remoteItem?.get("deleted") as? Boolean) == true
        if (target.op == TargetOp.TOMBSTONE && (remoteItem == null || itemDeleted)) {
            val remoteRev = asLong(remoteItem?.get("revision")) ?: target.expectedRevision
            acc.resolvedTargets += target.copy(expectedRevision = remoteRev, nextRevision = remoteRev)
            return null
        }
        if (itemDeleted && target.op != TargetOp.RESTORE) {
            return DrainTxOutcome.Tombstoned(
                reason = "Item ${target.itemId} foi excluído remotamente.",
                isSheet = false,
                itemId = target.itemId,
            )
        }
        val remoteRev = asLong(remoteItem?.get("revision")) ?: 0L
        if (target.expectedRevision != remoteRev) {
            handleItemRevisionMismatch(acc, target, remoteItem, remoteRev, itemDeleted)
            return null
        }
        enqueueItemWrite(acc, target, remoteRev)
        return null
    }

    private fun handleItemRevisionMismatch(
        acc: TxAccumulator,
        target: SparkTargetSpec,
        remoteItem: Map<String, Any?>?,
        remoteRev: Long,
        itemDeleted: Boolean,
    ) {
        if (isIdempotentItemCreate(target, remoteRev, itemDeleted)) {
            acc.resolvedTargets += target.copy(expectedRevision = remoteRev, nextRevision = remoteRev)
            return
        }
        acc.txConflicts += buildSparkConflictItem(
            acc.intent,
            target,
            remoteRev,
            remoteItem ?: mapOf("deleted" to itemDeleted),
        )
    }

    private fun isIdempotentItemCreate(
        target: SparkTargetSpec,
        remoteRev: Long,
        itemDeleted: Boolean,
    ): Boolean {
        val isInitialCreate = target.op == TargetOp.CREATE && target.expectedRevision == 0L
        return isInitialCreate && remoteRev > 0L && !itemDeleted
    }

    private fun enqueueItemWrite(acc: TxAccumulator, target: SparkTargetSpec, remoteRev: Long) {
        val nextRev = remoteRev + 1L
        val resolved = target.copy(expectedRevision = remoteRev, nextRevision = nextRev)
        acc.resolvedTargets += resolved
        acc.writtenTargets += resolved
        acc.pendingWrites += {
            acc.ctx.setItem(
                acc.intent.sheetId,
                target.itemId,
                linkedMapOf(
                    "id" to target.itemId,
                    "kind" to expectedItemKindFromId(target.itemId),
                    "deleted" to (target.op == TargetOp.TOMBSTONE),
                    "revision" to nextRev,
                    "lastOperationId" to acc.intent.operationId,
                    "updatedBy" to acc.uid,
                    "updatedAt" to acc.serverTs,
                ),
            )
        }
    }

    private fun processItemFieldTarget(acc: TxAccumulator, target: SparkTargetSpec): DrainTxOutcome? {
        val remoteItem = acc.reads.remoteItems[target.itemId]
        if ((remoteItem?.get("deleted") as? Boolean) == true && target.op != TargetOp.RESTORE) {
            return DrainTxOutcome.Tombstoned(
                reason = "Item ${target.itemId} foi excluído remotamente.",
                isSheet = false,
                itemId = target.itemId,
            )
        }
        val remoteDoc = acc.reads.remoteItemFields[target.itemId to target.key]
        val remoteRev = asLong(remoteDoc?.get("revision")) ?: 0L
        if (target.op == TargetOp.DELTA) {
            return processItemFieldDelta(acc, target, remoteDoc, remoteRev)
        }
        val desiredPlain = jsonToPlainValue(target.valueJson ?: acc.intent.desiredPayloadJson)
        if (target.expectedRevision != remoteRev) {
            recordMismatchOrIdempotentValue(acc, target, remoteDoc, remoteRev, desiredPlain)
            return null
        }
        val nextRev = remoteRev + 1L
        // Creation packs fields into meta. Later edits send only the metadata portion.
        val desiredValue = if (target.key == "meta") {
            SparkWireCodec.asMap(remoteDoc?.get("value")) + SparkWireCodec.asMap(desiredPlain)
        } else {
            desiredPlain
        }
        val resolved = target.copy(
            expectedRevision = remoteRev,
            nextRevision = nextRev,
            baseValueJson = if (remoteDoc == null) null else wireGson.toJson(remoteDoc["value"]),
        )
        if (remoteDoc != null) acc.rawBaseValues[resolved.canonicalTargetKey()] = remoteDoc["value"]
        acc.resolvedTargets += resolved
        acc.writtenTargets += resolved.copy(valueJson = wireGson.toJson(desiredValue))
        acc.pendingWrites += {
            acc.ctx.setItemField(
                acc.intent.sheetId,
                target.itemId,
                target.key,
                buildFieldDoc(target.key, desiredValue, nextRev, acc),
            )
        }
        return null
    }

    private fun processItemFieldDelta(
        acc: TxAccumulator,
        target: SparkTargetSpec,
        remoteDoc: Map<String, Any?>?,
        remoteRev: Long,
    ): DrainTxOutcome? {
        if (remoteDoc == null) {
            return DrainTxOutcome.Rejected("Campo ${target.key} de ${target.itemId} ausente no servidor.")
        }
        val delta = target.delta ?: 0
        val rawPrev = remoteDoc["value"]
        val prevMap = (rawPrev as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value }
        val prevVal = (if (prevMap != null) asLong(prevMap["quantity"]) else asLong(rawPrev))
            ?: return DrainTxOutcome.Rejected("Valor numérico inválido.")
        val minVal = (target.minValue ?: 0).toLong()
        val maxVal = (target.maxValue ?: Int.MAX_VALUE).toLong()
        val nextVal = prevVal + delta
        if (nextVal < minVal || nextVal > maxVal) {
            return DrainTxOutcome.Rejected(
                "Quantidade insuficiente para ${target.itemId} (atual=$prevVal, delta=$delta).",
            )
        }
        val nextFieldVal: Any = if (prevMap != null) prevMap + ("quantity" to nextVal) else nextVal
        val nextRev = remoteRev + 1L
        val resolved = target.copy(
            expectedRevision = remoteRev,
            nextRevision = nextRev,
            baseValueJson = wireGson.toJson(rawPrev),
            valueJson = wireGson.toJson(nextFieldVal),
        )
        acc.rawBaseValues[resolved.canonicalTargetKey()] = rawPrev
        acc.resolvedTargets += resolved
        acc.writtenTargets += resolved
        acc.pendingWrites += {
            acc.ctx.setItemField(
                acc.intent.sheetId,
                target.itemId,
                target.key,
                buildFieldDoc(target.key, nextFieldVal, nextRev, acc),
            )
        }
        return null
    }

    private fun commitTransactionWrites(acc: TxAccumulator, nowMs: Long): DrainTxOutcome.Committed {
        val intent = acc.intent
        val deliveryId = acc.reads.deliveryId
        val preconditions = buildSparkOperationPreconditions(intent, deliveryId)
        acceptRemoteDeliveryIfNeeded(acc, deliveryId, nowMs)
        val receiptTargets = acc.writtenTargets.map { buildSparkReceiptTargetMap(it, acc.rawBaseValues) }
        val opDoc = linkedMapOf<String, Any?>(
            "id" to intent.operationId,
            "actorUid" to acc.uid,
            "type" to intent.type.name,
            "outcome" to "COMMITTED",
            "schemaVersion" to SparkWireCodec.SCHEMA_VERSION,
            "createdAt" to acc.serverTs,
            "targets" to receiptTargets,
            "preconditions" to preconditions,
        )
        acc.ctx.setOperation(intent.sheetId, intent.operationId, opDoc)
        acc.pendingWrites.forEach { it.invoke() }

        return DrainTxOutcome.Committed(
            resolvedTargets = acc.resolvedTargets,
            serverTimestamp = nowMs,
            appliedDeliveryId = deliveryId.takeIf(String::isNotBlank),
        )
    }

    private fun acceptRemoteDeliveryIfNeeded(
        acc: TxAccumulator,
        deliveryId: String,
        nowMs: Long,
    ) {
        val remoteDelivery = acc.reads.remoteDelivery ?: return
        if (deliveryId.isBlank() || remoteDelivery["state"] == "ACCEPTED") return
        val acceptedDelivery = LinkedHashMap<String, Any?>(remoteDelivery).apply {
            put("state", "ACCEPTED")
            put("updatedAt", nowMs)
        }
        acc.ctx.setDelivery(deliveryId, acceptedDelivery)
    }

    private fun buildFieldDoc(
        key: String,
        value: Any?,
        nextRev: Long,
        acc: TxAccumulator,
    ): LinkedHashMap<String, Any?> = linkedMapOf(
        "key" to key,
        "value" to value,
        "revision" to nextRev,
        "lastOperationId" to acc.intent.operationId,
        "updatedBy" to acc.uid,
        "updatedAt" to acc.serverTs,
    )

    private data class TransactionReadState(
        val remoteRoot: Map<String, Any?>?,
        val remoteFields: Map<String, Map<String, Any?>?>,
        val remoteItems: Map<String, Map<String, Any?>?>,
        val remoteItemFields: Map<Pair<String, String>, Map<String, Any?>?>,
        val deliveryId: String,
        val remoteDelivery: Map<String, Any?>?,
    )

    private data class TransactionReadBuffers(
        val remoteFields: MutableMap<String, Map<String, Any?>?>,
        val remoteItems: MutableMap<String, Map<String, Any?>?>,
        val remoteItemFields: MutableMap<Pair<String, String>, Map<String, Any?>?>,
        val createdItemIds: Set<String>,
    )

    private class TxAccumulator(
        val ctx: SparkTransactionContext,
        val uid: String,
        val intent: SheetIntent,
        val reads: TransactionReadState,
        val serverTs: Any,
    ) {
        val resolvedTargets = mutableListOf<SparkTargetSpec>()
        val writtenTargets = mutableListOf<SparkTargetSpec>()
        val rawBaseValues = mutableMapOf<String, Any?>()
        val pendingWrites = mutableListOf<() -> Unit>()
        val txConflicts = mutableListOf<SheetConflictItem>()
    }
}
